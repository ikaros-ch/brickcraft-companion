package app.brickcraft.companion.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class PartInfo(val partNum: String, val name: String, val imageUrl: String?)
data class SetInfo(val setNum: String, val name: String, val year: Int, val imageUrl: String?)
/** A colour a part is made in: [rgb] as 0xRRGGBB (null if unknown) and the number of sets that have it. */
data class PartColor(val name: String, val rgb: Int?, val sets: Int)

/** Rebrickable's stand-ins ("[Unknown]" -1, "[No Color/Any Color]" 9999): never a colour to suggest. */
fun isPlaceholderColor(id: Int) = id < 0 || id == 9999

/** "C91A09" to 0xC91A09, or null. */
fun parseRgb(hex: String?): Int? = hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toIntOrNull(16)
/**
 * A part in a colour, with a count. In the collection [setNum] says which set the pieces came from:
 * null for the plain view (all sets added together), "" for loose pieces, or a set number.
 */
data class PartLine(val partNum: String, val name: String, val colorName: String, val quantity: Int, val imageUrl: String?, val setNum: String? = null)

class MissingKeyException(message: String = "Search needs the parts database or a free Rebrickable key. Open More > Settings to set one up.") : Exception(message)

/** Rebrickable set numbers carry a version suffix; users type "75192" and mean "75192-1". */
fun normalizeSetNum(raw: String): String = raw.trim().let { if ('-' in it) it else "$it-1" }

@Serializable private data class PartDto(
    @SerialName("part_num") val partNum: String,
    val name: String = "",
    @SerialName("part_img_url") val imageUrl: String? = null,
)
@Serializable private data class SetDto(
    @SerialName("set_num") val setNum: String,
    val name: String = "",
    val year: Int = 0,
    @SerialName("set_img_url") val imageUrl: String? = null,
)
@Serializable private data class ColorDto(val name: String = "")
@Serializable private data class LineDto(
    val part: PartDto,
    val color: ColorDto = ColorDto(),
    val quantity: Int = 1,
    @SerialName("is_spare") val isSpare: Boolean = false,
)
@Serializable private data class PageDto(val next: String? = null, val results: List<LineDto> = emptyList())
@Serializable private data class FullColorDto(val id: Int, val name: String = "", val rgb: String? = null)
@Serializable private data class ColorPageDto(val next: String? = null, val results: List<FullColorDto> = emptyList())
@Serializable private data class PartColorDto(@SerialName("color_id") val id: Int, @SerialName("color_name") val name: String = "", @SerialName("num_sets") val sets: Int = 0)
@Serializable private data class PartColorPageDto(val next: String? = null, val results: List<PartColorDto> = emptyList())

class RebrickableClient(
    private val keyProvider: () -> String,
    private val baseUrl: String = "https://rebrickable.com/api/v3/lego",
    private val http: OkHttpClient = OkHttpClient(),
) : LegoSource {
    constructor(key: String, baseUrl: String = "https://rebrickable.com/api/v3/lego", http: OkHttpClient = OkHttpClient()) : this({ key }, baseUrl, http)

    private val json = Json { ignoreUnknownKeys = true }

    private fun url(vararg segments: String): HttpUrl =
        baseUrl.toHttpUrl().newBuilder().apply { segments.forEach { addPathSegment(it) }; addPathSegment("") }.build()

    /** Body of a successful GET, or null on 404. */
    private suspend fun get(url: HttpUrl): String? {
        val key = keyProvider().trim()
        if (key.isBlank()) throw MissingKeyException()
        return withContext(Dispatchers.IO) {
            val request = Request.Builder().url(url).header("Authorization", "key $key").build()
            try {
                http.newCall(request).execute().use { r ->
                    when {
                        r.code == 404 -> null
                        r.code == 401 || r.code == 403 -> throw MissingKeyException("Rebrickable rejected your key. Check it under More > Settings.")
                        !r.isSuccessful -> throw NoConnectionException()
                        else -> r.body!!.string()
                    }
                }
            } catch (e: IOException) {
                throw NoConnectionException(e)
            }
        }
    }

    override suspend fun part(partNum: String): PartInfo? =
        get(url("parts", partNum.trim()))?.let { json.decodeFromString<PartDto>(it) }
            ?.let { PartInfo(it.partNum, it.name, it.imageUrl) }

    override suspend fun set(setNum: String): SetInfo? =
        get(url("sets", normalizeSetNum(setNum)))?.let { json.decodeFromString<SetDto>(it) }
            ?.let { SetInfo(it.setNum, it.name, it.year, it.imageUrl) }

    /** Colour id to RGB, fetched once (the part colours endpoint has no RGB). */
    @Volatile private var rgbById: Map<Int, Int>? = null

    private suspend fun rgbs(): Map<Int, Int> = rgbById ?: run {
        val all = HashMap<Int, Int>()
        var next: HttpUrl? = url("colors").newBuilder().addQueryParameter("page_size", "1000").build()
        while (next != null) {
            val page = json.decodeFromString<ColorPageDto>(get(next) ?: break)
            page.results.forEach { c -> parseRgb(c.rgb)?.let { all[c.id] = it } }
            next = page.next?.toHttpUrl()
        }
        all.also { rgbById = it }
    }

    override suspend fun partColors(partNum: String): List<PartColor> {
        val found = mutableListOf<PartColorDto>()
        var next: HttpUrl? = url("parts", partNum.trim(), "colors").newBuilder().addQueryParameter("page_size", "1000").build()
        while (next != null) {
            val page = json.decodeFromString<PartColorPageDto>(get(next) ?: break)
            found += page.results
            next = page.next?.toHttpUrl()
        }
        val kept = found.filterNot { isPlaceholderColor(it.id) }
        if (kept.isEmpty()) return emptyList()
        val rgb = rgbs()
        return kept.sortedWith(compareByDescending<PartColorDto> { it.sets }.thenBy { it.name }).map { PartColor(it.name, rgb[it.id], it.sets) }
    }

    override suspend fun setParts(setNum: String): List<PartLine> {
        val lines = mutableListOf<PartLine>()
        var next: HttpUrl? = url("sets", normalizeSetNum(setNum), "parts").newBuilder().addQueryParameter("page_size", "1000").build()
        while (next != null) {
            val page = json.decodeFromString<PageDto>(get(next) ?: break)
            page.results.filterNot { it.isSpare }.mapTo(lines) {
                PartLine(it.part.partNum, it.part.name, it.color.name, it.quantity, it.part.imageUrl)
            }
            next = page.next?.toHttpUrl()
        }
        return lines
    }
}
