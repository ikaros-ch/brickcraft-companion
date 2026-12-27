package app.brickcraft.companion.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.recog.PartPainter
import app.brickcraft.companion.recog.RecogniseTest
import app.brickcraft.companion.recog.SIDE
import app.brickcraft.companion.recog.View
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The whole way through the app, with the real model: a bundle comes in, its parts are found everywhere. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BundlesInAppTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private val parts = mapOf("red-block" to RecogniseTest.block(40, 4, 14), "blue-block" to RecogniseTest.block(40, 1, 15))

    @Before fun setUp() {
        app.setupDone = true
        val f = File(app.cacheDir, "b.brick")
        ZipOutputStream(f.outputStream()).use { z ->
            (parts.map { (n, t) -> "parts/$n.dat" to "0 ${n.replace('-', ' ')}\n$t" } + ("bundle.json" to """{"format":1,"id":"blocks","name":"My blocks","version":"1.0","author":"Me"}""") + ("palettes/Block kit" to "a\nb\nc\n0 3001.dat\n1 Brick 2 x 4\n2 71\n0 red-block.dat\n1 red block\n2 16\n"))
                .forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
        }
        runBlocking { app.recogniser.store.install(f) }
    }
    private fun show() = compose.setContent { BrickcraftTheme { AppShell(app) } }
    private fun tab(name: String) = compose.onNodeWithTag("tab-$name").performClick()
    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test fun a_photo_of_a_bundle_part_is_recognised() = runBlocking {
        app.recogniser.work()
        val p = PartPainter().paint(RecogniseTest.mesh(parts.getValue("blue-block")), View(0.5f, 0.62f, 0.605f))!!
        val photo = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.LTGRAY); android.graphics.Canvas(it).drawBitmap(Bitmap.createBitmap(p.argb, SIDE, SIDE, Bitmap.Config.ARGB_8888), 0f, 0f, null) }
        val m = app.findInBundles(ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray())
        assertEquals(listOf("blue-block", "red-block"), m.map { it.part.id }); val pic = File(app.noBackupFilesDir, "recog/pictures/${m[0].part.key}.png"); assertTrue("$pic ${pic.length()}", pic.length() > 100)
        app.findInBundles(byteArrayOf(1, 2)); Unit // not a picture: no crash
    }

    @Test fun the_bundle_is_listed_and_can_be_removed() {
        show(); tab("More"); compose.onNodeWithText("Bundles").performScrollTo().performClick()
        compose.settle { shown("My blocks") }; compose.onNodeWithText("Version 1.0, 2 parts, by Me").assertExists()
        compose.onNodeWithText("Remove").performScrollTo().performClick()
        compose.onAllNodesWithText("Remove")[1].tap()
        compose.settle { !shown("My blocks") }
    }

    @Test fun its_parts_are_found_in_the_search() {
        show(); tab("Search"); compose.settle { shown("Part or set number, or a bundle part's name") }
        compose.onNodeWithText("Part or set number, or a bundle part's name").performTextInput("blue")
        compose.onAllNodesWithText("Search")[0].performClick()
        compose.settle { shown("blue block") }; compose.onNodeWithText("blue block").performClick()
        compose.settle { shown("Add") }; compose.onNodeWithText("Add").tap()
        compose.settle { runBlocking { app.repo.collection().first() }.any { it.partNum == "blue-block" } }
    }

    @Test fun its_palettes_can_be_copied() {
        show(); tab("Palettes"); compose.settle { shown("Block kit") }
        compose.onNodeWithText("Block kit").performClick(); compose.settle { shown("Copy to my palettes") }
        compose.onNodeWithText("Copy to my palettes").performClick(); compose.settle { shown("Copy") }; compose.onNodeWithText("Copy").tap()
        compose.settle { runBlocking { app.repo.palettes().first() }.any { it.name == "Block kit" } }
        val id = runBlocking { app.repo.palettes().first() }.first { it.name == "Block kit" }.id
        assertEquals(listOf("3001" to "Light Bluish Gray", "red-block" to ""), runBlocking { app.repo.paletteParts(id).first() }.map { it.partNum to it.colorName })
    }
}
