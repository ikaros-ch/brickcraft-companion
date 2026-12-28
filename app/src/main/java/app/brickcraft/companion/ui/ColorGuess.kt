package app.brickcraft.companion.ui

import android.graphics.Bitmap
import android.graphics.Color

/** Common LEGO colours (Rebrickable names) with their RGB. */
private val legoColors = listOf(
    "Black" to 0x05131D, "White" to 0xFFFFFF, "Red" to 0xC91A09, "Blue" to 0x0055BF, "Yellow" to 0xF2CD37,
    "Green" to 0x237841, "Orange" to 0xFE8A18, "Dark Bluish Gray" to 0x6C6E68, "Light Bluish Gray" to 0xA0A5A9,
    "Tan" to 0xE4CD9E, "Dark Tan" to 0x958A73, "Reddish Brown" to 0x582A12, "Dark Red" to 0x720E0F,
    "Dark Blue" to 0x0A3463, "Dark Green" to 0x184632, "Lime" to 0xBBE90B, "Bright Light Orange" to 0xF8BB3D,
    "Medium Blue" to 0x5A93DB, "Bright Light Blue" to 0x9FC3E9, "Dark Orange" to 0xA95500, "Bright Pink" to 0xE4ADC8,
    "Magenta" to 0x923978, "Purple" to 0x81007B, "Medium Azure" to 0x36AEBF, "Sand Green" to 0xA0BCAC,
)

/** The common colours as options (name and swatch), for colour pickers. */
val commonColors: List<ColorOption> get() = legoColors.map { (name, rgb) -> ColorOption(name, rgb) }

private fun nearest(rgb: Int): String {
    val r = Color.red(rgb); val g = Color.green(rgb); val b = Color.blue(rgb)
    return legoColors.minBy { (_, c) ->
        val dr = r - (c shr 16 and 255); val dg = g - (c shr 8 and 255); val db = b - (c and 255)
        2 * dr * dr + 4 * dg * dg + 3 * db * db // eye is most sensitive to green
    }.first
}

/**
 * The LEGO colour that most pixels of the middle of the picture are closest to. Near-white, low-colour
 * pixels count as background (a white table) unless that is all there is, then the part is "White".
 */
fun guessColor(pixels: IntArray): String {
    val votes = HashMap<String, Int>()
    for (p in pixels) {
        val hsv = FloatArray(3).also { Color.colorToHSV(p, it) }
        if (hsv[1] < 0.12f && hsv[2] > 0.88f) continue
        votes.merge(nearest(p), 1, Int::plus)
    }
    return votes.maxByOrNull { it.value }?.key ?: "White"
}

/** The middle 60% of [bmp] on a 32x32 grid: 361 pixels, enough to tell the colour and small to keep. */
fun colorSample(bmp: Bitmap): IntArray {
    val small = Bitmap.createScaledBitmap(bmp, 32, 32, true)
    val px = IntArray(32 * 32).also { small.getPixels(it, 0, 32, 0, 0, 32, 32) }
    return IntArray(19 * 19) { px[(6 + it / 19) * 32 + 6 + it % 19] }
}

fun guessColor(bmp: Bitmap): String = guessColor(colorSample(bmp))

/** The colour of what lies in the middle of [bmp], leaving out pixels that look like the table around it. */
fun liveColor(bmp: Bitmap): String {
    val side = 48
    val px = IntArray(side * side).also { Bitmap.createScaledBitmap(bmp, side, side, true).getPixels(it, 0, side, 0, 0, side, side) }
    val own = foreground(px, side)
    return guessColor(if (own.size >= 20) own else colorSample(bmp))
}
