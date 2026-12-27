package app.brickcraft.companion.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExchangeTest {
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
