package app.brickcraft.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.data.PaletteSummary

/** A colour to offer: its Rebrickable name, its RGB for the swatch, and why it is offered ("looks like", "common"). */
data class ColorOption(val name: String, val rgb: Int? = null, val note: String? = null)

/** Colours as tappable chips with a swatch; [selected] is highlighted. */
@Composable
fun ColorChips(options: List<ColorOption>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o ->
            FilterChip(
                selected = o.name.equals(selected.trim(), ignoreCase = true), onClick = { onPick(o.name) },
                label = { Text(if (o.note != null) "${o.name} · ${o.note}" else o.name) },
                leadingIcon = o.rgb?.let { rgb -> { Box(Modifier.size(14.dp).background(Color(0xFF000000 or rgb.toLong()), CircleShape).border(1.dp, Bc.Edge, CircleShape)) } },
            )
        }
    }
}

/** Type a colour or tap one; Apply hands it back. */
@Composable
fun ColorPickDialog(title: String, options: List<ColorOption>, initial: String = "", onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var color by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(color, { color = it }, label = { Text("Colour") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ColorChips(options, color) { color = it }
            }
        },
        confirmButton = { TextButton(enabled = color.isNotBlank(), onClick = { onPick(color.trim()) }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Pick a palette (tap it) or name a new one. [exclude] hides the palette the parts are already in. */
@Composable
fun PalettePickDialog(title: String, palettes: List<PaletteSummary>, exclude: Long? = null, onDismiss: () -> Unit, onPick: (Dest) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(palettes.filter { it.id != exclude }, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(Dest.Palette(p.id)) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, Modifier.weight(1f))
                            Text("${p.partCount}", style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
                        }
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("New palette name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onPick(Dest.NewPalette(name.trim())) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)

/** "1 part" / "3 parts". */
fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"
