package app.brickcraft.companion.net

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UpdateCheckerTest {
    private lateinit var server: MockWebServer
    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.shutdown()

    private fun checker() = UpdateChecker(url = server.url("/repos/x/y/releases/latest").toString())
    private fun release(tag: String) = """{"tag_name":"$tag","html_url":"https://github.com/x/y/releases/tag/$tag",
        "assets":[{"name":"notes.txt","browser_download_url":"https://dl/notes.txt"},{"name":"app-debug.apk","browser_download_url":"https://dl/$tag/app-debug.apk"}]}"""

    @Test fun version_numbers_compare_by_number_not_text() {
        assertTrue(isNewer("v0.4.0", "0.3.1"))
        assertTrue(isNewer("v0.10.0", "0.9.9"))
        assertTrue(isNewer("1.0", "0.9.9"))
        assertTrue(isNewer("0.3.1.1", "0.3.1"))
        assertFalse(isNewer("v0.3.1", "0.3.1"))
        assertFalse(isNewer("v0.3.0", "0.3.1"))
        assertFalse(isNewer("0.4.0-beta", "0.4.0"))
    }

    @Test fun newer_release_offers_its_apk() = runTest {
        server.enqueue(MockResponse().setBody(release("v0.5.0")))
        assertEquals(UpdateResult.Available("0.5.0", "https://dl/v0.5.0/app-debug.apk", "https://github.com/x/y/releases/tag/v0.5.0"), checker().check("0.4.0"))
        val req = server.takeRequest()
        assertEquals("/repos/x/y/releases/latest", req.path)
        assertEquals("application/vnd.github+json", req.getHeader("Accept"))
    }

    @Test fun same_or_older_release_is_up_to_date() = runTest {
        server.enqueue(MockResponse().setBody(release("v0.4.0")))
        server.enqueue(MockResponse().setBody(release("v0.3.1")))
        assertEquals(UpdateResult.UpToDate("0.4.0"), checker().check("0.4.0"))
        assertEquals(UpdateResult.UpToDate("0.4.0"), checker().check("0.4.0"))
    }

    @Test fun release_without_apk_points_to_its_page() = runTest {
        server.enqueue(MockResponse().setBody("""{"tag_name":"v9.0.0","html_url":"https://page","assets":[]}"""))
        assertEquals(UpdateResult.Available("9.0.0", null, "https://page"), checker().check("0.4.0"))
    }

    @Test fun server_error_or_no_connection_fails_politely() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        assertTrue(checker().check("0.4.0") is UpdateResult.Failed)
        server.shutdown()
        assertTrue(checker().check("0.4.0") is UpdateResult.Failed)
    }
}
