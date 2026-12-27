package app.brickcraft.companion.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    /** The WCAG contrast ratio. */
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + .05f) / (dark + .05f)
    }

    @Test fun text_is_readable_on_every_ground() {
        listOf(
            Bc.OnAccent to Bc.Accent, Color.White to Bc.Red, Bc.Error to Bc.Bg, Bc.Error to Bc.Raised,
            Bc.Dim to Bc.Raised, Bc.Text to Bc.Tile,
        ).forEach { (ink, ground) -> assertTrue("$ink on $ground", contrast(ink, ground) >= 4.5f) }
    }

    @Test fun brand_colours_are_the_websites() {
        assertEquals(Color(0xFF1498D7), Bc.Accent)
        assertEquals(Color(0xFFB40000), Bc.Red)
        assertEquals(Color.Black, Bc.Bg)
    }
}
