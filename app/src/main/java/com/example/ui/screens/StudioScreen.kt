package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StudioDraftEntity
import com.example.domain.model.DrawStrokeSpec
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerFontChoice
import com.example.domain.model.StickerFrameDecoration
import com.example.domain.model.StickerShapeMask
import com.example.domain.model.StickerTextAlignment
import com.example.domain.model.StickerType
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextOverlaySpec
import com.example.engine.BackgroundCutoutProcessor
import com.example.engine.StickerTextRenderer
import com.example.ui.MohViewModel
import com.example.ui.components.CheckerboardBackground
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class StudioPrimaryMode(val labelFr: String) {
    PHOTO("Photo"),
    VIDEO("Vidéo"),
    SEQUENCE("Séquence"),
    SOUND("Sonore")
}

private enum class PhotoToolTab(val labelFr: String) {
    CUTOUT("Détourage"),
    CROP("Recadrage"),
    TEXT("Texte"),
    DRAW("Dessin & Cadres"),
    QUALITY("Qualité")
}

private enum class CanvasPointerAction(val labelFr: String) {
    NONE("Navigation"),
    MOVE_TEXT("Déplacer le texte"),
    MAGIC_WAND("Gomme magique (toucher)"),
    ERASE_BRUSH("Gomme manuelle"),
    LASSO_CUTOUT("Découpe lasso"),
    DRAW_BRUSH("Pinceau dessin")
}

@Composable
fun StudioScreen(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    initialTargetPackId: String?,
    resumeDraft: StudioDraftEntity?,
    onConsumeResumeDraft: () -> Unit,
    onStickerSavedToPack: (String) -> Unit
) {
    var activeMode by remember { mutableStateOf(StudioPrimaryMode.PHOTO) }
    var targetPackId by remember(initialTargetPackId) { mutableStateOf(initialTargetPackId) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Studio de Création", style = MaterialTheme.typography.headlineLarge, color = PureWhite)
                    Text(
                        "Produisez des stickers statiques, animés, vidéo ou sonores avec sauvegarde automatique.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoolGrey
                    )
                }
            }

            // Segmented studio mode selector
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(StudioPrimaryMode.entries) { mode ->
                        FilterChip(
                            selected = activeMode == mode,
                            onClick = { activeMode = mode },
                            label = { Text(mode.labelFr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPrimary,
                                selectedLabelColor = PureWhite,
                                containerColor = ElevatedSurface,
                                labelColor = CoolGrey
                            ),
                            modifier = Modifier.testTag("studio_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            item {
                when (activeMode) {
                    StudioPrimaryMode.PHOTO -> PhotoStudioPane(
                        viewModel = viewModel,
                        packs = packs,
                        selectedPackId = targetPackId,
                        onSelectPackId = { targetPackId = it },
                        resumeDraft = resumeDraft,
                        onConsumeResumeDraft = onConsumeResumeDraft,
                        onSavedToPack = onStickerSavedToPack
                    )
                    StudioPrimaryMode.VIDEO -> VideoStudioPane(
                        viewModel = viewModel,
                        packs = packs,
                        selectedPackId = targetPackId,
                        onSelectPackId = { targetPackId = it },
                        onSavedToPack = onStickerSavedToPack
                    )
                    StudioPrimaryMode.SEQUENCE -> MultiPhotoSequencePane(
                        viewModel = viewModel,
                        packs = packs,
                        selectedPackId = targetPackId,
                        onSelectPackId = { targetPackId = it },
                        onSavedToPack = onStickerSavedToPack
                    )
                    StudioPrimaryMode.SOUND -> SoundCreationPane(
                        viewModel = viewModel,
                        packs = packs,
                        selectedPackId = targetPackId,
                        onSelectPackId = { targetPackId = it },
                        onSavedToPack = onStickerSavedToPack
                    )
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
        }
    }
}

@Composable
private fun PhotoStudioPane(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    selectedPackId: String?,
    onSelectPackId: (String?) -> Unit,
    resumeDraft: StudioDraftEntity?,
    onConsumeResumeDraft: () -> Unit,
    onSavedToPack: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var originalFile by remember { mutableStateOf<File?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val undoStack = remember { mutableStateListOf<Bitmap>() }

    var activeToolTab by remember { mutableStateOf(PhotoToolTab.CUTOUT) }
    var pointerAction by remember { mutableStateOf(CanvasPointerAction.NONE) }
    var magicTolerance by remember { mutableIntStateOf(38) }

    // Transform & framing
    var zoom by remember { mutableFloatStateOf(1f) }
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var shapeMask by remember { mutableStateOf(StickerShapeMask.NONE) }
    var decoration by remember { mutableStateOf(StickerFrameDecoration.NONE) }

    // Quality
    var sharpenIntensity by remember { mutableFloatStateOf(0.2f) }
    var qualityMode by remember { mutableStateOf(QualityMode.MAX_QUALITY) }

    // Text & Draw layers
    val textOverlays = remember { mutableStateListOf<TextOverlaySpec>() }
    val drawStrokes = remember { mutableStateListOf<DrawStrokeSpec>() }
    var drawColorArgb by remember { mutableIntStateOf(0xFFB81D33.toInt()) }
    var drawThickness by remember { mutableFloatStateOf(0.018f) }

    // Selected text layer & composer state (edits selected layer live, or prepares a new layer)
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var draftText by remember { mutableStateOf("") }
    var draftFont by remember { mutableStateOf(StickerFontChoice.IMPACT) }
    var draftTextColor by remember { mutableIntStateOf(0xFFFFFFFF.toInt()) }
    var draftStrokeColor by remember { mutableIntStateOf(0xFF000000.toInt()) }
    var draftStrokeWidth by remember { mutableFloatStateOf(6f) }
    var draftBgColor by remember { mutableStateOf<Int?>(null) }
    var draftBgCorner by remember { mutableFloatStateOf(18f) }
    var draftShadow by remember { mutableStateOf(true) }
    var draftBold by remember { mutableStateOf(false) }
    var draftItalic by remember { mutableStateOf(false) }
    var draftAlpha by remember { mutableFloatStateOf(1f) }
    var draftLetterSpacing by remember { mutableFloatStateOf(0f) }
    var draftTextAlign by remember { mutableStateOf(StickerTextAlignment.CENTER) }
    var draftAnim by remember { mutableStateOf(TextAnimationType.NONE) }
    var draftTextX by remember { mutableFloatStateOf(0.5f) }
    var draftTextY by remember { mutableFloatStateOf(0.82f) }
    var draftTextScale by remember { mutableFloatStateOf(1.0f) }
    var draftTextRotation by remember { mutableFloatStateOf(0f) }

    fun loadFieldsFromOverlay(spec: TextOverlaySpec) {
        selectedTextId = spec.id
        draftText = spec.text
        draftFont = spec.fontChoice
        draftTextColor = spec.textColorArgb
        draftStrokeColor = spec.strokeColorArgb
        draftStrokeWidth = spec.strokeWidthPx
        draftBgColor = spec.backgroundColorArgb
        draftBgCorner = spec.bgCornerRadiusPx
        draftShadow = spec.shadowEnabled
        draftBold = spec.isBold
        draftItalic = spec.isItalic
        draftAlpha = spec.alphaFraction
        draftLetterSpacing = spec.letterSpacingEm
        draftTextAlign = spec.textAlign
        draftAnim = spec.animation
        draftTextX = spec.normalizedX
        draftTextY = spec.normalizedY
        draftTextScale = spec.scale
        draftTextRotation = spec.rotationDeg
    }

    fun buildCurrentSpec(id: String): TextOverlaySpec = TextOverlaySpec(
        id = id,
        text = draftText,
        fontChoice = draftFont,
        textColorArgb = draftTextColor,
        strokeColorArgb = draftStrokeColor,
        strokeWidthPx = draftStrokeWidth,
        shadowEnabled = draftShadow,
        backgroundColorArgb = draftBgColor,
        bgCornerRadiusPx = draftBgCorner,
        alphaFraction = draftAlpha,
        letterSpacingEm = draftLetterSpacing,
        isBold = draftBold,
        isItalic = draftItalic,
        textAlign = draftTextAlign,
        animation = draftAnim,
        normalizedX = draftTextX,
        normalizedY = draftTextY,
        scale = draftTextScale,
        rotationDeg = draftTextRotation
    )

    fun syncSelectedLayerIfAny() {
        val id = selectedTextId ?: return
        val idx = textOverlays.indexOfFirst { it.id == id }
        if (idx >= 0) {
            textOverlays[idx] = buildCurrentSpec(id)
        }
    }

    // Active finger drag path
    val activeDragPoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var animPreviewProgress by remember { mutableFloatStateOf(1f) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    // Restore from Auto-Recovery Draft if requested
    LaunchedEffect(resumeDraft) {
        val draft = resumeDraft ?: return@LaunchedEffect
        val srcPath = draft.sourceFilePath
        if (!srcPath.isNullOrBlank() && File(srcPath).exists()) {
            val loaded = withContext(Dispatchers.IO) {
                BitmapFactory.decodeFile(srcPath)?.let { raw ->
                    val fit = viewModel.container.qualityEngine.fitTo512Canvas(raw)
                    raw.recycle()
                    fit
                }
            }
            if (loaded != null) {
                originalFile = File(srcPath)
                workingBitmap = loaded
                runCatching {
                    val json = JSONObject(draft.draftJson)
                    zoom = json.optDouble("zoom", 1.0).toFloat()
                    rotationDeg = json.optDouble("rotationDeg", 0.0).toFloat()
                    sharpenIntensity = json.optDouble("sharpen", 0.2).toFloat()
                    shapeMask = StickerShapeMask.entries.find { it.name == json.optString("shapeMask") } ?: StickerShapeMask.NONE
                    decoration = StickerFrameDecoration.entries.find { it.name == json.optString("decoration") } ?: StickerFrameDecoration.NONE
                    textOverlays.clear()
                    val arr = json.optJSONArray("texts") ?: JSONArray()
                    for (i in 0 until arr.length()) textOverlays.add(TextOverlaySpec.fromJson(arr.getJSONObject(i)))
                    drawStrokes.clear()
                    val sArr = json.optJSONArray("strokes") ?: JSONArray()
                    for (i in 0 until sArr.length()) drawStrokes.add(DrawStrokeSpec.fromJson(sArr.getJSONObject(i)))
                }
                viewModel.emitMessage("Session studio restaurée avec succès.")
            }
        }
        onConsumeResumeDraft()
    }

    // Continuous MOH Auto-Recovery saving
    LaunchedEffect(
        originalFile, zoom, rotationDeg, shapeMask, decoration, sharpenIntensity,
        textOverlays.toList(), drawStrokes.toList()
    ) {
        val src = originalFile ?: return@LaunchedEffect
        delay(600L)
        val json = JSONObject().apply {
            put("zoom", zoom.toDouble())
            put("rotationDeg", rotationDeg.toDouble())
            put("sharpen", sharpenIntensity.toDouble())
            put("shapeMask", shapeMask.name)
            put("decoration", decoration.name)
            put("texts", JSONArray().apply { textOverlays.forEach { put(it.toJson()) } })
            put("strokes", JSONArray().apply { drawStrokes.forEach { put(it.toJson()) } })
        }.toString()
        viewModel.container.repository.saveAutoRecoveryDraft(
            mode = "PHOTO",
            targetPackId = selectedPackId,
            editingStickerId = null,
            sourceFilePath = src.absolutePath,
            draftJson = json
        )
    }

    // Animate preview ticker if any text has animation
    val hasAnimatedText = textOverlays.any { it.animation != TextAnimationType.NONE }
    LaunchedEffect(hasAnimatedText) {
        if (hasAnimatedText) {
            var t = 0f
            while (true) {
                animPreviewProgress = t
                t = (t + 0.05f) % 1f
                delay(75L)
            }
        } else {
            animPreviewProgress = 1f
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val orig = withContext(Dispatchers.IO) {
                    viewModel.container.fileStorage.copyUriToOriginal(uri, "photo_${UUID.randomUUID()}", "png")
                } ?: return@launch
                val bmp = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(orig.absolutePath)?.let { raw ->
                        val fit = viewModel.container.qualityEngine.fitTo512Canvas(raw)
                        raw.recycle()
                        fit
                    }
                }
                if (bmp != null) {
                    undoStack.clear()
                    originalFile = orig
                    workingBitmap = bmp
                    zoom = 1f
                    rotationDeg = 0f
                    textOverlays.clear()
                    drawStrokes.clear()
                }
            }
        }
    }

    // Compute live composed preview bitmap for the canvas
    val composedPreview = remember(
        workingBitmap, zoom, rotationDeg, shapeMask, decoration, sharpenIntensity,
        textOverlays.toList(), drawStrokes.toList(), animPreviewProgress
    ) {
        val base = workingBitmap ?: return@remember null
        val qe = viewModel.container.qualityEngine
        var bmp = qe.fitTo512Canvas(base, paddingFraction = 0.03f, zoom = zoom, rotationDeg = rotationDeg)
        if (shapeMask != StickerShapeMask.NONE) {
            val masked = qe.applyShapeMask(bmp, shapeMask)
            bmp.recycle()
            bmp = masked
        }
        if (decoration != StickerFrameDecoration.NONE) {
            val deco = qe.applyDecoration(bmp, decoration)
            bmp.recycle()
            bmp = deco
        }
        if (sharpenIntensity > 0.05f) {
            val sharp = qe.applySharpen(bmp, sharpenIntensity)
            bmp.recycle()
            bmp = sharp
        }
        if (drawStrokes.isNotEmpty() || textOverlays.isNotEmpty()) {
            StickerTextRenderer.drawOverlaysOnCanvas(
                context = context,
                canvas = Canvas(bmp),
                width = 512,
                height = 512,
                drawStrokes = drawStrokes,
                textOverlays = textOverlays,
                animProgress = animPreviewProgress
            )
        }
        bmp
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("pick_photo_button")
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (workingBitmap == null) "Choisir une photo" else "Changer de photo")
            }

            if (undoStack.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        workingBitmap = undoStack.removeAt(undoStack.lastIndex)
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.Undo, contentDescription = "Annuler la dernière retouche")
                }
            }
        }

        if (composedPreview != null && workingBitmap != null) {
            // Interactive Sticker Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = if (pointerAction != CanvasPointerAction.NONE) 2.dp else 1.dp,
                        color = if (pointerAction != CanvasPointerAction.NONE) CrimsonPrimary else SubtleBorder,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .pointerInput(pointerAction, magicTolerance, workingBitmap, drawColorArgb, drawThickness, selectedTextId) {
                        if (pointerAction == CanvasPointerAction.MAGIC_WAND) {
                            detectTapGestures { offset ->
                                val bmp = workingBitmap ?: return@detectTapGestures
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                undoStack.add(bmp)
                                workingBitmap = BackgroundCutoutProcessor.magicWandEraseAt(bmp, nx, ny, magicTolerance)
                            }
                        } else if (pointerAction == CanvasPointerAction.MOVE_TEXT) {
                            var activeLayerIdx = -1
                            detectDragGestures(
                                onDragStart = { start ->
                                    val sx = (start.x / size.width).coerceIn(0f, 1f)
                                    val sy = (start.y / size.height).coerceIn(0f, 1f)
                                    if (textOverlays.isNotEmpty()) {
                                        val bySelected = selectedTextId?.let { id -> textOverlays.indexOfFirst { it.id == id } } ?: -1
                                        val nearestIdx = textOverlays.indices.minByOrNull { idx ->
                                            val dx = textOverlays[idx].normalizedX - sx
                                            val dy = textOverlays[idx].normalizedY - sy
                                            dx * dx + dy * dy
                                        } ?: -1
                                        activeLayerIdx = if (bySelected >= 0) {
                                            val selDist = (textOverlays[bySelected].normalizedX - sx).let { it * it } +
                                                (textOverlays[bySelected].normalizedY - sy).let { it * it }
                                            if (selDist < 0.08f || nearestIdx < 0) bySelected else nearestIdx
                                        } else nearestIdx
                                        if (activeLayerIdx in textOverlays.indices) {
                                            loadFieldsFromOverlay(textOverlays[activeLayerIdx])
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    if (activeLayerIdx in textOverlays.indices) {
                                        val cur = textOverlays[activeLayerIdx]
                                        val nx = (cur.normalizedX + dragAmount.x / size.width).coerceIn(0.06f, 0.94f)
                                        val ny = (cur.normalizedY + dragAmount.y / size.height).coerceIn(0.08f, 0.94f)
                                        val updated = cur.copy(normalizedX = nx, normalizedY = ny)
                                        textOverlays[activeLayerIdx] = updated
                                        draftTextX = nx
                                        draftTextY = ny
                                    }
                                },
                                onDragEnd = { activeLayerIdx = -1 }
                            )
                        } else if (pointerAction != CanvasPointerAction.NONE) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    activeDragPoints.clear()
                                    activeDragPoints.add(
                                        (start.x / size.width).coerceIn(0f, 1f) to
                                            (start.y / size.height).coerceIn(0f, 1f)
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeDragPoints.add(
                                        (change.position.x / size.width).coerceIn(0f, 1f) to
                                            (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                },
                                onDragEnd = {
                                    val pts = activeDragPoints.toList()
                                    activeDragPoints.clear()
                                    val bmp = workingBitmap ?: return@detectDragGestures
                                    when (pointerAction) {
                                        CanvasPointerAction.ERASE_BRUSH -> {
                                            undoStack.add(bmp)
                                            workingBitmap = BackgroundCutoutProcessor.eraseBrushPath(bmp, pts)
                                        }
                                        CanvasPointerAction.LASSO_CUTOUT -> if (pts.size >= 3) {
                                            undoStack.add(bmp)
                                            workingBitmap = BackgroundCutoutProcessor.applyManualLassoCutout(bmp, pts)
                                        }
                                        CanvasPointerAction.DRAW_BRUSH -> {
                                            drawStrokes.add(DrawStrokeSpec(drawColorArgb, drawThickness, pts))
                                        }
                                        else -> {}
                                    }
                                }
                            )
                        }
                    }
            ) {
                CheckerboardBackground(Modifier.fillMaxSize())
                Image(
                    bitmap = composedPreview.asImageBitmap(),
                    contentDescription = "Canevas du sticker",
                    modifier = Modifier.fillMaxSize()
                )
                if (pointerAction == CanvasPointerAction.MOVE_TEXT && textOverlays.isNotEmpty()) {
                    val sel = textOverlays.firstOrNull { it.id == selectedTextId } ?: textOverlays.last()
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = sel.normalizedX * size.width
                        val cy = sel.normalizedY * size.height
                        drawCircle(
                            color = CrimsonHighlight.copy(alpha = 0.85f),
                            radius = 12f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 3f)
                        )
                        drawLine(
                            color = CrimsonHighlight.copy(alpha = 0.55f),
                            start = Offset(cx - 22f, cy),
                            end = Offset(cx + 22f, cy),
                            strokeWidth = 2f
                        )
                        drawLine(
                            color = CrimsonHighlight.copy(alpha = 0.55f),
                            start = Offset(cx, cy - 22f),
                            end = Offset(cx, cy + 22f),
                            strokeWidth = 2f
                        )
                    }
                }
                if (activeDragPoints.isNotEmpty()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path()
                        path.moveTo(activeDragPoints[0].first * size.width, activeDragPoints[0].second * size.height)
                        for (i in 1 until activeDragPoints.size) {
                            path.lineTo(activeDragPoints[i].first * size.width, activeDragPoints[i].second * size.height)
                        }
                        drawPath(
                            path = path,
                            color = if (pointerAction == CanvasPointerAction.DRAW_BRUSH) Color(drawColorArgb) else CrimsonHighlight,
                            style = Stroke(width = 8f, cap = StrokeCap.Round)
                        )
                    }
                }
                if (pointerAction != CanvasPointerAction.NONE) {
                    Surface(
                        color = ObsidianBlack.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.align(Alignment.TopCenter).padding(8.dp)
                    ) {
                        Text(
                            text = "Mode actif : ${pointerAction.labelFr}",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonHighlight,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Tool Tabs
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PhotoToolTab.entries) { tab ->
                    FilterChip(
                        selected = activeToolTab == tab,
                        onClick = { activeToolTab = tab },
                        label = { Text(tab.labelFr) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonContainer,
                            selectedLabelColor = PureWhite
                        )
                    )
                }
            }

            // Active Tool Panel
            Surface(
                color = ElevatedSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (activeToolTab) {
                        PhotoToolTab.CUTOUT -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val bmp = workingBitmap ?: return@Button
                                        undoStack.add(bmp)
                                        workingBitmap = BackgroundCutoutProcessor.autoRemoveBackground(bmp, magicTolerance)
                                        viewModel.emitMessage("Arrière-plan détouré automatiquement.")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.weight(1f).testTag("auto_bg_remove_button")
                                ) {
                                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Supprimer fond", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val orig = originalFile ?: return@OutlinedButton
                                        BitmapFactory.decodeFile(orig.absolutePath)?.let { raw ->
                                            undoStack.clear()
                                            workingBitmap = viewModel.container.qualityEngine.fitTo512Canvas(raw)
                                            raw.recycle()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Réinitialiser", maxLines = 1)
                                }
                            }
                            Text("Tolérance magie / détourage : $magicTolerance", color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = magicTolerance.toFloat(),
                                onValueChange = { magicTolerance = it.toInt() },
                                valueRange = 12f..85f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        CanvasPointerAction.MAGIC_WAND,
                                        CanvasPointerAction.ERASE_BRUSH,
                                        CanvasPointerAction.LASSO_CUTOUT,
                                        CanvasPointerAction.NONE
                                    )
                                ) { mode ->
                                    FilterChip(
                                        selected = pointerAction == mode,
                                        onClick = { pointerAction = mode },
                                        label = { Text(mode.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                            Text("Formes de découpe :", color = CoolGrey, style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StickerShapeMask.entries) { mask ->
                                    FilterChip(
                                        selected = shapeMask == mask,
                                        onClick = { shapeMask = mask },
                                        label = { Text(mask.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                        }

                        PhotoToolTab.CROP -> {
                            Text("Zoom (${String.format("%.2fx", zoom)})", color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = zoom,
                                onValueChange = { zoom = it },
                                valueRange = 0.5f..2.5f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )
                            Text("Rotation (${rotationDeg.toInt()}°)", color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = rotationDeg,
                                onValueChange = { rotationDeg = it },
                                valueRange = -180f..180f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )
                        }

                        PhotoToolTab.TEXT -> {
                            // Layer selector row
                            if (textOverlays.isNotEmpty()) {
                                Text("Calques texte (${textOverlays.size}) :", color = CoolGrey, style = MaterialTheme.typography.labelLarge)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(textOverlays, key = { it.id }) { layer ->
                                        FilterChip(
                                            selected = selectedTextId == layer.id,
                                            onClick = { loadFieldsFromOverlay(layer) },
                                            label = { Text(layer.text.replace('\n', ' ').take(14)) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CrimsonPrimary,
                                                selectedLabelColor = PureWhite
                                            )
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = selectedTextId == null,
                                            onClick = {
                                                selectedTextId = null
                                                draftText = ""
                                                draftTextX = 0.5f
                                                draftTextY = 0.82f
                                                draftTextScale = 1.0f
                                                draftTextRotation = 0f
                                            },
                                            label = { Text("+ Nouveau") },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CrimsonContainer,
                                                selectedLabelColor = PureWhite
                                            )
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = draftText,
                                onValueChange = {
                                    draftText = it
                                    syncSelectedLayerIfAny()
                                },
                                label = { Text("Texte du sticker (multi-ligne possible)") },
                                maxLines = 3,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CrimsonPrimary,
                                    unfocusedBorderColor = SubtleBorder,
                                    focusedTextColor = PureWhite,
                                    unfocusedTextColor = PureWhite
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("sticker_text_input")
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        if (draftText.isNotBlank()) {
                                            val newId = UUID.randomUUID().toString()
                                            textOverlays.add(buildCurrentSpec(newId))
                                            selectedTextId = newId
                                            pointerAction = CanvasPointerAction.MOVE_TEXT
                                        }
                                    },
                                    enabled = draftText.isNotBlank() && selectedTextId == null,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.weight(1f).testTag("add_text_layer_button")
                                ) {
                                    Text(if (selectedTextId != null) "Modification en direct" else "Ajouter le texte")
                                }
                                if (selectedTextId != null) {
                                    OutlinedButton(
                                        onClick = {
                                            textOverlays.removeAll { it.id == selectedTextId }
                                            selectedTextId = textOverlays.lastOrNull()?.id
                                            textOverlays.lastOrNull()?.let { loadFieldsFromOverlay(it) } ?: run {
                                                draftText = ""
                                            }
                                        }
                                    ) {
                                        Text("Supprimer", color = CrimsonHighlight)
                                    }
                                }
                            }

                            // Emplacement & Orientation
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = pointerAction == CanvasPointerAction.MOVE_TEXT,
                                    onClick = {
                                        pointerAction = if (pointerAction == CanvasPointerAction.MOVE_TEXT) {
                                            CanvasPointerAction.NONE
                                        } else CanvasPointerAction.MOVE_TEXT
                                    },
                                    label = { Text("Déplacer au doigt") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonPrimary,
                                        selectedLabelColor = PureWhite
                                    ),
                                    modifier = Modifier.testTag("move_text_finger_chip")
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        draftTextX = 0.5f
                                        syncSelectedLayerIfAny()
                                    },
                                    label = { Text("Centrer H") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        draftTextRotation = 0f
                                        syncSelectedLayerIfAny()
                                    },
                                    label = { Text("0°") }
                                )
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf("Haut" to 0.16f, "Milieu" to 0.50f, "Bas" to 0.84f)
                                ) { (label, targetY) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(draftTextY - targetY) < 0.04f,
                                        onClick = {
                                            draftTextY = targetY
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }

                            Text(
                                "Position X (${(draftTextX * 100).toInt()}%) • Position Y (${(draftTextY * 100).toInt()}%)",
                                color = CoolGrey,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = draftTextX,
                                onValueChange = {
                                    draftTextX = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = 0.08f..0.92f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary),
                                modifier = Modifier.testTag("text_pos_x_slider")
                            )
                            Slider(
                                value = draftTextY,
                                onValueChange = {
                                    draftTextY = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = 0.08f..0.94f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary),
                                modifier = Modifier.testTag("text_pos_y_slider")
                            )

                            Text("Taille (${String.format("%.2fx", draftTextScale)})", color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = draftTextScale,
                                onValueChange = {
                                    draftTextScale = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = 0.40f..2.40f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary),
                                modifier = Modifier.testTag("text_scale_slider")
                            )

                            Text("Rotation (${draftTextRotation.toInt()}°)", color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = draftTextRotation,
                                onValueChange = {
                                    draftTextRotation = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = -180f..180f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary),
                                modifier = Modifier.testTag("text_rotation_slider")
                            )

                            // Typographie & Petits Détails
                            Text("Police & Alignement :", color = CoolGrey, style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StickerFontChoice.entries) { f ->
                                    FilterChip(
                                        selected = draftFont == f,
                                        onClick = {
                                            draftFont = f
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text(f.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StickerTextAlignment.entries) { align ->
                                    FilterChip(
                                        selected = draftTextAlign == align,
                                        onClick = {
                                            draftTextAlign = align
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text(align.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = draftBold,
                                        onClick = {
                                            draftBold = !draftBold
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text("Gras") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = draftItalic,
                                        onClick = {
                                            draftItalic = !draftItalic
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text("Italique") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = draftShadow,
                                        onClick = {
                                            draftShadow = !draftShadow
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text("Ombre") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Texte :", color = CoolGrey)
                                listOf(
                                    0xFFFFFFFF.toInt(),
                                    0xFFB81D33.toInt(),
                                    0xFF070709.toInt(),
                                    0xFFE2B45A.toInt(),
                                    0xFFA3A3B0.toInt()
                                ).forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (draftTextColor == argb) 2.dp else 1.dp,
                                                color = if (draftTextColor == argb) CrimsonHighlight else SubtleBorder,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                draftTextColor = argb
                                                syncSelectedLayerIfAny()
                                            }
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Contour :", color = CoolGrey)
                                listOf(
                                    0xFF000000.toInt(),
                                    0xFFFFFFFF.toInt(),
                                    0xFFB81D33.toInt(),
                                    0xFFE2B45A.toInt()
                                ).forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (draftStrokeColor == argb) 2.dp else 1.dp,
                                                color = if (draftStrokeColor == argb) CrimsonHighlight else SubtleBorder,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                draftStrokeColor = argb
                                                syncSelectedLayerIfAny()
                                            }
                                    )
                                }
                            }

                            Text("Épaisseur contour (${draftStrokeWidth.toInt()} px)", color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = draftStrokeWidth,
                                onValueChange = {
                                    draftStrokeWidth = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = 0f..16f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )

                            Text("Fond de texte :", color = CoolGrey, style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(
                                    listOf(
                                        "Aucun" to null,
                                        "Rouge MOH" to 0xFFB81D33.toInt(),
                                        "Noir" to 0xFF0D0D11.toInt(),
                                        "Blanc" to 0xFFFFFFFF.toInt(),
                                        "Fumé" to 0xAA070709.toInt()
                                    )
                                ) { (label, bgCol) ->
                                    FilterChip(
                                        selected = draftBgColor == bgCol,
                                        onClick = {
                                            draftBgColor = bgCol
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                            if (draftBgColor != null) {
                                Text("Arrondi du fond (${draftBgCorner.toInt()} px)", color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                                Slider(
                                    value = draftBgCorner,
                                    onValueChange = {
                                        draftBgCorner = it
                                        syncSelectedLayerIfAny()
                                    },
                                    valueRange = 4f..36f,
                                    colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                                )
                            }

                            Text("Opacité (${(draftAlpha * 100).toInt()}%) • Espacement (${String.format("%.2f", draftLetterSpacing)})", color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = draftAlpha,
                                onValueChange = {
                                    draftAlpha = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = 0.2f..1.0f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )
                            Slider(
                                value = draftLetterSpacing,
                                onValueChange = {
                                    draftLetterSpacing = it
                                    syncSelectedLayerIfAny()
                                },
                                valueRange = -0.05f..0.35f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )

                            Text("Animation du texte :", color = CoolGrey, style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(TextAnimationType.entries) { anim ->
                                    FilterChip(
                                        selected = draftAnim == anim,
                                        onClick = {
                                            draftAnim = anim
                                            syncSelectedLayerIfAny()
                                        },
                                        label = { Text(anim.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                        }

                        PhotoToolTab.DRAW -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = pointerAction == CanvasPointerAction.DRAW_BRUSH,
                                    onClick = {
                                        pointerAction = if (pointerAction == CanvasPointerAction.DRAW_BRUSH) {
                                            CanvasPointerAction.NONE
                                        } else CanvasPointerAction.DRAW_BRUSH
                                    },
                                    label = { Text("Dessiner au doigt") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CrimsonContainer,
                                        selectedLabelColor = PureWhite
                                    )
                                )
                                if (drawStrokes.isNotEmpty()) {
                                    TextButton(onClick = { drawStrokes.removeAt(drawStrokes.lastIndex) }) {
                                        Text("Effacer trait", color = CrimsonHighlight)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Couleur :", color = CoolGrey)
                                listOf(
                                    0xFFB81D33.toInt(),
                                    0xFFFFFFFF.toInt(),
                                    0xFF070709.toInt(),
                                    0xFFE2B45A.toInt()
                                ).forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (drawColorArgb == argb) 2.dp else 1.dp,
                                                color = if (drawColorArgb == argb) CrimsonHighlight else SubtleBorder,
                                                shape = CircleShape
                                            )
                                            .clickable { drawColorArgb = argb }
                                    )
                                }
                            }
                            Text("Cadres & Contour sticker :", color = CoolGrey, style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(StickerFrameDecoration.entries) { dec ->
                                    FilterChip(
                                        selected = decoration == dec,
                                        onClick = { decoration = dec },
                                        label = { Text(dec.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                        }

                        PhotoToolTab.QUALITY -> {
                            Text("Netteté MOH Quality Engine (${(sharpenIntensity * 100).toInt()}%)", color = PureWhite)
                            Slider(
                                value = sharpenIntensity,
                                onValueChange = { sharpenIntensity = it },
                                valueRange = 0f..0.8f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QualityMode.entries.forEach { qm ->
                                    FilterChip(
                                        selected = qualityMode == qm,
                                        onClick = { qualityMode = qm },
                                        label = { Text(qm.labelFr) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonContainer,
                                            selectedLabelColor = PureWhite
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            PackTargetSelector(packs = packs, selectedPackId = selectedPackId, onSelect = onSelectPackId)

            if (isSaving) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CrimsonPrimary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        previewBitmap = composedPreview
                        showPreviewDialog = true
                    },
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Aperçu")
                }
                Button(
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val targetId = selectedPackId ?: viewModel.container.repository.createPack(
                                name = "Créations MOH",
                                author = "MOH HOUTAROU"
                            ).id
                            val outFile = viewModel.container.fileStorage.createTempFile("studio_out", "webp")
                            val base = workingBitmap ?: return@launch
                            val qe = viewModel.container.qualityEngine

                            if (hasAnimatedText) {
                                val frameCount = 16
                                val animFrames = withContext(Dispatchers.Default) {
                                    (0 until frameCount).map { i ->
                                        val p = i.toFloat() / (frameCount - 1)
                                        var f = qe.fitTo512Canvas(base, 0.03f, zoom, 0f, 0f, rotationDeg)
                                        if (shapeMask != StickerShapeMask.NONE) {
                                            val m = qe.applyShapeMask(f, shapeMask); f.recycle(); f = m
                                        }
                                        if (decoration != StickerFrameDecoration.NONE) {
                                            val d = qe.applyDecoration(f, decoration); f.recycle(); f = d
                                        }
                                        if (sharpenIntensity > 0.05f) {
                                            val s = qe.applySharpen(f, sharpenIntensity); f.recycle(); f = s
                                        }
                                        StickerTextRenderer.drawOverlaysOnCanvas(
                                            context = context,
                                            canvas = Canvas(f),
                                            width = 512,
                                            height = 512,
                                            drawStrokes = drawStrokes,
                                            textOverlays = textOverlays,
                                            animProgress = p
                                        )
                                        f
                                    }
                                }
                                withContext(Dispatchers.Default) {
                                    qe.encodeAnimatedStickerWebp(animFrames, 95, outFile, qualityMode)
                                }
                                animFrames.forEach { it.recycle() }
                                viewModel.container.repository.addStickerToPack(
                                    packId = targetId,
                                    stickerFile = outFile,
                                    sourceOriginalFile = originalFile,
                                    type = StickerType.ANIMATED_WEBP,
                                    historyMessage = "Sticker texte animé créé au Studio"
                                )
                            } else {
                                withContext(Dispatchers.Default) {
                                    qe.encodeStaticStickerWebp(composedPreview, outFile, qualityMode)
                                }
                                viewModel.container.repository.addStickerToPack(
                                    packId = targetId,
                                    stickerFile = outFile,
                                    sourceOriginalFile = originalFile,
                                    type = StickerType.STATIC,
                                    historyMessage = "Sticker statique créé au Studio"
                                )
                            }
                            outFile.delete()
                            viewModel.container.repository.clearAutoRecoveryDraft()
                            isSaving = false
                            viewModel.emitMessage("Sticker enregistré dans le pack.")
                            onSavedToPack(targetId)
                        }
                    },
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.4f).height(50.dp).testTag("save_studio_sticker")
                ) {
                    Text(if (hasAnimatedText) "Exporter Animé" else "Enregistrer Sticker")
                }
            }
        }
    }

    if (showPreviewDialog && previewBitmap != null) {
        AlertDialog(
            onDismissRequest = { showPreviewDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Prévisualisation avant exportation", color = PureWhite) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(230.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        CheckerboardBackground(Modifier.fillMaxSize())
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Aperçu final",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (hasAnimatedText) "Sera exporté en WEBP Animé 512×512 (texte animé intégré)."
                        else "Sera exporté en WEBP Statique 512×512 (${qualityMode.labelFr}).",
                        color = CoolGrey,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreviewDialog = false }) { Text("Fermer", color = PureWhite) }
            }
        )
    }
}
