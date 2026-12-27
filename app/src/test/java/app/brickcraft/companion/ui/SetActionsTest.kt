package app.brickcraft.companion.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.data.SetRef
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetActionsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun a_set_is_saved_whole_even_when_its_buttons_leave_the_screen() {
        val app = ApplicationProvider.getApplicationContext<App>()
        val parts = (1..500).map { PartLine("$it", "Brick", "Red", 1, null) }
        var there by mutableStateOf(true)
        compose.setContent { BrickcraftTheme { if (there) SetActions(SetRef("75192-1", "Falcon", null), emptyList(), app.repo) { parts } } }
        compose.onNodeWithText("Add all to collection").performClick()
        there = false // scrolled away, or another tab
        compose.waitForIdle()
        var saved = -1
        repeat(40) {
            ShadowLooper.idleMainLooper(); Thread.sleep(50)
            saved = runBlocking { app.repo.collection().first() }.size
            if (saved == 500) return@repeat
        }
        assertEquals(500, saved)
    }
}
