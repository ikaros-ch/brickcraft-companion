package app.brickcraft.companion.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CollectionRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: CollectionRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = CollectionRepository(db.dao())
    }

    @After fun tearDown() = db.close()

    private fun line(part: String, color: String, qty: Int) = PartLine(part, "Part $part", color, qty, null)

    @Test fun same_part_and_colour_adds_up_other_colour_is_a_new_row() = runBlocking {
        repo.addToCollection(line("3001", "Red", 2)); repo.addToCollection(line("3001", "Red", 3)); repo.addToCollection(line("3001", "Blue", 1))
        assertEquals(listOf(line("3001", "Blue", 1), line("3001", "Red", 5)), repo.collection().first())
    }

    @Test fun changeQuantity_adjusts_and_removes_row_at_zero() = runBlocking {
        repo.addToCollection(line("3001", "Red", 2))
        repo.changeQuantity(line("3001", "Red", 1), -1)
        assertEquals(1, repo.collection().first().single().quantity)
        repo.changeQuantity(line("3001", "Red", 1), -1)
        assertEquals(emptyList<PartLine>(), repo.collection().first())
    }

    @Test fun add_goes_to_every_destination_and_a_new_palette_is_made_once() = runBlocking {
        val pal = repo.createPalette("Wheels")
        repo.addAll(listOf(Dest.Collection, Dest.Palette(pal), Dest.NewPalette("Fresh")), listOf(line("3001", "Red", 2), line("3002", "Red", 1)))
        assertEquals(2, repo.collection().first().size)
        assertEquals(listOf("3001", "3002"), repo.paletteParts(pal).first().map { it.partNum })
        val summaries = repo.palettes().first().associate { it.name to it.partCount }
        assertEquals(mapOf("Fresh" to 2, "Wheels" to 2), summaries)
    }

    @Test fun palette_only_add_leaves_the_collection_alone() = runBlocking {
        repo.add(listOf(Dest.NewPalette("P")), line("3001", "Red", 1))
        assertEquals(emptyList<PartLine>(), repo.collection().first())
    }

    @Test fun replacePalette_swaps_contents_and_matches_name_ignoring_case() = runBlocking {
        repo.replacePalette("Mine", listOf(line("1", "", 1), line("2", "", 1)))
        repo.replacePalette("mine", listOf(line("3", "", 1)))
        assertEquals(1, repo.palettes().first().size)
        assertEquals(listOf("3"), repo.paletteParts(repo.palettes().first().single().id).first().map { it.partNum })
    }

    @Test fun deleting_a_palette_removes_its_parts_but_not_the_collection() = runBlocking {
        val id = repo.createPalette("P")
        repo.addAll(listOf(Dest.Collection, Dest.Palette(id)), listOf(line("3001", "Red", 1)))
        repo.deletePalette(id)
        assertEquals(emptyList<PaletteSummary>(), repo.palettes().first())
        assertEquals(1, repo.collection().first().size)
    }

    @Test fun fillImage_sets_picture_only_where_missing() = runBlocking {
        repo.addToCollection(PartLine("3001", "3001", "Red", 1, null))
        repo.fillImage("3001", "http://x/p.png", "Brick 2x4")
        assertEquals(PartLine("3001", "Brick 2x4", "Red", 1, "http://x/p.png"), repo.collection().first().single())
    }

    private val falcon = SetRef("75192-1", "Millennium Falcon", "http://img/falcon.jpg")
    private val bus = SetRef("10279-1", "Volkswagen T2 Camper Van", null)

    @Test fun parts_from_sets_are_grouped_and_the_plain_view_adds_them_up() = runBlocking {
        repo.addAll(listOf(Dest.Collection), listOf(line("3001", "Red", 4), line("3002", "Black", 1)), from = falcon)
        repo.addAll(listOf(Dest.Collection), listOf(line("3001", "Red", 2)), from = bus)
        repo.addToCollection(line("3001", "Red", 1))
        assertEquals(listOf(line("3001", "Red", 7), line("3002", "Black", 1)), repo.collection().first())
        val groups = repo.collectionBySet().first()
        assertEquals(listOf("10279-1", "75192-1", null), groups.map { it.set?.setNum }) // newest set first, loose last
        assertEquals("Millennium Falcon", groups[1].set!!.name)
        assertEquals(listOf(4, 1), groups[1].parts.map { it.quantity })
        assertEquals(listOf("75192-1", "75192-1"), groups[1].parts.map { it.setNum })
        assertEquals(listOf(line("3001", "Red", 1).copy(setNum = "")), groups[2].parts)
    }

    @Test fun fewer_pieces_come_off_the_loose_ones_first_then_the_sets_and_more_are_loose() = runBlocking {
        repo.addToCollection(line("3001", "Red", 4), falcon)
        repo.addToCollection(line("3001", "Red", 1))
        val plain = repo.collection().first().single()
        repo.changeQuantity(plain, -2)  // 1 loose + 1 from the Falcon
        assertEquals(mapOf("75192-1" to 3), repo.collectionBySet().first().associate { it.set?.setNum to it.parts.single().quantity })
        repo.changeQuantity(plain, +1)
        assertEquals(mapOf("75192-1" to 3, null to 1), repo.collectionBySet().first().associate { it.set?.setNum to it.parts.single().quantity })
    }

    @Test fun changing_one_set_row_leaves_the_others_and_an_emptied_set_disappears() = runBlocking {
        repo.addToCollection(line("3001", "Red", 1), falcon)
        repo.addToCollection(line("3001", "Red", 2), bus)
        val falconRow = repo.collectionBySet().first().first { it.set?.setNum == "75192-1" }.parts.single()
        repo.changeQuantity(falconRow, -1)
        assertEquals(listOf("10279-1"), repo.collectionBySet().first().map { it.set?.setNum })
        assertEquals(2, repo.collection().first().single().quantity)
    }

    @Test fun removing_several_in_the_plain_view_removes_them_from_every_set() = runBlocking {
        repo.addAll(listOf(Dest.Collection), listOf(line("3001", "Red", 1), line("3002", "Red", 1), line("3003", "Red", 1)), falcon)
        repo.addToCollection(line("3001", "Red", 5))
        repo.removeFromCollection(repo.collection().first().filter { it.partNum != "3003" })
        assertEquals(listOf("3003"), repo.collection().first().map { it.partNum })
    }

    @Test fun removing_a_set_row_keeps_the_loose_pieces() = runBlocking {
        repo.addToCollection(line("3001", "Red", 1), falcon)
        repo.addToCollection(line("3001", "Red", 5))
        repo.removeFromCollection(repo.collectionBySet().first().first { it.set != null }.parts)
        assertEquals(listOf(null), repo.collectionBySet().first().map { it.set })
        assertEquals(5, repo.collection().first().single().quantity)
    }

    @Test fun recolouring_several_adds_up_with_what_is_there() = runBlocking {
        repo.addToCollection(line("3001", "Red", 2)); repo.addToCollection(line("3001", "Blue", 3)); repo.addToCollection(line("3002", "Red", 1))
        repo.recolorInCollection(repo.collection().first().filter { it.colorName == "Red" }, "Blue")
        assertEquals(listOf(line("3001", "Blue", 5), line("3002", "Blue", 1)), repo.collection().first())
    }

    @Test fun palette_parts_can_be_removed_and_recoloured_together() = runBlocking {
        val id = repo.createPalette("P")
        listOf(line("1", "Red", 1), line("2", "Red", 1), line("3", "Red", 1)).forEach { repo.addToPalette(id, it) }
        repo.removeFromPalette(id, listOf(line("1", "Red", 1)))
        repo.recolorInPalette(id, listOf(line("2", "Red", 1), line("3", "Red", 1)), " Black ")
        assertEquals(listOf("2" to "Black", "3" to "Black"), repo.paletteParts(id).first().map { it.partNum to it.colorName })
    }

    @Test fun migration_from_v2_keeps_everything_as_loose_parts() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = ctx.getDatabasePath("v2.db").also { it.parentFile!!.mkdirs(); it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE collection_part (partNum TEXT NOT NULL, colorName TEXT NOT NULL, name TEXT NOT NULL, quantity INTEGER NOT NULL, imageUrl TEXT, PRIMARY KEY(partNum, colorName))")
            old.execSQL("CREATE TABLE palette (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
            old.execSQL("CREATE TABLE palette_part (paletteId INTEGER NOT NULL, partNum TEXT NOT NULL, colorName TEXT NOT NULL, name TEXT NOT NULL, imageUrl TEXT, PRIMARY KEY(paletteId, partNum, colorName), FOREIGN KEY(paletteId) REFERENCES palette(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            old.execSQL("CREATE TABLE custom_part (file TEXT NOT NULL, name TEXT NOT NULL, dat TEXT NOT NULL, icon TEXT, PRIMARY KEY(file))")
            old.execSQL("INSERT INTO collection_part VALUES ('55615','Light Bluish Gray','Technic Pin Connector',2,'u')")
            old.execSQL("INSERT INTO palette VALUES (1,'Wheels')")
            old.execSQL("INSERT INTO palette_part VALUES (1,'3001','Red','Brick',NULL)")
            old.version = 2
        }
        val migrated = Room.databaseBuilder(ctx, AppDatabase::class.java, "v2.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).allowMainThreadQueries().build()
        try {
            val r = CollectionRepository(migrated.dao())
            runBlocking {
                assertEquals(listOf(PartLine("55615", "Technic Pin Connector", "Light Bluish Gray", 2, "u")), r.collection().first())
                assertEquals(listOf(SetGroup(null, listOf(PartLine("55615", "Technic Pin Connector", "Light Bluish Gray", 2, "u", "")))), r.collectionBySet().first())
                assertEquals(listOf("Wheels"), r.palettes().first().map { it.name })
                r.addToCollection(PartLine("3001", "Brick", "Red", 1, null), falcon) // the new table works after the migration
                assertEquals(2, r.collectionBySet().first().size)
            }
        } finally { migrated.close() }
    }

    @Test fun migration_from_v1_merges_models_into_one_collection() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = ctx.getDatabasePath("old.db").also { it.parentFile!!.mkdirs(); it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL("CREATE TABLE model (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, setNum TEXT, createdAt INTEGER NOT NULL)")
            old.execSQL("CREATE TABLE model_part (modelId INTEGER NOT NULL, partNum TEXT NOT NULL, colorName TEXT NOT NULL, name TEXT NOT NULL, quantity INTEGER NOT NULL, imageUrl TEXT, PRIMARY KEY(modelId, partNum, colorName))")
            old.execSQL("INSERT INTO model VALUES (1,'A',NULL,0),(2,'B',NULL,0)")
            old.execSQL("INSERT INTO model_part VALUES (1,'3001','Red','Brick',2,'u'),(2,'3001','Red','Brick',3,NULL),(2,'3002','Blue','Plate',1,NULL)")
            old.version = 1
        }
        val migrated = Room.databaseBuilder(ctx, AppDatabase::class.java, "old.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).allowMainThreadQueries().build()
        try {
            val rows = runBlocking { CollectionRepository(migrated.dao()).collection().first() }
            assertEquals(listOf(PartLine("3001", "Brick", "Red", 5, "u"), PartLine("3002", "Plate", "Blue", 1, null)), rows)
        } finally { migrated.close() }
    }
}
