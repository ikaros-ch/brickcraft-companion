package app.brickcraft.companion.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** Drag the corners (or the whole box) round the part; "Identify" returns just that area. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CropView(bitmap: Bitmap, onDone: (Bitmap) -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    var box by remember { mutableStateOf(IntSize.Zero) }
    // where the picture sits inside the box (ContentScale.Fit, centred)
    val scale = if (box == IntSize.Zero) 1f else min(box.width / bitmap.width.toFloat(), box.height / bitmap.height.toFloat())
    val shown = Size(bitmap.width * scale, bitmap.height * scale)
    val origin = Offset((box.width - shown.width) / 2, (box.height - shown.height) / 2)
    val image = Rect(origin, shown)
    var crop by remember(box) { mutableStateOf(Rect(image.left + shown.width * .1f, image.top + shown.height * .1f, image.right - shown.width * .1f, image.bottom - shown.height * .1f)) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f).fillMaxSize().onSizeChanged { box = it }) {
            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            Canvas(
                Modifier.fillMaxSize().pointerInput(image) {
                    var corner = -1 // 0 TL, 1 TR, 2 BL, 3 BR, 4 move
                    detectDragGestures(
                        onDragStart = { p ->
                            val pts = listOf(crop.topLeft, crop.topRight, crop.bottomLeft, crop.bottomRight)
                            val near = pts.indexOfFirst { (it - p).getDistance() < 72.dp.toPx() }
                            corner = if (near >= 0) near else 4
                        },
                        onDrag = { change, d ->
                            change.consume()
                            val c = crop
                            val min = 48.dp.toPx()
                            fun cx(v: Float) = v.coerceIn(image.left, image.right)
                            fun cy(v: Float) = v.coerceIn(image.top, image.bottom)
                            crop = when (corner) {
                                0 -> Rect(min(cx(c.left + d.x), c.right - min), min(cy(c.top + d.y), c.bottom - min), c.right, c.bottom)
                                1 -> Rect(c.left, min(cy(c.top + d.y), c.bottom - min), max(cx(c.right + d.x), c.left + min), c.bottom)
                                2 -> Rect(min(cx(c.left + d.x), c.right - min), c.top, c.right, max(cy(c.bottom + d.y), c.top + min))
                                3 -> Rect(c.left, c.top, max(cx(c.right + d.x), c.left + min), max(cy(c.bottom + d.y), c.top + min))
                                else -> {
                                    val dx = d.x.coerceIn(image.left - c.left, image.right - c.right)
                                    val dy = d.y.coerceIn(image.top - c.top, image.bottom - c.bottom)
                                    c.translate(dx, dy)
                                }
                            }
                        },
                    )
                },
            ) {
                val dim = Color.Black.copy(alpha = .5f)
                drawRect(dim, Offset.Zero, Size(size.width, crop.top))
                drawRect(dim, Offset(0f, crop.bottom), Size(size.width, size.height - crop.bottom))
                drawRect(dim, Offset(0f, crop.top), Size(crop.left, crop.height))
                drawRect(dim, Offset(crop.right, crop.top), Size(size.width - crop.right, crop.height))
                drawRect(Color.White, crop.topLeft, crop.size, style = Stroke(3.dp.toPx()))
                listOf(crop.topLeft, crop.topRight, crop.bottomLeft, crop.bottomRight).forEach { drawCircle(Color.White, 10.dp.toPx(), it) }
            }
        }
        Text("Drag a corner to resize the box, drag inside it to move. Keep only the piece inside.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onDone(cropBitmap(bitmap, crop, origin, scale)) }) { Text("Identify") }
            OutlinedButton(onClick = { onDone(bitmap) }) { Text("Use whole photo") }
            OutlinedButton(onClick = onCancel) { Text("Retake") }
        }
    }
}

/** The part of [src] under [crop] (view coordinates), given where the picture was drawn. */
fun cropBitmap(src: Bitmap, crop: Rect, origin: Offset, scale: Float): Bitmap {
    val x = ((crop.left - origin.x) / scale).toInt().coerceIn(0, src.width - 1)
    val y = ((crop.top - origin.y) / scale).toInt().coerceIn(0, src.height - 1)
    val w = (crop.width / scale).toInt().coerceIn(1, src.width - x)
    val h = (crop.height / scale).toInt().coerceIn(1, src.height - y)
    return Bitmap.createBitmap(src, x, y, w, h)
}
