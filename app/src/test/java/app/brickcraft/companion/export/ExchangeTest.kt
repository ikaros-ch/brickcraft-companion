package app.brickcraft.companion.export

import app.brickcraft.companion.net.PartLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExchangeTest {
    @Test fun encodes_parts_as_dat_files_and_decodes_what_the_pc_sends() {
        val text = Exchange.encode(listOf("Ikaros's collection" to listOf(PartLine("3001", "Brick 2x4", "Red", 3, null))))
        val back = Exchange.decode(text)
        assertEquals("Ikaros's collection", back.palettes.single().name)
        assertEquals(XPart("3001.dat", "Brick 2x4", "Red", 3), back.palettes.single().parts.single())
    }

    @Test fun pc_file_with_only_the_required_fields_and_extras_is_accepted() {
        val pack = Exchange.decode("""{"format":"brickcraft-exchange","version":1,"future":true,
            "palettes":[{"name":"P","parts":[{"part":"3003.dat"}]}],"customParts":[{"file":"bc-x.dat","dat":"0 x"}]}""")
        assertEquals("3003", Exchange.fromFile(pack.palettes[0].parts[0].part))
        assertEquals("bc-x.dat", pack.customParts.single().file)
    }

    @Test fun other_json_is_rejected() {
        assertThrows(IllegalArgumentException::class.java) { Exchange.decode("""{"format":"nope"}""") }
        assertThrows(IllegalArgumentException::class.java) { Exchange.decode("not json") }
    }
}
