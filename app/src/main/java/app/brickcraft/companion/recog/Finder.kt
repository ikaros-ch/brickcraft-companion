package app.brickcraft.companion.recog

/** What the model says about a photo: its four quarter turns. */
class Seen internal constructor(internal val f: Features) {
    /** The photo as it was taken, to remember it by once the user says which part it is. */
    val memory: FloatArray get() = f.whole.copyOf(WHOLE)
}

/** A part that can be found: [known] from its 3D model, and photos of it that the user confirmed. */
class Candidate<T>(val part: T, val known: Known, val photos: List<FloatArray> = emptyList())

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
        val sim = FloatArray(VIEWS * 4) { dot(c.known.whole, it / 4 * WHOLE, seen.f.whole, it % 4 * WHOLE) }
        val all = sim + FloatArray(c.photos.size * 4) { dot(c.photos[it / 4], 0, seen.f.whole, it % 4 * WHOLE) }
        all.sort(); Row(c, sim, all.takeLast(5).average().toFloat())
    }.sortedByDescending { it.score }.take(maxOf(SHORTLIST, count))
    rows.forEach { r ->
        r.score += AREAS_WEIGH * r.sim.indices.sortedByDescending { r.sim[it] }.take(BEST_VIEWS).maxOf { areasFound(r.c.known, it / 4, seen.f.areas, it % 4) }
    }
    return rows.sortedByDescending { it.score }.take(count).map { it.c.part }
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
