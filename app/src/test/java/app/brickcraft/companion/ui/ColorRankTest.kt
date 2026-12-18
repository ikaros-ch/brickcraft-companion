package app.brickcraft.companion.ui

import app.brickcraft.companion.net.PartColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain JVM: the ranking does its own colour maths, no Android classes. */
class ColorRankTest {
    private fun px(rgb: Int) = 0xFF000000.toInt() or rgb
    private fun photo(vararg runs: Pair<Int, Int>) = runs.flatMap { (rgb, n) -> List(n) { px(rgb) } }.toIntArray()
    private val red = PartColor("Red", 0xC91A09, 0); private val darkRed = PartColor("Dark Red", 0x720E0F, 0)
    private val lbg = PartColor("Light Bluish Gray", 0xA0A5A9, 0); private val dbg = PartColor("Dark Bluish Gray", 0x6C6E68, 0)
    private fun List<ColorOption>.names() = map { it.name }

    @Test fun photo_picks_among_the_parts_own_colours() {
        assertEquals(listOf("Red", "Dark Red"), rankColors(photo(0xD02010 to 50), listOf(darkRed.copy(sets = 10), red.copy(sets = 100))).names())
        // a part made only in Dark Red is Dark Red, even when the photo is a lighter red
        assertEquals(listOf("Dark Red"), rankColors(photo(0xD02010 to 50), listOf(darkRed.copy(sets = 10))).names())
    }

    @Test fun the_common_colour_wins_a_close_call() {
        val mixed = photo(0x6C6E68 to 11, 0xA0A5A9 to 9) // a little more dark grey than light grey
        assertEquals("Light Bluish Gray", rankColors(mixed, listOf(lbg.copy(sets = 2000), dbg.copy(sets = 20))).first().name)
        assertEquals("Dark Bluish Gray", rankColors(mixed, listOf(lbg.copy(sets = 100), dbg.copy(sets = 100))).first().name)
    }

    @Test fun a_clear_photo_beats_commonness() {
        val known = listOf(PartColor("Yellow", 0xF2CD37, 5000), PartColor("Lime", 0xBBE90B, 30))
        assertEquals("Lime", rankColors(photo(0xBBE90B to 40), known).first().name)
    }

    @Test fun the_white_table_is_ignored() {
        val known = listOf(PartColor("White", 0xFFFFFF, 900), PartColor("Blue", 0x0055BF, 100))
        assertEquals("Blue", rankColors(photo(0xF8F8F8 to 70, 0x1060C0 to 30), known).first().name)
    }

    @Test fun a_white_part_on_a_white_table_is_white_if_it_comes_in_white_else_the_most_common() {
        val table = photo(0xF5F5F5 to 60)
        assertEquals("White", rankColors(table, listOf(PartColor("Black", 0x05131D, 500), PartColor("White", 0xFFFFFF, 200))).first().name)
        assertEquals("Black", rankColors(table, listOf(PartColor("Red", 0xC91A09, 100), PartColor("Black", 0x05131D, 500))).first().name)
    }

    @Test fun without_a_photo_the_most_common_comes_first_with_set_counts() {
        val r = rankColors(null, listOf(PartColor("Red", 0xC91A09, 5), PartColor("Black", 0x05131D, 1234)))
        assertEquals(listOf("Black", "Red"), r.names())
        assertEquals(listOf("in 1234 sets", "in 5 sets"), r.map { it.note })
        assertEquals(0x05131D, r.first().rgb)
    }

    @Test fun colours_without_rgb_borrow_it_by_name_or_count_only_by_sets() {
        val r = rankColors(photo(0x1060C0 to 20), listOf(PartColor("Pearl Gold", null, 300), PartColor("Blue", null, 10)))
        assertEquals(listOf("Blue", "Pearl Gold"), r.names())
        assertEquals(0x0055BF, r.first().rgb) // from the common colour table
    }

    @Test fun an_unknown_part_falls_back_to_the_common_colours() {
        val r = rankColors(photo(0xD02010 to 50), emptyList())
        assertEquals("Red", r.first().name)
        assertTrue(r.size >= 10)
        assertEquals(commonColors.names(), rankColors(null, emptyList()).names())
    }

    @Test fun placeholder_colours_are_never_suggested() {
        val r = rankColors(null, listOf(PartColor("[Unknown]", 0x0033B2, 9), PartColor("[No Color/Any Color]", 0x05131D, 9), red.copy(sets = 1)))
        assertEquals(listOf("Red"), r.names())
    }
}
