package app.brickcraft.companion.recog

import app.brickcraft.companion.bundle.openBundle
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class RecogniseTest {
    companion object {
        /** What the app comes with; RECOG names another folder, to try a new model before it goes into the app. */
        val assets = File(System.getenv("RECOG")?.takeIf { it.isNotEmpty() } ?: "src/main/assets/recog")
        fun model(threads: Int = 4) = OnnxEmbedder(File(assets, "model.onnx").readBytes(), File(assets, "areas.bin").readBytes(), threads)
        /** A block, longer or shorter, with something of another colour on it. */
        fun block(length: Int, color: Int, top: Int) = buildString {
            fun box(x: Int, y: Int, z: Int, a: Int, b: Int, c: Int, col: Int) {
                val s = listOf(-1, 1)
                for (d in 0..2) for (e in s) { val q = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (m, n) -> val v = IntArray(3); v[d] = e; v[(d + 1) % 3] = m; v[(d + 2) % 3] = n; "${x + v[0] * a} ${y + v[1] * b} ${z + v[2] * c}" }; appendLine("4 $col ${q.joinToString(" ")}") }
            }
            box(0, 0, 0, length, 8, 20, color); box(length / 2, -14, 0, 8, 6, 8, top)
        }
        fun mesh(dat: String) = readMesh("a") { if (it == "a") dat.byteInputStream() else null }
    }

    private fun photo(m: Mesh, v: View, back: Int) = PartPainter().paint(m, v)!!.let { p ->
        Photo(IntArray(p.argb.size) { i -> val c = p.argb[i]; val a = (c ushr 24) / 255f; var o = 0; for (s in listOf(16, 8, 0)) o = o or (((c shr s and 255) * a + (back shr s and 255) * (1 - a)).toInt() shl s); o }, SIDE, SIDE)
    }

    @Test fun the_model_finds_the_right_part_from_a_side_it_was_not_shown() {
        val e = model(); val meshes = mapOf("red" to mesh(block(40, 4, 14)), "blue" to mesh(block(40, 1, 15)), "long" to mesh(block(90, 4, 0)), "green" to mesh(block(24, 2, 4)))
        val all = meshes.map { (n, m) -> Candidate(n, learn(m, PartPainter(), e)!!) }
        meshes.forEach { (n, m) -> assertEquals(n, find(look(photo(m, View(0.5f, 0.62f, 0.605f), 0xE8E4DC), e), all).first()) }
    }

    @Test fun what_is_learned_is_the_same_after_saving() {
        val k = learn(mesh(block(40, 4, 14)), PartPainter(), model())!!
        val bytes = ByteArrayOutputStream().also { Known.writeAll(mapOf("k" to k), it) }.toByteArray()
        val r = Known.readAll(ByteArrayInputStream(bytes)).getValue("k")
        assertArrayEquals(k.areas, r.areas); assertArrayEquals(k.from, r.from); assertArrayEquals(k.whole, r.whole, 0f)
        assertThrows(IOException::class.java) { Known.readAll(ByteArrayInputStream(bytes.copyOf(bytes.size - 5))) }
        assertThrows(IOException::class.java) { Known.read(DataInputStream(ByteArrayInputStream(byteArrayOf(99, 0, 0)))) }
    }

    @Test fun nothing_to_see_is_nothing_to_learn() = assertNull(learn(mesh("0 empty\n"), PartPainter(), { _, _ -> error("not asked") }))

    @Test fun the_key_follows_the_file() {
        assertEquals(partKey("a".byteInputStream()), partKey("a".byteInputStream())); assertNotEquals(partKey("a".byteInputStream()), partKey("b".byteInputStream()))
        assertEquals(24, partKey("a".byteInputStream()).length)
    }

    @Test fun an_even_background_is_cut_off() {
        // A small dark square low in a wide white photo fills most of the picture afterwards.
        val w = 400; val h = 200; val x = prepare(Photo(IntArray(w * h) { if (it % w in 300..339 && it / w in 100..139) 0x202020 else 0xFFFFFF }, w, h))
        assertTrue(x[SIDE * SIDE / 2 + SIDE / 2] < 0.2f); assertTrue(x[0] > 0.95f)
        assertTrue(x.count { it < 0.5f } > 0.2 * x.size)
        prepare(Photo(IntArray(6) { 0x808080 }, 3, 2)); prepare(Photo(intArrayOf(5), 1, 1)) // tiny ones don't break it
    }

    @Test fun four_quarter_turns_come_back_to_the_start() {
        val x = FloatArray(3 * SIDE * SIDE) { it % 977 / 977f }; val t = turns(x); val n = x.size
        assertArrayEquals(turns(t.copyOfRange(3 * n, 4 * n)).copyOfRange(n, 2 * n), x, 0f)
        assertNotEquals(t[0], t[n])
    }

    @Test fun a_confirmed_photo_helps_its_part() {
        fun unit(i: Int) = FloatArray(WHOLE) { if (it == i) 1f else 0f }
        fun known(i: Int) = Known(ByteArray(VIEWS * WHOLE) { if (it % WHOLE == i) 9 else 0 }, ByteArray(0), IntArray(VIEWS + 1))
        val seen = Seen(Features(FloatArray(4 * WHOLE) { if (it % WHOLE in 1..2) 0.7f else 0f }, FloatArray(4 * AREAS * SMALL)))
        assertEquals("b", find(seen, listOf(Candidate("a", known(1)), Candidate("b", known(2), listOf(seen.memory)))).first())
        assertEquals("a", find(seen, listOf(Candidate("a", known(1), listOf(seen.memory)), Candidate("b", known(2), listOf(unit(9))))).first())
        assertTrue(find(seen, emptyList<Candidate<String>>()).isEmpty())
    }

    /** Off unless LEARN_TO is set: learns the bundle BRICK as a phone would, into the file the app comes with. */
    @Test fun learn_for_the_app() {
        val to = System.getenv("LEARN_TO")?.takeIf { it.isNotEmpty() } ?: return
        val e = model(3); val out = ConcurrentHashMap<String, Known>(); val t = System.nanoTime()
        openBundle(File(System.getenv("BRICK")!!)).use { b ->
            val left = java.util.concurrent.ConcurrentLinkedQueue(b.parts); val bad = java.util.concurrent.ConcurrentLinkedQueue<Throwable>()
            List(4) { kotlin.concurrent.thread {
                try { val painter = PartPainter(); while (true) { val p = left.poll() ?: break; val f = "parts/${p.id}.dat"
                    learn(readMesh(f) { n -> if (n == f) b.open(n) else null }, painter, e)?.let { out[b.open(f).use(::partKey)] = it } } } catch (x: Throwable) { bad += x }
            } }.forEach { it.join() }
            bad.firstOrNull()?.let { throw it }
        }
        File(to).outputStream().use { Known.writeAll(out.toSortedMap(), it) }
        println("learned ${out.size} parts in ${(System.nanoTime() - t) / 1_000_000_000} s, ${File(to).length() / 1000} kB")
    }

    /** Android's tests have no JPEG reader for the PC, so the pictures come as plain PPM: "P6 width height 255", then the bytes. */
    private fun ppm(f: File): Photo {
        val b = f.readBytes(); val head = String(b, 0, 40, Charsets.ISO_8859_1).split('\n').take(3); val (w, h) = head[1].split(' ').map { it.toInt() }
        val o = head.sumOf { it.length + 1 }
        return Photo(IntArray(w * h) { i -> (0..2).fold(0) { c, k -> c shl 8 or (b[o + i * 3 + k].toInt() and 255) } }, w, h)
    }

    /** Off unless PHOTOS is set: a list of "group, tab, part, tab, picture (PPM)" lines, scored against the app's own data for BRICK. */
    @Test fun score_photos() {
        val list = System.getenv("PHOTOS")?.takeIf { it.isNotEmpty() } ?: return
        val e = model(12); val known = File(assets, "known.bin").inputStream().use(Known::readAll)
        val all = openBundle(File(System.getenv("BRICK")!!)).use { b -> b.parts.mapNotNull { p -> known[b.open("parts/${p.id}.dat").use(::partKey)]?.let { Candidate(p.id, it) } } }
        val ranks = File(list).readLines().filter { it.isNotBlank() }.map { l ->
            val (group, part, file) = l.split('\t')
            group to find(look(ppm(File(file)), e), all, 25).indexOf(part)
        }
        ranks.groupBy({ it.first }, { it.second }).forEach { (g, r) -> println("SCORE $g, ${r.size} photos among ${all.size} parts: " + listOf(1, 3, 5).joinToString { n -> "first $n ${100 * r.count { it in 0 until n } / r.size}%" }) }
    }
}
