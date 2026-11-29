package com.example.data.local.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.local.db.DraftDao
import com.example.data.local.db.HistoryDao
import com.example.data.local.db.PackDao
import com.example.data.local.db.PackHistoryEntity
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerDao
import com.example.data.local.db.StickerItemEntity
import com.example.data.local.db.StickerPackEntity
import com.example.data.local.db.StudioDraftEntity
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.StickerType
import com.example.engine.MohPackIntelligence
import com.example.engine.MohQualityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class StickerRepository(
    private val packDao: PackDao,
    private val stickerDao: StickerDao,
    private val historyDao: HistoryDao,
    private val draftDao: DraftDao,
    private val fileStorage: LocalFileStorage,
    private val qualityEngine: MohQualityEngine
) {
    companion object {
        const val TRASH_RETENTION_MS = 24L * 60L * 60L * 1000L
    }

    val activePacks: Flow<List<PackWithStickers>> = packDao.observeActivePacksWithStickers()
    val trashPacks: Flow<List<PackWithStickers>> = packDao.observeTrashPacksWithStickers()
    val activeDraft: Flow<StudioDraftEntity?> = draftDao.observeActiveDraft()

    fun observePack(packId: String): Flow<PackWithStickers?> = packDao.observePackWithStickers(packId)

    fun observeHistory(packId: String): Flow<List<PackHistoryEntity>> = historyDao.observeHistoryForPack(packId)

    suspend fun getPackOnce(packId: String): PackWithStickers? = packDao.getPackWithStickersOnce(packId)

    suspend fun getAllActivePacksOnce(): List<PackWithStickers> = packDao.getAllActivePacksOnce()

    suspend fun getHistoryOnce(packId: String): List<PackHistoryEntity> = historyDao.getHistoryForPackOnce(packId)

    suspend fun createPack(
        name: String,
        author: String,
        sourceOrigin: String = "LOCAL",
        coverBitmap: Bitmap? = null
    ): StickerPackEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val packId = UUID.randomUUID().toString()
        var coverPath: String? = null
        var trayPath: String? = null

        if (coverBitmap != null) {
            val coverFile = fileStorage.createCoverFile(packId)
            qualityEngine.saveCoverPng(coverBitmap, coverFile)
            coverPath = coverFile.absolutePath

            val trayFile = fileStorage.createTrayIconFile(packId)
            qualityEngine.saveTrayIcon(coverBitmap, trayFile)
            trayPath = trayFile.absolutePath
        }

        val pack = StickerPackEntity(
            id = packId,
            name = name.trim().ifBlank { "Pack Sans Titre" },
            author = author.trim().ifBlank { "MOH HOUTAROU" },
            coverPath = coverPath,
            trayIconPath = trayPath,
            sourceOrigin = sourceOrigin,
            createdAt = now,
            updatedAt = now
        )
        packDao.insertPack(pack)
        recordHistorySnapshot(packId, "Création du pack « ${pack.name} »")
        pack
    }

    suspend fun updatePackInfo(
        packId: String,
        name: String,
        author: String,
        newCoverBitmap: Bitmap? = null,
        useFirstStickerAsCover: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val existing = packDao.getPackWithStickersOnce(packId) ?: return@withContext
        val now = System.currentTimeMillis()
        var coverPath = existing.pack.coverPath
        var trayPath = existing.pack.trayIconPath

        val chosenBitmap = when {
            newCoverBitmap != null -> newCoverBitmap
            useFirstStickerAsCover -> {
                val first = existing.orderedStickers.firstOrNull { File(it.filePath).exists() }
                first?.let { BitmapFactory.decodeFile(it.filePath) }
            }
            else -> null
        }

        if (chosenBitmap != null) {
            val coverFile = fileStorage.createCoverFile(packId)
            qualityEngine.saveCoverPng(chosenBitmap, coverFile)
            coverPath = coverFile.absolutePath

            val trayFile = fileStorage.createTrayIconFile(packId)
            qualityEngine.saveTrayIcon(chosenBitmap, trayFile)
            trayPath = trayFile.absolutePath
        }

        val updated = existing.pack.copy(
            name = name.trim().ifBlank { existing.pack.name },
            author = author.trim().ifBlank { existing.pack.author },
            coverPath = coverPath,
            trayIconPath = trayPath,
            updatedAt = now
        )
        packDao.updatePack(updated)
        recordHistorySnapshot(packId, "Mise à jour des informations du pack")
    }

    suspend fun addStickerToPack(
        packId: String,
        stickerFile: File,
        sourceOriginalFile: File?,
        audioFile: File? = null,
        type: StickerType,
        emojis: String = "🌹",
        width: Int = 512,
        height: Int = 512,
        formatLabel: String = "WEBP",
        editRecipeJson: String? = null,
        historyMessage: String = "Ajout d'un sticker"
    ): StickerItemEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val stickerId = UUID.randomUUID().toString()
        val ext = stickerFile.extension.ifBlank { "webp" }
        val finalStickerFile = fileStorage.createStickerFile(packId, stickerId, ext)
        if (stickerFile.absolutePath != finalStickerFile.absolutePath) {
            fileStorage.copyFileSafe(stickerFile, finalStickerFile)
        }

        val finalOriginalPath = sourceOriginalFile?.let { orig ->
            if (orig.parentFile?.absolutePath == fileStorage.originalsRoot.absolutePath) {
                orig.absolutePath
            } else {
                val destOrig = fileStorage.createOriginalFile(stickerId, orig.extension.ifBlank { "png" })
                fileStorage.copyFileSafe(orig, destOrig)?.absolutePath
            }
        }

        val finalAudioPath = audioFile?.let { audio ->
            val destAudio = fileStorage.createAudioFile(stickerId, audio.extension.ifBlank { "m4a" })
            if (audio.absolutePath != destAudio.absolutePath) {
                fileStorage.copyFileSafe(audio, destAudio)?.absolutePath
            } else audio.absolutePath
        }

        val sha = fileStorage.computeSha256(finalStickerFile)
        val dHash = BitmapFactory.decodeFile(finalStickerFile.absolutePath)?.let { bmp ->
            MohPackIntelligence.computeDHash(bmp).also { bmp.recycle() }
        } ?: 0L

        val orderIndex = stickerDao.getNextOrderIndex(packId)
        val item = StickerItemEntity(
            id = stickerId,
            packId = packId,
            filePath = finalStickerFile.absolutePath,
            sourcePath = finalOriginalPath,
            audioPath = finalAudioPath,
            type = type,
            emojis = emojis,
            width = width,
            height = height,
            fileSizeBytes = finalStickerFile.length(),
            sha256Hash = sha,
            dHash = dHash,
            formatLabel = formatLabel,
            orderIndex = orderIndex,
            editRecipeJson = editRecipeJson,
            createdAt = now,
            updatedAt = now
        )
        stickerDao.insertSticker(item)
        ensurePackHasTrayAndCover(packId, finalStickerFile)
        touchPack(packId, now)
        recordHistorySnapshot(packId, historyMessage)
        item
    }

    suspend fun updateExistingSticker(
        stickerId: String,
        newStickerFile: File,
        newType: StickerType? = null,
        editRecipeJson: String? = null,
        historyMessage: String = "Modification d'un sticker"
    ): StickerItemEntity? = withContext(Dispatchers.IO) {
        val existing = stickerDao.getStickerById(stickerId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val destFile = File(existing.filePath)
        if (newStickerFile.absolutePath != destFile.absolutePath) {
            fileStorage.copyFileSafe(newStickerFile, destFile)
        }
        val sha = fileStorage.computeSha256(destFile)
        val dHash = BitmapFactory.decodeFile(destFile.absolutePath)?.let { bmp ->
            MohPackIntelligence.computeDHash(bmp).also { bmp.recycle() }
        } ?: existing.dHash

        val updated = existing.copy(
            type = newType ?: existing.type,
            fileSizeBytes = destFile.length(),
            sha256Hash = sha,
            dHash = dHash,
            editRecipeJson = editRecipeJson ?: existing.editRecipeJson,
            updatedAt = now
        )
        stickerDao.updateSticker(updated)
        touchPack(existing.packId, now)
        recordHistorySnapshot(existing.packId, historyMessage)
        updated
    }

    suspend fun removeSticker(stickerId: String, recordHistory: Boolean = true) = withContext(Dispatchers.IO) {
        val sticker = stickerDao.getStickerById(stickerId) ?: return@withContext
        stickerDao.deleteStickerById(stickerId)
        touchPack(sticker.packId, System.currentTimeMillis())
        if (recordHistory) {
            recordHistorySnapshot(sticker.packId, "Suppression d'un sticker")
        }
    }

    suspend fun removeStickersBulk(packId: String, stickerIds: List<String>, summary: String) =
        withContext(Dispatchers.IO) {
            stickerIds.forEach { stickerDao.deleteStickerById(it) }
            touchPack(packId, System.currentTimeMillis())
            recordHistorySnapshot(packId, summary)
        }

    suspend fun movePackToTrash(packId: String) = withContext(Dispatchers.IO) {
        packDao.moveToTrash(packId, System.currentTimeMillis())
    }

    suspend fun restorePackFromTrash(packId: String) = withContext(Dispatchers.IO) {
        packDao.restoreFromTrash(packId, System.currentTimeMillis())
    }

    suspend fun deletePackPermanently(packId: String) = withContext(Dispatchers.IO) {
        val historyEntries = historyDao.getHistoryForPackOnce(packId)
        historyEntries.forEach { fileStorage.deleteHistoryAssets(it.id) }
        fileStorage.deletePackAssets(packId)
        packDao.deletePackPermanently(packId)
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        val trashPacks = packDao.getAllTrashPacksOnce()
        trashPacks.forEach { deletePackPermanently(it.id) }
    }

    suspend fun purgeExpiredTrash(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val cutoff = now - TRASH_RETENTION_MS
        val expired = packDao.getExpiredTrashPacks(cutoff)
        expired.forEach { deletePackPermanently(it.id) }
        expired.size
    }

    suspend fun recordHistorySnapshot(packId: String, summary: String) = withContext(Dispatchers.IO) {
        val packWithStickers = packDao.getPackWithStickersOnce(packId) ?: return@withContext
        val historyId = UUID.randomUUID().toString()
        val versionNumber = historyDao.getNextVersionNumber(packId)

        val snapshotJson = JSONObject().apply {
            put("name", packWithStickers.pack.name)
            put("author", packWithStickers.pack.author)
            put("coverBackup", fileStorage.backupToHistory(packWithStickers.pack.coverPath, historyId, "cover") ?: "")
            put("trayBackup", fileStorage.backupToHistory(packWithStickers.pack.trayIconPath, historyId, "tray") ?: "")
            val arr = JSONArray()
            packWithStickers.orderedStickers.forEach { st ->
                val stickerBackup = fileStorage.backupToHistory(st.filePath, historyId, "st_${st.id}")
                val audioBackup = fileStorage.backupToHistory(st.audioPath, historyId, "au_${st.id}")
                arr.put(JSONObject().apply {
                    put("id", st.id)
                    put("filePath", st.filePath)
                    put("backupFilePath", stickerBackup ?: st.filePath)
                    put("sourcePath", st.sourcePath ?: "")
                    put("audioPath", st.audioPath ?: "")
                    put("backupAudioPath", audioBackup ?: "")
                    put("type", st.type.name)
                    put("emojis", st.emojis)
                    put("width", st.width)
                    put("height", st.height)
                    put("fileSizeBytes", st.fileSizeBytes)
                    put("sha256Hash", st.sha256Hash)
                    put("dHash", st.dHash)
                    put("formatLabel", st.formatLabel)
                    put("orderIndex", st.orderIndex)
                    put("editRecipeJson", st.editRecipeJson ?: "")
                    put("createdAt", st.createdAt)
                })
            }
            put("stickers", arr)
        }.toString()

        historyDao.insertHistory(
            PackHistoryEntity(
                id = historyId,
                packId = packId,
                versionNumber = versionNumber,
                summary = summary,
                snapshotJson = snapshotJson,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun restoreHistoryVersion(historyId: String): Boolean = withContext(Dispatchers.IO) {
        val history = historyDao.getHistoryById(historyId) ?: return@withContext false
        val currentPack = packDao.getPackWithStickersOnce(history.packId)?.pack ?: return@withContext false
        val json = JSONObject(history.snapshotJson)
        val now = System.currentTimeMillis()

        val restoredCover = json.optString("coverBackup").takeIf { it.isNotBlank() && File(it).exists() }?.let { bkp ->
            val dest = fileStorage.createCoverFile(currentPack.id)
            fileStorage.copyFileSafe(File(bkp), dest)?.absolutePath
        } ?: currentPack.coverPath

        val restoredTray = json.optString("trayBackup").takeIf { it.isNotBlank() && File(it).exists() }?.let { bkp ->
            val dest = fileStorage.createTrayIconFile(currentPack.id)
            fileStorage.copyFileSafe(File(bkp), dest)?.absolutePath
        } ?: currentPack.trayIconPath

        packDao.updatePack(
            currentPack.copy(
                name = json.optString("name", currentPack.name),
                author = json.optString("author", currentPack.author),
                coverPath = restoredCover,
                trayIconPath = restoredTray,
                updatedAt = now
            )
        )

        val stickersJson = json.optJSONArray("stickers") ?: JSONArray()
        val restoredStickers = buildList {
            for (i in 0 until stickersJson.length()) {
                val obj = stickersJson.getJSONObject(i)
                val stId = obj.getString("id")
                val backupPath = obj.optString("backupFilePath")
                val targetPath = obj.getString("filePath")
                if (backupPath.isNotBlank() && File(backupPath).exists()) {
                    fileStorage.copyFileSafe(File(backupPath), File(targetPath))
                }
                val backupAudio = obj.optString("backupAudioPath")
                val targetAudio = obj.optString("audioPath")
                if (backupAudio.isNotBlank() && targetAudio.isNotBlank() && File(backupAudio).exists()) {
                    fileStorage.copyFileSafe(File(backupAudio), File(targetAudio))
                }
                add(
                    StickerItemEntity(
                        id = stId,
                        packId = currentPack.id,
                        filePath = targetPath,
                        sourcePath = obj.optString("sourcePath").takeIf { it.isNotBlank() },
                        audioPath = targetAudio.takeIf { it.isNotBlank() },
                        type = StickerType.entries.find { it.name == obj.optString("type") } ?: StickerType.STATIC,
                        emojis = obj.optString("emojis", "🌹"),
                        width = obj.optInt("width", 512),
                        height = obj.optInt("height", 512),
                        fileSizeBytes = File(targetPath).takeIf { it.exists() }?.length()
                            ?: obj.optLong("fileSizeBytes", 0L),
                        sha256Hash = obj.optString("sha256Hash", ""),
                        dHash = obj.optLong("dHash", 0L),
                        formatLabel = obj.optString("formatLabel", "WEBP"),
                        orderIndex = obj.optInt("orderIndex", i),
                        editRecipeJson = obj.optString("editRecipeJson").takeIf { it.isNotBlank() },
                        createdAt = obj.optLong("createdAt", now),
                        updatedAt = now
                    )
                )
            }
        }
        stickerDao.deleteStickersForPack(currentPack.id)
        stickerDao.insertStickers(restoredStickers)
        recordHistorySnapshot(currentPack.id, "Restauration de la version v${history.versionNumber}")
        true
    }

    suspend fun deleteHistoryEntry(historyId: String) = withContext(Dispatchers.IO) {
        fileStorage.deleteHistoryAssets(historyId)
        historyDao.deleteHistoryById(historyId)
    }

    suspend fun saveAutoRecoveryDraft(
        mode: String,
        targetPackId: String?,
        editingStickerId: String?,
        sourceFilePath: String?,
        draftJson: String
    ) = withContext(Dispatchers.IO) {
        draftDao.saveDraft(
            StudioDraftEntity(
                id = "active_draft",
                mode = mode,
                targetPackId = targetPackId,
                editingStickerId = editingStickerId,
                sourceFilePath = sourceFilePath,
                draftJson = draftJson,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getAutoRecoveryDraftOnce(): StudioDraftEntity? = withContext(Dispatchers.IO) {
        draftDao.getActiveDraftOnce()
    }

    suspend fun clearAutoRecoveryDraft() = withContext(Dispatchers.IO) {
        draftDao.clearDraft()
    }

    suspend fun touchPack(packId: String, timestamp: Long = System.currentTimeMillis()) {
        val pack = packDao.getPackWithStickersOnce(packId)?.pack ?: return
        packDao.updatePack(pack.copy(updatedAt = timestamp))
    }

    private suspend fun ensurePackHasTrayAndCover(packId: String, stickerFile: File) {
        val pack = packDao.getPackWithStickersOnce(packId)?.pack ?: return
        if (pack.trayIconPath != null && File(pack.trayIconPath).exists() &&
            pack.coverPath != null && File(pack.coverPath).exists()
        ) return

        val bmp = BitmapFactory.decodeFile(stickerFile.absolutePath) ?: return
        var coverPath = pack.coverPath
        var trayPath = pack.trayIconPath
        if (coverPath == null || !File(coverPath).exists()) {
            val coverFile = fileStorage.createCoverFile(packId)
            qualityEngine.saveCoverPng(bmp, coverFile)
            coverPath = coverFile.absolutePath
        }
        if (trayPath == null || !File(trayPath).exists()) {
            val trayFile = fileStorage.createTrayIconFile(packId)
            qualityEngine.saveTrayIcon(bmp, trayFile)
            trayPath = trayFile.absolutePath
        }
        bmp.recycle()
        packDao.updatePack(pack.copy(coverPath = coverPath, trayIconPath = trayPath))
    }
}
