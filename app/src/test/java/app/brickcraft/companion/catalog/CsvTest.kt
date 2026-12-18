package app.brickcraft.companion.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvTest {
    private fun rows(text: String) = mutableListOf<List<String>>().also { out -> forEachCsvRow(text.reader()) { out += it } }

    @Test fun plain_rows() = assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), rows("a,b\n1,2\n"))

    @Test fun quoted_field_keeps_commas() =
        assertEquals(listOf("003383", "Sticker Sheet for Sets 618-1, 628-2", "58"), rows("003383,\"Sticker Sheet for Sets 618-1, 628-2\",58\n")[0])

    @Test fun doubled_quotes_and_newline_inside_quotes() =
        assertEquals(listOf("x", "Brick \"2x4\"\nline", "y"), rows("x,\"Brick \"\"2x4\"\"\nline\",y")[0])

    @Test fun empty_trailing_field_and_crlf() =
        assertEquals(listOf(listOf("1", "48379c04", ""), listOf("2", "", "")), rows("1,48379c04,\r\n2,,\r\n"))

    @Test fun blank_lines_are_skipped_and_no_final_newline() =
        assertEquals(listOf(listOf("a"), listOf("b")), rows("a\n\n\nb"))

    @Test fun header_finds_columns_and_strips_bom() {
        val h = CsvHeader(listOf("\uFEFFid", "name"))
        assertEquals(0, h.col("id")); assertEquals(1, h.col("name"))
    }
}
