package app.brickcraft.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.ui.Bc
import app.brickcraft.companion.ui.BrickcraftTheme
import app.brickcraft.companion.ui.SettingsScreen
import app.brickcraft.companion.ui.SetupChoice
import app.brickcraft.companion.ui.SetupScreen
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.brickcraft.companion.ui.CollectionScreen
import app.brickcraft.companion.ui.PalettesScreen
import app.brickcraft.companion.ui.ScanScreen
import app.brickcraft.companion.ui.ScanViewModel
import app.brickcraft.companion.ui.SearchScreen
import app.brickcraft.companion.ui.SearchViewModel

private val tabs = listOf("Scan", "Search", "Collection", "Palettes", "Settings")
private const val SEARCH = 1
private const val SETTINGS = 4

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as App
        setContent {
            BrickcraftTheme {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var setup by rememberSaveable { mutableStateOf(app.needsSetup) }
                val scan: ScanViewModel = viewModel(factory = viewModelFactory { initializer { ScanViewModel(app.brickognize) } })
                val search: SearchViewModel = viewModel(factory = viewModelFactory { initializer { SearchViewModel(app.lookup) } })
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
                    Row(
                        Modifier.fillMaxWidth().background(Bc.Panel).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(painterResource(R.mipmap.ic_launcher), null, Modifier.size(32.dp))
                        Image(painterResource(R.drawable.wordmark), "BrickCraft", Modifier.height(22.dp))
                        Text("Companion", color = Bc.Dim, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    }
                    if (setup) {
                        SetupScreen(app) { choice ->
                            setup = false
                            tab = when (choice) { SetupChoice.Download -> SETTINGS; SetupChoice.Key -> SEARCH; SetupChoice.Skip -> 0 }
                        }
                        return@Column
                    }
                    // Five tabs do not fit a narrow phone: the row scrolls sideways.
                    Row(
                        Modifier.fillMaxWidth().background(Bc.Panel).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        tabs.forEachIndexed { i, name ->
                            val on = tab == i
                            Text(
                                name, color = if (on) Color.White else Bc.Text, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(if (on) Bc.Accent else Color.Transparent)
                                    .clickable { tab = i }.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            0 -> ScanScreen(scan, app.repo, app.lookup, onSearchByNumber = { tab = SEARCH })
                            SEARCH -> SearchScreen(search, app.repo, onOpenSettings = { tab = SETTINGS })
                            2 -> CollectionScreen(app)
                            3 -> PalettesScreen(app)
                            else -> SettingsScreen(app)
                        }
                    }
                }
            }
        }
    }
}
