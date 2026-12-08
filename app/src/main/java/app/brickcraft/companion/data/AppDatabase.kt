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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "model")
data class ModelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val setNum: String?,
    val createdAt: Long,
)

@Entity(
    tableName = "model_part",
    primaryKeys = ["modelId", "partNum", "colorName"],
    foreignKeys = [ForeignKey(ModelEntity::class, ["id"], ["modelId"], onDelete = ForeignKey.CASCADE)],
)
data class ModelPartEntity(
    val modelId: Long,
    val partNum: String,
    val colorName: String,
    val name: String,
    val quantity: Int,
    val imageUrl: String?,
)

/** partCount is the total number of pieces (sum of quantities). */
data class ModelSummary(val id: Long, val name: String, val setNum: String?, val partCount: Int)

@Dao
abstract class CollectionDao {
    @Insert abstract suspend fun insertModel(model: ModelEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertPart(part: ModelPartEntity)

    @Query("SELECT * FROM model_part WHERE modelId = :modelId AND partNum = :partNum AND colorName = :colorName")
    abstract suspend fun getPart(modelId: Long, partNum: String, colorName: String): ModelPartEntity?

    @Query("DELETE FROM model_part WHERE modelId = :modelId AND partNum = :partNum AND colorName = :colorName")
    abstract suspend fun deletePart(modelId: Long, partNum: String, colorName: String)

    @Query("DELETE FROM model WHERE id = :id") abstract suspend fun deleteModel(id: Long)

    @Query(
        "SELECT m.id AS id, m.name AS name, m.setNum AS setNum, COALESCE(SUM(p.quantity), 0) AS partCount " +
            "FROM model m LEFT JOIN model_part p ON p.modelId = m.id GROUP BY m.id ORDER BY m.createdAt DESC, m.id DESC"
    )
    abstract fun models(): Flow<List<ModelSummary>>

    @Query("SELECT * FROM model_part WHERE modelId = :modelId ORDER BY partNum, colorName")
    abstract fun parts(modelId: Long): Flow<List<ModelPartEntity>>

    @Transaction
    open suspend fun addOrMerge(part: ModelPartEntity) {
        val old = getPart(part.modelId, part.partNum, part.colorName)
        upsertPart(if (old == null) part else part.copy(quantity = old.quantity + part.quantity))
    }

    @Transaction
    open suspend fun changeQuantity(modelId: Long, partNum: String, colorName: String, delta: Int) {
        val old = getPart(modelId, partNum, colorName) ?: return
        val q = old.quantity + delta
        if (q <= 0) deletePart(modelId, partNum, colorName) else upsertPart(old.copy(quantity = q))
    }
}

@Database(entities = [ModelEntity::class, ModelPartEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): CollectionDao
}
