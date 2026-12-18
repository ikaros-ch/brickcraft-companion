package app.brickcraft.companion.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.data.SetRef
import app.brickcraft.companion.data.PaletteSummary
import app.brickcraft.companion.net.MissingKeyException
import app.brickcraft.companion.net.NoConnectionException
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.launch

/** Shows a short message; safe to call from any thread (it is often called after a database or network call). */
fun toast(context: android.content.Context, text: String) {
    val main = android.os.Looper.getMainLooper()
    if (android.os.Looper.myLooper() == main) Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    else android.os.Handler(main).post { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
}

/** "My collection" and palette chips plus a "new palette" field. Returns the chosen destinations. */
@Composable
private fun DestinationPicker(palettes: List<PaletteSummary>, onChange: (Set<Dest>) -> Unit) {
    var inCollection by remember { mutableStateOf(true) }
    var chosen by remember { mutableStateOf(setOf<Long>()) }
    var newName by remember { mutableStateOf("") }
    fun push() = onChange(
        buildSet {
            if (inCollection) add(Dest.Collection)
            chosen.forEach { add(Dest.Palette(it)) }
            newName.trim().takeIf { it.isNotEmpty() }?.let { add(Dest.NewPalette(it)) }
        }
    )
    LaunchedEffectOnce { push() }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Add to:")
        FilterChip(selected = inCollection, onClick = { inCollection = !inCollection; push() }, label = { Text("My collection") })
        palettes.forEach { p ->
            FilterChip(selected = p.id in chosen, onClick = { chosen = if (p.id in chosen) chosen - p.id else chosen + p.id; push() }, label = { Text("Palette: ${p.name}") })
        }
        OutlinedTextField(newName, { newName = it; push() }, label = { Text("New palette name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

@Composable private fun LaunchedEffectOnce(block: () -> Unit) = androidx.compose.runtime.LaunchedEffect(Unit) { block() }

/** One part: pick destinations (collection and/or palettes), colour and quantity. [fixedColor] hides the colour field. */
@Composable
fun AddDialog(
    palettes: List<PaletteSummary>,
    itemName: String,
    initialColor: String = "",
    fixedColor: String? = null,
    suggestions: List<ColorOption> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (Set<Dest>, color: String, quantity: Int) -> Unit,
) {
    var dests by remember { mutableStateOf(setOf<Dest>(Dest.Collection)) }
    var color by remember { mutableStateOf(initialColor) }
    // Suggestions can arrive after the dialog opens: the best one fills the field until the user types or taps a colour.
    var chosen by remember { mutableStateOf(false) }
    val best = suggestions.firstOrNull()?.name
    LaunchedEffect(best) { if (!chosen && best != null) color = best }
    var qty by remember { mutableStateOf("1") }
    val quantity = qty.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add $itemName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DestinationPicker(palettes) { dests = it }
                if (fixedColor == null && suggestions.isNotEmpty()) {
                    Text("Likely colours", style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
                    ColorChips(suggestions.take(8), color) { color = it; chosen = true }
                }
                Row {
                    if (fixedColor == null) {
                        OutlinedTextField(color, { color = it; chosen = true }, label = { Text("Colour") }, singleLine = true, modifier = Modifier.width(160.dp))
                    }
                    OutlinedTextField(qty, { qty = it.filter(Char::isDigit) }, label = { Text("Qty") }, singleLine = true, modifier = Modifier.width(88.dp).padding(start = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = dests.isNotEmpty() && quantity != null, onClick = { onConfirm(dests, fixedColor ?: color.trim(), quantity!!) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Tick the parts of a set you want (all ticked at first), pick where they go. */
@Composable
fun SetPicker(parts: List<PartLine>, palettes: List<PaletteSummary>, onDismiss: () -> Unit, onConfirm: (Set<Dest>, List<PartLine>) -> Unit) {
    var off by remember { mutableStateOf(setOf<Int>()) }
    var dests by remember { mutableStateOf(setOf<Dest>(Dest.Collection)) }
    val picked = parts.filterIndexed { i, _ -> i !in off }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { off = emptySet() }) { Text("All") }
                    OutlinedButton(onClick = { off = parts.indices.toSet() }) { Text("None") }
                    Text("${picked.sumOf { it.quantity }} pieces", Modifier.padding(top = 10.dp))
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(parts.size) { i ->
                        val p = parts[i]
                        Row(Modifier.fillMaxWidth()) {
                            Checkbox(i !in off, { off = if (it) off - i else off + i })
                            ItemRow("${p.quantity} x ${p.name}", "${p.partNum} - ${p.colorName}", p.imageUrl)
                        }
                    }
                }
                DestinationPicker(palettes) { dests = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = dests.isNotEmpty() && picked.isNotEmpty(), onClick = { onConfirm(dests, picked) }) { Text("Add ${picked.size} parts") }
                    OutlinedButton(onClick = onDismiss) { Text("Cancel") }
                }
            }
        }
    }
}

/**
 * The two ways to take a set: everything into the collection in one click, or choose parts and places.
 * [load] fetches the set's parts (the Rebrickable call), so the screens decide when to pay for it.
 * In the collection the parts are filed under [set]. [onAdded] runs once they are saved (Scan uses it to go back to the camera).
 */
@Composable
fun SetActions(set: SetRef, palettes: List<PaletteSummary>, repo: CollectionRepository, onAdded: () -> Unit = {}, load: suspend () -> List<PartLine>) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var choosing by remember { mutableStateOf<List<PartLine>?>(null) }
    fun run(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: MissingKeyException) { toast(context, e.message ?: "Missing key") } catch (e: NoConnectionException) { toast(context, "No connection") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            run { val parts = load(); repo.addAll(listOf(Dest.Collection), parts, from = set); toast(context, "Added ${set.name} (${parts.sumOf { it.quantity }} pieces)"); onAdded() }
        }) { Text("Add all to collection") }
        OutlinedButton(onClick = { run { choosing = load() } }) { Text("Choose parts...") }
    }
    choosing?.let { parts ->
        SetPicker(parts, palettes, onDismiss = { choosing = null }) { dests, picked ->
            choosing = null
            run { repo.addAll(dests, picked, from = set); toast(context, "Added ${picked.sumOf { it.quantity }} pieces"); onAdded() }
        }
    }
}
