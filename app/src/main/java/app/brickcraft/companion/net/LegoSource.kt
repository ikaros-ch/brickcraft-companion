package app.brickcraft.companion.net

/** Where parts and sets are looked up: the Rebrickable API, the downloaded database, or both. */
interface LegoSource {
    /** The part, or null if it does not exist. */
    suspend fun part(partNum: String): PartInfo?
    /** The set (or minifig, "fig-000001"), or null if it does not exist. */
    suspend fun set(setNum: String): SetInfo?
    /** The set's parts without spares, one line per part and colour. */
    suspend fun setParts(setNum: String): List<PartLine>
}

/** What the offline database can answer; null means "not here" (not downloaded, or unknown number). */
interface OfflineSource {
    val ready: Boolean
    val busy: Boolean
    suspend fun part(partNum: String): PartInfo?
    suspend fun set(setNum: String): SetInfo?
    /** Null when the set has no inventory in the database. */
    suspend fun setParts(setNum: String): List<PartLine>?
}

/**
 * Asks the downloaded database first: it works offline and has no rate limit.
 * Falls back to the API for numbers the database lacks (it may be older than the site) when a key is set,
 * and uses only the API when nothing is downloaded.
 */
class LookupChain(
    private val offline: OfflineSource,
    private val online: LegoSource,
    private val hasKey: () -> Boolean,
) : LegoSource {
    private fun noSource(): Nothing = throw if (offline.busy) {
        MissingKeyException("The parts database is still downloading. Search works as soon as it is done (see the Settings tab).")
    } else MissingKeyException()

    private suspend fun <T> onlineOrNull(block: suspend () -> T?): T? =
        if (!hasKey()) null else try { block() } catch (e: MissingKeyException) { null } catch (e: NoConnectionException) { null }

    override suspend fun part(partNum: String): PartInfo? = when {
        offline.ready -> offline.part(partNum) ?: onlineOrNull { online.part(partNum) }
        hasKey() -> online.part(partNum)
        else -> noSource()
    }

    override suspend fun set(setNum: String): SetInfo? = when {
        offline.ready -> offline.set(setNum) ?: onlineOrNull { online.set(setNum) }
        hasKey() -> online.set(setNum)
        else -> noSource()
    }

    override suspend fun setParts(setNum: String): List<PartLine> = when {
        offline.ready -> offline.setParts(setNum) ?: onlineOrNull { online.setParts(setNum) }.orEmpty()
        hasKey() -> online.setParts(setNum)
        else -> noSource()
    }
}
