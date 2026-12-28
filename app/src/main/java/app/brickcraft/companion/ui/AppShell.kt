package app.brickcraft.companion.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.brickcraft.companion.App
import app.brickcraft.companion.R

/** Everything in the window: the logo, the chosen tab's screen and the navigation bar, or the setup at first launch. */
@Composable
fun AppShell(app: App) {
    var tab by rememberSaveable { mutableStateOf(Tab.Scan) }
    var page by rememberSaveable { mutableStateOf<MorePage?>(null) }
    var setup by rememberSaveable { mutableStateOf(app.needsSetup) }
    val scan: ScanViewModel = viewModel(factory = viewModelFactory { initializer { ScanViewModel(app.brickognize, app::findInBundles, app.recogniser::confirm) } })
    val search: SearchViewModel = viewModel(factory = viewModelFactory { initializer { SearchViewModel(app.lookup) } })
    val bundles by app.recogniser.store.bundles.collectAsState()
    LaunchedEffect(Unit) { app.learnBundles() }
    fun openSettings() { page = MorePage.Settings; tab = Tab.More }

    // The system bars are hidden, so their insets are 0; the cutout still needs room, and the keyboard pushes content up.
    Column(
        Modifier.fillMaxSize().background(Bc.Bg).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).imePadding(),
    ) {
        if (setup) {
            Logo()
            SetupScreen(app) { choice ->
                setup = false
                when (choice) { SetupChoice.Download -> openSettings(); SetupChoice.Key -> tab = Tab.Search; SetupChoice.Skip -> {} }
            }
            return@Column
        }
        UpdateNotice(app)
        // Each tab keeps its place (scrolling, an open palette) while another one is shown.
        val places = rememberSaveableStateHolder()
        val shift = with(LocalDensity.current) { 44.dp.roundToPx() }
        AnimatedContent(
            tab, Modifier.weight(1f).fillMaxWidth(), label = "tab",
            transitionSpec = {
                val way = if (targetState > initialState) shift else -shift
                (slideInHorizontally(Bc.spring()) { way } + fadeIn()) togetherWith (slideOutHorizontally { -way } + fadeOut())
            },
        ) { t ->
            places.SaveableStateProvider(t.name) {
                Column(Modifier.fillMaxSize()) {
                    if (t != Tab.Scan) Logo()
                    when (t) {
                        Tab.Scan -> ScanScreen(scan, app.repo, app.lookup, onSearchByNumber = { tab = Tab.Search }, liveAtStart = app.liveScan, onLive = { app.liveScan = it })
                        Tab.Search -> SearchScreen(search, app.repo, onOpenSettings = ::openSettings, bundles = bundles.orEmpty(), picture = app.recogniser::picture)
                        Tab.Collection -> CollectionScreen(app)
                        Tab.Palettes -> PalettesScreen(app)
                        Tab.More -> MoreScreen(app, page) { page = it }
                    }
                }
            }
        }
        // There is no room for the bar above the keyboard.
        val ime = WindowInsets.ime
        val density = LocalDensity.current
        val typing by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
        if (!typing) BrickNavBar(tab) { if (it == Tab.More && tab == Tab.More) page = null; tab = it }
    }
}

@Composable
private fun Logo() = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Image(painterResource(R.drawable.wordmark), "BrickCraft", Modifier.height(28.dp))
    Text("Companion", color = Bc.Dim, style = MaterialTheme.typography.labelMedium)
}
