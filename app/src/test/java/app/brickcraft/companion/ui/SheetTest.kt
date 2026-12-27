package app.brickcraft.companion.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import app.brickcraft.companion.App
import app.brickcraft.companion.data.PaletteSummary
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SheetTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private fun sheetOpen() = compose.onAllNodesWithContentDescription("One less").fetchSemanticsNodes().isNotEmpty()

    private fun openPart(quantity: Int) {
        runBlocking { app.repo.addToCollection(PartLine("3002", "Brick 2 x 3", "Red", quantity, null)) }
        compose.setContent { BrickcraftTheme { CollectionScreen(app) } }
        compose.settle { compose.onAllNodesWithText("3002").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("3002").performClick()
        compose.settle { sheetOpen() }
    }

    @Test fun back_closes_the_sheet_only() {
        openPart(2)
        Espresso.pressBack()
        compose.settle { !sheetOpen() }
        compose.onNodeWithText("Send to PC").assertExists()
    }

    @Test fun counting_down_to_zero_closes_the_sheet() {
        openPart(1)
        compose.onNodeWithContentDescription("One less").tap()
        compose.settle { !sheetOpen() && runBlocking { app.repo.collection().first() }.isEmpty() }
    }

    @Test fun counting_up_shows_the_new_count() {
        openPart(1)
        compose.onNodeWithContentDescription("One more").tap()
        compose.settle { runBlocking { app.repo.collection().first() }.single().quantity == 2 }
        compose.settle { compose.onAllNodesWithText("2").fetchSemanticsNodes().isNotEmpty() }
    }

    @Config(sdk = [34], qualifiers = "w320dp-h400dp")
    @Test fun add_is_reachable_on_a_short_screen() {
        val palettes = (1L..8L).map { PaletteSummary(it, "Palette number $it", 3) }
        compose.setContent { BrickcraftTheme { AddDialog(palettes, "Brick 2 x 4", onDismiss = {}) { _, _, _ -> } } }
        compose.onNodeWithText("Add").performScrollTo().assertIsDisplayed()
    }
}
