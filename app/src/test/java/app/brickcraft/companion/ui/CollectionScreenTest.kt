package app.brickcraft.companion.ui

import org.junit.Assert.assertTrue
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.data.CollectionView
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.data.PartSort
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
        compose.onNodeWithText("Black").tap()
        compose.onNodeWithText("Apply").tap()
        compose.settle { collection().all { it.colorName == "Black" } }
    }

    @Test fun group_by_set_shows_each_set_and_the_loose_parts() {
        show()
        compose.onNodeWithText("Group by set").performClick()
        compose.settle { compose.onAllNodesWithText("Millennium Falcon").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("75192-1 · 3 pieces").assertExists()
        compose.onNodeWithText("Loose parts").assertExists()
        assertEquals(CollectionView.Sets, app.collectionView) // remembered for next time
    }

    private fun numbersInOrder() = compose.onAllNodes(hasTestTag("tile")).fetchSemanticsNodes()
        .sortedWith(compareBy({ it.positionInRoot.y }, { it.positionInRoot.x }))
        .map { n -> n.config[SemanticsProperties.Text].map { it.text }.first { it.startsWith("30") } }

    @Test fun sorting_changes_the_order_and_is_remembered() {
        show()
        assertEquals(listOf("3001", "3002", "3003"), numbersInOrder())
        compose.onNodeWithContentDescription("Sort").performClick()
        compose.onNodeWithText("Most pieces").performClick()
        compose.settle { numbersInOrder() == listOf("3003", "3001", "3002") }
        assertEquals(PartSort.Most, app.collectionSort)
    }

    @Test fun categories_open_their_parts_and_back_returns() {
        runBlocking { app.repo.addToCollection(PartLine("3023", "Plate 1 x 2", "Red", 7, null)) }
        show()
        compose.onNodeWithText("Categories").performClick()
        compose.settle { compose.onAllNodesWithText("Plate").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Brick").assertTextContains("8 pieces")
        compose.onNodeWithText("Plate").performClick()
        compose.settle { compose.onAllNodesWithText("3023").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("3001").assertDoesNotExist()
        Espresso.pressBack()
        compose.settle { compose.onAllNodesWithText("Brick").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(CollectionView.Categories, app.collectionView)
    }

    @Test fun deleting_the_last_part_of_a_category_returns_to_the_categories() {
        runBlocking { app.repo.addToCollection(PartLine("3023", "Plate 1 x 2", "Red", 7, null)) }
        show()
        compose.onNodeWithText("Categories").performClick()
        compose.settle { compose.onAllNodesWithText("Plate").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Plate").performClick()
        compose.settle { compose.onAllNodesWithText("3023").fetchSemanticsNodes().isNotEmpty() }
        runBlocking { app.repo.removeFromCollection(listOf(PartLine("3023", "Plate 1 x 2", "Red", 7, null))) }
        compose.settle { compose.onAllNodesWithText("Brick").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun send_to_pc_does_not_cover_the_last_tile() {
        runBlocking { app.repo.addAll(listOf(Dest.Collection), (1..60).map { PartLine("9%03d".format(it), "Plate", "Red", 1, null) }) }
        show()
        compose.onNodeWithTag("parts").performScrollToNode(hasText("9060"))
        compose.onNodeWithTag("parts").performTouchInput { swipeUp() }
        compose.waitForIdle()
        val tile = compose.onNodeWithText("9060").getUnclippedBoundsInRoot(); val button = compose.onNodeWithText("Send to PC").getUnclippedBoundsInRoot()
        assertTrue("$tile $button", tile.bottom <= button.top)
    }

    @Test fun an_empty_collection_says_what_to_do() {
        runBlocking { app.repo.removeFromCollection(app.repo.collection().first()) }
        compose.setContent { BrickcraftTheme { CollectionScreen(app) } }
        compose.settle { compose.onAllNodesWithText("Scan or search a part or set to add it here.").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Send to PC").assertIsNotEnabled()
    }

    @Test fun the_screen_says_how_to_select() {
        show()
        compose.onNodeWithText("Long press to select", substring = true).assertExists()
    }
}
