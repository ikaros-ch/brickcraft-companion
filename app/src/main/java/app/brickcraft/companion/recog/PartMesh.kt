package app.brickcraft.companion.recog

import app.brickcraft.companion.data.ldrawColors
import java.io.InputStream
import kotlin.math.max

/** The triangles of a part: 9 numbers each in [xyz], a colour each in [rgb] (0xRRGGBB, with [CLEAR] when see-through). */
class Mesh(val xyz: FloatArray, val rgb: IntArray) { val size get() = rgb.size }

const val CLEAR = 1 shl 24
/** What a part without a colour of its own is drawn in. */
private const val PLAIN = 0x9BA3A8
private const val MAX_TRIANGLES = 1_500_000
private const val MAX_DEPTH = 12
private const val MAX_FILES = 5_000
/** Bytes read for one part, all its files together; the biggest real ones have 8 million. */
private const val MAX_READ = 60_000_000L

/**
 * Reads an LDraw file and the files it is made of. [open] gives a file by its name ("lamp.dat", "s/lamp.dat"), or null:
 * a part made of LDraw's own pieces, which bundles leave out, is drawn without them. Lines that make no sense are skipped, and so is what is over the limits. [goOn] stops it by throwing.
 */
fun readMesh(name: String, goOn: () -> Unit = {}, open: (String) -> InputStream?): Mesh {
    var left = MAX_READ; var lines = 0
    var xyz = FloatArray(9 * 4096); var rgb = IntArray(4096); var n = 0; var files = 0
    fun add(m: FloatArray?, p: FloatArray, a: Int, b: Int, c: Int, color: Int) {
        if (n == MAX_TRIANGLES) return
        if (n == rgb.size) { rgb = rgb.copyOf(n * 2); xyz = xyz.copyOf(n * 18) }
        var o = n * 9
        for (v in intArrayOf(a, b, c)) {
            val x = p[v * 3]; val y = p[v * 3 + 1]; val z = p[v * 3 + 2]
            if (m == null) { xyz[o++] = x; xyz[o++] = y; xyz[o++] = z }
            else for (r in 0..2) xyz[o++] = m[r] + m[3 + r * 3] * x + m[4 + r * 3] * y + m[5 + r * 3] * z
        }
        for (i in n * 9 until n * 9 + 9) if (!(kotlin.math.abs(xyz[i]) < 1e6f)) return // also not-a-number
        rgb[n++] = color
    }
    fun read(file: String, m: FloatArray?, color: Int, depth: Int) {
        if (depth > MAX_DEPTH || ++files > MAX_FILES || n == MAX_TRIANGLES) return
        val s = open(file) ?: return
        val p = FloatArray(12)
        s.use {
            val r = Lines(it)
            while (true) {
                val before = r.count; if (!r.next()) break
                left -= r.count - before; if (left < 0) return
                if (++lines and 1023 == 0) goOn()
                val kind = r.kind; if (kind == 0) continue
                val c = colorOf(r.word() ?: continue, color)
                var ok = true
                for (i in 0 until if (kind == 3) 9 else 12) { p[i] = r.number(); if (p[i].isNaN()) { ok = false; break } }
                if (!ok) continue
                when (kind) {
                    3 -> add(m, p, 0, 1, 2, c)
                    4 -> { add(m, p, 0, 1, 2, c); add(m, p, 0, 2, 3, c) }
                    else -> read(r.rest().replace('\\', '/').lowercase(), times(m, p), c, depth + 1)
                }
            }
        }
    }
    read(name, null, PLAIN, 0)
    return Mesh(xyz.copyOf(n * 9), rgb.copyOf(n))
}

/** Reads lines in blocks and numbers straight from the bytes: parts have megabytes of them, and making texts of all that takes a phone minutes. At most 1000 bytes of a line are kept. */
private class Lines(private val from: InputStream) {
    private val block = ByteArray(1 shl 16); private var at = 0; private var end = 0
    private val line = ByteArray(1000); private var n = 0; private var i = 0
    /** Bytes read so far. */
    var count = 0L; private set
    /** The type of the line when it is 1, 3 or 4, else 0. */
    var kind = 0; private set

    /** Goes to the next line; false when there is none. */
    fun next(): Boolean {
        n = 0; i = 1; kind = 0; var wanted = true; val start = count
        while (true) {
            if (at == end) { at = 0; end = max(0, from.read(block)); if (end == 0) { if (count == start) return false; break } }
            val c = block[at++].toInt(); count++
            if (c == 10) break
            if (n == 0 && wanted) { if (c in 0..32) continue; wanted = c == 49 || c == 51 || c == 52 }
            if (wanted && n < line.size) line[n++] = c.toByte()
            if (count - start == 1L shl 20) break // the rest counts as another line, so that the limit is noticed
        }
        if (n > 1 && line[1] in 0..32) kind = line[0] - 48
        return true
    }

    private fun skip() { while (i < n && line[i] in 0..32) i++ }
    fun word(): String? { skip(); val s = i; while (i < n && line[i] !in 0..32) i++; return if (i == s) null else String(line, s, i - s) }
    fun rest(): String = String(line, i, n - i).trim()

    /** Not-a-number when there is none. */
    fun number(): Float {
        skip(); val s = i; var m = 0L; var digits = 0; var after = -1
        val minus = i < n && line[i].toInt() == 45; if (minus) i++
        while (i < n && line[i] !in 0..32) {
            val c = line[i].toInt()
            if (c == 46 && after < 0) after = 0
            else if (c in 48..57 && digits < 15) { m = m * 10 + (c - 48); digits++; if (after >= 0) after++ }
            else { i = s; return word()?.toFloatOrNull() ?: Float.NaN } // 1e-5 and the like
            i++
        }
        if (digits == 0) return Float.NaN
        val v = if (after > 0) m / TENS[after] else m.toDouble()
        return (if (minus) -v else v).toFloat()
    }

    private companion object { val TENS = DoubleArray(16).also { it[0] = 1.0; for (k in 1..15) it[k] = it[k - 1] * 10 } }
}

/** Place inside a place: a line of type 1 gives x y z, then the rows of its matrix. */
private fun times(m: FloatArray?, k: FloatArray): FloatArray {
    if (m == null) return k.copyOf()
    val o = FloatArray(12)
    for (r in 0..2) {
        val a = m[3 + r * 3]; val b = m[4 + r * 3]; val c = m[5 + r * 3]
        o[r] = m[r] + a * k[0] + b * k[1] + c * k[2]
        for (q in 0..2) o[3 + r * 3 + q] = a * k[3 + q] + b * k[6 + q] + c * k[9 + q]
    }
    return o
}

/** 16 is the colour of the part around it; 0x2RRGGBB is a colour by itself, 0x3RRGGBB a see-through one. */
private fun colorOf(code: String, around: Int): Int {
    if (code.startsWith("0x", true)) return code.drop(2).toLongOrNull(16)?.let { (it and 0xFFFFFF).toInt() or if (it shr 24 == 3L) CLEAR else 0 } ?: around
    val c = code.toIntOrNull() ?: return around
    return if (c == 16 || c == 24) around else ldrawColors[c]?.let { it.rgb or if (it.clear) CLEAR else 0 } ?: PLAIN
}
