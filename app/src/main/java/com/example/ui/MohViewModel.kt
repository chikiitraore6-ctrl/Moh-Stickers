package com.example.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.db.PackHistoryEntity
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerItemEntity
import com.example.data.local.db.StudioDraftEntity
import com.example.domain.model.ConversionReport
import com.example.domain.model.ConversionSeverity
import com.example.domain.model.DuplicateGroup
import com.example.domain.model.QualityMode
import com.example.domain.model.RepairReport
import com.example.domain.model.StickerEditRecipe
import com.example.domain.model.StickerType
import com.example.domain.model.WhatsAppComplianceResult
import com.example.engine.MohBatchEngine
import com.example.engine.MohPackIntelligence
import com.example.engine.PackZipManager
import com.example.engine.WhatsAppStickerBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MohViewModel(
    private val context: Context,
    val container: AppContainer
) : ViewModel() {

    val activePacks: StateFlow<List<PackWithStickers>> = container.repository.activePacks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashPacks: StateFlow<List<PackWithStickers>> = container.repository.trashPacks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pendingRecoveryDraft = MutableStateFlow<StudioDraftEntity?>(null)
    val pendingRecoveryDraft: StateFlow<StudioDraftEntity?> = _pendingRecoveryDraft.asStateFlow()

    private val _resumeDraftRequest = MutableStateFlow<StudioDraftEntity?>(null)
    val resumeDraftRequest: StateFlow<StudioDraftEntity?> = _resumeDraftRequest.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    // Smart Tools results
    private val _conversionReports = MutableStateFlow<List<ConversionReport>>(emptyList())
    val conversionReports: StateFlow<List<ConversionReport>> = _conversionReports.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _repairReport = MutableStateFlow<RepairReport?>(null)
    val repairReport: StateFlow<RepairReport?> = _repairReport.asStateFlow()

    private val _zipPreview = MutableStateFlow<PackZipManager.ZipPreviewInfo?>(null)
    val zipPreview: StateFlow<PackZipManager.ZipPreviewInfo?> = _zipPreview.asStateFlow()

    private val _batchCreatorPreviews = MutableStateFlow<List<MohBatchEngine.BatchPreviewItem>>(emptyList())
    val batchCreatorPreviews: StateFlow<List<MohBatchEngine.BatchPreviewItem>> = _batchCreatorPreviews.asStateFlow()

    private val _batchEditPreviews = MutableStateFlow<List<Pair<StickerItemEntity, Bitmap>>>(emptyList())
    val batchEditPreviews: StateFlow<List<Pair<StickerItemEntity, Bitmap>>> = _batchEditPreviews.asStateFlow()

    private val _playingStickerId = MutableStateFlow<String?>(null)
    val playingStickerId: StateFlow<String?> = _playingStickerId.asStateFlow()

    init {
        viewModelScope.launch {
            val purged = container.repository.purgeExpiredTrash()
            if (purged > 0) {
                emitMessage("$purged pack(s) expirés depuis plus de 24h supprimés définitivement.")
            }
            val draft = container.repository.getAutoRecoveryDraftOnce()
            if (draft != null) {
                _pendingRecoveryDraft.value = draft
            }
        }
    }

    fun emitMessage(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    fun acceptAutoRecovery() {
        val draft = _pendingRecoveryDraft.value ?: return
        _pendingRecoveryDraft.value = null
        _resumeDraftRequest.value = draft
    }

    fun dismissAndDiscardAutoRecovery() {
        _pendingRecoveryDraft.value = null
        _resumeDraftRequest.value = null
        viewModelScope.launch {
            container.repository.clearAutoRecoveryDraft()
        }
    }

    fun consumeResumeDraftRequest() {
        _resumeDraftRequest.value = null
    }

    fun createPack(name: String, author: String, coverUri: Uri? = null, onCreated: (String) -> Unit = {}) {
        viewModelScope.launch {
            val coverBmp = withContext(Dispatchers.IO) {
                coverUri?.let { uri ->
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }
            val pack = container.repository.createPack(name, author, coverBitmap = coverBmp)
            coverBmp?.recycle()
            emitMessage("Pack « ${pack.name} » créé.")
            onCreated(pack.id)
        }
    }

    fun updatePackInfo(
        packId: String,
        name: String,
        author: String,
        coverUri: Uri? = null,
        useFirstSticker: Boolean = false
    ) {
        viewModelScope.launch {
            val coverBmp = withContext(Dispatchers.IO) {
                coverUri?.let { uri ->
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }
            container.repository.updatePackInfo(
                packId = packId,
                name = name,
                author = author,
                newCoverBitmap = coverBmp,
                useFirstStickerAsCover = useFirstSticker
            )
            coverBmp?.recycle()
            emitMessage("Informations du pack mises à jour.")
        }
    }

    fun movePackToTrash(packId: String) {
        viewModelScope.launch {
            container.repository.movePackToTrash(packId)
            emitMessage("Pack déplacé vers la corbeille (récupérable 24h).")
        }
    }

    fun restorePackFromTrash(packId: String) {
        viewModelScope.launch {
            container.repository.restorePackFromTrash(packId)
            emitMessage("Pack restauré dans votre bibliothèque.")
        }
    }

    fun deletePackPermanently(packId: String) {
        viewModelScope.launch {
            container.repository.deletePackPermanently(packId)
            emitMessage("Pack supprimé définitivement.")
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            container.repository.emptyTrash()
            emitMessage("Corbeille vidée définitivement.")
        }
    }

    fun removeSticker(stickerId: String) {
        viewModelScope.launch {
            container.repository.removeSticker(stickerId)
            emitMessage("Sticker retiré du pack.")
        }
    }

    fun togglePlayStickerAudio(sticker: StickerItemEntity) {
        val audioPath = sticker.audioPath ?: return
        if (_playingStickerId.value == sticker.id) {
            container.audioRecorderManager.stopPlayback()
            _playingStickerId.value = null
        } else {
            _playingStickerId.value = sticker.id
            container.audioRecorderManager.playAudio(File(audioPath)) {
                _playingStickerId.value = null
            }
        }
    }

    fun validateWhatsApp(pack: PackWithStickers): WhatsAppComplianceResult =
        WhatsAppStickerBridge.validateForWhatsApp(pack)

    fun sendToWhatsApp(pack: PackWithStickers) {
        val result = WhatsAppStickerBridge.sendPackToWhatsApp(context, pack)
        result.onSuccess { emitMessage(it) }
        result.onFailure { emitMessage(it.message ?: "Export WhatsApp impossible.") }
    }

    fun exportPackAsZip(pack: PackWithStickers, includeHistory: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val zipFile = container.zipManager.exportPackToZip(pack, includeHistory)
            _isBusy.value = false
            shareFile(zipFile, "application/zip", "Exporter le pack ${pack.pack.name}")
            emitMessage("Archive ZIP prête : ${zipFile.name}")
        }
    }

    fun shareMohPackBundle(pack: PackWithStickers) {
        viewModelScope.launch {
            _isBusy.value = true
            val zipFile = container.zipManager.exportPackToZip(pack, includeHistory = false)
            _isBusy.value = false
            val link = container.zipManager.buildMohShareLink(pack)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Pack MOH : ${pack.pack.name}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Pack de stickers « ${pack.pack.name} » par ${pack.pack.author} (${pack.stickers.size} stickers).\nLien MOH : $link\nOuvrez la pièce jointe avec MOH Sticker Maker pour l'importer en copie locale indépendante."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Partager le pack MOH").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun previewZipImport(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val preview = container.zipManager.previewZipUri(uri)
            _isBusy.value = false
            if (preview == null) {
                emitMessage("Archive ZIP invalide ou illisible.")
            } else {
                _zipPreview.value = preview
            }
        }
    }

    fun previewMohLink(rawLink: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val preview = container.zipManager.downloadZipFromLink(rawLink)
            _isBusy.value = false
            if (preview == null) {
                emitMessage("Lien MOH sans archive ZIP distante accessible. Utilisez l'import ZIP local si le créateur vous a envoyé le fichier.")
            } else {
                _zipPreview.value = preview
            }
        }
    }

    fun confirmZipImport(sourceOrigin: String = "ZIP", onImported: (String) -> Unit = {}) {
        val preview = _zipPreview.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val pack = container.zipManager.importFromZipFile(preview.localTempZipFile, sourceOrigin)
            _zipPreview.value = null
            _isBusy.value = false
            if (pack != null) {
                emitMessage("Pack « ${pack.name} » importé en copie locale indépendante.")
                onImported(pack.id)
            } else {
                emitMessage("Échec de l'importation du pack.")
            }
        }
    }

    fun cancelZipPreview() {
        _zipPreview.value = null
    }

    fun restoreHistoryVersion(history: PackHistoryEntity) {
        viewModelScope.launch {
            _isBusy.value = true
            val ok = container.repository.restoreHistoryVersion(history.id)
            _isBusy.value = false
            emitMessage(if (ok) "Version v${history.versionNumber} restaurée." else "Impossible de restaurer cette version.")
        }
    }

    fun deleteHistoryVersion(historyId: String) {
        viewModelScope.launch {
            container.repository.deleteHistoryEntry(historyId)
            emitMessage("Version supprimée de l'historique.")
        }
    }

    // --- Intelligent Modules ---

    fun runSmartConverter(uris: List<Uri>, targetPackId: String?, qualityMode: QualityMode) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val packId = targetPackId ?: container.repository.createPack("Import Converti", "MOH HOUTAROU").id
            val reports = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    val name = resolveFileName(uri)
                    val rep = container.smartConverter.inspectAndConvertUri(uri, name, packId, qualityMode)
                    if (rep.severity != ConversionSeverity.UNSUPPORTED && rep.outputFilePath != null) {
                        container.repository.addStickerToPack(
                            packId = packId,
                            stickerFile = File(rep.outputFilePath),
                            sourceOriginalFile = rep.sourceBackupPath?.let { File(it) },
                            audioFile = rep.audioFilePath?.let { File(it) },
                            type = rep.stickerType,
                            historyMessage = "Conversion intelligente ($name)"
                        )
                    }
                    rep
                }
            }
            _conversionReports.value = reports
            _isBusy.value = false
            val okCount = reports.count { it.severity != ConversionSeverity.UNSUPPORTED }
            emitMessage("$okCount/${reports.size} fichier(s) converti(s) et ajouté(s).")
        }
    }

    fun importFromFolderTree(treeUri: Uri, originLabel: String, targetPackId: String?) {
        viewModelScope.launch {
            _isBusy.value = true
            val files = withContext(Dispatchers.IO) {
                val list = mutableListOf<Pair<Uri, String>>()
                runCatching {
                    val docId = DocumentsContract.getTreeDocumentId(treeUri)
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                    context.contentResolver.query(
                        childrenUri,
                        arrayOf(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE
                        ),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        while (cursor.moveToNext() && list.size < 30) {
                            val childId = cursor.getString(0) ?: continue
                            val name = cursor.getString(1) ?: "sticker"
                            val mime = cursor.getString(2) ?: ""
                            if (mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                                val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                                list.add(fileUri to name)
                            }
                        }
                    }
                }
                list
            }
            if (files.isEmpty()) {
                _isBusy.value = false
                emitMessage("Aucun fichier compatible trouvé dans ce dossier.")
                return@launch
            }
            val packId = targetPackId ?: container.repository.createPack(
                name = "Import $originLabel",
                author = "Importé",
                sourceOrigin = originLabel
            ).id
            val reports = withContext(Dispatchers.IO) {
                files.map { (uri, name) ->
                    val rep = container.smartConverter.inspectAndConvertUri(uri, name, packId, QualityMode.MAX_QUALITY)
                    if (rep.severity != ConversionSeverity.UNSUPPORTED && rep.outputFilePath != null) {
                        container.repository.addStickerToPack(
                            packId = packId,
                            stickerFile = File(rep.outputFilePath),
                            sourceOriginalFile = rep.sourceBackupPath?.let { File(it) },
                            audioFile = rep.audioFilePath?.let { File(it) },
                            type = rep.stickerType,
                            historyMessage = "Import depuis dossier $originLabel"
                        )
                    }
                    rep
                }
            }
            _conversionReports.value = reports
            _isBusy.value = false
            emitMessage("${reports.count { it.severity != ConversionSeverity.UNSUPPORTED }} sticker(s) importé(s) depuis $originLabel.")
        }
    }

    fun runDuplicateAudit(packId: String? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val packs = withContext(Dispatchers.IO) {
                if (packId != null) listOfNotNull(container.repository.getPackOnce(packId))
                else container.repository.getAllActivePacksOnce()
            }
            _duplicateGroups.value = withContext(Dispatchers.Default) {
                MohPackIntelligence.scanDuplicates(packs)
            }
            _isBusy.value = false
            val count = _duplicateGroups.value.size
            emitMessage(if (count == 0) "Aucun doublon détecté." else "$count groupe(s) de doublons détecté(s).")
        }
    }

    fun deleteDuplicateSticker(stickerId: String) {
        viewModelScope.launch {
            container.repository.removeSticker(stickerId)
            runDuplicateAudit()
        }
    }

    fun runPackRepair(autoFix: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            _repairReport.value = container.packRepair.auditAndRepairAll(autoFix)
            _isBusy.value = false
            val rep = _repairReport.value
            if (rep != null) {
                emitMessage("Analyse terminée : ${rep.repairedCount} réparé(s), ${rep.unrecoverableCount} irrécupérable(s).")
            }
        }
    }

    fun mergePacks(
        sourcePacks: List<PackWithStickers>,
        selectedStickerIds: Set<String>,
        newName: String,
        newAuthor: String,
        coverUri: Uri?,
        deduplicate: Boolean,
        onMerged: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val coverBmp = withContext(Dispatchers.IO) {
                coverUri?.let { context.contentResolver.openInputStream(it)?.use { s -> BitmapFactory.decodeStream(s) } }
            }
            val merged = container.packMerger.mergePacks(
                sourcePacks = sourcePacks,
                selectedStickerIds = selectedStickerIds,
                newName = newName,
                newAuthor = newAuthor,
                coverBitmap = coverBmp,
                deduplicateAutomatically = deduplicate
            )
            coverBmp?.recycle()
            _isBusy.value = false
            emitMessage("Nouveau pack fusionné « ${merged.name} » créé sans modifier les originaux.")
            onMerged(merged.id)
        }
    }

    fun generateBatchCreatorPreviews(uris: List<Uri>, autoRemoveBg: Boolean, recipe: StickerEditRecipe) {
        viewModelScope.launch {
            _isBusy.value = true
            _batchCreatorPreviews.value = withContext(Dispatchers.Default) {
                container.batchEngine.buildBatchCreatorPreviews(uris, autoRemoveBg, recipe)
            }
            _isBusy.value = false
        }
    }

    fun commitBatchCreator(targetPackId: String?, newPackName: String?, qualityMode: QualityMode) {
        val items = _batchCreatorPreviews.value
        if (items.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val packId = targetPackId ?: container.repository.createPack(
                name = newPackName?.ifBlank { "Lot MOH" } ?: "Lot MOH",
                author = "MOH HOUTAROU"
            ).id
            val added = container.batchEngine.commitBatchCreator(packId, items, qualityMode)
            _batchCreatorPreviews.value = emptyList()
            _isBusy.value = false
            emitMessage("$added sticker(s) créés en lot et ajoutés au pack.")
        }
    }

    fun clearBatchCreator() {
        _batchCreatorPreviews.value = emptyList()
    }

    fun generateBatchEditPreviews(stickers: List<StickerItemEntity>, autoRemoveBg: Boolean, recipe: StickerEditRecipe) {
        viewModelScope.launch {
            _isBusy.value = true
            _batchEditPreviews.value = withContext(Dispatchers.Default) {
                container.batchEngine.previewBatchEdit(stickers, autoRemoveBg, recipe)
            }
            _isBusy.value = false
        }
    }

    fun commitBatchEdit(qualityMode: QualityMode) {
        val pairs = _batchEditPreviews.value
        if (pairs.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val count = container.batchEngine.commitBatchEdit(pairs, qualityMode)
            _batchEditPreviews.value = emptyList()
            _isBusy.value = false
            emitMessage("$count sticker(s) mis à jour (originaux préservés).")
        }
    }

    fun clearBatchEdit() {
        _batchEditPreviews.value = emptyList()
    }

    private val _pendingCloudDeepLink = MutableStateFlow<String?>(null)
    val pendingCloudDeepLink: StateFlow<String?> = _pendingCloudDeepLink.asStateFlow()

    fun consumeCloudDeepLink() {
        _pendingCloudDeepLink.value = null
    }

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val data = intent.data
        if (action == Intent.ACTION_VIEW && data != null) {
            if (data.scheme == "mohsticker") {
                when (data.host) {
                    "invite", "community" -> _pendingCloudDeepLink.value = data.toString()
                    else -> previewMohLink(data.toString())
                }
            } else {
                previewZipImport(data)
            }
            return
        }
        if (action == Intent.ACTION_SEND) {
            val streamUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
            val mime = intent.type ?: ""
            if (mime.contains("zip")) {
                previewZipImport(streamUri)
            } else {
                runSmartConverter(listOf(streamUri), null, QualityMode.MAX_QUALITY)
            }
        } else if (action == Intent.ACTION_SEND_MULTIPLE) {
            val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: return
            runSmartConverter(uris, null, QualityMode.MAX_QUALITY)
        }
    }

    private fun shareFile(file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun resolveFileName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
        return uri.lastPathSegment ?: "fichier"
    }

    class Factory(private val context: Context, private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MohViewModel(context.applicationContext, container) as T
        }
    }
}
