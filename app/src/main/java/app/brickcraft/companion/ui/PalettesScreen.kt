package app.brickcraft.companion.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import app.brickcraft.companion.data.PaletteSummary
import app.brickcraft.companion.export.Exchange
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val CUSTOM = -1L

@Composable
fun PalettesScreen(app: App) {
    val repo = app.repo
    val palettes by repo.palettes().collectAsState(emptyList())
    val custom by repo.customParts().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var open by remember { mutableStateOf<Long?>(null) }
    var naming by remember { mutableStateOf(false) }
    val save = rememberSaver()
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty()
            toast(context, importPack(repo, java.io.File(context.filesDir, "custom"), text))
        }
    }

    val current = palettes.firstOrNull { it.id == open }
    when {
        open == CUSTOM -> {
            BackHandler { open = null }
            val lines = custom.map { PartLine(Exchange.fromFile(it.file), it.name, "", 1, it.icon) }
            var adding by remember { mutableStateOf<PartLine?>(null) }
            Column(Modifier.fillMaxSize()) {
                Header("Custom parts from the PC", onBack = { open = null })
                if (lines.isEmpty()) Text("None yet. Export from BrickCraft on the PC, then use Import here.", Modifier.padding(16.dp))
                PartGrid(lines, showQty = false, Modifier.weight(1f)) { adding = it }
            }
            adding?.let { p ->
                AddDialog(palettes, p.name, fixedColor = "", onDismiss = { adding = null }) { dests, _, qty ->
                    adding = null
                    scope.launch { repo.add(dests, p.copy(quantity = qty)); toast(context, "Added ${p.name}") }
                }
            }
        }
        current != null -> {
            BackHandler { open = null }
            PaletteDetail(app, current, onBack = { open = null }, send = save)
        }
        else -> {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { naming = true }) { Text("New") }
                    OutlinedButton(onClick = { import.launch(arrayOf("*/*")) }) { Text("Import from PC") }
                    OutlinedButton(enabled = palettes.isNotEmpty(), onClick = {
                        scope.launch { save("palettes.bcpack.json", Exchange.encode(palettes.map { it.name to repo.paletteParts(it.id).first() })) }
                    }) { Text("Send all to PC") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("Custom parts from the PC (${custom.size})", Modifier.fillMaxWidth().clickable { open = CUSTOM }) }
                    items(palettes, key = { it.id }) { p -> Text("${p.name} (${p.partCount} ${if (p.partCount == 1) "part" else "parts"})", Modifier.fillMaxWidth().clickable { open = p.id }) }
                }
                if (palettes.isEmpty()) Text("Palettes are named groups of parts. Make one, then fill it from your collection or from photos.")
            }
        }
    }
    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("New palette") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { naming = false; scope.launch { open = repo.createPalette(name) } }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Header(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onBack) { Text("Back") }
        actions()
    }
    Text(title, Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun PaletteDetail(app: App, palette: PaletteSummary, onBack: () -> Unit, send: (String, String) -> Unit) {
    val repo = app.repo
    val parts by repo.paletteParts(palette.id).collectAsState(emptyList())
    val collection by repo.collection().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<PartLine?>(null) }
    var deleting by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header("${palette.name} - ${parts.size} ${if (parts.size == 1) "part" else "parts"}", onBack) {
            OutlinedButton(onClick = { picking = true }) { Text("Add from collection") }
            OutlinedButton(enabled = parts.isNotEmpty(), onClick = { send("${palette.name}.bcpack.json", Exchange.encode(listOf(palette.name to parts))) }) { Text("Send to PC") }
        }
        Row(Modifier.padding(horizontal = 16.dp)) { OutlinedButton(onClick = { deleting = true }) { Text("Delete palette") } }
        Text(if (parts.isEmpty()) "Empty: add parts from your collection, or scan/search and choose this palette. Send to PC works once it has parts." else "Add more from photos on the Scan tab (choose this palette when adding).", Modifier.padding(16.dp))
        PartGrid(parts, showQty = false, Modifier.weight(1f), needImage = { app.requestImage(it) }) { removing = it }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${palette.name}?") },
            text = { Text("The palette is removed. Parts stay in your collection.") },
            confirmButton = { TextButton(onClick = { scope.launch { repo.deletePalette(palette.id); onBack() } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Tap parts to add") },
            text = { PartGrid(collection, showQty = true, Modifier.fillMaxWidth()) { p -> scope.launch { repo.addToPalette(palette.id, p) } } },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Done") } },
        )
    }
    removing?.let { p ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(p.name) },
            text = { Text("Remove from ${palette.name}? It stays in your collection.") },
            confirmButton = { TextButton(onClick = { scope.launch { repo.removeFromPalette(palette.id, p.partNum, p.colorName); removing = null } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}
