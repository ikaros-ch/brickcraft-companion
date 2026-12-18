package app.brickcraft.companion.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.brickcraft.companion.data.Dest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AddDialogTest {
    @get:Rule val compose = createComposeRule()
    private val suggestions = mutableStateOf(emptyList<ColorOption>())
    private var added: String? = null
    private val red = ColorOption("Red", 0xC91A09, "in 900 sets"); private val black = ColorOption("Black", 0x05131D, "in 120 sets")

    private fun show(initial: String = "") = compose.setContent {
        BrickcraftTheme { AddDialog(emptyList(), "Brick 2 x 4", initialColor = initial, suggestions = suggestions.value, onDismiss = {}) { _: Set<Dest>, c, _ -> added = c } }
    }
    private fun colourField() = compose.onNode(hasSetTextAction() and androidx.compose.ui.test.hasText("Colour"))

    @Test fun suggestions_that_arrive_later_fill_the_colour() {
        show(initial = "Yellow")
        suggestions.value = listOf(red, black)
        compose.waitForIdle()
        colourField().assertTextContains("Red")
        compose.onNodeWithText("Black · in 120 sets").assertExists()
        compose.onNodeWithText("Add").performClick()
        assertEquals("Red", added)
    }

    @Test fun a_tapped_chip_is_the_colour() {
        suggestions.value = listOf(red, black)
        show()
        compose.onNodeWithText("Black · in 120 sets").performClick()
        compose.onNodeWithText("Add").performClick()
        assertEquals("Black", added)
    }

    @Test fun what_the_user_typed_is_never_replaced() {
        show()
        colourField().performTextReplacement("Pearl Gold")
        suggestions.value = listOf(red, black)
        compose.waitForIdle()
        compose.onNodeWithText("Add").performClick()
        assertEquals("Pearl Gold", added)
    }

    @Test fun a_tapped_chip_is_kept_when_better_guesses_arrive() {
        suggestions.value = listOf(ColorOption("Blue", 0x0055BF, "in 3 sets"))
        show()
        compose.onNodeWithText("Blue · in 3 sets").performClick()
        suggestions.value = listOf(red, black)
        compose.waitForIdle()
        compose.onNodeWithText("Add").performClick()
        assertEquals("Blue", added)
    }
}
