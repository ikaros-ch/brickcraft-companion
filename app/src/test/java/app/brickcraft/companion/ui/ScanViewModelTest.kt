package app.brickcraft.companion.ui

import app.brickcraft.companion.bundle.InstalledBundle
import app.brickcraft.companion.bundle.InstalledPart
import app.brickcraft.companion.recog.BundleMatch
import app.brickcraft.companion.net.BrickognizeClient
import app.brickcraft.companion.net.Match
import app.brickcraft.companion.net.ScanKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ScanViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.shutdown()

    private fun vm() = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')))
    private fun ScanViewModel.result(): ScanState = runBlocking {
        withTimeout(5000) { state.first { it != ScanState.Loading } }
    }
    private val oneItem = """{"items":[{"id":"3001","name":"Brick","img_url":"u","score":0.9}]}"""

    @Test fun photo_gives_results_for_the_chosen_kind() {
        server.enqueue(MockResponse().setBody(oneItem))
        val v = vm(); v.setKind(ScanKind.SET); v.onCropped(byteArrayOf(1, 2), "Red")
        assertEquals(ScanState.Results(listOf(Match("3001", "Brick", "u", 0.9)), ScanKind.SET), v.result())
        assertEquals("/predict/sets/", server.takeRequest().path)
    }

    @Test fun no_items_gives_NoMatch() {
        server.enqueue(MockResponse().setBody("""{"items":[]}"""))
        val v = vm(); v.onCropped(byteArrayOf(1), "Red")
        assertEquals(ScanState.NoMatch, v.result())
    }

    @Test fun offline_keeps_the_photo_and_retry_resends_it() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        server.enqueue(MockResponse().setBody(oneItem))
        val v = vm(); v.onCropped(byteArrayOf(7, 8, 9), "Red")
        assertEquals(ScanState.NoConnection, v.result())
        v.retry()
        assertEquals(true, v.result() is ScanState.Results)
        server.takeRequest()
        assertEquals(true, server.takeRequest().body.readByteArray().toList().containsAll(listOf<Byte>(7, 8, 9)))
    }

    @Test fun photo_waits_for_the_crop_then_identifies_and_keeps_the_colour() {
        server.enqueue(MockResponse().setBody(oneItem))
        val v = vm(); v.onPhoto(byteArrayOf(1, 2))
        assertEquals(true, v.state.value is ScanState.Crop)
        assertEquals(0, server.requestCount)
        v.onCropped(byteArrayOf(3), "Blue")
        assertEquals(true, v.result() is ScanState.Results)
        assertEquals("Blue", v.color.value)
    }

    @Test fun the_pixel_sample_is_kept_for_the_colour_suggestions_until_the_next_photo() {
        server.enqueue(MockResponse().setBody(oneItem))
        val v = vm(); v.onPhoto(byteArrayOf(1))
        val sample = IntArray(4) { 0xFFC91A09.toInt() }
        v.onCropped(byteArrayOf(3), "Red", sample)
        v.result()
        assertEquals(sample, v.sample)
        v.clear()
        assertEquals(null, v.sample)
    }

    private val lamp = BundleMatch(InstalledBundle("b", "Lamps", "1", "", "", "", "", emptyList(), emptyList()), InstalledPart("lamp", "Lamp", "k"), null, FloatArray(0))
    private fun vm(found: List<BundleMatch>) = ScanViewModel(BrickognizeClient(server.url("/").toString().trimEnd('/')), { found })

    @Test fun bundle_parts_come_with_the_lego_matches() {
        server.enqueue(MockResponse().setBody(oneItem))
        val r = vm(listOf(lamp)).also { it.onCropped(byteArrayOf(1), "Red") }.result() as ScanState.Results
        assertEquals(listOf(lamp), r.bundle); assertEquals("3001", r.matches.single().id); assertEquals(false, r.offline)
    }

    @Test fun without_internet_bundle_parts_are_still_found() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(ScanState.Results(emptyList(), ScanKind.PART, listOf(lamp), offline = true), vm(listOf(lamp)).also { it.onCropped(byteArrayOf(1), "Red") }.result())
    }

    @Test fun bundles_are_only_asked_about_parts() {
        server.enqueue(MockResponse().setBody("""{"items":[]}"""))
        assertEquals(ScanState.NoMatch, vm(listOf(lamp)).also { it.setKind(ScanKind.SET); it.onCropped(byteArrayOf(1), "Red") }.result())
    }
}
