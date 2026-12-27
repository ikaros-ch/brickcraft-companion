package app.brickcraft.companion.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App
import app.brickcraft.companion.bundle.InstalledBundle
import app.brickcraft.companion.bundle.Listed
import java.io.IOException
import kotlin.math.roundToInt

/** The bundles on the phone and those that can be had: from BrickCraft's list, a file, or a link to GitHub. */
@Composable
fun BundlesScreen(app: App, onBack: () -> Unit) {
    val m = app.bundles
    val context = LocalContext.current
    val installed by m.store.bundles.collectAsState()
    val listed by m.listed.collectAsState()
    val newer by m.newer.collectAsState()
    val installing by m.installing.collectAsState()
    val learning by app.recogniser.learning.collectAsState()
    val message by m.message.collectAsState()
    var linking by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<InstalledBundle?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) m.installFile { to -> (context.contentResolver.openInputStream(uri) ?: throw IOException()).use { i -> to.outputStream().use(i::copyTo) } }
    }
    LaunchedEffect(Unit) { m.refresh() }
    LaunchedEffect(message) { message?.let { toast(context, it); m.message.value = null } }
    val free = installing == null

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Bundles", "Parts made by others, found in search and by the camera", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            installing?.let { i ->
                Tile {
                    Text(i.progress?.let { "Downloading ${i.name}, ${(it * 100).roundToInt()}%" } ?: "Getting ${i.name} ready\u2026")
                    val p = i.progress
                    if (p != null) LinearProgressIndicator({ p }, Modifier.fillMaxWidth(), trackColor = Bc.Raised) else LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = Bc.Raised)
                    if (!i.ready) OutlinedButton(onClick = m::cancel) { Text("Cancel") }
                }
            }
            val mine = installed.orEmpty()
            if (mine.isNotEmpty()) Text("On this phone", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            mine.forEach { b ->
                Tile {
                    Text(b.name)
                    Text(listOf("Version ${b.version}", plural(b.parts.size, "part"), b.author.let { if (it.isEmpty()) "" else "by $it" }).filter { it.isNotEmpty() }.joinToString(", "), color = Bc.Dim, style = MaterialTheme.typography.bodySmall)
                    learning?.takeIf { it.bundle == b.id }?.let { l ->
                        Text("Learning what its parts look like: ${l.done} of ${l.total}. The camera finds the ones already learned. Keep the app open; if you close it, this goes on next time.", style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator({ l.done.toFloat() / l.total }, Modifier.fillMaxWidth(), trackColor = Bc.Raised)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        newer[b.id]?.let { v -> Button(onClick = { m.update(b) }, enabled = free) { Text("Update to $v") } }
                        OutlinedButton(onClick = { removing = b }, enabled = free) { Text("Remove") }
                    }
                }
            }
            Text("BrickCraft's list", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            when (val l = listed) {
                Listed.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = Bc.Raised)
                Listed.NoConnection -> { Text("No connection."); OutlinedButton(onClick = { m.refresh() }) { Text("Try again") } }
                is Listed.Ready -> {
                    val rest = l.bundles.filter { b -> mine.none { it.id == b.id } }
                    if (rest.isEmpty()) Text(if (l.bundles.isEmpty()) "The list is empty." else "You have them all.", color = Bc.Dim)
                    rest.forEach { b ->
                        Tile {
                            Text(b.name)
                            if (b.about.isNotEmpty()) Text(b.about, color = Bc.Dim, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { m.install(b) }, enabled = free) { Text("Install") }
                        }
                    }
                }
            }
            Text("Other bundles", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            Text("Only install bundles from people you trust.", color = Bc.Dim, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pick.launch(arrayOf("*/*")) }, enabled = free) { Text("Open a file") }
                OutlinedButton(onClick = { linking = true }, enabled = free) { Text("GitHub link") }
            }
        }
    }
    if (linking) NameSheet("Bundle from GitHub", "Link to the repository", hint = "Its newest release must have a .brick file.", confirm = "Install", onDismiss = { linking = false }) { linking = false; m.installLink(it) }
    removing?.let { b ->
        ConfirmDialog("Remove ${b.name}?", "Its parts leave the search and the camera. Those in your collection and palettes stay.", "Remove", onDismiss = { removing = null }) { removing = null; m.remove(b) }
    }
}

@Composable
private fun Tile(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().clip(Bc.Corner).background(Bc.Tile).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
