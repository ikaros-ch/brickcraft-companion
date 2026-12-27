package app.brickcraft.companion.bundle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BundleFileTest {
    @get:Rule val tmp = TemporaryFolder()

    private val json = """{"format":1,"id":"lamps","name":"Robot lamps","version":"1.2.0","author":"Me","about":"Lamps","page":"https://github.com/me/lamps","brickcraft":"6.0.0"}"""
    private val lamp = "0 台灯\n3 4 0 0 0 1 0 0 0 1 0\n"
    private fun brick(vararg files: Pair<String, String>, name: String = "x.brick"): File = tmp.newFile(name).also { f ->
        ZipOutputStream(f.outputStream()).use { z -> files.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }
    private fun refused(f: File): String = assertThrows(BadBundleException::class.java) { openBundle(f).close() }.message!!

    @Test fun reads_info_parts_and_palettes() {
        val f = brick(
            "bundle.json" to "\uFEFF$json", "parts/lamp.dat" to lamp, "parts/plain.dat" to "0 FILE plain.dat\r\n0 Plain Block\r\n0 Name: plain.dat\r\n", "parts/s/piece.dat" to "0 Piece\n",
            "part-extras.txt" to "# note\nname lamp = Desk Lamp\nconn lamp = Rj11 0 0 0 0 0 1\n", "palettes/Lamp kit" to "~*Lamp kit\n0\n-1\n0 3001.dat\n1 Brick 2 x 4\n2 4\n4 10\n0 lamp.dat\n1 Lamp\n",
            "connectivity/lamp.conn" to "x", "setup.exe" to "x",
        )
        openBundle(f).use { b ->
            assertEquals(BundleInfo("lamps", "Robot lamps", "1.2.0", "Me", "Lamps", "https://github.com/me/lamps"), b.info)
            assertEquals(listOf(BundlePart("lamp", "Desk Lamp"), BundlePart("plain", "Plain Block")), b.parts)
            assertEquals(listOf(BundlePalette("Lamp kit", listOf(PaletteEntry("3001", "Brick 2 x 4", 4, 10), PaletteEntry("lamp", "Lamp", null, null)))), b.palettes)
        }
    }

    @Test fun a_folder_zipped_as_a_whole_works_too() =
        openBundle(brick("my-lamps/bundle.json" to json, "my-lamps/parts/lamp.dat" to lamp)).use { assertEquals("lamp", it.parts.single().id) }

    @Test fun refuses_what_is_not_a_bundle() {
        assertTrue("zip" in refused(tmp.newFile("no.brick").apply { writeText("hello") }))
        assertTrue("bundle.json" in refused(brick("parts/a.dat" to lamp)))
        assertTrue("can't be read" in refused(brick("bundle.json" to "{", name = "b.brick")))
        assertTrue("newer" in refused(brick("bundle.json" to json.replace("\"format\":1", "\"format\":2"), name = "c.brick")))
        assertTrue("name and a version" in refused(brick("bundle.json" to json.replace("1.2.0", ""), name = "d.brick")))
        listOf("../up", "Lamps", "mine", "-a", "a".repeat(41)).forEachIndexed { i, id ->
            assertTrue(id, "id" in refused(brick("bundle.json" to json.replace("\"lamps\"", "\"$id\""), name = "id$i.brick")))
        }
    }

    @Test fun refuses_names_that_leave_the_folder() {
        listOf("parts/../../x.dat", "parts\\..\\..\\x.dat", "/parts/x.dat", "parts/con.dat", "parts/a:b.dat").forEachIndexed { i, n ->
            refused(brick("bundle.json" to json, n to lamp, name = "n$i.brick"))
        }
        assertTrue("twice" in refused(brick("bundle.json" to json, "parts/a.dat" to lamp, "parts/A.dat" to lamp, name = "twice.brick")))
    }

    @Test fun refuses_files_over_the_limit() {
        val f = brick("bundle.json" to json, "parts/a.dat" to "0 A\n" + "x".repeat(5000))
        assertThrows(BadBundleException::class.java) { openBundle(f, BundleLimits(file = 4000)).close() }
        assertThrows(BadBundleException::class.java) { openBundle(f, BundleLimits(all = 4000)).close() }
        assertThrows(BadBundleException::class.java) { openBundle(f, BundleLimits(files = 1)).close() }
    }

    @Test fun only_bricks_in_github_releases_are_downloaded() {
        assertTrue(isBrickUrl("https://github.com/me/lamps/releases/latest/download/lamps.brick"))
        assertTrue(isBrickUrl("https://github.com/me/lamps/releases/download/v1.0/lamps.brick"))
        listOf("http://github.com/me/lamps/releases/latest/download/lamps.brick", "https://github.com.evil.com/a/b/releases/latest/download/c.brick",
            "https://github.com/me/lamps/raw/main/lamps.brick", "https://github.com/me/../releases/latest/download/l.brick", "https://github.com/me/lamps/releases/latest/download/l.exe",
        ).forEach { assertFalse(it, isBrickUrl(it)) }
    }

    @Test fun a_repository_link_is_understood_however_it_is_pasted() {
        listOf("https://github.com/me/lamps", " github.com/me/lamps/ ", "https://github.com/me/lamps.git", "https://www.github.com/me/lamps/releases/tag/v1", "https://github.com/me/lamps?tab=readme#x").forEach {
            assertEquals(it, "me/lamps", githubRepo(it))
        }
        listOf("", "me", "https://gitlab.com/me/lamps", "https://github.com/me").forEach { assertEquals(it, null, githubRepo(it)) }
    }

    @Test fun reads_the_list_of_bundles() {
        val md = "# Bundles\n| Bundle | What | Get it |\n|---|---|---|\n| [Robot **lamps**](https://github.com/me/lamps) | 3 lamps | [Download](https://github.com/me/lamps/releases/latest/download/lamps.brick) |\n| [Other](https://x.y) | no file | - |\n"
        assertEquals(listOf(ListedBundle("lamps", "Robot lamps", "3 lamps", "https://github.com/me/lamps/releases/latest/download/lamps.brick")), readBundleList(md))
    }

    @Test fun a_small_zip_with_huge_text_is_refused() {
        val big = tmp.newFile("big.brick"); val zeros = ByteArray(1 shl 20) { '0'.code.toByte() }
        fun write(name: String) = ZipOutputStream(big.outputStream()).use { z -> z.putNextEntry(ZipEntry("bundle.json")); z.write(json.toByteArray()); z.closeEntry(); z.putNextEntry(ZipEntry(name)); repeat(40) { z.write(zeros) }; z.closeEntry() }
        write("part-extras.txt"); assertTrue("too long" in refused(big))
        write("palettes/Kit"); assertTrue("too long" in refused(big))
        write("parts/a.dat"); openBundle(big).use { assertTrue(it.parts.single().name.length <= 200) } // one endless line
    }
}
