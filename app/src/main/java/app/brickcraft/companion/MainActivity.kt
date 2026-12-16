package app.brickcraft.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

private val tabs = listOf("Scan", "Search", "Collection", "Palettes")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as App
        setContent {
            MaterialTheme {
                var tab by remember { mutableIntStateOf(0) }
                val scan: ScanViewModel = viewModel(factory = viewModelFactory { initializer { ScanViewModel(app.brickognize) } })
                val search: SearchViewModel = viewModel(factory = viewModelFactory { initializer { SearchViewModel(app.rebrickable) } })
                Scaffold(bottomBar = {
                    NavigationBar {
                        tabs.forEachIndexed { i, name ->
                            NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(name) })
                        }
                    }
                }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        when (tab) {
                            0 -> ScanScreen(scan, app.repo, app.rebrickable, onSearchByNumber = { tab = 1 })
                            1 -> SearchScreen(search, app.repo)
                            2 -> CollectionScreen(app)
                            else -> PalettesScreen(app)
                        }
                    }
                }
            }
        }
    }
}
