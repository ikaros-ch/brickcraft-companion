package app.brickcraft.companion.recog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PartPainterTest {
    private fun mesh(vararg files: Pair<String, String>) = files.toMap().let { f -> readMesh(files[0].first) { f[it]?.byteInputStream() } }
    /** A flat square, 20 wide, lying at height 0. */
    private fun square(color: String) = "4 $color -10 0 -10 10 0 -10 10 0 10 -10 0 10\n"
    private val above = View(0f, 0f, 1f)
    private fun Picture.at(x: Int, y: Int) = argb[y * SIDE + x]

    @Test fun reads_triangles_squares_and_colours() {
        val m = mesh("a.dat" to "0 A\n3 4 0 0 0 1 0 0 0 1 0\r\n4 0x2102030 0 0 0 1 0 0 1 1 0 0 1 0\n4 47 0 0 0 1 0 0 1 1 0 0 1 0\n3 4 0 0 x 1 0 0 0 1 0\n3 4 0 0\n")
        assertEquals(listOf(0xC91A09, 0x102030, 0x102030), m.rgb.take(3)); assertEquals(5, m.size)
        assertTrue(m.rgb[3] and CLEAR != 0)
    }

    @Test fun a_part_made_of_others_puts_them_in_their_place_and_colour() {
        val m = mesh("a.dat" to "1 4 5 6 7 0 0 1 0 1 0 -1 0 0 S\\B.dat\n1 16 0 0 0 1 0 0 0 1 0 0 0 1 missing.dat\n", "s/b.dat" to "3 16 1 2 3 0 0 0 0 1 0\n")
        assertEquals(listOf(8f, 8f, 6f), m.xyz.take(3)); assertEquals(0xC91A09, m.rgb.single())
    }

    @Test fun a_part_that_is_made_of_itself_ends() {
        assertTrue(mesh("a.dat" to square("4") + "1 16 0 1 0 1 0 0 0 1 0 0 0 1 a.dat\n1 16 0 2 0 1 0 0 0 1 0 0 0 1 a.dat\n").size > 0)
    }

    @Test fun draws_the_part_in_the_middle_on_nothing() {
        val p = PartPainter().paint(mesh("a.dat" to square("4")), above)!!
        val c = p.at(SIDE / 2, SIDE / 2)
        assertEquals(255, c ushr 24); assertTrue((c shr 16 and 255) > 150 && (c and 255) < 60)
        assertEquals(0, p.at(2, 2))
    }

    @Test fun what_is_nearer_hides_what_is_behind() {
        // LDraw's y points down, so -5 is higher.
        val p = PartPainter().paint(mesh("a.dat" to square("1").replace(" 0 ", " -5 ") + square("4")), above)!!.at(SIDE / 2, SIDE / 2)
        assertTrue((p and 255) > (p shr 16 and 255))
    }

    @Test fun nothing_to_draw_is_no_picture() {
        assertNull(PartPainter().paint(mesh("a.dat" to "0 only words\n"), above))
        assertNull(PartPainter().paint(mesh("a.dat" to "3 4 1e30 0 0 1 0 0 0 1 0\n3 4 NaN 0 0 1 0 0 0 1 0\n"), above))
    }

    /** Off unless DRAW_TO is set: draws a whole bundle for the training scripts, 24 pictures a part, RGBA bytes. */
    @Test fun draw_for_training() {
        val to = System.getenv("DRAW_TO") ?: return
        app.brickcraft.companion.bundle.openBundle(java.io.File(System.getenv("BRICK")!!)).use { b ->
            val t = System.nanoTime()
            java.io.File(to, "names.txt").writeText(b.parts.joinToString("\n") { it.id })
            java.io.File(to, "drawn.rgba").outputStream().buffered(1 shl 20).use { o ->
                val painters = ThreadLocal.withInitial { PartPainter() }
                b.parts.chunked(12).forEach { some ->
                    val texts = some.map { p -> b.open("parts/${p.id}.dat").use { it.readBytes() } }
                    texts.indices.toList().parallelStream().map { i ->
                        val m = readMesh("x") { n -> if (n == "x") texts[i].inputStream() else null }
                        val out = ByteArray(VIEWS * SIDE * SIDE * 4); var q = 0
                        views.forEach { v -> (painters.get().paint(m, v) ?: error("${some[i].id} is empty")).argb.forEach { c -> out[q++] = (c shr 16).toByte(); out[q++] = (c shr 8).toByte(); out[q++] = c.toByte(); out[q++] = (c ushr 24).toByte() } }
                        out
                    }.toList().forEach(o::write)
                }
            }
            println("drawn ${b.parts.size} parts in ${(System.nanoTime() - t) / 1_000_000} ms")
        }
    }

    @Test(timeout = 20_000) fun a_part_made_to_keep_the_phone_busy_is_cut_short() {
        val huge = "4 4 -10 0 -10 10 0 -10 10 0 10 -10 0 10\n".repeat(200_000)
        val m = mesh("a.dat" to huge); val p = PartPainter(); views.take(6).forEach { p.paint(m, it) }
        val line = "0 " + "x".repeat(1000) + "\n"; var asked = 0
        readMesh("a") { asked++; if (it == "a") ("1 4 0 0 0 1 0 0 0 1 0 0 0 1 b.dat\n".repeat(4000)).byteInputStream() else line.repeat(1000).byteInputStream() }
        assertTrue("$asked", asked < 200) // 1 MB each time
    }

    @Test fun reads_numbers_however_they_are_written() {
        val m = mesh("a.dat" to "  3 4 1 -2.5 .5 1e2 -1.5E-1 +3 0.000001 -0 123456789.123456789\t\r\n3 4 1 2 3 4 5 6 7 8\n3 4 1 2 3 4 5 x 7 8 9\n34 1 2 3 4 5 6 7 8 9 9\n3 4 1 2 3 4 5 6 7 8 9")
        assertEquals(1, m.size) // the first is too far away, the others lack a number
        val n = mesh("a.dat" to "3 4 1 -2.5 .5 1e2 -1.5E-1 +3 0.000001 -0 12.3456789012345678\r\n")
        org.junit.Assert.assertArrayEquals(floatArrayOf(1f, -2.5f, .5f, 100f, -.15f, 3f, .000001f, -0f, 12.345679f), n.xyz, 0f)
    }
}
