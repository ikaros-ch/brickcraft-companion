package app.brickcraft.companion.data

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

/** One row per part + colour the user owns. */
@Entity(tableName = "collection_part", primaryKeys = ["partNum", "colorName"])
data class CollectionPartEntity(
    val partNum: String,
    val colorName: String,
    val name: String,
    val quantity: Int,
    val imageUrl: String?,
)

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
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertPart(part: CollectionPartEntity)

    @Query("SELECT * FROM collection_part WHERE partNum = :partNum AND colorName = :colorName")
    abstract suspend fun getPart(partNum: String, colorName: String): CollectionPartEntity?

    @Query("DELETE FROM collection_part WHERE partNum = :partNum AND colorName = :colorName")
    abstract suspend fun deletePart(partNum: String, colorName: String)

    @Query("SELECT * FROM collection_part ORDER BY partNum, colorName")
    abstract fun collection(): Flow<List<CollectionPartEntity>>

    @Transaction
    open suspend fun addOrMerge(part: CollectionPartEntity) {
        val old = getPart(part.partNum, part.colorName)
        upsertPart(if (old == null) part else part.copy(quantity = old.quantity + part.quantity, imageUrl = part.imageUrl ?: old.imageUrl))
    }

    @Transaction
    open suspend fun changeQuantity(partNum: String, colorName: String, delta: Int) {
        val old = getPart(partNum, colorName) ?: return
        val q = old.quantity + delta
        if (q <= 0) deletePart(partNum, colorName) else upsertPart(old.copy(quantity = q))
    }

    @Insert abstract suspend fun insertPalette(p: PaletteEntity): Long

    @Query("SELECT id FROM palette WHERE name = :name COLLATE NOCASE LIMIT 1") abstract suspend fun paletteIdByName(name: String): Long?

    @Query("DELETE FROM palette WHERE id = :id") abstract suspend fun deletePalette(id: Long)

    @Query("DELETE FROM palette_part WHERE paletteId = :id") abstract suspend fun clearPalette(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertPalettePart(p: PalettePartEntity)

    @Query("DELETE FROM palette_part WHERE paletteId = :id AND partNum = :partNum AND colorName = :colorName")
    abstract suspend fun deletePalettePart(id: Long, partNum: String, colorName: String)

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

@Database(
    entities = [CollectionPartEntity::class, PaletteEntity::class, PalettePartEntity::class, CustomPartEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): CollectionDao
}
