package app.brickcraft.companion.net

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class RebrickableClientTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer().also { it.start() } }
    @After fun tearDown() = server.shutdown()

    private fun client(key: String = "KEY") =
        RebrickableClient(key, baseUrl = server.url("/lego").toString().trimEnd('/'))

    private fun line(part: String, color: String, qty: Int, spare: Boolean) =
        """{"part":{"part_num":"$part","name":"Part $part","part_img_url":"http://img/$part.png"},"color":{"name":"$color"},"quantity":$qty,"is_spare":$spare}"""

    @Test fun normalizeSetNum_adds_suffix() {
        assertEquals("75192-1", normalizeSetNum("75192"))
        assertEquals("75192-2", normalizeSetNum("75192-2"))
        assertEquals("75192-1", normalizeSetNum(" 75192 "))
    }

    @Test fun part_sends_key_header_and_parses() = runTest {
        server.enqueue(MockResponse().setBody("""{"part_num":"3001","name":"Brick 2 x 4","part_img_url":"http://img/3001.png"}"""))
        val p = client().part("3001")
        assertEquals(PartInfo("3001", "Brick 2 x 4", "http://img/3001.png"), p)
        val req = server.takeRequest()
        assertEquals("key KEY", req.getHeader("Authorization"))
        assertEquals("/lego/parts/3001/", req.path)
    }

    @Test fun part_colours_take_rgb_from_the_colour_list_fetched_once() = runTest {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest) = when (request.path!!.substringBefore('?')) {
                "/lego/colors/" -> MockResponse().setBody("""{"next":null,"results":[{"id":4,"name":"Red","rgb":"C91A09","is_trans":false},{"id":0,"name":"Black","rgb":"05131D"},{"id":9999,"name":"[No Color/Any Color]","rgb":"05131D"}]}""")
                "/lego/parts/3001/colors/" -> MockResponse().setBody("""{"next":null,"results":[{"color_id":0,"color_name":"Black","num_sets":120},{"color_id":4,"color_name":"Red","num_sets":900},{"color_id":9999,"color_name":"[No Color/Any Color]","num_sets":3},{"color_id":77,"color_name":"Pearl Gold","num_sets":2}]}""")
                "/lego/parts/nope/colors/" -> MockResponse().setResponseCode(404)
                else -> MockResponse().setResponseCode(500)
            }
        }
        val c = client()
        val expected = listOf(PartColor("Red", 0xC91A09, 900), PartColor("Black", 0x05131D, 120), PartColor("Pearl Gold", null, 2))
        assertEquals(expected, c.partColors("3001"))
        assertEquals(expected, c.partColors("3001"))
        assertEquals(emptyList<PartColor>(), c.partColors("nope"))
        val paths = List(server.requestCount) { server.takeRequest().path!! }
        assertEquals(1, paths.count { it.startsWith("/lego/colors/") })
    }

    @Test fun part_returns_null_on_404() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"detail":"Not found."}"""))
        assertNull(client().part("nope"))
    }

    @Test fun set_normalizes_number_and_parses() = runTest {
        server.enqueue(MockResponse().setBody("""{"set_num":"75192-1","name":"Millennium Falcon","year":2017,"set_img_url":"http://img/s.png"}"""))
        assertEquals(SetInfo("75192-1", "Millennium Falcon", 2017, "http://img/s.png"), client().set("75192"))
        assertEquals("/lego/sets/75192-1/", server.takeRequest().path)
    }

    @Test fun setParts_follows_next_pages_and_drops_spares() = runTest {
        val page2 = server.url("/lego/sets/75192-1/parts/?page=2").toString()
        server.enqueue(MockResponse().setBody("""{"next":"$page2","results":[${line("3001", "Red", 4, false)},${line("3002", "Blue", 1, true)}]}"""))
        server.enqueue(MockResponse().setBody("""{"next":null,"results":[${line("3003", "Black", 2, false)}]}"""))
        val lines = client().setParts("75192")
        assertEquals(listOf("3001", "3003"), lines.map { it.partNum })
        assertEquals(PartLine("3001", "Part 3001", "Red", 4, "http://img/3001.png"), lines[0])
        assertEquals(2, server.requestCount)
    }

    @Test fun missing_key_throws() = runTest {
        try {
            client("").part("3001")
            fail("expected MissingKeyException")
        } catch (e: MissingKeyException) {
            // expected
        }
    }

    @Test fun rejected_key_says_so_instead_of_no_connection() = runTest {
        server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(401))
        try {
            client("BAD").part("3001")
            fail("expected MissingKeyException")
        } catch (e: MissingKeyException) {
            assertEquals(true, e.message!!.contains("rejected"))
        }
    }

    @Test fun network_failure_throws_NoConnection() = runTest {
        val c = client()
        server.shutdown()
        try {
            c.part("3001")
            fail("expected NoConnectionException")
        } catch (e: NoConnectionException) {
            // expected
        }
    }
}
