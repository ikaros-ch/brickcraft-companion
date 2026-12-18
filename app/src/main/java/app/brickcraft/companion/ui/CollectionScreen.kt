package app.brickcraft.companion.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App
import app.brickcraft.companion.export.Exchange
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.launch

/** The user's pieces as a grid. Exporting sends them to the PC as the palette "<name>'s collection". */
@Composable
fun CollectionScreen(app: App) {
    val repo = app.repo
    val parts by repo.collection().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(app.userName) }
    var editing by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<PartLine?>(null) }
    val save = rememberSaver()
    val total = parts.sumOf { it.quantity }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { editing = true }) { Text(user.ifBlank { "Set your name" }) }
            OutlinedButton(enabled = parts.isNotEmpty(), onClick = {
                if (user.isBlank()) editing = true
                else save("$user-collection.bcpack.json", Exchange.encode(listOf(collectionPaletteName(user) to parts)))
            }) { Text("Send to PC") }
        }
        if (parts.isEmpty()) Text("Send to PC is available once you have pieces.", Modifier.padding(horizontal = 16.dp), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Bc.Dim)
        Text("${parts.size} ${if (parts.size == 1) "kind" else "kinds"}, $total ${if (total == 1) "piece" else "pieces"}", Modifier.padding(horizontal = 16.dp))
        if (parts.isEmpty()) Text("Nothing yet. Scan or search a part or set and add it to your collection.", Modifier.padding(16.dp))
        PartGrid(parts, showQty = true, Modifier.weight(1f), needImage = { app.requestImage(it) }) { open = it }
    }

    if (editing) {
        var text by remember { mutableStateOf(user) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Your name") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("Your name") }, supportingText = { Text("BrickCraft shows your pieces as \"Name's collection\"") }) },
            confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { app.userName = text.trim(); user = text.trim(); editing = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
    open?.let { p ->
        val now = parts.firstOrNull { it.partNum == p.partNum && it.colorName == p.colorName }
        if (now == null) open = null else AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(now.name) },
            text = {
                Column {
                    Text("${now.partNum}" + if (now.colorName.isNotBlank()) " - ${now.colorName}" else "")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { scope.launch { repo.changeQuantity(now.partNum, now.colorName, -1) } }) { Text("-") }
                        Text("${now.quantity}", Modifier.padding(top = 10.dp))
                        OutlinedButton(onClick = { scope.launch { repo.changeQuantity(now.partNum, now.colorName, 1) } }) { Text("+") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { scope.launch { repo.removeFromCollection(now.partNum, now.colorName); open = null } }) { Text("Remove") } },
        )
    }
}

fun collectionPaletteName(user: String) = "$user's collection"

/** Lets the user pick where to save, then writes [text] there. */
@Composable
fun rememberSaver(): (name: String, text: String) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pending
        if (uri != null && text != null) {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            android.widget.Toast.makeText(context, "Saved. Copy it to your PC, then BrickCraft: File > Import > Palettes.", android.widget.Toast.LENGTH_LONG).show()
        }
        pending = null
    }
    return { name, text -> pending = text; launcher.launch(name) }
}
