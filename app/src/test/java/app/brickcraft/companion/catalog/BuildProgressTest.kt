package app.brickcraft.companion.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The build's progress bar follows the work: inventory_parts is most of the bytes, so most of the bar. */
class BuildProgressTest {
    // Compressed sizes in proportion to the real downloads.
    private val sizes = mapOf("colors" to 5L, "parts" to 1_062L, "sets" to 622L, "minifigs" to 352L, "inventories" to 270L, "inventory_parts" to 14_296L)

    @Test fun starts_at_zero() = assertEquals(0f, buildProgress("colors", 0f, sizes), 0.001f)

    @Test fun the_small_files_are_a_small_part_of_the_bar() {
        val beforeBig = buildProgress("inventory_parts", 0f, sizes)
        assertTrue("was $beforeBig", beforeBig < 0.2f)
        assertEquals(0.95f * 2_311f / 16_607f, beforeBig, 0.001f)
    }

    @Test fun halfway_through_the_big_file_is_past_halfway() =
        assertEquals(0.95f * (2_311f + 7_148f) / 16_607f, buildProgress("inventory_parts", 0.5f, sizes), 0.001f)

    @Test fun indexes_take_the_last_slice() {
        assertEquals(0.95f, buildProgress("inventory_parts", 1f, sizes), 0.001f)
        assertEquals(0.95f, buildProgress("indexes", 0f, sizes), 0.001f)
    }

    @Test fun without_sizes_every_file_counts_the_same() =
        assertEquals(0.95f * 2f / CATALOG_FILES.size, buildProgress("sets", 0f, emptyMap()), 0.001f)
}
