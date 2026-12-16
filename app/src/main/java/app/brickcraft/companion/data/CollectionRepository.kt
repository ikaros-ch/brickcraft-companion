package app.brickcraft.companion.data

import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Where an added part goes. A part can go to several places at once. */
sealed interface Dest {
    data object Collection : Dest
    data class Palette(val id: Long) : Dest
    data class NewPalette(val name: String) : Dest
}

class CollectionRepository(private val dao: CollectionDao) {
    // --- the user's collection ---
    fun collection(): Flow<List<PartLine>> = dao.collection().map { rows ->
        rows.map { PartLine(it.partNum, it.name, it.colorName, it.quantity, it.imageUrl) }
    }

    /** Adds the part; the same part in the same colour adds up. */
    suspend fun addToCollection(line: PartLine) =
        dao.addOrMerge(CollectionPartEntity(line.partNum, line.colorName, line.name, line.quantity, line.imageUrl))

    suspend fun changeQuantity(partNum: String, colorName: String, delta: Int) = dao.changeQuantity(partNum, colorName, delta)
    suspend fun removeFromCollection(partNum: String, colorName: String) = dao.deletePart(partNum, colorName)

    // --- palettes (a palette is a set of parts without quantities) ---
    fun palettes(): Flow<List<PaletteSummary>> = dao.palettes()

    fun paletteParts(id: Long): Flow<List<PartLine>> = dao.paletteParts(id).map { rows ->
        rows.map { PartLine(it.partNum, it.name, it.colorName, 1, it.imageUrl) }
    }

    suspend fun createPalette(name: String): Long = dao.getOrCreatePalette(name.trim())
    suspend fun deletePalette(id: Long) = dao.deletePalette(id)
    suspend fun addToPalette(id: Long, line: PartLine) =
        dao.insertPalettePart(PalettePartEntity(id, line.partNum, line.colorName, line.name, line.imageUrl))
    suspend fun removeFromPalette(id: Long, partNum: String, colorName: String) = dao.deletePalettePart(id, partNum, colorName)

    /** Creates or empties the palette called [name] and fills it with [lines] (used when importing from the PC). */
    suspend fun replacePalette(name: String, lines: List<PartLine>) =
        dao.replacePalette(name.trim(), lines.map { PalettePartEntity(0, it.partNum, it.colorName, it.name, it.imageUrl) })

    /** Adds [line] to every destination. */
    suspend fun add(dests: Collection<Dest>, line: PartLine) = dests.forEach { d ->
        when (d) {
            Dest.Collection -> addToCollection(line)
            is Dest.Palette -> addToPalette(d.id, line)
            is Dest.NewPalette -> addToPalette(createPalette(d.name), line)
        }
    }

    suspend fun addAll(dests: Collection<Dest>, lines: List<PartLine>) {
        // resolve "new palette" once so all lines land in the same palette
        val resolved = dests.map { if (it is Dest.NewPalette) Dest.Palette(createPalette(it.name)) else it }
        lines.forEach { add(resolved, it) }
    }

    // --- custom parts from the PC ---
    fun customParts(): Flow<List<CustomPartEntity>> = dao.customParts()
    suspend fun saveCustom(c: CustomPartEntity) = dao.upsertCustom(c)

    /** Fills in the picture (and name, when it was only the number) of parts that came without one. */
    suspend fun fillImage(partNum: String, url: String, name: String) {
        dao.fillCollectionImage(partNum, url, name)
        dao.fillPaletteImage(partNum, url, name)
    }
}
