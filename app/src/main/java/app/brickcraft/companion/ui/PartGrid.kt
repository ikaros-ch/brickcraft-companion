package app.brickcraft.companion.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.net.PartLine
import coil.compose.AsyncImage

/** Identifies a tile: part, colour and (in the collection grouped by set) the set. */
fun PartLine.key() = "$partNum/$colorName/${setNum ?: "*"}"

/** A titled block of tiles, e.g. the parts of one set. */
data class GridSection(val title: String?, val subtitle: String? = null, val parts: List<PartLine>)

/**
 * Pieces as tiles: the picture is always there (grey box until it loads), the part code under it,
 * then the number of pieces ([showQty]) or the colour. [needImage] is called for parts without a picture.
 * Long press starts selecting ([onLongClick]); [selected] tiles get a blue frame and a tick.
 */
@Composable
fun PartGrid(
    parts: List<PartLine>,
    showQty: Boolean,
    modifier: Modifier = Modifier,
    needImage: (String) -> Unit = {},
    selected: Set<String> = emptySet(),
    onLongClick: ((PartLine) -> Unit)? = null,
    onClick: (PartLine) -> Unit,
) = SectionedPartGrid(listOf(GridSection(null, null, parts)), showQty, modifier, needImage, selected, onLongClick, onClick)

/** [PartGrid] in titled blocks (the collection grouped by set). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SectionedPartGrid(
    sections: List<GridSection>,
    showQty: Boolean,
    modifier: Modifier = Modifier,
    needImage: (String) -> Unit = {},
    selected: Set<String> = emptySet(),
    onLongClick: ((PartLine) -> Unit)? = null,
    onClick: (PartLine) -> Unit,
) {
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp), modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sections.forEachIndexed { i, section ->
            if (section.title != null) item(key = "section/$i/${section.title}", span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = if (i == 0) 0.dp else 8.dp)) {
                    Text(section.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = Bc.Text)
                    section.subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Bc.Dim) }
                }
            }
            items(section.parts, key = { it.key() }) { p ->
                if (p.imageUrl == null) LaunchedEffect(p.partNum) { needImage(p.partNum) }
                val on = p.key() in selected
                // like the PC parts panel: dark tile, picture, "4x" top right, code along the bottom
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(if (on) Bc.Accent.copy(alpha = .18f) else Bc.Tile)
                        .border(if (on) 2.dp else 1.dp, if (on) Bc.Accent else Bc.Edge.copy(alpha = .4f), RoundedCornerShape(3.dp))
                        .semantics { this.selected = on }
                        .combinedClickable(onLongClick = onLongClick?.let { { it(p) } }, onClick = { onClick(p) }).padding(6.dp),
                ) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(80.dp).background(Color(0xFF3A3B41), RoundedCornerShape(3.dp))) { AsyncImage(p.imageUrl, null, Modifier.size(80.dp)) }
                        Text(p.partNum, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = Bc.Text)
                        if (!showQty) Text(p.colorName.ifBlank { "-" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
                    }
                    if (showQty) Text("${p.quantity}x", Modifier.align(Alignment.TopEnd), style = MaterialTheme.typography.labelMedium, color = Bc.Text)
                    if (on) Text(
                        "✓", Modifier.align(Alignment.TopStart).size(20.dp).background(Bc.Accent, CircleShape).padding(top = 1.dp),
                        color = Color.White, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Replaces a screen's buttons while tiles are selected: "3 selected", then the actions, then Done. */
@Composable
fun SelectionBar(count: Int, onAll: () -> Unit, onDone: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Bc.Panel).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$count selected", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = onAll) { Text("All") }
        actions()
        OutlinedButton(onClick = onDone) { Text("Done") }
    }
}

/** Selection rules shared by the screens: long press starts or adds, a tap while selecting toggles. */
fun Set<String>.toggle(p: PartLine) = if (p.key() in this) this - p.key() else this + p.key()
