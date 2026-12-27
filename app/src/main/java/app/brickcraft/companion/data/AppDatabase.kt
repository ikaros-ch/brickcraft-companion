package app.brickcraft.companion.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One row per part + colour + the set it was added from ([setNum] is "" for parts added one by one).
 * The plain collection view adds the rows of a part + colour together.
 */
@Entity(tableName = "collection_part", primaryKeys = ["partNum", "colorName", "setNum"])
data class CollectionPartEntity(
    val partNum: String,
    val colorName: String,
    val name: String,
    val quantity: Int,
    val imageUrl: String?,
    @ColumnInfo(defaultValue = "") val setNum: String = "",
)

/** A set the user added parts from: the header of its group in the collection. */
@Entity(tableName = "owned_set")
data class OwnedSetEntity(@PrimaryKey val setNum: String, val name: String, val imageUrl: String?, val addedAt: Long)

@Entity(tableName = "palette")
data class PaletteEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
    tableName = "palette_part",
    primaryKeys = ["paletteId", "partNum", "colorName"],
    foreignKeys = [ForeignKey(PaletteEntity::class, ["id"], ["paletteId"], onDelete = ForeignKey.CASCADE)],
)
data class PalettePartEntity(
    val paletteId: Long,
    val partNum: String,
    val colorName: String,
    val name: String,
    val imageUrl: String?,
)

/** A custom piece sent from the PC. [file] is the LDraw file name; [icon] a local PNG path, if any. */
@Entity(tableName = "custom_part")
data class CustomPartEntity(@PrimaryKey val file: String, val name: String, val dat: String, val icon: String?)

data class PaletteSummary(val id: Long, val name: String, val partCount: Int)

@Dao
abstract class CollectionDao {
    // --- collection ---
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertPart(part: CollectionPartEntity)

    @Query("SELECT * FROM collection_part WHERE partNum = :partNum AND colorName = :colorName AND setNum = :setNum")
    abstract suspend fun getPart(partNum: String, colorName: String, setNum: String): CollectionPartEntity?

    /** Every row of a part + colour (loose and from sets), loose first, then the biggest. */
    @Query("SELECT * FROM collection_part WHERE partNum = :partNum AND colorName = :colorName ORDER BY setNum != '', quantity DESC")
    abstract suspend fun partRows(partNum: String, colorName: String): List<CollectionPartEntity>

    @Query("DELETE FROM collection_part WHERE partNum = :partNum AND colorName = :colorName AND setNum = :setNum")
    abstract suspend fun deletePart(partNum: String, colorName: String, setNum: String)

    @Query("DELETE FROM collection_part WHERE partNum = :partNum AND colorName = :colorName")
    abstract suspend fun deletePartAllSets(partNum: String, colorName: String)

    /** The plain view: one row per part + colour, quantities of all sets added together. */
    @Query(
        "SELECT partNum, colorName, MAX(name) AS name, SUM(quantity) AS quantity, MAX(imageUrl) AS imageUrl, '' AS setNum " +
            "FROM collection_part GROUP BY partNum, colorName ORDER BY partNum, colorName"
    )
    abstract fun collection(): Flow<List<CollectionPartEntity>>

    /** Every row, for the view grouped by set. */
    @Query("SELECT * FROM collection_part ORDER BY setNum, partNum, colorName")
    abstract fun collectionRows(): Flow<List<CollectionPartEntity>>

    @Query("SELECT * FROM owned_set ORDER BY addedAt DESC")
    abstract fun ownedSets(): Flow<List<OwnedSetEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertSet(set: OwnedSetEntity)

    /** Sets whose parts were all removed lose their header too. */
    @Query("DELETE FROM owned_set WHERE setNum NOT IN (SELECT DISTINCT setNum FROM collection_part)")
    abstract suspend fun dropEmptySets()

    @Transaction
    open suspend fun addOrMerge(part: CollectionPartEntity) {
        val old = getPart(part.partNum, part.colorName, part.setNum)
        upsertPart(if (old == null) part else part.copy(quantity = old.quantity + part.quantity, imageUrl = part.imageUrl ?: old.imageUrl))
    }

    /** Everything or nothing: parts for the collection (with the [set] they came from) and for palettes, new ones included. */
    @Transaction
    open suspend fun addAll(collection: List<CollectionPartEntity>, set: OwnedSetEntity?, palettes: List<Long>, newPalettes: List<String>, parts: List<PalettePartEntity>) {
        if (set != null && collection.isNotEmpty()) insertSet(set)
        collection.forEach { addOrMerge(it) }
        (palettes + newPalettes.map { getOrCreatePalette(it) }).forEach { id -> parts.forEach { insertPalettePart(it.copy(paletteId = id)) } }
    }

    /**
     * Changes the count of one row ([setNum] given) or of the part + colour as a whole ([setNum] null):
     * more pieces become loose pieces; fewer are taken from the loose pieces first, then from the sets.
     */
    @Transaction
    open suspend fun changeQuantity(partNum: String, colorName: String, setNum: String?, delta: Int) {
        val rows = if (setNum != null) listOfNotNull(getPart(partNum, colorName, setNum)) else partRows(partNum, colorName)
        val first = rows.firstOrNull() ?: return
        if (delta > 0) {
            addOrMerge(first.copy(quantity = delta, setNum = setNum ?: ""))
            return
        }
        var take = -delta
        for (row in rows) {
            if (take == 0) break
            val q = row.quantity - take
            take = maxOf(0, -q)
            if (q <= 0) deletePart(row.partNum, row.colorName, row.setNum) else upsertPart(row.copy(quantity = q))
        }
        dropEmptySets()
    }

    /** Removes one row ([setNum] given) or every row of the part + colour. */
    @Transaction
    open suspend fun remove(partNum: String, colorName: String, setNum: String?) {
        if (setNum == null) deletePartAllSets(partNum, colorName) else deletePart(partNum, colorName, setNum)
        dropEmptySets()
    }

    /** Moves one row (or every row of the part + colour) to [color], adding up with what is already there. */
    @Transaction
    open suspend fun recolor(partNum: String, colorName: String, setNum: String?, color: String) {
        if (color == colorName) return
        val rows = if (setNum != null) listOfNotNull(getPart(partNum, colorName, setNum)) else partRows(partNum, colorName)
        for (row in rows) {
            deletePart(row.partNum, row.colorName, row.setNum)
            addOrMerge(row.copy(colorName = color))
        }
    }

    // --- palettes ---
    @Insert abstract suspend fun insertPalette(p: PaletteEntity): Long

    @Query("SELECT id FROM palette WHERE name = :name COLLATE NOCASE LIMIT 1") abstract suspend fun paletteIdByName(name: String): Long?

    @Query("DELETE FROM palette WHERE id = :id") abstract suspend fun deletePalette(id: Long)

    @Query("DELETE FROM palette_part WHERE paletteId = :id") abstract suspend fun clearPalette(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertPalettePart(p: PalettePartEntity)

    @Query("DELETE FROM palette_part WHERE paletteId = :id AND partNum = :partNum AND colorName = :colorName")
    abstract suspend fun deletePalettePart(id: Long, partNum: String, colorName: String)

    @Query("SELECT * FROM palette_part WHERE paletteId = :id AND partNum = :partNum AND colorName = :colorName")
    abstract suspend fun getPalettePart(id: Long, partNum: String, colorName: String): PalettePartEntity?

    /** Changes the colour of a palette part (a part already there in that colour just stays). */
    @Transaction
    open suspend fun recolorPalettePart(id: Long, partNum: String, colorName: String, color: String) {
        if (color == colorName) return
        val row = getPalettePart(id, partNum, colorName) ?: return
        deletePalettePart(id, partNum, colorName)
        insertPalettePart(row.copy(colorName = color))
    }

    @Query(
        "SELECT p.id AS id, p.name AS name, COUNT(x.partNum) AS partCount " +
            "FROM palette p LEFT JOIN palette_part x ON x.paletteId = p.id GROUP BY p.id ORDER BY p.name COLLATE NOCASE"
    )
    abstract fun palettes(): Flow<List<PaletteSummary>>

    @Query("SELECT * FROM palette_part WHERE paletteId = :id ORDER BY partNum, colorName")
    abstract fun paletteParts(id: Long): Flow<List<PalettePartEntity>>

    @Transaction
    open suspend fun getOrCreatePalette(name: String): Long = paletteIdByName(name) ?: insertPalette(PaletteEntity(name = name))

    @Transaction
    open suspend fun replacePalette(name: String, parts: List<PalettePartEntity>): Long {
        val id = getOrCreatePalette(name)
        clearPalette(id)
        parts.forEach { insertPalettePart(it.copy(paletteId = id)) }
        return id
    }

    // --- custom parts, pictures ---
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertCustom(c: CustomPartEntity)

    @Query("SELECT * FROM custom_part ORDER BY name") abstract fun customParts(): Flow<List<CustomPartEntity>>

    @Query("UPDATE collection_part SET imageUrl = :url, name = CASE WHEN name = partNum THEN :name ELSE name END WHERE partNum = :partNum AND imageUrl IS NULL")
    abstract suspend fun fillCollectionImage(partNum: String, url: String, name: String)

    @Query("UPDATE palette_part SET imageUrl = :url, name = CASE WHEN name = partNum THEN :name ELSE name END WHERE partNum = :partNum AND imageUrl IS NULL")
    abstract suspend fun fillPaletteImage(partNum: String, url: String, name: String)
}

/** v1 had "models" with parts; they become one flat collection (quantities add up). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS collection_part (partNum TEXT NOT NULL, colorName TEXT NOT NULL, name TEXT NOT NULL, quantity INTEGER NOT NULL, imageUrl TEXT, PRIMARY KEY(partNum, colorName))")
        db.execSQL("INSERT INTO collection_part SELECT partNum, colorName, MAX(name), SUM(quantity), MAX(imageUrl) FROM model_part GROUP BY partNum, colorName")
        db.execSQL("DROP TABLE model_part")
        db.execSQL("DROP TABLE model")
        db.execSQL("CREATE TABLE IF NOT EXISTS palette (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS palette_part (paletteId INTEGER NOT NULL, partNum TEXT NOT NULL, colorName TEXT NOT NULL, name TEXT NOT NULL, imageUrl TEXT, PRIMARY KEY(paletteId, partNum, colorName), FOREIGN KEY(paletteId) REFERENCES palette(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE TABLE IF NOT EXISTS custom_part (file TEXT NOT NULL, name TEXT NOT NULL, dat TEXT NOT NULL, icon TEXT, PRIMARY KEY(file))")
    }
}

/** v3 remembers which set a part was added from; everything already in the collection becomes loose parts. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE collection_part_new (partNum TEXT NOT NULL, colorName TEXT NOT NULL, name TEXT NOT NULL, quantity INTEGER NOT NULL, imageUrl TEXT, setNum TEXT NOT NULL DEFAULT '', PRIMARY KEY(partNum, colorName, setNum))")
        db.execSQL("INSERT INTO collection_part_new (partNum, colorName, name, quantity, imageUrl, setNum) SELECT partNum, colorName, name, quantity, imageUrl, '' FROM collection_part")
        db.execSQL("DROP TABLE collection_part")
        db.execSQL("ALTER TABLE collection_part_new RENAME TO collection_part")
        db.execSQL("CREATE TABLE IF NOT EXISTS owned_set (setNum TEXT NOT NULL, name TEXT NOT NULL, imageUrl TEXT, addedAt INTEGER NOT NULL, PRIMARY KEY(setNum))")
    }
}

@Database(
    entities = [CollectionPartEntity::class, OwnedSetEntity::class, PaletteEntity::class, PalettePartEntity::class, CustomPartEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): CollectionDao
}
