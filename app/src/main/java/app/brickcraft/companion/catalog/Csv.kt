package app.brickcraft.companion.catalog

import java.io.BufferedReader
import java.io.Reader

/**
 * Streams the rows of a CSV file (RFC 4180: quoted fields may hold commas, newlines and "" for a quote).
 * Rebrickable's names need this: `"Sticker Sheet for Sets 618-1, 628-2"`. Blank lines are skipped.
 */
fun forEachCsvRow(input: Reader, block: (List<String>) -> Unit) {
    val r = input as? BufferedReader ?: BufferedReader(input, 1 shl 16)
    var row = ArrayList<String>(8)
    val field = StringBuilder()
    var quoted = false
    var started = false // the row has content (so a lone "\n" is a blank line, not a row with one empty field)
    var c = r.read()
    while (c != -1) {
        val ch = c.toChar()
        if (quoted) {
            if (ch == '"') {
                val next = r.read()
                if (next == '"'.code) field.append('"') else { quoted = false; c = next; continue }
            } else field.append(ch)
        } else when (ch) {
            '"' -> { quoted = true; started = true }
            ',' -> { row.add(field.toString()); field.setLength(0); started = true }
            '\r' -> {}
            '\n' -> {
                if (started) { row.add(field.toString()); block(row); row = ArrayList(8) }
                field.setLength(0); started = false
            }
            else -> { field.append(ch); started = true }
        }
        c = r.read()
    }
    if (started) { row.add(field.toString()); block(row) }
}

/** Column positions from a header row, so the import survives Rebrickable reordering or adding columns. */
class CsvHeader(header: List<String>) {
    private val index = header.withIndex().associate { (i, name) -> name.trim().removePrefix("\uFEFF") to i }
    fun col(name: String): Int = index[name] ?: throw IllegalStateException("Column \"$name\" missing from the download")
}
