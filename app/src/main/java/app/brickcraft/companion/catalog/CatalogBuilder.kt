package app.brickcraft.companion.catalog

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import app.brickcraft.companion.net.parseRgb
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** The Rebrickable downloads the app uses (https://rebrickable.com/downloads), in import order. */
val CATALOG_FILES = listOf("colors", "parts", "sets", "minifigs", "inventories", "inventory_parts")

fun gzName(file: String) = "$file.csv.gz"

/** Picture links all start like this; storing the rest only keeps the database small. */
private const val MEDIA = "https://cdn.rebrickable.com/media/"
internal fun packImg(url: String): String? = url.trim().takeIf { it.isNotEmpty() }?.removePrefix(MEDIA)
internal fun unpackImg(stored: String?): String? = stored?.takeIf { it.isNotEmpty() }?.let { if ("://" in it) it else MEDIA + it }

/** 2: colours carry RGB and part_colors counts the sets per part and colour (colour suggestions). */
internal const val CATALOG_SCHEMA_VERSION = 2

/**
 * Turns the downloaded `*.csv.gz` files into one SQLite file.
 *
 * Only SQL that Android 8's SQLite (3.18) understands: no UPSERT, no window functions.
 * Spare parts are dropped (the app ignores them), and a picture is kept once per part and colour
 * instead of on every inventory line, which keeps the file at a fraction of the CSV size.
 */
class CatalogBuilder(private val onProgress: (file: String, fraction: Float) -> Unit = { _, _ -> }) {

    fun build(srcDir: File, out: File) {
        out.delete(); File(out.path + "-journal").delete()
        val db = SQLiteDatabase.openOrCreateDatabase(out, null)
        try {
            db.execSQL("PRAGMA synchronous=OFF")
            createTables(db)
            for (name in CATALOG_FILES) importFile(db, name, File(srcDir, gzName(name)))
            onProgress("colours", 0f)
            // How common each part's colours are: sets that have it (not pieces), versions of a set counted once.
            db.execSQL(
                "INSERT INTO part_colors(part_num, color_id, sets) SELECT ip.part_num, ip.color_id, COUNT(DISTINCT i.set_num) " +
                    "FROM inventory_parts ip JOIN inventories i ON i.id = ip.inventory_id GROUP BY ip.part_num, ip.color_id",
            )
            onProgress("indexes", 0f)
            db.execSQL("CREATE INDEX inventories_set ON inventories(set_num)")
            db.execSQL("CREATE INDEX inventory_parts_inv ON inventory_parts(inventory_id)")
            db.execSQL("INSERT INTO meta(k, v) VALUES('built_at', ?)", arrayOf<Any>(System.currentTimeMillis().toString()))
            db.version = CATALOG_SCHEMA_VERSION
        } finally {
            db.close()
            // Android keeps an empty journal next to the file (TRUNCATE/PERSIST mode); it is not needed once closed.
            File(out.path + "-journal").delete()
        }
    }

    private fun createTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT)")
        db.execSQL("CREATE TABLE colors(id INTEGER PRIMARY KEY, name TEXT NOT NULL, rgb INTEGER)")
        db.execSQL("CREATE TABLE parts(part_num TEXT PRIMARY KEY, name TEXT NOT NULL) WITHOUT ROWID")
        db.execSQL("CREATE TABLE sets(set_num TEXT PRIMARY KEY, name TEXT NOT NULL, year INTEGER NOT NULL, img TEXT) WITHOUT ROWID")
        db.execSQL("CREATE TABLE inventories(id INTEGER PRIMARY KEY, version INTEGER NOT NULL, set_num TEXT NOT NULL)")
        db.execSQL("CREATE TABLE inventory_parts(inventory_id INTEGER NOT NULL, part_num TEXT NOT NULL, color_id INTEGER NOT NULL, quantity INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE part_images(part_num TEXT NOT NULL, color_id INTEGER NOT NULL, img TEXT NOT NULL, PRIMARY KEY(part_num, color_id)) WITHOUT ROWID")
        db.execSQL("CREATE TABLE part_colors(part_num TEXT NOT NULL, color_id INTEGER NOT NULL, sets INTEGER NOT NULL, PRIMARY KEY(part_num, color_id)) WITHOUT ROWID")
    }

    private fun importFile(db: SQLiteDatabase, name: String, file: File) {
        if (!file.exists()) throw IllegalStateException("${file.name} was not downloaded")
        val total = file.length().coerceAtLeast(1)
        val counted = CountingStream(file.inputStream().buffered(1 shl 16))
        GZIPInputStream(counted, 1 shl 16).reader(Charsets.UTF_8).buffered(1 shl 16).use { reader ->
            var header: CsvHeader? = null
            var row: ((List<String>) -> Unit)? = null
            var n = 0L
            db.beginTransaction()
            try {
                forEachCsvRow(reader) { fields ->
                    val h = header
                    if (h == null) { header = CsvHeader(fields).also { row = rowWriter(db, name, it) }; return@forEachCsvRow }
                    row!!(fields)
                    if (++n % 20_000 == 0L) onProgress(name, counted.count.toFloat() / total)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            onProgress(name, 1f)
        }
    }

    /** One insert per file; returns the function that writes one CSV row. */
    private fun rowWriter(db: SQLiteDatabase, name: String, h: CsvHeader): (List<String>) -> Unit {
        fun st(sql: String): SQLiteStatement = db.compileStatement(sql)
        fun List<String>.at(i: Int) = getOrElse(i) { "" }
        fun List<String>.int(i: Int) = at(i).trim().toLongOrNull() ?: 0L
        fun writer(f: (List<String>) -> Unit) = f
        return when (name) {
            "colors" -> {
                val s = st("INSERT OR REPLACE INTO colors(id, name, rgb) VALUES(?, ?, ?)")
                val id = h.col("id"); val nm = h.col("name"); val rgb = h.col("rgb")
                writer { r ->
                    s.bindLong(1, r.int(id)); s.bindString(2, r.at(nm))
                    parseRgb(r.at(rgb))?.let { s.bindLong(3, it.toLong()) } ?: s.bindNull(3)
                    s.executeInsert()
                }
            }
            "parts" -> {
                val s = st("INSERT OR REPLACE INTO parts(part_num, name) VALUES(?, ?)")
                val pn = h.col("part_num"); val nm = h.col("name")
                writer { r -> s.bindString(1, r.at(pn)); s.bindString(2, r.at(nm)); s.executeInsert() }
            }
            "sets", "minifigs" -> {
                val s = st("INSERT OR REPLACE INTO sets(set_num, name, year, img) VALUES(?, ?, ?, ?)")
                val num = h.col(if (name == "sets") "set_num" else "fig_num"); val nm = h.col("name"); val img = h.col("img_url")
                val year = if (name == "sets") h.col("year") else -1
                writer { r ->
                    s.bindString(1, r.at(num)); s.bindString(2, r.at(nm)); s.bindLong(3, if (year >= 0) r.int(year) else 0)
                    packImg(r.at(img))?.let { s.bindString(4, it) } ?: s.bindNull(4)
                    s.executeInsert()
                }
            }
            "inventories" -> {
                val s = st("INSERT OR REPLACE INTO inventories(id, version, set_num) VALUES(?, ?, ?)")
                val id = h.col("id"); val v = h.col("version"); val num = h.col("set_num")
                writer { r -> s.bindLong(1, r.int(id)); s.bindLong(2, r.int(v)); s.bindString(3, r.at(num)); s.executeInsert() }
            }
            "inventory_parts" -> {
                val line = st("INSERT INTO inventory_parts(inventory_id, part_num, color_id, quantity) VALUES(?, ?, ?, ?)")
                val pic = st("INSERT OR IGNORE INTO part_images(part_num, color_id, img) VALUES(?, ?, ?)")
                val inv = h.col("inventory_id"); val pn = h.col("part_num"); val col = h.col("color_id")
                val qty = h.col("quantity"); val spare = h.col("is_spare"); val img = h.col("img_url")
                writer { r ->
                    val part = r.at(pn); val color = r.int(col)
                    if (!r.at(spare).trim().startsWith("t", ignoreCase = true)) {
                        line.bindLong(1, r.int(inv)); line.bindString(2, part); line.bindLong(3, color); line.bindLong(4, r.int(qty))
                        line.executeInsert()
                    }
                    packImg(r.at(img))?.let { pic.bindString(1, part); pic.bindLong(2, color); pic.bindString(3, it); pic.executeInsert() }
                }
            }
            else -> error("unknown file $name")
        }
    }
}

/** Counts the compressed bytes read, for a progress bar that does not need the uncompressed size. */
private class CountingStream(input: InputStream) : FilterInputStream(input) {
    var count = 0L; private set
    override fun read(): Int = super.read().also { if (it >= 0) count++ }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
    override fun skip(n: Long): Long = super.skip(n).also { count += it }
}
