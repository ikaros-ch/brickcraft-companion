package app.brickcraft.companion.ui

import app.brickcraft.companion.bundle.InstalledBundle
import app.brickcraft.companion.bundle.InstalledPart
import app.brickcraft.companion.recog.BundleMatch
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.data.AppDatabase
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.net.BrickognizeClient
import app.brickcraft.companion.net.LegoSource
import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.ScanKind
import app.brickcraft.companion.net.SetInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** After adding what was scanned, the screen goes back to the camera for the next piece. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScanScreenTest {
    /** Outermost rule: the database closes only after the compose rule has disposed the screen that reads it. */
    @get:Rule(order = 0) val database = object : ExternalResource() {
        override fun before() {
            db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
            repo = CollectionRepository(db.dao())
        }
        override fun after() = db.close()
    }
    @get:Rule(order = 1) val compose = createComposeRule()
    private lateinit var server: MockWebServer
    private lateinit var db: AppDatabase
    private lateinit var repo: CollectionRepository

    private val lookup = object : LegoSource {
        override suspend fun part(partNum: String): PartInfo? = null
        override suspend fun set(setNum: String): SetInfo? = null
        override suspend fun setParts(setNum: String) = listOf(PartLine("3001", "Brick 2 x 4", "Red", 2, null))
    }

    @Before fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) =
                    MockResponse().setBody("""{"items":[{"id":"3001","name":"Brick","img_url":"","score":0.9}]}""")
            }
            start()
        }
    }

    @After fun tearDown() = server.shutdown()

    /** A scan that has reached "Tap the right match", shown on screen. */
    private fun scanned(kind: ScanKind): ScanViewModel {
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
        compose.setContent { ScanScreen(vm, repo, lookup, onSearchByNumber = {}) }
        vm.setKind(kind)
        vm.onCropped(byteArrayOf(1), "Red")
        settle { vm.state.value is ScanState.Results }
        compose.onNodeWithText("Tap the right match:").assertExists()
        return vm
    }

    /**
     * Waits for [done], running the main thread's queue meanwhile: the view model resumes there after its network
     * and database calls, and Robolectric only runs that queue when asked.
     */
    private fun settle(done: () -> Boolean) {
        val until = System.currentTimeMillis() + 5000
        while (!done()) {
            check(System.currentTimeMillis() < until) { "timed out" }
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
            Thread.sleep(10)
        }
    }

    private fun backToCamera(vm: ScanViewModel) {
        settle { vm.state.value == ScanState.Idle }
        compose.onNodeWithText("Tap the right match:").assertDoesNotExist()
    }

    @Test fun adding_a_part_goes_back_to_the_camera() {
        val vm = scanned(ScanKind.PART)
        compose.onNodeWithText("Brick").performClick()
        compose.onNodeWithText("Add").tap()
        backToCamera(vm)
        // and the part really was added (quantity 1 is the dialog's default)
        settle { runBlocking { repo.collection().first() }.isNotEmpty() }
        assertEquals(1, runBlocking { repo.collection().first() }.single().quantity)
    }

    @Test fun adding_a_whole_set_goes_back_to_the_camera() {
        val vm = scanned(ScanKind.SET)
        compose.onNodeWithText("Brick").performClick()
        compose.onNodeWithText("Add all to collection").tap()
        backToCamera(vm)
    }

    @Test fun closing_the_dialog_without_adding_keeps_the_matches() {
        val vm = scanned(ScanKind.PART)
        compose.onNodeWithText("Brick").performClick()
        compose.onNodeWithText("Cancel").tap()
        compose.waitForIdle()
        compose.onNodeWithText("Tap the right match:").assertExists()
        assertEquals(true, vm.state.value is ScanState.Results)
    }

    @Test fun matches_show_name_number_and_score() {
        scanned(ScanKind.PART)
        compose.onNodeWithText("Brick").assertExists()
        compose.onNodeWithText("3001, 90%").assertExists()
    }

    @Test fun while_identifying_the_user_can_cancel() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE)
        }
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
        compose.setContent { ScanScreen(vm, repo, lookup, onSearchByNumber = {}) }
        vm.onCropped(byteArrayOf(1), "Red")
        compose.waitForIdle()
        compose.onNodeWithText("Identifying\u2026").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(ScanState.Idle, vm.state.value)
    }

    @Config(sdk = [34], qualifiers = "w360dp-h740dp")
    @Test fun the_crop_buttons_keep_a_margin_and_fit_a_narrow_phone() {
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
        vm.onPhoto(byteArrayOf(1))
        compose.setContent { BrickcraftTheme { ScanScreen(vm, repo, lookup, onSearchByNumber = {}) } }
        assertTrue(compose.onNodeWithText("Identify").getUnclippedBoundsInRoot().left >= 16.dp)
        val retake = compose.onNodeWithText("Retake").getUnclippedBoundsInRoot()
        assertTrue("$retake", retake.right <= 344.dp)
    }

    @Test fun a_cancelled_scan_that_fails_later_does_not_disturb_the_next_photo() {
        val hold = java.util.concurrent.CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse { hold.await(); return MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST) }
        }
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
        vm.onCropped(byteArrayOf(1), "Red")
        server.takeRequest()
        vm.clear()
        vm.onPhoto(byteArrayOf(2))
        hold.countDown()
        repeat(20) { Thread.sleep(50); ShadowLooper.idleMainLooper() } // the old request fails now
        assertTrue("${vm.state.value}", vm.state.value is ScanState.Crop)
    }

    private val lamp = BundleMatch(InstalledBundle("b", "Robot lamps", "1", "", "", "", "", emptyList(), emptyList()), InstalledPart("lamp", "Desk lamp", "k"), null, FloatArray(0))
    private fun top(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test fun a_bundle_part_can_be_added_and_is_remembered() {
        var right: BundleMatch? = null
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')), { listOf(lamp) }, { right = it })
        compose.setContent { ScanScreen(vm, repo, lookup, onSearchByNumber = {}) }
        vm.onCropped(byteArrayOf(1), "Red"); settle { vm.state.value is ScanState.Results }
        compose.waitForIdle()
        assertTrue(top("LEGO") < top("From your bundles")) // LEGO is sure here: 90%
        compose.onNodeWithText("lamp, Robot lamps").performClick()
        compose.onNodeWithText("Add").tap()
        backToCamera(vm)
        settle { runBlocking { repo.collection().first() }.isNotEmpty() }
        assertEquals("lamp", runBlocking { repo.collection().first() }.single().partNum); assertEquals(lamp, right)
    }

    /** The circle's small picture: a red square on a dark table. */
    private val piece = IntArray(THUMB * THUMB) { if (it % THUMB in 5..10 && it / THUMB in 5..10) 0xC91A09 else 0x101010 }

    @Test fun the_live_circle_names_a_part_that_holds_still_and_opens_it() {
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
        fun frame() = vm.onFrame(byteArrayOf(1), piece, "Red", IntArray(1))
        frame(); assertEquals(null, vm.live.value!!.name); assertEquals("Red", vm.live.value!!.color); assertEquals(0, server.requestCount)
        frame(); settle { vm.live.value?.name != null }
        frame(); assertEquals(1, server.requestCount) // the same view is not sent again
        vm.openLive()
        assertTrue(vm.state.value is ScanState.Results); assertEquals("Red", vm.color.value); assertEquals(null, vm.live.value)
    }

    @Test fun an_empty_circle_sends_nothing() {
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
        repeat(3) { vm.onFrame(byteArrayOf(1), IntArray(THUMB * THUMB), "Black", IntArray(1)) }
        assertEquals(null, vm.live.value); assertEquals(0, server.requestCount)
    }

    @Test fun bundle_parts_come_first_without_a_sure_lego_match() {
        server.dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AT_START) }
        val vm = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')), { listOf(lamp) })
        compose.setContent { ScanScreen(vm, repo, lookup, onSearchByNumber = {}) }
        vm.onCropped(byteArrayOf(1), "Red"); settle { vm.state.value is ScanState.Results }
        compose.waitForIdle()
        assertTrue(top("From your bundles") < top("LEGO")); compose.onNodeWithText("No connection, so LEGO parts weren't looked up.").assertExists(); compose.onNodeWithText("Retry").assertExists()
    }
}
