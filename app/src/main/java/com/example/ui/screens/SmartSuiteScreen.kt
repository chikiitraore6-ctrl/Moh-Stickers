package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.data.local.repository.StickerRepository
import com.example.domain.model.ConversionSeverity
import com.example.domain.model.QualityMode
import com.example.ui.MohViewModel
import com.example.ui.components.MohConfirmDialog
import com.example.ui.components.MohStatusChip
import com.example.ui.components.StickerFilePreview
import com.example.ui.theme.AmberStatus
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleBorder

enum class SmartToolCategory(val labelFr: String) {
    IMPORT("Import & Conversion"),
    BATCH("Création & Édition Lot"),
    MERGE_AUDIT("Fusion, Doublons & Réparation"),
    TRASH("Corbeille 24h")
}

@Composable
fun SmartSuiteScreen(
    viewModel: MohViewModel,
    packs: List<PackWithStickers>,
    trashPacks: List<PackWithStickers>,
    initialBatchEditPackId: String? = null,
    onOpenPack: (String) -> Unit
) {
    var activeCategory by remember(initialBatchEditPackId) {
        mutableStateOf(
            if (initialBatchEditPackId != null) SmartToolCategory.BATCH else SmartToolCategory.IMPORT
        )
    }
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val conversionReports by viewModel.conversionReports.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val repairReport by viewModel.repairReport.collectAsStateWithLifecycle()

    var showLinkDialog by remember { mutableStateOf(false) }
    var pendingEmptyTrash by remember { mutableStateOf(false) }
    var packPendingPermanentDelete by remember { mutableStateOf<PackWithStickers?>(null) }

    val smartConverterPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.runSmartConverter(uris, null, QualityMode.MAX_QUALITY)
        }
    }

    val zipImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.previewZipImport(it) } }

    var folderOriginLabel by remember { mutableStateOf("WhatsApp") }
    val folderTreePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.importFromFolderTree(it, folderOriginLabel, null) }
    }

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
                    Text("Atelier Pro & Outils Intelligents", style = MaterialTheme.typography.headlineLarge, color = PureWhite)
                    Text(
                        "Conversion universelle, dédoublonnage, réparation, fusion, lot et corbeille 24h.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoolGrey
                    )
                }
            }

            if (isBusy) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CrimsonPrimary)
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SmartToolCategory.entries) { cat ->
                        FilterChip(
                            selected = activeCategory == cat,
                            onClick = { activeCategory = cat },
                            label = { Text(cat.labelFr) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPrimary,
                                selectedLabelColor = PureWhite,
                                containerColor = ElevatedSurface,
                                labelColor = CoolGrey
                            ),
                            modifier = Modifier.testTag("smart_cat_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            when (activeCategory) {
                SmartToolCategory.IMPORT -> {
                    item {
                        UniversalImportCard(
                            onImportZip = { zipImportPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                            onImportLink = { showLinkDialog = true },
                            onPickWhatsAppFolder = {
                                folderOriginLabel = "WhatsApp"
                                folderTreePicker.launch(null)
                            },
                            onPickTelegramFolder = {
                                folderOriginLabel = "Telegram"
                                folderTreePicker.launch(null)
                            }
                        )
                    }

                    item {
                        Surface(
                            color = ElevatedSurface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Transform, contentDescription = null, tint = CrimsonHighlight)
                                    Spacer(Modifier.width(8.dp))
                                    Text("MOH Smart Converter", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                }
                                Text(
                                    "Détecte automatiquement PNG, JPEG, WEBP, GIF, MP4, M4A/MP3, identifie les incompatibilités et signale les fichiers impossibles à convertir (ex. .tgs vectoriel).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoolGrey
                                )
                                Button(
                                    onClick = { smartConverterPicker.launch(arrayOf("*/*")) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("smart_converter_button")
                                ) {
                                    Text("Analyser et convertir des fichiers")
                                }

                                conversionReports.forEach { rep ->
                                    val statusColor = when (rep.severity) {
                                        ConversionSeverity.READY, ConversionSeverity.CONVERTED -> EmeraldStatus
                                        ConversionSeverity.WARNING -> AmberStatus
                                        ConversionSeverity.UNSUPPORTED -> CrimsonHighlight
                                    }
                                    Surface(
                                        color = CardSurfaceHigh,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(rep.sourceName, color = PureWhite, style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                "${rep.detectedFormat} → ${rep.targetFormat}",
                                                color = statusColor,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                            Text(rep.message, color = CoolGrey, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SmartToolCategory.BATCH -> {
                    item {
                        BatchCreatorSection(viewModel = viewModel, packs = packs)
                    }
                    item {
                        BatchEditorSection(
                            viewModel = viewModel,
                            packs = packs,
                            initialPackId = initialBatchEditPackId
                        )
                    }
                }

                SmartToolCategory.MERGE_AUDIT -> {
                    item {
                        PackMergerSection(
                            viewModel = viewModel,
                            packs = packs,
                            onMergedPackCreated = onOpenPack
                        )
                    }

                    // MOH Pack Intelligence
                    item {
                        Surface(
                            color = ElevatedSurface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.FindReplace, contentDescription = null, tint = CrimsonHighlight)
                                    Spacer(Modifier.width(8.dp))
                                    Text("MOH Pack Intelligence", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                }
                                Text(
                                    "Détecte les doublons exacts (empreinte SHA-256) et les doublons visuels proches (dHash perceptuel).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoolGrey
                                )
                                Button(
                                    onClick = { viewModel.runDuplicateAudit() },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("scan_duplicates_button")
                                ) {
                                    Text("Analyser les doublons")
                                }

                                val allStickersById = remember(packs) {
                                    packs.flatMap { it.orderedStickers }.associateBy { it.id }
                                }
                                duplicateGroups.forEach { group ->
                                    Surface(
                                        color = CardSurfaceHigh,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MohStatusChip(
                                                label = if (group.isExact) "Doublon exact (100%)" else "Similaires (~${group.similarityPercent}%)",
                                                isPositive = false
                                            )
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                items(group.stickerIds) { stId ->
                                                    val st = allStickersById[stId]
                                                    if (st != null) {
                                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                            StickerFilePreview(
                                                                filePath = st.filePath,
                                                                stickerType = st.type,
                                                                contentDescription = "Doublon",
                                                                modifier = Modifier.size(64.dp)
                                                            )
                                                            TextButton(onClick = { viewModel.deleteDuplicateSticker(st.id) }) {
                                                                Text("Retirer", color = CrimsonHighlight)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // MOH Pack Repair
                    item {
                        Surface(
                            color = ElevatedSurface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.Build, contentDescription = null, tint = CrimsonHighlight)
                                    Spacer(Modifier.width(8.dp))
                                    Text("MOH Pack Repair", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                }
                                Text(
                                    "Vérifie l'intégrité des packs, reconstruit les stickers ou icônes endommagés depuis les originaux et signale tout élément irrécupérable.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoolGrey
                                )
                                Button(
                                    onClick = { viewModel.runPackRepair(autoFix = true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_pack_repair_button")
                                ) {
                                    Text("Diagnostiquer et réparer les packs")
                                }

                                repairReport?.let { rep ->
                                    Text(
                                        "${rep.scannedPacks} pack(s), ${rep.scannedStickers} sticker(s) analysé(s) • ${rep.repairedCount} réparé(s) • ${rep.unrecoverableCount} irrécupérable(s).",
                                        color = PureWhite,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    rep.entries.forEach { entry ->
                                        Surface(
                                            color = CardSurfaceHigh,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text("${entry.packName} — ${entry.issue}", color = PureWhite, style = MaterialTheme.typography.labelLarge)
                                                Text(
                                                    entry.detail,
                                                    color = if (entry.repaired) EmeraldStatus else CrimsonHighlight,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SmartToolCategory.TRASH -> {
                    item {
                        Surface(
                            color = ElevatedSurface,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Corbeille (rétention 24h)", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                        Text(
                                            "Les packs supprimés sont purgés automatiquement après 24 heures.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = CoolGrey
                                        )
                                    }
                                    if (trashPacks.isNotEmpty()) {
                                        TextButton(onClick = { pendingEmptyTrash = true }) {
                                            Text("Vider", color = CrimsonHighlight)
                                        }
                                    }
                                }

                                if (trashPacks.isEmpty()) {
                                    Text("La corbeille est vide.", color = MutedGrey, modifier = Modifier.padding(vertical = 8.dp))
                                } else {
                                    trashPacks.forEach { pws ->
                                        val elapsed = System.currentTimeMillis() - (pws.pack.deletedAt ?: System.currentTimeMillis())
                                        val remainingMs = (StickerRepository.TRASH_RETENTION_MS - elapsed).coerceAtLeast(0L)
                                        val remHours = remainingMs / (60 * 60 * 1000L)
                                        val remMins = (remainingMs % (60 * 60 * 1000L)) / (60 * 1000L)

                                        Surface(
                                            color = CardSurfaceHigh,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(pws.pack.name, color = PureWhite, style = MaterialTheme.typography.titleMedium)
                                                    Text(
                                                        "${pws.stickers.size} sticker(s) • Expire dans ${remHours}h ${remMins}m",
                                                        color = CoolGrey,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                }
                                                IconButton(onClick = { viewModel.restorePackFromTrash(pws.pack.id) }) {
                                                    Icon(Icons.Outlined.RestoreFromTrash, contentDescription = "Restaurer", tint = EmeraldStatus)
                                                }
                                                IconButton(onClick = { packPendingPermanentDelete = pws }) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer définitivement", tint = CrimsonHighlight)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
        }
    }

    if (showLinkDialog) {
        MohLinkImportDialog(
            onImport = { link ->
                showLinkDialog = false
                viewModel.previewMohLink(link)
            },
            onDismiss = { showLinkDialog = false }
        )
    }

    if (pendingEmptyTrash) {
        MohConfirmDialog(
            title = "Vider définitivement la corbeille ?",
            message = "Tous les packs de la corbeille et leurs fichiers locaux seront détruits de façon irréversible.",
            confirmLabel = "Tout supprimer",
            isDestructive = true,
            onConfirm = {
                pendingEmptyTrash = false
                viewModel.emptyTrash()
            },
            onDismiss = { pendingEmptyTrash = false }
        )
    }

    packPendingPermanentDelete?.let { target ->
        MohConfirmDialog(
            title = "Supprimer définitivement ?",
            message = "Le pack « ${target.pack.name} » sera supprimé sans possibilité de récupération.",
            confirmLabel = "Supprimer définitivement",
            isDestructive = true,
            onConfirm = {
                viewModel.deletePackPermanently(target.pack.id)
                packPendingPermanentDelete = null
            },
            onDismiss = { packPendingPermanentDelete = null }
        )
    }
}

@Composable
private fun UniversalImportCard(
    onImportZip: () -> Unit,
    onImportLink: () -> Unit,
    onPickWhatsAppFolder: () -> Unit,
    onPickTelegramFolder: () -> Unit
) {
    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Importation & Partage", style = MaterialTheme.typography.titleLarge, color = PureWhite)
            Text(
                "Chaque importation crée une copie locale indépendante sur votre appareil. Vous pouvez aussi partager des stickers vers MOH depuis WhatsApp, Telegram ou votre gestionnaire de fichiers.",
                style = MaterialTheme.typography.bodyMedium,
                color = CoolGrey
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onImportZip,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Outlined.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ZIP / .wastickers", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onImportLink,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lien MOH", maxLines = 1)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onPickWhatsAppFolder, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Dossier WhatsApp", maxLines = 1)
                }
                OutlinedButton(onClick = onPickTelegramFolder, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Dossier Telegram", maxLines = 1)
                }
            }
            Text(
                "Note Android : par sécurité Scoped Storage, l'import direct depuis WhatsApp ou Telegram s'effectue via le sélecteur de dossier système (ex. Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers) ou le bouton Partager de l'application source. Les fichiers .tgs vectoriels Telegram sont détectés mais non convertis hors ligne sans moteur Lottie.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedGrey
            )
        }
    }
}
