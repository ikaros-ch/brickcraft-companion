package app.brickcraft.companion.catalog

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogManagerTest {
    private lateinit var server: MockWebServer
    private var broken = false

    @Before fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val name = request.path!!.removePrefix("/downloads/").removeSuffix(".csv.gz")
                    val text = CatalogFixtures.files[name] ?: return MockResponse().setResponseCode(404)
                    if (broken && name == "inventory_parts") return MockResponse().setResponseCode(500)
                    val body = CatalogFixtures.gz(text)
                    return if (request.method == "HEAD") MockResponse().setHeader("Content-Length", body.size)
                    else MockResponse().setBody(Buffer().write(body))
                }
            }
            start()
        }
    }

    @After fun tearDown() = server.shutdown()

    private fun manager() = CatalogManager(ApplicationProvider.getApplicationContext(), baseUrl = server.url("/downloads/").toString())

    private fun CatalogManager.settle(): CatalogState = runBlocking {
        withTimeout(20_000) { state.first { it !is CatalogState.Working } }
    }

    private fun CatalogManager.run(action: CatalogManager.() -> Unit): CatalogState = runBlocking {
        withTimeout(20_000) {
            settle(); action()
            state.first { it is CatalogState.Working }
            state.first { it !is CatalogState.Working }
        }
    }

    @Test fun download_then_build_then_search() = runBlocking {
        val m = manager()
        assertEquals(CatalogState.Missing, m.settle())
        val s = m.run { download() }
        assertTrue(s.toString(), s is CatalogState.Ready)
        assertEquals(3, (s as CatalogState.Ready).parts)
        assertTrue(m.ready)
        assertEquals("Brick 2 x 4", m.part("3001")!!.name)
        // the downloads are kept next to the database, with no leftovers
        val names = File(m.dir, "downloads").list()!!.toSet()
        assertEquals(CATALOG_FILES.map(::gzName).toSet(), names)
        assertFalse(File(m.dir, "catalog.db.tmp").exists())
        assertEquals(listOf("catalog.db", "downloads"), m.dir.list()!!.sorted()) // no build journal left behind
    }

    @Test fun leftovers_from_an_earlier_build_are_removed_at_start() = runBlocking {
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "catalog").apply { mkdirs() }
        val junk = listOf("catalog.db.tmp", "catalog.db.tmp-journal").map { File(dir, it).apply { writeText("x") } }
        manager().awaitOpened()
        junk.forEach { assertFalse(it.name, it.exists()) }
    }

    /**
     * Puts a database built by 0.3.x (schema 1: no colour counts) where a manager will find it, as an update finds it.
     * Built directly, not by a manager: on Windows a file another manager still has open could not be replaced.
     */
    private fun installOld(keepDownloads: Boolean) {
        val dir = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "catalog")
        val dl = File(dir, "downloads").also { CatalogFixtures.writeTo(it) }
        val db = File(dir, "catalog.db")
        CatalogBuilder().build(dl, db)
        android.database.sqlite.SQLiteDatabase.openDatabase(db.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
            .use { it.execSQL("DROP TABLE part_colors"); it.version = 1 }
        if (!keepDownloads) dl.deleteRecursively()
    }

    @Test fun an_old_database_is_rebuilt_from_the_kept_downloads() = runBlocking {
        installOld(keepDownloads = true)
        val m = manager()
        m.awaitOpened()
        assertEquals("Brick 2 x 4", m.part("3001")!!.name) // the old copy answers meanwhile
        withTimeout(20_000) { m.state.first { it is CatalogState.Ready && it.upToDate } }
        assertEquals(listOf("Red", "Black"), m.partColors("3001")!!.map { it.name })
        assertEquals(0, server.requestCount) // rebuilt from the files on the phone, nothing downloaded
    }

    @Test fun an_old_database_without_downloads_stays_in_use_and_asks_for_a_download() = runBlocking {
        installOld(keepDownloads = false)
        val m = manager()
        m.awaitOpened()
        val s = m.state.value
        assertTrue(s.toString(), s is CatalogState.Ready && !s.upToDate)
        assertEquals("Brick 2 x 4", m.part("3001")!!.name)
        assertNull(m.partColors("3001"))
    }

    @Test fun failed_update_keeps_the_previous_copy() = runBlocking {
        val m = manager()
        m.run { download() }
        broken = true
        val s = m.run { download() }
        assertTrue(s.toString(), s is CatalogState.Failed && s.previous != null)
        assertEquals("Brick 2 x 4", m.part("3001")!!.name)
        assertFalse(File(m.dir, "downloads").list()!!.any { it.endsWith(".part") })
    }

    @Test fun move_to_another_folder_and_delete() = runBlocking {
        val m = manager()
        m.run { download() }
        val old = m.dir
        val other = m.locations().first { it.dir.path != old.path }
        val s = m.run { moveTo(other) }
        assertTrue(s.toString(), s is CatalogState.Ready)
        assertEquals(other.dir.path, m.dir.path)
        assertFalse(old.exists())
        assertTrue(File(other.dir, "catalog.db").exists())
        assertEquals("Brick 2 x 4", m.part("3001")!!.name)

        assertEquals(CatalogState.Missing, m.run { delete() })
        assertFalse(m.ready)
        assertFalse(other.dir.exists())
    }
}
