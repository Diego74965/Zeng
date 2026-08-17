package com.example.zeng.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [BlockedApp::class, BlockedWebsite::class, BlockSchedule::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class ZengDatabase : RoomDatabase() {

    abstract fun blockDao(): BlockDao

    companion object {
        @Volatile private var INSTANCE: ZengDatabase? = null

        fun getInstance(context: Context): ZengDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZengDatabase::class.java,
                    "zeng_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}