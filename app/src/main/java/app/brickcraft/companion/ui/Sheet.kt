package app.brickcraft.companion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.launch

/** What is inside a [BcSheet]; [close] slides it down and then dismisses it. */
class SheetScope(column: ColumnScope, val close: () -> Unit) : ColumnScope by column

/** A panel that slides up from the bottom. Back, a tap outside it or a swipe down close it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BcSheet(title: String, onDismiss: () -> Unit, subtitle: String? = null, content: @Composable SheetScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismiss, sheetState = state, shape = Bc.SheetShape, containerColor = Bc.Tile, contentColor = Bc.Text, scrimColor = Color.Black.copy(alpha = .65f)) {
        // The sheet is a window of its own: it has to hide the system bars too.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        if (window != null) SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).run {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                subtitle?.let { Text(it, color = Bc.Dim) }
            }
            SheetScope(this) { scope.launch { state.hide() }.invokeOnCompletion { if (!state.isVisible) onDismiss() } }.content()
        }
    }
}

/** The end of a sheet: [confirm] does it, Cancel closes the sheet. */
@Composable
fun SheetScope.SheetButtons(confirm: String, enabled: Boolean = true, onConfirm: () -> Unit) {
    val cancel = close
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(cancel, Modifier.heightIn(min = 52.dp)) { Text("Cancel") }
        Button(onConfirm, Modifier.weight(1f).heightIn(min = 52.dp), enabled) { Text(confirm) }
    }
}
