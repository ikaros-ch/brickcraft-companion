package app.brickcraft.companion.ui

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.SetInfo
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(vm: SearchViewModel, repo: CollectionRepository, onOpenSettings: () -> Unit = {}) {
    val state by vm.state.collectAsState()
    val palettes by repo.palettes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf<PartInfo?>(null) }

    val keyboard = LocalSoftwareKeyboardController.current
    fun find() { if (query.isNotBlank()) { keyboard?.hide(); vm.search(query) } } // the results need the room
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Find a part or set")
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                query, { query = it }, label = { Text("Part number (3001) or set number (75192)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { find() }),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Bc.Raised, unfocusedContainerColor = Bc.Raised, unfocusedBorderColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = { find() }, Modifier.heightIn(min = 52.dp), enabled = query.isNotBlank()) { Text("Search") }
            when (val s = state) {
                SearchState.Idle -> {}
                SearchState.Loading -> { Text("Searching..."); LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = Bc.Raised) }
                SearchState.NotFound -> Text("Nothing found for \"${query.trim()}\".")
                is SearchState.NoKey -> {
                    Text(s.message)
                    OutlinedButton(onClick = onOpenSettings) { Text("Open Settings") }
                }
                SearchState.NoConnection -> Text("No connection.")
                is SearchState.Part -> {
                    Card { ItemRow(s.info.name, s.info.partNum, s.info.imageUrl) }
                    MainButton("Add...") { adding = s.info }
                }
                is SearchState.Set -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Card { ItemRow(if (s.info.year > 0) "${s.info.name} (${s.info.year})" else s.info.name, s.info.setNum, s.info.imageUrl) }
                            SetActions(app.brickcraft.companion.data.SetRef(s.info.setNum, s.info.name, s.info.imageUrl), palettes, repo) { s.parts }
                        }
                    }
                    items(s.parts) { p -> Card { ItemRow("${p.quantity} x ${p.name}", "${p.partNum}, ${p.colorName}", p.imageUrl) } }
                }
            }
        }
    }
    adding?.let { part ->
        // No photo here: the colour the part most often comes in is suggested first.
        val known by produceState(emptyList<app.brickcraft.companion.net.PartColor>(), part.partNum) { value = vm.colorsOf(part.partNum) }
        AddDialog(palettes, part.name, suggestions = if (known.isEmpty()) emptyList() else rankColors(null, known), onDismiss = { adding = null }) { dests, color, qty ->
            adding = null
            scope.launch {
                repo.add(dests, PartLine(part.partNum, part.name, color, qty, part.imageUrl))
                toast(context, "Added ${part.name}")
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().clip(Bc.Corner).background(Bc.Tile).padding(10.dp)) { content() }

@Composable
fun ItemRow(title: String, subtitle: String, imageUrl: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(imageUrl, contentDescription = null, modifier = Modifier.size(64.dp).clip(Bc.Corner))
        Column { Text(title); Text(subtitle, color = Bc.Dim) }
    }
}
