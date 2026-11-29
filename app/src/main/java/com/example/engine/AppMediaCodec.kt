package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

object AppMediaCodec {

    fun encodeAvatarBitmapBase64(bitmap: Bitmap): String =
        encodeScaledJpegBase64(bitmap, maxDim = 220, quality = 76)

    fun encodeCoverBitmapBase64(bitmap: Bitmap): String =
        encodeScaledJpegBase64(bitmap, maxDim = 320, quality = 78)

    fun encodePhotoUriBase64(context: Context, uri: Uri, maxRawBytes: Int = 360_000): String? {
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: return null
        return try {
            var q = 82
            var dim = 960
            var result = encodeScaledJpegBase64(raw, dim, q)
            while (result.length > maxRawBytes * 4 / 3 && dim >= 320) {
                dim = (dim * 0.75f).toInt()
                q = (q - 10).coerceAtLeast(48)
                result = encodeScaledJpegBase64(raw, dim, q)
            }
            result
        } finally {
            raw.recycle()
        }
    }

    private fun encodeScaledJpegBase64(bitmap: Bitmap, maxDim: Int, quality: Int): String {
        val scale = min(maxDim.toFloat() / bitmap.width.coerceAtLeast(1), maxDim.toFloat() / bitmap.height.coerceAtLeast(1))
            .coerceAtMost(1f)
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        if (scaled !== bitmap) scaled.recycle()
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    fun encodeFileBase64(file: File): String? {
        if (!file.exists()) return null
        return runCatching {
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun encodeBytesBase64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun decodeBase64ToBytes(base64: String?): ByteArray? {
        if (base64.isNullOrBlank()) return null
        return runCatching { Base64.decode(base64, Base64.DEFAULT) }.getOrNull()
    }

    fun decodeBase64ToBitmap(base64: String?): Bitmap? {
        val bytes = decodeBase64ToBytes(base64) ?: return null
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
    }

    fun decodeUriToThumbnailBase64(context: Context, uri: Uri): String? {
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: return null
        return try {
            encodeAvatarBitmapBase64(raw)
        } finally {
            raw.recycle()
        }
    }

    fun readUriBytesBounded(context: Context, uri: Uri, maxBytes: Int = 2_400_000): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArrayOutputStream()
            val chunk = ByteArray(16_384)
            var total = 0
            while (true) {
                val read = input.read(chunk)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                buffer.write(chunk, 0, read)
            }
            buffer.toByteArray()
        }
    }

    fun splitBase64IntoChunks(base64: String, chunkChars: Int = 550_000): List<String> {
        if (base64.length <= chunkChars) return listOf(base64)
        val out = mutableListOf<String>()
        var idx = 0
        while (idx < base64.length) {
            val end = (idx + chunkChars).coerceAtMost(base64.length)
            out.add(base64.substring(idx, end))
            idx = end
        }
        return out
    }
}
