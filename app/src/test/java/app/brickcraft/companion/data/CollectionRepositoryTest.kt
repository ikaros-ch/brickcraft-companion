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
        repo.changeQuantity("3001", "Red", -1)
        assertEquals(1, repo.collection().first().single().quantity)
        repo.changeQuantity("3001", "Red", -1)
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
        val migrated = Room.databaseBuilder(ctx, AppDatabase::class.java, "old.db").addMigrations(MIGRATION_1_2).allowMainThreadQueries().build()
        try {
            val rows = runBlocking { CollectionRepository(migrated.dao()).collection().first() }
            assertEquals(listOf(PartLine("3001", "Brick", "Red", 5, "u"), PartLine("3002", "Plate", "Blue", 1, null)), rows)
        } finally { migrated.close() }
    }
}
