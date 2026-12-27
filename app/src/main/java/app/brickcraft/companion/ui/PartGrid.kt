package app.brickcraft.companion.ui

import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.remember
import androidx.compose.material3.ripple
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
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
 * Pieces as tiles: the picture is always there (grey box until it loads), the part code and colour under it,
 * the number of pieces ([showQty]) in the corner. [needImage] is called for parts without a picture.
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
    bottomRoom: Dp = 8.dp,
    onClick: (PartLine) -> Unit,
) = SectionedPartGrid(listOf(GridSection(null, null, parts)), showQty, modifier, needImage, selected, onLongClick, bottomRoom = bottomRoom, onClick = onClick)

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
    state: LazyGridState = rememberLazyGridState(),
    bottomRoom: Dp = 8.dp,
    onClick: (PartLine) -> Unit,
) {
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp), modifier.testTag("parts"), state,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomRoom),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        sections.forEachIndexed { i, section ->
            if (section.title != null) item(key = "section/$i/${section.title}", span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.animateItem().padding(top = if (i == 0) 0.dp else 8.dp)) {
                    Text(section.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = Bc.Text)
                    section.subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Bc.Dim) }
                }
            }
            items(section.parts, key = { it.key() }) { p ->
                if (p.imageUrl == null) LaunchedEffect(p.partNum) { needImage(p.partNum) }
                val on = p.key() in selected
                // like the PC parts panel: dark tile, picture, "4x" top right, code along the bottom
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier.animateItem().testTag("tile").fillMaxWidth().pressScale(source).clip(Bc.Corner).background(Bc.Tile)
                        .border(2.dp, if (on) Bc.Accent else Color.Transparent, Bc.Corner)
                        .semantics { this.selected = on }
                        .combinedClickable(source, ripple(), onLongClick = onLongClick?.let { { it(p) } }, onClick = { onClick(p) }),
                ) {
                    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        PartPicture(p.imageUrl)
                        Text(p.partNum, Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge, color = Bc.Text)
                        Text(p.colorName.ifBlank { "-" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
                    }
                    if (showQty) Text("${p.quantity}x", Modifier.align(Alignment.TopEnd).background(Bc.Bg, Bc.Corner).padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = Bc.Text)
                    if (on) Text(
                        "\u2713", Modifier.align(Alignment.TopStart).size(24.dp).background(Bc.Accent, Bc.Corner).padding(top = 2.dp),
                        color = Bc.OnAccent, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** A part's picture, or its grey place while there is none. */
@Composable
private fun PartPicture(url: String?) =
    Box(Modifier.size(80.dp).background(Color(0xFF3A3B41), Bc.Corner)) { AsyncImage(url, null, Modifier.size(80.dp).clip(Bc.Corner)) }

/** One category of the collection. */
data class CategoryGroup(val name: String, val parts: List<PartLine>)

/** The categories as tiles, like BrickCraft's parts panel: a picture of one of its parts, the name, the pieces. */
@Composable
fun CategoryGrid(groups: List<CategoryGroup>, modifier: Modifier, needImage: (String) -> Unit, state: LazyGridState, bottomRoom: Dp, onOpen: (String) -> Unit) =
    LazyVerticalGrid(
        GridCells.Adaptive(132.dp), modifier.testTag("categories"), state,
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomRoom),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(groups, key = { it.name }) { g ->
            val picture = g.parts.firstNotNullOfOrNull { it.imageUrl }
            if (picture == null) LaunchedEffect(g.name) { needImage(g.parts.first().partNum) }
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.animateItem().fillMaxWidth().pressScale(source).clip(Bc.Corner).background(Bc.Tile)
                    .clickable(source, ripple()) { onOpen(g.name) }.padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PartPicture(picture)
                Text(g.name, Modifier.padding(top = 4.dp), textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                Text(plural(g.parts.sumOf { it.quantity }, "piece"), style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
            }
        }
    }

/** Replaces a screen's buttons while tiles are selected: "3 selected", then the actions, then Done. */
@Composable
fun SelectionBar(count: Int, onAll: () -> Unit, onDone: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    // While the bar slides away nothing is selected any more: it keeps its last count.
    val last = remember { intArrayOf(count) }
    if (count > 0) last[0] = count
    Row(
        Modifier.fillMaxWidth().background(Bc.Panel).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${last[0]} selected", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = onAll) { Text("All") }
        actions()
        OutlinedButton(onClick = onDone) { Text("Done") }
    }
}

/** Selection rules shared by the screens: long press starts or adds, a tap while selecting toggles. */
fun Set<String>.toggle(p: PartLine) = if (p.key() in this) this - p.key() else this + p.key()

/** Slides between a screen's own buttons and its [SelectionBar]. */
@Composable
fun BarSwitch(selecting: Boolean, bar: @Composable () -> Unit, buttons: @Composable () -> Unit) = AnimatedContent(
    selecting, label = "bar",
    transitionSpec = { (slideInVertically(Bc.spring()) { -it / 2 } + fadeIn()) togetherWith fadeOut() },
) { if (it) bar() else buttons() }
