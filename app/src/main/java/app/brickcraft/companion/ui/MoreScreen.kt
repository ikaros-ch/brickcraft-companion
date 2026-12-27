package app.brickcraft.companion.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.App
import app.brickcraft.companion.R

const val SITE = "https://ikaros-ch.github.io/brickcraft/"

enum class MorePage { Bundles, Settings }

/** What isn't a tab of its own: BrickCraft's pages on the web, the bundles and the settings; [page] is the one that is open. */
@Composable
fun MoreScreen(app: App, page: MorePage?, onPage: (MorePage?) -> Unit) {
    if (page != null) {
        BackHandler { onPage(null) }
        when (page) {
            MorePage.Bundles -> BundlesScreen(app, onBack = { onPage(null) })
            MorePage.Settings -> Column(Modifier.fillMaxSize()) {
                ScreenTitle("Settings", onBack = { onPage(null) })
                SettingsScreen(app)
            }
        }
        return
    }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("More")
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("BrickCraft online", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
            ActionRow(R.drawable.ic_web, "BrickCraft website", "The PC app, guides and downloads", R.drawable.ic_open) { openUrl(context, SITE) }
            ActionRow(R.drawable.ic_cube, "3D viewer", "Open a model and build it step by step", R.drawable.ic_open) { openUrl(context, SITE + "viewer.html") }
            ActionRow(R.drawable.ic_shapes, "Stud.io parts", "2,466 parts only Stud.io has", R.drawable.ic_open) { openUrl(context, SITE + "studio-parts.html") }
            Text("This app", Modifier.padding(top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
            ActionRow(R.drawable.ic_bundle, "Bundles", "Add parts made by others") { onPage(MorePage.Bundles) }
            ActionRow(R.drawable.ic_tune, "Settings", "Parts database, key and updates") { onPage(MorePage.Settings) }
        }
    }
}
