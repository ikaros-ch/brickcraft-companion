package app.brickcraft.companion.catalog

import android.database.sqlite.SQLiteDatabase
import app.brickcraft.companion.net.PartColor
import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.SetInfo
import app.brickcraft.companion.net.normalizeSetNum
import java.io.Closeable
import java.io.File

/** Read-only queries on a database made by [CatalogBuilder]. Not thread-safe to close while querying: [CatalogManager] guards that. */
class OfflineCatalog(file: File) : Closeable {
    private val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)

    val builtAt: Long = scalar("SELECT v FROM meta WHERE k = 'built_at'")?.toLongOrNull() ?: 0L
    val partCount: Long = scalar("SELECT COUNT(*) FROM parts")?.toLongOrNull() ?: 0L
    val setCount: Long = scalar("SELECT COUNT(*) FROM sets")?.toLongOrNull() ?: 0L
    /** The [CATALOG_SCHEMA_VERSION] it was built with; older ones lack the colour counts. */
    val schema: Int = db.version

    private fun scalar(sql: String, vararg args: String): String? =
        db.rawQuery(sql, args).use { if (it.moveToFirst()) it.getString(0) else null }

    fun part(partNum: String): PartInfo? {
        val num = partNum.trim()
        val name = scalar("SELECT name FROM parts WHERE part_num = ?", num) ?: return null
        return PartInfo(num, name, unpackImg(scalar("SELECT img FROM part_images WHERE part_num = ? LIMIT 1", num)))
    }

    fun set(setNum: String): SetInfo? =
        db.rawQuery("SELECT set_num, name, year, img FROM sets WHERE set_num = ?", arrayOf(normalizeSetNum(setNum))).use {
            if (it.moveToFirst()) SetInfo(it.getString(0), it.getString(1), it.getInt(2), unpackImg(it.getString(3))) else null
        }

    /** The parts of the set's first inventory version, summed per part and colour; null if the set has no inventory. */
    fun setParts(setNum: String): List<PartLine>? {
        val inv = scalar("SELECT id FROM inventories WHERE set_num = ? ORDER BY version LIMIT 1", normalizeSetNum(setNum)) ?: return null
        val sql = """
            SELECT ip.part_num, COALESCE(p.name, ip.part_num), COALESCE(c.name, ''), SUM(ip.quantity), pi.img
            FROM inventory_parts ip
            LEFT JOIN parts p ON p.part_num = ip.part_num
            LEFT JOIN colors c ON c.id = ip.color_id
            LEFT JOIN part_images pi ON pi.part_num = ip.part_num AND pi.color_id = ip.color_id
            WHERE ip.inventory_id = ?
            GROUP BY ip.part_num, ip.color_id
            ORDER BY MIN(ip.rowid)
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(inv)).use { c ->
            buildList { while (c.moveToNext()) add(PartLine(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), unpackImg(c.getString(4)))) }
        }
    }

    /** The part's colours, most sets first; null if this database has no colour counts. */
    fun partColors(partNum: String): List<PartColor>? {
        if (schema < 2) return null
        val sql = """
            SELECT c.name, c.rgb, pc.sets FROM part_colors pc JOIN colors c ON c.id = pc.color_id
            WHERE pc.part_num = ? AND pc.color_id >= 0 AND pc.color_id <> 9999
            ORDER BY pc.sets DESC, c.name
        """.trimIndent()
        return db.rawQuery(sql, arrayOf(partNum.trim())).use { c ->
            buildList {
                while (c.moveToNext()) add(PartColor(c.getString(0), if (c.isNull(1)) null else c.getInt(1), c.getInt(2)))
            }
        }
    }

    override fun close() = db.close()
}
