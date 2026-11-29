package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.data.local.db.PackHistoryEntity
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerPackEntity
import com.example.data.local.repository.StickerRepository
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.ConversionSeverity
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PackZipManager(
    private val context: Context,
    private val fileStorage: LocalFileStorage,
    private val repository: StickerRepository,
    private val smartConverter: MohSmartConverter
) {

    data class ZipPreviewInfo(
        val packName: String,
        val author: String,
        val stickerCount: Int,
        val hasOriginals: Boolean,
        val hasAudio: Boolean,
        val hasHistory: Boolean,
        val isWastickersFormat: Boolean,
        val localTempZipFile: File,
        val previewThumbnails: List<Bitmap>
    )

    suspend fun exportPackToZip(
        packWithStickers: PackWithStickers,
        includeHistory: Boolean
    ): File = withContext(Dispatchers.IO) {
        val pack = packWithStickers.pack
        val zipFile = fileStorage.createExportZipFile(pack.name)

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            // 1. manifest.json
            val manifest = JSONObject().apply {
                put("format", "MOH_STICKER_PACK_V1")
                put("name", pack.name)
                put("author", pack.author)
                put("createdAt", pack.createdAt)
                put("exportedAt", System.currentTimeMillis())
                put("includesHistory", includeHistory)

                val stickersArr = JSONArray()
                packWithStickers.orderedStickers.forEachIndexed { idx, st ->
                    val stFile = File(st.filePath)
                    val stEntry = "stickers/${idx}_${st.id}.${stFile.extension.ifBlank { "webp" }}"
                    val origEntry = st.sourcePath?.let { File(it) }?.takeIf { it.exists() }?.let { orig ->
                        "originals/${idx}_${st.id}.${orig.extension.ifBlank { "png" }}"
                    }
                    val audioEntry = st.audioPath?.let { File(it) }?.takeIf { it.exists() }?.let { aud ->
                        "audio/${idx}_${st.id}.${aud.extension.ifBlank { "m4a" }}"
                    }
                    stickersArr.put(JSONObject().apply {
                        put("id", st.id)
                        put("stickerEntry", stEntry)
                        put("originalEntry", origEntry ?: "")
                        put("audioEntry", audioEntry ?: "")
                        put("type", st.type.name)
                        put("emojis", st.emojis)
                        put("width", st.width)
                        put("height", st.height)
                        put("orderIndex", st.orderIndex)
                        put("editRecipeJson", st.editRecipeJson ?: "")
                    })
                }
                put("stickers", stickersArr)
            }
            writeStringEntry(zos, "manifest.json", manifest.toString(2))

            // 2. Cover & Tray icon
            pack.coverPath?.let { File(it) }?.takeIf { it.exists() }?.let {
                writeFileEntry(zos, "cover.png", it)
            }
            pack.trayIconPath?.let { File(it) }?.takeIf { it.exists() }?.let {
                writeFileEntry(zos, "tray_icon.png", it)
            }

            // 3. Stickers, originals, audio
            packWithStickers.orderedStickers.forEachIndexed { idx, st ->
                val stFile = File(st.filePath)
                if (stFile.exists()) {
                    writeFileEntry(zos, "stickers/${idx}_${st.id}.${stFile.extension.ifBlank { "webp" }}", stFile)
                }
                st.sourcePath?.let { File(it) }?.takeIf { it.exists() }?.let { orig ->
                    writeFileEntry(zos, "originals/${idx}_${st.id}.${orig.extension.ifBlank { "png" }}", orig)
                }
                st.audioPath?.let { File(it) }?.takeIf { it.exists() }?.let { aud ->
                    writeFileEntry(zos, "audio/${idx}_${st.id}.${aud.extension.ifBlank { "m4a" }}", aud)
                }
            }

            // 4. Optional modification history
            if (includeHistory) {
                val history: List<PackHistoryEntity> = repository.getHistoryOnce(pack.id)
                val histArr = JSONArray()
                history.forEach { h ->
                    histArr.put(JSONObject().apply {
                        put("versionNumber", h.versionNumber)
                        put("summary", h.summary)
                        put("createdAt", h.createdAt)
                    })
                }
                writeStringEntry(zos, "history.json", histArr.toString(2))
            }
        }
        zipFile
    }

    suspend fun previewZipUri(uri: Uri): ZipPreviewInfo? = withContext(Dispatchers.IO) {
        val tempZip = fileStorage.createTempFile("import_preview", "zip")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tempZip.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        previewZipFile(tempZip)
    }

    suspend fun previewZipFile(zipFile: File): ZipPreviewInfo? = withContext(Dispatchers.IO) {
        if (!zipFile.exists()) return@withContext null
        val extractDir = File(fileStorage.tempCacheRoot, "unzip_${UUID.randomUUID()}").apply { mkdirs() }
        var manifestJson: JSONObject? = null
        var hasOriginals = false
        var hasAudio = false
        var hasHistory = false
        var wastickersAuthor: String? = null
        var wastickersTitle: String? = null
        val candidateImages = mutableListOf<File>()

        runCatching {
            ZipInputStream(zipFile.inputStream()).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..")) {
                        val outFile = File(extractDir, name)
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { zis.copyTo(it) }

                        when {
                            name == "manifest.json" -> manifestJson = JSONObject(outFile.readText())
                            name == "history.json" -> hasHistory = true
                            name.startsWith("originals/") -> hasOriginals = true
                            name.startsWith("audio/") -> hasAudio = true
                            name.equals("author.txt", ignoreCase = true) -> wastickersAuthor = outFile.readText().trim()
                            name.equals("title.txt", ignoreCase = true) -> wastickersTitle = outFile.readText().trim()
                            name.endsWith(".webp", true) || name.endsWith(".png", true) || name.endsWith(".jpg", true) -> {
                                if (!name.contains("tray") && !name.contains("cover")) {
                                    candidateImages.add(outFile)
                                }
                            }
                        }
                    }
                    entry = zis.nextEntry
                }
            }
        }.onFailure {
            extractDir.deleteRecursively()
            return@withContext null
        }

        val packName = manifestJson?.optString("name")?.takeIf { it.isNotBlank() }
            ?: wastickersTitle?.takeIf { it.isNotBlank() }
            ?: zipFile.nameWithoutExtension
        val author = manifestJson?.optString("author")?.takeIf { it.isNotBlank() }
            ?: wastickersAuthor?.takeIf { it.isNotBlank() }
            ?: "Importé"
        val count = manifestJson?.optJSONArray("stickers")?.length() ?: candidateImages.size
        val thumbs = candidateImages.take(4).mapNotNull { BitmapFactory.decodeFile(it.absolutePath) }
        extractDir.deleteRecursively()

        ZipPreviewInfo(
            packName = packName,
            author = author,
            stickerCount = count,
            hasOriginals = hasOriginals,
            hasAudio = hasAudio,
            hasHistory = hasHistory,
            isWastickersFormat = manifestJson == null && (wastickersTitle != null || wastickersAuthor != null),
            localTempZipFile = zipFile,
            previewThumbnails = thumbs
        )
    }

    suspend fun importFromZipFile(
        zipFile: File,
        sourceOrigin: String = "ZIP"
    ): StickerPackEntity? = withContext(Dispatchers.IO) {
        val extractDir = File(fileStorage.tempCacheRoot, "import_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            var manifestJson: JSONObject? = null
            var wastickersTitle: String? = null
            var wastickersAuthor: String? = null
            val looseMediaFiles = mutableListOf<File>()

            ZipInputStream(zipFile.inputStream()).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..")) {
                        val outFile = File(extractDir, name)
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { zis.copyTo(it) }
                        when {
                            name == "manifest.json" -> manifestJson = JSONObject(outFile.readText())
                            name.equals("author.txt", true) -> wastickersAuthor = outFile.readText().trim()
                            name.equals("title.txt", true) -> wastickersTitle = outFile.readText().trim()
                            !name.startsWith("originals/") && !name.startsWith("audio/") &&
                                name != "cover.png" && name != "tray_icon.png" && name != "history.json" -> {
                                looseMediaFiles.add(outFile)
                            }
                        }
                    }
                    entry = zis.nextEntry
                }
            }

            val packName = manifestJson?.optString("name")?.takeIf { it.isNotBlank() }
                ?: wastickersTitle?.takeIf { it.isNotBlank() }
                ?: "Pack Importé"
            val author = manifestJson?.optString("author")?.takeIf { it.isNotBlank() }
                ?: wastickersAuthor?.takeIf { it.isNotBlank() }
                ?: "Créateur externe"
            val coverBmp = File(extractDir, "cover.png").takeIf { it.exists() }
                ?.let { BitmapFactory.decodeFile(it.absolutePath) }

            val newPack = repository.createPack(
                name = packName,
                author = author,
                sourceOrigin = sourceOrigin,
                coverBitmap = coverBmp
            )
            coverBmp?.recycle()

            val manifestStickers = manifestJson?.optJSONArray("stickers")
            if (manifestStickers != null) {
                for (i in 0 until manifestStickers.length()) {
                    val obj = manifestStickers.getJSONObject(i)
                    val stEntry = obj.optString("stickerEntry")
                    val stFile = File(extractDir, stEntry)
                    if (!stFile.exists()) continue

                    val origEntry = obj.optString("originalEntry")
                    val origFile = if (origEntry.isNotBlank()) File(extractDir, origEntry).takeIf { it.exists() } else null
                    val audioEntry = obj.optString("audioEntry")
                    val audioFile = if (audioEntry.isNotBlank()) File(extractDir, audioEntry).takeIf { it.exists() } else null
                    val type = StickerType.entries.find { it.name == obj.optString("type") } ?: StickerType.STATIC

                    repository.addStickerToPack(
                        packId = newPack.id,
                        stickerFile = stFile,
                        sourceOriginalFile = origFile ?: stFile,
                        audioFile = audioFile,
                        type = type,
                        emojis = obj.optString("emojis", "🌹"),
                        width = obj.optInt("width", 512),
                        height = obj.optInt("height", 512),
                        editRecipeJson = obj.optString("editRecipeJson").takeIf { it.isNotBlank() },
                        historyMessage = "Importation locale depuis archive"
                    )
                }
            } else {
                // Standard .wastickers or loose image/sticker ZIP
                for (media in looseMediaFiles.sortedBy { it.name }) {
                    val report = smartConverter.inspectAndConvertFile(
                        sourceFile = media,
                        displayName = media.name,
                        targetPackId = newPack.id,
                        qualityMode = QualityMode.MAX_QUALITY
                    )
                    if (report.severity != ConversionSeverity.UNSUPPORTED && report.outputFilePath != null) {
                        repository.addStickerToPack(
                            packId = newPack.id,
                            stickerFile = File(report.outputFilePath),
                            sourceOriginalFile = report.sourceBackupPath?.let { File(it) },
                            audioFile = report.audioFilePath?.let { File(it) },
                            type = report.stickerType,
                            historyMessage = "Importation & conversion automatique"
                        )
                    }
                }
            }
            newPack
        } catch (_: Exception) {
            null
        } finally {
            extractDir.deleteRecursively()
        }
    }

    fun buildMohShareLink(packWithStickers: PackWithStickers, remoteZipUrl: String? = null): String {
        val pack = packWithStickers.pack
        val payload = JSONObject().apply {
            put("name", pack.name)
            put("author", pack.author)
            put("count", packWithStickers.stickers.size)
            if (!remoteZipUrl.isNullOrBlank()) put("zipUrl", remoteZipUrl)
        }.toString()
        val encoded = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
        return "mohsticker://pack?data=${URLEncoder.encode(encoded, "UTF-8")}"
    }

    suspend fun downloadZipFromLink(rawLink: String): ZipPreviewInfo? = withContext(Dispatchers.IO) {
        val trimmed = rawLink.trim()
        val targetUrl: String? = when {
            trimmed.startsWith("https://") || trimmed.startsWith("http://") -> trimmed
            trimmed.startsWith("mohsticker://pack") -> {
                val uri = Uri.parse(trimmed)
                val dataB64 = uri.getQueryParameter("data")
                if (!dataB64.isNullOrBlank()) {
                    runCatching {
                        val jsonStr = String(Base64.decode(dataB64, Base64.URL_SAFE), Charsets.UTF_8)
                        JSONObject(jsonStr).optString("zipUrl").takeIf { it.isNotBlank() }
                    }.getOrNull()
                } else uri.getQueryParameter("url")
            }
            else -> null
        }

        if (targetUrl.isNullOrBlank()) return@withContext null
        val tempZip = fileStorage.createTempFile("moh_link_dl", "zip")
        return@withContext runCatching {
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                requestMethod = "GET"
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { input ->
                    tempZip.outputStream().use { output -> input.copyTo(output) }
                }
                previewZipFile(tempZip)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun writeStringEntry(zos: ZipOutputStream, entryName: String, content: String) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun writeFileEntry(zos: ZipOutputStream, entryName: String, file: File) {
        zos.putNextEntry(ZipEntry(entryName))
        file.inputStream().use { it.copyTo(zos) }
        zos.closeEntry()
    }
}
