package app.brickcraft.companion.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.brickcraft.companion.App
import app.brickcraft.companion.R
import app.brickcraft.companion.net.UpdateResult

/** Each time the app is opened it looks for a newer version; when there is one, a strip at the top offers it. */
@Composable
fun UpdateNotice(app: App) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { app.lookForUpdate() } }
    val update by app.update.collectAsState()
    // What the strip says while it closes.
    val last = remember { arrayOfNulls<UpdateResult.Available>(1) }
    update?.let { last[0] = it }
    val context = LocalContext.current
    AnimatedVisibility(update != null, enter = expandVertically(Bc.spring()), exit = shrinkVertically()) {
        val u = last[0] ?: return@AnimatedVisibility
        Row(Modifier.fillMaxWidth().background(Bc.Raised).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Version ${u.version} is out", Modifier.weight(1f))
            Button(onClick = { openUrl(context, u.apkUrl ?: u.pageUrl) }) { Text("Download") }
            IconButton(onClick = { app.update.value = null }) { Icon(painterResource(R.drawable.ic_close), "Not now") }
        }
    }
}
