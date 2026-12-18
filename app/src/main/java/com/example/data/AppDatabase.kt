package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class PresetConverters {
    @TypeConverter
    fun fromPresetStyle(style: PresetStyle): String = style.name

    @TypeConverter
    fun toPresetStyle(name: String): PresetStyle =
        runCatching { PresetStyle.valueOf(name) }.getOrDefault(PresetStyle.FREE_FIRE_PC_EMULATOR)
}

@Database(entities = [GameKeyProfile::class], version = 1, exportSchema = false)
@TypeConverters(PresetConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun gameProfileDao(): GameProfileDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "firekey_tv_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
