package app.brickcraft.companion.data

import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Where an added part goes. A part can go to several places at once. */
sealed interface Dest {
    data object Collection : Dest
    data class Palette(val id: Long) : Dest
    data class NewPalette(val name: String) : Dest
}

/** The set parts are being added from; the collection can group them under it. */
data class SetRef(val setNum: String, val name: String, val imageUrl: String?)

/** One group of the collection grouped by set. [set] is null for parts added one by one ("Loose parts"). */
data class SetGroup(val set: SetRef?, val parts: List<PartLine>)

class CollectionRepository(private val dao: CollectionDao, private val now: () -> Long = System::currentTimeMillis) {
    // --- the user's collection ---
    /** One line per part + colour (pieces from every set added together); [PartLine.setNum] is null. */
    fun collection(): Flow<List<PartLine>> = dao.collection().map { rows ->
        rows.map { PartLine(it.partNum, it.name, it.colorName, it.quantity, it.imageUrl) }
    }

    /** The collection under the sets the parts were added from, newest set first, loose parts last. */
    fun collectionBySet(): Flow<List<SetGroup>> = combine(dao.collectionRows(), dao.ownedSets()) { rows, sets ->
        val bySet = rows.groupBy { it.setNum }
        val lines = { num: String -> bySet[num].orEmpty().map { PartLine(it.partNum, it.name, it.colorName, it.quantity, it.imageUrl, it.setNum) } }
        val known = sets.filter { it.setNum in bySet }.map { SetGroup(SetRef(it.setNum, it.name, it.imageUrl), lines(it.setNum)) }
        // a set row without a header (should not happen) still shows, under its number
        val orphans = bySet.keys.filter { it.isNotEmpty() && sets.none { s -> s.setNum == it } }.map { SetGroup(SetRef(it, it, null), lines(it)) }
        val loose = lines("").takeIf { it.isNotEmpty() }?.let { listOf(SetGroup(null, it)) }.orEmpty()
        known + orphans + loose
    }

    /** Adds the part; the same part in the same colour (from the same set) adds up. */
    suspend fun addToCollection(line: PartLine, from: SetRef? = null) {
        from?.let { dao.insertSet(OwnedSetEntity(it.setNum, it.name, it.imageUrl, now())) }
        dao.addOrMerge(CollectionPartEntity(line.partNum, line.colorName, line.name, line.quantity, line.imageUrl, from?.setNum ?: ""))
    }

    /** One more or fewer piece of [line] (of its set, or of the part + colour as a whole when [PartLine.setNum] is null). */
    suspend fun changeQuantity(line: PartLine, delta: Int) = dao.changeQuantity(line.partNum, line.colorName, line.setNum, delta)

    suspend fun removeFromCollection(lines: Collection<PartLine>) = lines.forEach { dao.remove(it.partNum, it.colorName, it.setNum) }

    suspend fun recolorInCollection(lines: Collection<PartLine>, color: String) =
        lines.forEach { dao.recolor(it.partNum, it.colorName, it.setNum, color.trim()) }

    // --- palettes (a palette is a set of parts without quantities) ---
    fun palettes(): Flow<List<PaletteSummary>> = dao.palettes()

    fun paletteParts(id: Long): Flow<List<PartLine>> = dao.paletteParts(id).map { rows ->
        rows.map { PartLine(it.partNum, it.name, it.colorName, 1, it.imageUrl) }
    }

    suspend fun createPalette(name: String): Long = dao.getOrCreatePalette(name.trim())
    suspend fun deletePalette(id: Long) = dao.deletePalette(id)
    suspend fun addToPalette(id: Long, line: PartLine) =
        dao.insertPalettePart(PalettePartEntity(id, line.partNum, line.colorName, line.name, line.imageUrl))
    suspend fun removeFromPalette(id: Long, lines: Collection<PartLine>) = lines.forEach { dao.deletePalettePart(id, it.partNum, it.colorName) }
    suspend fun recolorInPalette(id: Long, lines: Collection<PartLine>, color: String) =
        lines.forEach { dao.recolorPalettePart(id, it.partNum, it.colorName, color.trim()) }

    /** Creates or empties the palette called [name] and fills it with [lines] (used when importing from the PC). */
    suspend fun replacePalette(name: String, lines: List<PartLine>) =
        dao.replacePalette(name.trim(), lines.map { PalettePartEntity(0, it.partNum, it.colorName, it.name, it.imageUrl) })

    /** Adds [line] to every destination; in the collection it is filed under [from] when given. */
    suspend fun add(dests: Collection<Dest>, line: PartLine, from: SetRef? = null) = dests.forEach { d ->
        when (d) {
            Dest.Collection -> addToCollection(line, from)
            is Dest.Palette -> addToPalette(d.id, line)
            is Dest.NewPalette -> addToPalette(createPalette(d.name), line)
        }
    }

    /** Adds all [lines] to every destination, or none of them when it cannot finish. */
    suspend fun addAll(dests: Collection<Dest>, lines: List<PartLine>, from: SetRef? = null) = dao.addAll(
        if (Dest.Collection in dests) lines.map { CollectionPartEntity(it.partNum, it.colorName, it.name, it.quantity, it.imageUrl, from?.setNum ?: "") } else emptyList(),
        from?.let { OwnedSetEntity(it.setNum, it.name, it.imageUrl, now()) },
        dests.filterIsInstance<Dest.Palette>().map { it.id }, dests.filterIsInstance<Dest.NewPalette>().map { it.name.trim() },
        lines.map { PalettePartEntity(0, it.partNum, it.colorName, it.name, it.imageUrl) },
    )

    // --- custom parts from the PC ---
    fun customParts(): Flow<List<CustomPartEntity>> = dao.customParts()
    suspend fun saveCustom(c: CustomPartEntity) = dao.upsertCustom(c)

    /** Fills in the picture (and name, when it was only the number) of parts that came without one. */
    suspend fun fillImage(partNum: String, url: String, name: String) {
        dao.fillCollectionImage(partNum, url, name)
        dao.fillPaletteImage(partNum, url, name)
    }
}
