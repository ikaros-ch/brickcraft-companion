package app.brickcraft.companion.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App
import app.brickcraft.companion.data.Dest
import app.brickcraft.companion.export.Exchange
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.launch

/**
 * The user's pieces as a grid, plain or grouped by the set they came from. Long press selects tiles for
 * Delete / Colour / To palette. Exporting sends them to the PC as the palette "<name>'s collection".
 */
@Composable
fun CollectionScreen(app: App) {
    val repo = app.repo
    val context = LocalContext.current
    val parts by repo.collection().collectAsState(emptyList())
    val groups by repo.collectionBySet().collectAsState(emptyList())
    val palettes by repo.palettes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(app.userName) }
    var editing by remember { mutableStateOf(false) }
    var grouped by remember { mutableStateOf(app.groupBySet) }
    var open by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var action by remember { mutableStateOf<String?>(null) } // "delete" | "colour" | "palette"
    val save = rememberSaver()
    val total = parts.sumOf { it.quantity }

    // What is on screen: in the grouped view a tile is one set's pieces, in the plain view all of them.
    val sections = if (grouped) groups.map { g ->
        val n = g.parts.sumOf { it.quantity }
        GridSection(g.set?.name ?: "Loose parts", if (g.set != null) "${g.set.setNum} · ${plural(n, "piece")}" else "Added one by one · ${plural(n, "piece")}", g.parts)
    } else listOf(GridSection(null, null, parts))
    val shown = sections.flatMap { it.parts }
    val picked = shown.filter { it.key() in selected }
    // tiles that went away (deleted, recoloured, view switched) leave the selection
    androidx.compose.runtime.LaunchedEffect(shown) { val keys = shown.map { it.key() }.toSet(); selected = selected.filter { it in keys }.toSet() }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(picked.size, onAll = { selected = shown.map { it.key() }.toSet() }, onDone = { selected = emptySet() }) {
                OutlinedButton(onClick = { action = "delete" }) { Text("Delete") }
                OutlinedButton(onClick = { action = "colour" }) { Text("Colour") }
                OutlinedButton(onClick = { action = "palette" }) { Text("To palette") }
            }
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = { editing = true }) { Text(user.ifBlank { "Set your name" }) }
                OutlinedButton(enabled = parts.isNotEmpty(), onClick = {
                    if (user.isBlank()) editing = true
                    else save("$user-collection.bcpack.json", Exchange.encode(listOf(collectionPaletteName(user) to parts)))
                }) { Text("Send to PC") }
                FilterChip(selected = grouped, onClick = { grouped = !grouped; app.groupBySet = grouped }, label = { Text("Group by set") })
            }
        }
        if (parts.isEmpty()) Text("Send to PC is available once you have pieces.", Modifier.padding(horizontal = 16.dp), style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = Bc.Dim)
        Text(
            "${plural(parts.size, "kind")}, ${plural(total, "piece")}" + if (parts.isNotEmpty() && selected.isEmpty()) "  ·  long press to select" else "",
            Modifier.padding(horizontal = 16.dp),
        )
        if (parts.isEmpty()) Text("Nothing yet. Scan or search a part or set and add it to your collection.", Modifier.padding(16.dp))
        SectionedPartGrid(
            sections, showQty = true, Modifier.weight(1f), needImage = { app.requestImage(it) }, selected = selected,
            onLongClick = { selected = selected + it.key() },
        ) { p -> if (selected.isNotEmpty()) selected = selected.toggle(p) else open = p.key() }
    }

    fun done(msg: String) { selected = emptySet(); action = null; toast(context, msg) }
    when (action) {
        "delete" -> ConfirmDialog(
            "Delete ${plural(picked.size, "part")}?",
            if (grouped) "They are removed from the sets they are listed under." else "All their pieces are removed from your collection.",
            "Delete", onDismiss = { action = null },
        ) { scope.launch { repo.removeFromCollection(picked); done("Deleted ${plural(picked.size, "part")}") } }
        "colour" -> ColorPickDialog("Colour of ${plural(picked.size, "part")}", commonColors, picked.map { it.colorName }.distinct().singleOrNull().orEmpty(), onDismiss = { action = null }) { c ->
            scope.launch { repo.recolorInCollection(picked, c); done("Now $c") }
        }
        "palette" -> PalettePickDialog("Add ${plural(picked.size, "part")} to", palettes, onDismiss = { action = null }) { dest ->
            scope.launch {
                repo.addAll(listOf(dest), picked.map { it.copy(setNum = null) })
                done("Added ${plural(picked.size, "part")} to the palette")
            }
        }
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
    open?.let { key ->
        val now: PartLine? = shown.firstOrNull { it.key() == key }
        val setName = now?.setNum?.takeIf { it.isNotEmpty() }?.let { num -> groups.firstOrNull { it.set?.setNum == num }?.set?.name ?: num }
        if (now == null) open = null else AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(now.name) },
            text = {
                Column {
                    Text(now.partNum + (if (now.colorName.isNotBlank()) " - ${now.colorName}" else "") + (setName?.let { "\nFrom $it" } ?: ""))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { scope.launch { repo.changeQuantity(now, -1) } }) { Text("-") }
                        Text("${now.quantity}", Modifier.padding(top = 10.dp))
                        OutlinedButton(onClick = { scope.launch { repo.changeQuantity(now, 1) } }) { Text("+") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { scope.launch { repo.removeFromCollection(listOf(now)); open = null } }) { Text("Remove") } },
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
