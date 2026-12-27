package app.brickcraft.companion.data

import app.brickcraft.companion.net.PartLine

/** How the collection is shown: every part, under the sets they came from, or by category. */
enum class CollectionView { All, Sets, Categories }

/** The order of the parts, everywhere in the collection. */
enum class PartSort(val label: String) {
    Number("Part number"), Name("Name"), Colour("Colour"), Category("Category"), Most("Most pieces"), Fewest("Fewest pieces");

    fun apply(parts: List<PartLine>): List<PartLine> {
        val number = parts.associate { it.partNum to naturalKey(it.partNum) }
        val byNumber = compareBy<PartLine>({ number[it.partNum] }, { it.colorName })
        fun names() = parts.associate { it.name to naturalKey(it.name) }.let { keys -> compareBy<PartLine> { keys[it.name] } }
        return when (this) {
            Number -> parts.sortedWith(byNumber)
            Name -> parts.sortedWith(names().then(byNumber))
            Colour -> parts.sortedWith(compareBy<PartLine>({ it.colorName.isBlank() }, { it.colorName.lowercase() }).then(byNumber))
            Category -> parts.sortedWith(compareBy<PartLine> { place[categoryOf(it)] }.then(names()).then(byNumber))
            Most -> parts.sortedWith(compareByDescending<PartLine> { it.quantity }.then(byNumber))
            Fewest -> parts.sortedWith(compareBy<PartLine> { it.quantity }.then(byNumber))
        }
    }
}

private val place = CATEGORIES.withIndex().associate { (i, name) -> name to i }
private val digits = Regex("\\d+")

/** Text to sort by so that numbers count as numbers ("2 x 4" before "2 x 10"): each number starts with its length. */
private fun naturalKey(text: String): String = digits.replace(text.lowercase()) { m ->
    val n = m.value.trimStart('0').ifEmpty { "0" }
    "0" + Char(n.length) + n
}
