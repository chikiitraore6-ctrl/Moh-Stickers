package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.domain.model.StickerType

class MohConverters {
    @TypeConverter
    fun fromStickerType(type: StickerType): String = type.name

    @TypeConverter
    fun toStickerType(raw: String): StickerType =
        StickerType.entries.find { it.name == raw } ?: StickerType.STATIC
}

@Database(
    entities = [
        StickerPackEntity::class,
        StickerItemEntity::class,
        PackHistoryEntity::class,
        StudioDraftEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(MohConverters::class)
abstract class MohStickerDatabase : RoomDatabase() {
    abstract fun packDao(): PackDao
    abstract fun stickerDao(): StickerDao
    abstract fun historyDao(): HistoryDao
    abstract fun draftDao(): DraftDao

    companion object {
        @Volatile
        private var INSTANCE: MohStickerDatabase? = null

        fun getInstance(context: Context): MohStickerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MohStickerDatabase::class.java,
                    "moh_sticker_maker.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
