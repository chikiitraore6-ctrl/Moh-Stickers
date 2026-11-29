package com.example.engine

import android.graphics.Bitmap
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerItemEntity
import com.example.data.local.db.StickerPackEntity
import com.example.data.local.repository.StickerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MohPackMerger(
    private val repository: StickerRepository
) {

    /**
     * Merges selected stickers from multiple source packs into a brand new pack.
     * Source packs and their original files are never modified.
     */
    suspend fun mergePacks(
        sourcePacks: List<PackWithStickers>,
        selectedStickerIds: Set<String>,
        newName: String,
        newAuthor: String,
        coverBitmap: Bitmap?,
        deduplicateAutomatically: Boolean
    ): StickerPackEntity = withContext(Dispatchers.IO) {
        val candidateStickers: List<StickerItemEntity> = sourcePacks
            .flatMap { it.orderedStickers }
            .filter { it.id in selectedStickerIds }

        val finalStickers = if (deduplicateAutomatically) {
            MohPackIntelligence.filterUniqueStickers(candidateStickers)
        } else {
            candidateStickers
        }

        val mergedPack = repository.createPack(
            name = newName,
            author = newAuthor,
            sourceOrigin = "MERGED",
            coverBitmap = coverBitmap
        )

        finalStickers.forEach { st ->
            val file = File(st.filePath)
            if (file.exists()) {
                repository.addStickerToPack(
                    packId = mergedPack.id,
                    stickerFile = file,
                    sourceOriginalFile = st.sourcePath?.let { File(it) }?.takeIf { it.exists() },
                    audioFile = st.audioPath?.let { File(it) }?.takeIf { it.exists() },
                    type = st.type,
                    emojis = st.emojis,
                    width = st.width,
                    height = st.height,
                    formatLabel = st.formatLabel,
                    editRecipeJson = st.editRecipeJson,
                    historyMessage = "Fusion depuis ${sourcePacks.size} packs"
                )
            }
        }
        mergedPack
    }
}
