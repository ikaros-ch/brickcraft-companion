package app.brickcraft.companion.ui

import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.RebrickableClient
import app.brickcraft.companion.net.SetInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SearchViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private lateinit var server: MockWebServer
    private val paths = mutableListOf<String>()
    private var routes = mapOf<String, String>()

    @Before fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    paths += request.path!!.substringBefore('?')
                    return routes[request.path!!.substringBefore('?')]?.let { MockResponse().setBody(it) }
                        ?: MockResponse().setResponseCode(404).setBody("{}")
                }
            }
            start()
        }
    }

    @After fun tearDown() = server.shutdown()

    private fun vm(key: String = "KEY") =
        SearchViewModel(RebrickableClient(key, server.url("/lego").toString().trimEnd('/')))

    private fun SearchViewModel.result(): SearchState = runBlocking {
        withTimeout(5000) { state.first { it != SearchState.Loading } }
    }

    private val partJson = """{"part_num":"3001","name":"Brick 2 x 4","part_img_url":null}"""
    private val setJson = """{"set_num":"75192-1","name":"Falcon","year":2017,"set_img_url":null}"""
    private val setPartsJson = """{"next":null,"results":[{"part":{"part_num":"3001","name":"Brick 2 x 4"},"color":{"name":"Red"},"quantity":4,"is_spare":false}]}"""

    @Test fun blank_query_stays_Idle_and_sends_nothing() {
        val v = vm(); v.search("   ")
        assertEquals(SearchState.Idle, v.result())
        assertEquals(0, server.requestCount)
    }

    @Test fun numeric_query_finds_part_first() {
        routes = mapOf("/lego/parts/3001/" to partJson)
        val v = vm(); v.search("3001")
        assertEquals(SearchState.Part(PartInfo("3001", "Brick 2 x 4", null)), v.result())
        assertEquals(listOf("/lego/parts/3001/"), paths)
    }

    @Test fun numeric_query_falls_back_to_set_with_parts() {
        routes = mapOf("/lego/sets/75192-1/" to setJson, "/lego/sets/75192-1/parts/" to setPartsJson)
        val v = vm(); v.search("75192")
        assertEquals(
            SearchState.Set(SetInfo("75192-1", "Falcon", 2017, null), listOf(PartLine("3001", "Brick 2 x 4", "Red", 4, null))),
            v.result(),
        )
        assertEquals("/lego/parts/75192/", paths.first())
    }

    @Test fun query_with_dash_goes_straight_to_set() {
        routes = mapOf("/lego/sets/75192-1/" to setJson, "/lego/sets/75192-1/parts/" to setPartsJson)
        val v = vm(); v.search("75192-1")
        assertEquals(true, v.result() is SearchState.Set)
        assertFalse(paths.any { it.startsWith("/lego/parts/") })
    }

    @Test fun nothing_found_gives_NotFound() {
        val v = vm(); v.search("99999999")
        assertEquals(SearchState.NotFound, v.result())
    }

    @Test fun blank_key_gives_NoKey() {
        val v = vm(key = ""); v.search("3001")
        assertEquals(true, v.result() is SearchState.NoKey)
    }

    @Test fun server_down_gives_NoConnection() {
        val v = vm(); server.shutdown(); v.search("3001")
        assertEquals(SearchState.NoConnection, v.result())
    }
}
