package app.brickcraft.companion.recog

/** What the model says about a photo: its four quarter turns. */
class Seen internal constructor(internal val f: Features) {
    /** The photo as it was taken, to remember it by once the user says which part it is. */
    val memory: FloatArray get() = f.whole.copyOf(WHOLE)
}

/** A part that can be found: from its 3D model, [whole] as in [Known], and photos of it that the user confirmed. [known] is asked for the most similar ones only. */
class Candidate<T>(val part: T, val whole: ByteArray, val photos: List<FloatArray>, val known: () -> Known?) {
    constructor(part: T, known: Known, photos: List<FloatArray> = emptyList()) : this(part, known.whole, photos, { known })
}

fun look(photo: Photo, embedder: Embedder) = Seen(embedder.embed(turns(prepare(photo)), 4))

private const val SHORTLIST = 25
private const val BEST_VIEWS = 4
private const val AREAS_WEIGH = 2f

/**
 * The parts that look most like the photo, best first. First whole pictures are compared; for the [SHORTLIST] best of them
 * it is then checked how well each area of the drawing is found somewhere in the photo.
 */
fun <T> find(seen: Seen, among: List<Candidate<T>>, count: Int = 5): List<T> {
    class Row(val c: Candidate<T>, val sim: FloatArray, var score: Float)
    val rows = among.map { c ->
        val sim = FloatArray(VIEWS * 4) { 0f }
        for (v in 0 until VIEWS) compare(c.whole, v, seen.f.whole, sim)
        val all = sim + FloatArray(c.photos.size * 4) { dot(c.photos[it / 4], 0, seen.f.whole, it % 4 * WHOLE) }
        all.sort(); Row(c, sim, all.takeLast(5).average().toFloat())
    }.sortedByDescending { it.score }.take(maxOf(SHORTLIST, count))
    rows.forEach { r ->
        val known = r.c.known() ?: return@forEach
        r.score += AREAS_WEIGH * r.sim.indices.sortedByDescending { r.sim[it] }.take(BEST_VIEWS).maxOf { areasFound(known, it / 4, seen.f.areas, it % 4) }
    }
    return rows.sortedByDescending { it.score }.take(count).map { it.c.part }
}

/** View [v] of a part against the photo's four turns. */
private fun compare(whole: ByteArray, v: Int, photo: FloatArray, sim: FloatArray) {
    var l = 0f; for (k in 0 until WHOLE) { val b = whole[v * WHOLE + k].toFloat(); l += b * b }
    l = kotlin.math.sqrt(l) + 1e-6f
    for (t in 0..3) { var s = 0f; for (k in 0 until WHOLE) s += whole[v * WHOLE + k] * photo[t * WHOLE + k]; sim[v * 4 + t] = s / l }
}

private fun dot(a: FloatArray, i: Int, b: FloatArray, j: Int): Float { var s = 0f; for (k in 0 until WHOLE) s += a[i + k] * b[j + k]; return s }

/** How well the areas of a drawing are found in the photo, at most 1. */
private fun areasFound(k: Known, view: Int, photo: FloatArray, turn: Int): Float {
    val a = k.from[view]; val b = k.from[view + 1]
    if (a == b) return -1f // too thin to cover an area from this side
    var sum = 0f; val row = FloatArray(SMALL)
    for (r in a until b) {
        for (i in 0 until SMALL) row[i] = k.areas[r * SMALL + i].toFloat()
        var best = -127f
        for (q in 0 until AREAS) { val o = (turn * AREAS + q) * SMALL; var s = 0f; for (i in 0 until SMALL) s += row[i] * photo[o + i]; if (s > best) best = s }
        sum += best
    }
    return sum / (b - a) / 127
}
