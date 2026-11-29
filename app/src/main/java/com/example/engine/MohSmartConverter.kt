package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.ConversionReport
import com.example.domain.model.ConversionSeverity
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerType
import java.io.File
import java.util.UUID

class MohSmartConverter(
    private val context: Context,
    private val fileStorage: LocalFileStorage,
    private val qualityEngine: MohQualityEngine
) {

    fun inspectAndConvertUri(
        uri: Uri,
        displayName: String,
        targetPackId: String,
        qualityMode: QualityMode = QualityMode.MAX_QUALITY
    ): ConversionReport {
        val tempId = UUID.randomUUID().toString()
        val copied = fileStorage.copyUriToOriginal(uri, tempId, guessExtension(displayName))
            ?: return ConversionReport(
                sourceName = displayName,
                detectedFormat = "Inconnu",
                targetFormat = "Aucun",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Impossible de lire le fichier sélectionné depuis le stockage."
            )
        return inspectAndConvertFile(copied, displayName, targetPackId, qualityMode)
    }

    fun inspectAndConvertFile(
        sourceFile: File,
        displayName: String = sourceFile.name,
        targetPackId: String,
        qualityMode: QualityMode = QualityMode.MAX_QUALITY
    ): ConversionReport {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return ConversionReport(
                sourceName = displayName,
                detectedFormat = "Vide",
                targetFormat = "Aucun",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Fichier introuvable ou vide."
            )
        }

        val header = readMagicBytes(sourceFile, 16)
        val detected = detectFormat(header, displayName)

        return when (detected) {
            "TGS" -> ConversionReport(
                sourceName = displayName,
                detectedFormat = "TGS (Lottie Telegram)",
                targetFormat = "WEBP Animé",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Format vectoriel .tgs Telegram détecté : la rastérisation vectorielle Lottie complète nécessite un moteur Lottie dédié non embarqué hors ligne."
            )
            "WEBP" -> handleWebp(sourceFile, displayName, targetPackId, qualityMode)
            "GIF" -> handleGif(sourceFile, displayName, targetPackId, qualityMode)
            "PNG", "JPEG", "BMP", "HEIF" -> handleStaticImage(sourceFile, displayName, detected, targetPackId, qualityMode)
            "MP4", "WEBM", "VIDEO" -> handleVideo(sourceFile, displayName, detected, targetPackId, qualityMode)
            "M4A", "MP3", "WAV", "OGG" -> handleAudio(sourceFile, displayName, detected, targetPackId)
            else -> ConversionReport(
                sourceName = displayName,
                detectedFormat = detected,
                targetFormat = "Aucun",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Format '$detected' non pris en charge pour la conversion en sticker."
            )
        }
    }

    private fun handleWebp(
        sourceFile: File,
        displayName: String,
        targetPackId: String,
        qualityMode: QualityMode
    ): ConversionReport {
        val info = AnimatedWebpMuxer.inspectWebp(sourceFile)
        if (!info.isValidWebp) {
            return ConversionReport(
                sourceName = displayName,
                detectedFormat = "WEBP corrompu",
                targetFormat = "WEBP 512×512",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "En-tête WEBP invalide ou fichier endommagé."
            )
        }
        val stickerId = UUID.randomUUID().toString()
        val destFile = fileStorage.createStickerFile(targetPackId, stickerId, "webp")

        if (info.isAnimated) {
            val isAlreadyCompliant = info.width == 512 && info.height == 512 &&
                info.fileSizeBytes <= qualityMode.maxAnimatedBytes && info.totalDurationMs <= 10_000
            if (isAlreadyCompliant) {
                fileStorage.copyFileSafe(sourceFile, destFile)
                return ConversionReport(
                    sourceName = displayName,
                    detectedFormat = "WEBP Animé (${info.width}×${info.height}, ${info.frameCount} trames)",
                    targetFormat = "WEBP Animé 512×512",
                    severity = ConversionSeverity.READY,
                    message = "Sticker animé déjà conforme WhatsApp.",
                    outputFilePath = destFile.absolutePath,
                    sourceBackupPath = sourceFile.absolutePath,
                    stickerType = StickerType.ANIMATED_WEBP,
                    fileSizeBytes = destFile.length()
                )
            }
            // Re-decode animated frames on API 28+ or resize static fallback
            val frames = extractFramesWithImageDecoder(sourceFile)
            if (frames.isNotEmpty()) {
                val frameDur = if (info.frameCount > 0 && info.totalDurationMs > 0) {
                    (info.totalDurationMs / info.frameCount).coerceIn(40, 500)
                } else 90
                val size = qualityEngine.encodeAnimatedStickerWebp(frames, frameDur, destFile, qualityMode)
                frames.forEach { it.recycle() }
                return ConversionReport(
                    sourceName = displayName,
                    detectedFormat = "WEBP Animé (${info.width}×${info.height})",
                    targetFormat = "WEBP Animé 512×512",
                    severity = ConversionSeverity.CONVERTED,
                    message = "Redimensionné et optimisé à 512×512 (${size / 1024} Ko).",
                    outputFilePath = destFile.absolutePath,
                    sourceBackupPath = sourceFile.absolutePath,
                    stickerType = StickerType.ANIMATED_WEBP,
                    fileSizeBytes = size
                )
            }
            return ConversionReport(
                sourceName = displayName,
                detectedFormat = "WEBP Animé (${info.width}×${info.height})",
                targetFormat = "WEBP Animé 512×512",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Ce WebP animé dépasse les limites WhatsApp (${info.width}×${info.height}, ${info.fileSizeBytes / 1024} Ko) et ne peut être redimensionné sur cette version Android."
            )
        }

        // Static WEBP
        val bmp = BitmapFactory.decodeFile(sourceFile.absolutePath)
            ?: return ConversionReport(
                sourceName = displayName,
                detectedFormat = "WEBP",
                targetFormat = "WEBP 512×512",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Décodage impossible du fichier WEBP."
            )
        val normalized = qualityEngine.fitTo512Canvas(bmp)
        val sharpened = qualityEngine.applySharpen(normalized, 0.15f)
        val size = qualityEngine.encodeStaticStickerWebp(sharpened, destFile, qualityMode)
        bmp.recycle()
        normalized.recycle()
        sharpened.recycle()

        val wasExact = info.width == 512 && info.height == 512 && info.fileSizeBytes <= 100_000
        return ConversionReport(
            sourceName = displayName,
            detectedFormat = "WEBP Statique (${info.width}×${info.height})",
            targetFormat = "WEBP 512×512",
            severity = if (wasExact) ConversionSeverity.READY else ConversionSeverity.CONVERTED,
            message = if (wasExact) "Sticker déjà conforme (${size / 1024} Ko)." else "Converti en 512×512 (${size / 1024} Ko).",
            outputFilePath = destFile.absolutePath,
            sourceBackupPath = sourceFile.absolutePath,
            stickerType = StickerType.STATIC,
            fileSizeBytes = size
        )
    }

    private fun handleStaticImage(
        sourceFile: File,
        displayName: String,
        detected: String,
        targetPackId: String,
        qualityMode: QualityMode
    ): ConversionReport {
        val rawBmp = decodeBitmapSafe(sourceFile)
            ?: return ConversionReport(
                sourceName = displayName,
                detectedFormat = detected,
                targetFormat = "WEBP 512×512",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Impossible de décoder l'image '$displayName'."
            )
        val stickerId = UUID.randomUUID().toString()
        val destFile = fileStorage.createStickerFile(targetPackId, stickerId, "webp")
        val fitted = qualityEngine.fitTo512Canvas(rawBmp)
        val sharpened = qualityEngine.applySharpen(fitted, 0.2f)
        val size = qualityEngine.encodeStaticStickerWebp(sharpened, destFile, qualityMode)
        val origW = rawBmp.width
        val origH = rawBmp.height
        rawBmp.recycle()
        fitted.recycle()
        sharpened.recycle()

        return ConversionReport(
            sourceName = displayName,
            detectedFormat = "$detected (${origW}×${origH})",
            targetFormat = "WEBP 512×512",
            severity = ConversionSeverity.CONVERTED,
            message = "Converti en WEBP 512×512 (${size / 1024} Ko) — original conservé.",
            outputFilePath = destFile.absolutePath,
            sourceBackupPath = sourceFile.absolutePath,
            stickerType = StickerType.STATIC,
            fileSizeBytes = size
        )
    }

    @Suppress("DEPRECATION")
    private fun handleGif(
        sourceFile: File,
        displayName: String,
        targetPackId: String,
        qualityMode: QualityMode
    ): ConversionReport {
        val frames = mutableListOf<Bitmap>()
        var frameDurationMs = 90
        runCatching {
            sourceFile.inputStream().use { stream ->
                val movie = Movie.decodeStream(stream)
                if (movie != null && movie.width() > 0 && movie.height() > 0) {
                    val totalDur = movie.duration().coerceAtLeast(800).coerceAtMost(8000)
                    val targetFrames = (totalDur / 90).coerceIn(6, 36)
                    frameDurationMs = (totalDur / targetFrames).coerceIn(45, 250)
                    for (i in 0 until targetFrames) {
                        val t = (i * totalDur) / targetFrames
                        movie.setTime(t)
                        val rawFrame = Bitmap.createBitmap(movie.width(), movie.height(), Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(rawFrame)
                        movie.draw(canvas, 0f, 0f)
                        frames.add(qualityEngine.fitTo512Canvas(rawFrame))
                        rawFrame.recycle()
                    }
                }
            }
        }

        if (frames.isEmpty()) {
            // Fallback: single frame decode
            val single = decodeBitmapSafe(sourceFile)
            if (single != null) {
                val stickerId = UUID.randomUUID().toString()
                val destFile = fileStorage.createStickerFile(targetPackId, stickerId, "webp")
                val size = qualityEngine.encodeStaticStickerWebp(single, destFile, qualityMode)
                single.recycle()
                return ConversionReport(
                    sourceName = displayName,
                    detectedFormat = "GIF",
                    targetFormat = "WEBP 512×512",
                    severity = ConversionSeverity.WARNING,
                    message = "GIF statique extrait et converti en WEBP 512×512 (${size / 1024} Ko).",
                    outputFilePath = destFile.absolutePath,
                    sourceBackupPath = sourceFile.absolutePath,
                    stickerType = StickerType.STATIC,
                    fileSizeBytes = size
                )
            }
            return ConversionReport(
                sourceName = displayName,
                detectedFormat = "GIF",
                targetFormat = "WEBP Animé",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Impossible d'extraire les images de ce fichier GIF."
            )
        }

        val stickerId = UUID.randomUUID().toString()
        val destFile = fileStorage.createStickerFile(targetPackId, stickerId, "webp")
        val size = qualityEngine.encodeAnimatedStickerWebp(frames, frameDurationMs, destFile, qualityMode)
        frames.forEach { it.recycle() }

        return ConversionReport(
            sourceName = displayName,
            detectedFormat = "GIF Animé",
            targetFormat = "WEBP Animé 512×512",
            severity = ConversionSeverity.CONVERTED,
            message = "GIF converti en WEBP animé compatible WhatsApp (${size / 1024} Ko).",
            outputFilePath = destFile.absolutePath,
            sourceBackupPath = sourceFile.absolutePath,
            stickerType = StickerType.ANIMATED_WEBP,
            fileSizeBytes = size
        )
    }

    private fun handleVideo(
        sourceFile: File,
        displayName: String,
        detected: String,
        targetPackId: String,
        qualityMode: QualityMode
    ): ConversionReport {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(sourceFile.absolutePath)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durMs <= 0L) {
                return ConversionReport(
                    sourceName = displayName,
                    detectedFormat = detected,
                    targetFormat = "WEBP Animé",
                    severity = ConversionSeverity.UNSUPPORTED,
                    message = "Piste vidéo illisible ou sans durée valide."
                )
            }
            val clipEndMs = minOf(durMs, 4000L)
            val targetFrames = 18
            val stepMs = (clipEndMs / targetFrames).coerceAtLeast(80L)
            val frames = mutableListOf<Bitmap>()
            var t = 0L
            while (t < clipEndMs && frames.size < 24) {
                val frame = retriever.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    frames.add(qualityEngine.fitTo512Canvas(frame))
                    frame.recycle()
                }
                t += stepMs
            }
            if (frames.isEmpty()) {
                return ConversionReport(
                    sourceName = displayName,
                    detectedFormat = detected,
                    targetFormat = "WEBP Animé",
                    severity = ConversionSeverity.UNSUPPORTED,
                    message = "Codec vidéo non décodable sur cet appareil."
                )
            }
            val stickerId = UUID.randomUUID().toString()
            val destFile = fileStorage.createStickerFile(targetPackId, stickerId, "webp")
            val size = qualityEngine.encodeAnimatedStickerWebp(frames, stepMs.toInt(), destFile, qualityMode)
            frames.forEach { it.recycle() }

            ConversionReport(
                sourceName = displayName,
                detectedFormat = "$detected (${durMs / 1000.0}s)",
                targetFormat = "WEBP Animé 512×512",
                severity = ConversionSeverity.CONVERTED,
                message = "Extrait vidéo converti en sticker animé (${size / 1024} Ko).",
                outputFilePath = destFile.absolutePath,
                sourceBackupPath = sourceFile.absolutePath,
                stickerType = StickerType.ANIMATED_WEBP,
                fileSizeBytes = size
            )
        } catch (e: Exception) {
            ConversionReport(
                sourceName = displayName,
                detectedFormat = detected,
                targetFormat = "WEBP Animé",
                severity = ConversionSeverity.UNSUPPORTED,
                message = "Erreur lors du décodage vidéo : ${e.localizedMessage ?: "codec incompatible"}"
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun handleAudio(
        sourceFile: File,
        displayName: String,
        detected: String,
        targetPackId: String
    ): ConversionReport {
        val stickerId = UUID.randomUUID().toString()
        val audioDest = fileStorage.createAudioFile(stickerId, sourceFile.extension.ifBlank { "m4a" })
        fileStorage.copyFileSafe(sourceFile, audioDest)

        // Generate a visual cover badge sticker for the sound creation
        val coverBmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(coverBmp)
        val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#14141A")
        }
        val borderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 10f
            color = android.graphics.Color.parseColor("#B81D33")
        }
        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 36f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawRoundRect(24f, 24f, 488f, 488f, 64f, 64f, bgPaint)
        canvas.drawRoundRect(24f, 24f, 488f, 488f, 64f, 64f, borderPaint)
        canvas.drawText("AUDIO MOH", 256f, 240f, textPaint)
        textPaint.textSize = 24f
        textPaint.color = android.graphics.Color.parseColor("#A3A3B0")
        canvas.drawText(displayName.take(22), 256f, 290f, textPaint)

        val visualDest = fileStorage.createStickerFile(targetPackId, stickerId, "webp")
        qualityEngine.encodeStaticStickerWebp(coverBmp, visualDest, QualityMode.MAX_QUALITY)
        coverBmp.recycle()

        return ConversionReport(
            sourceName = displayName,
            detectedFormat = detected,
            targetFormat = "Création sonore locale",
            severity = ConversionSeverity.WARNING,
            message = "Audio importé en création sonore locale (non compatible WhatsApp Sticker, exportable en ZIP).",
            outputFilePath = visualDest.absolutePath,
            sourceBackupPath = sourceFile.absolutePath,
            audioFilePath = audioDest.absolutePath,
            stickerType = StickerType.SOUND_CLIP,
            fileSizeBytes = audioDest.length()
        )
    }

    private fun extractFramesWithImageDecoder(file: File): List<Bitmap> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return emptyList()
        return runCatching {
            val source = ImageDecoder.createSource(file)
            val drawable = ImageDecoder.decodeDrawable(source)
            val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, 512, 512)
            drawable.draw(canvas)
            listOf(bmp)
        }.getOrDefault(emptyList())
    }

    private fun decodeBitmapSafe(file: File): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(file)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = 1024
                    if (info.size.width > maxDim || info.size.height > maxDim) {
                        val ratio = maxDim.toFloat() / maxOf(info.size.width, info.size.height)
                        decoder.setTargetSize(
                            (info.size.width * ratio).toInt().coerceAtLeast(1),
                            (info.size.height * ratio).toInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                var sample = 1
                while (opts.outWidth / sample > 1024 || opts.outHeight / sample > 1024) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(
                    file.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                )
            }
        }.getOrNull()
    }

    private fun readMagicBytes(file: File, count: Int): ByteArray {
        val buf = ByteArray(count)
        file.inputStream().use { input ->
            val n = input.read(buf)
            return if (n > 0) buf.copyOf(n) else ByteArray(0)
        }
    }

    private fun detectFormat(header: ByteArray, fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) return "WEBP"

        if (header.size >= 4 &&
            header[0] == 0x89.toByte() && header[1] == 'P'.code.toByte() &&
            header[2] == 'N'.code.toByte() && header[3] == 'G'.code.toByte()
        ) return "PNG"

        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        ) return "JPEG"

        if (header.size >= 6 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() && header[2] == 'F'.code.toByte()
        ) return "GIF"

        if (header.size >= 2 && header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte() && ext == "tgs") {
            return "TGS"
        }
        if (ext == "tgs") return "TGS"

        if (header.size >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            return if (ext in listOf("m4a", "aac")) "M4A" else "MP4"
        }

        if (header.size >= 4 &&
            header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) return "WEBM"

        if (header.size >= 3 &&
            ((header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) ||
                (header[0] == 0xFF.toByte() && (header[1].toInt() and 0xE0) == 0xE0))
        ) return "MP3"

        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'A'.code.toByte()
        ) return "WAV"

        return when (ext) {
            "webp" -> "WEBP"
            "png" -> "PNG"
            "jpg", "jpeg" -> "JPEG"
            "gif" -> "GIF"
            "heic", "heif" -> "HEIF"
            "bmp" -> "BMP"
            "mp4", "mov", "mkv" -> "MP4"
            "webm" -> "WEBM"
            "m4a", "aac" -> "M4A"
            "mp3" -> "MP3"
            "wav" -> "WAV"
            "ogg" -> "OGG"
            else -> ext.uppercase().ifBlank { "INCONNU" }
        }
    }

    private fun guessExtension(name: String): String =
        name.substringAfterLast('.', "").lowercase().ifBlank { "bin" }
}
