package app.brickcraft.companion.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brickcraft.companion.R

/**
 * BrickCraft's look, with the colours of its website: black, dark azure for what is selected and for ordinary
 * actions (black text on it: white is too faint), brick red for the one main action of a screen.
 */
object Bc {
    val Bg = Color(0xFF000000)
    val Panel = Color(0xFF0D0F10)
    val Tile = Color(0xFF17191B)
    val Raised = Color(0xFF222629)
    val Edge = Color(0xFF33383C)
    val Accent = Color(0xFF1498D7)
    val OnAccent = Color(0xFF000000)
    val Red = Color(0xFFB40000)
    /** Red text: the brick red is too dark to read on black. */
    val Error = Color(0xFFFF7A70)
    val Text = Color(0xFFFFFFFF)
    val Dim = Color(0xFFA9B1B6)

    val Corner = RoundedCornerShape(4.dp)
    val SheetShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)

    /** The springy movement used everywhere. Compose skips it when Android's animations are switched off. */
    fun <T> spring(): SpringSpec<T> = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 400f)
}

/** Shrinks a little while pressed and springs back. */
fun Modifier.pressScale(source: InteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Bc.spring(), label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val plex = FontFamily(
    Font(R.font.ibm_plex_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.ibm_plex_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.ibm_plex_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

/** Titles: bold and narrow, like the headings of BrickCraft's website. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val plexTitle = FontFamily(
    Font(R.font.ibm_plex_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.width(78f))),
)

private val colors = darkColorScheme(
    primary = Bc.Accent, onPrimary = Bc.OnAccent,
    secondary = Bc.Red, onSecondary = Color.White,
    background = Bc.Bg, onBackground = Bc.Text,
    surface = Bc.Bg, onSurface = Bc.Text,
    surfaceVariant = Bc.Raised, onSurfaceVariant = Bc.Dim,
    surfaceContainerLowest = Bc.Bg, surfaceContainerLow = Bc.Tile, surfaceContainer = Bc.Tile,
    surfaceContainerHigh = Bc.Raised, surfaceContainerHighest = Bc.Raised,
    outline = Color(0xFF6B747A), outlineVariant = Bc.Edge,
    secondaryContainer = Bc.Accent, onSecondaryContainer = Bc.OnAccent,
    error = Bc.Error, onError = Color.Black,
)

private val type = Typography().run {
    fun TextStyle.p() = copy(fontFamily = plex)
    fun TextStyle.t() = copy(fontFamily = plexTitle, fontWeight = FontWeight.Bold)
    Typography(
        bodyLarge = bodyLarge.p().copy(fontSize = 16.sp, letterSpacing = 0.sp), bodyMedium = bodyMedium.p().copy(fontSize = 15.sp, letterSpacing = 0.sp), bodySmall = bodySmall.p().copy(fontSize = 14.sp, letterSpacing = 0.sp),
        titleLarge = titleLarge.p(), titleMedium = titleMedium.p().copy(fontSize = 18.sp, fontWeight = FontWeight.Medium), titleSmall = titleSmall.p().copy(fontSize = 16.sp),
        labelLarge = labelLarge.p().copy(fontSize = 15.sp, letterSpacing = 0.sp), labelMedium = labelMedium.p().copy(fontSize = 14.sp, letterSpacing = 0.sp), labelSmall = labelSmall.p().copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
        headlineSmall = headlineSmall.t(), headlineMedium = headlineMedium.t(), headlineLarge = headlineLarge.t().copy(fontSize = 40.sp, lineHeight = 42.sp),
        displaySmall = displaySmall.t(), displayMedium = displayMedium.t(), displayLarge = displayLarge.t(),
    )
}

@Composable
fun BrickcraftTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = colors,
    typography = type,
    shapes = Shapes(Bc.Corner, Bc.Corner, Bc.Corner, Bc.Corner, RoundedCornerShape(12.dp)),
    content = { androidx.compose.material3.Surface(color = Bc.Bg, contentColor = Bc.Text, content = content) },
)
