package app.brickcraft.companion.ui

import androidx.compose.ui.test.onNodeWithContentDescription
import app.brickcraft.companion.net.UpdateChecker
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import app.brickcraft.companion.App
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppShellTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()

    private val github = MockWebServer()

    @Before fun setUp() { app.setupDone = true; github.start(); app.updates = UpdateChecker(url = github.url("/latest").toString()) }
    @After fun tearDown() = github.shutdown()

    private fun newest(version: String) = github.enqueue(MockResponse().setBody("""{"tag_name":"v$version","html_url":"https://page","assets":[{"name":"app.apk","browser_download_url":"https://dl/app.apk"}]}"""))

    private fun show(fontScale: Float = 1f) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) { BrickcraftTheme { AppShell(app) } }
    }
    private fun tab(name: String) = compose.onNodeWithTag("tab-$name")
    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test fun more_has_the_three_links() {
        show()
        tab("More").performClick()
        tab("More").assertIsSelected()
        val site = "https://ikaros-ch.github.io/brickcraft/"
        for ((name, url) in listOf("BrickCraft website" to site, "3D viewer" to site + "viewer.html", "Stud.io parts" to site + "studio-parts.html")) {
            compose.onNodeWithText(name).performClick()
            compose.waitForIdle()
            assertEquals(url, shadowOf(app).nextStartedActivity.dataString)
        }
    }

    @Test fun no_browser_shows_a_message() {
        openUrl(object : ContextWrapper(app) {
            override fun startActivity(intent: Intent?) = throw ActivityNotFoundException()
        }, "https://example.com")
        assertEquals("No browser found on this phone", ShadowToast.getTextOfLatestToast())
    }

    @Test fun back_on_settings_returns_to_more() {
        show()
        tab("More").performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        compose.settle { shown("Parts database") }
        Espresso.pressBack()
        compose.settle { shown("BrickCraft online") }
    }

    @Config(sdk = [34], qualifiers = "w320dp-h640dp")
    @Test fun all_tabs_fit_a_narrow_phone_with_large_text() {
        show(fontScale = 1.5f)
        val names = listOf("Scan", "Search", "Collection", "Palettes", "More")
        val bounds = names.map { tab(it).assertIsDisplayed(); tab(it).getUnclippedBoundsInRoot() }
        bounds.forEach { assertTrue("$it", it.bottom - it.top >= 48.dp && it.top == bounds[0].top && it.right <= 320.5.dp) }
    }

    @Test fun an_open_palette_is_still_open_after_changing_tab() {
        runBlocking { app.repo.add(listOf(Dest.NewPalette("Castle")), PartLine("3001", "Brick 2 x 4", "Red", 1, null)) }
        show()
        tab("Palettes").performClick()
        compose.settle { shown("Castle") }
        compose.onNodeWithText("Castle").performClick()
        compose.settle { shown("Delete palette") }
        tab("Search").performClick()
        compose.settle { !shown("Delete palette") }
        tab("Palettes").performClick()
        compose.settle { shown("Delete palette") }
    }

    @Test fun opening_the_app_tells_about_a_new_version_and_downloads_it() {
        newest("99.1.0")
        show()
        compose.settle { shown("Version 99.1.0 is out") }
        compose.onNodeWithText("Download").performClick()
        assertEquals("https://dl/app.apk", shadowOf(app).nextStartedActivity.dataString)
    }

    @Test fun the_notice_can_be_closed() {
        newest("99.1.0")
        show()
        compose.settle { shown("Version 99.1.0 is out") }
        compose.onNodeWithContentDescription("Not now").performClick()
        compose.settle { !shown("Version 99.1.0 is out") }
    }

    @Test fun without_a_newer_version_or_a_connection_nothing_is_said() {
        newest("0.0.1")
        show()
        github.takeRequest(5, java.util.concurrent.TimeUnit.SECONDS)!!
        repeat(10) { Thread.sleep(30); compose.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        assertTrue(compose.onAllNodesWithText("is out", substring = true).fetchSemanticsNodes().isEmpty())
        assertEquals(0, ShadowToast.shownToastCount())
    }
}
