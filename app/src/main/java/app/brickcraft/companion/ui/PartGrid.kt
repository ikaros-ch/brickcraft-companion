package app.brickcraft.companion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.net.PartLine
import coil.compose.AsyncImage

/**
 * Pieces as tiles: the picture is always there (grey box until it loads), the part code under it,
 * then the number of pieces ([showQty]) or the colour. [needImage] is called for parts without a picture.
 */
@Composable
fun PartGrid(
    parts: List<PartLine>,
    showQty: Boolean,
    modifier: Modifier = Modifier,
    needImage: (String) -> Unit = {},
    onClick: (PartLine) -> Unit,
) {
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp), modifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(parts, key = { "${it.partNum}/${it.colorName}" }) { p ->
            if (p.imageUrl == null) LaunchedEffect(p.partNum) { needImage(p.partNum) }
            Card(onClick = { onClick(p) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(6.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(80.dp).background(Color(0xFFEDEDED))) { AsyncImage(p.imageUrl, null, Modifier.size(80.dp)) }
                    Text(p.partNum, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (showQty) "x ${p.quantity}" else p.colorName.ifBlank { "-" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
