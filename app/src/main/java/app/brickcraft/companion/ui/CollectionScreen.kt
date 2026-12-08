package app.brickcraft.companion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.ModelSummary
import kotlinx.coroutines.launch

@Composable
fun CollectionScreen(repo: CollectionRepository) {
    val models by repo.models().collectAsState(emptyList())
    var open by remember { mutableStateOf<Long?>(null) }
    val current = models.firstOrNull { it.id == open }
    if (current == null) ModelList(models) { open = it.id } else {
        BackHandler { open = null }
        ModelDetail(repo, current) { open = null }
    }
}

@Composable
private fun ModelList(models: List<ModelSummary>, onOpen: (ModelSummary) -> Unit) {
    if (models.isEmpty()) {
        Text("No models yet. Scan or search a part or set and add it to a model.", Modifier.padding(16.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(models, key = { it.id }) { m ->
            Column(Modifier.fillMaxWidth().clickable { onOpen(m) }) {
                Text(m.name)
                Text("${m.partCount} pieces" + (m.setNum?.let { " - set $it" } ?: ""))
            }
        }
    }
}

@Composable
private fun ModelDetail(repo: CollectionRepository, model: ModelSummary, onClose: () -> Unit) {
    val parts by repo.parts(model.id).collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClose) { Text("Back") }
            Button(onClick = { scope.launch { repo.deleteModel(model.id) } }) { Text("Delete model") }
        }
        Text("${model.name} - ${model.partCount} pieces")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(parts, key = { "${it.partNum}/${it.colorName}" }) { p ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name)
                        Text("${p.partNum}" + if (p.colorName.isNotBlank()) " - ${p.colorName}" else "")
                    }
                    TextButton(onClick = { scope.launch { repo.changeQuantity(model.id, p.partNum, p.colorName, -1) } }) { Text("-") }
                    Text("${p.quantity}")
                    TextButton(onClick = { scope.launch { repo.changeQuantity(model.id, p.partNum, p.colorName, 1) } }) { Text("+") }
                    TextButton(onClick = { scope.launch { repo.removePart(model.id, p.partNum, p.colorName) } }) { Text("x") }
                }
            }
        }
    }
}
