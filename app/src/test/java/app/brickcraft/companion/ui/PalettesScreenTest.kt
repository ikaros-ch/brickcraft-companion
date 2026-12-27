package app.brickcraft.companion.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.bundle.openBundle
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.net.PartLine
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PalettesScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private fun names() = runBlocking { app.repo.palettes().first().map { it.name } }

    @Before fun setUp() = runBlocking {
        app.repo.add(listOf(Dest.NewPalette("Castle")), PartLine("3001", "Brick 2 x 4", "Red", 1, null))
        app.repo.add(listOf(Dest.NewPalette("Ship")), PartLine("3002", "Brick 2 x 3", "Blue", 1, null))
    }

    private fun show() {
        // As in the app: the screen fills a box under the tabs.
        compose.setContent { BrickcraftTheme { Box(Modifier.fillMaxSize()) { PalettesScreen(app) } } }
        compose.settle { compose.onAllNodesWithText("Ship").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun long_press_selects_palettes_and_delete_removes_them() {
        show()
        compose.onNodeWithText("Castle").assertTextContains("1 part")
        compose.onNodeWithText("Castle").performTouchInput { longClick() }
        compose.onNodeWithText("1 selected").assertExists()
        compose.onNodeWithText("Delete").performClick()
        compose.onAllNodesWithText("Delete").onLast().performClick()
        compose.settle { names() == listOf("Ship") }
    }

    @Test fun the_selection_bar_sits_above_the_list_not_on_it() {
        show()
        compose.onNodeWithText("Castle").performTouchInput { longClick() }
        val bar = compose.onNodeWithText("1 selected").getUnclippedBoundsInRoot()
        val first = compose.onNodeWithText("Custom parts from the PC (0)").getUnclippedBoundsInRoot()
        assertTrue("list top ${first.top} is above the bar's bottom ${bar.bottom}", first.top >= bar.bottom)
        assertEquals(listOf("Castle", "Ship"), names().sorted())
    }

    @Test fun send_all_makes_a_brick_file_with_every_palette() {
        show()
        compose.onNodeWithText("Send all to PC").performClick()
        compose.settle { compose.onAllNodesWithText("My palettes.brick").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("It has all your palettes: Castle, Ship.").assertExists()
        compose.onNodeWithText("Share").assertExists() // sharing itself needs real paths: FileProvider doesn't work in tests on Windows
        openBundle(java.io.File(app.cacheDir, "send").walk().first { it.name == "My palettes.brick" }).use { b -> assertEquals(listOf("Castle", "Ship"), b.palettes.map { it.name }) }
    }

    @Test fun one_palette_is_sent_from_its_page() {
        show()
        compose.onNodeWithText("Ship").performClick()
        compose.settle { compose.onAllNodesWithText("Send to PC").fetchSemanticsNodes().isNotEmpty() }
        compose.settle { compose.onAllNodesWithText("3002").fetchSemanticsNodes().isNotEmpty() } // the button waits for the parts
        compose.onNodeWithText("Send to PC").performClick()
        compose.settle { compose.onAllNodesWithText("Ship.brick").fetchSemanticsNodes().isNotEmpty() }
    }
}
