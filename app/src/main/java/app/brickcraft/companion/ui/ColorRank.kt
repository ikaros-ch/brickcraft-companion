package app.brickcraft.companion.ui

import app.brickcraft.companion.net.PartColor
import kotlin.math.cbrt
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Colour suggestions for a part, best first.
 *
 * Each pixel of the photo's [sample] votes for the nearest of the colours the part is made in ([known]; the
 * common LEGO colours when the part is unknown). How common a colour is (sets that have it) adds a bonus worth
 * at most [COMMON_WEIGHT] of the vote, so a clear photo wins and a close call goes to the usual colour.
 * Near-white grey pixels are the table; if nothing else is left the part is White when it comes in White.
 * Without a photo the most common colour comes first.
 */
fun rankColors(sample: IntArray?, known: List<PartColor>): List<ColorOption> {
    val byName = commonColors.associateBy { it.name.lowercase() }
    val candidates = if (known.isEmpty()) commonColors.map { PartColor(it.name, it.rgb, 0) }
    else known.filterNot { it.name.startsWith("[") }.map { if (it.rgb == null) it.copy(rgb = byName[it.name.lowercase()]?.rgb) else it }
    if (candidates.isEmpty()) return emptyList()

    val votes = IntArray(candidates.size)
    var total = 0
    if (sample != null) {
        val labs = candidates.map { c -> c.rgb?.let(::lab) }
        var table = 0
        for (p in sample) {
            if (isTable(p)) { table++; continue }
            val l = lab(p and 0xFFFFFF)
            var best = -1; var bestD = MAX_DISTANCE
            labs.forEachIndexed { i, c -> if (c != null) { val d = distance(l, c); if (d < bestD) { bestD = d; best = i } } }
            if (best >= 0) { votes[best]++; total++ }
        }
        if (total == 0 && table > 0) {
            val white = candidates.indexOfFirst { it.name.equals("White", ignoreCase = true) }
            if (white >= 0) { votes[white] = table; total = table }
        }
    }
    val most = candidates.maxOf { it.sets }
    fun score(i: Int): Double {
        val share = if (total > 0) votes[i].toDouble() / total else 0.0
        val common = if (most > 0) ln(1.0 + candidates[i].sets) / ln(1.0 + most) else 0.0
        return share + COMMON_WEIGHT * common
    }
    return candidates.indices.sortedByDescending(::score) // stable: equal scores keep the given order
        .map { i -> candidates[i].let { ColorOption(it.name, it.rgb, if (known.isEmpty()) null else "in ${it.sets} sets") } }
}

private const val COMMON_WEIGHT = 0.3
/** Pixels farther than this (CIE76) from every candidate are shadows, glare or other things: they don't vote. */
private const val MAX_DISTANCE = 45.0

/** Bright and nearly grey: the white table or paper the part lies on. */
private fun isTable(argb: Int): Boolean {
    val r = argb shr 16 and 255; val g = argb shr 8 and 255; val b = argb and 255
    val hi = max(r, max(g, b)); val lo = min(r, min(g, b))
    return hi > 224 && (hi - lo) < 0.12 * hi
}

private fun distance(a: DoubleArray, b: DoubleArray): Double {
    val dl = a[0] - b[0]; val da = a[1] - b[1]; val db = a[2] - b[2]
    return sqrt(dl * dl + da * da + db * db)
}

/** sRGB 0xRRGGBB to CIE L*a*b* (D65), where distances roughly match what the eye sees. */
private fun lab(rgb: Int): DoubleArray {
    fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
    val r = lin(rgb shr 16 and 255); val g = lin(rgb shr 8 and 255); val b = lin(rgb and 255)
    val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
    val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
    val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
    fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
    val fx = f(x); val fy = f(y); val fz = f(z)
    return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
}
