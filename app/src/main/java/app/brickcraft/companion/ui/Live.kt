package app.brickcraft.companion.ui

import app.brickcraft.companion.net.Match
import app.brickcraft.companion.recog.BundleMatch
import kotlin.math.abs
import kotlin.math.max

/** What the live circle sees right now. [name] is null while the part isn't known; [color] is "" when there is no colour to tell. */
data class LiveGuess(
    val name: String? = null, val color: String = "", val looking: Boolean = false,
    val lego: List<Match> = emptyList(), val bundle: List<BundleMatch> = emptyList(), val offline: Boolean = false,
    val jpeg: ByteArray? = null, val sample: IntArray? = null,
)

/** The circle's width, as a share of the camera picture's shorter side. */
const val CIRCLE = 0.66f
/** The side of the small picture that tells whether the view moved or anything is there. */
const val THUMB = 16

/** How different two small pictures are: the mean difference of their colour channels, 0..255. */
fun difference(a: IntArray, b: IntArray): Int {
    var s = 0
    for (i in a.indices) for (c in 0..2) s += abs((a[i] shr (8 * c) and 255) - (b[i] shr (8 * c) and 255))
    return s / (a.size * 3)
}

/** The middle colour of the picture's outer ring of pixels: the table or cloth. */
private fun background(p: IntArray, side: Int): IntArray {
    val edge = (0 until side).flatMap { listOf(it, (side - 1) * side + it, it * side, it * side + side - 1) }
    return IntArray(3) { c -> edge.map { p[it] shr (16 - 8 * c) and 255 }.sorted()[edge.size / 2] }
}

private fun stands(argb: Int, back: IntArray) = (0..2).maxOf { abs((argb shr (16 - 8 * it) and 255) - back[it]) } > 40

/** The pixels of a [side] x [side] picture that don't look like its background. */
fun foreground(p: IntArray, side: Int): IntArray {
    val back = background(p, side)
    return p.filter { stands(it, back) }.toIntArray()
}

/** Something lies in the picture: not just an even table, or darkness. */
fun somethingThere(p: IntArray, side: Int = THUMB) = foreground(p, side).size >= max(4, p.size / 40)

/** Says when a new look is worth it: the view holds still, something is there and it isn't what was looked at last. */
class SteadyGate {
    private var last: IntArray? = null
    private var looked: IntArray? = null

    /** True when the view differs from what was last looked at, so what was said about that is out of date. */
    fun changed(t: IntArray) = looked?.let { difference(it, t) > CHANGED } ?: false

    fun offer(t: IntArray): Boolean {
        val still = last?.let { difference(it, t) <= STILL } ?: false
        last = t
        if (changed(t)) looked = null
        return still && looked == null && somethingThere(t)
    }

    fun done(t: IntArray) { looked = t }
    fun reset() { last = null; looked = null }

    private companion object { const val STILL = 8; const val CHANGED = 14 }
}
