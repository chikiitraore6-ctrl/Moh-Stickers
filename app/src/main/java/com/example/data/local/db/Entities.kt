package com.example.data.local.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.domain.model.StickerType

@Entity(tableName = "sticker_packs")
data class StickerPackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val author: String,
    val coverPath: String?,
    val trayIconPath: String?,
    val sourceOrigin: String = "LOCAL",
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null
)

@Entity(
    tableName = "sticker_items",
    foreignKeys = [
        ForeignKey(
            entity = StickerPackEntity::class,
            parentColumns = ["id"],
            childColumns = ["packId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("packId")]
)
data class StickerItemEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val filePath: String,
    val sourcePath: String?,
    val audioPath: String? = null,
    val type: StickerType,
    val emojis: String = "🌹",
    val width: Int = 512,
    val height: Int = 512,
    val fileSizeBytes: Long = 0L,
    val sha256Hash: String = "",
    val dHash: Long = 0L,
    val formatLabel: String = "WEBP",
    val orderIndex: Int = 0,
    val editRecipeJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "pack_history",
    foreignKeys = [
        ForeignKey(
            entity = StickerPackEntity::class,
            parentColumns = ["id"],
            childColumns = ["packId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("packId")]
)
data class PackHistoryEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val versionNumber: Int,
    val summary: String,
    val snapshotJson: String,
    val createdAt: Long
)

@Entity(tableName = "studio_drafts")
data class StudioDraftEntity(
    @PrimaryKey val id: String = "active_draft",
    val mode: String,
    val targetPackId: String?,
    val editingStickerId: String?,
    val sourceFilePath: String?,
    val draftJson: String,
    val updatedAt: Long
)

data class PackWithStickers(
    @Embedded val pack: StickerPackEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "packId"
    )
    val stickers: List<StickerItemEntity>
) {
    val orderedStickers: List<StickerItemEntity>
        get() = stickers.sortedBy { it.orderIndex }
}
