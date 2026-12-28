package app.brickcraft.companion.recog

import app.brickcraft.companion.bundle.bundleColor

import java.nio.file.Files
import java.nio.file.StandardCopyOption
import app.brickcraft.companion.bundle.BundleStore
import app.brickcraft.companion.bundle.InstalledBundle
import app.brickcraft.companion.bundle.InstalledPart
import app.brickcraft.companion.bundle.openBundle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** A bundle part that looks like the photo. [memory] is what [BundleRecogniser.confirm] keeps when the user says it is right. */
class BundleMatch(val bundle: InstalledBundle, val part: InstalledPart, val imageUrl: String?, val memory: FloatArray) {
    /** The colour the bundle's palettes give the part; "" when they give none. */
    val color: String get() = bundleColor(listOf(bundle), part.id)
}

/** How far learning a bundle is. */
data class Learning(val bundle: String, val done: Int, val total: Int)

/**
 * Finds parts of the installed bundles in photos, on the phone. What it needs to know of a part it learns by itself from the
 * part's 3D model ([work]); [shipped] has what the app came with. Everything it keeps is in [dir]. When the model can't run
 * on this phone, nothing is found and nothing else is disturbed.
 */
class BundleRecogniser(
    val store: BundleStore, private val dir: File,
    private val shipped: () -> Map<String, Known>, private val savePicture: (Picture, File) -> Unit, private val keep: Int = 300, private val makeEmbedder: () -> Embedder,
) {
    private val pictures = File(dir, "pictures"); private val learned = File(dir, "known"); private val seen = File(dir, "seen")
    /** The first [keep] parts stay in memory whole (about 40 MB); of the others only what the shortlist is made from. */
    private val known = ConcurrentHashMap<String, Known>()
    private val outlines = ConcurrentHashMap<String, ByteArray>()
    /** Went wrong since the app was opened, e.g. for lack of memory; tried again next time. */
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val shippedKnown by lazy { try { shipped() } catch (e: IOException) { emptyMap() } }
    private val embedder: Embedder? by lazy { try { makeEmbedder() } catch (e: Throwable) { null } } // also a library that doesn't load
    private val working = Mutex()
    private val _learning = MutableStateFlow<Learning?>(null)
    val learning: StateFlow<Learning?> = _learning.asStateFlow()

    /** Where the part's picture is, drawn from its 3D model, or will be soon. */
    fun picture(part: InstalledPart): String = "file://${File(pictures, "${part.key}.png").absolutePath}"

    private fun file(key: String) = File(learned, "$key.bin")
    /** Remembers that there is nothing to see in a part, so it isn't tried at each start. */
    private fun nothing(key: String) = File(learned, "$key.$LEARNED_WITH.none")

    private fun knownOf(key: String): Known? = known[key] ?: shippedKnown[key] ?: file(key).takeIf { it.exists() }?.let { f ->
        try { DataInputStream(f.inputStream().buffered(1 shl 16)).use(Known::read).also { remember(key, it) } } catch (e: IOException) { f.delete(); null }
    }
    private fun remember(key: String, k: Known) { if (known.size < keep) known[key] = k else outlines[key] = k.whole }
    private fun outlineOf(key: String): ByteArray? = outlines[key] ?: knownOf(key)?.whole
    /** Without reading it all. */
    private fun isKnown(key: String) = known.containsKey(key) || outlines.containsKey(key) || shippedKnown.containsKey(key) ||
        file(key).let { f -> f.exists() && try { f.inputStream().use { it.read() } == LEARNED_WITH } catch (e: IOException) { false } }

    /**
     * Draws the pictures of all installed parts and learns those that aren't known yet, until none is left. Can be cancelled at
     * any time and goes on where it was. Called again while it runs, it waits and then looks once more.
     */
    suspend fun work() = withContext(Dispatchers.Default) {
        working.withLock {
            try {
                store.load(); tidy()
                val bundles = store.bundles.value.orEmpty(); val painter = PartPainter()
                bundles.forEach { b -> each(b, b.parts.filter { !File(pictures, "${it.key}.png").exists() && !nothing(it.key).exists() }) { p, mesh ->
                    val pic = painter.paint(mesh, iconView)
                    if (pic == null) mark(p.key) else { pictures.mkdirs(); whole(File(pictures, "${p.key}.png")) { savePicture(pic, it) } }
                } }
                bundles.forEach { b ->
                    fun left() = b.parts.filter { !isKnown(it.key) && !nothing(it.key).exists() && it.key !in failed }
                    val parts = left(); if (parts.isEmpty()) return@forEach
                    val e = embedder ?: return@withLock
                    var done = b.parts.size - parts.size; _learning.value = Learning(b.id, done, b.parts.size)
                    each(b, parts) { p, mesh ->
                        val job = currentCoroutineContext()
                        val k = learn(mesh, painter, e) { job.ensureActive() }
                        if (k == null) mark(p.key) else { learned.mkdirs(); whole(file(p.key)) { f -> DataOutputStream(f.outputStream().buffered()).use(k::write) }; remember(p.key, k) }
                        _learning.value = Learning(b.id, ++done, b.parts.size)
                    }
                }
            } catch (e: OutOfMemoryError) { /* the next start goes on */ } catch (e: IOException) { } finally { _learning.value = null }
        }
    }

    /** One part after the other; one that can't be read or is too much for the phone is left out, a bundle that went away ends it. */
    private suspend fun each(b: InstalledBundle, parts: List<InstalledPart>, use: suspend (InstalledPart, Mesh) -> Unit) {
        if (parts.isEmpty()) return
        try {
            openBundle(store.brick(b.id)).use { z ->
                val files = z.partFiles.associateBy { it.lowercase() }
                parts.forEach { p ->
                    currentCoroutineContext().ensureActive()
                    if (store.bundles.value.orEmpty().none { it.id == b.id && it.version == b.version }) return
                    val own = "parts/${p.id}.dat"; val job = currentCoroutineContext()
                    try {
                        use(p, readMesh(own, { job.ensureActive() }) { n -> (if (n == own) own else files["parts/$n"] ?: files["p/$n"])?.let(z::open) })
                    } catch (e: CancellationException) { throw e } catch (e: Exception) { failed += p.key } catch (e: OutOfMemoryError) { failed += p.key }
                }
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* removed meanwhile, no room, or damaged: the next start tries again */ }
    }

    private fun mark(key: String) { learned.mkdirs(); nothing(key).createNewFile() }
    /** Either the whole file is there or none. */
    private fun whole(f: File, write: (File) -> Unit) { val t = File(f.path + ".tmp"); write(t); Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING) }

    /** What was learned of parts that no installed bundle has; pictures stay, the collection may show them. */
    private fun tidy() {
        val bundles = store.bundles.value ?: return; val keys = bundles.flatMap { b -> b.parts.map { it.key } }.toSet()
        learned.listFiles().orEmpty().filter { it.name.substringBefore('.') !in keys || it.name.endsWith(".tmp") }.forEach { it.delete() }
        known.keys.retainAll(keys); outlines.keys.retainAll(keys)
        seen.listFiles().orEmpty().filter { f -> bundles.none { it.id == f.name } }.forEach { it.deleteRecursively() }
    }

    /** The five parts that look most like [photo], best first; empty without bundles, or when the phone can't tell. */
    suspend fun find(photo: () -> Photo?): List<BundleMatch> = withContext(Dispatchers.Default) {
        try {
            store.load()
            val all = store.bundles.value.orEmpty().flatMap { b -> b.parts.mapNotNull { p -> outlineOf(p.key)?.let { Candidate(b to p, it, confirmed(b, p)) { knownOf(p.key) } } } }
            if (all.isEmpty()) return@withContext emptyList()
            val e = embedder ?: return@withContext emptyList()
            val s = look(photo() ?: return@withContext emptyList(), e)
            find(s, all).map { (b, p) -> BundleMatch(b, p, picture(p), s.memory) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() } catch (e: OutOfMemoryError) { emptyList() }
    }

    private fun photosOf(b: InstalledBundle, p: InstalledPart) = File(seen, "${b.id}/${p.id}.bin")
    private fun confirmed(b: InstalledBundle, p: InstalledPart): List<FloatArray> {
        val x = photosOf(b, p).takeIf { it.exists() }?.readBytes() ?: return emptyList()
        return List(x.size / WHOLE) { i -> FloatArray(WHOLE) { x[i * WHOLE + it].toFloat() }.also { toLengthOne(it, 0, WHOLE) } }
    }

    /** The user said the photo shows this part: what the model saw in it is kept (not the photo itself), the newest [MAX_SEEN] of a part. */
    suspend fun confirm(m: BundleMatch) = withContext(Dispatchers.IO) {
        val f = photosOf(m.bundle, m.part)
        try {
            val new = ByteArray(WHOLE) { Math.round(m.memory[it] * SPREAD).coerceIn(-127, 127).toByte() }
            val old = if (f.exists()) f.readBytes() else ByteArray(0)
            f.parentFile!!.mkdirs(); whole(f) { it.writeBytes(old.takeLast((MAX_SEEN - 1) * WHOLE).toByteArray() + new) }
        } catch (e: IOException) { /* it is found without this too */ }
    }
}

private const val MAX_SEEN = 8
