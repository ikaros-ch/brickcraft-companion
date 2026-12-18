package app.brickcraft.companion.net

import app.brickcraft.companion.data.CollectionRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Parts imported from the PC come without a picture. This looks each one up once (in the downloaded database,
 * or on Rebrickable at one request per second, their rate limit) and stores the picture so the grid can show it.
 * A lookup that could not run (offline, no key, database not downloaded yet) is tried again next time.
 */
class ImageResolver(private val client: LegoSource, private val repo: CollectionRepository, private val isLocal: () -> Boolean = { false }) {
    private val lock = Mutex()
    private val tried = HashSet<String>()

    suspend fun resolve(partNum: String) {
        if (!lock.withLock { tried.add(partNum) }) return
        lock.withLock {
            val local = isLocal()
            try {
                client.part(partNum)?.let { info -> info.imageUrl?.let { repo.fillImage(partNum, it, info.name) } }
            } catch (e: Exception) {
                tried.remove(partNum) // the grid keeps its placeholder until a source is available
            }
            if (!local) delay(1000)
        }
    }
}
