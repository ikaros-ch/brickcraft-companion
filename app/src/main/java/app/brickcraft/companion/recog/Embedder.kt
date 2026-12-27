package app.brickcraft.companion.recog

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** How many numbers describe a whole picture, and an area of it before it is squeezed. */
const val WHOLE = 384
/** A picture is 16 x 16 areas. */
const val AREAS = 256
/** Numbers kept of an area. */
const val SMALL = 64

/** What the model says about n pictures: [whole] n x [WHOLE], [areas] n x [AREAS] x [SMALL]; each group has length 1. */
class Features(val whole: FloatArray, val areas: FloatArray)

/** Turns pictures (n x 3 x [SIDE] x [SIDE], 0..1) into numbers that are close when the pictures show the same part. */
fun interface Embedder { fun embed(images: FloatArray, n: Int): Features }

/** [model] is the ONNX file; [areas] the mean of all areas and the [SMALL] directions that say most about them. */
class OnnxEmbedder(model: ByteArray, areas: ByteArray, threads: Int = 0) : Embedder {
    private val env = OrtEnvironment.getEnvironment().apply { setTelemetry(false) } // see also AndroidManifest.xml
    private val session = env.createSession(model, OrtSession.SessionOptions().apply { if (threads > 0) setIntraOpNumThreads(threads) })
    private val basis = FloatArray(WHOLE * (SMALL + 1)).also { ByteBuffer.wrap(areas).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }

    override fun embed(images: FloatArray, n: Int): Features =
        OnnxTensor.createTensor(env, FloatBuffer.wrap(images), longArrayOf(n.toLong(), 3, SIDE.toLong(), SIDE.toLong())).use { t ->
            session.run(mapOf("image" to t)).use { r ->
                fun get(i: Int, size: Int) = FloatArray(size).also { (r[i] as OnnxTensor).floatBuffer.get(it) }
                Features(get(0, n * WHOLE), squeeze(get(1, n * AREAS * WHOLE), n * AREAS))
            }
        }

    private fun squeeze(x: FloatArray, n: Int): FloatArray {
        val out = FloatArray(n * SMALL); val v = FloatArray(WHOLE)
        for (i in 0 until n) {
            for (k in 0 until WHOLE) v[k] = x[i * WHOLE + k] - basis[k]
            for (d in 0 until SMALL) { var s = 0f; val o = (d + 1) * WHOLE; for (k in 0 until WHOLE) s += v[k] * basis[o + k]; out[i * SMALL + d] = s }
            toLengthOne(out, i * SMALL, SMALL)
        }
        return out
    }
}

internal fun toLengthOne(x: FloatArray, from: Int, n: Int) {
    var s = 0f
    for (i in from until from + n) s += x[i] * x[i]
    val l = kotlin.math.sqrt(s) + 1e-6f
    for (i in from until from + n) x[i] /= l
}
