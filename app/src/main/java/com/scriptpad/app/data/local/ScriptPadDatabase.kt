package com.scriptpad.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.scriptpad.app.data.model.ElementType

class ScriptPadConverters {
    @TypeConverter
    fun fromElementType(type: ElementType): String = type.name

    @TypeConverter
    fun toElementType(value: String): ElementType =
        runCatching { ElementType.valueOf(value) }.getOrDefault(ElementType.ACTION)
}

@Database(
    entities = [ScreenplayEntity::class, ScriptElementEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(ScriptPadConverters::class)
abstract class ScriptPadDatabase : RoomDatabase() {
    abstract fun screenplayDao(): ScreenplayDao

    companion object {
        @Volatile
        private var INSTANCE: ScriptPadDatabase? = null

        fun getInstance(context: Context): ScriptPadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScriptPadDatabase::class.java,
                    "scriptpad_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
