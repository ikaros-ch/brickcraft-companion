package app.brickcraft.companion

import kotlinx.coroutines.flow.MutableStateFlow
import app.brickcraft.companion.net.UpdateResult
import app.brickcraft.companion.net.UpdateChecker
import android.os.SystemClock
import app.brickcraft.companion.data.PartSort
import app.brickcraft.companion.data.CollectionView
import android.app.Application
import androidx.room.Room
import app.brickcraft.companion.catalog.CatalogManager
import app.brickcraft.companion.data.AppDatabase
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.MIGRATION_1_2
import app.brickcraft.companion.data.MIGRATION_2_3
import app.brickcraft.companion.net.BrickognizeClient
import app.brickcraft.companion.net.ImageResolver
import app.brickcraft.companion.net.LegoSource
import app.brickcraft.companion.net.LookupChain
import app.brickcraft.companion.net.RebrickableClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Process-wide singletons: one database, one client per service. */
class App : Application() {
    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }

    val repo by lazy {
        CollectionRepository(Room.databaseBuilder(this, AppDatabase::class.java, "collection.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().dao())
    }
    val brickognize by lazy { BrickognizeClient() }
    val rebrickable by lazy { RebrickableClient({ effectiveKey }) }

    /** The downloaded copy of Rebrickable's database (Settings tab). */
    val catalog by lazy { CatalogManager(this) }

    /** Parts and sets: the downloaded database first, the API as a fallback or when nothing is downloaded. */
    val lookup: LegoSource by lazy { LookupChain(catalog, rebrickable, hasKey = { effectiveKey.isNotBlank() }) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val resolver by lazy { ImageResolver(lookup, repo, isLocal = { catalog.ready }) }
    fun requestImage(partNum: String) { scope.launch { resolver.resolve(partNum) } }

    var updates = UpdateChecker()
    private var updateAsked = 0L
    /** A newer version of the app, until the user closes the notice about it. */
    val update = MutableStateFlow<UpdateResult.Available?>(null)

    /** Asks GitHub for a newer version, at most once an hour. Says nothing without a connection: nobody asked. */
    suspend fun lookForUpdate() {
        val now = SystemClock.elapsedRealtime()
        if (updateAsked != 0L && now - updateAsked < 3_600_000) return
        updateAsked = now
        when (val r = updates.check(BuildConfig.VERSION_NAME)) {
            is UpdateResult.Available -> update.value = r
            is UpdateResult.Failed -> updateAsked = 0L // next time the app is opened
            is UpdateResult.UpToDate -> {}
        }
    }

    /** The user's own Rebrickable key (Settings); the key built in at compile time is only a fallback. */
    var rebrickableKey: String
        get() = prefs.getString("rebrickable", "").orEmpty()
        set(v) = prefs.edit().putString("rebrickable", v.trim()).apply()

    private val effectiveKey get() = rebrickableKey.ifBlank { BuildConfig.REBRICKABLE_KEY }

    /** The user's name; BrickCraft shows the collection as "<name>'s collection". */
    var userName: String
        get() = prefs.getString("user", "").orEmpty()
        set(v) = prefs.edit().putString("user", v).apply()

    /** How the collection is shown ("group_by_set" is what 0.4 and older remembered). */
    var collectionView: CollectionView
        get() = CollectionView.entries.firstOrNull { it.name == prefs.getString("collection_view", null) }
            ?: if (prefs.getBoolean("group_by_set", false)) CollectionView.Sets else CollectionView.All
        set(v) = prefs.edit().putString("collection_view", v.name).apply()

    var collectionSort: PartSort
        get() = PartSort.entries.firstOrNull { it.name == prefs.getString("collection_sort", null) } ?: PartSort.Number
        set(v) = prefs.edit().putString("collection_sort", v.name).apply()

    /** True once the user answered the first-launch question (download, key, or skip). */
    var setupDone: Boolean
        get() = prefs.getBoolean("setup_done", false)
        set(v) = prefs.edit().putBoolean("setup_done", v).apply()

    /** First launch: nothing chosen yet, no key (people upgrading from 0.2 with a key are not asked) and nothing downloaded. */
    val needsSetup get() = !setupDone && effectiveKey.isBlank() && !catalog.installed
}
