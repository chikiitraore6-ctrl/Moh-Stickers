package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object BackgroundCutoutProcessor {

    /**
     * Border-seeded adaptive flood-fill with edge gradient barrier and soft alpha feathering.
     * 100% offline deterministic segmentation that works without cloud models.
     */
    fun autoRemoveBackground(source: Bitmap, sensitivity: Int = 36): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        // Seed all opaque perimeter pixels
        for (x in 0 until w) {
            val topIdx = x
            val botIdx = (h - 1) * w + x
            if ((pixels[topIdx] ushr 24) > 20) {
                visited[topIdx] = true
                queue[tail++] = topIdx
            }
            if (!visited[botIdx] && (pixels[botIdx] ushr 24) > 20) {
                visited[botIdx] = true
                queue[tail++] = botIdx
            }
        }
        for (y in 1 until h - 1) {
            val leftIdx = y * w
            val rightIdx = y * w + (w - 1)
            if (!visited[leftIdx] && (pixels[leftIdx] ushr 24) > 20) {
                visited[leftIdx] = true
                queue[tail++] = leftIdx
            }
            if (!visited[rightIdx] && (pixels[rightIdx] ushr 24) > 20) {
                visited[rightIdx] = true
                queue[tail++] = rightIdx
            }
        }

        // Compute average border color to also anchor uniform backgrounds
        val cornerColors = listOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[(h - 1) * w + (w - 1)]
        )

        val maxStepDist = sensitivity * 3.1f
        val maxCornerDist = sensitivity * 4.2f

        while (head < tail) {
            val idx = queue[head++]
            val px = idx % w
            val py = idx / w
            val currentColor = pixels[idx]

            val neighbors = intArrayOf(
                if (px > 0) idx - 1 else -1,
                if (px < w - 1) idx + 1 else -1,
                if (py > 0) idx - w else -1,
                if (py < h - 1) idx + w else -1
            )
            for (nIdx in neighbors) {
                if (nIdx < 0 || visited[nIdx]) continue
                val nc = pixels[nIdx]
                if ((nc ushr 24) <= 10) {
                    visited[nIdx] = true
                    queue[tail++] = nIdx
                    continue
                }
                val stepDist = colorDistance(currentColor, nc)
                val cornerDist = cornerColors.minOf { colorDistance(it, nc) }
                if (stepDist <= maxStepDist && cornerDist <= maxCornerDist) {
                    visited[nIdx] = true
                    queue[tail++] = nIdx
                }
            }
        }

        val outPixels = pixels.copyOf()
        for (i in outPixels.indices) {
            if (visited[i]) {
                outPixels[i] = 0x00000000
            }
        }

        // 1px boundary feathering for smooth cutout edges
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                if (visited[idx]) continue
                var bgNeighbors = 0
                if (visited[idx - 1]) bgNeighbors++
                if (visited[idx + 1]) bgNeighbors++
                if (visited[idx - w]) bgNeighbors++
                if (visited[idx + w]) bgNeighbors++
                if (bgNeighbors > 0) {
                    val c = outPixels[idx]
                    val a = ((c ushr 24) and 0xFF) * (1f - bgNeighbors * 0.16f)
                    outPixels[idx] = ((a.toInt().coerceIn(0, 255)) shl 24) or (c and 0x00FFFFFF)
                }
            }
        }

        return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Magic Wand: flood-erases contiguous similar colors starting from tapped normalized coordinate.
     */
    fun magicWandEraseAt(
        source: Bitmap,
        normX: Float,
        normY: Float,
        tolerance: Int = 36
    ): Bitmap {
        val w = source.width
        val h = source.height
        val startX = (normX * w).toInt().coerceIn(0, w - 1)
        val startY = (normY * h).toInt().coerceIn(0, h - 1)
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val startIdx = startY * w + startX
        val seedColor = pixels[startIdx]
        if ((seedColor ushr 24) == 0) return source.copy(Bitmap.Config.ARGB_8888, true)

        val maxDist = tolerance * 3.4f
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0
        visited[startIdx] = true
        queue[tail++] = startIdx

        while (head < tail) {
            val idx = queue[head++]
            pixels[idx] = 0x00000000
            val px = idx % w
            val py = idx / w
            val neighbors = intArrayOf(
                if (px > 0) idx - 1 else -1,
                if (px < w - 1) idx + 1 else -1,
                if (py > 0) idx - w else -1,
                if (py < h - 1) idx + w else -1
            )
            for (nIdx in neighbors) {
                if (nIdx < 0 || visited[nIdx]) continue
                val nc = pixels[nIdx]
                if ((nc ushr 24) > 10 && colorDistance(seedColor, nc) <= maxDist) {
                    visited[nIdx] = true
                    queue[tail++] = nIdx
                }
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun eraseBrushPath(
        source: Bitmap,
        points: List<Pair<Float, Float>>,
        radiusNorm: Float = 0.045f
    ): Bitmap {
        if (points.isEmpty()) return source
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = radiusNorm * min(source.width, source.height) * 2f
        }
        if (points.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(
                points[0].first * source.width,
                points[0].second * source.height,
                radiusNorm * min(source.width, source.height),
                paint
            )
        } else {
            val path = Path()
            path.moveTo(points[0].first * source.width, points[0].second * source.height)
            for (i in 1 until points.size) {
                path.lineTo(points[i].first * source.width, points[i].second * source.height)
            }
            canvas.drawPath(path, paint)
        }
        return out
    }

    fun applyManualLassoCutout(
        source: Bitmap,
        polygonNorm: List<Pair<Float, Float>>
    ): Bitmap {
        if (polygonNorm.size < 3) return source
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = Path()
        path.moveTo(polygonNorm[0].first * w, polygonNorm[0].second * h)
        for (i in 1 until polygonNorm.size) {
            path.lineTo(polygonNorm[i].first * w, polygonNorm[i].second * h)
        }
        path.close()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawBitmap(
            source,
            0f,
            0f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
        )
        return out
    }

    private fun colorDistance(c1: Int, c2: Int): Float {
        val dr = abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF))
        val dg = abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF))
        val db = abs((c1 and 0xFF) - (c2 and 0xFF))
        return dr * 0.30f + dg * 0.59f + db * 0.11f + max(max(dr, dg), db) * 0.65f
    }
}
