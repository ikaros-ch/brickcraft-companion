package app.brickcraft.companion.ui

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import org.robolectric.shadows.ShadowLooper

/**
 * Waits for [done], running the main thread's queue meanwhile: view models and Room flows resume there after
 * their background work, and Robolectric only runs that queue when asked.
 */
fun ComposeContentTestRule.settle(timeoutMs: Long = 5000, done: () -> Boolean) {
    val until = System.currentTimeMillis() + timeoutMs
    while (!done()) {
        check(System.currentTimeMillis() < until) { "timed out" }
        ShadowLooper.idleMainLooper()
        waitForIdle()
        Thread.sleep(10)
    }
}
