package app.brickcraft.companion.net

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class BrickognizeClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: BrickognizeClient

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        client = BrickognizeClient(baseUrl = server.url("/").toString().trimEnd('/'))
    }

    @After fun tearDown() = server.shutdown()

    private fun json(vararg items: String) =
        """{"listing_id":"x","bounding_box":{},"items":[${items.joinToString(",")}]}"""

    private fun item(id: String, score: Double) =
        """{"id":"$id","name":"Brick $id","img_url":"http://img/$id.png","external_sites":[],"category":null,"type":"part","score":$score}"""

    @Test fun identify_parses_items_sorted_by_score() = runTest {
        server.enqueue(MockResponse().setBody(json(item("3002", 0.2), item("3001", 0.9), item("3003", 0.5))))
        val r = client.identify(byteArrayOf(1, 2, 3), ScanKind.PART)
        assertEquals(listOf("3001", "3003", "3002"), r.map { it.id })
        assertEquals(Match("3001", "Brick 3001", "http://img/3001.png", 0.9), r[0])
    }

    @Test fun identify_posts_multipart_query_image_to_kind_path() = runTest {
        server.enqueue(MockResponse().setBody(json()))
        client.identify(byteArrayOf(1, 2, 3), ScanKind.SET)
        val req = server.takeRequest()
        assertEquals("/predict/sets/", req.path)
        assertEquals("POST", req.method)
        assertTrue(req.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        assertTrue(req.body.readUtf8().contains("name=\"query_image\""))
    }

    @Test fun identify_returns_empty_list_when_no_items() = runTest {
        server.enqueue(MockResponse().setBody(json()))
        assertEquals(emptyList<Match>(), client.identify(byteArrayOf(1), ScanKind.FIG))
    }

    @Test fun identify_throws_NoConnection_when_server_down() = runTest {
        server.shutdown()
        try {
            client.identify(byteArrayOf(1), ScanKind.PART)
            fail("expected NoConnectionException")
        } catch (e: NoConnectionException) {
            // expected
        }
    }

    @Test fun identify_throws_NoConnection_on_http_error() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("busy"))
        try {
            client.identify(byteArrayOf(1), ScanKind.PART)
            fail("expected NoConnectionException")
        } catch (e: NoConnectionException) {
            // expected: a failed service is shown as "No connection", not a crash
        }
    }

    @Test fun identify_throws_NoConnection_when_the_answer_is_something_else() = runTest {
        server.enqueue(MockResponse().setBody("<html>Log in to the Wi-Fi</html>")); server.enqueue(MockResponse())
        repeat(2) { try { client.identify(byteArrayOf(1), ScanKind.PART); fail("expected NoConnectionException") } catch (e: NoConnectionException) { } }
    }
}
