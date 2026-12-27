package app.brickcraft.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App
import app.brickcraft.companion.catalog.CatalogManager

/** Where first launch can go next. */
enum class SetupChoice { Download, Key, Skip }

/**
 * First launch: how should the app look up parts and sets? Download Rebrickable's database, paste an API key, or skip
 * (Scan works without either). Everything here can be changed later under More > Settings.
 */
@Composable
fun SetupScreen(app: App, onDone: (SetupChoice) -> Unit) {
    val locations = remember { app.catalog.locations() }
    var place by remember { mutableStateOf(locations.firstOrNull { it.freeBytes >= CatalogManager.NEEDED_BYTES } ?: locations.first()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Welcome", style = MaterialTheme.typography.headlineSmall)
        Text("To look up parts and sets by number, the app needs Rebrickable's list of parts. Pick one way:")

        Choice("Download the parts database (recommended)") {
            Hint("Search then works without internet and without an account. About ${CatalogManager.DOWNLOAD_MB} MB to download and about ${CatalogManager.APPROX_TOTAL_MB} MB on the phone. It takes a few minutes; keep the app open.")
            Text("Where to keep it", style = MaterialTheme.typography.titleSmall)
            LocationPicker(locations, place.dir) { place = it }
            Button(onClick = {
                app.catalog.useFolder(place)
                app.catalog.download()
                app.setupDone = true
                onDone(SetupChoice.Download)
            }) { Text("Download") }
        }

        Choice("Use a Rebrickable API key") {
            Hint("Search asks rebrickable.com each time, so it needs internet.")
            KeyField(app) { key -> if (key.isNotBlank()) { app.setupDone = true; onDone(SetupChoice.Key) } }
            GetKeyLink()
        }

        TextButton(onClick = { app.setupDone = true; onDone(SetupChoice.Skip) }) { Text("Skip for now (Scan works without either)") }
        Hint("You can change this any time under More > Settings.")
    }
}

@Composable
private fun Choice(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Bc.Panel).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        content()
    }
}
