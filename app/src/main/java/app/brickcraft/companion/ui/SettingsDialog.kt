package app.brickcraft.companion.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App

/** Where the user pastes their own Rebrickable key (needed for searching parts and sets). */
@Composable
fun SettingsDialog(app: App, onClose: () -> Unit) {
    var key by remember { mutableStateOf(app.rebrickableKey) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Settings") },
        text = {
            androidx.compose.foundation.layout.Column {
                OutlinedTextField(key, { key = it }, label = { Text("Rebrickable API key") }, singleLine = true)
                Text(
                    "Needed to search parts and sets. It is free: make an account on rebrickable.com, then Settings > API.",
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Bc.Dim,
                    modifier = androidx.compose.ui.Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { app.rebrickableKey = key; onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}
