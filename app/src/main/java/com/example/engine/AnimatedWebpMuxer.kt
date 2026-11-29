package com.example.engine

import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class WebpInspectionResult(
    val isValidWebp: Boolean,
    val isAnimated: Boolean,
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val totalDurationMs: Int,
    val hasAlpha: Boolean,
    val fileSizeBytes: Long
)

object AnimatedWebpMuxer {

    fun muxFramesToFile(
        frames: List<Bitmap>,
        frameDurationMs: Int,
        quality: Int,
        outputFile: File,
        loopCount: Int = 0
    ): Boolean {
        if (frames.isEmpty()) return false
        val width = frames.first().width
        val height = frames.first().height
        val clampedDuration = frameDurationMs.coerceIn(16, 10_000)

        val encodedPayloads = frames.map { frame ->
            val scaled = if (frame.width == width && frame.height == height) {
                frame
            } else {
                Bitmap.createScaledBitmap(frame, width, height, true)
            }
            val singleWebpBytes = compressSingleFrameWebp(scaled, quality)
            if (scaled !== frame) scaled.recycle()
            extractWebpImageChunks(singleWebpBytes)
        }

        if (encodedPayloads.any { it.isEmpty() }) return false

        val hasAlpha = frames.any { it.hasAlpha() }
        val bodyStream = ByteArrayOutputStream()

        // 1. VP8X Chunk (10 bytes payload)
        val vp8xFlags = (if (hasAlpha) 0x10 else 0x00) or 0x02 // Alpha + Animation
        val vp8xPayload = ByteArray(10)
        vp8xPayload[0] = vp8xFlags.toByte()
        writeUInt24LE(vp8xPayload, 4, width - 1)
        writeUInt24LE(vp8xPayload, 7, height - 1)
        writeChunk(bodyStream, "VP8X", vp8xPayload)

        // 2. ANIM Chunk (6 bytes payload)
        val animPayload = ByteArray(6)
        // Background color = 0x00000000 (transparent)
        animPayload[4] = (loopCount and 0xFF).toByte()
        animPayload[5] = ((loopCount ushr 8) and 0xFF).toByte()
        writeChunk(bodyStream, "ANIM", animPayload)

        // 3. ANMF Chunks (one per frame)
        for (frameChunks in encodedPayloads) {
            val frameDataStream = ByteArrayOutputStream()
            for ((fourCc, payload) in frameChunks) {
                writeChunk(frameDataStream, fourCc, payload)
            }
            val frameImageBytes = frameDataStream.toByteArray()

            val anmfPayload = ByteArray(16 + frameImageBytes.size)
            // Frame X/2 = 0 (bytes 0..2), Frame Y/2 = 0 (bytes 3..5)
            writeUInt24LE(anmfPayload, 6, width - 1)
            writeUInt24LE(anmfPayload, 9, height - 1)
            writeUInt24LE(anmfPayload, 12, clampedDuration)
            // Flags: bit 1 = blending (0 = alpha blend, 1 = no blend), bit 0 = disposal (1 = dispose to bg)
            anmfPayload[15] = 0x01.toByte()
            System.arraycopy(frameImageBytes, 0, anmfPayload, 16, frameImageBytes.size)
            writeChunk(bodyStream, "ANMF", anmfPayload)
        }

        val bodyBytes = bodyStream.toByteArray()
        val riffSize = 4 + bodyBytes.size // "WEBP" + body

        outputFile.parentFile?.mkdirs()
        outputFile.outputStream().use { out ->
            out.write("RIFF".toByteArray(Charsets.US_ASCII))
            out.write(int32LE(riffSize))
            out.write("WEBP".toByteArray(Charsets.US_ASCII))
            out.write(bodyBytes)
        }
        return outputFile.exists() && outputFile.length() > 24
    }

    @Suppress("DEPRECATION")
    fun compressSingleFrameWebp(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, quality.coerceIn(1, 100), baos)
        return baos.toByteArray()
    }

    fun inspectWebp(file: File): WebpInspectionResult {
        if (!file.exists() || file.length() < 20) {
            return WebpInspectionResult(false, false, 0, 0, 0, 0, false, file.length())
        }
        val bytes = file.readBytes()
        if (bytes.size < 20) {
            return WebpInspectionResult(false, false, 0, 0, 0, 0, false, file.length())
        }
        val riff = String(bytes, 0, 4, Charsets.US_ASCII)
        val webp = String(bytes, 8, 4, Charsets.US_ASCII)
        if (riff != "RIFF" || webp != "WEBP") {
            return WebpInspectionResult(false, false, 0, 0, 0, 0, false, file.length())
        }

        var pos = 12
        var width = 0
        var height = 0
        var hasAlpha = false
        var isAnimated = false
        var frameCount = 0
        var totalDuration = 0

        while (pos + 8 <= bytes.size) {
            val fourCc = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val payloadStart = pos + 8
            val paddedSize = chunkSize + (chunkSize and 1)
            if (chunkSize < 0 || payloadStart + chunkSize > bytes.size) break

            when (fourCc) {
                "VP8X" -> if (chunkSize >= 10) {
                    val flags = bytes[payloadStart].toInt() and 0xFF
                    hasAlpha = (flags and 0x10) != 0
                    isAnimated = (flags and 0x02) != 0
                    width = readUInt24LE(bytes, payloadStart + 4) + 1
                    height = readUInt24LE(bytes, payloadStart + 7) + 1
                }
                "VP8 " -> if (width == 0 && chunkSize >= 10) {
                    val w = ((bytes[payloadStart + 6].toInt() and 0xFF) or
                        ((bytes[payloadStart + 7].toInt() and 0x3F) shl 8))
                    val h = ((bytes[payloadStart + 8].toInt() and 0xFF) or
                        ((bytes[payloadStart + 9].toInt() and 0x3F) shl 8))
                    width = w
                    height = h
                    if (frameCount == 0) frameCount = 1
                }
                "VP8L" -> if (width == 0 && chunkSize >= 5) {
                    val b0 = bytes[payloadStart + 1].toInt() and 0xFF
                    val b1 = bytes[payloadStart + 2].toInt() and 0xFF
                    val b2 = bytes[payloadStart + 3].toInt() and 0xFF
                    val b3 = bytes[payloadStart + 4].toInt() and 0xFF
                    val bits = b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
                    width = (bits and 0x3FFF) + 1
                    height = ((bits ushr 14) and 0x3FFF) + 1
                    hasAlpha = (bits ushr 28) and 0x01 == 1
                    if (frameCount == 0) frameCount = 1
                }
                "ALPH" -> hasAlpha = true
                "ANMF" -> if (chunkSize >= 16) {
                    isAnimated = true
                    frameCount++
                    totalDuration += readUInt24LE(bytes, payloadStart + 12)
                }
            }
            pos = payloadStart + paddedSize
        }

        if (frameCount == 0 && width > 0 && height > 0) frameCount = 1
        return WebpInspectionResult(
            isValidWebp = width > 0 && height > 0,
            isAnimated = isAnimated,
            width = width,
            height = height,
            frameCount = frameCount,
            totalDurationMs = totalDuration,
            hasAlpha = hasAlpha,
            fileSizeBytes = file.length()
        )
    }

    private fun extractWebpImageChunks(webpBytes: ByteArray): List<Pair<String, ByteArray>> {
        if (webpBytes.size < 16) return emptyList()
        val result = mutableListOf<Pair<String, ByteArray>>()
        var pos = 12
        while (pos + 8 <= webpBytes.size) {
            val fourCc = String(webpBytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(webpBytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val payloadStart = pos + 8
            if (chunkSize < 0 || payloadStart + chunkSize > webpBytes.size) break
            if (fourCc == "ALPH" || fourCc == "VP8 " || fourCc == "VP8L") {
                result.add(fourCc to webpBytes.copyOfRange(payloadStart, payloadStart + chunkSize))
            }
            pos = payloadStart + chunkSize + (chunkSize and 1)
        }
        return result
    }

    private fun writeChunk(out: ByteArrayOutputStream, fourCc: String, payload: ByteArray) {
        out.write(fourCc.toByteArray(Charsets.US_ASCII))
        out.write(int32LE(payload.size))
        out.write(payload)
        if ((payload.size and 1) == 1) {
            out.write(0)
        }
    }

    private fun int32LE(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    private fun writeUInt24LE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
    }

    private fun readUInt24LE(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16)
    }
}
