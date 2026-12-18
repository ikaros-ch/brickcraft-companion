package app.brickcraft.companion.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.data.SetRef
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CollectionScreenTest {
    @get:Rule val compose = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<App>()
    private fun collection() = runBlocking { app.repo.collection().first() }

    @Before fun setUp() = runBlocking {
        app.repo.addAll(listOf(Dest.Collection), listOf(PartLine("3001", "Brick 2 x 4", "Red", 2, null), PartLine("3002", "Brick 2 x 3", "Red", 1, null)), SetRef("75192-1", "Millennium Falcon", null))
        app.repo.addToCollection(PartLine("3003", "Brick 2 x 2", "Blue", 5, null))
    }

    private fun show() {
        compose.setContent { BrickcraftTheme { CollectionScreen(app) } }
        compose.settle { compose.onAllNodesWithText("3003").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun long_press_selects_taps_add_more_and_delete_removes_them() {
        show()
        compose.onNodeWithText("3001").performTouchInput { longClick() }
        compose.onNodeWithText("1 selected").assertExists()
        compose.onNodeWithText("3002").performClick()
        compose.onNodeWithText("2 selected").assertExists()
        compose.onNodeWithText("Delete").performClick()
        compose.onAllNodesWithText("Delete").onLast().performClick() // the dialog's button
        compose.settle { collection().map { it.partNum } == listOf("3003") }
        compose.onNodeWithText("Send to PC").assertExists() // the selection bar is gone
    }

    @Test fun a_tap_while_selecting_unselects_and_done_leaves_selection() {
        show()
        compose.onNodeWithText("3001").performTouchInput { longClick() }
        compose.onNodeWithText("3001").performClick()
        compose.onNodeWithText("Send to PC").assertExists() // nothing selected any more
        compose.onNodeWithText("3003").performTouchInput { longClick() }
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Send to PC").assertExists()
        assertEquals(3, collection().size)
    }

    @Test fun colour_changes_all_selected() {
        show()
        compose.onNodeWithText("3001").performTouchInput { longClick() }
        compose.onNodeWithText("All").performClick()
        compose.onNodeWithText("3 selected").assertExists()
        compose.onNodeWithText("Colour").performClick()
        compose.onNodeWithText("Black").performClick()
        compose.onNodeWithText("Apply").performClick()
        compose.settle { collection().all { it.colorName == "Black" } }
    }

    @Test fun group_by_set_shows_each_set_and_the_loose_parts() {
        show()
        compose.onNodeWithText("Group by set").performClick()
        compose.settle { compose.onAllNodesWithText("Millennium Falcon").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("75192-1 · 3 pieces").assertExists()
        compose.onNodeWithText("Loose parts").assertExists()
        assertEquals(true, app.groupBySet) // remembered for next time
    }
}
