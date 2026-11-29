package com.example.engine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.domain.model.DrawStrokeSpec
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextOverlaySpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

object StickerTextRenderer {

    fun drawOverlaysOnCanvas(
        context: Context,
        canvas: Canvas,
        width: Int,
        height: Int,
        drawStrokes: List<DrawStrokeSpec>,
        textOverlays: List<TextOverlaySpec>,
        animProgress: Float = 1.0f
    ) {
        // 1. Freehand draw strokes
        for (stroke in drawStrokes) {
            if (stroke.points.isEmpty()) continue
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.colorArgb
                strokeWidth = stroke.strokeWidthNorm * width
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            if (stroke.points.size == 1) {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(
                    stroke.points[0].first * width,
                    stroke.points[0].second * height,
                    (stroke.strokeWidthNorm * width) / 2f,
                    paint
                )
            } else {
                val path = Path()
                path.moveTo(stroke.points[0].first * width, stroke.points[0].second * height)
                for (i in 1 until stroke.points.size) {
                    path.lineTo(stroke.points[i].first * width, stroke.points[i].second * height)
                }
                canvas.drawPath(path, paint)
            }
        }

        // 2. Text overlays with full font, stroke, shadow, pill bg, spacing, opacity & animation support
        for (overlay in textOverlays) {
            if (overlay.text.isBlank()) continue
            val baseTypeface = runCatching {
                ResourcesCompat.getFont(context, overlay.fontChoice.fontResId)
            }.getOrNull() ?: Typeface.DEFAULT
            val typefaceStyle = when {
                overlay.isBold && overlay.isItalic -> Typeface.BOLD_ITALIC
                overlay.isBold -> Typeface.BOLD
                overlay.isItalic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            val styledTypeface = Typeface.create(baseTypeface, typefaceStyle)

            val animState = computeAnimationTransform(overlay.animation, animProgress, width.toFloat())
            val effectiveAlpha = (animState.alpha * overlay.alphaFraction).coerceIn(0f, 1f)
            val alphaMult = (effectiveAlpha * 255).toInt().coerceIn(0, 255)
            if (alphaMult == 0) continue

            val paintAlign = when (overlay.textAlign) {
                com.example.domain.model.StickerTextAlignment.LEFT -> Paint.Align.LEFT
                com.example.domain.model.StickerTextAlignment.CENTER -> Paint.Align.CENTER
                com.example.domain.model.StickerTextAlignment.RIGHT -> Paint.Align.RIGHT
            }

            val baseTextSize = 54f * overlay.scale
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = styledTypeface
                textSize = baseTextSize
                color = applyAlpha(overlay.textColorArgb, effectiveAlpha)
                textAlign = paintAlign
                letterSpacing = overlay.letterSpacingEm
                isFakeBoldText = overlay.isBold
                if (overlay.shadowEnabled) {
                    setShadowLayer(8f, 0f, 4f, applyAlpha(Color.BLACK, effectiveAlpha * 0.8f))
                }
            }

            val strokePaint = if (overlay.strokeWidthPx > 0.5f) {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.typeface = styledTypeface
                    textSize = baseTextSize
                    color = applyAlpha(overlay.strokeColorArgb, effectiveAlpha)
                    textAlign = paintAlign
                    letterSpacing = overlay.letterSpacingEm
                    isFakeBoldText = overlay.isBold
                    style = Paint.Style.STROKE
                    strokeWidth = overlay.strokeWidthPx * overlay.scale
                    strokeJoin = Paint.Join.ROUND
                }
            } else null

            val lines = overlay.text.split("\n")
            val lineHeight = fillPaint.fontSpacing
            val totalHeight = lineHeight * lines.size
            val maxLineWidth = lines.maxOfOrNull { fillPaint.measureText(it) } ?: 0f

            canvas.save()
            val cx = overlay.normalizedX * width + animState.tx
            val cy = overlay.normalizedY * height + animState.ty
            canvas.translate(cx, cy)
            canvas.rotate(overlay.rotationDeg + animState.rotationDeg)
            canvas.scale(animState.scale, animState.scale)

            val topOffset = -((lines.size - 1) * lineHeight) / 2f
            overlay.backgroundColorArgb?.let { bgColor ->
                val padX = 22f * overlay.scale
                val padY = 14f * overlay.scale
                val leftX = when (overlay.textAlign) {
                    com.example.domain.model.StickerTextAlignment.LEFT -> -padX
                    com.example.domain.model.StickerTextAlignment.CENTER -> -maxLineWidth / 2f - padX
                    com.example.domain.model.StickerTextAlignment.RIGHT -> -maxLineWidth - padX
                }
                val rightX = leftX + maxLineWidth + padX * 2f
                val metrics = fillPaint.fontMetrics
                val bgTop = topOffset + metrics.ascent - padY
                val bgBottom = topOffset + (lines.size - 1) * lineHeight + metrics.descent + padY
                val bgRect = RectF(leftX, bgTop, rightX, bgBottom)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = applyAlpha(bgColor, effectiveAlpha)
                }
                val corner = overlay.bgCornerRadiusPx * overlay.scale
                canvas.drawRoundRect(bgRect, corner, corner, bgPaint)
            }

            lines.forEachIndexed { idx, line ->
                val yPos = topOffset + idx * lineHeight
                strokePaint?.let { canvas.drawText(line, 0f, yPos, it) }
                canvas.drawText(line, 0f, yPos, fillPaint)
            }
            canvas.restore()
        }
    }

    data class TextAnimTransform(
        val alpha: Float = 1f,
        val scale: Float = 1f,
        val tx: Float = 0f,
        val ty: Float = 0f,
        val rotationDeg: Float = 0f
    )

    fun computeAnimationTransform(
        type: TextAnimationType,
        progress: Float,
        canvasWidth: Float
    ): TextAnimTransform {
        val t = progress.coerceIn(0f, 1f)
        return when (type) {
            TextAnimationType.NONE -> TextAnimTransform()
            TextAnimationType.FADE_IN -> {
                val a = if (t < 0.5f) (t / 0.5f) else 1f
                TextAnimTransform(alpha = a)
            }
            TextAnimationType.BLINK -> {
                val a = if ((t * 4f).toInt() % 2 == 0) 1f else 0.18f
                TextAnimTransform(alpha = a)
            }
            TextAnimationType.ZOOM -> {
                val s = 0.65f + 0.45f * sin(t * PI).toFloat()
                TextAnimTransform(scale = s)
            }
            TextAnimationType.SLIDE -> {
                val ease = if (t < 0.5f) (t * 2f) else 1f
                val tx = -canvasWidth * 0.45f * (1f - ease)
                TextAnimTransform(tx = tx, alpha = ease.coerceAtLeast(0.2f))
            }
            TextAnimationType.ROTATE -> {
                val angle = sin(t * 2f * PI).toFloat() * 16f
                TextAnimTransform(rotationDeg = angle)
            }
            TextAnimationType.BOUNCE -> {
                val bounce = -abs(sin(t * 2f * PI).toFloat()) * 36f
                TextAnimTransform(ty = bounce)
            }
            TextAnimationType.SCROLL -> {
                val tx = (0.5f - t) * canvasWidth * 1.1f
                TextAnimTransform(tx = tx)
            }
        }
    }

    private fun applyAlpha(argb: Int, alphaFraction: Float): Int {
        val baseA = (argb ushr 24) and 0xFF
        val newA = (baseA * alphaFraction.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (newA shl 24) or (argb and 0x00FFFFFF)
    }
}
