package app.brickcraft.companion.data

import app.brickcraft.companion.net.PartLine

/** How the collection is shown: every part, under the sets they came from, or by category. */
enum class CollectionView { All, Sets, Categories }

/** The order of the parts, everywhere in the collection. */
enum class PartSort(val label: String) {
    Number("Part number"), Name("Name"), Colour("Colour"), Category("Category"), Most("Most pieces"), Fewest("Fewest pieces");

    fun apply(parts: List<PartLine>): List<PartLine> {
        val byNumber = compareBy<PartLine, String>(natural) { it.partNum }.thenBy { it.colorName }
        return when (this) {
            Number -> parts.sortedWith(byNumber)
            Name -> parts.sortedWith(compareBy<PartLine, String>(natural) { it.name }.then(byNumber))
            Colour -> parts.sortedWith(compareBy<PartLine>({ it.colorName.isBlank() }, { it.colorName.lowercase() }).then(byNumber))
            Category -> {
                val place = parts.map { it.name }.distinct().associateWith { CATEGORIES.indexOf(categoryOf(it)) }
                parts.sortedWith(compareBy<PartLine> { place.getValue(it.name) }.thenBy(natural) { it.name }.then(byNumber))
            }
            Most -> parts.sortedWith(compareByDescending<PartLine> { it.quantity }.then(byNumber))
            Fewest -> parts.sortedWith(compareBy<PartLine> { it.quantity }.then(byNumber))
        }
    }
}

private val pieces = Regex("\\d+|\\D+")

/** Text order in which numbers count as numbers: "Plate 2 x 4" before "Plate 2 x 10", "3001" before "10201". */
val natural: Comparator<String> = Comparator { a, b ->
    val x = pieces.findAll(a.lowercase()).map { it.value }.toList()
    val y = pieces.findAll(b.lowercase()).map { it.value }.toList()
    x.zip(y).firstNotNullOfOrNull { (p, q) ->
        val c = if (p[0].isDigit() && q[0].isDigit()) p.toBigInteger().compareTo(q.toBigInteger()) else p.compareTo(q)
        c.takeIf { it != 0 }
    } ?: x.size.compareTo(y.size)
}
