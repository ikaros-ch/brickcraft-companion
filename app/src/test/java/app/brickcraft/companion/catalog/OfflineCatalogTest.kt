package app.brickcraft.companion.catalog

import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.SetInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineCatalogTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var catalog: OfflineCatalog
    private val progress = mutableListOf<String>()

    @Before fun setUp() {
        val src = tmp.newFolder("downloads").also { CatalogFixtures.writeTo(it) }
        val db = tmp.root.resolve("catalog.db")
        CatalogBuilder { file, _ -> progress += file }.build(src, db)
        catalog = OfflineCatalog(db)
    }

    @After fun tearDown() = catalog.close()

    @Test fun counts_and_build_date() {
        assertEquals(3, catalog.partCount)
        assertEquals(2, catalog.setCount) // the set and the minifig
        assertTrue(catalog.builtAt > 0)
        assertTrue(progress.containsAll(CATALOG_FILES))
    }

    @Test fun part_with_picture_from_inventories() =
        assertEquals(PartInfo("3001", "Brick 2 x 4", "https://cdn.rebrickable.com/media/parts/elements/300121.jpg").name, catalog.part(" 3001 ")!!.name)

    @Test fun part_picture_is_a_full_url() =
        assertTrue(catalog.part("3001")!!.imageUrl!!.startsWith("https://cdn.rebrickable.com/media/parts/elements/"))

    @Test fun part_without_any_picture() = assertEquals(PartInfo("003383", "Sticker Sheet for Sets 618-1, 628-2", null), catalog.part("003383"))

    @Test fun unknown_part_is_null() = assertNull(catalog.part("nope"))

    @Test fun set_adds_version_suffix() =
        assertEquals(SetInfo("75192-1", "Millennium Falcon", 2017, "https://cdn.rebrickable.com/media/sets/75192-1/1.jpg"), catalog.set("75192"))

    @Test fun minifig_is_a_set() = assertEquals("Toy Store Employee", catalog.set("fig-000001")!!.name)

    @Test fun set_parts_use_first_version_sum_per_colour_and_drop_spares() = assertEquals(
        listOf(
            PartLine("3001", "Brick 2 x 4", "Red", 4, "https://cdn.rebrickable.com/media/parts/elements/300121.jpg"),
            PartLine("3002", "Brick 2 x 3", "Black", 2, null),
        ),
        catalog.setParts("75192"),
    )

    @Test fun spare_rows_still_give_pictures() =
        assertEquals("https://cdn.rebrickable.com/media/parts/elements/300126.jpg", catalog.setParts("fig-000001")!!.single().imageUrl)

    @Test fun set_without_inventory_is_null() = assertNull(catalog.setParts("10000-1"))
}
