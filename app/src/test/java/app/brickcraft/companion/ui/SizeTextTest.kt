package app.brickcraft.companion.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SizeTextTest {
    @Test fun megabytes_below_a_gigabyte() {
        assertEquals("0 MB", sizeText(0))
        assertEquals("64 MB", sizeText(64_094_208))
        assertEquals("999 MB", sizeText(999_000_000))
    }

    @Test fun gigabytes_from_a_gigabyte() {
        assertEquals("1 GB", sizeText(999_600_000))
        assertEquals("1.5 GB", sizeText(1_500_000_000))
        assertEquals("339 GB", sizeText(339_386_000_000))
    }
}
