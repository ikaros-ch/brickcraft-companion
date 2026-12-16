package app.brickcraft.companion.export

import app.brickcraft.companion.net.PartLine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The `*.bcpack.json` file shared with the PC BrickCraft. Spec: docs/exchange-format.md */
@Serializable data class XPart(val part: String, val name: String? = null, val color: String? = null, val qty: Int? = null)
@Serializable data class XPalette(val name: String, val parts: List<XPart> = emptyList())
@Serializable data class XCustom(val file: String, val name: String = "", val dat: String = "", val icon: String? = null)
@Serializable data class XPack(
    val format: String = "brickcraft-exchange",
    val version: Int = 1,
    val palettes: List<XPalette> = emptyList(),
    val customParts: List<XCustom> = emptyList(),
)

object Exchange {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    /** Part number to the LDraw file name the PC uses. */
    fun toFile(partNum: String) = if (partNum.endsWith(".dat", true)) partNum else "$partNum.dat"
    fun fromFile(file: String) = file.removeSuffix(".dat").removeSuffix(".DAT")

    fun encode(palettes: List<Pair<String, List<PartLine>>>): String = json.encodeToString(
        XPack.serializer(),
        XPack(palettes = palettes.map { (name, lines) ->
            XPalette(name, lines.map { XPart(toFile(it.partNum), it.name, it.colorName.ifBlank { null }, it.quantity) })
        }),
    )

    /** @throws IllegalArgumentException when the text is not an exchange file. */
    fun decode(text: String): XPack {
        val pack = try { json.decodeFromString(XPack.serializer(), text) } catch (e: Exception) { throw IllegalArgumentException("Not a Brickcraft file", e) }
        require(pack.format == "brickcraft-exchange") { "Not a Brickcraft file" }
        return pack
    }
}
