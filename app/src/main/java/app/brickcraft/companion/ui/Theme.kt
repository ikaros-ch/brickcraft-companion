package app.brickcraft.companion.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brickcraft.companion.R

/** BrickCraft's PC look: dark panels, grey tiles, one bright blue accent, IBM Plex Sans, small corners. */
object Bc {
    val Bg = Color(0xFF1B1C1F)
    val Panel = Color(0xFF25262A)
    val Tile = Color(0xFF2C2D32)
    val Edge = Color(0xFF5A5F69)
    val Accent = Color(0xFF1F6FEB)
    val Red = Color(0xFFC91A09)   // the "BRICK" half of the logo
    val Text = Color(0xFFDCDEE3)
    val Dim = Color(0xFF9096A3)
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val plex = FontFamily(
    Font(R.font.ibm_plex_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(R.font.ibm_plex_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.ibm_plex_sans, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
)

private val colors = darkColorScheme(
    primary = Bc.Accent, onPrimary = Color.White,
    secondary = Bc.Red, onSecondary = Color.White,
    background = Bc.Bg, onBackground = Bc.Text,
    surface = Bc.Panel, onSurface = Bc.Text,
    surfaceVariant = Bc.Tile, onSurfaceVariant = Bc.Dim,
    surfaceContainer = Bc.Panel, surfaceContainerHigh = Bc.Panel, surfaceContainerHighest = Bc.Tile,
    outline = Bc.Edge, outlineVariant = Bc.Edge,
    secondaryContainer = Bc.Accent, onSecondaryContainer = Color.White,
)

private val type = Typography().run {
    fun TextStyle.p() = copy(fontFamily = plex)
    Typography(
        bodyLarge = bodyLarge.p().copy(fontSize = 14.sp), bodyMedium = bodyMedium.p().copy(fontSize = 13.sp), bodySmall = bodySmall.p(),
        titleLarge = titleLarge.p(), titleMedium = titleMedium.p().copy(fontSize = 15.sp), titleSmall = titleSmall.p(),
        labelLarge = labelLarge.p().copy(fontSize = 13.sp), labelMedium = labelMedium.p(), labelSmall = labelSmall.p().copy(fontSize = 11.sp),
        headlineSmall = headlineSmall.p(), headlineMedium = headlineMedium.p(), headlineLarge = headlineLarge.p(),
        displaySmall = displaySmall.p(), displayMedium = displayMedium.p(), displayLarge = displayLarge.p(),
    )
}

@Composable
fun BrickcraftTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = colors,
    typography = type,
    shapes = Shapes(RoundedCornerShape(3.dp), RoundedCornerShape(3.dp), RoundedCornerShape(4.dp), RoundedCornerShape(4.dp), RoundedCornerShape(4.dp)),
    content = { androidx.compose.material3.Surface(color = Bc.Bg, contentColor = Bc.Text, content = content) },
)
