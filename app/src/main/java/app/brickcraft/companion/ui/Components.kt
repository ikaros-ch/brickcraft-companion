package app.brickcraft.companion.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button as RoundButton
import androidx.compose.material3.OutlinedButton as RoundOutlinedButton
import androidx.compose.material3.TextButton as RoundTextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.brickcraft.companion.R

/** The big title at the top of a screen, with a line under it and an optional back arrow. */
@Composable
fun ScreenTitle(text: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = if (onBack == null) 16.dp else 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), "Back") }
        Column(Modifier.weight(1f)) {
            Text(text, style = if (onBack == null) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            subtitle?.let { Text(it, color = Bc.Dim) }
        }
        actions()
    }
}

/** Material's buttons with a brick's corners: Material has no theme setting for their round ends. */
@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    RoundButton(onClick, modifier.pressScale(source), enabled, shape = Bc.Corner, interactionSource = source, content = content)
}

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    RoundOutlinedButton(onClick, modifier.pressScale(source), enabled, shape = Bc.Corner, interactionSource = source, content = content)
}

@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) =
    RoundTextButton(onClick, modifier, enabled, shape = Bc.Corner, content = content)

/** The one main action of a screen: brick red. */
@Composable
fun MainButton(text: String, icon: Int? = null, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    RoundButton(
        onClick, modifier.pressScale(source).heightIn(min = 52.dp), enabled, shape = Bc.Corner, interactionSource = source,
        colors = ButtonDefaults.buttonColors(containerColor = Bc.Red, contentColor = Color.White, disabledContainerColor = Bc.Raised, disabledContentColor = Bc.Dim),
    ) {
        if (icon != null) { Icon(painterResource(icon), null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text)
    }
}

/** Room to leave under a list for [FloatingAction]. */
val FloatingRoom = 88.dp

/** The main action of a list, over its bottom right corner; it slides away while it is not wanted. */
@Composable
fun BoxScope.FloatingAction(text: String, icon: Int, visible: Boolean, enabled: Boolean, onClick: () -> Unit) = AnimatedVisibility(
    visible, Modifier.align(Alignment.BottomEnd).padding(16.dp),
    enter = slideInVertically(Bc.spring()) { it * 2 } + fadeIn(), exit = slideOutVertically { it * 2 } + fadeOut(),
) { MainButton(text, icon, enabled = enabled, onClick = onClick) }

/** One line of a menu: icon, what it is, what it does. */
@Composable
fun ActionRow(icon: Int, title: String, subtitle: String, trailing: Int = R.drawable.ic_chevron, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressScale(source).clip(Bc.Corner).background(Bc.Tile)
            .clickable(source, androidx.compose.material3.ripple(), onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), null)
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Bc.Dim)
        }
        Icon(painterResource(trailing), null, tint = Bc.Dim)
    }
}

/** Opens [url] in the browser; says so when the phone has none. */
fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        toast(context, "No browser found on this phone")
    }
}
