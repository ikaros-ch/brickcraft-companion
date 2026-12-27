package app.brickcraft.companion.export

import app.brickcraft.companion.data.ldrawCodeOf
import app.brickcraft.companion.net.PartLine
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** [counts]: whether how many there are is known (the collection) or not (palettes). */
class PaletteToSend(val name: String, val parts: List<PartLine>, val counts: Boolean)

/** The first BrickCraft that reads palettes in a bundle. */
private const val NEEDS = "5.4.0"
private const val MAX_NAME = 140

/** Writes a `.brick` bundle with [palettes], as in BrickCraft's docs/bundles.md. [own]: parts of bundles and the person's own, in small letters: their names are right as they are. */
fun writeBrick(out: OutputStream, id: String, name: String, version: String, palettes: List<PaletteToSend>, ldraw: LdrawNames, own: Set<String> = emptySet()) = ZipOutputStream(out).use { z ->
    fun add(file: String, text: String) { z.putNextEntry(ZipEntry(file)); z.write(text.toByteArray()); z.closeEntry() }
    add("bundle.json", buildJsonObject {
        put("format", 1); put("id", id); put("name", oneLine(name).ifEmpty { "Palettes" }); put("version", version)
        put("about", "Palettes from BrickCraft Companion"); put("brickcraft", NEEDS)
    }.toString())
    val taken = HashSet<String>()
    palettes.filter { it.parts.isNotEmpty() }.forEach { p -> // BrickCraft refuses a palette without parts
        val base = safeFileName(p.name)
        val file = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base $it" }.first { taken.add(it.lowercase()) }
        add("palettes/$file", paletteText(file, p, ldraw, own))
    }
}

/** Studio's palette format: the name, how many parts, -1, then of each part its file, name, colour and count. */
private fun paletteText(name: String, p: PaletteToSend, ldraw: LdrawNames, own: Set<String>): String {
    class Tile(val name: String, var count: Int)
    val tiles = LinkedHashMap<Pair<String, Int?>, Tile>()
    p.parts.forEach { l ->
        val num = oneLine(l.partNum).lowercase().removeSuffix(".dat")
        (if (num in own) listOf(LdrawPart(num)) else ldraw.partsFor(num, oneLine(l.name))).forEach { x ->
            tiles.getOrPut(x.file to (x.color ?: ldrawCodeOf(l.colorName))) { Tile(x.name ?: oneLine(l.name), 0) }.count += l.quantity
        }
    }
    return buildString {
        append("~*$name\n${tiles.size}\n-1\n")
        tiles.forEach { (k, t) ->
            append("0 ${k.first}.dat\n1 ${t.name}\n")
            k.second?.let { append("2 $it\n") }
            if (p.counts) append("4 ${t.count}\n")
        }
    }
}

private fun oneLine(s: String) = s.map { if (it.isISOControl() || it == '\u2028' || it == '\u2029') ' ' else it }.joinToString("").trim()

/** [name] as a file's name that Windows and BrickCraft allow. */
fun safeFileName(name: String): String {
    var s = oneLine(name).map { if (it in "<>:\"/\\|?*") '_' else it }.joinToString("").trimEnd('.', ' ').trim()
    while (s.toByteArray().size > MAX_NAME) s = s.dropLast(if (s.last().isLowSurrogate()) 2 else 1).trimEnd('.', ' ')
    val stem = s.substringBefore('.').trim().lowercase()
    return when {
        s.isEmpty() -> "Palette"
        s.startsWith('.') || stem in setOf("con", "prn", "aux", "nul") || stem.matches(Regex("(com|lpt)\\d")) -> "_$s"
        else -> s
    }
}
