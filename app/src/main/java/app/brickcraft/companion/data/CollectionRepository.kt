package app.brickcraft.companion.data

import app.brickcraft.companion.export.ModelWithParts
import app.brickcraft.companion.net.PartLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class CollectionRepository(private val dao: CollectionDao) {
    suspend fun createModel(name: String, setNum: String? = null): Long =
        dao.insertModel(ModelEntity(name = name, setNum = setNum, createdAt = System.currentTimeMillis()))

    /** Adds the part; if the same part in the same colour is already in the model, the quantities add up. */
    suspend fun addPart(modelId: Long, line: PartLine) = dao.addOrMerge(
        ModelPartEntity(modelId, line.partNum, line.colorName, line.name, line.quantity, line.imageUrl)
    )

    suspend fun addAll(modelId: Long, lines: List<PartLine>) = lines.forEach { addPart(modelId, it) }

    fun models(): Flow<List<ModelSummary>> = dao.models()

    fun parts(modelId: Long): Flow<List<PartLine>> = dao.parts(modelId).map { rows ->
        rows.map { PartLine(it.partNum, it.name, it.colorName, it.quantity, it.imageUrl) }
    }

    suspend fun removePart(modelId: Long, partNum: String, colorName: String) = dao.deletePart(modelId, partNum, colorName)

    /** Adds [delta] to the quantity; the row disappears when it reaches zero. */
    suspend fun changeQuantity(modelId: Long, partNum: String, colorName: String, delta: Int) =
        dao.changeQuantity(modelId, partNum, colorName, delta)

    suspend fun deleteModel(id: Long) = dao.deleteModel(id)

    /** The chosen models with their parts, for export. */
    suspend fun withParts(ids: List<Long>): List<ModelWithParts> =
        models().first().filter { it.id in ids }.map { ModelWithParts(it.name, it.setNum, parts(it.id).first()) }
}
