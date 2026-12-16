package app.brickcraft.companion.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ColorGuessTest {
    private fun px(rgb: Int) = 0xFF000000.toInt() or rgb

    @Test fun picks_the_closest_lego_colour() {
        assertEquals("Red", guessColor(IntArray(50) { px(0xD02010) }))
        assertEquals("Blue", guessColor(IntArray(50) { px(0x1060C0) }))
        assertEquals("Black", guessColor(IntArray(50) { px(0x101820) }))
    }

    @Test fun white_table_is_ignored_but_a_white_part_is_white() {
        assertEquals("Yellow", guessColor(IntArray(100) { if (it < 80) px(0xFFFFFF) else px(0xF0C830) }))
        assertEquals("White", guessColor(IntArray(100) { px(0xF8F8F8) }))
    }
}
