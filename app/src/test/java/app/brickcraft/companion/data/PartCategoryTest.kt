package app.brickcraft.companion.data

import app.brickcraft.companion.net.PartLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PartCategoryTest {
    private fun check(category: String, vararg names: String) = names.forEach { assertEquals(it, category, categoryOf(it)) }

    @Test fun both_catalogues_words_give_the_same_category() {
        check("Brick", "Brick 2 x 4")
        check("Brick, Round", "Brick, Round 1 x 1 Open Stud", "Brick Round 1 x 1 Open Stud", "Cone 1 x 1")
        check("Brick, Modified", "Brick, Modified 1 x 1 with Headlight", "Brick Special 1 x 1 with Headlight", "Brick Arch 1 x 4", "Arch 1 x 4")
        check("Plate, Round", "Plate, Round 1 x 1", "Plate Round 1 x 1 with Solid Stud")
        check("Slope, Curved", "Slope, Curved 2 x 1", "Slope Curved 2 x 1 No Studs")
        check("Technic, Linker", "Technic, Pin with Short Friction Ridges", "Technic Pin with Friction Ridges", "Technic Axle 5", "Technic Bush")
        check("Technic, Functional", "Technic, Gear 24 Tooth", "Technic Gear 24 Tooth")
        check("Minifig, Head", "Minifigure, Head Alien", "Minifig Head Special", "Minifigure, Hair Short")
        check("Vehicle - Land", "Wheel 11mm D. x 8mm", "Tyre 24 x 14", "Tire 24 x 14")
    }

    @Test fun a_name_that_only_looks_alike_is_not_taken() {
        check("Object", "Brick Separator")
        check("Brick", "Brick 1 x 2 with Tile Print")
        check(OTHER_CATEGORY, "Barley", "", "TPBot")
    }

    @Test fun every_category_that_can_come_out_is_in_the_list() {
        listOf("Brick 1 x 1", "Hose, Rigid", "Dragon Head", "Fabuland Roof", "Torso Jacket", "Boat, Hull", "Hinge Brick 1 x 2", "Dish 4 x 4", "???")
            .forEach { assertTrue(it, categoryOf(it) in CATEGORIES) }
        assertEquals(CATEGORIES.size, CATEGORIES.toSet().size)
    }

    @Test fun a_scanned_minifig_is_a_minifig_whatever_its_name() {
        val figs = listOf("Darth Vader", "Batman - Black Suit", "Shark Suit Guy").map { PartLine("sw0001", it, "Minifig", 1, null) }
        figs.forEach { assertEquals(it.name, "Minifig", categoryOf(it)) }
        assertTrue("Minifig" in CATEGORIES)
    }
}
