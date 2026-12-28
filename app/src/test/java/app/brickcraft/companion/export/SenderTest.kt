package app.brickcraft.companion.export

import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.bundle.BundleFile
import app.brickcraft.companion.bundle.openBundle
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SenderTest {
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private var time = 1_800_000_000_000L
    private fun sender() = Sender(app, app.repo, { listOf("lamp" to "Lamps", "3001" to "Bricks") }) { time += 1000; time }
    private suspend fun add(palette: String, part: String) = app.repo.add(listOf(Dest.NewPalette(palette)), PartLine(part, "Part", "Red", 1, null))
    private suspend fun palette(name: String) = app.repo.palettes().first().first { it.name == name }
    private fun <T> read(f: SendFile, use: (BundleFile) -> T) = openBundle(File(f.path)).use(use)

    @Test fun sending_a_palette_again_brings_the_same_bundle_up_to_date() = runBlocking {
        add("Castle", "3001"); val a = read(sender().palette(palette("Castle"))) { it.info }
        app.repo.deletePalette(palette("Castle").id); add("Castle", "3002") // made anew
        val s = sender().palette(palette("Castle")); val b = read(s) { it.info }
        assertEquals(a.id, b.id); assertNotEquals(a.version, b.version); assertEquals("Castle.brick", File(s.path).name)
        assertTrue(a.id, a.id.matches(Regex("companion-[0-9a-f]{8}-p[0-9a-f]{8}")))
        add("Ship", "3001"); assertNotEquals(a.id, read(sender().palette(palette("Ship"))) { it.info.id })
    }

    @Test fun after_send_all_a_palette_of_it_brings_that_bundle_up_to_date() = runBlocking {
        add("Castle", "3001"); add("Ship", "3002"); app.repo.createPalette("Empty")
        val all = sender().palettes(); assertEquals(listOf("Castle", "Ship"), read(all) { b -> b.palettes.map { it.name } }); val id = read(all) { it.info.id }
        // Closing the sheet sends nothing.
        assertNotEquals(id, read(sender().palette(palette("Castle"))) { it.info.id })
        sender().sent(all); add("Castle", "3003")
        val again = sender().palette(palette("Castle")); assertEquals(id, read(again) { it.info.id }); assertTrue(again.together)
        assertEquals(listOf("3001", "3003"), read(again) { b -> b.palettes.first { it.name == "Castle" }.parts.map { it.part }.sorted() })
        // BrickCraft lists the palette of the bundle whose id comes first.
        add("New", "3001"); val single = read(sender().palette(palette("New"))) { it.info.id }; assertTrue(id < single)
    }

    @Test fun a_bundle_part_without_a_colour_is_sent_with_its_bundles() = runBlocking {
        val s = Sender(app, app.repo, { listOf("lamp" to "Lamps") }, { if (it == "lamp") "Light Bluish Gray" else "" }) { time += 1000; time }
        val f = s.collection("I", listOf(PartLine("lamp", "Lamp", "", 1, null), PartLine("3001", "Brick", "Red", 1, null)))
        assertEquals(mapOf("lamp" to 71, "3001" to 4), read(f) { b -> b.palettes.single().parts.associate { it.part to it.color } })
    }

    @Test fun the_collection_goes_with_its_counts() = runBlocking {
        val f = sender().collection("Ikaros", listOf(PartLine("3001", "Brick", "Red", 3, null, "1-1"), PartLine("3001", "Brick", "Red", 2, null, "")))
        assertEquals("Ikaros's collection.brick", File(f.path).name)
        read(f) { b -> assertEquals("Ikaros's collection", b.palettes.single().name); assertEquals(5, b.palettes.single().parts.single().quantity) }
    }

    @Test fun the_list_of_ldraw_names_is_used() = runBlocking {
        val f = sender().collection("I", listOf(PartLine("3001a", "Brick", "Red", 1, null), PartLine("6538c", "Axle Connector", "Black", 1, null)))
        assertEquals(listOf("3001", "59443"), read(f) { b -> b.palettes.single().parts.map { it.part } })
    }

    @Test fun a_file_that_may_still_be_on_its_way_is_left_alone() = runBlocking {
        add("Castle", "3001"); val a = sender().palette(palette("Castle")); val before = File(a.path).readBytes().toList()
        add("Castle", "3002"); val b = sender().palette(palette("Castle"))
        assertNotEquals(a.path, b.path); assertEquals(before, File(a.path).readBytes().toList())
        time += 3 * 3_600_000; sender().palettes(); assertEquals(1, File(app.cacheDir, "send").listFiles()!!.size)
    }

    @Test fun it_says_which_bundles_the_pc_needs() = runBlocking {
        add("Robots", "Lamp"); assertEquals(listOf("Lamps"), sender().palette(palette("Robots")).needs)
        add("Castle", "3002"); assertEquals(emptyList<String>(), sender().palette(palette("Castle")).needs)
    }
}
