package app.brickcraft.companion.catalog

import android.database.sqlite.SQLiteDatabase
import app.brickcraft.companion.net.PartColor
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

    @Test fun part_colours_count_sets_not_pieces_and_carry_rgb() {
        // Red: Falcon (two lines, two versions) and 10279-1 = 2 sets; Black: the minifig (the Falcon's black one is a spare)
        assertEquals(listOf(PartColor("Red", 0xC91A09, 2), PartColor("Black", 0x05131D, 1)), catalog.partColors("3001"))
        assertEquals(CATALOG_SCHEMA_VERSION, catalog.schema)
    }

    @Test fun placeholder_colours_are_left_out() =
        assertEquals(listOf("Black", "Red"), catalog.partColors("3002")!!.map { it.name })

    @Test fun unknown_part_has_no_colours() = assertEquals(emptyList<PartColor>(), catalog.partColors("nope"))

    @Test fun a_database_from_before_colours_still_answers_parts() {
        catalog.close()
        val file = tmp.root.resolve("catalog.db")
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.execSQL("DROP TABLE part_colors"); it.version = 1 }
        catalog = OfflineCatalog(file)
        assertEquals(1, catalog.schema)
        assertNull(catalog.partColors("3001"))
        assertEquals("Brick 2 x 4", catalog.part("3001")!!.name)
    }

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
