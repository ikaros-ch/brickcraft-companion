package app.brickcraft.companion.export

import app.brickcraft.companion.net.PartLine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExporterTest {
    private val falcon = ModelWithParts(
        "Falcon", "75192-1",
        listOf(PartLine("3001", "Brick 2 x 4", "Red", 4, null), PartLine("fig-0001", "Han \"Solo\", pilot", "Minifig", 1, null)),
    )
    private val plain = ModelWithParts("Truck", null, emptyList())

    @Test fun json_roundtrips_fields() {
        val root = Json.parseToJsonElement(Exporter.json(listOf(falcon, plain))).jsonObject
        assertEquals(1, root["version"]!!.jsonPrimitive.int)
        val m = root["models"]!!.jsonArray
        assertEquals(2, m.size)
        val first = m[0].jsonObject
        assertEquals("Falcon", first["name"]!!.jsonPrimitive.content)
        assertEquals("75192-1", first["setNum"]!!.jsonPrimitive.content)
        val p = first["parts"]!!.jsonArray[0].jsonObject
        assertEquals("3001", p["partNum"]!!.jsonPrimitive.content)
        assertEquals("Brick 2 x 4", p["name"]!!.jsonPrimitive.content)
        assertEquals("Red", p["color"]!!.jsonPrimitive.content)
        assertEquals(4, p["quantity"]!!.jsonPrimitive.int)
        assertEquals(0, m[1].jsonObject["parts"]!!.jsonArray.size)
    }

    @Test fun csv_has_header_and_one_row_per_part_with_quoting() {
        val lines = Exporter.csv(falcon).trim().lines()
        assertEquals("Part,Name,Color,Quantity", lines[0])
        assertEquals("3001,Brick 2 x 4,Red,4", lines[1])
        assertEquals("fig-0001,\"Han \"\"Solo\"\", pilot\",Minifig,1", lines[2])
        assertEquals(3, lines.size)
    }

    @Test fun wantedList_xml_has_ITEMID_and_MINQTY_and_escapes() {
        val xml = Exporter.wantedListXml(falcon)
        assertTrue(xml.contains("<ITEMTYPE>P</ITEMTYPE><ITEMID>3001</ITEMID>"))
        assertTrue(xml.contains("<MINQTY>4</MINQTY>"))
        assertTrue(xml.contains("<ITEMTYPE>M</ITEMTYPE><ITEMID>fig-0001</ITEMID>"))
        assertTrue(xml.startsWith("<INVENTORY>") && xml.trim().endsWith("</INVENTORY>"))
        assertTrue(xml.contains("<REMARKS>Red</REMARKS>"))
    }
}
