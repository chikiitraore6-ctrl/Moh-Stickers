package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.db.StudioDraftEntity
import com.example.domain.model.StickerType
import com.example.engine.PackZipManager
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleBorder
import java.io.File

/**
 * Custom vector emblem combining a deep crimson rose silhouette and subtle geometric framing.
 */
@Composable
fun MohRoseEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.44f

        // Outer subtle ring
        drawCircle(
            color = CrimsonPrimary.copy(alpha = 0.25f),
            radius = w * 0.46f,
            center = Offset(cx, h / 2f),
            style = Stroke(width = w * 0.04f)
        )

        // Stem & leaf
        drawLine(
            color = CrimsonPrimary,
            start = Offset(cx, cy + h * 0.14f),
            end = Offset(cx, h * 0.88f),
            strokeWidth = w * 0.06f,
            cap = StrokeCap.Round
        )
        val leafPath = Path().apply {
            moveTo(cx, h * 0.72f)
            quadraticTo(cx + w * 0.22f, h * 0.62f, cx + w * 0.24f, h * 0.74f)
            quadraticTo(cx + w * 0.10f, h * 0.80f, cx, h * 0.72f)
        }
        drawPath(leafPath, color = CrimsonHighlight)

        // Rose petals (layered geometric blossom)
        drawCircle(
            color = CrimsonPrimary,
            radius = w * 0.23f,
            center = Offset(cx, cy)
        )
        drawArc(
            color = PureWhite.copy(alpha = 0.85f),
            startAngle = 200f,
            sweepAngle = 155f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.14f, cy - h * 0.14f),
            size = Size(w * 0.28f, h * 0.28f),
            style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
        )
        drawArc(
            color = PureWhite.copy(alpha = 0.75f),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.08f, cy - h * 0.08f),
            size = Size(w * 0.16f, h * 0.16f),
            style = Stroke(width = w * 0.04f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun CheckerboardBackground(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 10.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val c1 = Color(0xFF14141A)
        val c2 = Color(0xFF1D1D25)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) c1 else c2,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}

@Composable
fun StickerFilePreview(
    filePath: String,
    stickerType: StickerType,
    contentDescription: String,
    modifier: Modifier = Modifier,
    showCheckerboard: Boolean = true
) {
    val file = remember(filePath) { File(filePath) }
    Box(modifier = modifier.clip(RoundedCornerShape(12.dp))) {
        if (showCheckerboard) {
            CheckerboardBackground(modifier = Modifier.fillMaxSize())
        }
        if (file.exists()) {
            if (stickerType.isAnimatedVisual && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                        }
                    },
                    update = { iv ->
                        runCatching {
                            val src = ImageDecoder.createSource(file)
                            val drawable = ImageDecoder.decodeDrawable(src)
                            iv.setImageDrawable(drawable)
                            if (drawable is AnimatedImageDrawable) {
                                drawable.start()
                            }
                        }.onFailure {
                            iv.setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                )
            } else {
                val bitmap = remember(filePath, file.lastModified()) {
                    BitmapFactory.decodeFile(file.absolutePath)
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp)
                    )
                }
            }
        }

        if (stickerType.isAnimatedVisual) {
            Surface(
                color = ObsidianBlack.copy(alpha = 0.78f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Sticker animé",
                    tint = CrimsonHighlight,
                    modifier = Modifier
                        .padding(3.dp)
                        .size(12.dp)
                )
            }
        } else if (stickerType == StickerType.SOUND_CLIP) {
            Surface(
                color = CrimsonPrimary.copy(alpha = 0.9f),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GraphicEq,
                    contentDescription = "Sticker sonore",
                    tint = PureWhite,
                    modifier = Modifier
                        .padding(3.dp)
                        .size(12.dp)
                )
            }
        }
    }
}

@Composable
fun MohStatusChip(
    label: String,
    isPositive: Boolean = true,
    icon: ImageVector? = null
) {
    val bg = if (isPositive) EmeraldContainer else CrimsonContainer
    val fg = if (isPositive) EmeraldStatus else CrimsonHighlight
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = Modifier.border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(50))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun MohSectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoolGrey
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(actionLabel, color = CrimsonHighlight)
            }
        }
    }
}

@Composable
fun MohConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirmer",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        titleContentColor = PureWhite,
        textContentColor = CoolGrey,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) CrimsonPrimary else PureWhite,
                    contentColor = if (isDestructive) PureWhite else ObsidianBlack
                )
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = CoolGrey)
            }
        }
    )
}

@Composable
fun CreateOrEditPackDialog(
    title: String,
    initialName: String = "",
    initialAuthor: String = "MOH HOUTAROU",
    showUseFirstStickerOption: Boolean = false,
    onConfirm: (name: String, author: String, coverUri: Uri?, useFirstSticker: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var author by remember { mutableStateOf(initialAuthor) }
    var selectedCoverUri by remember { mutableStateOf<Uri?>(null) }
    var useFirstSticker by remember { mutableStateOf(false) }

    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedCoverUri = uri
            useFirstSticker = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text(title, color = PureWhite, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom du pack") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = SubtleBorder,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                        focusedLabelColor = CrimsonHighlight,
                        unfocusedLabelColor = CoolGrey
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pack_name_input")
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Auteur / Créateur") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonPrimary,
                        unfocusedBorderColor = SubtleBorder,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                        focusedLabelColor = CrimsonHighlight,
                        unfocusedLabelColor = CoolGrey
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pack_author_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selectedCoverUri != null) "Couverture choisie" else "Galerie", maxLines = 1)
                    }
                    if (showUseFirstStickerOption) {
                        OutlinedButton(
                            onClick = {
                                useFirstSticker = !useFirstSticker
                                if (useFirstSticker) selectedCoverUri = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (useFirstSticker) CrimsonContainer else Color.Transparent
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("1er sticker", maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, author, selectedCoverUri, useFirstSticker) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.testTag("confirm_pack_button")
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = CoolGrey)
            }
        }
    )
}

@Composable
fun AutoRecoveryDialog(
    draft: StudioDraftEntity,
    onResume: () -> Unit,
    onDiscard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = ElevatedSurface,
        icon = {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = CrimsonHighlight,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text("MOH Auto-Recovery", color = PureWhite, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Une création en cours (mode ${draft.mode}) a été sauvegardée avant la fermeture précédente.",
                    color = CoolGrey
                )
                Text(
                    "Souhaitez-vous reprendre exactement là où vous vous êtes arrêté ?",
                    color = PureWhite,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.testTag("auto_recovery_resume")
            ) {
                Text("Reprendre")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDiscard,
                modifier = Modifier.testTag("auto_recovery_discard")
            ) {
                Text("Abandonner", color = CoolGrey)
            }
        }
    )
}

@Composable
fun ZipImportPreviewDialog(
    preview: PackZipManager.ZipPreviewInfo,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = {
            Text("Aperçu avant importation", color = PureWhite, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(preview.packName, color = PureWhite, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Auteur : ${preview.author} • ${preview.stickerCount} sticker(s)",
                    color = CoolGrey,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (preview.previewThumbnails.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(preview.previewThumbnails) { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Aperçu sticker importé",
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CardSurfaceHigh)
                                    .padding(4.dp)
                            )
                        }
                    }
                }
                Text(
                    "L'importation crée une copie locale indépendante. Le créateur original ne pourra jamais modifier votre copie.",
                    color = MutedGrey,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmImport,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.testTag("confirm_zip_import")
            ) {
                Text("Importer localement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = CoolGrey)
            }
        }
    )
}
