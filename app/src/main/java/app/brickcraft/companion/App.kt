package app.brickcraft.companion

import android.app.Application
import androidx.room.Room
import app.brickcraft.companion.data.AppDatabase
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.MIGRATION_1_2
import app.brickcraft.companion.net.BrickognizeClient
import app.brickcraft.companion.net.ImageResolver
import app.brickcraft.companion.net.RebrickableClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Process-wide singletons: one database, one client per service. */
class App : Application() {
    val repo by lazy {
        CollectionRepository(Room.databaseBuilder(this, AppDatabase::class.java, "collection.db").addMigrations(MIGRATION_1_2).build().dao())
    }
    val brickognize by lazy { BrickognizeClient() }
    val rebrickable by lazy { RebrickableClient({ rebrickableKey.ifBlank { BuildConfig.REBRICKABLE_KEY } }) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val resolver by lazy { ImageResolver(rebrickable, repo) }
    fun requestImage(partNum: String) { scope.launch { resolver.resolve(partNum) } }

    /** The user's own Rebrickable key (Settings); the key built in at compile time is only a fallback. */
    var rebrickableKey: String
        get() = getSharedPreferences("app", MODE_PRIVATE).getString("rebrickable", "").orEmpty()
        set(v) = getSharedPreferences("app", MODE_PRIVATE).edit().putString("rebrickable", v.trim()).apply()

    /** The user's name; BrickCraft shows the collection as "<name>'s collection". */
    var userName: String
        get() = getSharedPreferences("app", MODE_PRIVATE).getString("user", "").orEmpty()
        set(v) = getSharedPreferences("app", MODE_PRIVATE).edit().putString("user", v).apply()
}
