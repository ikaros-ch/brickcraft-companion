package app.brickcraft.companion.bundle

import app.brickcraft.companion.net.NoConnectionException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException

private const val MAX_DOWNLOAD = 1L shl 30

@Serializable private data class Asset(val name: String = "", @SerialName("browser_download_url") val url: String = "")
@Serializable private data class Release(val assets: List<Asset> = emptyList())

/** BrickCraft's list of bundles, and `.brick` files of GitHub releases. [github], [raw] and [api] are changed by tests only. */
class BundleDownloads(
    private val http: OkHttpClient = OkHttpClient(),
    private val github: String = "https://github.com", private val raw: String = "https://raw.githubusercontent.com", private val api: String = "https://api.github.com",
) {
    private val json = Json { ignoreUnknownKeys = true }
    private fun place(url: String) = if (github == "https://github.com") url else url.replaceFirst("https://github.com", github)

    private suspend fun <T> get(url: String, client: OkHttpClient = http, use: suspend (Response) -> T): T = withContext(Dispatchers.IO) {
        try { client.newCall(Request.Builder().url(url).build()).execute().use { use(it) } } catch (e: IOException) { throw NoConnectionException(e) }
    }

    suspend fun list(): List<ListedBundle> = get("$raw/ikaros-ch/brickcraft/main/BUNDLES.md") { r ->
        if (!r.isSuccessful) throw NoConnectionException()
        readBundleList(r.body!!.string())
    }

    /** The version of the newest release that [url] (".../releases/latest/download/x.brick") leads to; null when it can't be told. */
    suspend fun newest(url: String): String? {
        if (!isBrickUrl(url) || "/releases/latest/" !in url) return null
        return get(place(url), http.newBuilder().followRedirects(false).build()) { r ->
            val to = r.header("Location")?.let { r.request.url.resolve(it) } ?: return@get null
            val s = to.pathSegments; val i = s.indexOf("download")
            if (i in 1 until s.size - 1) s[i + 1].removePrefix("v") else null
        }
    }

    /** The `.brick` in the newest release of a repository, as a link that keeps leading to the newest; null when it has none. */
    suspend fun find(link: String): String? {
        if (isBrickUrl(link.trim())) return link.trim()
        val repo = githubRepo(link) ?: return null
        return get("$api/repos/$repo/releases/latest") { r ->
            if (r.code == 404) return@get null
            if (!r.isSuccessful) throw NoConnectionException()
            val name = try { json.decodeFromString<Release>(r.body!!.string()) } catch (e: IllegalArgumentException) { throw NoConnectionException(e) }
                .assets.firstOrNull { it.name.endsWith(".brick") }?.name ?: return@get null
            "https://github.com/$repo/releases/latest/download/$name".takeIf(::isBrickUrl)
        }
    }

    /** [progress] gets 0..1, or null when the size isn't known. @throws BadBundleException when there is no such file, or it is too big. */
    suspend fun download(url: String, to: File, progress: (Float?) -> Unit) {
        if (!isBrickUrl(url)) throw BadBundleException("only .brick files from GitHub releases can be downloaded")
        val room = try { get(place(url)) { r ->
            if (r.code == 404) throw BadBundleException("its .brick file isn't there any more")
            if (!r.isSuccessful) throw NoConnectionException()
            val size = r.body!!.contentLength(); var n = 0L
            if (size > MAX_DOWNLOAD) throw BadBundleException("it is bigger than 1 GB")
            // Writing may fail for want of room, which is no matter of connection.
            val out = try { to.outputStream() } catch (e: IOException) { return@get false }
            out.use { o ->
                val s = r.body!!.byteStream(); val b = ByteArray(1 shl 16)
                while (true) {
                    kotlin.coroutines.coroutineContext.ensureActive()
                    val k = s.read(b); if (k < 0) break
                    n += k; if (n > MAX_DOWNLOAD) throw BadBundleException("it is bigger than 1 GB")
                    try { o.write(b, 0, k) } catch (e: IOException) { return@get false }
                    progress(if (size > 0) n.toFloat() / size else null)
                }
            }
            if (size > 0 && n != size) throw NoConnectionException()
            true
        } } catch (e: Throwable) { to.delete(); throw e }
        if (!room) { to.delete(); throw BadBundleException("there may not be enough room on the phone") }
    }
}
