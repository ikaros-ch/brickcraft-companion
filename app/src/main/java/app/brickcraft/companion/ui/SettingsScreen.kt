package app.brickcraft.companion.ui

import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App
import app.brickcraft.companion.BuildConfig
import app.brickcraft.companion.catalog.CatalogManager
import app.brickcraft.companion.catalog.CatalogState
import app.brickcraft.companion.catalog.StorageLocation
import app.brickcraft.companion.net.REPO_URL
import app.brickcraft.companion.net.UpdateChecker
import app.brickcraft.companion.net.UpdateResult
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.Date

/** Settings tab: the downloaded database (download, update, where it lives, delete) and the Rebrickable API key. */
@Composable
fun SettingsScreen(app: App) {
    val state by app.catalog.state.collectAsState()
    val working = state is CatalogState.Working
    val installed = state is CatalogState.Ready || (state as? CatalogState.Failed)?.previous != null
    // Re-read the folder and free space whenever the database changes state (after a move, a download...).
    val locations = remember(state) { app.catalog.locations() }
    val current = remember(state) { app.catalog.dir }
    var deleting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Section("Parts database") {
            Hint("Rebrickable's full list of parts, sets and minifigs, kept on the phone. Search works without internet and without a key.")
            CatalogStatus(state)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (working) OutlinedButton(onClick = { app.catalog.cancel() }) { Text("Cancel") }
                else {
                    Button(onClick = { app.catalog.download() }) { Text(if (installed) "Update" else "Download") }
                    if (installed) OutlinedButton(onClick = { deleting = true }) { Text("Delete") }
                }
            }
            Text("Where to keep it", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            LocationPicker(locations, current, enabled = !working) { loc ->
                if (installed) app.catalog.moveTo(loc) else app.catalog.useFolder(loc)
            }
            if (installed) Hint("Picking another place moves the files there.")
        }

        Section("Rebrickable API key") {
            Hint("Optional when the database is downloaded: used for numbers newer than your copy. Without the database, Search needs it.")
            KeyField(app)
            GetKeyLink()
        }

        Section("About") {
            Hint("Brickcraft Companion ${BuildConfig.VERSION_NAME}. Part data from rebrickable.com.")
            Link("Source code and releases on GitHub", REPO_URL)
            UpdateCheck(BuildConfig.VERSION_NAME)
        }
    }

    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete the parts database?") },
        text = { Text("Search will use your Rebrickable key instead, if you set one. You can download it again any time.") },
        confirmButton = { TextButton(onClick = { deleting = false; app.catalog.delete() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Bc.Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        content()
    }
}

@Composable
fun Hint(text: String) = Text(text, style = MaterialTheme.typography.labelSmall, color = Bc.Dim)

@Composable
fun CatalogStatus(state: CatalogState) {
    when (state) {
        CatalogState.Missing -> Text("Not downloaded.")
        is CatalogState.Ready -> ReadyText(state)
        is CatalogState.Working -> {
            val pct = state.progress?.let { " ${(it * 100).toInt()}%" }.orEmpty()
            Text("${state.step}...$pct")
            state.progress?.let { p -> LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth()) }
                ?: LinearProgressIndicator(Modifier.fillMaxWidth())
            Hint("Keep the app open until it is done. You can use the other tabs meanwhile.")
        }
        is CatalogState.Failed -> {
            Text(state.message, color = Bc.Error)
            state.previous?.let { Text("Still using the previous copy:", color = Bc.Dim); ReadyText(it) }
        }
    }
}

@Composable
private fun ReadyText(s: CatalogState.Ready) {
    val ctx = LocalContext.current
    val date = if (s.builtAt > 0) DateFormat.getMediumDateFormat(ctx).format(Date(s.builtAt)) else "?"
    Text("Ready: ${"%,d".format(s.parts)} parts, ${"%,d".format(s.sets)} sets and minifigs.")
    Hint("Downloaded $date. Uses ${sizeText(s.dbBytes + s.downloadBytes)} (database ${sizeText(s.dbBytes)}, downloaded files ${sizeText(s.downloadBytes)}). Tap Update for newer parts.")
    if (!s.upToDate) Text("Made by an older version of the app: tap Update to get colour suggestions.", color = Bc.Error, style = MaterialTheme.typography.labelSmall)
}

/** "64 MB", "1.5 GB", "339 GB". */
fun sizeText(bytes: Long): String {
    val mb = (bytes + 500_000) / 1_000_000
    if (mb < 1000) return "$mb MB"
    val gb = bytes / 1e9
    return if (gb < 10) String.format(java.util.Locale.ROOT, "%.1f", gb).removeSuffix(".0") + " GB"
    else "${(bytes + 500_000_000) / 1_000_000_000} GB"
}

/** One row per storage place, with its free space. */
@Composable
fun LocationPicker(locations: List<StorageLocation>, selected: File, enabled: Boolean = true, onPick: (StorageLocation) -> Unit) {
    Column {
        locations.forEach { loc ->
            val on = loc.dir.path == selected.path
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).clickable(enabled = enabled && !on) { onPick(loc) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = on, onClick = { onPick(loc) }, enabled = enabled && !on)
                Column(Modifier.weight(1f)) {
                    Text(loc.label)
                    Hint("${sizeText(loc.freeBytes)} free${if (loc.freeBytes < CatalogManager.NEEDED_BYTES) " (not enough)" else ""}")
                }
            }
        }
    }
}

/** The key field with its Save button; saving shows "Key saved". */
@Composable
fun KeyField(app: App, onSaved: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(app.rebrickableKey) }
    val save = { app.rebrickableKey = key; toast(ctx, if (key.isBlank()) "Key removed" else "Key saved"); onSaved(key.trim()) }
    OutlinedTextField(
        key, { key = it }, label = { Text("Rebrickable API key") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { save() }),
    )
    Button(onClick = save) { Text("Save key") }
}

/** A line of blue text that opens [url] in the browser. */
@Composable
fun Link(text: String, url: String) {
    val ctx = LocalContext.current
    Text(text, style = MaterialTheme.typography.labelLarge, color = Bc.Accent,
        modifier = Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.padding(vertical = 4.dp))
}

/** "Check for updates": asks GitHub for the newest release; a newer one can be downloaded (the browser fetches the APK, Android installs it). */
@Composable
fun UpdateCheck(current: String, checker: UpdateChecker = remember { UpdateChecker() }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UpdateResult?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(enabled = !checking, onClick = { checking = true; scope.launch { result = checker.check(current); checking = false } }) {
            Text(if (checking) "Checking..." else "Check for updates")
        }
        (result as? UpdateResult.Available)?.let { r ->
            Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.apkUrl ?: r.pageUrl))) }) { Text("Download ${r.version}") }
        }
    }
    when (val r = result) {
        is UpdateResult.UpToDate -> Hint("You have the latest version (${r.version}).")
        is UpdateResult.Available -> Hint("Version ${r.version} is out. Download it, then open the file to install it over this one; your collection stays.")
        is UpdateResult.Failed -> Text(r.message, color = Bc.Error, style = MaterialTheme.typography.labelSmall)
        null -> {}
    }
}

@Composable
fun GetKeyLink() {
    val ctx = LocalContext.current
    Text(
        "It is free: make an account on rebrickable.com, then open your Profile > Settings > API. Open rebrickable.com",
        style = MaterialTheme.typography.labelSmall, color = Bc.Accent,
        modifier = Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://rebrickable.com/api/"))) },
    )
}
