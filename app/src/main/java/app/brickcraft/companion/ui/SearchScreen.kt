package app.brickcraft.companion.ui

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
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.RebrickableClient
import app.brickcraft.companion.net.SetInfo
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(vm: SearchViewModel, repo: CollectionRepository) {
    val state by vm.state.collectAsState()
    val models by repo.models().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf<PartInfo?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            query, { query = it }, label = { Text("Part number (3001) or set number (75192)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search(query) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.search(query) }, enabled = query.isNotBlank()) { Text("Search") }
        when (val s = state) {
            SearchState.Idle -> {}
            SearchState.Loading -> Text("Searching...")
            SearchState.NotFound -> Text("Nothing found for \"${query.trim()}\".")
            SearchState.NoKey -> Text("Add REBRICKABLE_KEY to local.properties and rebuild.")
            SearchState.NoConnection -> Text("No connection.")
            is SearchState.Part -> {
                ItemRow(s.info.name, s.info.partNum, s.info.imageUrl)
                Button(onClick = { adding = s.info }) { Text("Add to model") }
            }
            is SearchState.Set -> {
                ItemRow("${s.info.name} (${s.info.year})", s.info.setNum, s.info.imageUrl)
                Button(onClick = {
                    scope.launch {
                        val id = repo.createModel(s.info.name, s.info.setNum)
                        repo.addAll(id, s.parts)
                        toast(context, "Added ${s.info.name} (${s.parts.sumOf { it.quantity }} pieces)")
                    }
                }) { Text("Add set as model") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(s.parts) { p -> ItemRow("${p.quantity} x ${p.name}", "${p.partNum} - ${p.colorName}", p.imageUrl) }
                }
            }
        }
    }
    adding?.let { part ->
        AddToModelDialog(models, part.name, onDismiss = { adding = null }) { target, color, qty ->
            adding = null
            scope.launch {
                repo.addTo(target, PartLine(part.partNum, part.name, color, qty, part.imageUrl))
                toast(context, "Added ${part.name}")
            }
        }
    }
}

@Composable
fun ItemRow(title: String, subtitle: String, imageUrl: String?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(imageUrl, contentDescription = null, modifier = Modifier.size(64.dp))
        Column { Text(title); Text(subtitle) }
    }
}
