package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PackDao {
    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observeActivePacksWithStickers(): Flow<List<PackWithStickers>>

    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun observeTrashPacksWithStickers(): Flow<List<PackWithStickers>>

    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE id = :packId")
    fun observePackWithStickers(packId: String): Flow<PackWithStickers?>

    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE id = :packId")
    suspend fun getPackWithStickersOnce(packId: String): PackWithStickers?

    @Transaction
    @Query("SELECT * FROM sticker_packs WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    suspend fun getAllActivePacksOnce(): List<PackWithStickers>

    @Query("SELECT * FROM sticker_packs WHERE isDeleted = 1 AND deletedAt IS NOT NULL AND deletedAt <= :cutoffTimestamp")
    suspend fun getExpiredTrashPacks(cutoffTimestamp: Long): List<StickerPackEntity>

    @Query("SELECT * FROM sticker_packs WHERE isDeleted = 1")
    suspend fun getAllTrashPacksOnce(): List<StickerPackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPack(pack: StickerPackEntity)

    @Update
    suspend fun updatePack(pack: StickerPackEntity)

    @Query("UPDATE sticker_packs SET isDeleted = 1, deletedAt = :deletedAt, updatedAt = :deletedAt WHERE id = :packId")
    suspend fun moveToTrash(packId: String, deletedAt: Long)

    @Query("UPDATE sticker_packs SET isDeleted = 0, deletedAt = NULL, updatedAt = :restoredAt WHERE id = :packId")
    suspend fun restoreFromTrash(packId: String, restoredAt: Long)

    @Query("DELETE FROM sticker_packs WHERE id = :packId")
    suspend fun deletePackPermanently(packId: String)
}

@Dao
interface StickerDao {
    @Query("SELECT * FROM sticker_items WHERE packId = :packId ORDER BY orderIndex ASC")
    suspend fun getStickersForPackOnce(packId: String): List<StickerItemEntity>

    @Query("SELECT * FROM sticker_items WHERE id = :stickerId")
    suspend fun getStickerById(stickerId: String): StickerItemEntity?

    @Query("SELECT COALESCE(MAX(orderIndex), -1) + 1 FROM sticker_items WHERE packId = :packId")
    suspend fun getNextOrderIndex(packId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSticker(sticker: StickerItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStickers(stickers: List<StickerItemEntity>)

    @Update
    suspend fun updateSticker(sticker: StickerItemEntity)

    @Query("DELETE FROM sticker_items WHERE id = :stickerId")
    suspend fun deleteStickerById(stickerId: String)

    @Query("DELETE FROM sticker_items WHERE packId = :packId")
    suspend fun deleteStickersForPack(packId: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM pack_history WHERE packId = :packId ORDER BY versionNumber DESC")
    fun observeHistoryForPack(packId: String): Flow<List<PackHistoryEntity>>

    @Query("SELECT * FROM pack_history WHERE packId = :packId ORDER BY versionNumber DESC")
    suspend fun getHistoryForPackOnce(packId: String): List<PackHistoryEntity>

    @Query("SELECT COALESCE(MAX(versionNumber), 0) + 1 FROM pack_history WHERE packId = :packId")
    suspend fun getNextVersionNumber(packId: String): Int

    @Query("SELECT * FROM pack_history WHERE id = :historyId")
    suspend fun getHistoryById(historyId: String): PackHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: PackHistoryEntity)

    @Query("DELETE FROM pack_history WHERE id = :historyId")
    suspend fun deleteHistoryById(historyId: String)
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM studio_drafts WHERE id = 'active_draft' LIMIT 1")
    fun observeActiveDraft(): Flow<StudioDraftEntity?>

    @Query("SELECT * FROM studio_drafts WHERE id = 'active_draft' LIMIT 1")
    suspend fun getActiveDraftOnce(): StudioDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: StudioDraftEntity)

    @Query("DELETE FROM studio_drafts WHERE id = 'active_draft'")
    suspend fun clearDraft()
}
