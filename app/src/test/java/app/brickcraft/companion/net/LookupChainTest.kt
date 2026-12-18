package app.brickcraft.companion.net

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LookupChainTest {
    private val offPart = PartInfo("3001", "offline", null)
    private val onPart = PartInfo("3001", "online", null)

    private class FakeOffline(override var ready: Boolean, override var busy: Boolean = false, val part: PartInfo? = null) : OfflineSource {
        override suspend fun part(partNum: String) = part
        override suspend fun set(setNum: String): SetInfo? = null
        override suspend fun setParts(setNum: String): List<PartLine>? = null
    }

    private class FakeOnline(val part: PartInfo?, val fail: Exception? = null) : LegoSource {
        var calls = 0
        override suspend fun part(partNum: String): PartInfo? { calls++; fail?.let { throw it }; return part }
        override suspend fun set(setNum: String): SetInfo? { calls++; fail?.let { throw it }; return null }
        override suspend fun setParts(setNum: String): List<PartLine> { calls++; fail?.let { throw it }; return listOf(PartLine("1", "a", "Red", 1, null)) }
    }

    @Test fun offline_answer_wins_without_network() = runTest {
        val online = FakeOnline(onPart)
        assertEquals(offPart, LookupChain(FakeOffline(true, part = offPart), online) { true }.part("3001"))
        assertEquals(0, online.calls)
    }

    @Test fun missing_offline_falls_back_to_api_when_key_set() = runTest {
        assertEquals(onPart, LookupChain(FakeOffline(true), FakeOnline(onPart)) { true }.part("3001"))
    }

    @Test fun missing_offline_and_no_key_is_not_found_not_an_error() = runTest {
        val online = FakeOnline(onPart)
        assertEquals(null, LookupChain(FakeOffline(true), online) { false }.part("3001"))
        assertEquals(0, online.calls)
    }

    @Test fun fallback_offline_errors_become_not_found() = runTest {
        assertEquals(null, LookupChain(FakeOffline(true), FakeOnline(null, NoConnectionException())) { true }.part("3001"))
    }

    @Test fun set_parts_fall_back_to_api_for_sets_missing_offline() = runTest {
        assertEquals(1, LookupChain(FakeOffline(true), FakeOnline(null)) { true }.setParts("1-1").size)
    }

    @Test fun no_database_uses_api() = runTest {
        assertEquals(onPart, LookupChain(FakeOffline(false), FakeOnline(onPart)) { true }.part("3001"))
    }

    @Test fun nothing_set_up_asks_for_settings() = runTest {
        try { LookupChain(FakeOffline(false), FakeOnline(onPart)) { false }.part("3001"); fail() } catch (e: MissingKeyException) {
            assertTrue(e.message!!.contains("Settings tab"))
        }
    }

    @Test fun while_downloading_says_so() = runTest {
        try { LookupChain(FakeOffline(false, busy = true), FakeOnline(onPart)) { false }.part("3001"); fail() } catch (e: MissingKeyException) {
            assertTrue(e.message!!.contains("still downloading"))
        }
    }
}
