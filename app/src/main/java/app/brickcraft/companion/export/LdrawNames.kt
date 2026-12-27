package app.brickcraft.companion.export

import android.content.Context
import app.brickcraft.companion.data.ldrawCodeOf

/** One part as BrickCraft knows it. [name] and [color]: null when they are those of the part it was made from. */
data class LdrawPart(val file: String, val name: String? = null, val color: Int? = null)

/**
 * Finds the parts BrickCraft can show for a number of BrickLink (what a scan gives) or Rebrickable (what a set gives).
 * [files]: what LDraw has. [names]: LDraw's name for other numbers, "a+b" for a part LDraw only has in pieces. `tools/ldraw_names.py` makes both.
 */
class LdrawNames(private val names: Map<String, String>, private val files: Set<String> = emptySet()) {
    /** [num] in small letters. A number nothing is known about stays as it is. */
    fun partsFor(num: String, name: String): List<LdrawPart> {
        known(num)?.let { return pieces(it, name) }
        if (!NUMBER.containsMatchIn(num)) return listOf(LdrawPart(num)) // somebody's own part
        // BrickLink ends the name of a part made of several with their numbers: "Wheel … with Black Tire … (2994 / 6578)".
        BRACKETS.find(name)?.let { b ->
            val each = b.groupValues[1].split('/').map { known(it.trim().lowercase()) }
            if (each.size > 1 && null !in each) return pieces(each.joinToString("+"), name)
        }
        return listOf(LdrawPart(plain(num) ?: num))
    }

    private fun known(num: String): String? = if (num in files) num else names[num]

    private fun pieces(found: String, name: String): List<LdrawPart> {
        val l = found.split('+').distinct()
        if (l.size == 1) return listOf(LdrawPart(l[0]))
        // The first has the part's own colour; BrickLink names the other's: "with Black Tire". BrickCraft fills in empty names.
        val second = name.split(WITH).drop(1).firstNotNullOfOrNull(::colorAtStart) ?: if (TYRE.containsMatchIn(name)) ldrawCodeOf("Black") else null
        return l.mapIndexed { i, f -> LdrawPart(f, "", if (i == 0) null else second) }
    }

    private fun colorAtStart(s: String): Int? { val w = s.split(' '); return (minOf(4, w.size) downTo 1).firstNotNullOfOrNull { ldrawCodeOf(w.take(it).joinToString(" ")) } }

    /** The part without its print, or in another mould: better than an empty place. */
    private fun plain(num: String): String? {
        var n = num
        for (end in ENDS) {
            val short = n.replace(end, "")
            if (short.none { it.isDigit() }) continue
            n = short
            (listOf("") + MOULDS).firstNotNullOfOrNull { known(n + it) }?.takeIf { '+' !in it }?.let { return it }
        }
        return null
    }

    companion object {
        private val NUMBER = Regex("^[a-z]{0,3}\\d+[a-z0-9]*$")
        private val BRACKETS = Regex("\\(([0-9A-Za-z]+(?: */ *[0-9A-Za-z]+)+)\\)\\s*$")
        private val WITH = Regex("\\bwith ", RegexOption.IGNORE_CASE)
        private val TYRE = Regex("\\bt[iy]re\\b", RegexOption.IGNORE_CASE)
        /** Taken off one after the other: the print, which assembly it is, the mould. */
        private val ENDS = listOf(Regex("(?<=\\d[a-z]?|\\dc\\d\\d)(?:pb|pr|ps|px|pat|p)\\d+[a-z0-9]*$"), Regex("c\\d+[a-z]?$"), Regex("(?<=\\d)[a-z]$"))
        private val MOULDS = listOf("b", "a", "c", "d")

        fun load(context: Context): LdrawNames {
            fun <T> lines(file: String, use: (Sequence<String>) -> T) = context.assets.open(file).bufferedReader().useLines(use)
            return LdrawNames(
                lines("ldraw-names.txt") { l -> l.filter { ' ' in it }.associate { it.substringBefore(' ') to it.substringAfter(' ') } },
                lines("ldraw-parts.txt") { l -> l.filterTo(HashSet()) { it.isNotEmpty() } },
            )
        }
    }
}
