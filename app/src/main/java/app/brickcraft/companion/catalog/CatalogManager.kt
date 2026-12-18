package app.brickcraft.companion.catalog

import android.content.Context
import android.os.Environment
import app.brickcraft.companion.net.OfflineSource
import app.brickcraft.companion.net.PartColor
import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.SetInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/** A folder the database can live in. SQLite needs a real path, so these are the app's own folders, not any folder. */
data class StorageLocation(val label: String, val dir: File, val freeBytes: Long)

sealed interface CatalogState {
    data object Missing : CatalogState
    /** [upToDate] is false for a database built by an older version (no colour suggestions) that could not be rebuilt yet. */
    data class Ready(val builtAt: Long, val parts: Long, val sets: Long, val dbBytes: Long, val downloadBytes: Long, val upToDate: Boolean = true) : CatalogState
    /** [progress] is 0..1, or null when the size is unknown. */
    data class Working(val step: String, val progress: Float?) : CatalogState
    /** [previous] is the copy still in use, if an update failed. */
    data class Failed(val message: String, val previous: Ready? = null) : CatalogState
}

/** A failure whose message is meant for the user (other IO errors mean "no connection"). */
class CatalogException(message: String) : IOException(message)

/**
 * The offline copy of Rebrickable's database: downloads the CSV files from rebrickable.com/downloads,
 * keeps them in `<folder>/downloads`, builds `<folder>/catalog.db` from them, and moves both when the user picks another folder.
 * Work runs on the app's scope so it survives leaving the Settings tab; searches keep using the old copy until a new one is ready.
 */
class CatalogManager(
    private val context: Context,
    private val http: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = "https://cdn.rebrickable.com/media/downloads/",
    private val io: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO,
) : OfflineSource {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + io)
    private val lock = Mutex()
    @Volatile private var catalog: OfflineCatalog? = null
    private var job: Job? = null

    private val _state = MutableStateFlow<CatalogState>(CatalogState.Missing)
    val state: StateFlow<CatalogState> = _state.asStateFlow()

    /** Folder holding catalog.db and downloads/. Defaults to the app's private storage. */
    val dir: File get() = prefs.getString("catalog_dir", null)?.let(::File) ?: defaultDir()
    private fun defaultDir() = File(context.filesDir, "catalog")
    private val dbFile get() = File(dir, "catalog.db")
    private val downloads get() = File(dir, "downloads")

    override val ready get() = catalog != null
    /** Until the job has really finished: a cancelled build is still writing its temp file. */
    override val busy get() = job?.isCompleted == false
    val installed get() = dbFile.exists()

    /** Opening the existing database at start; every action waits for it so it cannot overwrite their state. */
    private val opened = scope.launch { cleanUp(); lock.withLock { reopen() } }
    internal suspend fun awaitOpened() = opened.join()

    /**
     * A database built by an older version is rebuilt from the downloads kept next to it (no network);
     * searches keep using it meanwhile. Without the downloads it stays in use and Settings offers a download.
     */
    private val upgrade = scope.launch {
        opened.join()
        val old = lock.withLock { catalog?.let { it.schema < CATALOG_SCHEMA_VERSION } } ?: false
        if (old && CATALOG_FILES.all { File(downloads, gzName(it)).isFile }) rebuild()
    }

    /** Opens catalog.db if it is there and publishes the matching state. Call with [lock] held. */
    private fun reopen() { _state.value = open() }

    /** Opens catalog.db if it is there; returns the matching state without publishing it. */
    private fun open(): CatalogState {
        catalog?.close(); catalog = null
        val f = dbFile
        return if (!f.exists()) CatalogState.Missing else try {
            val c = OfflineCatalog(f).also { catalog = it }
            CatalogState.Ready(c.builtAt, c.partCount, c.setCount, f.length(), downloads.listFiles().orEmpty().sumOf { it.length() }, c.schema >= CATALOG_SCHEMA_VERSION)
        } catch (e: Exception) {
            CatalogState.Failed("The database file could not be opened. Download it again.")
        }
    }

    fun locations(): List<StorageLocation> {
        val internal = StorageLocation("Phone: internal app storage", defaultDir(), context.filesDir.usableSpace)
        val external = context.getExternalFilesDirs(null).filterNotNull().map { root ->
            val removable = try { Environment.isExternalStorageRemovable(root) } catch (e: IllegalArgumentException) { false }
            StorageLocation(if (removable) "SD card" else "Phone: app folder in Android/data", File(root, "catalog"), root.usableSpace)
        }
        return listOf(internal) + external
    }

    /** Download every file, then build the database from them. Does nothing if already working. */
    fun download() = start {
        val target = dir
        val dl = File(target, "downloads").apply { mkdirs() }
        if (target.usableSpace < NEEDED_BYTES) throw CatalogException("Not enough free space: about ${NEEDED_BYTES / 1_000_000} MB needed.")
        // Sizes first, for one progress bar across all files.
        val sizes = CATALOG_FILES.associateWith { contentLength(it) }
        val total = sizes.values.sum().takeIf { sizes.values.all { s -> s > 0 } }
        var done = 0L
        for (name in CATALOG_FILES) {
            coroutineContext.ensureActive()
            val part = File(dl, gzName(name) + ".part")
            // identity: keep the bytes as served, so OkHttp never unzips the .gz on the way
            val req = Request.Builder().url(baseUrl + gzName(name)).header("Accept-Encoding", "identity").build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw CatalogException("Rebrickable answered ${r.code} for ${gzName(name)}")
                r.body!!.byteStream().use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(1 shl 16)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            _state.value = CatalogState.Working("Downloading $name", total?.let { done.toFloat() / it })
                        }
                    }
                }
            }
            val gz = File(dl, gzName(name)); gz.delete()
            if (!part.renameTo(gz)) throw CatalogException("Could not save ${gz.name}")
        }
        build(target, dl)
    }

    /** Rebuild the database from the files already downloaded (no network). */
    fun rebuild() = start { build(dir, downloads) }

    private suspend fun build(target: File, dl: File) {
        val tmp = File(target, "catalog.db.tmp")
        val sizes = CATALOG_FILES.associateWith { File(dl, gzName(it)).length() }
        val self = coroutineContext[Job]
        CatalogBuilder { file, f ->
            if (self?.isActive == false) throw CancellationException() // the build blocks; Cancel is checked every 20k rows
            _state.value = CatalogState.Working("Building the database: $file", buildProgress(file, f, sizes))
        }.build(dl, tmp)
        coroutineContext.ensureActive()
        lock.withLock {
            catalog?.close(); catalog = null
            val db = File(target, "catalog.db"); db.delete()
            if (!tmp.renameTo(db)) throw CatalogException("Could not save the database")
            reopen()
        }
    }

    /** Move the database and the downloads to [to]. Searches wait until the copy is done. */
    fun moveTo(to: StorageLocation) = start {
        val from = dir
        if (from.canonicalPath == to.dir.canonicalPath) { lock.withLock { reopen() }; return@start }
        val need = from.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        if (to.dir.apply { mkdirs() }.usableSpace < need + 10_000_000) throw CatalogException("Not enough free space there.")
        lock.withLock {
            catalog?.close(); catalog = null
            try {
                _state.value = CatalogState.Working("Moving", null)
                val files = from.walkTopDown().filter { it.isFile && !isLeftover(it.name) }.toList()
                files.forEachIndexed { i, f ->
                    val dest = File(to.dir, f.relativeTo(from).path)
                    dest.parentFile?.mkdirs()
                    f.copyTo(dest, overwrite = true)
                    _state.value = CatalogState.Working("Moving", (i + 1f) / files.size)
                }
                prefs.edit().putString("catalog_dir", to.dir.path).apply()
                from.deleteRecursively()
            } finally {
                reopen()
            }
        }
    }

    /** Choose the folder when nothing is downloaded yet (nothing to move). */
    fun useFolder(to: StorageLocation) {
        if (busy || installed) return
        prefs.edit().putString("catalog_dir", to.dir.path).apply()
        _state.value = CatalogState.Missing
    }

    /** Remove the database and the downloads. */
    fun delete() = start {
        lock.withLock {
            catalog?.close(); catalog = null
            dir.deleteRecursively()
            reopen()
        }
    }

    fun cancel() { job?.cancel() }

    private fun start(work: suspend () -> Unit) {
        if (busy) return
        job = scope.launch {
            opened.join()
            _state.value = CatalogState.Working("Starting", null)
            try {
                work()
            } catch (e: CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable) { cleanUp(); lock.withLock { reopen() } }
                throw e
            } catch (e: Exception) {
                cleanUp()
                val now = lock.withLock { open() }
                val why = when (e) {
                    is CatalogException -> e.message.orEmpty()
                    is IOException -> "No connection to Rebrickable. Check the internet and try again."
                    else -> "Something went wrong: ${e.message ?: e}"
                }
                _state.value = CatalogState.Failed(why, now as? CatalogState.Ready)
            }
        }
    }

    private fun cleanUp() {
        dir.walkTopDown().filter { it.isFile && isLeftover(it.name) }.forEach { it.delete() }
    }

    private fun contentLength(name: String): Long = try {
        http.newCall(Request.Builder().url(baseUrl + gzName(name)).head().build()).execute()
            .use { it.header("Content-Length")?.toLongOrNull() ?: -1L }
    } catch (e: IOException) { -1L }

    override suspend fun part(partNum: String): PartInfo? = query { it.part(partNum) }
    override suspend fun set(setNum: String): SetInfo? = query { it.set(setNum) }
    override suspend fun setParts(setNum: String): List<PartLine>? = query { it.setParts(setNum) }
    override suspend fun partColors(partNum: String): List<PartColor>? = query { it.partColors(partNum) }

    private suspend fun <T> query(block: (OfflineCatalog) -> T?): T? = withContext(io) {
        opened.join()
        lock.withLock { catalog?.let(block) }
    }

    companion object {
        /**
         * Measured on the Dec 2026 data: 16 MB of downloads, a 64 MB database. An update builds the new database
         * next to the old one, so room for both plus margin.
         */
        const val NEEDED_BYTES = 200_000_000L
        /** For the first-launch text: size of the download, and downloads plus database. */
        const val DOWNLOAD_MB = 17
        const val APPROX_TOTAL_MB = 80
    }
}

/** The build's share of its progress bar; the indexes made at the end take the rest. */
private const val BUILD_SHARE = 0.95f

/**
 * Overall build progress (0..1) while [file] is [fraction] done, each file weighted by its compressed size:
 * inventory_parts is most of the work, so the bar does not race to 40% on the small files and then sit still.
 * Without every size, each file counts the same. Any name not in [CATALOG_FILES] means "all files done".
 */
internal fun buildProgress(file: String, fraction: Float, sizes: Map<String, Long>): Float {
    val i = CATALOG_FILES.indexOf(file)
    if (i < 0) return BUILD_SHARE
    val weights = if (CATALOG_FILES.all { (sizes[it] ?: 0L) > 0L }) CATALOG_FILES.map { sizes.getValue(it).toFloat() } else CATALOG_FILES.map { 1f }
    return BUILD_SHARE * (weights.take(i).sum() + fraction * weights[i]) / weights.sum()
}

/** Files a build or download leaves only when it is interrupted (or, for the journal, by Android's SQLite). */
private fun isLeftover(name: String) = name.endsWith(".part") || name.endsWith(".tmp") || name.endsWith(".tmp-journal")
