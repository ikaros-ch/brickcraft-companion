package app.brickcraft.companion.net

import app.brickcraft.companion.data.CollectionRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Parts imported from the PC come without a picture. This looks each one up on Rebrickable once,
 * one request per second (their rate limit), and stores the picture so the grid can show it.
 */
class ImageResolver(private val client: RebrickableClient, private val repo: CollectionRepository) {
    private val lock = Mutex()
    private val tried = HashSet<String>()

    suspend fun resolve(partNum: String) {
        if (!tried.add(partNum)) return
        lock.withLock {
            try {
                client.part(partNum)?.let { info -> info.imageUrl?.let { repo.fillImage(partNum, it, info.name) } }
            } catch (e: Exception) { /* offline, no key, unknown part: the grid keeps its placeholder */ }
            delay(1000)
        }
    }
}
