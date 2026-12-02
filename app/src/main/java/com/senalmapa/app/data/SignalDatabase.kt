package com.senalmapa.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SignalPointEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SignalDatabase : RoomDatabase() {
    abstract fun signalPointDao(): SignalPointDao

    companion object {
        @Volatile private var INSTANCE: SignalDatabase? = null

        fun getInstance(context: Context): SignalDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SignalDatabase::class.java,
                    "senalmapa.db"
                ).build().also { INSTANCE = it }
            }
    }
}
