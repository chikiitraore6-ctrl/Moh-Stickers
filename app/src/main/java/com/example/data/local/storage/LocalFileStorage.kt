package com.example.data.local.storage

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.UUID

class LocalFileStorage(private val context: Context) {

    val packsRoot: File get() = File(context.filesDir, "packs").apply { mkdirs() }
    val originalsRoot: File get() = File(context.filesDir, "originals").apply { mkdirs() }
    val audioRoot: File get() = File(context.filesDir, "audio").apply { mkdirs() }
    val trayRoot: File get() = File(context.filesDir, "tray").apply { mkdirs() }
    val exportsRoot: File get() = File(context.filesDir, "exports").apply { mkdirs() }
    val historyRoot: File get() = File(context.filesDir, "history_snapshots").apply { mkdirs() }
    val recoveryRoot: File get() = File(context.filesDir, "recovery").apply { mkdirs() }
    val tempCacheRoot: File get() = File(context.cacheDir, "shared").apply { mkdirs() }

    fun packDir(packId: String): File = File(packsRoot, packId).apply { mkdirs() }

    fun createStickerFile(packId: String, stickerId: String, extension: String = "webp"): File {
        return File(packDir(packId), "${stickerId}.${extension}")
    }

    fun createTrayIconFile(packId: String): File {
        return File(trayRoot, "${packId}_tray.png")
    }

    fun createCoverFile(packId: String): File {
        return File(trayRoot, "${packId}_cover.png")
    }

    fun createAudioFile(stickerId: String, extension: String = "m4a"): File {
        return File(audioRoot, "${stickerId}.${extension}")
    }

    fun createOriginalFile(id: String, extension: String): File {
        return File(originalsRoot, "${id}_orig.${extension}")
    }

    fun createExportZipFile(packName: String): File {
        val safeName = packName.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "MOH_Pack" }
        return File(exportsRoot, "${safeName}_${System.currentTimeMillis()}.zip")
    }

    fun createTempFile(prefix: String, extension: String): File {
        return File(tempCacheRoot, "${prefix}_${UUID.randomUUID()}.$extension")
    }

    fun copyUriToOriginal(uri: Uri, targetId: String, fallbackExt: String = "bin"): File? {
        return runCatching {
            val mime = context.contentResolver.getType(uri)
            val ext = extensionFromMime(mime) ?: fallbackExt
            val dest = createOriginalFile(targetId, ext)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            dest
        }.getOrNull()
    }

    fun copyFileSafe(source: File, destination: File): File? {
        if (!source.exists()) return null
        return runCatching {
            destination.parentFile?.mkdirs()
            source.inputStream().use { input ->
                destination.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            destination
        }.getOrNull()
    }

    fun backupToHistory(sourcePath: String?, historyId: String, fileKey: String): String? {
        if (sourcePath.isNullOrBlank()) return null
        val src = File(sourcePath)
        if (!src.exists()) return null
        val ext = src.extension.ifBlank { "bin" }
        val snapDir = File(historyRoot, historyId).apply { mkdirs() }
        val dest = File(snapDir, "${fileKey}.$ext")
        return copyFileSafe(src, dest)?.absolutePath
    }

    fun deletePackAssets(packId: String) {
        File(packsRoot, packId).deleteRecursively()
        File(trayRoot, "${packId}_tray.png").delete()
        File(trayRoot, "${packId}_cover.png").delete()
    }

    fun deleteHistoryAssets(historyId: String) {
        File(historyRoot, historyId).deleteRecursively()
    }

    fun computeSha256(file: File): String {
        if (!file.exists()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(8192)
            var read = fis.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = fis.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun extensionFromMime(mime: String?): String? = when (mime?.lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "video/mp4" -> "mp4"
        "video/webm" -> "webm"
        "audio/mp4", "audio/aac", "audio/m4a" -> "m4a"
        "audio/mpeg" -> "mp3"
        "audio/wav", "audio/x-wav" -> "wav"
        "application/zip" -> "zip"
        else -> null
    }
}
