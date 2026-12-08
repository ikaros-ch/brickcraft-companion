package app.brickcraft.companion.data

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

    @Test fun addPart_twice_merges_quantity() = runBlocking {
        val id = repo.createModel("Truck")
        repo.addPart(id, line("3001", "Red", 2))
        repo.addPart(id, line("3001", "Red", 3))
        assertEquals(listOf(line("3001", "Red", 5)), repo.parts(id).first())
    }

    @Test fun different_color_is_separate_row() = runBlocking {
        val id = repo.createModel("Truck")
        repo.addPart(id, line("3001", "Red", 1))
        repo.addPart(id, line("3001", "Blue", 1))
        assertEquals(2, repo.parts(id).first().size)
    }

    @Test fun deleteModel_removes_its_parts() = runBlocking {
        val id = repo.createModel("Truck")
        repo.addAll(id, listOf(line("3001", "Red", 1), line("3002", "Red", 1)))
        repo.deleteModel(id)
        assertEquals(emptyList<ModelSummary>(), repo.models().first())
        assertEquals(emptyList<PartLine>(), repo.parts(id).first())
    }

    @Test fun models_flow_reports_part_count() = runBlocking {
        val id = repo.createModel("Falcon", setNum = "75192-1")
        repo.addAll(id, listOf(line("3001", "Red", 3), line("3002", "Blue", 2)))
        repo.createModel("Empty")
        val models = repo.models().first().associateBy { it.name }
        assertEquals(5, models.getValue("Falcon").partCount)
        assertEquals("75192-1", models.getValue("Falcon").setNum)
        assertEquals(0, models.getValue("Empty").partCount)
    }

    @Test fun changeQuantity_adjusts_and_removes_row_at_zero() = runBlocking {
        val id = repo.createModel("Truck")
        repo.addPart(id, line("3001", "Red", 2))
        repo.changeQuantity(id, "3001", "Red", -1)
        assertEquals(1, repo.parts(id).first().single().quantity)
        repo.changeQuantity(id, "3001", "Red", -1)
        assertEquals(emptyList<PartLine>(), repo.parts(id).first())
    }

    @Test fun removePart_deletes_only_that_row() = runBlocking {
        val id = repo.createModel("Truck")
        repo.addAll(id, listOf(line("3001", "Red", 1), line("3001", "Blue", 1)))
        repo.removePart(id, "3001", "Red")
        assertEquals(listOf("Blue"), repo.parts(id).first().map { it.colorName })
    }

    @Test fun withParts_returns_chosen_models_with_their_parts() = runBlocking {
        val a = repo.createModel("A", "1-1"); val b = repo.createModel("B")
        repo.addPart(a, line("3001", "Red", 2)); repo.addPart(b, line("3002", "Blue", 1))
        val out = repo.withParts(listOf(a))
        assertEquals(listOf("A"), out.map { it.name })
        assertEquals("1-1", out[0].setNum)
        assertEquals(listOf(line("3001", "Red", 2)), out[0].parts)
    }
}
