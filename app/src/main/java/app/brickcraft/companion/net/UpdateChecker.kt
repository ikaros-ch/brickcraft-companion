package app.brickcraft.companion.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

const val REPO_URL = "https://github.com/ikaros-ch/brickcraft-companion"
private const val LATEST_URL = "https://api.github.com/repos/ikaros-ch/brickcraft-companion/releases/latest"

sealed interface UpdateResult {
    data class UpToDate(val version: String) : UpdateResult
    /** [apkUrl] is null when the release has no APK attached; [pageUrl] is the release page. */
    data class Available(val version: String, val apkUrl: String?, val pageUrl: String) : UpdateResult
    data class Failed(val message: String) : UpdateResult
}

/**
 * True when [remote] ("v0.4.0") is a later version than [local] ("0.3.1"), comparing number by number.
 * Anything after a dash ("-beta") is a pre-release of that number, so never newer than it.
 */
fun isNewer(remote: String, local: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val r = parts(remote); val l = parts(local)
    for (i in 0 until maxOf(r.size, l.size)) {
        val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
        if (a != b) return a > b
    }
    return false
}

@Serializable private data class AssetDto(val name: String = "", @SerialName("browser_download_url") val url: String = "")
@Serializable private data class ReleaseDto(
    @SerialName("tag_name") val tag: String = "",
    @SerialName("html_url") val page: String = "",
    val assets: List<AssetDto> = emptyList(),
)

/** Asks GitHub for the newest release of the app (the repo is public, so no login is needed). */
class UpdateChecker(private val http: OkHttpClient = OkHttpClient(), private val url: String = LATEST_URL) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(current: String): UpdateResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) return@withContext UpdateResult.Failed("GitHub did not answer (${r.code}). Try again later.")
                val rel = json.decodeFromString<ReleaseDto>(r.body!!.string())
                val version = rel.tag.removePrefix("v")
                if (!isNewer(rel.tag, current)) UpdateResult.UpToDate(current)
                else UpdateResult.Available(version, rel.assets.firstOrNull { it.name.endsWith(".apk") }?.url, rel.page.ifBlank { "$REPO_URL/releases" })
            }
        } catch (e: IOException) {
            UpdateResult.Failed("No connection. Check the internet and try again.")
        } catch (e: kotlinx.serialization.SerializationException) {
            UpdateResult.Failed("GitHub sent something unexpected. Try again later.")
        }
    }
}
