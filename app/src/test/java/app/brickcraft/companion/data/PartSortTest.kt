package app.brickcraft.companion.data

import app.brickcraft.companion.net.PartLine
import org.junit.Assert.assertEquals
import org.junit.Test

class PartSortTest {
    private val parts = listOf(
        PartLine("10201", "Bracket 1 x 2", "Red", 4, null),
        PartLine("3832", "Plate 2 x 10", "Black", 1, null),
        PartLine("3020", "Plate 2 x 4", "", 9, null),
        PartLine("3020", "Plate 2 x 4", "Black", 4, null),
        PartLine("3001", "Brick 2 x 4", "Red", 2, null),
    )
    private fun order(s: PartSort) = s.apply(parts).map { it.partNum + it.colorName.take(1) }

    @Test fun numbers_count_as_numbers() = assertEquals(listOf("3001R", "3020", "3020B", "3832B", "10201R"), order(PartSort.Number))
    @Test fun names_put_2x4_before_2x10() = assertEquals(listOf("10201R", "3001R", "3020", "3020B", "3832B"), order(PartSort.Name))
    @Test fun parts_without_a_colour_come_last() = assertEquals(listOf("3020B", "3832B", "3001R", "10201R", "3020"), order(PartSort.Colour))
    @Test fun counts() {
        assertEquals(listOf("3020", "3020B", "10201R", "3001R", "3832B"), order(PartSort.Most))
        assertEquals(listOf("3832B", "3001R", "3020B", "10201R", "3020"), order(PartSort.Fewest))
    }
    @Test fun categories_follow_the_program() = assertEquals(listOf("3001R", "3020", "3020B", "3832B", "10201R"), order(PartSort.Category))
    @Test fun long_and_odd_numbers_do_not_break_it() {
        val odd = listOf("99999999999999999999999", "973pb0001c01", "", "x346").map { PartLine(it, "", "", 1, null) }
        assertEquals(listOf("", "973pb0001c01", "99999999999999999999999", "x346"), PartSort.Number.apply(odd).map { it.partNum })
    }
}
