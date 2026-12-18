package app.brickcraft.companion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brickcraft.companion.net.MissingKeyException
import app.brickcraft.companion.net.NoConnectionException
import app.brickcraft.companion.net.PartInfo
import app.brickcraft.companion.net.PartLine
import app.brickcraft.companion.net.LegoSource
import app.brickcraft.companion.net.colorsOrEmpty
import app.brickcraft.companion.net.SetInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Part(val info: PartInfo) : SearchState
    data class Set(val info: SetInfo, val parts: List<PartLine>) : SearchState
    data object NotFound : SearchState
    data class NoKey(val message: String) : SearchState
    data object NoConnection : SearchState
}

class SearchViewModel(private val client: LegoSource) : ViewModel() {
    /** The colours the part is made in, most sets first (empty when unknown). */
    suspend fun colorsOf(partNum: String): List<app.brickcraft.companion.net.PartColor> = client.colorsOrEmpty(partNum)

    private val _state = MutableStateFlow<SearchState>(SearchState.Idle)
    val state: StateFlow<SearchState> = _state.asStateFlow()
    private var job: Job? = null

    /** Part numbers and set numbers overlap (32316 is a part, 75192 a set), so a number without a dash is tried as a part first, then as a set. */
    fun search(query: String) {
        job?.cancel()
        val q = query.trim()
        if (q.isEmpty()) { _state.value = SearchState.Idle; return }
        _state.value = SearchState.Loading
        job = viewModelScope.launch {
            _state.value = try {
                val part = if ('-' in q) null else client.part(q)
                val set = if (part == null) client.set(q) else null
                when {
                    part != null -> SearchState.Part(part)
                    set != null -> SearchState.Set(set, client.setParts(q))
                    else -> SearchState.NotFound
                }
            } catch (e: MissingKeyException) {
                SearchState.NoKey(e.message.orEmpty())
            } catch (e: NoConnectionException) {
                SearchState.NoConnection
            }
        }
    }
}
