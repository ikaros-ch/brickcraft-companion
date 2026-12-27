package app.brickcraft.companion.bundle

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** Why a `.brick` can't be used, in words for the user: "it has no bundle.json, …". */
class BadBundleException(message: String) : Exception(message)

data class BundleInfo(val id: String, val name: String, val version: String, val author: String, val about: String, val page: String)

/** A part of a bundle; [id] is its file name without ".dat". */
data class BundlePart(val id: String, val name: String)

/** [color] is an LDraw code; null when the palette doesn't say. */
data class PaletteEntry(val part: String, val name: String, val color: Int?, val quantity: Int?)
data class BundlePalette(val name: String, val parts: List<PaletteEntry>)

/** The same limits as BrickCraft on the PC. */
data class BundleLimits(val files: Int = 50_000, val file: Long = 256L shl 20, val all: Long = 2L shl 30)

/** A `.brick` that was opened and checked: everything that can be wrong with it was found before a file is written. */
class BundleFile internal constructor(private val zip: ZipFile, private val files: Map<String, ZipEntry>, private val limits: BundleLimits) : Closeable {
    val info: BundleInfo = readInfo(text("bundle.json"))
    val parts: List<BundlePart>
    val palettes: List<BundlePalette>

    init {
        val english = if ("part-extras.txt" in files) readNames(text("part-extras.txt")) else emptyMap()
        parts = files.keys.filter { it.startsWith("parts/") && it.count { c -> c == '/' } == 1 }.map { n ->
            val id = n.removePrefix("parts/").dropLast(4)
            val head = open(n).use { s -> val b = ByteArray(1000); var k = 0; while (k < b.size) { val r = s.read(b, k, b.size - k); if (r < 0) break; k += r }; String(b, 0, k, Charsets.UTF_8) }
            val own = head.lines().take(2).map { it.take(200) }
                .map { it.removePrefix("\uFEFF").trim().removePrefix("0").trim() }.firstOrNull { !it.startsWith("FILE ") }.orEmpty()
            BundlePart(id, english[id.lowercase()] ?: english[own.lowercase()] ?: own.ifBlank { id })
        }.sortedBy { it.id }
        palettes = files.keys.filter { it.startsWith("palettes/") }.map { n ->
            BundlePalette(n.removePrefix("palettes/"), readPalette(text(n)).ifEmpty { throw BadBundleException("its $n isn't a palette: no part is listed in it") })
        }
    }

    /** The files of the parts themselves, with those they are made of. */
    val partFiles: List<String> get() = files.keys.filter { it.startsWith("parts/") || it.startsWith("p/") }

    /** Stops at the limit whatever size the zip claims. */
    fun open(name: String): InputStream {
        val s = zip.getInputStream(files[name] ?: files[anyCase[name.lowercase()]] ?: throw BadBundleException("$name is missing"))
        return object : InputStream() {
            private var n = 0L
            private fun count(k: Int) = k.also { if (it > 0) { n += it; if (n > limits.file) throw BadBundleException("$name is bigger than ${limits.file shr 20} MB") } }
            override fun read(): Int { val c = s.read(); if (c >= 0) count(1); return c }
            override fun read(b: ByteArray, off: Int, len: Int) = count(s.read(b, off, len))
            override fun close() = s.close()
        }
    }

    /** What is read as a whole: a few MB at most, or a small zip could fill the phone's memory. */
    private fun text(name: String): String {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(1 shl 14)
        open(name).use { s -> while (true) { val k = s.read(b); if (k < 0) break; out.write(b, 0, k); if (out.size() > MAX_TEXT) throw BadBundleException("its $name is too long") } }
        return out.toString("UTF-8").removePrefix("\uFEFF")
    }

    /** Changes with any file that parts are made of. */
    val piecesKey: String by lazy { partFiles.sorted().joinToString("\n") { "$it ${files.getValue(it).crc}" } }
    private val anyCase by lazy { files.keys.associateBy { it.lowercase() } }

    override fun close() = zip.close()
}

private const val MAX_TEXT = 4 shl 20

fun openBundle(file: File, limits: BundleLimits = BundleLimits()): BundleFile {
    val zip = try { ZipFile(file) } catch (e: IOException) { throw BadBundleException("it is not a .brick file (a zip)") }
    try {
        if (zip.size() > limits.files) throw BadBundleException("it has more than ${limits.files} files")
        val all = zip.entries().toList()
        if (all.sumOf { maxOf(0, it.size) } > limits.all) throw BadBundleException("it unpacks to more than ${limits.all shr 30} GB")
        if (all.any { it.size > limits.file }) throw BadBundleException("it has a file bigger than ${limits.file shr 20} MB")
        val named = all.map { it.name.replace('\\', '/') to it }
        // Zipping a folder often puts everything under that folder's name.
        val top = named.map { it.first }.filter { it == "bundle.json" || it.endsWith("/bundle.json") && it.count { c -> c == '/' } == 1 }
            .minByOrNull { it.length }?.removeSuffix("bundle.json") ?: throw BadBundleException("it has no bundle.json, so it isn't a BrickCraft bundle")
        val files = LinkedHashMap<String, ZipEntry>(); val seen = HashSet<String>()
        for ((full, e) in named) {
            if (!safeName(full.removeSuffix("/"))) throw BadBundleException("it has a file whose name isn't allowed: $full")
            if (!full.startsWith(top) || e.isDirectory || full.endsWith("/")) continue
            val rel = full.removePrefix(top)
            if (rel.split('/').any { it.startsWith('.') }) continue
            val n = if ('/' in rel) rel.substringBefore('/').lowercase() + "/" + rel.substringAfter('/') else rel
            if (!seen.add(n.lowercase())) throw BadBundleException("it has $n twice")
            if (isUsed(n)) files[n] = e
        }
        return BundleFile(zip, files, limits)
    } catch (e: OutOfMemoryError) {
        zip.close(); throw BadBundleException("it is too big for this phone")
    } catch (e: Exception) {
        zip.close()
        throw if (e is IOException || e is IllegalArgumentException) BadBundleException("it is damaged") else e
    }
}

/** The app leaves out what only the PC needs: connections, collisions, cables. */
private fun isUsed(n: String): Boolean {
    val top = n.substringBefore('/', ""); val rest = n.substringAfter('/')
    return when (top) {
        "" -> n == "bundle.json" || n == "part-extras.txt"
        "parts", "p" -> n.endsWith(".dat", true) && rest.count { it == '/' } <= 2
        "palettes" -> '/' !in rest
        else -> false
    }
}

private val DEVICE = Regex("(con|prn|aux|nul|com\\d|lpt\\d)", RegexOption.IGNORE_CASE)
private fun safeName(name: String) = name.split('/').all { p ->
    p.isNotEmpty() && p.length <= 150 && !p.startsWith(' ') && !p.endsWith('.') && !p.endsWith(' ') &&
        !DEVICE.matches(p.substringBefore('.').trim()) && p.none { it.isISOControl() || it in "<>:\"|?*\\" }
}

private val ID = Regex("[a-z0-9][a-z0-9-]{0,39}")
internal fun readInfo(text: String): BundleInfo {
    val o = try { Json.parseToJsonElement(text) as? JsonObject } catch (e: IllegalArgumentException) { null } ?: throw BadBundleException("its bundle.json can't be read")
    fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty().trim()
    when ((o["format"] as? JsonPrimitive)?.intOrNull) {
        1 -> {}
        null -> throw BadBundleException("its bundle.json has no \"format\": 1")
        else -> throw BadBundleException("it was made for a newer version of this app")
    }
    val i = BundleInfo(s("id"), s("name"), s("version"), s("author"), s("about"), s("page"))
    if (!ID.matches(i.id) || i.id == "mine") throw BadBundleException("\"${i.id}\" can't be a bundle's id")
    if (i.name.isEmpty() || i.version.isEmpty()) throw BadBundleException("its bundle.json needs a name and a version")
    return i
}

/** The English names in part-extras.txt, by the part's file name or description in small letters. */
internal fun readNames(text: String): Map<String, String> = text.lineSequence().map { it.trim() }.filter { it.startsWith("name ") && '=' in it }
    .associate { l -> l.removePrefix("name ").substringBefore('=').trim().lowercase() to l.substringAfter('=').trim() }.filterValues { it.isNotEmpty() }

/** Studio's palette format: after three lines, `0` file, `1` name, `2` colour and `4` count of each part. */
internal fun readPalette(text: String): List<PaletteEntry> {
    val out = ArrayList<PaletteEntry>()
    for (l in text.lineSequence().drop(3)) {
        val v = l.trim().drop(1).trim(); val last = out.lastOrNull()
        when {
            l.startsWith("0 ") && v.endsWith(".dat", true) -> out += PaletteEntry(v.dropLast(4), v.dropLast(4), null, null)
            last == null -> {}
            l.startsWith("1 ") -> out[out.lastIndex] = last.copy(name = v)
            l.startsWith("2 ") -> out[out.lastIndex] = last.copy(color = v.toIntOrNull())
            l.startsWith("4 ") -> out[out.lastIndex] = last.copy(quantity = v.toIntOrNull())
        }
    }
    return out
}
