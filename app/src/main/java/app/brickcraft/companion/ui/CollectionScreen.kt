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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.ModelSummary
import app.brickcraft.companion.export.Exporter
import kotlinx.coroutines.launch

@Composable
fun CollectionScreen(repo: CollectionRepository) {
    val models by repo.models().collectAsState(emptyList())
    var open by remember { mutableStateOf<Long?>(null) }
    val current = models.firstOrNull { it.id == open }
    val save = rememberSaver()
    val scope = rememberCoroutineScope()
    if (current == null) ModelList(models, onExportAll = {
        scope.launch { save("brickcraft-companion.json", Exporter.json(repo.withParts(models.map { it.id }))) }
    }) { open = it.id } else {
        BackHandler { open = null }
        ModelDetail(repo, current, save) { open = null }
    }
}

@Composable
private fun ModelList(models: List<ModelSummary>, onExportAll: () -> Unit, onOpen: (ModelSummary) -> Unit) {
    if (models.isEmpty()) {
        Text("No models yet. Scan or search a part or set and add it to a model.", Modifier.padding(16.dp))
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { OutlinedButton(onClick = onExportAll) { Text("Export all (JSON)") } }
        items(models, key = { it.id }) { m ->
            Column(Modifier.fillMaxWidth().clickable { onOpen(m) }) {
                Text(m.name)
                Text("${m.partCount} pieces" + (m.setNum?.let { " - set $it" } ?: ""))
            }
        }
    }
}

@Composable
private fun ModelDetail(repo: CollectionRepository, model: ModelSummary, save: (String, String) -> Unit, onClose: () -> Unit) {
    val parts by repo.parts(model.id).collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onClose) { Text("Back") }
            Button(onClick = { scope.launch { repo.deleteModel(model.id) } }) { Text("Delete model") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { scope.launch { save("${model.name}.csv", Exporter.csv(repo.withParts(listOf(model.id)).first())) } }) { Text("CSV") }
            OutlinedButton(onClick = { scope.launch { save("${model.name}.xml", Exporter.wantedListXml(repo.withParts(listOf(model.id)).first())) } }) { Text("Wanted list (XML)") }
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

/** Lets the user pick where to save, then writes [text] there. */
@Composable
private fun rememberSaver(): (name: String, text: String) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val text = pending
        if (uri != null && text != null) context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
        pending = null
    }
    return { name, text -> pending = text; launcher.launch(name) }
}
