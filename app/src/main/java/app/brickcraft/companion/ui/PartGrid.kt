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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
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
            // like the PC parts panel: dark tile, picture, "4x" top right, code along the bottom
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).background(Bc.Tile)
                    .border(1.dp, Bc.Edge.copy(alpha = .4f), RoundedCornerShape(3.dp)).clickable { onClick(p) }.padding(6.dp),
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(80.dp).background(Color(0xFF3A3B41), RoundedCornerShape(3.dp))) { AsyncImage(p.imageUrl, null, Modifier.size(80.dp)) }
                    Text(p.partNum, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = Bc.Text)
                    if (!showQty) Text(p.colorName.ifBlank { "-" }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = Bc.Dim)
                }
                if (showQty) Text("${p.quantity}x", Modifier.align(Alignment.TopEnd), style = MaterialTheme.typography.labelMedium, color = Bc.Text)
            }
        }
    }
}
