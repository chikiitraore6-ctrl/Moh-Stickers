package com.example.engine

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import com.example.data.local.db.PackWithStickers
import com.example.domain.model.StickerType
import com.example.domain.model.WhatsAppComplianceResult
import java.io.File

object WhatsAppStickerBridge {

    private const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    private const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    private const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"
    private const val ACTION_ENABLE_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"

    fun validateForWhatsApp(packWithStickers: PackWithStickers): WhatsAppComplianceResult {
        val issues = mutableListOf<String>()
        val stickers = packWithStickers.orderedStickers

        if (stickers.size < 3) {
            issues.add("WhatsApp exige au minimum 3 stickers par pack (actuellement ${stickers.size}).")
        }
        if (stickers.size > 30) {
            issues.add("WhatsApp limite les packs à 30 stickers maximum (actuellement ${stickers.size}).")
        }

        val soundCount = stickers.count { it.type == StickerType.SOUND_CLIP }
        if (soundCount > 0) {
            issues.add("$soundCount création(s) sonore(s) détectée(s) : WhatsApp n'accepte pas les stickers audio.")
        }

        val animatedCount = stickers.count { it.type.isAnimatedVisual }
        val staticCount = stickers.count { it.type == StickerType.STATIC }
        if (animatedCount > 0 && staticCount > 0) {
            issues.add("WhatsApp interdit de mélanger stickers statiques et animés dans un même pack.")
        }

        val isAnimatedPack = animatedCount > 0
        val trayPath = packWithStickers.pack.trayIconPath
        if (trayPath.isNullOrBlank() || !File(trayPath).exists()) {
            issues.add("Icône de tiroir (96×96 PNG) manquante.")
        } else if (File(trayPath).length() > 50_000) {
            issues.add("L'icône de tiroir dépasse 50 Ko.")
        }

        stickers.forEachIndexed { idx, st ->
            if (st.type == StickerType.SOUND_CLIP) return@forEachIndexed
            val file = File(st.filePath)
            if (!file.exists()) {
                issues.add("Sticker #${idx + 1} : fichier manquant sur l'appareil.")
                return@forEachIndexed
            }
            val info = AnimatedWebpMuxer.inspectWebp(file)
            if (!info.isValidWebp) {
                issues.add("Sticker #${idx + 1} : format WEBP invalide.")
            } else {
                if (info.width != 512 || info.height != 512) {
                    issues.add("Sticker #${idx + 1} : dimensions ${info.width}×${info.height} (512×512 requis).")
                }
                if (isAnimatedPack) {
                    if (info.fileSizeBytes > 500_000) {
                        issues.add("Sticker animé #${idx + 1} : ${info.fileSizeBytes / 1024} Ko (max 500 Ko).")
                    }
                    if (info.totalDurationMs > 10_000) {
                        issues.add("Sticker animé #${idx + 1} : durée > 10s.")
                    }
                } else if (info.fileSizeBytes > 100_000) {
                    issues.add("Sticker statique #${idx + 1} : ${info.fileSizeBytes / 1024} Ko (max 100 Ko).")
                }
            }
        }

        return WhatsAppComplianceResult(
            isCompatible = issues.isEmpty(),
            issues = issues,
            stickerCount = stickers.size,
            isAnimatedPack = isAnimatedPack
        )
    }

    fun sendPackToWhatsApp(context: Context, packWithStickers: PackWithStickers): Result<String> {
        val compliance = validateForWhatsApp(packWithStickers)
        if (!compliance.isCompatible) {
            return Result.failure(IllegalStateException(compliance.issues.first()))
        }
        val authority = "${context.packageName}.provider.whatsapp"
        val intent = Intent(ACTION_ENABLE_PACK).apply {
            putExtra(EXTRA_STICKER_PACK_ID, packWithStickers.pack.id)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, authority)
            putExtra(EXTRA_STICKER_PACK_NAME, packWithStickers.pack.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            Result.success("Pack transmis à WhatsApp.")
        } catch (_: ActivityNotFoundException) {
            Result.failure(
                IllegalStateException("WhatsApp n'est pas installé sur cet appareil. Vous pouvez néanmoins exporter le pack en ZIP.")
            )
        }
    }
}
