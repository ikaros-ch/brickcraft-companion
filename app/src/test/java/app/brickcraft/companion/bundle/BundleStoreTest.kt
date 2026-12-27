package app.brickcraft.companion.bundle

import app.brickcraft.companion.net.NoConnectionException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BundleStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val dir by lazy { File(tmp.root, "bundles") }
    private var n = 0
    private fun brick(version: String, vararg parts: Pair<String, String>, id: String = "lamps"): File = tmp.newFile("${n++}.brick").also { f ->
        ZipOutputStream(f.outputStream()).use { z ->
            (parts.map { (p, t) -> "parts/$p.dat" to t } + ("bundle.json" to """{"format":1,"id":"$id","name":"Robot $id","version":"$version"}""") + ("palettes/Kit" to "a\nb\nc\n0 lamp.dat\n1 Lamp\n2 4\n"))
                .forEach { (name, t) -> z.putNextEntry(ZipEntry(name)); z.write(t.toByteArray()); z.closeEntry() }
        }
    }

    @Test fun installs_updates_and_removes() = runBlocking {
        val s = BundleStore(dir); s.load(); assertEquals(emptyList<InstalledBundle>(), s.bundles.value)
        s.install(brick("1.0", "lamp" to "0 Desk Lamp\n", "plug" to "0 Plug\n"), "https://github.com/me/lamps/releases/latest/download/lamps.brick")
        val one = s.bundles.value!!.single()
        assertEquals("1.0", one.version); assertEquals(listOf("Desk Lamp", "Plug"), one.parts.map { it.name }); assertEquals(4, one.palettes.single().parts.single().color)
        s.install(brick("1.1", "lamp" to "0 Desk Lamp\n", "plug" to "0 Better plug\n"))
        val two = BundleStore(dir).also { it.load() }.bundles.value!!.single() // as after a restart
        assertEquals("1.1", two.version); assertEquals(one.parts[0].key, two.parts[0].key); assertFalse(one.parts[1].key == two.parts[1].key)
        openBundle(s.brick("lamps")).close()
        s.remove("lamps"); assertTrue(s.bundles.value!!.isEmpty()); assertFalse(File(dir, "lamps").exists())
    }

    @Test fun a_bad_file_changes_nothing() = runBlocking {
        val s = BundleStore(dir); s.install(brick("1.0", "lamp" to "0 Lamp\n"))
        assertThrows(BadBundleException::class.java) { runBlocking { s.install(tmp.newFile("bad.brick").apply { writeText("no") }) } }
        assertEquals("1.0", s.bundles.value!!.single().version)
    }

    @Test fun an_update_that_was_cut_off_leaves_the_old_version() = runBlocking {
        BundleStore(dir).install(brick("1.0", "lamp" to "0 Lamp\n"))
        File(dir, "lamps").renameTo(File(dir, "lamps.old")); File(dir, "lamps.new").mkdirs()
        val s = BundleStore(dir); s.load()
        assertEquals("1.0", s.bundles.value!!.single().version); assertEquals(listOf("lamps"), dir.list()!!.toList())
        File(dir, "lamps/bundle.json").writeText("{"); val t = BundleStore(dir); t.load(); assertTrue(t.bundles.value!!.isEmpty())
    }

    @Test fun finds_parts_by_number_and_words() {
        val b = InstalledBundle("x", "X", "1", "", "", "", "", listOf(InstalledPart("octopus-relay-5v", "Relay 5V", "k1"), InstalledPart("lamp", "Desk relay lamp", "k2")), emptyList())
        fun ids(q: String) = searchParts(listOf(b), q).map { it.second.id }
        assertEquals(listOf("octopus-relay-5v", "lamp"), ids("Relay")); assertEquals(listOf("lamp"), ids("lamp.dat")); assertEquals(listOf("octopus-relay-5v"), ids("relay octopus")); assertTrue(ids(" ").isEmpty()); assertTrue(ids("3001").isEmpty())
    }

    private fun web(test: suspend (MockWebServer, BundleDownloads) -> Unit) = MockWebServer().use { w ->
        w.start(); val u = w.url("/").toString().trimEnd('/'); runBlocking { test(w, BundleDownloads(github = u, raw = u, api = u)) }
    }
    private val latest = "https://github.com/me/lamps/releases/latest/download/lamps.brick"

    @Test fun reads_the_list_and_the_newest_version() = web { w, d ->
        w.enqueue(MockResponse().setBody("| Bundle | What |\n|---|---|\n| [**Lamps**](https://github.com/me/lamps) | Lamps for robots | [Download]($latest) |\n"))
        assertEquals(listOf(ListedBundle("lamps", "Lamps", "Lamps for robots", latest)), d.list())
        assertEquals("/ikaros-ch/brickcraft/main/BUNDLES.md", w.takeRequest().path)
        w.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/me/lamps/releases/download/v1.4/lamps.brick")); assertEquals("1.4", d.newest(latest))
        w.enqueue(MockResponse().setResponseCode(404)); assertNull(d.newest(latest))
        assertNull(d.newest("https://github.com/me/lamps/releases/download/v1.0/lamps.brick"))
    }

    @Test fun finds_the_brick_of_a_repository() = web { w, d ->
        w.enqueue(MockResponse().setBody("""{"assets":[{"name":"a.zip"},{"name":"lamps.brick"}]}""")); assertEquals(latest, d.find("github.com/me/lamps/tree/main"))
        w.enqueue(MockResponse().setBody("""{"assets":[]}""")); assertNull(d.find("https://github.com/me/lamps"))
        w.enqueue(MockResponse().setResponseCode(404)); assertNull(d.find("https://github.com/me/lamps"))
        assertNull(d.find("https://example.com/me/lamps")); assertEquals(latest, d.find(" $latest "))
    }

    @Test fun downloads_with_progress_and_cleans_up_after_failures() = web { w, d ->
        val f = File(tmp.root, "d.brick"); val got = ArrayList<Float?>()
        w.enqueue(MockResponse().setBody(Buffer().write(ByteArray(200_000)))); d.download(latest, f) { got += it }
        assertEquals(200_000L, f.length()); assertEquals(1f, got.last())
        w.enqueue(MockResponse().setResponseCode(404)); assertThrows(BadBundleException::class.java) { runBlocking { d.download(latest, f) {} } }
        w.enqueue(MockResponse().setBody(Buffer().write(ByteArray(200_000))).setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
        assertThrows(NoConnectionException::class.java) { runBlocking { d.download(latest, f) {} } }; assertFalse(f.exists())
        assertThrows(BadBundleException::class.java) { runBlocking { d.download("https://example.com/x.brick", f) {} } }
    }

    private fun keys(vararg files: Pair<String, String>) = runBlocking { BundleStore(File(tmp.root, "k${n++}")).install(brick("1.0", *files)).parts.associate { it.id to it.key } }

    @Test fun a_part_counts_as_changed_when_what_it_is_made_of_changes() {
        val a = keys("a" to "0 A\n1 16 0 0 0 1 0 0 0 1 0 0 0 1 s\\x.dat\n", "b" to "0 B\n3 1 1 1 1 1 1 1 1 1 1\n", "s/x" to "0 X\n")
        val b = keys("a" to "0 A\n1 16 0 0 0 1 0 0 0 1 0 0 0 1 s\\x.dat\n", "b" to "0 B\n3 1 1 1 1 1 1 1 1 1 1\n", "s/x" to "0 X2\n")
        assertFalse(a["a"] == b["a"]); assertEquals(a["b"], b["b"])
    }

    @Test fun part_files_may_end_in_capitals() = runBlocking {
        val f = tmp.newFile("caps.brick")
        ZipOutputStream(f.outputStream()).use { z -> listOf("bundle.json" to """{"format":1,"id":"caps","name":"Caps","version":"1"}""", "parts/FOO.DAT" to "0 Foo\n").forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        assertEquals("FOO", BundleStore(dir).install(f).parts.single().id)
    }

    @Test fun what_a_cut_off_removal_leaves_is_cleaned_up() = runBlocking {
        BundleStore(dir).install(brick("1.0", "lamp" to "0 Lamp\n")); File(dir, "lamps/bundle.json").delete()
        BundleStore(dir).load(); assertFalse(File(dir, "lamps").exists())
    }
}
