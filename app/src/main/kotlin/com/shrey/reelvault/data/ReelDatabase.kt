package com.shrey.reelvault.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Reel::class, Creator::class, Tag::class, ReelTag::class, Collection::class, CollectionReel::class, ReelSearch::class],
    version = 1,
    exportSchema = true,
)
abstract class ReelDatabase : RoomDatabase() {
    abstract fun dao(): ReelDao

    companion object {
        const val NAME = "reels.db"

        fun build(context: Context): ReelDatabase =
            Room.databaseBuilder(context, ReelDatabase::class.java, NAME)
                // Future schema changes ship real migrations (PRD 17); never destructive.
                .build()
    }
}
