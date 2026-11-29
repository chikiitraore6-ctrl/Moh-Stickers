package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.db.PackWithStickers
import com.example.domain.model.QualityMode
import com.example.domain.model.StickerFontChoice
import com.example.domain.model.StickerFrameDecoration
import com.example.domain.model.StickerShapeMask
import com.example.domain.model.StickerTextAlignment
import com.example.domain.model.StickerType
import com.example.domain.model.TextAnimationType
import com.example.domain.model.TextOverlaySpec
import com.example.domain.model.VideoHighlight
import com.example.engine.StickerTextRenderer
import com.example.engine.VideoHighlightDetector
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
import java.io.File
import java.util.UUID

@Composable
fun VideoStudioPane(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    selectedPackId: String?,
    onSelectPackId: (String?) -> Unit,
    onSavedToPack: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var videoFile by remember { mutableStateOf<File?>(null) }
    var videoInfo by remember { mutableStateOf<VideoHighlightDetector.VideoInfo?>(null) }
    var previewThumb by remember { mutableStateOf<Bitmap?>(null) }
    var highlights by remember { mutableStateOf<List<VideoHighlight>>(emptyList()) }
    var isScanningHighlights by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    var startMs by remember { mutableFloatStateOf(0f) }
    var endMs by remember { mutableFloatStateOf(3000f) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var keepAudioLocally by remember { mutableStateOf(false) }
    var textSpec by remember {
        mutableStateOf(
            TextOverlaySpec(
                id = "vid_txt",
                text = "",
                animation = TextAnimationType.ZOOM,
                normalizedX = 0.5f,
                normalizedY = 0.80f
            )
        )
    }
    var qualityMode by remember { mutableStateOf(QualityMode.MAX_QUALITY) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = withContext(Dispatchers.IO) {
                    viewModel.container.fileStorage.copyUriToOriginal(uri, "vid_${UUID.randomUUID()}", "mp4")
                }
                if (copied != null) {
                    val info = withContext(Dispatchers.IO) {
                        viewModel.container.videoHighlightDetector.readVideoInfo(copied)
                    }
                    if (info == null) {
                        viewModel.emitMessage("Vidéo illisible ou format non décodable.")
                    } else {
                        videoFile = copied
                        videoInfo = info
                        startMs = 0f
                        endMs = info.durationMs.coerceAtMost(4000L).toFloat()
                        highlights = emptyList()
                        previewThumb = withContext(Dispatchers.IO) {
                            viewModel.container.videoHighlightDetector.getFramePreview(copied, 0L)
                        }
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Button(
            onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_video_button")
        ) {
            Icon(Icons.Outlined.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (videoFile == null) "Choisir une vidéo" else "Changer de vidéo")
        }

        val info = videoInfo
        val file = videoFile
        if (file != null && info != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardSurfaceHigh)
                    .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                CheckerboardBackground(Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .size(204.dp)
                        .pointerInput(textSpec.text.isNotBlank()) {
                            if (textSpec.text.isNotBlank()) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val nx = (textSpec.normalizedX + dragAmount.x / size.width).coerceIn(0.06f, 0.94f)
                                    val ny = (textSpec.normalizedY + dragAmount.y / size.height).coerceIn(0.08f, 0.94f)
                                    textSpec = textSpec.copy(normalizedX = nx, normalizedY = ny)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    previewThumb?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Aperçu de la trame vidéo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (textSpec.text.isNotBlank()) {
                        MediaTextPreviewOverlay(textSpec = textSpec, modifier = Modifier.fillMaxSize())
                    }
                }
                Surface(
                    color = ObsidianBlack.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                ) {
                    Text(
                        text = "${info.width}×${info.height} • ${String.format("%.1fs", info.durationMs / 1000f)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Smart Highlight Detection
            OutlinedButton(
                onClick = {
                    scope.launch {
                        isScanningHighlights = true
                        highlights = withContext(Dispatchers.Default) {
                            viewModel.container.videoHighlightDetector.detectHighlights(file)
                        }
                        isScanningHighlights = false
                        if (highlights.isEmpty()) {
                            viewModel.emitMessage("Aucun extrait saillant supplémentaire détecté.")
                        }
                    }
                },
                enabled = !isScanningHighlights,
                modifier = Modifier.fillMaxWidth().testTag("detect_video_highlights")
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isScanningHighlights) "Analyse des mouvements en cours…" else "Détecter les meilleurs extraits")
            }

            if (highlights.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(highlights) { _, hl ->
                        FilterChip(
                            selected = startMs.toLong() == hl.startMs,
                            onClick = {
                                startMs = hl.startMs.toFloat()
                                endMs = hl.endMs.toFloat().coerceAtMost(startMs + 9500f)
                                scope.launch {
                                    previewThumb = withContext(Dispatchers.IO) {
                                        viewModel.container.videoHighlightDetector.getFramePreview(file, hl.startMs)
                                    }
                                }
                            },
                            label = { Text(hl.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonContainer,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
            }

            // Trim Range Slider
            val maxDur = info.durationMs.toFloat().coerceAtLeast(1000f)
            Text(
                "Extrait : ${String.format("%.1fs", startMs / 1000f)} → ${String.format("%.1fs", endMs / 1000f)} (max 10s WhatsApp)",
                style = MaterialTheme.typography.bodyMedium,
                color = PureWhite
            )
            RangeSlider(
                value = startMs..endMs,
                onValueChange = { range ->
                    val clampedEnd = range.endInclusive.coerceAtMost(range.start + 9500f)
                    startMs = range.start
                    endMs = clampedEnd.coerceAtLeast(range.start + 400f)
                },
                onValueChangeFinished = {
                    scope.launch {
                        previewThumb = withContext(Dispatchers.IO) {
                            viewModel.container.videoHighlightDetector.getFramePreview(file, startMs.toLong())
                        }
                    }
                },
                valueRange = 0f..maxDur,
                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
            )

            // Speed Control
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vitesse :", color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                listOf(0.5f, 1.0f, 1.5f, 2.0f).forEach { sp ->
                    FilterChip(
                        selected = speed == sp,
                        onClick = { speed = sp },
                        label = { Text("${sp}x") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonContainer,
                            selectedLabelColor = PureWhite
                        )
                    )
                }
            }

            // Audio option
            if (info.hasAudio) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Conserver la piste audio (.m4a local)", color = PureWhite, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Conservé dans MOH & ZIP. Le sticker .webp WhatsApp reste visuel.",
                            color = MutedGrey,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = keepAudioLocally,
                        onCheckedChange = { keepAudioLocally = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = PureWhite, checkedTrackColor = CrimsonPrimary)
                    )
                }
            }

            // Optional animated text with placement, sizing, rotation & fine style controls
            MediaOverlayTextSection(
                textSpec = textSpec,
                onSpecChange = { textSpec = it }
            )

            PackTargetSelector(packs = packs, selectedPackId = selectedPackId, onSelect = onSelectPackId)

            if (isExporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CrimsonPrimary)
            }

            Button(
                onClick = {
                    scope.launch {
                        isExporting = true
                        val targetId = selectedPackId ?: viewModel.container.repository.createPack(
                            name = "Stickers Vidéo",
                            author = "MOH HOUTAROU"
                        ).id
                        val outWebp = viewModel.container.fileStorage.createTempFile("vid_sticker", "webp")
                        val overlays = if (textSpec.text.isNotBlank()) listOf(textSpec) else emptyList()

                        val bytes = withContext(Dispatchers.Default) {
                            viewModel.container.videoHighlightDetector.exportClipToAnimatedWebp(
                                videoFile = file,
                                startMs = startMs.toLong(),
                                endMs = endMs.toLong(),
                                speedMultiplier = speed,
                                shapeMask = StickerShapeMask.NONE,
                                decoration = StickerFrameDecoration.NONE,
                                drawStrokes = emptyList(),
                                textOverlays = overlays,
                                qualityMode = qualityMode,
                                outputFile = outWebp
                            )
                        }
                        var audioOut: File? = null
                        if (keepAudioLocally && info.hasAudio) {
                            val candidate = viewModel.container.fileStorage.createTempFile("vid_aud", "m4a")
                            val ok = withContext(Dispatchers.IO) {
                                viewModel.container.videoHighlightDetector.extractAudioSegment(
                                    file, startMs.toLong(), endMs.toLong(), candidate
                                )
                            }
                            if (ok) audioOut = candidate
                        }
                        if (bytes > 0L) {
                            viewModel.container.repository.addStickerToPack(
                                packId = targetId,
                                stickerFile = outWebp,
                                sourceOriginalFile = file,
                                audioFile = audioOut,
                                type = StickerType.ANIMATED_WEBP,
                                historyMessage = "Création sticker vidéo animé"
                            )
                            outWebp.delete()
                            audioOut?.delete()
                            viewModel.emitMessage("Sticker animé (${bytes / 1024} Ko) ajouté au pack.")
                            onSavedToPack(targetId)
                        } else {
                            viewModel.emitMessage("Échec de conversion de l'extrait vidéo.")
                        }
                        isExporting = false
                    }
                },
                enabled = !isExporting,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_video_sticker")
            ) {
                Text("Créer le sticker animé")
            }
        }
    }
}

@Composable
fun MultiPhotoSequencePane(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    selectedPackId: String?,
    onSelectPackId: (String?) -> Unit,
    onSavedToPack: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val frames = remember { mutableStateListOf<Pair<File, Bitmap>>() }
    var frameDurationMs by remember { mutableIntStateOf(260) }
    var previewIndex by remember { mutableIntStateOf(0) }
    var textSpec by remember {
        mutableStateOf(
            TextOverlaySpec(
                id = "seq_txt",
                text = "",
                animation = TextAnimationType.BOUNCE,
                normalizedX = 0.5f,
                normalizedY = 0.80f
            )
        )
    }
    var isExporting by remember { mutableStateOf(false) }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        val f = viewModel.container.fileStorage.copyUriToOriginal(uri, "seq_${UUID.randomUUID()}", "png")
                            ?: return@mapNotNull null
                        val raw = BitmapFactory.decodeFile(f.absolutePath) ?: return@mapNotNull null
                        val fitted = viewModel.container.qualityEngine.fitTo512Canvas(raw)
                        raw.recycle()
                        f to fitted
                    }
                }
                frames.addAll(loaded)
            }
        }
    }

    LaunchedEffect(frames.size, frameDurationMs) {
        if (frames.size >= 2) {
            while (true) {
                delay(frameDurationMs.toLong())
                previewIndex = (previewIndex + 1) % frames.size
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Button(
            onClick = {
                multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_sequence_photos")
        ) {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sélectionner plusieurs photos (${frames.size})")
        }

        if (frames.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                CheckerboardBackground(Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .size(204.dp)
                        .pointerInput(textSpec.text.isNotBlank()) {
                            if (textSpec.text.isNotBlank()) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val nx = (textSpec.normalizedX + dragAmount.x / size.width).coerceIn(0.06f, 0.94f)
                                    val ny = (textSpec.normalizedY + dragAmount.y / size.height).coerceIn(0.08f, 0.94f)
                                    textSpec = textSpec.copy(normalizedX = nx, normalizedY = ny)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val current = frames.getOrNull(previewIndex % frames.size)?.second
                    if (current != null) {
                        Image(
                            bitmap = current.asImageBitmap(),
                            contentDescription = "Aperçu séquence animée",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (textSpec.text.isNotBlank()) {
                        val previewProgress = previewIndex.toFloat() / (frames.size - 1).coerceAtLeast(1)
                        MediaTextPreviewOverlay(
                            textSpec = textSpec,
                            animProgress = previewProgress,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(frames) { idx, (_, bmp) ->
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardSurfaceHigh)
                    ) {
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = "Image ${idx + 1}", modifier = Modifier.fillMaxSize())
                        IconButton(
                            onClick = { frames.removeAt(idx) },
                            modifier = Modifier.align(Alignment.TopEnd).size(22.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Retirer", tint = CrimsonHighlight, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            Text("Vitesse par image : ${frameDurationMs} ms", color = PureWhite, style = MaterialTheme.typography.bodyMedium)
            Slider(
                value = frameDurationMs.toFloat(),
                onValueChange = { frameDurationMs = it.toInt() },
                valueRange = 80f..700f,
                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
            )

            MediaOverlayTextSection(
                textSpec = textSpec,
                onSpecChange = { textSpec = it }
            )

            PackTargetSelector(packs = packs, selectedPackId = selectedPackId, onSelect = onSelectPackId)

            if (isExporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CrimsonPrimary)
            }

            Button(
                onClick = {
                    scope.launch {
                        isExporting = true
                        val targetId = selectedPackId ?: viewModel.container.repository.createPack(
                            name = "Séquences Animées",
                            author = "MOH HOUTAROU"
                        ).id
                        val outWebp = viewModel.container.fileStorage.createTempFile("seq_sticker", "webp")
                        val overlays = if (textSpec.text.isNotBlank()) listOf(textSpec) else emptyList()

                        val renderedFrames = withContext(Dispatchers.Default) {
                            frames.mapIndexed { i, (_, bmp) ->
                                val copy = bmp.copy(Bitmap.Config.ARGB_8888, true)
                                if (overlays.isNotEmpty()) {
                                    val progress = i.toFloat() / (frames.size - 1).coerceAtLeast(1)
                                    StickerTextRenderer.drawOverlaysOnCanvas(
                                        context = context,
                                        canvas = Canvas(copy),
                                        width = 512,
                                        height = 512,
                                        drawStrokes = emptyList(),
                                        textOverlays = overlays,
                                        animProgress = progress
                                    )
                                }
                                copy
                            }
                        }
                        val bytes = withContext(Dispatchers.Default) {
                            viewModel.container.qualityEngine.encodeAnimatedStickerWebp(
                                frames = renderedFrames,
                                frameDurationMs = frameDurationMs,
                                outputFile = outWebp,
                                qualityMode = QualityMode.MAX_QUALITY
                            )
                        }
                        renderedFrames.forEach { it.recycle() }
                        viewModel.container.repository.addStickerToPack(
                            packId = targetId,
                            stickerFile = outWebp,
                            sourceOriginalFile = frames.first().first,
                            type = StickerType.PHOTO_SEQUENCE,
                            historyMessage = "Création séquence multi-photos (${frames.size} images)"
                        )
                        outWebp.delete()
                        isExporting = false
                        viewModel.emitMessage("Séquence animée (${bytes / 1024} Ko) ajoutée au pack.")
                        onSavedToPack(targetId)
                    }
                },
                enabled = frames.size >= 2 && !isExporting,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_sequence_sticker")
            ) {
                Text("Générer l'animation (${frames.size} photos)")
            }
        }
    }
}

@Composable
fun SoundCreationPane(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    selectedPackId: String?,
    onSelectPackId: (String?) -> Unit,
    onSavedToPack: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = viewModel.container.audioRecorderManager

    var isRecording by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var amplitude by remember { mutableFloatStateOf(0f) }
    var recordedAudioFile by remember { mutableStateOf<File?>(null) }
    var audioTitle by remember { mutableStateOf("Note vocale MOH") }
    var durationMs by remember { mutableStateOf(0L) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val out = viewModel.container.fileStorage.createTempFile("voice", "m4a")
            if (recorder.startRecording(out)) {
                isRecording = true
                recordedAudioFile = out
            } else {
                viewModel.emitMessage("Impossible d'initialiser le microphone.")
            }
        } else {
            viewModel.emitMessage("Permission microphone refusée.")
        }
    }

    val audioImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = withContext(Dispatchers.IO) {
                    viewModel.container.fileStorage.copyUriToOriginal(uri, "aud_${UUID.randomUUID()}", "m4a")
                }
                if (copied != null) {
                    recordedAudioFile = copied
                    durationMs = withContext(Dispatchers.IO) { recorder.getAudioDurationMs(copied) }
                    viewModel.emitMessage("Audio importé (${durationMs / 1000f}s).")
                }
            }
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            amplitude = recorder.getCurrentAmplitudeNormalized()
            delay(80L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecording) recorder.stopRecording()
            recorder.stopPlayback()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            color = ElevatedSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = null,
                    tint = if (isRecording) CrimsonHighlight else CoolGrey,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = when {
                        isRecording -> "Enregistrement en cours…"
                        recordedAudioFile != null -> "Audio prêt (${String.format("%.1fs", durationMs / 1000f)})"
                        else -> "Enregistrez votre voix ou importez un fichier audio"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite
                )

                LinearProgressIndicator(
                    progress = { if (isRecording) amplitude.coerceAtLeast(0.06f) else 0f },
                    color = CrimsonHighlight,
                    trackColor = CardSurfaceHigh,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (isRecording) {
                                val file = recorder.stopRecording()
                                isRecording = false
                                amplitude = 0f
                                recordedAudioFile = file
                                if (file != null) {
                                    durationMs = recorder.getAudioDurationMs(file)
                                }
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    val out = viewModel.container.fileStorage.createTempFile("voice", "m4a")
                                    if (recorder.startRecording(out)) {
                                        isRecording = true
                                        recordedAudioFile = out
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecording) PureWhite else CrimsonPrimary,
                            contentColor = if (isRecording) ObsidianBlack else PureWhite
                        ),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("record_audio_button")
                    ) {
                        Icon(if (isRecording) Icons.Rounded.Stop else Icons.Outlined.Mic, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isRecording) "Arrêter" else "Enregistrer")
                    }

                    OutlinedButton(
                        onClick = { audioImportLauncher.launch(arrayOf("audio/*")) },
                        enabled = !isRecording,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Outlined.AudioFile, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Importer")
                    }
                }

                recordedAudioFile?.let { file ->
                    if (!isRecording) {
                        OutlinedButton(
                            onClick = {
                                if (isPlaying) {
                                    recorder.stopPlayback()
                                    isPlaying = false
                                } else {
                                    isPlaying = true
                                    recorder.playAudio(file) { isPlaying = false }
                                }
                            }
                        ) {
                            Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPlaying) "Pause" else "Écouter l'aperçu")
                        }
                    }
                }
            }
        }

        if (recordedAudioFile != null && !isRecording) {
            OutlinedTextField(
                value = audioTitle,
                onValueChange = { audioTitle = it },
                label = { Text("Titre de la création sonore") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CrimsonPrimary,
                    unfocusedBorderColor = SubtleBorder,
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Note : Les créations sonores sont stockées localement et exportables en ZIP ou audio. WhatsApp ne prend pas en charge les stickers audio.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedGrey
            )

            PackTargetSelector(packs = packs, selectedPackId = selectedPackId, onSelect = onSelectPackId)

            Button(
                onClick = {
                    val audio = recordedAudioFile ?: return@Button
                    scope.launch {
                        val targetId = selectedPackId ?: viewModel.container.repository.createPack(
                            name = "Créations Sonores",
                            author = "MOH HOUTAROU"
                        ).id
                        val badgeFile = viewModel.container.fileStorage.createTempFile("snd_badge", "webp")
                        withContext(Dispatchers.Default) {
                            val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                            val c = Canvas(bmp)
                            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.parseColor("#14141A") }
                            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                style = Paint.Style.STROKE
                                strokeWidth = 10f
                                color = android.graphics.Color.parseColor("#B81D33")
                            }
                            val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.WHITE
                                textSize = 36f
                                textAlign = Paint.Align.CENTER
                                isFakeBoldText = true
                            }
                            c.drawRoundRect(RectF(24f, 24f, 488f, 488f), 64f, 64f, bg)
                            c.drawRoundRect(RectF(24f, 24f, 488f, 488f), 64f, 64f, stroke)
                            c.drawText("SONORE MOH", 256f, 232f, txt)
                            txt.textSize = 26f
                            txt.color = android.graphics.Color.parseColor("#DE2E47")
                            c.drawText(audioTitle.take(20), 256f, 290f, txt)
                            viewModel.container.qualityEngine.encodeStaticStickerWebp(bmp, badgeFile, QualityMode.MAX_QUALITY)
                            bmp.recycle()
                        }
                        viewModel.container.repository.addStickerToPack(
                            packId = targetId,
                            stickerFile = badgeFile,
                            sourceOriginalFile = audio,
                            audioFile = audio,
                            type = StickerType.SOUND_CLIP,
                            historyMessage = "Création sonore « $audioTitle »"
                        )
                        badgeFile.delete()
                        viewModel.emitMessage("Création sonore enregistrée dans le pack.")
                        onSavedToPack(targetId)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_sound_sticker")
            ) {
                Text("Enregistrer la création sonore")
            }
        }
    }
}

@Composable
fun MediaTextPreviewOverlay(
    textSpec: TextOverlaySpec,
    animProgress: Float = 1.0f,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val overlayBitmap = remember(textSpec, animProgress) {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        StickerTextRenderer.drawOverlaysOnCanvas(
            context = context,
            canvas = Canvas(bmp),
            width = 512,
            height = 512,
            drawStrokes = emptyList(),
            textOverlays = listOf(textSpec),
            animProgress = animProgress
        )
        bmp
    }
    Image(
        bitmap = overlayBitmap.asImageBitmap(),
        contentDescription = "Aperçu du texte superposé",
        modifier = modifier
    )
}

@Composable
fun MediaOverlayTextSection(
    textSpec: TextOverlaySpec,
    onSpecChange: (TextOverlaySpec) -> Unit
) {
    var showFineDetails by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = textSpec.text,
            onValueChange = { onSpecChange(textSpec.copy(text = it)) },
            label = { Text("Texte animé optionnel (multi-ligne possible)") },
            minLines = 1,
            maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CrimsonPrimary,
                unfocusedBorderColor = SubtleBorder,
                focusedTextColor = PureWhite,
                unfocusedTextColor = PureWhite
            ),
            modifier = Modifier.fillMaxWidth().testTag("media_text_input")
        )

        if (textSpec.text.isNotBlank()) {
            Text(
                "Astuce : glissez directement sur l'aperçu ci-dessus ou ajustez les réglages ci-dessous.",
                style = MaterialTheme.typography.bodySmall,
                color = MutedGrey
            )

            // Quick position & rotation presets
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = kotlin.math.abs(textSpec.normalizedX - 0.5f) < 0.02f,
                        onClick = { onSpecChange(textSpec.copy(normalizedX = 0.5f)) },
                        label = { Text("Centrer H") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                    )
                }
                val presets = listOf("Haut" to 0.18f, "Milieu" to 0.50f, "Bas" to 0.82f)
                itemsIndexed(presets) { _, (label, yVal) ->
                    FilterChip(
                        selected = kotlin.math.abs(textSpec.normalizedY - yVal) < 0.03f,
                        onClick = { onSpecChange(textSpec.copy(normalizedY = yVal)) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                    )
                }
                item {
                    FilterChip(
                        selected = kotlin.math.abs(textSpec.rotationDeg) < 0.5f,
                        onClick = { onSpecChange(textSpec.copy(rotationDeg = 0f)) },
                        label = { Text("0°") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                    )
                }
            }

            // Position X & Y
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Position X : ${(textSpec.normalizedX * 100).toInt()}%", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = textSpec.normalizedX,
                        onValueChange = { onSpecChange(textSpec.copy(normalizedX = it)) },
                        valueRange = 0.06f..0.94f,
                        colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Position Y : ${(textSpec.normalizedY * 100).toInt()}%", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = textSpec.normalizedY,
                        onValueChange = { onSpecChange(textSpec.copy(normalizedY = it)) },
                        valueRange = 0.08f..0.94f,
                        colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                    )
                }
            }

            // Size & Rotation
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Taille : ${String.format("%.2fx", textSpec.scale)}", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = textSpec.scale,
                        onValueChange = { onSpecChange(textSpec.copy(scale = it)) },
                        valueRange = 0.40f..2.40f,
                        colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Rotation : ${textSpec.rotationDeg.toInt()}°", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = textSpec.rotationDeg,
                        onValueChange = { onSpecChange(textSpec.copy(rotationDeg = it)) },
                        valueRange = -180f..180f,
                        colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                    )
                }
            }

            // Font selection
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(StickerFontChoice.entries) { _, font ->
                    FilterChip(
                        selected = textSpec.fontChoice == font,
                        onClick = { onSpecChange(textSpec.copy(fontChoice = font)) },
                        label = { Text(font.labelFr) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                    )
                }
            }

            // Text colors
            val textPalette = listOf(0xFFFFFFFF.toInt(), 0xFFB81D33.toInt(), 0xFF0A0A0D.toInt(), 0xFFF5C451.toInt(), 0xFF28B485.toInt(), 0xFFE6E6EC.toInt())
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Couleur :", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                textPalette.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (textSpec.textColorArgb == argb) 3.dp else 1.dp,
                                color = if (textSpec.textColorArgb == argb) CrimsonHighlight else SubtleBorder,
                                shape = CircleShape
                            )
                            .clickable { onSpecChange(textSpec.copy(textColorArgb = argb)) }
                    )
                }
            }

            // Expandable fine typographic & detail controls
            OutlinedButton(
                onClick = { showFineDetails = !showFineDetails },
                modifier = Modifier.fillMaxWidth().testTag("media_text_details_toggle")
            ) {
                Text(if (showFineDetails) "Masquer les petits détails du texte" else "Petits détails (contour, fond, opacité, style…)")
            }

            if (showFineDetails) {
                Surface(
                    color = CardSurfaceHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(StickerTextAlignment.entries) { _, align ->
                                FilterChip(
                                    selected = textSpec.textAlign == align,
                                    onClick = { onSpecChange(textSpec.copy(textAlign = align)) },
                                    label = { Text(align.labelFr) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                                )
                            }
                            item {
                                FilterChip(
                                    selected = textSpec.isBold,
                                    onClick = { onSpecChange(textSpec.copy(isBold = !textSpec.isBold)) },
                                    label = { Text("Gras", fontWeight = FontWeight.Bold) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                                )
                            }
                            item {
                                FilterChip(
                                    selected = textSpec.isItalic,
                                    onClick = { onSpecChange(textSpec.copy(isItalic = !textSpec.isItalic)) },
                                    label = { Text("Italique") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                                )
                            }
                            item {
                                FilterChip(
                                    selected = textSpec.shadowEnabled,
                                    onClick = { onSpecChange(textSpec.copy(shadowEnabled = !textSpec.shadowEnabled)) },
                                    label = { Text("Ombre") },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                                )
                            }
                        }

                        // Outline color & thickness
                        val strokePalette = listOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFB81D33.toInt(), 0xFF1F2937.toInt(), 0xFFF5C451.toInt())
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Contour :", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                            strokePalette.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (textSpec.strokeColorArgb == argb) 3.dp else 1.dp,
                                            color = if (textSpec.strokeColorArgb == argb) CrimsonHighlight else SubtleBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { onSpecChange(textSpec.copy(strokeColorArgb = argb)) }
                                )
                            }
                        }
                        Text("Épaisseur du contour : ${textSpec.strokeWidthPx.toInt()} px", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = textSpec.strokeWidthPx,
                            onValueChange = { onSpecChange(textSpec.copy(strokeWidthPx = it)) },
                            valueRange = 0f..16f,
                            colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                        )

                        // Background pill & radius
                        val bgOptions: List<Pair<String, Int?>> = listOf(
                            "Aucun fond" to null,
                            "Rouge MOH" to 0xCCB81D33.toInt(),
                            "Noir" to 0xCC0A0A0D.toInt(),
                            "Blanc" to 0xEEFFFFFF.toInt()
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(bgOptions) { _, (label, bgColor) ->
                                FilterChip(
                                    selected = textSpec.backgroundColorArgb == bgColor,
                                    onClick = { onSpecChange(textSpec.copy(backgroundColorArgb = bgColor)) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                                )
                            }
                        }
                        if (textSpec.backgroundColorArgb != null) {
                            Text("Arrondi du fond : ${textSpec.bgCornerRadiusPx.toInt()} px", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = textSpec.bgCornerRadiusPx,
                                onValueChange = { onSpecChange(textSpec.copy(bgCornerRadiusPx = it)) },
                                valueRange = 4f..36f,
                                colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Opacité : ${(textSpec.alphaFraction * 100).toInt()}%", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = textSpec.alphaFraction,
                                    onValueChange = { onSpecChange(textSpec.copy(alphaFraction = it)) },
                                    valueRange = 0.2f..1.0f,
                                    colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Espacement : ${String.format("%.2f", textSpec.letterSpacingEm)}", color = CoolGrey, style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = textSpec.letterSpacingEm,
                                    onValueChange = { onSpecChange(textSpec.copy(letterSpacingEm = it)) },
                                    valueRange = -0.05f..0.35f,
                                    colors = SliderDefaults.colors(thumbColor = CrimsonPrimary, activeTrackColor = CrimsonPrimary)
                                )
                            }
                        }
                    }
                }
            }

            // Animation chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(TextAnimationType.entries) { _, anim ->
                    FilterChip(
                        selected = textSpec.animation == anim,
                        onClick = { onSpecChange(textSpec.copy(animation = anim)) },
                        label = { Text(anim.labelFr) },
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

@Composable
fun PackTargetSelector(
    packs: List<PackWithStickers>,
    selectedPackId: String?,
    onSelect: (String?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pack de destination :", style = MaterialTheme.typography.labelLarge, color = CoolGrey)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedPackId == null,
                    onClick = { onSelect(null) },
                    label = { Text("+ Nouveau pack auto") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonContainer,
                        selectedLabelColor = PureWhite
                    )
                )
            }
            itemsIndexed(packs) { _, p ->
                FilterChip(
                    selected = selectedPackId == p.pack.id,
                    onClick = { onSelect(p.pack.id) },
                    label = { Text(p.pack.name) },
                    leadingIcon = if (selectedPackId == p.pack.id) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CrimsonContainer,
                        selectedLabelColor = PureWhite
                    )
                )
            }
        }
    }
}
