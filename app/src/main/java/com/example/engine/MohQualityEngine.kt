package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerFrameDecoration
import com.example.domain.model.StickerShapeMask
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class MohQualityEngine {

    fun fitTo512Canvas(
        source: Bitmap,
        paddingFraction: Float = 0.04f,
        zoom: Float = 1.0f,
        offsetXNorm: Float = 0f,
        offsetYNorm: Float = 0f,
        rotationDeg: Float = 0f
    ): Bitmap {
        val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val safePad = paddingFraction.coerceIn(0f, 0.25f) * 512f
        val avail = 512f - safePad * 2f

        val scale = min(avail / source.width.toFloat(), avail / source.height.toFloat()) * zoom.coerceIn(0.3f, 3.5f)
        val drawW = source.width * scale
        val drawH = source.height * scale

        canvas.save()
        canvas.translate(256f + offsetXNorm * 256f, 256f + offsetYNorm * 256f)
        canvas.rotate(rotationDeg)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val dst = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
        canvas.drawBitmap(source, null, dst, paint)
        canvas.restore()
        return out
    }

    fun applySharpen(source: Bitmap, intensity: Float): Bitmap {
        val amount = intensity.coerceIn(0f, 1.0f)
        if (amount <= 0.01f) return source.copy(Bitmap.Config.ARGB_8888, true)

        val w = source.width
        val h = source.height
        val srcPixels = IntArray(w * h)
        val dstPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        val centerWeight = 1f + 4f * amount
        val sideWeight = -amount

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = srcPixels[idx]
                val a = (c ushr 24) and 0xFF
                if (a == 0 || x == 0 || y == 0 || x == w - 1 || y == h - 1) {
                    dstPixels[idx] = c
                    continue
                }
                val top = srcPixels[(y - 1) * w + x]
                val bottom = srcPixels[(y + 1) * w + x]
                val left = srcPixels[y * w + (x - 1)]
                val right = srcPixels[y * w + (x + 1)]

                val r = (((c ushr 16) and 0xFF) * centerWeight +
                    (((top ushr 16) and 0xFF) + ((bottom ushr 16) and 0xFF) +
                        ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)) * sideWeight)
                    .toInt().coerceIn(0, 255)
                val g = (((c ushr 8) and 0xFF) * centerWeight +
                    (((top ushr 8) and 0xFF) + ((bottom ushr 8) and 0xFF) +
                        ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)) * sideWeight)
                    .toInt().coerceIn(0, 255)
                val b = ((c and 0xFF) * centerWeight +
                    ((top and 0xFF) + (bottom and 0xFF) +
                        (left and 0xFF) + (right and 0xFF)) * sideWeight)
                    .toInt().coerceIn(0, 255)

                dstPixels[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyShapeMask(source: Bitmap, shapeMask: StickerShapeMask): Bitmap {
        if (shapeMask == StickerShapeMask.NONE) return source
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = buildShapePath(shapeMask, w.toFloat(), h.toFloat())
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawPath(path, maskPaint)
        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(source, 0f, 0f, imgPaint)
        return out
    }

    fun applyWhiteStickerContour(source: Bitmap, strokeRadiusPx: Int = 10): Bitmap {
        if (strokeRadiusPx <= 0) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val outlinePixels = IntArray(w * h)

        val rSq = strokeRadiusPx * strokeRadiusPx
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val alpha = (pixels[idx] ushr 24) and 0xFF
                if (alpha > 45) {
                    outlinePixels[idx] = Color.WHITE
                    continue
                }
                var maxNeighborAlpha = 0
                val yMin = max(0, y - strokeRadiusPx)
                val yMax = min(h - 1, y + strokeRadiusPx)
                val xMin = max(0, x - strokeRadiusPx)
                val xMax = min(w - 1, x + strokeRadiusPx)
                var dy = yMin
                while (dy <= yMax) {
                    val ddy = dy - y
                    val ddySq = ddy * ddy
                    var dx = xMin
                    while (dx <= xMax) {
                        val ddx = dx - x
                        if (ddx * ddx + ddySq <= rSq) {
                            val na = (pixels[dy * w + dx] ushr 24) and 0xFF
                            if (na > maxNeighborAlpha) maxNeighborAlpha = na
                        }
                        dx += 2
                    }
                    dy += 2
                }
                if (maxNeighborAlpha > 40) {
                    outlinePixels[idx] = (maxNeighborAlpha.coerceIn(0, 255) shl 24) or 0x00FFFFFF
                }
            }
        }
        val result = Bitmap.createBitmap(outlinePixels, w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(source, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        return result
    }

    fun applyDecoration(source: Bitmap, decoration: StickerFrameDecoration): Bitmap {
        return when (decoration) {
            StickerFrameDecoration.NONE -> source
            StickerFrameDecoration.WHITE_CONTOUR -> applyWhiteStickerContour(source, 10)
            StickerFrameDecoration.CRIMSON_FRAME -> {
                val out = source.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(out)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 14f
                    color = Color.parseColor("#B81D33")
                }
                canvas.drawRoundRect(RectF(14f, 14f, 498f, 498f), 48f, 48f, paint)
                out
            }
            StickerFrameDecoration.DARK_LUXE -> {
                val out = source.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(out)
                val outer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 16f
                    color = Color.parseColor("#14141A")
                }
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    color = Color.parseColor("#B81D33")
                }
                canvas.drawRoundRect(RectF(14f, 14f, 498f, 498f), 44f, 44f, outer)
                canvas.drawRoundRect(RectF(26f, 26f, 486f, 486f), 34f, 34f, inner)
                out
            }
            StickerFrameDecoration.ROSE_BADGE -> {
                val out = source.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(out)
                val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#B81D33")
                }
                val badgeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                    color = Color.WHITE
                }
                val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 18f
                    textAlign = Paint.Align.CENTER
                    isFakeBoldText = true
                }
                canvas.drawRoundRect(RectF(362f, 448f, 490f, 490f), 20f, 20f, badgeBg)
                canvas.drawRoundRect(RectF(362f, 448f, 490f, 490f), 20f, 20f, badgeRing)
                canvas.drawText("MOH", 426f, 475f, badgeText)
                out
            }
        }
    }

    fun encodeStaticStickerWebp(
        bitmap: Bitmap,
        outputFile: File,
        qualityMode: QualityMode
    ): Long {
        val square512 = if (bitmap.width == 512 && bitmap.height == 512) {
            bitmap
        } else {
            fitTo512Canvas(bitmap)
        }
        val targetMax = qualityMode.maxStaticBytes
        var low = 20
        var high = if (qualityMode == QualityMode.MAX_QUALITY) 96 else 78
        var bestBytes = AnimatedWebpMuxer.compressSingleFrameWebp(square512, high)

        if (bestBytes.size > targetMax) {
            var chosen = AnimatedWebpMuxer.compressSingleFrameWebp(square512, low)
            while (low <= high) {
                val mid = (low + high) / 2
                val candidate = AnimatedWebpMuxer.compressSingleFrameWebp(square512, mid)
                if (candidate.size <= targetMax) {
                    chosen = candidate
                    low = mid + 1
                } else {
                    high = mid - 1
                }
            }
            bestBytes = chosen
        }

        outputFile.parentFile?.mkdirs()
        outputFile.writeBytes(bestBytes)
        if (square512 !== bitmap) square512.recycle()
        return outputFile.length()
    }

    fun encodeAnimatedStickerWebp(
        frames: List<Bitmap>,
        frameDurationMs: Int,
        outputFile: File,
        qualityMode: QualityMode
    ): Long {
        if (frames.isEmpty()) return 0L
        val normalized = frames.map {
            if (it.width == 512 && it.height == 512) it else fitTo512Canvas(it)
        }
        val targetMax = qualityMode.maxAnimatedBytes
        val qualities = if (qualityMode == QualityMode.MAX_QUALITY) {
            listOf(84, 70, 56, 42, 30)
        } else {
            listOf(64, 48, 36, 25)
        }

        for (q in qualities) {
            AnimatedWebpMuxer.muxFramesToFile(normalized, frameDurationMs, q, outputFile)
            if (outputFile.length() <= targetMax) {
                normalized.forEachIndexed { idx, bmp -> if (bmp !== frames[idx]) bmp.recycle() }
                return outputFile.length()
            }
        }

        // If still larger than WhatsApp 500 KB cap, thin frame rate gracefully
        if (normalized.size > 8) {
            val thinned = normalized.filterIndexed { index, _ -> index % 2 == 0 }
            val adjustedDuration = (frameDurationMs * 2).coerceAtMost(1000)
            AnimatedWebpMuxer.muxFramesToFile(thinned, adjustedDuration, 32, outputFile)
        }
        normalized.forEachIndexed { idx, bmp -> if (bmp !== frames[idx]) bmp.recycle() }
        return outputFile.length()
    }

    fun saveTrayIcon(source: Bitmap, outputFile: File) {
        val scaled = Bitmap.createScaledBitmap(source, 96, 96, true)
        outputFile.parentFile?.mkdirs()
        outputFile.outputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        scaled.recycle()
    }

    fun saveCoverPng(source: Bitmap, outputFile: File) {
        val scaled = fitTo512Canvas(source, paddingFraction = 0.02f)
        outputFile.parentFile?.mkdirs()
        outputFile.outputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        scaled.recycle()
    }

    private fun buildShapePath(shape: StickerShapeMask, w: Float, h: Float): Path {
        val path = Path()
        val pad = min(w, h) * 0.05f
        val rect = RectF(pad, pad, w - pad, h - pad)
        when (shape) {
            StickerShapeMask.NONE -> path.addRect(0f, 0f, w, h, Path.Direction.CW)
            StickerShapeMask.ROUNDED_SQUARE -> path.addRoundRect(rect, w * 0.18f, h * 0.18f, Path.Direction.CW)
            StickerShapeMask.CIRCLE -> path.addOval(rect, Path.Direction.CW)
            StickerShapeMask.HEART -> {
                val cx = w / 2f
                path.moveTo(cx, h * 0.88f)
                path.cubicTo(w * 0.05f, h * 0.56f, w * 0.08f, h * 0.14f, cx, h * 0.34f)
                path.cubicTo(w * 0.92f, h * 0.14f, w * 0.95f, h * 0.56f, cx, h * 0.88f)
                path.close()
            }
            StickerShapeMask.STAR -> {
                val cx = w / 2f
                val cy = h / 2f
                val outerR = min(w, h) * 0.45f
                val innerR = outerR * 0.44f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val angle = -PI / 2.0 + i * PI / 5.0
                    val px = cx + (r * cos(angle)).toFloat()
                    val py = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
        }
        return path
    }
}
