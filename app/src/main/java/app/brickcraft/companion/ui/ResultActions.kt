package app.brickcraft.companion.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.ModelSummary
import app.brickcraft.companion.net.MissingKeyException
import app.brickcraft.companion.net.NoConnectionException
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.RebrickableClient
import app.brickcraft.companion.net.normalizeSetNum

sealed interface Target {
    data class Existing(val id: Long) : Target
    data class New(val name: String) : Target
}

suspend fun CollectionRepository.addTo(target: Target, line: PartLine) {
    val id = when (target) {
        is Target.Existing -> target.id
        is Target.New -> createModel(target.name)
    }
    addPart(id, line)
}

/** Creates a model named after the set and fills it with the set's parts. Returns a message for the user. */
suspend fun addSetAsModel(repo: CollectionRepository, client: RebrickableClient, setNum: String, name: String): String =
    try {
        val parts = client.setParts(setNum)
        repo.addAll(repo.createModel(name, normalizeSetNum(setNum)), parts)
        "Added $name (${parts.sumOf { it.quantity }} pieces)"
    } catch (e: MissingKeyException) {
        e.message ?: "Missing Rebrickable key"
    } catch (e: NoConnectionException) {
        "No connection"
    }

fun toast(context: android.content.Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

/** Pick a model (or name a new one), a colour and a quantity. [fixedColor] hides the colour field (minifigs). */
@Composable
fun AddToModelDialog(
    models: List<ModelSummary>,
    itemName: String,
    fixedColor: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (Target, color: String, quantity: Int) -> Unit,
) {
    var selected by remember { mutableStateOf<Long?>(models.firstOrNull()?.id) }
    var newName by remember { mutableStateOf(if (models.isEmpty()) "My model" else "") }
    var color by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("1") }
    val quantity = qty.toIntOrNull()?.takeIf { it > 0 }
    val target: Target? = newName.trim().takeIf { it.isNotEmpty() }?.let { Target.New(it) } ?: selected?.let { Target.Existing(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add $itemName") },
        text = {
            Column {
                models.forEach { m ->
                    FilterChip(
                        selected = selected == m.id && newName.isBlank(),
                        onClick = { selected = m.id; newName = "" },
                        label = { Text("${m.name} (${m.partCount})") },
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                OutlinedTextField(newName, { newName = it }, label = { Text("New model name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.padding(top = 8.dp)) {
                    if (fixedColor == null) {
                        OutlinedTextField(color, { color = it }, label = { Text("Colour") }, singleLine = true, modifier = Modifier.width(160.dp))
                    }
                    OutlinedTextField(qty, { qty = it.filter(Char::isDigit) }, label = { Text("Qty") }, singleLine = true, modifier = Modifier.width(88.dp).padding(start = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = target != null && quantity != null, onClick = { onConfirm(target!!, fixedColor ?: color.trim(), quantity!!) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
