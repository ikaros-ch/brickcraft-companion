package app.brickcraft.companion.recog

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/** Changes when the model or the drawings change: what was learned before is then learned again. */
const val LEARNED_WITH = 1
/** The model's numbers for a whole picture are small; this spreads them over a byte. */
internal const val SPREAD = 400f

/** Names what is learned about a part after its 3D file, so a new version of a bundle only has its changed parts learned again.
 * For a part made of other files, [pieces] stands for all of them. */
fun partKey(dat: InputStream, pieces: () -> String = { "" }): String {
    val d = MessageDigest.getInstance("SHA-256"); val b = ByteArray(1 shl 16); var start = true; var one = false; var made = false
    while (true) {
        val n = dat.read(b); if (n < 0) break; d.update(b, 0, n)
        for (i in 0 until n) { // is there a line of type 1, which brings in another file?
            val c = b[i].toInt()
            if (one && (c == 32 || c == 9)) made = true
            one = start && c == '1'.code
            start = c == 10 || c == 13 || start && (c == 32 || c == 9)
        }
    }
    if (made) d.update(pieces().toByteArray())
    return d.digest().take(12).joinToString("") { "%02x".format(it) }
}

/**
 * What the app knows of how a part looks: for each of [VIEWS] drawings the numbers of the [whole] picture (their direction counts, not their size), and those of the
 * [areas] the part covers, one after the other; those of view v are the [SMALL]-byte rows [from] (v) until [from] (v + 1).
 */
class Known(val whole: ByteArray, val areas: ByteArray, val from: IntArray) {

    fun write(o: DataOutputStream) {
        o.writeByte(LEARNED_WITH)
        o.write(whole)
        for (v in 0 until VIEWS) o.writeShort(from[v + 1] - from[v])
        o.write(areas)
    }

    companion object {
        /** @throws IOException when it is cut off or of another version of the app. */
        fun read(i: DataInputStream): Known {
            if (i.readByte().toInt() != LEARNED_WITH) throw IOException("made by another version")
            val b = ByteArray(VIEWS * WHOLE); i.readFully(b)
            val from = IntArray(VIEWS + 1)
            for (v in 0 until VIEWS) { val n = i.readUnsignedShort(); if (n > AREAS) throw IOException("damaged"); from[v + 1] = from[v] + n }
            return Known(b, ByteArray(from[VIEWS] * SMALL).also(i::readFully), from)
        }

        /** Several parts in one file: what the app comes with. */
        fun writeAll(all: Map<String, Known>, to: OutputStream) = DataOutputStream(to.buffered()).run {
            writeInt(all.size); all.forEach { (key, k) -> writeUTF(key); k.write(this) }; flush()
        }
        fun readAll(from: InputStream): Map<String, Known> = DataInputStream(from.buffered(1 shl 16)).use { i -> List(i.readInt()) { i.readUTF() to read(i) }.toMap() }
    }
}

/** Looks at [mesh] from all sides. Null when there is nothing to see. [goOn] is asked between drawings, to stop by throwing. */
fun learn(mesh: Mesh, painter: PartPainter, embedder: Embedder, batch: Int = 4, goOn: () -> Unit = {}): Known? {
    val whole = ByteArray(VIEWS * WHOLE); val rows = ArrayList<ByteArray>(); val from = IntArray(VIEWS + 1)
    for (some in views.indices.chunked(batch)) {
        goOn()
        val pictures = some.map { painter.paint(mesh, views[it]) ?: return null }
        val f = embedder.embed(FloatArray(some.size * 3 * SIDE * SIDE).also { x -> pictures.forEachIndexed { i, p -> p.onGrey(x, i) } }, some.size)
        some.forEachIndexed { i, v ->
            for (k in 0 until WHOLE) whole[v * WHOLE + k] = Math.round(f.whole[i * WHOLE + k] * SPREAD).coerceIn(-127, 127).toByte()
            val on = pictures[i].covered()
            for (a in 0 until AREAS) if (on[a]) rows += ByteArray(SMALL) { Math.round(f.areas[(i * AREAS + a) * SMALL + it] * 127).coerceIn(-127, 127).toByte() }
            from[v + 1] = rows.size
        }
    }
    val areas = ByteArray(rows.size * SMALL); rows.forEachIndexed { i, r -> r.copyInto(areas, i * SMALL) }
    return Known(whole, areas, from)
}

/** Writes the picture as the model wants it, on middle grey, as number [n] of [x]. */
private fun Picture.onGrey(x: FloatArray, n: Int) {
    val all = SIDE * SIDE; val o = n * 3 * all
    for (i in 0 until all) {
        val c = argb[i]; val a = (c ushr 24) / 255f; val g = 0.5f * (1 - a)
        x[o + i] = (c shr 16 and 255) / 255f * a + g; x[o + all + i] = (c shr 8 and 255) / 255f * a + g; x[o + 2 * all + i] = (c and 255) / 255f * a + g
    }
}

/** The areas of the picture that show the part, not what is behind it. */
private fun Picture.covered(): BooleanArray {
    val cell = SIDE / 16
    return BooleanArray(AREAS) { a -> var s = 0; for (y in 0 until cell) for (x in 0 until cell) s += argb[(a / 16 * cell + y) * SIDE + a % 16 * cell + x] ushr 24; s > 0.4f * 255 * cell * cell }
}
