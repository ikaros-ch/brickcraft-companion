package app.brickcraft.companion.ui

import app.brickcraft.companion.bundle.InstalledBundle
import app.brickcraft.companion.bundle.InstalledPalette
import app.brickcraft.companion.bundle.InstalledPalettePart
import app.brickcraft.companion.bundle.bundleColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTest {
    private fun picture(back: Int, part: Int? = null) = IntArray(THUMB * THUMB) { i ->
        val x = i % THUMB; val y = i / THUMB
        if (part != null && x in 5..10 && y in 5..10) part else back
    }
    private val table = 0x101010
    private val red = picture(table, 0xC91A09)
    private val blue = picture(table, 0x0055BF).also { p -> for (i in 0 until 80) p[i + 80] = 0x0055BF }

    @Test fun an_even_or_dark_picture_has_nothing_in_it() {
        assertFalse(somethingThere(picture(table))); assertFalse(somethingThere(picture(0xEEEEEE))); assertTrue(somethingThere(red))
        assertEquals(36, foreground(red, THUMB).size)
    }

    @Test fun a_look_waits_for_a_still_view_and_happens_once() {
        val g = SteadyGate()
        assertFalse(g.offer(red)) // first frame: it may still be moving
        assertTrue(g.offer(red)); g.done(red)
        assertFalse(g.offer(red)); assertFalse(g.changed(red))
        assertTrue(g.changed(blue)); assertFalse(g.offer(blue)); assertTrue(g.offer(blue))
    }

    @Test fun a_part_takes_the_colour_its_bundle_gives_it() {
        val b = InstalledBundle("b", "B", "1", "", "", "", "", emptyList(), listOf(InstalledPalette("P", listOf(
            InstalledPalettePart("lamp", "Lamp"), InstalledPalettePart("Lamp", "Lamp", 71), InstalledPalettePart("odd", "Odd", 99999),
        ))))
        assertEquals("Light Bluish Gray", bundleColor(listOf(b), "lamp"))
        assertEquals("", bundleColor(listOf(b), "odd")); assertEquals("", bundleColor(listOf(b), "none"))
    }
}
