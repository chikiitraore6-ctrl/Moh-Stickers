package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackHistoryEntity
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerItemEntity
import com.example.domain.model.StickerType
import com.example.engine.WhatsAppStickerBridge
import com.example.ui.MohViewModel
import com.example.ui.components.CreateOrEditPackDialog
import com.example.ui.components.MohConfirmDialog
import com.example.ui.components.MohRoseEmblem
import com.example.ui.components.MohStatusChip
import com.example.ui.components.StickerFilePreview
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleBorder
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackDetailScreen(
    packId: String,
    viewModel: MohViewModel,
    onBack: () -> Unit,
    onAddStickerToPack: (String) -> Unit,
    onOpenBatchEdit: (String) -> Unit,
    onPublishToCommunity: ((PackWithStickers) -> Unit)? = null
) {
    val packState by viewModel.container.repository.observePack(packId)
        .collectAsStateWithLifecycle(initialValue = null)
    val historyList by viewModel.container.repository.observeHistory(packId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val playingStickerId by viewModel.playingStickerId.collectAsStateWithLifecycle()

    var showEditPackDialog by remember { mutableStateOf(false) }
    var showZipExportDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var selectedSticker by remember { mutableStateOf<StickerItemEntity?>(null) }
    var stickerPendingDelete by remember { mutableStateOf<StickerItemEntity?>(null) }

    val packWithStickers = packState
    if (packWithStickers == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Chargement du pack…", color = CoolGrey)
        }
        return
    }

    val pack = packWithStickers.pack
    val stickers = packWithStickers.orderedStickers
    val compliance = remember(packWithStickers) {
        WhatsAppStickerBridge.validateForWhatsApp(packWithStickers)
    }
    val coverBmp = remember(pack.coverPath, pack.updatedAt) {
        pack.coverPath?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TopAppBar(
            title = {
                Text(pack.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = PureWhite)
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                IconButton(onClick = { showHistoryDialog = true }, modifier = Modifier.testTag("pack_history_button")) {
                    Icon(Icons.Outlined.History, contentDescription = "Historique des versions", tint = PureWhite)
                }
                IconButton(onClick = { showEditPackDialog = true }, modifier = Modifier.testTag("edit_pack_button")) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Modifier le pack", tint = PureWhite)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Pack Info Header
            item {
                Surface(
                    color = ElevatedSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CardSurfaceHigh)
                                    .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (coverBmp != null) {
                                    Image(
                                        bitmap = coverBmp.asImageBitmap(),
                                        contentDescription = "Couverture du pack",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    MohRoseEmblem(size = 38.dp)
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(pack.name, style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                                Text("Par ${pack.author}", style = MaterialTheme.typography.bodyMedium, color = CoolGrey)
                                Text(
                                    "${stickers.size} sticker(s) • Origine : ${pack.sourceOrigin}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedGrey
                                )
                            }
                        }

                        // WhatsApp readiness panel
                        Surface(
                            color = CardSurfaceHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    MohStatusChip(
                                        label = if (compliance.isCompatible) "Compatible WhatsApp" else "Vérification WhatsApp",
                                        isPositive = compliance.isCompatible,
                                        icon = if (compliance.isCompatible) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber
                                    )
                                }
                                if (compliance.issues.isNotEmpty()) {
                                    compliance.issues.forEach { issue ->
                                        Text("• $issue", style = MaterialTheme.typography.bodyMedium, color = CoolGrey)
                                    }
                                } else {
                                    Text(
                                        "Format 512×512 WEBP vérifié (${if (compliance.isAnimatedPack) "Animé ≤ 500 Ko" else "Statique ≤ 100 Ko"}).",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = EmeraldStatus
                                    )
                                }
                            }
                        }

                        // Primary Action Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onAddStickerToPack(packId) },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("add_sticker_to_pack")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Créer sticker", maxLines = 1)
                            }
                            Button(
                                onClick = { viewModel.sendToWhatsApp(packWithStickers) },
                                enabled = compliance.isCompatible,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PureWhite,
                                    contentColor = ObsidianBlack
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("add_to_whatsapp_button")
                            ) {
                                Text("WhatsApp", maxLines = 1, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Secondary Export / Share / Batch Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showZipExportDialog = true },
                                modifier = Modifier.weight(1f).testTag("export_zip_button")
                            ) {
                                Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ZIP", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { viewModel.shareMohPackBundle(packWithStickers) },
                                modifier = Modifier.weight(1f).testTag("share_moh_button")
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Partager", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onOpenBatchEdit(packId) },
                                enabled = stickers.any { !it.type.isAnimatedVisual && it.type != StickerType.SOUND_CLIP },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Lot", maxLines = 1)
                            }
                        }

                        if (onPublishToCommunity != null && stickers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onPublishToCommunity(packWithStickers) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("publish_local_pack_community")
                            ) {
                                Icon(Icons.Outlined.Public, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Publier dans MOH Community (optionnel)", color = PureWhite)
                            }
                        }
                    }
                }
            }

            // Stickers Grid
            if (stickers.isEmpty()) {
                item {
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Aucun sticker dans ce pack", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            Text(
                                "Ajoutez au moins 3 stickers via le Studio pour activer l'ajout à WhatsApp.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoolGrey
                            )
                        }
                    }
                }
            } else {
                item {
                    val rows = stickers.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { sticker ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                                            .clickable { selectedSticker = sticker }
                                    ) {
                                        StickerFilePreview(
                                            filePath = sticker.filePath,
                                            stickerType = sticker.type,
                                            contentDescription = "Sticker ${sticker.type.labelFr}",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            color = ObsidianBlack.copy(alpha = 0.78f),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = "${sticker.fileSizeBytes / 1024} Ko",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CoolGrey,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showEditPackDialog) {
        CreateOrEditPackDialog(
            title = "Modifier le pack",
            initialName = pack.name,
            initialAuthor = pack.author,
            showUseFirstStickerOption = stickers.isNotEmpty(),
            onConfirm = { name, author, coverUri, useFirst ->
                showEditPackDialog = false
                viewModel.updatePackInfo(packId, name, author, coverUri, useFirst)
            },
            onDismiss = { showEditPackDialog = false }
        )
    }

    if (showZipExportDialog) {
        ZipExportOptionsDialog(
            packName = pack.name,
            onExport = { includeHistory ->
                showZipExportDialog = false
                viewModel.exportPackAsZip(packWithStickers, includeHistory)
            },
            onDismiss = { showZipExportDialog = false }
        )
    }

    if (showHistoryDialog) {
        PackHistoryDialog(
            history = historyList,
            onRestore = { entry ->
                showHistoryDialog = false
                viewModel.restoreHistoryVersion(entry)
            },
            onDelete = { entry ->
                viewModel.deleteHistoryVersion(entry.id)
            },
            onDismiss = { showHistoryDialog = false }
        )
    }

    selectedSticker?.let { st ->
        StickerPreviewDialog(
            sticker = st,
            isPlayingAudio = playingStickerId == st.id,
            onPlayPauseAudio = { viewModel.togglePlayStickerAudio(st) },
            onDelete = {
                selectedSticker = null
                stickerPendingDelete = st
            },
            onDismiss = { selectedSticker = null }
        )
    }

    stickerPendingDelete?.let { st ->
        MohConfirmDialog(
            title = "Retirer ce sticker ?",
            message = "Le sticker sera retiré du pack (une version précédente reste consultable dans l'historique du pack).",
            confirmLabel = "Retirer",
            isDestructive = true,
            onConfirm = {
                viewModel.removeSticker(st.id)
                stickerPendingDelete = null
            },
            onDismiss = { stickerPendingDelete = null }
        )
    }
}

@Composable
private fun ZipExportOptionsDialog(
    packName: String,
    onExport: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var includeHistory by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Exporter « $packName » en ZIP", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "L'archive inclura les stickers, les fichiers sources originaux, les pistes audio éventuelles et les données de restauration complète.",
                    color = CoolGrey,
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { includeHistory = !includeHistory }
                ) {
                    Checkbox(
                        checked = includeHistory,
                        onCheckedChange = { includeHistory = it },
                        colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Inclure l'historique des modifications", color = PureWhite)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onExport(includeHistory) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) {
                Text("Créer l'archive ZIP")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) }
        }
    )
}

@Composable
private fun StickerPreviewDialog(
    sticker: StickerItemEntity,
    isPlayingAudio: Boolean,
    onPlayPauseAudio: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Aperçu (${sticker.type.labelFr})", color = PureWhite) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StickerFilePreview(
                    filePath = sticker.filePath,
                    stickerType = sticker.type,
                    contentDescription = "Aperçu grand format",
                    modifier = Modifier.size(220.dp)
                )
                Text(
                    "${sticker.width}×${sticker.height} • ${sticker.fileSizeBytes / 1024} Ko • ${sticker.formatLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CoolGrey
                )
                if (sticker.audioPath != null && File(sticker.audioPath).exists()) {
                    Button(
                        onClick = onPlayPauseAudio,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                    ) {
                        Icon(
                            if (isPlayingAudio) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isPlayingAudio) "Pause audio" else "Écouter l'audio associé")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer", color = PureWhite) }
        },
        dismissButton = {
            TextButton(onClick = onDelete) { Text("Retirer", color = CrimsonHighlight) }
        }
    )
}

@Composable
private fun PackHistoryDialog(
    history: List<PackHistoryEntity>,
    onRestore: (PackHistoryEntity) -> Unit,
    onDelete: (PackHistoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var previewingEntry by remember { mutableStateOf<PackHistoryEntity?>(null) }
    var entryPendingDelete by remember { mutableStateOf<PackHistoryEntity?>(null) }
    val dateFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Historique local des versions", color = PureWhite) },
        text = {
            if (history.isEmpty()) {
                Text("Aucune version archivée.", color = CoolGrey)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(340.dp)
                ) {
                    items(history, key = { it.id }) { entry ->
                        Surface(
                            color = CardSurfaceHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "v${entry.versionNumber} • ${dateFormat.format(Date(entry.createdAt))}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CrimsonHighlight
                                    )
                                    IconButton(
                                        onClick = { entryPendingDelete = entry },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer version", tint = MutedGrey, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(entry.summary, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(onClick = { previewingEntry = entry }) {
                                        Text("Prévisualiser", color = CoolGrey)
                                    }
                                    TextButton(onClick = { onRestore(entry) }) {
                                        Icon(Icons.Rounded.Restore, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Restaurer", color = PureWhite)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer", color = PureWhite) }
        }
    )

    previewingEntry?.let { entry ->
        val snapshotInfo = remember(entry.snapshotJson) {
            runCatching {
                val obj = JSONObject(entry.snapshotJson)
                val name = obj.optString("name", "")
                val arr = obj.optJSONArray("stickers")
                val paths = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val stObj = arr.getJSONObject(i)
                            val bkp = stObj.optString("backupFilePath")
                            if (bkp.isNotBlank() && File(bkp).exists()) add(bkp)
                        }
                    }
                }
                name to paths
            }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { previewingEntry = null },
            containerColor = ElevatedSurface,
            title = { Text("Aperçu v${entry.versionNumber}", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(snapshotInfo?.first ?: "", color = PureWhite, fontWeight = FontWeight.SemiBold)
                    Text("${snapshotInfo?.second?.size ?: 0} sticker(s) sauvegardé(s)", color = CoolGrey)
                    val paths = snapshotInfo?.second.orEmpty()
                    if (paths.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(paths) { p ->
                                val bmp = remember(p) { BitmapFactory.decodeFile(p) }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Aperçu archive",
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(CardSurfaceHigh)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        previewingEntry = null
                        onRestore(entry)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Restaurer cette version") }
            },
            dismissButton = {
                TextButton(onClick = { previewingEntry = null }) { Text("Fermer", color = CoolGrey) }
            }
        )
    }

    entryPendingDelete?.let { entry ->
        MohConfirmDialog(
            title = "Supprimer la version v${entry.versionNumber} ?",
            message = "Cette sauvegarde d'historique sera définitivement supprimée.",
            confirmLabel = "Supprimer",
            isDestructive = true,
            onConfirm = {
                onDelete(entry)
                entryPendingDelete = null
            },
            onDismiss = { entryPendingDelete = null }
        )
    }
}
