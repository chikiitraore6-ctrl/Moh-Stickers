package com.example.domain.model

import com.example.R
import org.json.JSONArray
import org.json.JSONObject

enum class StickerType(val labelFr: String) {
    STATIC("Statique"),
    ANIMATED_WEBP("Animé"),
    PHOTO_SEQUENCE("Séquence"),
    SOUND_CLIP("Sonore");

    val isAnimatedVisual: Boolean
        get() = this == ANIMATED_WEBP || this == PHOTO_SEQUENCE
}

enum class QualityMode(val labelFr: String, val maxStaticBytes: Int, val maxAnimatedBytes: Int) {
    MAX_QUALITY("Qualité maximale", 98_000, 485_000),
    LIGHTWEIGHT("Fichier léger", 55_000, 290_000)
}

enum class TextAnimationType(val labelFr: String) {
    NONE("Fixe"),
    FADE_IN("Apparition"),
    BLINK("Clignotement"),
    ZOOM("Zoom"),
    SLIDE("Glissement"),
    ROTATE("Rotation"),
    BOUNCE("Rebond"),
    SCROLL("Défilement")
}

enum class StickerFontChoice(val labelFr: String, val fontResId: Int) {
    MODERNE("Moderne", R.font.plus_jakarta_sans),
    EDITORIAL("Éditorial", R.font.cormorant_garamond),
    IMPACT("Impact", R.font.bebas_neue),
    MANUSCRIT("Manuscrit", R.font.pacifico),
    TECH("Technique", R.font.jetbrains_mono)
}

enum class StickerShapeMask(val labelFr: String) {
    NONE("Libre"),
    ROUNDED_SQUARE("Carré doux"),
    CIRCLE("Cercle"),
    HEART("Cœur"),
    STAR("Étoile")
}

enum class StickerFrameDecoration(val labelFr: String) {
    NONE("Aucun"),
    WHITE_CONTOUR("Contour blanc"),
    CRIMSON_FRAME("Cadre MOH rouge"),
    DARK_LUXE("Cadre noir élégant"),
    ROSE_BADGE("Sceau Rose")
}

enum class StickerTextAlignment(val labelFr: String) {
    LEFT("Gauche"),
    CENTER("Centre"),
    RIGHT("Droite")
}

data class TextOverlaySpec(
    val id: String,
    val text: String,
    val fontChoice: StickerFontChoice = StickerFontChoice.IMPACT,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val strokeColorArgb: Int = 0xFF000000.toInt(),
    val strokeWidthPx: Float = 6f,
    val shadowEnabled: Boolean = true,
    val backgroundColorArgb: Int? = null,
    val bgCornerRadiusPx: Float = 18f,
    val alphaFraction: Float = 1.0f,
    val letterSpacingEm: Float = 0f,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val textAlign: StickerTextAlignment = StickerTextAlignment.CENTER,
    val animation: TextAnimationType = TextAnimationType.NONE,
    val normalizedX: Float = 0.5f,
    val normalizedY: Float = 0.80f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("text", text)
        put("fontChoice", fontChoice.name)
        put("textColorArgb", textColorArgb)
        put("strokeColorArgb", strokeColorArgb)
        put("strokeWidthPx", strokeWidthPx.toDouble())
        put("shadowEnabled", shadowEnabled)
        if (backgroundColorArgb != null) put("backgroundColorArgb", backgroundColorArgb)
        put("bgCornerRadiusPx", bgCornerRadiusPx.toDouble())
        put("alphaFraction", alphaFraction.toDouble())
        put("letterSpacingEm", letterSpacingEm.toDouble())
        put("isBold", isBold)
        put("isItalic", isItalic)
        put("textAlign", textAlign.name)
        put("animation", animation.name)
        put("normalizedX", normalizedX.toDouble())
        put("normalizedY", normalizedY.toDouble())
        put("scale", scale.toDouble())
        put("rotationDeg", rotationDeg.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): TextOverlaySpec = TextOverlaySpec(
            id = obj.optString("id", System.nanoTime().toString()),
            text = obj.optString("text", ""),
            fontChoice = StickerFontChoice.entries.find { it.name == obj.optString("fontChoice") }
                ?: StickerFontChoice.IMPACT,
            textColorArgb = obj.optInt("textColorArgb", 0xFFFFFFFF.toInt()),
            strokeColorArgb = obj.optInt("strokeColorArgb", 0xFF000000.toInt()),
            strokeWidthPx = obj.optDouble("strokeWidthPx", 6.0).toFloat(),
            shadowEnabled = obj.optBoolean("shadowEnabled", true),
            backgroundColorArgb = if (obj.has("backgroundColorArgb")) obj.getInt("backgroundColorArgb") else null,
            bgCornerRadiusPx = obj.optDouble("bgCornerRadiusPx", 18.0).toFloat(),
            alphaFraction = obj.optDouble("alphaFraction", 1.0).toFloat(),
            letterSpacingEm = obj.optDouble("letterSpacingEm", 0.0).toFloat(),
            isBold = obj.optBoolean("isBold", false),
            isItalic = obj.optBoolean("isItalic", false),
            textAlign = StickerTextAlignment.entries.find { it.name == obj.optString("textAlign") }
                ?: StickerTextAlignment.CENTER,
            animation = TextAnimationType.entries.find { it.name == obj.optString("animation") }
                ?: TextAnimationType.NONE,
            normalizedX = obj.optDouble("normalizedX", 0.5).toFloat(),
            normalizedY = obj.optDouble("normalizedY", 0.8).toFloat(),
            scale = obj.optDouble("scale", 1.0).toFloat(),
            rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat()
        )
    }
}

data class DrawStrokeSpec(
    val colorArgb: Int,
    val strokeWidthNorm: Float,
    val points: List<Pair<Float, Float>>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("colorArgb", colorArgb)
        put("strokeWidthNorm", strokeWidthNorm.toDouble())
        val pts = JSONArray()
        points.forEach { (x, y) ->
            pts.put(JSONArray().apply {
                put(x.toDouble())
                put(y.toDouble())
            })
        }
        put("points", pts)
    }

    companion object {
        fun fromJson(obj: JSONObject): DrawStrokeSpec {
            val ptsArr = obj.optJSONArray("points") ?: JSONArray()
            val pts = buildList {
                for (i in 0 until ptsArr.length()) {
                    val pair = ptsArr.optJSONArray(i) ?: continue
                    add(pair.optDouble(0, 0.0).toFloat() to pair.optDouble(1, 0.0).toFloat())
                }
            }
            return DrawStrokeSpec(
                colorArgb = obj.optInt("colorArgb", 0xFFB81D33.toInt()),
                strokeWidthNorm = obj.optDouble("strokeWidthNorm", 0.015).toFloat(),
                points = pts
            )
        }
    }
}

data class StickerEditRecipe(
    val shapeMask: StickerShapeMask = StickerShapeMask.NONE,
    val frameDecoration: StickerFrameDecoration = StickerFrameDecoration.NONE,
    val whiteOutlineWidthPx: Float = 0f,
    val sharpenIntensity: Float = 0.25f,
    val qualityMode: QualityMode = QualityMode.MAX_QUALITY,
    val paddingFraction: Float = 0.04f,
    val watermarkText: TextOverlaySpec? = null
)

data class VideoHighlight(
    val startMs: Long,
    val endMs: Long,
    val score: Float,
    val label: String
)

enum class ConversionSeverity {
    READY,
    CONVERTED,
    WARNING,
    UNSUPPORTED
}

data class ConversionReport(
    val sourceName: String,
    val detectedFormat: String,
    val targetFormat: String,
    val severity: ConversionSeverity,
    val message: String,
    val outputFilePath: String? = null,
    val sourceBackupPath: String? = null,
    val audioFilePath: String? = null,
    val stickerType: StickerType = StickerType.STATIC,
    val width: Int = 512,
    val height: Int = 512,
    val fileSizeBytes: Long = 0L
)

data class DuplicateGroup(
    val id: String,
    val isExact: Boolean,
    val similarityPercent: Int,
    val packIds: List<String>,
    val stickerIds: List<String>
)

data class RepairEntry(
    val packId: String,
    val packName: String,
    val stickerId: String?,
    val issue: String,
    val repaired: Boolean,
    val detail: String
)

data class RepairReport(
    val scannedPacks: Int,
    val scannedStickers: Int,
    val repairedCount: Int,
    val unrecoverableCount: Int,
    val entries: List<RepairEntry>
)

data class WhatsAppComplianceResult(
    val isCompatible: Boolean,
    val issues: List<String>,
    val stickerCount: Int,
    val isAnimatedPack: Boolean
)
