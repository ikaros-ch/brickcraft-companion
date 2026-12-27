package app.brickcraft.companion.ui

import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.data.ldrawColors
import app.brickcraft.companion.bundle.InstalledPalette
import app.brickcraft.companion.bundle.InstalledBundle
import app.brickcraft.companion.R
import androidx.compose.ui.Alignment
import androidx.compose.material3.ripple
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.Text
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
    val loaded by remember { repo.palettes() }.collectAsState(null)
    val palettes = loaded.orEmpty()
    val custom by remember { repo.customParts() }.collectAsState(emptyList())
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
    val installed by app.recogniser.store.bundles.collectAsState()
    var openBundle by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val inBundle = installed.orEmpty().flatMap { b -> b.palettes.map { b to it } }.firstOrNull { (b, p) -> "${b.id}/${p.name}" == openBundle }
    when {
        inBundle != null -> BundlePalette(app, inBundle.first, inBundle.second, palettes) { openBundle = null }
        open == CUSTOM -> {
            BackHandler { open = null }
            val lines = custom.map { PartLine(Exchange.fromFile(it.file), it.name, "", 1, it.icon) }
            var adding by remember { mutableStateOf<PartLine?>(null) }
            Column(Modifier.fillMaxSize()) {
                ScreenTitle("Custom parts", "From the PC", onBack = { open = null })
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
        loaded != null -> Column(Modifier.fillMaxSize()) { // the bar above the list, not on it
            BackHandler(chosen.isNotEmpty()) { chosen = emptySet() }
            ScreenTitle("Palettes", plural(palettes.size, "palette"))
            BarSwitch(chosen.isNotEmpty(), bar = {
                SelectionBar(chosen.size, onAll = { chosen = palettes.map { it.id }.toSet() }, onDone = { chosen = emptySet() }) {
                    OutlinedButton(onClick = { deletingMany = true }) { Text("Delete") }
                }
            }) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { naming = true }) { Text("New") }
                    OutlinedButton(onClick = { import.launch(arrayOf("*/*")) }) { Text("Import from PC") }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = FloatingRoom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "custom") { PaletteRow("Custom parts from the PC (${custom.size})", null, false, Modifier.animateItem()) { if (chosen.isEmpty()) open = CUSTOM } }
                    items(palettes, key = { it.id }) { p ->
                        val on = p.id in chosen
                        PaletteRow(p.name, plural(p.partCount, "part"), on, Modifier.animateItem(), onLongClick = { chosen = chosen + p.id }) {
                            if (chosen.isEmpty()) open = p.id else chosen = if (on) chosen - p.id else chosen + p.id
                        }
                    }
                    installed.orEmpty().forEach { b ->
                        if (b.palettes.isNotEmpty()) item(key = "bundle/${b.id}") { Text("From ${b.name}", Modifier.padding(top = 8.dp), style = androidx.compose.material3.MaterialTheme.typography.titleMedium) }
                        items(b.palettes, key = { "bundle/${b.id}/${it.name}" }) { p -> PaletteRow(p.name, plural(p.parts.size, "part"), false, Modifier.animateItem()) { if (chosen.isEmpty()) openBundle = "${b.id}/${p.name}" } }
                    }
                    item(key = "hint") {
                        Text(
                            if (palettes.isEmpty()) "Palettes are named groups of parts. Make one, then fill it from your collection or from photos." else "Long press palettes to select several.",
                            Modifier.animateItem().padding(vertical = 4.dp), color = Bc.Dim,
                        )
                    }
                }
                FloatingAction("Send all to PC", R.drawable.ic_share, visible = chosen.isEmpty(), enabled = palettes.isNotEmpty()) {
                    scope.launch { save("palettes.bcpack.json", Exchange.encode(palettes.map { it.name to repo.paletteParts(it.id).first() })) }
                }
            }
        }
    }
    if (deletingMany) {
        val names = palettes.filter { it.id in chosen }
        ConfirmDialog("Delete ${plural(names.size, "palette")}?", names.joinToString { it.name } + ". Their parts stay in your collection.", "Delete", onDismiss = { deletingMany = false }) {
            scope.launch { names.forEach { repo.deletePalette(it.id) }; chosen = emptySet(); deletingMany = false; toast(context, "Deleted ${plural(names.size, "palette")}") }
        }
    }
    if (naming) NameSheet("New palette", "Name", confirm = "Create", onDismiss = { naming = false }) { naming = false; scope.launch { open = repo.createPalette(it) } }
}

/** A palette that came with a bundle: to look at, take single parts from, or copy as a whole. */
@Composable
private fun BundlePalette(app: App, bundle: InstalledBundle, palette: InstalledPalette, palettes: List<PaletteSummary>, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var adding by remember { mutableStateOf<PartLine?>(null) }
    var copying by remember { mutableStateOf(false) }
    val lines = remember(bundle, palette) {
        val own = bundle.parts.associateBy { it.id.lowercase() }
        palette.parts.map { p -> PartLine(p.part, p.name, p.color?.takeIf { it != 16 }?.let { ldrawColors[it]?.name }.orEmpty(), p.quantity ?: 1, own[p.part.lowercase()]?.let(app.recogniser::picture)) }.distinctBy { it.key() }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle(palette.name, "From ${bundle.name}", onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            PartGrid(lines, showQty = false, Modifier.fillMaxSize(), bottomRoom = FloatingRoom) { adding = it }
            FloatingAction("Copy to my palettes", R.drawable.ic_add, visible = true, enabled = true) { copying = true }
        }
    }
    if (copying) NameSheet("Copy ${plural(lines.size, "part")}", "Palette name", initial = palette.name, hint = "A palette with this name that you already have gets the parts too.", confirm = "Copy", onDismiss = { copying = false }) { name ->
        copying = false
        scope.launch { app.repo.addAll(listOf(Dest.NewPalette(name)), lines); toast(context, "Copied to $name") }
    }
    adding?.let { p ->
        AddDialog(palettes, p.name, initialColor = p.colorName, onDismiss = { adding = null }) { dests, color, qty ->
            adding = null
            scope.launch { app.repo.add(dests, p.copy(colorName = color, quantity = qty)); toast(context, "Added ${p.name}") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaletteRow(name: String, count: String?, on: Boolean, modifier: Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().pressScale(source).clip(Bc.Corner).background(Bc.Tile).border(2.dp, if (on) Bc.Accent else Color.Transparent, Bc.Corner)
            .semantics { selected = on }.combinedClickable(source, ripple(), onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (on) Text("\u2713", color = Bc.Accent)
        Text(name, Modifier.weight(1f))
        count?.let { Text(it, color = Bc.Dim) }
    }
}

@Composable
private fun PaletteDetail(app: App, palette: PaletteSummary, onBack: () -> Unit, send: (String, String) -> Unit) {
    val repo = app.repo
    val loaded by remember(palette.id) { repo.paletteParts(palette.id) }.collectAsState(null)
    val parts = loaded.orEmpty()
    val collection by remember { repo.collection() }.collectAsState(emptyList())
    val allPalettes by remember { repo.palettes() }.collectAsState(emptyList())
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
        ScreenTitle(palette.name, if (loaded == null) null else plural(parts.size, "part") + if (parts.isNotEmpty() && selected.isEmpty()) ". Long press to select." else "", onBack)
        BarSwitch(selected.isNotEmpty(), bar = {
            SelectionBar(picked.size, onAll = { selected = parts.map { it.key() }.toSet() }, onDone = { selected = emptySet() }) {
                OutlinedButton(onClick = { action = "remove" }) { Text("Remove") }
                OutlinedButton(onClick = { action = "colour" }) { Text("Colour") }
                OutlinedButton(onClick = { action = "copy" }) { Text("Copy to") }
                OutlinedButton(onClick = { action = "move" }) { Text("Move to") }
            }
        }) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picking = true }) { Text("Add from collection") }
                OutlinedButton(onClick = { deleting = true }) { Text("Delete palette") }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (loaded != null && parts.isEmpty()) Text("Empty: add parts from your collection, or scan or search a part and choose this palette.", Modifier.padding(16.dp), color = Bc.Dim)
            if (loaded != null) PartGrid(
                parts, showQty = false, Modifier.fillMaxSize(), needImage = { app.requestImage(it) }, selected = selected,
                onLongClick = { selected = selected + it.key() }, bottomRoom = FloatingRoom,
            ) { p -> if (selected.isNotEmpty()) selected = selected.toggle(p) else removing = p }
            FloatingAction("Send to PC", R.drawable.ic_share, visible = selected.isEmpty(), enabled = parts.isNotEmpty()) {
                send("${palette.name}.bcpack.json", Exchange.encode(listOf(palette.name to parts)))
            }
        }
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
