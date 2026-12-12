package org.opentune.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local-only storage for custom tunings, tuning history and favourites.
 *
 * The file lives in the app's private storage, is excluded from cloud backup and device transfer
 * (see `data_extraction_rules.xml`), and is never read by anything outside the app. There is
 * deliberately no `fallbackToDestructiveMigration()`: a schema change must ship with a real
 * migration, so users never silently lose their custom tunings.
 */
@Database(
    entities = [CustomTuningEntity::class, HistoryEntity::class, FavoriteEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class OpenTuneDatabase : RoomDatabase() {
    abstract fun customTunings(): CustomTuningDao
    abstract fun history(): HistoryDao
    abstract fun favorites(): FavoriteDao

    companion object {
        fun create(context: Context): OpenTuneDatabase =
            Room.databaseBuilder(context.applicationContext, OpenTuneDatabase::class.java, "opentune.db").build()
    }
}
