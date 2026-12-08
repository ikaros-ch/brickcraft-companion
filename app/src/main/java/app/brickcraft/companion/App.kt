package app.brickcraft.companion

import android.app.Application
import androidx.room.Room
import app.brickcraft.companion.data.AppDatabase
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.net.BrickognizeClient
import app.brickcraft.companion.net.RebrickableClient

/** Process-wide singletons: one database, one client per service. */
class App : Application() {
    val repo by lazy { CollectionRepository(Room.databaseBuilder(this, AppDatabase::class.java, "collection.db").build().dao()) }
    val brickognize by lazy { BrickognizeClient() }
    val rebrickable by lazy { RebrickableClient(BuildConfig.REBRICKABLE_KEY) }
}
