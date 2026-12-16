package io.github.pdjm.pplayer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChannelEntity::class,
        CategoryEntity::class,
        FavoriteEntity::class,
        PinnedCategoryEntity::class,
        ProgramEntity::class,
    ],
    // The schema is in app/schemas (CI fails when the generated one is not committed)
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun channels(): ChannelDao
    abstract fun categories(): CategoryDao
    abstract fun prefs(): PrefsDao
    abstract fun programs(): ProgramDao

    companion object {
        const val NAME = "pplayer.db"

        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .build()
    }
}
