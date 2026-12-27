package app.brickcraft.companion.ui

import app.brickcraft.companion.data.categoryOf
import app.brickcraft.companion.data.PartSort
import app.brickcraft.companion.data.CollectionView
import app.brickcraft.companion.data.CATEGORIES
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.scaleIn
import coil.compose.AsyncImage
import app.brickcraft.companion.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
 * The user's pieces: all of them, under the set they came from, or by category like in BrickCraft. Long press selects
 * tiles for Delete / Colour / To palette. Exporting sends them to the PC as the palette "<name>'s collection".
 */
@Composable
fun CollectionScreen(app: App) {
    val repo = app.repo
    val context = LocalContext.current
    // null until the database answers, so that a list is never shown empty first (it would lose its place).
    val loaded by remember { repo.collection() }.collectAsState(null)
    val loadedGroups by remember { repo.collectionBySet() }.collectAsState(null)
    val palettes by remember { repo.palettes() }.collectAsState(emptyList())
    val parts = loaded.orEmpty()
    val groups = loadedGroups.orEmpty()
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(app.userName) }
    var editing by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(app.collectionView) }
    var sort by remember { mutableStateOf(app.collectionSort) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var action by remember { mutableStateOf<String?>(null) } // "delete" | "colour" | "palette"
    val save = rememberSaver()
    val grouped = view == CollectionView.Sets
    fun show(v: CollectionView) { view = v; app.collectionView = v; category = null; selected = emptySet() }

    val sorted = remember(loaded, sort) { sort.apply(parts) }
    val categories = remember(sorted, view) {
        val by = if (view == CollectionView.Categories) sorted.groupBy { categoryOf(it) } else emptyMap()
        CATEGORIES.mapNotNull { name -> by[name]?.let { CategoryGroup(name, it) } }
    }
    val current = if (view == CollectionView.Categories) categories.firstOrNull { it.name == category } else null
    // the last part of an open category went away: back to the categories
    LaunchedEffect(loaded, category) { if (loaded != null && category != null && current == null) category = null }

    // What is on screen: in the grouped view a tile is one set's pieces, otherwise all of them.
    val sections = remember(loaded, loadedGroups, view, sort, category) {
        when (view) {
            CollectionView.Sets -> groups.map { g ->
                val n = g.parts.sumOf { it.quantity }
                GridSection(g.set?.name ?: "Loose parts", if (g.set != null) "${g.set.setNum} · ${plural(n, "piece")}" else "Added one by one · ${plural(n, "piece")}", sort.apply(g.parts))
            }
            CollectionView.Categories -> listOf(GridSection(null, null, current?.parts.orEmpty()))
            CollectionView.All -> listOf(GridSection(null, null, sorted))
        }
    }
    val shown = sections.flatMap { it.parts }
    val picked = shown.filter { it.key() in selected }
    // tiles that went away (deleted, recoloured, view switched) leave the selection
    LaunchedEffect(shown) { val keys = shown.map { it.key() }.toSet(); selected = selected.filter { it in keys }.toSet() }
    BackHandler(current != null) { category = null }
    BackHandler(selected.isNotEmpty()) { selected = emptySet() }

    val categoriesPlace = rememberLazyGridState()
    val partsPlace = key(view, category) { rememberLazyGridState() }
    Column(Modifier.fillMaxSize()) {
        val counted = current?.parts ?: parts
        ScreenTitle(
            current?.name ?: "Collection",
            if (loaded == null) null else "${plural(counted.size, "kind")}, ${plural(counted.sumOf { it.quantity }, "piece")}" + if (counted.isNotEmpty() && selected.isEmpty()) ". Long press to select." else "",
            onBack = if (current != null) ({ category = null; selected = emptySet() }) else null,
        ) { SortButton(sort) { sort = it; app.collectionSort = it; partsPlace.requestScrollToItem(0) } }
        BarSwitch(selected.isNotEmpty(), bar = {
            SelectionBar(picked.size, onAll = { selected = shown.map { it.key() }.toSet() }, onDone = { selected = emptySet() }) {
                OutlinedButton(onClick = { action = "delete" }) { Text("Delete") }
                OutlinedButton(onClick = { action = "colour" }) { Text("Colour") }
                OutlinedButton(onClick = { action = "palette" }) { Text("To palette") }
            }
        }) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val byCategory = view == CollectionView.Categories
                FilterChip(byCategory, onClick = { show(if (byCategory && current == null) CollectionView.All else CollectionView.Categories) }, label = { Text("Categories") })
                FilterChip(grouped, onClick = { show(if (grouped) CollectionView.All else CollectionView.Sets) }, label = { Text("Group by set") })
                OutlinedButton(onClick = { editing = true }) { Text(user.ifBlank { "Set your name" }) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (loaded != null && parts.isEmpty()) Text("Scan or search a part or set to add it here.", Modifier.padding(16.dp), color = Bc.Dim)
            if (loaded != null && (!grouped || loadedGroups != null)) AnimatedContent(
                view to current?.name, Modifier.fillMaxSize(), label = "view",
                transitionSpec = { (fadeIn() + scaleIn(Bc.spring(), 0.94f)) togetherWith fadeOut() },
            ) { (v, name) ->
                if (v == CollectionView.Categories && name == null) CategoryGrid(categories, Modifier.fillMaxSize(), app::requestImage, categoriesPlace, FloatingRoom) { category = it }
                // The page that is fading out has nothing of its own to show any more.
                else if (v == view && name == current?.name) SectionedPartGrid(
                    sections, showQty = true, Modifier.fillMaxSize(), needImage = { app.requestImage(it) }, selected = selected,
                    onLongClick = { selected = selected + it.key() }, state = partsPlace, bottomRoom = FloatingRoom,
                ) { p -> if (selected.isNotEmpty()) selected = selected.toggle(p) else open = p.key() }
            }
            FloatingAction("Send to PC", R.drawable.ic_share, visible = selected.isEmpty(), enabled = parts.isNotEmpty()) {
                if (user.isBlank()) editing = true
                else save("$user-collection.bcpack.json", Exchange.encode(listOf(collectionPaletteName(user) to parts)))
            }
        }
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

    if (editing) NameSheet(
        "Your name", "Your name", user, "BrickCraft shows your pieces as \"Name's collection\"", "Save", onDismiss = { editing = false },
    ) { app.userName = it; user = it; editing = false }
    open?.let { key ->
        val now: PartLine? = shown.firstOrNull { it.key() == key }
        val setName = now?.setNum?.takeIf { it.isNotEmpty() }?.let { num -> groups.firstOrNull { it.set?.setNum == num }?.set?.name ?: num }
        if (now == null) open = null else BcSheet(
            now.name, onDismiss = { open = null },
            subtitle = listOfNotNull(now.partNum, now.colorName.ifBlank { null }, setName?.let { "from $it" }).joinToString(", "),
        ) {
            val done = close
            AsyncImage(now.imageUrl, null, Modifier.align(Alignment.CenterHorizontally).size(180.dp).clip(Bc.Corner))
            Row(Modifier.align(Alignment.CenterHorizontally), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                StepButton(R.drawable.ic_remove, "One less") { scope.launch { repo.changeQuantity(now, -1) } }
                AnimatedContent(
                    now.quantity, label = "count",
                    transitionSpec = {
                        val up = if (targetState > initialState) 1 else -1
                        (slideInVertically(Bc.spring()) { it * up } + fadeIn()) togetherWith (slideOutVertically { -it * up } + fadeOut())
                    },
                ) { Text("$it", Modifier.widthIn(min = 72.dp), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center) }
                StepButton(R.drawable.ic_add, "One more") { scope.launch { repo.changeQuantity(now, 1) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { scope.launch { repo.removeFromCollection(listOf(now)); open = null } }, Modifier.heightIn(min = 52.dp)) { Text("Remove") }
                Button(onClick = done, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Close") }
            }
        }
    }
}

/** The sort icon with its menu; the order in use has a tick. */
@Composable
private fun SortButton(sort: PartSort, onPick: (PartSort) -> Unit) = Box {
    var menu by remember { mutableStateOf(false) }
    IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.ic_sort), "Sort") }
    DropdownMenu(menu, onDismissRequest = { menu = false }, containerColor = Bc.Raised, shape = Bc.Corner) {
        PartSort.entries.forEach { s ->
            DropdownMenuItem(text = { Text(s.label) }, onClick = { menu = false; onPick(s) }, modifier = Modifier.semantics { selected = s == sort }, trailingIcon = { if (s == sort) Text("\u2713", color = Bc.Accent) })
        }
    }
}

@Composable
private fun StepButton(icon: Int, name: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    FilledIconButton(
        onClick, Modifier.pressScale(source).size(56.dp), shape = Bc.Corner, interactionSource = source,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Bc.Raised, contentColor = Bc.Text),
    ) { Icon(painterResource(icon), name) }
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
