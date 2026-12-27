package app.brickcraft.companion.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brickcraft.companion.R

enum class Tab(val icon: Int) {
    Scan(R.drawable.ic_scan), Search(R.drawable.ic_search), Collection(R.drawable.ic_grid), Palettes(R.drawable.ic_palette), More(R.drawable.ic_menu)
}

/** Bottom navigation. The marker is a brick with two studs that springs to the chosen tab. */
@Composable
fun BrickNavBar(current: Tab, onPick: (Tab) -> Unit) = Column {
    HorizontalDivider(color = Bc.Edge)
    BoxWithConstraints(Modifier.fillMaxWidth().height(72.dp).background(Bc.Panel)) {
        val slot = maxWidth / Tab.entries.size
        val x by animateDpAsState(slot * current.ordinal + (slot - 56.dp) / 2, Bc.spring(), label = "brick")
        Box(Modifier.offset(x = x, y = 5.dp)) {
            Row(Modifier.padding(horizontal = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                repeat(2) { Box(Modifier.size(14.dp, 6.dp).background(Bc.Accent)) }
            }
            Box(Modifier.offset(y = 5.dp).size(56.dp, 32.dp).background(Bc.Accent, Bc.Corner))
        }
        // Five names have to fit side by side: they grow only a little with Android's font size.
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.1f))) {
            Row(Modifier.fillMaxSize()) {
                Tab.entries.forEach { t ->
                    val on = t == current
                    val source = remember { MutableInteractionSource() }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().testTag("tab-${t.name}").pressScale(source)
                            .selectable(on, source, null, role = Role.Tab) { onPick(t) }.padding(top = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(painterResource(t.icon), null, Modifier.size(24.dp), tint = if (on) Bc.OnAccent else Bc.Dim)
                        Text(t.name, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, color = if (on) Bc.Text else Bc.Dim)
                    }
                }
            }
        }
    }
}
