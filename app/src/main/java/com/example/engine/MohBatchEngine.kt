package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import com.example.data.local.db.StickerItemEntity
import com.example.data.local.repository.StickerRepository
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerEditRecipe
import com.example.domain.model.StickerFrameDecoration
import com.example.domain.model.StickerShapeMask
import com.example.domain.model.StickerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MohBatchEngine(
    private val context: Context,
    private val fileStorage: LocalFileStorage,
    private val qualityEngine: MohQualityEngine,
    private val repository: StickerRepository
) {

    data class BatchPreviewItem(
        val id: String,
        val originalFile: File,
        val previewBitmap: Bitmap
    )

    fun buildBatchCreatorPreviews(
        uris: List<Uri>,
        autoRemoveBg: Boolean,
        recipe: StickerEditRecipe
    ): List<BatchPreviewItem> {
        return uris.mapIndexedNotNull { idx, uri ->
            val tempId = "batch_${UUID.randomUUID()}_$idx"
            val origFile = fileStorage.copyUriToOriginal(uri, tempId, "png") ?: return@mapIndexedNotNull null
            val raw = BitmapFactory.decodeFile(origFile.absolutePath) ?: return@mapIndexedNotNull null
            val processed = applyRecipeToBitmap(raw, autoRemoveBg, recipe)
            raw.recycle()
            BatchPreviewItem(id = tempId, originalFile = origFile, previewBitmap = processed)
        }
    }

    suspend fun commitBatchCreator(
        targetPackId: String,
        previews: List<BatchPreviewItem>,
        qualityMode: QualityMode
    ): Int = withContext(Dispatchers.IO) {
        var added = 0
        for (item in previews) {
            val tempOut = fileStorage.createTempFile("batch_out", "webp")
            qualityEngine.encodeStaticStickerWebp(item.previewBitmap, tempOut, qualityMode)
            repository.addStickerToPack(
                packId = targetPackId,
                stickerFile = tempOut,
                sourceOriginalFile = item.originalFile,
                type = StickerType.STATIC,
                historyMessage = "Création par lot (${previews.size} stickers)"
            )
            tempOut.delete()
            added++
        }
        added
    }

    fun previewBatchEdit(
        stickers: List<StickerItemEntity>,
        autoRemoveBg: Boolean,
        recipe: StickerEditRecipe
    ): List<Pair<StickerItemEntity, Bitmap>> {
        return stickers.mapNotNull { st ->
            if (st.type.isAnimatedVisual) return@mapNotNull null
            val sourcePath = st.sourcePath?.takeIf { File(it).exists() } ?: st.filePath
            val raw = BitmapFactory.decodeFile(sourcePath) ?: return@mapNotNull null
            val edited = applyRecipeToBitmap(raw, autoRemoveBg, recipe)
            raw.recycle()
            st to edited
        }
    }

    suspend fun commitBatchEdit(
        editedPairs: List<Pair<StickerItemEntity, Bitmap>>,
        qualityMode: QualityMode
    ): Int = withContext(Dispatchers.IO) {
        var updatedCount = 0
        for ((sticker, bmp) in editedPairs) {
            val tempOut = fileStorage.createTempFile("batchedit", "webp")
            qualityEngine.encodeStaticStickerWebp(bmp, tempOut, qualityMode)
            repository.updateExistingSticker(
                stickerId = sticker.id,
                newStickerFile = tempOut,
                historyMessage = "Édition par lot appliquée (${editedPairs.size} stickers)"
            )
            tempOut.delete()
            updatedCount++
        }
        updatedCount
    }

    fun applyRecipeToBitmap(
        raw: Bitmap,
        autoRemoveBg: Boolean,
        recipe: StickerEditRecipe
    ): Bitmap {
        var current = qualityEngine.fitTo512Canvas(raw, paddingFraction = recipe.paddingFraction)
        if (autoRemoveBg) {
            val cutout = BackgroundCutoutProcessor.autoRemoveBackground(current)
            current.recycle()
            current = cutout
        }
        if (recipe.shapeMask != StickerShapeMask.NONE) {
            val masked = qualityEngine.applyShapeMask(current, recipe.shapeMask)
            current.recycle()
            current = masked
        }
        if (recipe.whiteOutlineWidthPx > 0f) {
            val outlined = qualityEngine.applyWhiteStickerContour(current, recipe.whiteOutlineWidthPx.toInt())
            current.recycle()
            current = outlined
        }
        if (recipe.frameDecoration != StickerFrameDecoration.NONE &&
            recipe.frameDecoration != StickerFrameDecoration.WHITE_CONTOUR
        ) {
            val decorated = qualityEngine.applyDecoration(current, recipe.frameDecoration)
            current.recycle()
            current = decorated
        }
        if (recipe.sharpenIntensity > 0.01f) {
            val sharpened = qualityEngine.applySharpen(current, recipe.sharpenIntensity)
            current.recycle()
            current = sharpened
        }
        recipe.watermarkText?.let { wm ->
            if (wm.text.isNotBlank()) {
                val canvas = Canvas(current)
                StickerTextRenderer.drawOverlaysOnCanvas(
                    context = context,
                    canvas = canvas,
                    width = 512,
                    height = 512,
                    drawStrokes = emptyList(),
                    textOverlays = listOf(wm),
                    animProgress = 1f
                )
            }
        }
        return current
    }
}
