package app.brickcraft.companion.bundle

import app.brickcraft.companion.net.NoConnectionException
import app.brickcraft.companion.net.isNewer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** What is being installed; [progress] 0..1 while it downloads, null when that isn't known; [ready]: it is here and being put in place, too late to cancel. */
data class Installing(val name: String, val progress: Float?, val ready: Boolean = false)

sealed interface Listed {
    data object Loading : Listed
    data object NoConnection : Listed
    data class Ready(val bundles: List<ListedBundle>) : Listed
}

/** Installing goes on in [scope] when the screen is left. [changed] is called after bundles came or went. Used from the main thread. */
class BundleManager(
    val store: BundleStore, private val downloads: BundleDownloads, private val tmp: File,
    private val scope: CoroutineScope, private val changed: () -> Unit,
) {
    private val _listed = MutableStateFlow<Listed>(Listed.Loading); val listed: StateFlow<Listed> = _listed.asStateFlow()
    /** The newer version of an installed bundle, by its id. */
    private val _newer = MutableStateFlow<Map<String, String>>(emptyMap()); val newer: StateFlow<Map<String, String>> = _newer.asStateFlow()
    private val _installing = MutableStateFlow<Installing?>(null); val installing: StateFlow<Installing?> = _installing.asStateFlow()
    /** What to tell the user; the screen sets it back to null. */
    val message = MutableStateFlow<String?>(null)
    private var job: Job? = null

    /** Reads the list and looks for newer versions. */
    fun refresh() = scope.launch {
        _listed.value = Listed.Loading
        _listed.value = try { Listed.Ready(downloads.list()) } catch (e: NoConnectionException) { Listed.NoConnection }
        store.load()
        store.bundles.value.orEmpty().filter { it.source.isNotEmpty() }.forEach { b ->
            val v = try { downloads.newest(b.source) } catch (e: NoConnectionException) { null }
            _newer.value = if (v != null && isNewer(v, b.version)) _newer.value + (b.id to v) else _newer.value - b.id
        }
    }

    fun install(b: ListedBundle) = run(b.name) { download(b.url, it) }
    fun update(b: InstalledBundle) = run(b.name) { download(b.source, it) }
    fun installLink(link: String) = run("the bundle") {
        val url = downloads.find(link) ?: throw BadBundleException(
            if (githubRepo(link) == null) "that isn't a link to a GitHub repository" else "the newest release of ${githubRepo(link)} has no .brick file",
        )
        download(url, it)
    }
    /** [copy] writes the chosen file where it is told. */
    fun installFile(copy: (File) -> Unit) = run("the bundle") { f -> try { copy(f) } catch (e: IOException) { throw BadBundleException("the file can't be read, or there is no room for it") } catch (e: SecurityException) { throw BadBundleException("the file can't be read") }; "" }

    fun cancel() { job?.cancel() }

    private suspend fun download(url: String, f: File): String { downloads.download(url, f) { p -> _installing.value = _installing.value?.copy(progress = p) }; return url }

    /** One at a time. [get] fetches the `.brick` and says where newer ones will be. */
    private fun run(name: String, get: suspend (File) -> String) {
        if (job?.isActive == true) return
        _installing.value = Installing(name, null)
        job = scope.launch {
            val f = File(tmp, "bundle.download")
            try {
                val source = withContext(Dispatchers.IO) { get(f) }
                _installing.value = _installing.value?.copy(progress = null, ready = true)
                withContext(NonCancellable) {
                    val b = store.install(f, source)
                    _newer.value -= b.id
                    message.value = "Installed ${b.name} ${b.version}"
                    changed()
                }
            } catch (e: BadBundleException) { message.value = "Can't install: ${e.message}" } catch (e: NoConnectionException) { message.value = "No connection" } finally { f.delete(); _installing.value = null }
        }
    }

    fun remove(b: InstalledBundle) = scope.launch { store.remove(b.id); _newer.value -= b.id; message.value = "Removed ${b.name}"; changed() }
}
