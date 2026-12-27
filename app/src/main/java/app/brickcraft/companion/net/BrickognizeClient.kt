package app.brickcraft.companion.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

enum class ScanKind(val path: String) { PART("parts"), SET("sets"), FIG("figs") }

data class Match(val id: String, val name: String, val imageUrl: String, val score: Double)

/** Network failure or a failing service; the UI shows "No connection" and keeps the photo for a retry. */
class NoConnectionException(cause: Throwable? = null) : Exception("No connection", cause)

@Serializable private data class Item(
    val id: String,
    val name: String = "",
    @SerialName("img_url") val imgUrl: String = "",
    val score: Double = 0.0,
)

@Serializable private data class Results(val items: List<Item> = emptyList())

class BrickognizeClient(
    private val baseUrl: String = "https://api.brickognize.com",
    private val http: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun identify(jpeg: ByteArray, kind: ScanKind): List<Match> = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("query_image", "photo.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
            .build()
        val request = Request.Builder().url("$baseUrl/predict/${kind.path}/").post(body).build()
        try {
            http.newCall(request).execute().use { r ->
                if (!r.isSuccessful) throw NoConnectionException()
                json.decodeFromString<Results>(r.body!!.string()).items
                    .map { Match(it.id, it.name, it.imgUrl, it.score) }
                    .sortedByDescending { it.score }
            }
        } catch (e: IOException) {
            throw NoConnectionException(e)
        } catch (e: IllegalArgumentException) {
            throw NoConnectionException(e) // not an answer of the service, e.g. the login page of a public Wi-Fi
        }
    }
}
