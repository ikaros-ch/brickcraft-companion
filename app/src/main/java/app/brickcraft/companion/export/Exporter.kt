package app.brickcraft.companion.export

import app.brickcraft.companion.net.PartLine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class ModelWithParts(val name: String, val setNum: String?, val parts: List<PartLine>)

/** Formats are documented in the README ("Export format"). */
object Exporter {
    private val pretty = Json { prettyPrint = true }

    fun json(models: List<ModelWithParts>): String = pretty.encodeToString(
        JsonElement.serializer(),
        JsonObject(
            mapOf(
                "version" to JsonPrimitive(1),
                "models" to JsonArray(models.map { m ->
                    JsonObject(
                        mapOf(
                            "name" to JsonPrimitive(m.name),
                            "setNum" to (m.setNum?.let { JsonPrimitive(it) } ?: JsonNull),
                            "parts" to JsonArray(m.parts.map { p ->
                                JsonObject(
                                    mapOf(
                                        "partNum" to JsonPrimitive(p.partNum),
                                        "name" to JsonPrimitive(p.name),
                                        "color" to JsonPrimitive(p.colorName),
                                        "quantity" to JsonPrimitive(p.quantity),
                                    )
                                )
                            }),
                        )
                    )
                }),
            )
        )
    )

    fun csv(model: ModelWithParts): String =
        (listOf("Part,Name,Color,Quantity") + model.parts.map { listOf(it.partNum, it.name, it.colorName, it.quantity.toString()).joinToString(",") { f -> csvField(f) } })
            .joinToString("\n", postfix = "\n")

    /** BrickLink wanted-list XML. Colours are only noted in REMARKS: BrickLink colour ids are not mapped yet. */
    fun wantedListXml(model: ModelWithParts): String = buildString {
        append("<INVENTORY>\n")
        model.parts.forEach { p ->
            val type = if (p.colorName == "Minifig") "M" else "P"
            append("  <ITEM><ITEMTYPE>$type</ITEMTYPE><ITEMID>${xml(p.partNum)}</ITEMID><MINQTY>${p.quantity}</MINQTY>")
            if (p.colorName.isNotBlank() && type == "P") append("<REMARKS>${xml(p.colorName)}</REMARKS>")
            append("</ITEM>\n")
        }
        append("</INVENTORY>\n")
    }

    private fun csvField(f: String) = if (f.any { it == ',' || it == '"' || it == '\n' }) "\"" + f.replace("\"", "\"\"") + "\"" else f
    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
