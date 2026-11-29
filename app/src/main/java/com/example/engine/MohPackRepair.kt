package com.example.engine

import android.graphics.BitmapFactory
import com.example.data.local.db.PackDao
import com.example.data.local.db.StickerDao
import com.example.data.local.repository.StickerRepository
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.QualityMode
import com.example.domain.model.RepairEntry
import com.example.domain.model.RepairReport
import com.example.domain.model.StickerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MohPackRepair(
    private val packDao: PackDao,
    private val stickerDao: StickerDao,
    private val fileStorage: LocalFileStorage,
    private val qualityEngine: MohQualityEngine,
    private val repository: StickerRepository
) {

    suspend fun auditAndRepairAll(autoFix: Boolean = true): RepairReport = withContext(Dispatchers.IO) {
        val packs = packDao.getAllActivePacksOnce()
        val entries = mutableListOf<RepairEntry>()
        var totalStickers = 0
        var repairedCount = 0
        var unrecoverableCount = 0

        for (packWithStickers in packs) {
            val pack = packWithStickers.pack
            val stickers = packWithStickers.orderedStickers
            totalStickers += stickers.size
            var packRepaired = false

            // 1. Check Tray Icon & Cover
            val trayMissing = pack.trayIconPath.isNullOrBlank() || !File(pack.trayIconPath).exists()
            val coverMissing = pack.coverPath.isNullOrBlank() || !File(pack.coverPath).exists()
            if ((trayMissing || coverMissing) && stickers.isNotEmpty()) {
                val firstValid = stickers.firstOrNull { File(it.filePath).exists() }
                val bmp = firstValid?.let { BitmapFactory.decodeFile(it.filePath) }
                if (bmp != null && autoFix) {
                    var newCover = pack.coverPath
                    var newTray = pack.trayIconPath
                    if (coverMissing) {
                        val cf = fileStorage.createCoverFile(pack.id)
                        qualityEngine.saveCoverPng(bmp, cf)
                        newCover = cf.absolutePath
                    }
                    if (trayMissing) {
                        val tf = fileStorage.createTrayIconFile(pack.id)
                        qualityEngine.saveTrayIcon(bmp, tf)
                        newTray = tf.absolutePath
                    }
                    bmp.recycle()
                    packDao.updatePack(pack.copy(coverPath = newCover, trayIconPath = newTray))
                    repairedCount++
                    packRepaired = true
                    entries.add(
                        RepairEntry(
                            packId = pack.id,
                            packName = pack.name,
                            stickerId = null,
                            issue = "Icône de tiroir ou couverture manquante",
                            repaired = true,
                            detail = "Régénérée automatiquement à partir du premier sticker valide."
                        )
                    )
                } else if (trayMissing || coverMissing) {
                    unrecoverableCount++
                    entries.add(
                        RepairEntry(
                            packId = pack.id,
                            packName = pack.name,
                            stickerId = null,
                            issue = "Icône de tiroir ou couverture manquante",
                            repaired = false,
                            detail = "Aucun sticker valide disponible pour régénérer l'aperçu."
                        )
                    )
                }
            }

            // 2. Check every sticker file & WhatsApp size/dimension integrity
            for (st in stickers) {
                val file = File(st.filePath)
                val sourceFile = st.sourcePath?.let { File(it) }
                val webpInfo = if (file.exists()) AnimatedWebpMuxer.inspectWebp(file) else null

                if (!file.exists() || webpInfo == null || !webpInfo.isValidWebp) {
                    // Attempt recovery from preserved original
                    if (autoFix && sourceFile != null && sourceFile.exists()) {
                        val origBmp = BitmapFactory.decodeFile(sourceFile.absolutePath)
                        if (origBmp != null) {
                            val normalized = qualityEngine.fitTo512Canvas(origBmp)
                            val newSize = qualityEngine.encodeStaticStickerWebp(normalized, file, QualityMode.MAX_QUALITY)
                            origBmp.recycle()
                            normalized.recycle()
                            val newSha = fileStorage.computeSha256(file)
                            stickerDao.updateSticker(
                                st.copy(
                                    width = 512,
                                    height = 512,
                                    fileSizeBytes = newSize,
                                    sha256Hash = newSha,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            repairedCount++
                            packRepaired = true
                            entries.add(
                                RepairEntry(
                                    packId = pack.id,
                                    packName = pack.name,
                                    stickerId = st.id,
                                    issue = "Fichier sticker manquant ou corrompu",
                                    repaired = true,
                                    detail = "Reconstruit proprement depuis le fichier original préservé."
                                )
                            )
                            continue
                        }
                    }
                    unrecoverableCount++
                    entries.add(
                        RepairEntry(
                            packId = pack.id,
                            packName = pack.name,
                            stickerId = st.id,
                            issue = "Fichier sticker introuvable ou illisible",
                            repaired = false,
                            detail = "Irrécupérable : ni le sticker ni le fichier source original ne sont présents sur l'appareil."
                        )
                    )
                    continue
                }

                // Check 512x512 compliance or audio link
                if (st.type == StickerType.STATIC && (webpInfo.width != 512 || webpInfo.height != 512 || webpInfo.fileSizeBytes > 100_000)) {
                    if (autoFix) {
                        val bmp = BitmapFactory.decodeFile(file.absolutePath)
                        if (bmp != null) {
                            val normalized = qualityEngine.fitTo512Canvas(bmp)
                            val newSize = qualityEngine.encodeStaticStickerWebp(normalized, file, QualityMode.MAX_QUALITY)
                            bmp.recycle()
                            normalized.recycle()
                            stickerDao.updateSticker(
                                st.copy(
                                    width = 512,
                                    height = 512,
                                    fileSizeBytes = newSize,
                                    sha256Hash = fileStorage.computeSha256(file),
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            repairedCount++
                            packRepaired = true
                            entries.add(
                                RepairEntry(
                                    packId = pack.id,
                                    packName = pack.name,
                                    stickerId = st.id,
                                    issue = "Dimensions ou poids hors norme WhatsApp (${webpInfo.width}×${webpInfo.height}, ${webpInfo.fileSizeBytes / 1024} Ko)",
                                    repaired = true,
                                    detail = "Normalisé en 512×512 (${newSize / 1024} Ko)."
                                )
                            )
                        }
                    }
                }

                if (st.type == StickerType.SOUND_CLIP) {
                    val audioMissing = st.audioPath.isNullOrBlank() || !File(st.audioPath).exists()
                    if (audioMissing) {
                        unrecoverableCount++
                        entries.add(
                            RepairEntry(
                                packId = pack.id,
                                packName = pack.name,
                                stickerId = st.id,
                                issue = "Piste audio associée manquante",
                                repaired = false,
                                detail = "Le fichier audio local est introuvable ; la vignette visuelle reste conservée."
                            )
                        )
                    }
                }
            }

            if (packRepaired) {
                repository.recordHistorySnapshot(pack.id, "Réparation automatique MOH Pack Repair")
            }
        }

        RepairReport(
            scannedPacks = packs.size,
            scannedStickers = totalStickers,
            repairedCount = repairedCount,
            unrecoverableCount = unrecoverableCount,
            entries = entries
        )
    }
}
