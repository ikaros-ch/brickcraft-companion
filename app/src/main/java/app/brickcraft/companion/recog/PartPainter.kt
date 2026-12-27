package app.brickcraft.companion.recog

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Side of the square pictures the model looks at. */
const val SIDE = 224
/** From how many sides a part is learned. */
const val VIEWS = 24

/** [SIDE] x [SIDE] pixels, 0xAARRGGBB; the background is see-through. */
class Picture(val argb: IntArray)

/** Where the part is looked at from: a direction with z up, length 1. */
class View(val x: Float, val y: Float, val z: Float)

/** Spread evenly: 20 from above, as parts are photographed on a table, and 4 from below. */
val views: List<View> = List(VIEWS) { i ->
    val z = if (i < 20) 0.21 + 0.77 * (i + 0.5) / 20 else -0.2 - 0.7 * (i - 20 + 0.5) / 4
    val a = i * PI * (3 - sqrt(5.0)); val r = sqrt(1 - z * z)
    View((r * cos(a)).toFloat(), (r * sin(a)).toFloat(), z.toFloat())
}

/** The view for the part's picture in lists: from the front, a little above. */
val iconView = View(0.45f, -0.70f, 0.554f)

/** Pixels looked at for one picture. Real parts need some millions; without a limit a bad file could keep the phone busy for hours. */
private const val MAX_PIXELS = 250_000_000L
private const val FINE = 2 // pixels are drawn this many times finer, then averaged
private const val FOV = 36 * PI / 180

/** Draws parts without the phone's graphics chip, so it looks the same everywhere and runs in tests. Not for use by two threads at once. */
class PartPainter {
    private val w = SIDE * FINE
    private val depth = FloatArray(w * w)
    private val color = FloatArray(w * w * 3)
    private val cover = FloatArray(w * w)
    private var budget = 0L

    /** Null when there is nothing to draw. */
    fun paint(mesh: Mesh, view: View): Picture? {
        if (mesh.size == 0) return null
        val p = mesh.xyz
        val lo = FloatArray(3) { Float.MAX_VALUE }; val hi = FloatArray(3) { -Float.MAX_VALUE }
        for (i in p.indices) { val k = i % 3; if (p[i] < lo[k]) lo[k] = p[i]; if (p[i] > hi[k]) hi[k] = p[i] }
        val span = sqrt((0..2).sumOf { ((hi[it] - lo[it]).toDouble()).pow(2) }).toFloat()
        if (span <= 0f) return null
        budget = MAX_PIXELS
        depth.fill(Float.MAX_VALUE); color.fill(0f); cover.fill(0f)
        // The camera: d looks back at it, r to its right, u up.
        val d = floatArrayOf(view.x, view.y, view.z)
        var r = floatArrayOf(-d[1], d[0], 0f); val rl = sqrt(r[0] * r[0] + r[1] * r[1]); r = if (rl < 1e-3f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(r[0] / rl, r[1] / rl, 0f)
        val u = floatArrayOf(d[1] * r[2] - d[2] * r[1], d[2] * r[0] - d[0] * r[2], d[0] * r[1] - d[1] * r[0])
        val away = (1.03 / sin(FOV / 2)).toFloat(); val zoom = (w / 2 / kotlin.math.tan(FOV / 2)).toFloat()
        val k = 2 / span; val mx = (lo[0] + hi[0]) / 2; val my = (lo[1] + hi[1]) / 2; val mz = (lo[2] + hi[2]) / 2
        val sun = unit(FloatArray(3) { 0.75f * d[it] - 0.55f * r[it] + 0.75f * u[it] }); val fill = unit(FloatArray(3) { 0.6f * d[it] + 0.8f * r[it] })
        val s = FloatArray(9); val c = FloatArray(9)
        for (pass in 0..1) for (t in 0 until mesh.size) {
            val clear = mesh.rgb[t] and CLEAR != 0
            if (clear != (pass == 1)) continue // see-through ones over the rest
            for (v in 0..2) {
                val o = t * 9 + v * 3
                val x = (p[o] - mx) * k; val y = (p[o + 2] - mz) * k; val z = -(p[o + 1] - my) * k // LDraw's y points down
                c[v * 3] = x; c[v * 3 + 1] = y; c[v * 3 + 2] = z
                val far = away - (x * d[0] + y * d[1] + z * d[2])
                s[v * 3] = w / 2f + zoom * (x * r[0] + y * r[1] + z * r[2]) / far
                s[v * 3 + 1] = w / 2f - zoom * (x * u[0] + y * u[1] + z * u[2]) / far
                s[v * 3 + 2] = 1 / far
            }
            val e1x = c[3] - c[0]; val e1y = c[4] - c[1]; val e1z = c[5] - c[2]; val e2x = c[6] - c[0]; val e2y = c[7] - c[1]; val e2z = c[8] - c[2]
            var nx = e1y * e2z - e1z * e2y; var ny = e1z * e2x - e1x * e2z; var nz = e1x * e2y - e1y * e2x
            val nl = sqrt(nx * nx + ny * ny + nz * nz); if (nl < 1e-12f) continue
            // Towards the eye, whichever way round the triangle was written.
            val side = if (nx * (d[0] * away - c[0]) + ny * (d[1] * away - c[1]) + nz * (d[2] * away - c[2]) < 0) -nl else nl
            nx /= side; ny /= side; nz /= side
            val light = 0.70f + 0.72f * max(0f, nx * sun[0] + ny * sun[1] + nz * sun[2]) + 0.24f * max(0f, nx * fill[0] + ny * fill[1] + nz * fill[2])
            val rgb = mesh.rgb[t]
            triangle(s, LINEAR[rgb shr 16 and 255] * light, LINEAR[rgb shr 8 and 255] * light, LINEAR[rgb and 255] * light, if (clear) 0.6f else 1f)
        }
        val out = IntArray(SIDE * SIDE)
        for (y in 0 until SIDE) for (x in 0 until SIDE) {
            var a = 0f; var cr = 0f; var cg = 0f; var cb = 0f
            for (j in 0 until FINE) for (i in 0 until FINE) {
                val q = (y * FINE + j) * w + x * FINE + i; a += cover[q]; cr += color[q * 3]; cg += color[q * 3 + 1]; cb += color[q * 3 + 2]
            }
            if (a > 0f) out[y * SIDE + x] = ((a / (FINE * FINE) * 255 + 0.5f).toInt() shl 24) or (srgb(cr / a) shl 16) or (srgb(cg / a) shl 8) or srgb(cb / a)
        }
        return Picture(out)
    }

    private fun triangle(s: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        val ax = s[0]; val ay = s[1]; val bx = s[3]; val by = s[4]; val cx = s[6]; val cy = s[7]
        val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
        if (area == 0f || area.isNaN()) return
        val x0 = max(0, (min(ax, min(bx, cx)) - 0.5f).toInt()); val x1 = min(w - 1, (max(ax, max(bx, cx)) + 0.5f).toInt())
        val y0 = max(0, (min(ay, min(by, cy)) - 0.5f).toInt()); val y1 = min(w - 1, (max(ay, max(by, cy)) + 0.5f).toInt())
        if (x1 < x0 || y1 < y0) return
        budget -= (x1 - x0 + 1L) * (y1 - y0 + 1); if (budget < 0) return
        for (y in y0..y1) for (x in x0..x1) {
            val px = x + 0.5f; val py = y + 0.5f
            val wa = ((bx - px) * (cy - py) - (by - py) * (cx - px)) / area; val wb = ((cx - px) * (ay - py) - (cy - py) * (ax - px)) / area; val wc = 1 - wa - wb
            if (wa < 0 || wb < 0 || wc < 0) continue
            val far = 1 / (wa * s[2] + wb * s[5] + wc * s[8]); val q = y * w + x
            if (far >= depth[q]) continue
            if (a == 1f) { depth[q] = far; cover[q] = 1f; color[q * 3] = r; color[q * 3 + 1] = g; color[q * 3 + 2] = b }
            else {
                cover[q] = a + cover[q] * (1 - a)
                color[q * 3] = r * a + color[q * 3] * (1 - a); color[q * 3 + 1] = g * a + color[q * 3 + 1] * (1 - a); color[q * 3 + 2] = b * a + color[q * 3 + 2] * (1 - a)
            }
        }
    }

    private companion object {
        val LINEAR = FloatArray(256) { val v = it / 255.0; (if (v <= .04045) v / 12.92 else ((v + .055) / 1.055).pow(2.4)).toFloat() }
        val SRGB = IntArray(4097) { val v = it / 4096.0; ((if (v <= .0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - .055) * 255 + .5).toInt() }
        fun srgb(v: Float) = SRGB[(v * 4096).toInt().coerceIn(0, 4096)]
        fun unit(v: FloatArray): FloatArray { val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]); return FloatArray(3) { v[it] / l } }
    }
}
