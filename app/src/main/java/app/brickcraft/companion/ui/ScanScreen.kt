package app.brickcraft.companion.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.brickcraft.companion.net.colorsOrEmpty
import app.brickcraft.companion.net.PartColor
import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.net.Match
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.LegoSource
import app.brickcraft.companion.net.ScanKind
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

@Composable
fun ScanScreen(vm: ScanViewModel, repo: CollectionRepository, rebrickable: LegoSource, onSearchByNumber: () -> Unit) {
    val color by vm.color.collectAsState()
    val state by vm.state.collectAsState()
    val kind by vm.kind.collectAsState()
    val palettes by repo.palettes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var picked by remember { mutableStateOf<Match?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScanKind.entries.forEach { k ->
                FilterChip(selected = kind == k, onClick = { vm.setKind(k) }, label = { Text(when (k) { ScanKind.PART -> "Part"; ScanKind.SET -> "Set"; ScanKind.FIG -> "Minifig" }) })
            }
        }
        when (val s = state) {
            ScanState.Idle -> CameraCapture(onJpeg = vm::onPhoto, modifier = Modifier.weight(1f).fillMaxWidth())
            is ScanState.Crop -> {
                val bmp = remember(s.jpeg) { BitmapFactory.decodeByteArray(s.jpeg, 0, s.jpeg.size) }
                CropView(bmp, onCancel = vm::clear, modifier = Modifier.weight(1f).fillMaxWidth(), onDone = { cropped ->
                    val out = ByteArrayOutputStream().also { cropped.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
                    val sample = colorSample(cropped)
                    vm.onCropped(out, guessColor(sample), sample)
                })
            }
            ScanState.Loading -> Text("Identifying...")
            ScanState.NoMatch -> {
                Text("No piece recognised. Try a closer photo on a plain background, crop tighter, or search by number.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::clear) { Text("Retake") }
                    Button(onClick = onSearchByNumber) { Text("Search by number") }
                }
            }
            ScanState.NoConnection -> {
                Text("No connection. Your photo is kept.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::retry) { Text("Retry") }
                    Button(onClick = vm::clear) { Text("Retake") }
                }
            }
            is ScanState.Results -> {
                Text("Tap the right match:")
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(s.matches.take(5)) { m ->
                        Column(Modifier.clickable { picked = m }) {
                            ItemRow(m.name, "${m.id} - ${(m.score * 100).toInt()}%", m.imageUrl)
                        }
                    }
                }
                Button(onClick = vm::clear) { Text("Retake") }
            }
        }
    }

    val results = state as? ScanState.Results
    picked?.let { m ->
        val k = results?.kind ?: kind
        if (k == ScanKind.SET) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { picked = null },
                title = { Text("Add ${m.name}?") },
                // Once the set is saved, back to the camera for the next piece.
                text = { SetActions(app.brickcraft.companion.data.SetRef(m.id, m.name, m.imageUrl), palettes, repo, onAdded = { picked = null; vm.clear() }) { rebrickable.setParts(m.id) } },
                confirmButton = {},
                dismissButton = { androidx.compose.material3.TextButton(onClick = { picked = null }) { Text("Close") } },
            )
        } else {
            // The photo's colour, ranked against the colours this part is really made in (once they are looked up).
            val known by produceState<List<PartColor>?>(null, m.id, k) { value = if (k == ScanKind.FIG) emptyList() else rebrickable.colorsOrEmpty(m.id) }
            val suggestions = remember(known, k) { if (k == ScanKind.FIG) emptyList() else rankColors(vm.sample, known.orEmpty()) }
            AddDialog(palettes, m.name, initialColor = color, fixedColor = if (k == ScanKind.FIG) "Minifig" else null, suggestions = suggestions, onDismiss = { picked = null }) { dests, c, qty ->
                picked = null
                vm.clear() // added: back to the camera for the next piece
                scope.launch {
                    repo.add(dests, PartLine(m.id, m.name, c, qty, m.imageUrl))
                    toast(context, "Added ${m.name}")
                }
            }
        }
    }
}

@Composable
private fun CameraCapture(onJpeg: (ByteArray) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (!granted) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("The camera is needed to identify pieces.")
            Button(onClick = { ask.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
        }
        return
    }
    val capture = remember { ImageCapture.Builder().build() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).also { view ->
                    val future = ProcessCameraProvider.getInstance(ctx)
                    future.addListener({
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                        future.get().unbindAll()
                        future.get().bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                    }, ContextCompat.getMainExecutor(ctx))
                }
            },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Button(onClick = {
            capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val jpeg = image.toUploadJpeg()
                    image.close()
                    onJpeg(jpeg)
                }
                override fun onError(e: ImageCaptureException) = toast(context, "Camera error: ${e.message}")
            })
        }) { Text("Take photo") }
    }
}

/** Upright JPEG, longest side at most 1024 px: keeps the upload small and the picture the right way up. */
private fun ImageProxy.toUploadJpeg(): ByteArray {
    val raw = planes[0].buffer.let { b -> ByteArray(b.remaining()).also { b.get(it) } }
    val src = BitmapFactory.decodeByteArray(raw, 0, raw.size)
    val scale = minOf(1f, 1024f / maxOf(src.width, src.height))
    val m = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()); postScale(scale, scale) }
    val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    return ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
}
