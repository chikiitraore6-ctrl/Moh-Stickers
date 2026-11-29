package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import com.example.domain.model.DrawStrokeSpec
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerFrameDecoration
import com.example.domain.model.StickerShapeMask
import com.example.domain.model.TextOverlaySpec
import com.example.domain.model.VideoHighlight
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

class VideoHighlightDetector(
    private val context: Context,
    private val qualityEngine: MohQualityEngine
) {

    data class VideoInfo(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val hasAudio: Boolean
    )

    fun readVideoInfo(videoFile: File): VideoInfo? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 512
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 512
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            if (dur <= 0L) null else VideoInfo(dur, w, h, hasAudio)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun getFramePreview(videoFile: File, timeMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Scans sampled frames across the video, computes inter-frame visual motion + contrast energy,
     * and returns the top 3 dynamic windows (3.0s each).
     */
    fun detectHighlights(videoFile: File, clipDurationMs: Long = 3500L): List<VideoHighlight> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val totalDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return emptyList()
            if (totalDur <= 1000L) {
                return listOf(VideoHighlight(0L, totalDur, 1f, "Clip complet"))
            }
            val sampleStep = (totalDur / 24).coerceIn(300L, 1200L)
            val timestamps = mutableListOf<Long>()
            val scores = mutableListOf<Float>()
            var prevThumb: IntArray? = null

            var t = 0L
            while (t < totalDur) {
                val frame = retriever.getFrameAtTime(t * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val small = Bitmap.createScaledBitmap(frame, 32, 32, false)
                    frame.recycle()
                    val pixels = IntArray(32 * 32)
                    small.getPixels(pixels, 0, 32, 0, 0, 32, 32)
                    small.recycle()
                    val diff = prevThumb?.let { prev -> computeMotionScore(prev, pixels) } ?: 0.1f
                    prevThumb = pixels
                    timestamps.add(t)
                    scores.add(diff)
                }
                t += sampleStep
            }

            if (timestamps.isEmpty()) return emptyList()

            val windowLen = clipDurationMs.coerceAtMost(totalDur)
            val candidates = mutableListOf<VideoHighlight>()
            for (i in timestamps.indices) {
                val start = timestamps[i]
                val end = (start + windowLen).coerceAtMost(totalDur)
                if (end - start < 1000L) continue
                val windowScores = timestamps.indices
                    .filter { timestamps[it] in start..end }
                    .map { scores[it] }
                val avg = if (windowScores.isNotEmpty()) windowScores.average().toFloat() else 0f
                candidates.add(VideoHighlight(start, end, avg, ""))
            }

            val selected = mutableListOf<VideoHighlight>()
            for (cand in candidates.sortedByDescending { it.score }) {
                val overlaps = selected.any { existing ->
                    abs(existing.startMs - cand.startMs) < windowLen * 0.65f
                }
                if (!overlaps) {
                    val idx = selected.size + 1
                    val sSec = String.format("%.1fs", cand.startMs / 1000f)
                    val eSec = String.format("%.1fs", cand.endMs / 1000f)
                    selected.add(cand.copy(label = "Moment fort #$idx ($sSec – $eSec)"))
                }
                if (selected.size >= 3) break
            }
            selected
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun exportClipToAnimatedWebp(
        videoFile: File,
        startMs: Long,
        endMs: Long,
        speedMultiplier: Float,
        shapeMask: StickerShapeMask,
        decoration: StickerFrameDecoration,
        drawStrokes: List<DrawStrokeSpec>,
        textOverlays: List<TextOverlaySpec>,
        qualityMode: QualityMode,
        outputFile: File
    ): Long {
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val rawSpan = (endMs - startMs).coerceIn(500L, 10_000L)
            val playbackSpan = (rawSpan / speedMultiplier.coerceIn(0.5f, 2.5f)).toLong().coerceIn(400L, 9500L)
            val targetFrames = (playbackSpan / 95L).toInt().coerceIn(8, 28)
            val sourceStep = rawSpan / targetFrames
            val outFrameDurationMs = (playbackSpan / targetFrames).toInt().coerceIn(40, 220)

            for (i in 0 until targetFrames) {
                val sampleTimeUs = (startMs + i * sourceStep) * 1000L
                val raw = retriever.getFrameAtTime(sampleTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: continue
                var processed = qualityEngine.fitTo512Canvas(raw)
                raw.recycle()

                if (shapeMask != StickerShapeMask.NONE) {
                    val masked = qualityEngine.applyShapeMask(processed, shapeMask)
                    processed.recycle()
                    processed = masked
                }
                if (decoration != StickerFrameDecoration.NONE) {
                    val decorated = qualityEngine.applyDecoration(processed, decoration)
                    processed.recycle()
                    processed = decorated
                }
                if (drawStrokes.isNotEmpty() || textOverlays.isNotEmpty()) {
                    val progress = i.toFloat() / (targetFrames - 1).coerceAtLeast(1)
                    val canvas = Canvas(processed)
                    StickerTextRenderer.drawOverlaysOnCanvas(
                        context = context,
                        canvas = canvas,
                        width = 512,
                        height = 512,
                        drawStrokes = drawStrokes,
                        textOverlays = textOverlays,
                        animProgress = progress
                    )
                }
                frames.add(processed)
            }

            if (frames.isEmpty()) 0L
            else qualityEngine.encodeAnimatedStickerWebp(frames, outFrameDurationMs, outputFile, qualityMode)
        } finally {
            frames.forEach { it.recycle() }
            runCatching { retriever.release() }
        }
    }

    /**
     * Extracts the audio track from the selected video segment into a local .m4a file.
     * Note: WhatsApp animated .webp stickers do not support audio; audio is stored locally
     * and preserved in ZIP exports.
     */
    fun extractAudioSegment(videoFile: File, startMs: Long, endMs: Long, outputM4a: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(videoFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return false

            extractor.selectTrack(audioTrackIndex)
            extractor.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            outputM4a.parentFile?.mkdirs()
            muxer = MediaMuxer(outputM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            val startUs = startMs * 1000L
            val endUs = endMs * 1000L

            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break
                if (sampleTimeUs >= startUs) {
                    info.presentationTimeUs = sampleTimeUs - startUs
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, info)
                }
                extractor.advance()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun computeMotionScore(a: IntArray, b: IntArray): Float {
        var total = 0L
        for (i in a.indices) {
            val c1 = a[i]
            val c2 = b[i]
            val l1 = (((c1 ushr 16) and 0xFF) * 3 + ((c1 ushr 8) and 0xFF) * 6 + (c1 and 0xFF)) / 10
            val l2 = (((c2 ushr 16) and 0xFF) * 3 + ((c2 ushr 8) and 0xFF) * 6 + (c2 and 0xFF)) / 10
            total += abs(l1 - l2)
        }
        return total.toFloat() / (a.size * 255f)
    }
}
