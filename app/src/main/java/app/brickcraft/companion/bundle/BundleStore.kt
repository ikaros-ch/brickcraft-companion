package app.brickcraft.companion.bundle

import app.brickcraft.companion.data.ldrawColors
import app.brickcraft.companion.recog.partKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** [key] names the part's 3D file by what is in it, see [partKey]. */
@Serializable data class InstalledPart(val id: String, val name: String, val key: String)
@Serializable data class InstalledPalettePart(val part: String, val name: String, val color: Int? = null, val quantity: Int? = null)
@Serializable data class InstalledPalette(val name: String, val parts: List<InstalledPalettePart>)

/** [source] is where newer versions are found; empty for a file from the phone. */
@Serializable data class InstalledBundle(
    val id: String, val name: String, val version: String, val author: String, val about: String, val page: String, val source: String,
    val parts: List<InstalledPart>, val palettes: List<InstalledPalette>,
)

/** The bundles on this phone: each in a folder of [dir] with its `.brick` as it came and a list of what is in it. */
class BundleStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val _bundles = MutableStateFlow<List<InstalledBundle>?>(null)
    /** Null until [load] has read them. */
    val bundles: StateFlow<List<InstalledBundle>?> = _bundles.asStateFlow()

    fun brick(id: String) = File(dir, "$id/bundle.brick")

    suspend fun load() = withContext(Dispatchers.IO) { lock.withLock { if (_bundles.value == null) _bundles.value = read() } }

    private fun read(): List<InstalledBundle> {
        dir.listFiles().orEmpty().filter { it.name.endsWith(".new") || it.name.endsWith(".old") }.forEach { left ->
            // The app was closed in the middle of an update: the old one goes back unless the new one is in its place.
            val place = File(dir, left.name.dropLast(4))
            if (left.name.endsWith(".old") && !place.exists()) left.renameTo(place) else left.deleteRecursively()
        }
        // Without its list or its .brick it is what a removal that was cut off left behind.
        dir.listFiles().orEmpty().filter { !File(it, "bundle.brick").exists() || !File(it, "bundle.json").exists() }.forEach { it.deleteRecursively() }
        return dir.listFiles().orEmpty().mapNotNull { f ->
            try { json.decodeFromString<InstalledBundle>(File(f, "bundle.json").readText()) } catch (e: IOException) { null } catch (e: IllegalArgumentException) { null }
        }.sortedBy { it.name.lowercase() }
    }

    /**
     * Checks [file] and puts it in place of the version that is there, if any. [file] is moved or left; the caller deletes it.
     * @throws BadBundleException when it can't be used; nothing has changed then.
     */
    suspend fun install(file: File, source: String = ""): InstalledBundle = withContext(Dispatchers.IO) {
        lock.withLock {
            val b = openBundle(file).use { b ->
                InstalledBundle(
                    b.info.id, b.info.name, b.info.version, b.info.author, b.info.about, b.info.page, source,
                    try { b.parts.map { p -> InstalledPart(p.id, p.name, b.open("parts/${p.id}.dat").use { partKey(it) { b.piecesKey } }) } } catch (e: IOException) { throw BadBundleException("it is damaged") },
                    b.palettes.map { p -> InstalledPalette(p.name, p.parts.map { InstalledPalettePart(it.part, it.name, it.color, it.quantity) }) },
                )
            }
            val new = File(dir, "${b.id}.new"); val place = File(dir, b.id); val old = File(dir, "${b.id}.old")
            new.deleteRecursively(); old.deleteRecursively(); new.mkdirs()
            try {
                val brick = File(new, "bundle.brick")
                if (!file.renameTo(brick)) file.copyTo(brick)
                File(new, "bundle.json").writeText(json.encodeToString(InstalledBundle.serializer(), b))
                if (place.exists() && !place.renameTo(old)) throw IOException("in use")
                if (!new.renameTo(place)) { old.renameTo(place); throw IOException("in use") }
            } catch (e: IOException) {
                new.deleteRecursively(); throw BadBundleException("there may not be enough room on the phone")
            }
            old.deleteRecursively()
            _bundles.value = read()
            b
        }
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) { lock.withLock { File(dir, id).deleteRecursively(); _bundles.value = read() } }
}

/** The colour that the bundles' palettes give [partId], by the app's name for it; "" when none does. */
fun bundleColor(bundles: List<InstalledBundle>, partId: String): String =
    bundles.asSequence().flatMap { it.palettes }.flatMap { it.parts }
        .filter { it.part.equals(partId, ignoreCase = true) }.firstNotNullOfOrNull { e -> e.color?.let { ldrawColors[it] } }?.name.orEmpty()

/** The bundles' parts that match what was typed: number or name, all words, best first. */
fun searchParts(bundles: List<InstalledBundle>, query: String): List<Pair<InstalledBundle, InstalledPart>> {
    val q = query.trim().lowercase().removeSuffix(".dat"); val words = q.split(' ', '-', '_').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return bundles.flatMap { b -> b.parts.map { b to it } }
        .filter { (_, p) -> val t = "${p.id} ${p.name}".lowercase(); words.all { it in t } }
        .sortedBy { (_, p) -> val n = p.name.lowercase(); when { p.id.lowercase() == q || n == q -> 0; n.startsWith(q) -> 1; else -> 2 } }
}
