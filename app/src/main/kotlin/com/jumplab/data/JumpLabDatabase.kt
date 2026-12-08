package com.jumplab.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WorkoutSessionEntity::class,
        JumpEventEntity::class,
        UserCalibrationEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class JumpLabDatabase : RoomDatabase() {

    abstract fun dao(): JumpLabDao

    companion object {
        private const val DB_NAME = "jumplab_watch.db"

        @Volatile
        private var instance: JumpLabDatabase? = null

        fun getInstance(context: Context): JumpLabDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    JumpLabDatabase::class.java,
                    DB_NAME,
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
    }
}
