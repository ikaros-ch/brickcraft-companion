package app.brickcraft.companion.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PalettesScreen(app: App) {
    val repo = app.repo
    val palettes by repo.palettes().collectAsState(emptyList())
    val custom by repo.customParts().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    var naming by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf(setOf<Long>()) }
    var deletingMany by remember { mutableStateOf(false) }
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
        else -> Column(Modifier.fillMaxSize()) { // the bar above the list, not on it
            BackHandler(chosen.isNotEmpty()) { chosen = emptySet() }
            if (chosen.isNotEmpty()) SelectionBar(chosen.size, onAll = { chosen = palettes.map { it.id }.toSet() }, onDone = { chosen = emptySet() }) {
                OutlinedButton(onClick = { deletingMany = true }) { Text("Delete") }
            }
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (chosen.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { naming = true }) { Text("New") }
                    OutlinedButton(onClick = { import.launch(arrayOf("*/*")) }) { Text("Import from PC") }
                    OutlinedButton(enabled = palettes.isNotEmpty(), onClick = {
                        scope.launch { save("palettes.bcpack.json", Exchange.encode(palettes.map { it.name to repo.paletteParts(it.id).first() })) }
                    }) { Text("Send all to PC") }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item { Text("Custom parts from the PC (${custom.size})", Modifier.fillMaxWidth().clickable(enabled = chosen.isEmpty()) { open = CUSTOM }.padding(vertical = 8.dp)) }
                    items(palettes, key = { it.id }) { p ->
                        val on = p.id in chosen
                        Text(
                            (if (on) "✓  " else "") + "${p.name} (${plural(p.partCount, "part")})",
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(if (on) Bc.Accent.copy(alpha = .18f) else Color.Transparent)
                                .semantics { selected = on }
                                .combinedClickable(
                                    onLongClick = { chosen = chosen + p.id },
                                    onClick = { if (chosen.isEmpty()) open = p.id else chosen = if (on) chosen - p.id else chosen + p.id },
                                ).padding(vertical = 8.dp, horizontal = 4.dp),
                        )
                    }
                }
                if (palettes.isNotEmpty() && chosen.isEmpty()) Text("Long press palettes to select several.", style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
                if (palettes.isEmpty()) Text("Palettes are named groups of parts. Make one, then fill it from your collection or from photos.")
            }
        }
    }
    if (deletingMany) {
        val names = palettes.filter { it.id in chosen }
        ConfirmDialog("Delete ${plural(names.size, "palette")}?", names.joinToString { it.name } + ". Their parts stay in your collection.", "Delete", onDismiss = { deletingMany = false }) {
            scope.launch { names.forEach { repo.deletePalette(it.id) }; chosen = emptySet(); deletingMany = false; toast(context, "Deleted ${plural(names.size, "palette")}") }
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
    val allPalettes by repo.palettes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<PartLine?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var action by remember { mutableStateOf<String?>(null) } // "remove" | "colour" | "copy" | "move"
    val picked = parts.filter { it.key() in selected }
    val context = LocalContext.current
    LaunchedEffect(parts) { val keys = parts.map { it.key() }.toSet(); selected = selected.filter { it in keys }.toSet() }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }
    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(picked.size, onAll = { selected = parts.map { it.key() }.toSet() }, onDone = { selected = emptySet() }) {
                OutlinedButton(onClick = { action = "remove" }) { Text("Remove") }
                OutlinedButton(onClick = { action = "colour" }) { Text("Colour") }
                OutlinedButton(onClick = { action = "copy" }) { Text("Copy to") }
                OutlinedButton(onClick = { action = "move" }) { Text("Move to") }
            }
            Text("${palette.name} - ${plural(parts.size, "part")}", Modifier.padding(16.dp))
        } else {
            Header("${palette.name} - ${plural(parts.size, "part")}", onBack) {
                OutlinedButton(onClick = { picking = true }) { Text("Add from collection") }
                OutlinedButton(enabled = parts.isNotEmpty(), onClick = { send("${palette.name}.bcpack.json", Exchange.encode(listOf(palette.name to parts))) }) { Text("Send to PC") }
            }
            Row(Modifier.padding(horizontal = 16.dp)) { OutlinedButton(onClick = { deleting = true }) { Text("Delete palette") } }
            Text(if (parts.isEmpty()) "Empty: add parts from your collection, or scan/search and choose this palette. Send to PC works once it has parts." else "Long press parts to select several. Add more from photos on the Scan tab (choose this palette when adding).", Modifier.padding(16.dp))
        }
        PartGrid(
            parts, showQty = false, Modifier.weight(1f), needImage = { app.requestImage(it) }, selected = selected,
            onLongClick = { selected = selected + it.key() },
        ) { p -> if (selected.isNotEmpty()) selected = selected.toggle(p) else removing = p }
    }
    fun done(msg: String) { selected = emptySet(); action = null; toast(context, msg) }
    when (action) {
        "remove" -> ConfirmDialog("Remove ${plural(picked.size, "part")}?", "They leave ${palette.name}. Your collection is not changed.", "Remove", onDismiss = { action = null }) {
            scope.launch { repo.removeFromPalette(palette.id, picked); done("Removed ${plural(picked.size, "part")}") }
        }
        "colour" -> ColorPickDialog("Colour of ${plural(picked.size, "part")}", commonColors, picked.map { it.colorName }.distinct().singleOrNull().orEmpty(), onDismiss = { action = null }) { c ->
            scope.launch { repo.recolorInPalette(palette.id, picked, c); done("Now $c") }
        }
        "copy", "move" -> PalettePickDialog(if (action == "copy") "Copy ${plural(picked.size, "part")} to" else "Move ${plural(picked.size, "part")} to", allPalettes, exclude = palette.id, onDismiss = { action = null }) { dest ->
            val moving = action == "move"
            scope.launch {
                repo.addAll(listOf(dest), picked)
                if (moving) repo.removeFromPalette(palette.id, picked)
                done(if (moving) "Moved ${plural(picked.size, "part")}" else "Copied ${plural(picked.size, "part")}")
            }
        }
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
            confirmButton = { TextButton(onClick = { scope.launch { repo.removeFromPalette(palette.id, listOf(p)); removing = null } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}
