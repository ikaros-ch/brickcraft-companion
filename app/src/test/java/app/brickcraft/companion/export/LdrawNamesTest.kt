package app.brickcraft.companion.export

import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** With the lists the app comes with. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LdrawNamesTest {
    private val names by lazy { LdrawNames.load(ApplicationProvider.getApplicationContext<App>()) }
    private fun files(num: String, name: String = "Part") = names.partsFor(num, name).map { it.file }

    @Test fun bricklinks_numbers_become_ldraws() {
        // Scanned parts that BrickCraft 7.5.0 left empty.
        val want = mapOf("62520c01" to "61903", "6538c" to "59443", "6628a" to "6628", "731c04" to "76537", "731c05" to "73129", "x136" to "32294", "x346" to "41669", "x37" to "85544", "x90" to "85546", "57028pb01" to "57028p01")
        assertEquals(want, want.mapValues { files(it.key).single() })
    }

    @Test fun a_part_made_of_several_becomes_its_pieces_in_their_colours() {
        fun of(num: String, name: String) = names.partsFor(num, name).map { it.file to it.color }
        assertEquals(listOf("2994" to null, "6578" to 0), of("2994c01", "Wheel 30.4 x 14 VR with Black Tire 30.4 x 14 VR (2994 / 6578)"))
        assertEquals(listOf("49294" to null, "44771" to 0), of("49294c03", "Wheel 56mm D. x 34mm Technic Racing Medium, 6 Pin Holes, Axle Hole, Open Spokes with Black Tire 68.8 x 36 ZR (49294 / 44771)"))
        assertEquals(listOf("99009" to null, "99010" to 0), of("99009c01", "Technic Turntable 28 Tooth with Black Top (99009 / 99010)"))
        assertEquals(listOf("11949" to null, "92909" to 72), of("11949c01", "Technic, Steering, Wheel Hub Holder with 2 Pin Holes and 2 Tow Ball Arms with Dark Bluish Gray Wheel Hub 3 Pins Round (11949 / 92909)"))
        assertEquals("LDraw has it whole", listOf("2903c01" to null), of("2903c01", "Wheel with Black Tire (2903 / 2902)"))
        assertEquals("a piece nobody knows", listOf("2994" to null), of("2994c01", "Wheel (2994 / 99999999)"))
    }

    @Test fun an_unknown_print_or_mould_becomes_the_plain_part() {
        assertEquals(listOf("3001", "3001", "2994"), listOf("3001pb9999", "3001z", "2994c77").map { files(it).single() })
    }

    @Test fun what_ldraw_has_and_what_nobody_knows_stay() {
        listOf("3001", "3068bp01", "nezha-servo", "lamp", "m637a72ab_202199_032235", "adafruit-clue", "99999999").forEach { assertEquals(it, files(it).single()) }
    }
}
