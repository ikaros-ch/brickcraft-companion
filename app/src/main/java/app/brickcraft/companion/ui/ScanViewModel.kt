package app.brickcraft.companion.ui

import app.brickcraft.companion.recog.BundleMatch
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brickcraft.companion.net.BrickognizeClient
import app.brickcraft.companion.net.Match
import app.brickcraft.companion.net.NoConnectionException
import app.brickcraft.companion.net.ScanKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ScanState {
    data object Idle : ScanState
    /** The photo is taken and waits for the user to crop it. */
    data class Crop(val jpeg: ByteArray) : ScanState
    data object Loading : ScanState
    /** [bundle] are parts of installed bundles: found on the phone, so also when [offline], and with no score to compare with the others'. */
    data class Results(val matches: List<Match>, val kind: ScanKind, val bundle: List<BundleMatch> = emptyList(), val offline: Boolean = false) : ScanState
    data object NoMatch : ScanState
    data object NoConnection : ScanState
}

class ScanViewModel(
    private val client: BrickognizeClient,
    private val findInBundles: suspend (ByteArray) -> List<BundleMatch> = { emptyList() },
    private val confirm: suspend (BundleMatch) -> Unit = {},
) : ViewModel() {
    /** The user added [m] from the photo: it is remembered as a picture of that part. */
    fun onRight(m: BundleMatch) { viewModelScope.launch { confirm(m) } }

    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()
    private val _kind = MutableStateFlow(ScanKind.PART)
    val kind: StateFlow<ScanKind> = _kind.asStateFlow()
    /** The picture being identified. */
    var photo: ByteArray? = null
        private set
    private var job: Job? = null

    fun setKind(kind: ScanKind) { _kind.value = kind }

    /** The colour the cropped photo looks like; pre-fills the colour when adding. */
    private val _color = MutableStateFlow("")
    val color: StateFlow<String> = _color.asStateFlow()

    fun onPhoto(jpeg: ByteArray) { _state.value = ScanState.Crop(jpeg) }

    /** Pixels from the middle of the crop, to rank each match's real colours against when adding. */
    var sample: IntArray? = null
        private set

    /** The user's crop (or the whole photo) is what gets identified. */
    fun onCropped(jpeg: ByteArray, colorGuess: String, sample: IntArray? = null) { photo = jpeg; _color.value = colorGuess; this.sample = sample; identify() }

    /** After "No connection" the photo is still here, so retrying needs no new picture. */
    fun retry() = identify()

    fun clear() { job?.cancel(); photo = null; sample = null; _state.value = ScanState.Idle }

    private fun identify() {
        val jpeg = photo ?: return
        val kind = _kind.value
        job?.cancel()
        _state.value = ScanState.Loading
        job = viewModelScope.launch {
            val mine = async { if (kind == ScanKind.PART) findInBundles(jpeg) else emptyList() }
            val lego = try { client.identify(jpeg, kind) } catch (e: NoConnectionException) { null }
            val bundle = mine.await()
            val result = when {
                lego.isNullOrEmpty() && bundle.isEmpty() -> if (lego == null) ScanState.NoConnection else ScanState.NoMatch
                else -> ScanState.Results(lego.orEmpty(), kind, bundle, offline = lego == null)
            }
            ensureActive() // cancelled meanwhile: the screen is already about something else
            _state.value = result
        }
    }
}
