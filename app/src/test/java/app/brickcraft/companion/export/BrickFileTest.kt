package app.brickcraft.companion.export

import app.brickcraft.companion.bundle.PaletteEntry
import app.brickcraft.companion.bundle.openBundle
import app.brickcraft.companion.data.ldrawCodeOf
import app.brickcraft.companion.net.PartLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipFile

class BrickFileTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun line(num: String, color: String = "Red", qty: Int = 1, name: String = "Part $num") = PartLine(num, name, color, qty, null)
    private fun file(vararg p: PaletteToSend) = tmp.newFile().also { f -> f.outputStream().use { writeBrick(it, "companion-0a1b2c3d-all", "My palettes", "2026.12.27.183005", p.toList(), LdrawNames(mapOf("3003a" to "3003", "wheel1" to "2994+6578"), setOf("3001")), own = setOf("3001pb1")) } }

    @Test fun what_is_written_can_be_read_back() {
        openBundle(file(PaletteToSend("Kit", listOf(line("3001", "Red", 4, "Brick 2 x 4"), line("lamp", "")), counts = true), PaletteToSend("Other", listOf(line("3002", "Blue", 7)), counts = false))).use { b ->
            assertEquals(listOf("companion-0a1b2c3d-all", "My palettes", "2026.12.27.183005"), listOf(b.info.id, b.info.name, b.info.version))
            assertEquals(listOf("Kit", "Other"), b.palettes.map { it.name })
            assertEquals(listOf(PaletteEntry("3001", "Brick 2 x 4", 4, 4), PaletteEntry("lamp", "Part lamp", null, 1)), b.palettes[0].parts)
            assertEquals(listOf(PaletteEntry("3002", "Part 3002", 1, null)), b.palettes[1].parts)
        }
    }

    @Test fun it_says_which_brickcraft_reads_it_and_starts_as_studio_expects() = ZipFile(file(PaletteToSend("Kit", listOf(line("3001")), true))).use { z ->
        fun text(n: String) = z.getInputStream(z.getEntry(n)).readBytes().decodeToString()
        assertTrue("\"brickcraft\":\"5.4.0\"" in text("bundle.json").replace(" ", "")); assertTrue("\"format\":1" in text("bundle.json").replace(" ", ""))
        assertEquals("~*Kit\n1\n-1\n0 3001.dat\n1 Part 3001\n2 4\n4 1\n", text("palettes/Kit"))
    }

    @Test fun parts_get_ldraws_number_and_the_same_ones_are_added_up() {
        // The collection has a line for every set a part came from.
        openBundle(file(PaletteToSend("Kit", listOf(line("3003", qty = 2), line("3003", qty = 3), line("3003A.DAT", qty = 5), line("3003", "Blue")), true))).use { b ->
            assertEquals(listOf(Triple("3003", 4, 10), Triple("3003", 1, 1)), b.palettes.single().parts.map { Triple(it.part, it.color, it.quantity) })
        }
    }

    @Test fun pieces_are_counted_with_the_same_parts_and_own_parts_keep_their_names() {
        openBundle(file(PaletteToSend("Kit", listOf(line("6578", "Black", 1), line("wheel1", "Red", 4, "Wheel with Black Tire"), line("3001pb1"), line("3001pb2")), true))).use { b ->
            assertEquals(listOf(Triple("6578", 0, 5), Triple("2994", 4, 4), Triple("3001pb1", 4, 1), Triple("3001", 4, 1)), b.palettes.single().parts.map { Triple(it.part, it.color, it.quantity) })
        }
    }

    @Test fun empty_palettes_are_left_out() = openBundle(file(PaletteToSend("Empty", emptyList(), false), PaletteToSend("Kit", listOf(line("3001")), false))).use { assertEquals(listOf("Kit"), it.palettes.map { p -> p.name }) }

    @Test fun names_windows_does_not_allow_are_changed() {
        assertEquals("a_b_c", safeFileName("a/b:c")); assertEquals("What", safeFileName(" What. . ")); assertEquals("_con", safeFileName("con")); assertEquals("_LPT1.x", safeFileName("LPT1.x"))
        assertEquals("_.hidden", safeFileName(".hidden")); assertEquals("Palette", safeFileName(" .. ")); assertEquals("a b", safeFileName("a\nb"))
        assertTrue(safeFileName("Ω".repeat(200)).toByteArray().size <= 140); assertTrue(safeFileName("😀".repeat(60)).none { it == '\uFFFD' || it == '?' })
        assertEquals("Ikaros's collection", safeFileName("Ikaros's collection"))
        val names = openBundle(file(*listOf("A/B", "a:b", "A_B 2", "CON", "Ελληνικά").map { PaletteToSend(it, listOf(line("3001")), false) }.toTypedArray())).use { b -> b.palettes.map { it.name } }
        assertEquals(5, names.map { it.lowercase() }.toSet().size); assertTrue("Ελληνικά" in names)
    }

    @Test fun a_name_cannot_break_out_of_its_line() = openBundle(file(PaletteToSend("Kit", listOf(line("3001", name = "Brick\n0 evil.dat\r1 x")), false))).use { assertEquals(listOf("3001"), it.palettes.single().parts.map { p -> p.part }) }

    @Test fun colours_become_ldraw_codes() {
        assertEquals(listOf(4, 71, 321, 47, 78, 92, 84, 40), listOf("Red", "light bluish grey", "Dark Azure", "Trans-Clear", "Light Nougat", "Nougat", "Medium Nougat", "Trans-Brown").map(::ldrawCodeOf))
        listOf("", "[No Color/Any Color]", "[Unknown]", "Coral").forEach { assertNull(it, ldrawCodeOf(it)) }
    }
}
