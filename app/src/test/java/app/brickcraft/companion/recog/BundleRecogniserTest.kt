package app.brickcraft.companion.recog

import app.brickcraft.companion.bundle.BundleDownloads
import app.brickcraft.companion.bundle.BundleManager
import app.brickcraft.companion.bundle.BundleStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BundleRecogniserTest {
    @get:Rule val tmp = TemporaryFolder()
    private val store by lazy { BundleStore(File(tmp.root, "bundles")) }
    private val asked = AtomicInteger()
    /** In place of the model: a picture's numbers are how red, green and blue it is. Quick, and enough to tell these parts apart. */
    private val colours = Embedder { x, n ->
        asked.addAndGet(n); val all = SIDE * SIDE; val w = FloatArray(n * WHOLE)
        for (i in 0 until n) { for (c in 0..2) { var s = 0f; for (p in 0 until all) s += x[(i * 3 + c) * all + p] - 0.5f; w[i * WHOLE + c] = s / all }; toLengthOne(w, i * WHOLE, WHOLE) }
        Features(w, FloatArray(n * AREAS * SMALL))
    }
    private fun recogniser(shipped: Map<String, Known> = emptyMap(), embedder: () -> Embedder = { colours }) =
        BundleRecogniser(store, File(tmp.root, "recog"), { shipped }, { _, f -> f.writeText("picture") }, makeEmbedder = embedder)
    private var n = 0
    private fun brick(version: String, vararg parts: Pair<String, String>): File = tmp.newFile("${n++}.brick").also { f ->
        ZipOutputStream(f.outputStream()).use { z -> (parts.map { (p, t) -> "parts/$p.dat" to t } + ("bundle.json" to """{"format":1,"id":"blocks","name":"Blocks","version":"$version"}""")).forEach { (name, t) -> z.putNextEntry(ZipEntry(name)); z.write(t.toByteArray()); z.closeEntry() } }
    }
    private val red = "red" to RecogniseTest.block(40, 4, 4); private val blue = "blue" to RecogniseTest.block(40, 1, 1); private val green = "green" to RecogniseTest.block(40, 2, 2)
    private val bluePhoto = { Photo(IntArray(900) { if (it / 30 in 8..22 && it % 30 in 8..22) 0x0055BF else 0x808080 }, 30, 30) }

    @Test fun learns_a_new_bundle_by_itself_and_finds_its_parts() = runBlocking {
        val r = recogniser(); assertTrue(r.find(bluePhoto).isEmpty())
        store.install(brick("1", red, blue, "empty" to "0 Nothing\n")); r.work()
        assertEquals(2 * VIEWS, asked.get())
        val m = r.find(bluePhoto).first(); assertEquals("blue", m.part.id); assertNotNull(m.imageUrl); assertNull(r.learning.value)
        asked.set(0); val again = recogniser(); again.work(); assertEquals(0, asked.get()); assertEquals("blue", again.find(bluePhoto).first().part.id)
    }

    @Test fun an_update_learns_only_what_changed() = runBlocking {
        val r = recogniser(); store.install(brick("1", red, blue)); r.work(); asked.set(0)
        store.install(brick("2", red, green)); r.work()
        assertEquals(VIEWS, asked.get()); assertEquals(setOf("red", "green"), r.find(bluePhoto).map { it.part.id }.toSet())
        store.remove("blocks"); r.work(); assertTrue(r.find(bluePhoto).isEmpty()); assertEquals(0, File(tmp.root, "recog/known").list()!!.size)
    }

    @Test fun what_the_app_came_with_is_not_learned_again() = runBlocking {
        store.install(brick("1", red, blue))
        val known = store.bundles.value!!.single().parts.associate { p -> p.key to learn(RecogniseTest.mesh(if (p.id == "red") red.second else blue.second), PartPainter(), colours)!! }
        asked.set(0); val r = recogniser(known); r.work(); assertEquals(0, asked.get()); assertEquals("blue", r.find(bluePhoto).first().part.id)
    }

    @Test fun stopped_in_the_middle_it_goes_on_later() = runBlocking {
        store.install(brick("1", red, blue, green))
        val slow = Embedder { x, n -> Thread.sleep(20); colours.embed(x, n) }
        val r = recogniser { slow }; val job = launch(Dispatchers.Default) { r.work() }
        while ((r.learning.value?.done ?: 0) < 1) delay(5)
        job.cancelAndJoin(); assertNull(r.learning.value)
        assertTrue(File(tmp.root, "recog/known").list()!!.none { it.endsWith(".tmp") })
        recogniser().work(); assertEquals(3, recogniser().find(bluePhoto).size)
    }

    @Test fun removed_while_learning_does_no_harm() = runBlocking {
        store.install(brick("1", red, blue, green)); val r = recogniser { Embedder { x, n -> Thread.sleep(20); colours.embed(x, n) } }
        val job = async(Dispatchers.Default) { r.work() }
        while (r.learning.value == null) delay(5)
        store.remove("blocks"); job.await(); r.work(); assertTrue(r.find(bluePhoto).isEmpty())
    }

    @Test fun a_phone_that_cannot_run_the_model_finds_nothing() = runBlocking {
        store.install(brick("1", red)); val r = recogniser { throw UnsatisfiedLinkError("no library") }
        r.work(); assertTrue(r.find(bluePhoto).isEmpty()); assertNotNull(r.picture(store.bundles.value!!.single().parts.single()))
    }

    @Test fun confirmed_scans_are_kept_up_to_eight() = runBlocking {
        store.install(brick("1", red, blue)); val r = recogniser(); r.work(); val m = r.find(bluePhoto).first()
        repeat(10) { r.confirm(m) }
        assertEquals(8L * WHOLE, File(tmp.root, "recog/seen/blocks/blue.bin").length()); assertEquals("blue", r.find(bluePhoto).first().part.id)
    }

    @Test fun installing_a_file_says_how_it_went() = runBlocking {
        var changes = 0; val m = BundleManager(store, BundleDownloads(), tmp.root, this) { changes++ }
        val f = brick("1.0", red); m.installFile { f.copyTo(it, true) }; while (m.installing.value != null) delay(5)
        assertEquals("Installed Blocks 1.0", m.message.value); assertEquals(1, changes); assertTrue(f.exists())
        m.installFile { it.writeText("no") }; while (m.installing.value != null) delay(5)
        assertEquals("Can't install: it is not a .brick file (a zip)", m.message.value); assertEquals(1, changes)
        m.installLink("https://example.com"); while (m.installing.value != null) delay(5)
        assertEquals("Can't install: that isn't a link to a GitHub repository", m.message.value)
        m.remove(store.bundles.value!!.single()).join(); assertEquals(2, changes); assertTrue(store.bundles.value!!.isEmpty())
    }

    private fun damaged(): File = brick("1", red, blue).also { f ->
        // One stored file whose bytes are changed afterwards, so that reading it fails.
        val body = ("0 broken\n" + RecogniseTest.block(40, 2, 2) + "0 MARKER\n").toByteArray(); val parts = mapOf("parts/a-first.dat" to "0 First\n1 2 0 0 0 1 0 0 0 1 0 0 0 1 s/bad.dat\n".toByteArray(), "parts/s/bad.dat" to body, "parts/red.dat" to red.second.toByteArray())
        ZipOutputStream(f.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("bundle.json")); z.write("""{"format":1,"id":"blocks","name":"Blocks","version":"1"}""".toByteArray()); z.closeEntry()
            parts.forEach { (n, b) -> val e = ZipEntry(n); if (n.endsWith("bad.dat")) { e.method = ZipEntry.STORED; e.size = b.size.toLong(); e.crc = java.util.zip.CRC32().also { it.update(b) }.value }; z.putNextEntry(e); z.write(b); z.closeEntry() }
        }
        val raw = f.readBytes(); val i = String(raw, Charsets.ISO_8859_1).indexOf("MARKER"); raw[i] = 'X'.code.toByte(); f.writeBytes(raw)
    }

    @Test fun one_bad_part_does_not_stop_the_others() = runBlocking {
        store.install(damaged()); val r = recogniser(); r.work()
        assertTrue("red" in r.find(bluePhoto).map { it.part.id })
    }

    @Test fun a_passing_lack_of_memory_does_not_lose_a_part() = runBlocking {
        store.install(brick("1", red, blue)); var short = true
        recogniser { Embedder { x, n -> if (short) { short = false; throw OutOfMemoryError("full") }; colours.embed(x, n) } }.work()
        val r = recogniser(); r.work(); assertEquals(2, r.find(bluePhoto).size)
    }

    @Test fun cancelling_once_it_is_being_put_in_place_does_not_leave_it_half_done() = runBlocking {
        var changes = 0; val m = BundleManager(store, BundleDownloads(), tmp.root, this) { changes++ }
        val f = brick("1.0", red); m.installFile { f.copyTo(it, true); m.cancel() }; while (m.installing.value != null) delay(5)
        assertEquals(if (store.bundles.value.isNullOrEmpty()) 0 else 1, changes)
        lateinit var n: BundleManager; var during = 0
        n = BundleManager(store, BundleDownloads(), tmp.root, this) { during++ }
        n.installFile { f.copyTo(it, true) }; launch(Dispatchers.Default) { while (n.installing.value?.ready != true && n.installing.value != null) { }; n.cancel() }
        while (n.installing.value != null) delay(1)
        store.load(); assertEquals(store.bundles.value!!.size, during)
    }

    @Test fun many_parts_are_not_all_kept_in_memory() = runBlocking {
        store.install(brick("1", red, blue, green)); recogniser().work()
        val r = BundleRecogniser(store, File(tmp.root, "recog"), { emptyMap() }, { _, f -> f.writeText("p") }, keep = 1) { colours }
        r.work(); assertEquals("blue", r.find(bluePhoto).first().part.id); assertEquals("blue", r.find(bluePhoto).first().part.id); assertEquals(3, r.find(bluePhoto).size)
    }
}
