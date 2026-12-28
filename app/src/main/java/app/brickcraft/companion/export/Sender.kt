package app.brickcraft.companion.export

import android.content.Context
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.PaletteSummary
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** A `.brick` ready to be saved or shared. [needs]: the bundles some of its parts are from. [together]: it has all [palettes], not just the one that was asked for. */
data class SendFile(val path: String, val palettes: List<String>, val needs: List<String>, val together: Boolean)

/**
 * Makes the `.brick` files for the PC. Sending something again replaces what the PC has of it, so ids stay the same and the version rises.
 * Of two palettes with one name BrickCraft lists the one whose bundle's id comes first, however old. So "all" sorts before "p…", and a palette
 * that went with all others the last time goes with them again.
 */
class Sender(
    private val context: Context, private val repo: CollectionRepository,
    /** Every part of the installed bundles, with its bundle's name. */
    private val bundleParts: () -> List<Pair<String, String>>,
    /** The colour a bundle gives a part, for lines that have none. */
    private val colorOf: (String) -> String = { "" }, private val now: () -> Long = System::currentTimeMillis,
) {
    private val prefs = context.getSharedPreferences("send", Context.MODE_PRIVATE)
    private val ldraw by lazy { LdrawNames.load(context) }
    /** Keeps the bundles of two phones apart. */
    private val phone: String get() = prefs.getString("phone", null) ?: UUID.randomUUID().toString().take(8).also { prefs.edit().putString("phone", it).apply() }

    suspend fun collection(user: String, parts: List<PartLine>): SendFile = "$user's collection".let { make("collection", it, listOf(PaletteToSend(it, parts, counts = true)), false) }

    suspend fun palettes(): SendFile =
        make("all", "My palettes", repo.palettes().first().map { PaletteToSend(it.name, repo.paletteParts(it.id).first(), counts = false) }, true)

    suspend fun palette(p: PaletteSummary): SendFile =
        if (p.name.lowercase() in prefs.getStringSet("together", null).orEmpty()) palettes()
        else make("p" + hash(p.name.lowercase()), p.name, listOf(PaletteToSend(p.name, repo.paletteParts(p.id).first(), counts = false)), false)

    /** [f] was saved or shared. */
    fun sent(f: SendFile) { if (f.together) prefs.edit().putStringSet("together", f.palettes.map { it.lowercase() }.toSet()).apply() }

    private suspend fun make(what: String, name: String, palettes: List<PaletteToSend>, together: Boolean) = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "send"); val time = now()
        // Each in a folder of its own, by its time: the one before may still be on its way to another app.
        dir.listFiles().orEmpty().filter { time - (it.name.toLongOrNull() ?: 0) > 2 * 3_600_000 }.forEach { it.deleteRecursively() }
        val own = File(dir, "$time").apply { mkdirs() }
        val version = SimpleDateFormat("yyyy.M.d.HHmmss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(time))
        val fromBundles = bundleParts(); val asIs = fromBundles.mapTo(HashSet()) { it.first.lowercase() }
        repo.customParts().first().mapTo(asIs) { it.file.lowercase().removeSuffix(".dat") }
        val file = File(own, safeFileName(name) + ".brick")
        file.outputStream().buffered().use { writeBrick(it, "companion-$phone-$what", name, version, palettes.map(::coloured), ldraw, asIs) }
        val full = palettes.filter { it.parts.isNotEmpty() }
        val parts = full.flatMapTo(HashSet()) { p -> p.parts.map { it.partNum.lowercase() } }
        SendFile(file.absolutePath, full.map { it.name }, fromBundles.filter { it.first.lowercase() in parts }.map { it.second }.distinct(), together)
    }

    private fun coloured(p: PaletteToSend) =
        PaletteToSend(p.name, p.parts.map { if (it.colorName.isBlank()) it.copy(colorName = colorOf(it.partNum)) else it }, p.counts)

    private fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(4).joinToString("") { "%02x".format(it) }
}
