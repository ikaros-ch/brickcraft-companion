package app.brickcraft.companion.recog

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Pixels 0xRRGGBB (what is above is ignored), row by row. */
class Photo(val rgb: IntArray, val width: Int, val height: Int)

/**
 * The part of [photo] for the model: 3 x [SIDE] x [SIDE], 0..1. An even background around the part is cut off, and the rest
 * is made square with the background's colour, since the parts were learned filling their picture.
 */
fun prepare(photo: Photo): FloatArray {
    val w = photo.width; val h = photo.height; val p = photo.rgb
    fun ch(i: Int, c: Int) = p[i] shr (16 - 8 * c) and 255
    val edge = (0 until w).flatMap { listOf(it, (h - 1) * w + it) } + (0 until h).flatMap { listOf(it * w, it * w + w - 1) }
    val back = IntArray(3) { c -> edge.map { ch(it, c) }.sorted()[edge.size / 2] }
    val far = if (back.average() > 150) 38 else 95 // dark cloth is less even than paper
    val rows = IntArray(h); val cols = IntArray(w)
    for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; if ((0..2).any { abs(ch(i, it) - back[it]) > far }) { rows[y]++; cols[x]++ } }
    val ys = rows.indices.filter { rows[it] > 0.012 * w }; val xs = cols.indices.filter { cols[it] > 0.012 * h }
    var x0 = 0; var y0 = 0; var x1 = w; var y1 = h
    if (xs.isNotEmpty() && ys.isNotEmpty()) {
        val g = (0.05 * max(w, h)).toInt()
        x0 = max(0, xs.first() - g); y0 = max(0, ys.first() - g); x1 = min(w, xs.last() + g); y1 = min(h, ys.last() + g)
    }
    val side = max(x1 - x0, y1 - y0); val left = x0 - (side - (x1 - x0)) / 2; val top = y0 - (side - (y1 - y0)) / 2
    val mid = FloatArray(3 * side * SIDE); val wide = weights(side)
    for (y in 0 until side) {
        val inY = y + top in y0 until y1
        for (x in 0 until SIDE) for (c in 0..2) {
            var s = 0f
            wide[x].let { (from, k) -> for (j in k.indices) { val q = from + j + left; s += k[j] * if (inY && q in x0 until x1) ch((y + top) * w + q, c) else back[c] } }
            mid[(y * SIDE + x) * 3 + c] = s
        }
    }
    return FloatArray(3 * SIDE * SIDE) { i ->
        val c = i / (SIDE * SIDE); val y = i / SIDE % SIDE; val x = i % SIDE; val (from, k) = wide[y]; var s = 0f
        for (j in k.indices) s += k[j] * mid[((from + j) * SIDE + x) * 3 + c]
        (s / 255).coerceIn(0f, 1f)
    }
}

/** For each of the [SIDE] new pixels of a row of [n]: the first old pixel it is made of, and how much each counts (Lanczos, which keeps small print sharp). */
private fun weights(n: Int): List<Pair<Int, FloatArray>> {
    val step = n.toDouble() / SIDE; val scale = max(1.0, step)
    fun sinc(x: Double) = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
    return List(SIDE) { i ->
        val mid = (i + 0.5) * step; val a = max(0, floor(mid - 3 * scale).toInt()); val b = min(n, ceil(mid + 3 * scale).toInt())
        val k = DoubleArray(b - a) { val x = (a + it + 0.5 - mid) / scale; if (abs(x) < 3) sinc(x) * sinc(x / 3) else 0.0 }; val s = k.sum()
        a to FloatArray(k.size) { (k[it] / s).toFloat() }
    }
}

/** The four quarter turns of a square picture: a part on a table lies any way round. */
internal fun turns(x: FloatArray): FloatArray {
    val n = SIDE * SIDE; val out = FloatArray(4 * 3 * n); x.copyInto(out)
    for (t in 1..3) for (c in 0..2) { val a = ((t - 1) * 3 + c) * n; val b = (t * 3 + c) * n; for (y in 0 until SIDE) for (q in 0 until SIDE) out[b + y * SIDE + q] = out[a + q * SIDE + SIDE - 1 - y] }
    return out
}
