package app.brickcraft.companion.ui

import androidx.camera.core.FocusMeteringAction
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.camera.core.Camera
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.brickcraft.companion.recog.BundleMatch
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.Alignment
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.ripple
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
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
fun ScanScreen(
    vm: ScanViewModel, repo: CollectionRepository, rebrickable: LegoSource, onSearchByNumber: () -> Unit,
    liveAtStart: Boolean = false, onLive: (Boolean) -> Unit = {},
) {
    var liveOn by rememberSaveable { mutableStateOf(liveAtStart) }
    val live by vm.live.collectAsState()
    val color by vm.color.collectAsState()
    val state by vm.state.collectAsState()
    val kind by vm.kind.collectAsState()
    val palettes by repo.palettes().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var picked by remember { mutableStateOf<Match?>(null) }
    var pickedBundle by remember { mutableStateOf<BundleMatch?>(null) }

    val kinds = @Composable {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            ScanKind.entries.forEach { k ->
                FilterChip(selected = kind == k, onClick = { vm.setKind(k) }, label = { Text(when (k) { ScanKind.PART -> "Part"; ScanKind.SET -> "Set"; ScanKind.FIG -> "Minifig" }, Modifier.padding(vertical = 12.dp)) })
            }
        }
    }
    when (val s = state) {
        ScanState.Idle -> CameraCapture(
            onJpeg = { vm.stopLive(); vm.onPhoto(it) }, between = kinds,
            liveOn = liveOn, guess = live, onLive = { liveOn = it; onLive(it); vm.stopLive() }, onFrame = vm::onFrame, onOpen = vm::openLive,
        )
        is ScanState.Crop -> Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val bmp = remember(s.jpeg) { BitmapFactory.decodeByteArray(s.jpeg, 0, s.jpeg.size) }
            CropView(bmp, onCancel = vm::clear, modifier = Modifier.weight(1f).fillMaxWidth(), onDone = { cropped ->
                val out = ByteArrayOutputStream().also { cropped.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
                val sample = colorSample(cropped)
                vm.onCropped(out, guessColor(sample), sample)
            })
            kinds()
        }
        ScanState.Loading -> Message("Identifying\u2026", vm.photo) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = Bc.Raised)
            OutlinedButton(onClick = vm::clear, Modifier.heightIn(min = 52.dp)) { Text("Cancel") }
        }
        ScanState.NoMatch -> Message("No piece recognised. Try a closer photo on a plain background, crop tighter, or search by number.", vm.photo) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("Retake", onClick = vm::clear)
                OutlinedButton(onClick = onSearchByNumber, Modifier.heightIn(min = 52.dp)) { Text("Search by number") }
            }
        }
        ScanState.NoConnection -> Message("No connection. Your photo is kept.", vm.photo) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton("Retry", onClick = vm::retry)
                OutlinedButton(onClick = vm::clear, Modifier.heightIn(min = 52.dp)) { Text("Retake") }
            }
        }
        is ScanState.Results -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tap the right match:", style = MaterialTheme.typography.headlineSmall)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // With bundles there are two groups. The camera always finds the bundle parts that look most like the photo, so
                // they only come first when LEGO isn't sure either.
                val lego = s.matches.take(5)
                val bundleFirst = (lego.firstOrNull()?.score ?: 0.0) < LEGO_SURE
                fun bundle(from: Int) {
                    if (s.bundle.isEmpty()) return
                    item { Group("From your bundles") }
                    itemsIndexed(s.bundle) { i, m -> MatchRow(from + i, m.part.name, "${m.part.id}, ${m.bundle.name}", m.imageUrl) { pickedBundle = m } }
                }
                if (bundleFirst) bundle(0)
                if (s.bundle.isNotEmpty()) item { Group("LEGO") }
                if (s.offline) item { Text("No connection, so LEGO parts weren't looked up.", color = Bc.Dim); OutlinedButton(onClick = vm::retry) { Text("Retry") } }
                else if (lego.isEmpty()) item { Text("No LEGO part recognised.", color = Bc.Dim) }
                itemsIndexed(lego) { i, m -> MatchRow(i + if (bundleFirst) s.bundle.size else 0, m.name, "${m.id}, ${(m.score * 100).roundToInt()}%", m.imageUrl) { picked = m } }
                if (!bundleFirst) bundle(lego.size)
            }
            OutlinedButton(onClick = vm::clear, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Retake") }
        }
    }

    pickedBundle?.let { m ->
        AddDialog(palettes, m.part.name, initialColor = m.color, onDismiss = { pickedBundle = null }) { dests, c, qty ->
            pickedBundle = null
            vm.onRight(m)
            vm.clear()
            scope.launch {
                repo.add(dests, PartLine(m.part.id, m.part.name, c, qty, m.imageUrl))
                toast(context, "Added ${m.part.name}")
            }
        }
    }
    val results = state as? ScanState.Results
    picked?.let { m ->
        val k = results?.kind ?: kind
        if (k == ScanKind.SET) {
            BcSheet("Add ${m.name}?", onDismiss = { picked = null }, subtitle = m.id) {
                // Once the set is saved, back to the camera for the next piece.
                SetActions(app.brickcraft.companion.data.SetRef(m.id, m.name, m.imageUrl), palettes, repo, onAdded = { picked = null; vm.clear() }) { rebrickable.setParts(m.id) }
            }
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
private fun Group(title: String) = Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun MatchRow(index: Int, name: String, about: String, imageUrl: String?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(Modifier.entrance(index).pressScale(source).clip(Bc.Corner).background(Bc.Tile).clickable(source, ripple(), onClick = onClick).padding(10.dp)) { ItemRow(name, about, imageUrl) }
}

/** The photo with a line about it and what can be done now. */
@Composable
private fun Message(text: String, photo: ByteArray?, actions: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val picture = remember(photo) { photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }
        if (picture != null) Image(picture, "Your photo", Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(Bc.Corner), contentScale = ContentScale.Fit)
        Text(text, style = MaterialTheme.typography.titleMedium)
        actions()
    }

/** Slides an item of a list in, the first one first. */
private fun Modifier.entrance(index: Int): Modifier = composed {
    val away = remember { Animatable(1f) }
    LaunchedEffect(Unit) { delay(index * 40L); away.animateTo(0f, Bc.spring()) }
    graphicsLayer { translationY = away.value * 48.dp.toPx(); alpha = (1f - away.value).coerceIn(0f, 1f) }
}

/** The camera over the full width, [between] (what to look for) under it, then the shutter. */
@Composable
private fun CameraCapture(
    onJpeg: (ByteArray) -> Unit, between: @Composable () -> Unit,
    liveOn: Boolean, guess: LiveGuess?, onLive: (Boolean) -> Unit,
    onFrame: (ByteArray, IntArray, String, IntArray) -> Unit, onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    if (!granted) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Text("The camera is needed to identify pieces.", style = MaterialTheme.typography.headlineSmall)
            MainButton("Allow camera") { ask.launch(Manifest.permission.CAMERA) }
        }
        return
    }
    val capture = remember { ImageCapture.Builder().build() }
    var taking by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<PreviewView?>(null) }
    // Leaving the screen lets go of the camera, which also puts the flash out.
    val bound = remember { mutableListOf<() -> Unit>() }
    var gone by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { gone = true; bound.forEach { it() } } }
    if (liveOn) LaunchedEffect(view) {
        val v = view ?: return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(700)
                val shot = v.bitmap ?: continue
                val f = withContext(Dispatchers.Default) { frame(shot) }
                onFrame(f.jpeg, f.thumb, f.color, f.sample)
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).also { v ->
                        // A plain view, so the picture moves and clips with the tab animation.
                        v.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        view = v
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            if (gone) return@addListener
                            val provider = future.get()
                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(v.surfaceProvider) }
                            provider.unbindAll()
                            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                            bound += { provider.unbind(preview, capture) }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Tap a point to focus (and set the brightness) there; a small square shows where.
            var focus by remember { mutableStateOf<Offset?>(null) }
            Canvas(
                Modifier.fillMaxSize().semantics { contentDescription = "Camera, tap to focus" }.pointerInput(Unit) {
                    detectTapGestures { at ->
                        val point = view?.meteringPointFactory?.createPoint(at.x, at.y) ?: return@detectTapGestures
                        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                        focus = at
                    }
                },
            ) {
                focus?.let { val side = 56.dp.toPx(); drawRect(Color.White, it - Offset(side / 2, side / 2), Size(side, side), style = Stroke(2.dp.toPx())) }
            }
            LaunchedEffect(focus) { if (focus != null) { delay(1200); focus = null } }
            if (liveOn) LiveCircle(guess, onOpen)
            Row(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CameraButton("Live", liveOn) { onLive(!liveOn) }
                if (camera?.cameraInfo?.hasFlashUnit() == true) CameraButton("Flash", torch) { torch = !torch; camera?.cameraControl?.enableTorch(torch) }
            }
        }
        between()
        Shutter(enabled = !taking) {
            taking = true
            capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    taking = false
                    val jpeg = image.toUploadJpeg()
                    image.close()
                    onJpeg(jpeg)
                }
                override fun onError(e: ImageCaptureException) { taking = false; toast(context, "Camera error: ${e.message}") }
            })
        }
    }
}

/** A switch that lies on the camera picture. */
@Composable
private fun CameraButton(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(Bc.Corner).background(if (on) Bc.Accent else Color.Black.copy(alpha = 0.6f))
            .toggleable(on, role = Role.Switch) { onClick() }.padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (on) Bc.OnAccent else Color.White, style = MaterialTheme.typography.labelLarge) }
}

/** The circle in the middle of the camera picture, with what it sees under it. */
@Composable
private fun BoxScope.LiveCircle(guess: LiveGuess?, onOpen: () -> Unit) {
    val ring = if (guess?.name != null) Bc.Accent else Color.White
    Canvas(Modifier.fillMaxSize()) { drawCircle(ring, radius = size.minDimension * CIRCLE / 2, style = Stroke(3.dp.toPx())) }
    val text = when {
        guess == null -> "Put one piece in the circle"
        guess.name != null -> listOf(guess.name, guess.color).filter { it.isNotEmpty() }.joinToString("\n")
        else -> listOfNotNull(
            guess.color.ifEmpty { null },
            when { guess.looking -> "Looking\u2026"; guess.offline -> "No connection"; guess.jpeg != null -> "Not recognised"; else -> "Hold still" },
        ).joinToString(", ")
    }
    Box(
        Modifier.align(Alignment.BottomCenter).padding(12.dp).clip(Bc.Corner).background(Color.Black.copy(alpha = 0.7f))
            .clickable(enabled = guess?.name != null, onClick = onOpen).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(if (guess?.name != null) "$text\nTap to add" else text, color = Color.White, textAlign = TextAlign.Center) }
}

private class Frame(val jpeg: ByteArray, val thumb: IntArray, val color: String, val sample: IntArray)

/** What lies in the circle of the camera picture [shot]. */
private fun frame(shot: Bitmap): Frame {
    val side = (minOf(shot.width, shot.height) * CIRCLE).toInt()
    val cut = Bitmap.createBitmap(shot, (shot.width - side) / 2, (shot.height - side) / 2, side, side)
    val small = if (side > 640) Bitmap.createScaledBitmap(cut, 640, 640, true) else cut
    val thumb = IntArray(THUMB * THUMB).also { Bitmap.createScaledBitmap(small, THUMB, THUMB, true).getPixels(it, 0, THUMB, 0, 0, THUMB, THUMB) }
    val jpeg = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    return Frame(jpeg, thumb, liveColor(small), colorSample(small))
}

/** A red brick in a white frame; it shrinks while pressed and while the photo is taken. */
@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed || !enabled) 0.78f else 1f, Bc.spring(), label = "shutter")
    Box(
        Modifier.size(84.dp).border(3.dp, Color.White, RoundedCornerShape(8.dp)).clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Take photo" }.padding(8.dp)
            .graphicsLayer { scaleX = size; scaleY = size }.background(Bc.Red, Bc.Corner),
    )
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
