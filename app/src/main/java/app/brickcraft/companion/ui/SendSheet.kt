package app.brickcraft.companion.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.brickcraft.companion.App
import app.brickcraft.companion.export.SendFile
import app.brickcraft.companion.export.Sender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private val saver = listSaver<SendFile?, Any>(
    save = { f -> if (f == null) emptyList() else listOf(f.path, ArrayList(f.palettes), ArrayList(f.parts), f.together) },
    restore = { l -> @Suppress("UNCHECKED_CAST") if (l.isEmpty()) null else SendFile(l[0] as String, l[1] as List<String>, l[2] as List<String>, l[3] as Boolean) },
)

/** Gives a function that makes a `.brick` file and then asks what to do with it. */
@Composable
fun rememberSend(app: App): (suspend (Sender) -> SendFile) -> Unit {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    // The file is there before the question, and this outlives a restart of the app behind Android's file picker.
    var file by rememberSaveable(stateSaver = saver) { mutableStateOf(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val f = file
        if (uri != null && f != null) scope.launch {
            if (copyTo(context, f, uri)) { app.sender.sent(f); file = null; toast(context, "Saved. Copy it to your PC and open it with BrickCraft.") }
            else toast(context, "Couldn't save the file there.")
        }
    }
    file?.let { f ->
        val bundles by app.recogniser.store.bundles.collectAsState()
        val from = bundles.orEmpty().filter { b -> val ids = b.parts.mapTo(HashSet()) { it.id.lowercase() }; f.parts.any { it.lowercase() in ids } }.map { it.name }
        BcSheet("Send to PC", onDismiss = { file = null }, subtitle = File(f.path).name) {
            val done = close
            if (f.together) Text("It has all your palettes" + if (f.palettes.size > 1) ": ${f.palettes.joinToString()}." else ".")
            Text("Open it on the PC with BrickCraft 5.4.0 or later. What you sent is then in the list above the parts. After a change, send it again to bring the PC up to date.", color = Bc.Dim)
            if (from.isNotEmpty()) Text("Some parts are from ${from.joinToString(" and ")}. Install that on the PC too.", color = Bc.Dim)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { save.launch(File(f.path).name) }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Save") }
                Button(onClick = { if (share(context, f)) { app.sender.sent(f); done() } else toast(context, "No app here can share it. Use Save.") }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text("Share") }
            }
        }
    }
    return { make ->
        scope.launch {
            try { file = make(app.sender) } catch (e: CancellationException) { throw e } catch (e: IOException) { toast(context, "Couldn't make the file. Is there room on the phone?") }
        }
    }
}

private suspend fun copyTo(context: Context, f: SendFile, to: Uri): Boolean = withContext(Dispatchers.IO) {
    try { File(f.path).inputStream().use { i -> (context.contentResolver.openOutputStream(to, "wt") ?: return@withContext false).use { o -> i.copyTo(o) } }; true }
    catch (e: IOException) { false } catch (e: SecurityException) { false }
}

private fun share(context: Context, f: SendFile): Boolean {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", File(f.path))
    val send = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    return try { context.startActivity(Intent.createChooser(send, null)); true } catch (e: android.content.ActivityNotFoundException) { false }
}
