package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GroupWork
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Publish
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerItemEntity
import com.example.domain.model.ChatMessageType
import com.example.domain.model.MohChannel
import com.example.domain.model.TeamMessage
import com.example.domain.model.WorkspaceItem
import com.example.domain.model.WorkspaceProject
import com.example.domain.model.WorkspaceStatus
import com.example.engine.AppMediaCodec
import com.example.ui.CloudViewModel
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.CheckerboardBackground
import com.example.ui.components.MohAvatar
import com.example.ui.components.MohSectionHeader
import com.example.ui.components.MohStatusChip
import com.example.ui.components.StickerFilePreview
import com.example.ui.components.mohFieldColors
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

private val CHANNEL_EMOJIS = listOf("❤️", "🔥", "😂", "👏", "😮", "💯")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChannelWorkspaceTab(
    cloudViewModel: CloudViewModel,
    channel: MohChannel,
    localPacks: List<PackWithStickers>
) {
    val projects by cloudViewModel.selectedWorkspaceProjects.collectAsStateWithLifecycle()
    val items by cloudViewModel.selectedWorkspaceItems.collectAsStateWithLifecycle()
    var openedProjectId by remember { mutableStateOf<String?>(null) }
    var showCreateProjectDialog by remember { mutableStateOf(false) }
    var showAddStickerDialog by remember { mutableStateOf(false) }
    var showAddNoteDialog by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val activeProj = projects.firstOrNull { it.id == openedProjectId }
        if (uri != null && activeProj != null) {
            cloudViewModel.addFileToWorkspace(channel, activeProj, uri)
        }
    }

    LaunchedEffect(openedProjectId) {
        cloudViewModel.setSelectedWorkspaceProjectId(openedProjectId)
    }

    val openedProject = remember(projects, openedProjectId) {
        openedProjectId?.let { id -> projects.firstOrNull { it.id == id } }
    }

    if (openedProject != null) {
        val canEditProject = openedProject.collective || openedProject.leadUid == cloudViewModel.userId
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { openedProjectId = null }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(openedProject.title, color = PureWhite, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${if (openedProject.collective) "Projet collectif" else "Projet individuel (${openedProject.leadUsername})"} • ${openedProject.statusEnum().labelFr}",
                            color = CoolGrey,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WorkspaceStatus.entries.forEach { st ->
                        FilterChip(
                            selected = openedProject.statusEnum() == st,
                            onClick = { if (canEditProject) cloudViewModel.updateWorkspaceStatus(channel.id, openedProject, st) },
                            label = { Text(st.labelFr) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                        )
                    }
                }
            }

            if (canEditProject) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showAddStickerDialog = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sticker")
                        }
                        OutlinedButton(onClick = { showAddNoteDialog = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Note")
                        }
                        OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Fichier")
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { cloudViewModel.publishWorkspaceProject(channel, openedProject, items) },
                    enabled = items.any { it.itemType == "STICKER" },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("publish_workspace_to_channel")
                ) {
                    Icon(Icons.Outlined.Publish, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Finaliser et publier sur la chaîne")
                }
            }

            if (items.isEmpty()) {
                item { Text("Ajoutez des stickers, fichiers ou notes dans ce projet Workspace.", color = CoolGrey) }
            } else {
                items(items, key = { it.id }) { wi ->
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                            if (wi.itemType == "STICKER" && !wi.payloadBase64.isNullOrBlank()) {
                                Base64ImagePreview(
                                    base64 = wi.payloadBase64,
                                    contentDescription = wi.fileName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${wi.itemType} • ${wi.fileName}", color = PureWhite, fontWeight = FontWeight.SemiBold)
                                if (!wi.note.isNullOrBlank()) {
                                    Text(wi.note, color = CoolGrey, style = MaterialTheme.typography.bodySmall)
                                }
                                Text("Par ${wi.contributorUsername}", color = MutedGrey, style = MaterialTheme.typography.labelSmall)
                            }
                            if (canEditProject) {
                                IconButton(onClick = { cloudViewModel.deleteWorkspaceItem(channel.id, openedProject.id, wi) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Retirer", tint = MutedGrey)
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MohSectionHeader(
                    title = "MOH Workspace",
                    subtitle = "Atelier privé de l'équipe admin (projets collectifs ou individuels)",
                    actionLabel = "Nouveau projet",
                    onActionClick = { showCreateProjectDialog = true }
                )
            }
            if (projects.isEmpty()) {
                item {
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.GroupWork, contentDescription = null, tint = CrimsonHighlight)
                                Spacer(Modifier.width(8.dp))
                                Text("Aucun projet Workspace", color = PureWhite, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "Créez un espace pour collaborer sur des packs collectifs ou préparer vos propres créations avant diffusion sur « ${channel.name} ».",
                                color = CoolGrey
                            )
                            Button(
                                onClick = { showCreateProjectDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                            ) { Text("Créer un projet Workspace") }
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { proj ->
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                            .clickable { openedProjectId = proj.id }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                            Base64ImagePreview(
                                base64 = proj.coverBase64,
                                contentDescription = proj.title,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(proj.title, color = PureWhite, fontWeight = FontWeight.Bold)
                                Text(
                                    "${if (proj.collective) "Collectif" else "Individuel"} • ${proj.stickersCount} sticker(s) • Par ${proj.leadUsername}",
                                    color = CoolGrey,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            MohStatusChip(label = proj.statusEnum().labelFr, isPositive = proj.statusEnum() == WorkspaceStatus.PUBLISHED)
                        }
                    }
                }
            }
        }
    }

    if (showCreateProjectDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var collective by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreateProjectDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Nouveau projet Workspace", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nom du projet / pack") }, singleLine = true, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Objectif / notes") }, maxLines = 3, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = collective,
                            onClick = { collective = true },
                            label = { Text("Collectif (équipe)") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonPrimary, selectedLabelColor = PureWhite)
                        )
                        FilterChip(
                            selected = !collective,
                            onClick = { collective = false },
                            label = { Text("Individuel") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonPrimary, selectedLabelColor = PureWhite)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateProjectDialog = false
                        cloudViewModel.createWorkspaceProject(channel, title, desc, collective)
                    },
                    enabled = title.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Créer") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateProjectDialog = false }) { Text("Annuler", color = CoolGrey) }
            }
        )
    }

    if (showAddStickerDialog && openedProject != null) {
        StickerOrPackPickerDialog(
            title = "Importer un sticker local dans le Workspace",
            localPacks = localPacks,
            onSelectSticker = { st ->
                showAddStickerDialog = false
                cloudViewModel.addStickerToWorkspace(channel, openedProject, st)
            },
            onSelectPack = null,
            onDismiss = { showAddStickerDialog = false }
        )
    }

    if (showAddNoteDialog && openedProject != null) {
        var noteTitle by remember { mutableStateOf("Idée") }
        var noteBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Ajouter une note collaborative", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Titre") }, singleLine = true, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = noteBody, onValueChange = { noteBody = it }, label = { Text("Contenu") }, maxLines = 4, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddNoteDialog = false
                        cloudViewModel.addNoteToWorkspace(channel, openedProject, noteTitle, noteBody)
                    },
                    enabled = noteBody.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Ajouter") }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) { Text("Annuler", color = CoolGrey) }
            }
        )
    }
}

@Composable
fun ChannelTeamChatTab(
    cloudViewModel: CloudViewModel,
    channel: MohChannel,
    localPacks: List<PackWithStickers>
) {
    val context = LocalContext.current
    val messages by cloudViewModel.selectedTeamMessages.collectAsStateWithLifecycle()
    val isRecording by cloudViewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val recordingSec by cloudViewModel.recordingSeconds.collectAsStateWithLifecycle()
    val playingKey by cloudViewModel.playingAudioKey.collectAsStateWithLifecycle()
    val isPaused by cloudViewModel.isAudioPaused.collectAsStateWithLifecycle()

    var draftText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<TeamMessage?>(null) }
    var reactionTarget by remember { mutableStateOf<TeamMessage?>(null) }
    var showMediaSheet by remember { mutableStateOf(false) }
    var showStickerPackPicker by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cloudViewModel.startVoiceNoteRecording()
        else cloudViewModel.emitMsg("Permission microphone refusée.")
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cloudViewModel.sendTeamMediaUri(channel, uri, ChatMessageType.IMAGE, replyTarget).also { replyTarget = null }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cloudViewModel.sendTeamMediaUri(channel, uri, ChatMessageType.VIDEO, replyTarget).also { replyTarget = null }
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) cloudViewModel.sendTeamMediaUri(channel, uri, ChatMessageType.DOCUMENT, replyTarget).also { replyTarget = null }
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        Surface(color = CardSurfaceHigh, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Discussion privée équipe (${channel.teamMemberUids.size} admins) • Historique chiffré Firestore",
                color = CoolGrey,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (messages.isEmpty()) {
                item { Text("Aucun message d'équipe pour le moment. Coordonnez vos prochains packs ici !", color = CoolGrey) }
            } else {
                items(messages, key = { it.id }) { msg ->
                    TeamChatBubble(
                        msg = msg,
                        isMine = msg.senderUid == cloudViewModel.userId,
                        isPlayingAudio = playingKey == "tm_${msg.id}",
                        isAudioPaused = isPaused,
                        onPlayVoice = { cloudViewModel.toggleVoicePlayback("tm_${msg.id}", null, null, msg) },
                        onOpenAttachment = { cloudViewModel.openAttachmentFromMessage(null, null, msg) },
                        onReply = { replyTarget = msg },
                        onReactClick = { reactionTarget = msg },
                        onDeleteForAll = { cloudViewModel.deleteTeamMessageForAll(channel.id, msg) }
                    )
                }
            }
        }

        Surface(color = ElevatedSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (replyTarget != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Réponse à ${replyTarget?.senderUsername}", color = CrimsonHighlight, style = MaterialTheme.typography.labelSmall)
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Annuler", tint = CoolGrey, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                if (isRecording) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Enregistrement vocal… ${recordingSec}s", color = CrimsonHighlight, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { cloudViewModel.cancelVoiceNoteRecording() }) { Text("Annuler", color = CoolGrey) }
                        Button(
                            onClick = {
                                cloudViewModel.stopAndSendVoiceTeam(channel, replyTarget)
                                replyTarget = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Envoyer vocal", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Envoyer")
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showMediaSheet = true }) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = "Joindre", tint = CoolGrey)
                        }
                        IconButton(onClick = { showStickerPackPicker = true }) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Stickers / Packs", tint = CoolGrey)
                        }
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = { Text("Message d'équipe…", color = MutedGrey) },
                            singleLine = true,
                            colors = mohFieldColors(),
                            modifier = Modifier.weight(1f).testTag("team_chat_input")
                        )
                        if (draftText.isBlank()) {
                            IconButton(onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) cloudViewModel.startVoiceNoteRecording()
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }) {
                                Icon(Icons.Outlined.Mic, contentDescription = "Enregistrer message vocal", tint = CrimsonHighlight)
                            }
                        } else {
                            IconButton(onClick = {
                                cloudViewModel.sendTeamTextMessage(channel, draftText, replyTarget)
                                draftText = ""
                                replyTarget = null
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer", tint = CrimsonHighlight)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMediaSheet) {
        AlertDialog(
            onDismissRequest = { showMediaSheet = false },
            containerColor = ElevatedSurface,
            title = { Text("Partager dans l'équipe", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showMediaSheet = false; photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Image, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Photo", color = PureWhite)
                    }
                    OutlinedButton(onClick = { showMediaSheet = false; videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Videocam, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Vidéo courte", color = PureWhite)
                    }
                    OutlinedButton(onClick = { showMediaSheet = false; docPicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Description, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Document / Fichier", color = PureWhite)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showMediaSheet = false }) { Text("Fermer", color = CoolGrey) } }
        )
    }

    if (showStickerPackPicker) {
        StickerOrPackPickerDialog(
            title = "Envoyer un sticker ou un pack",
            localPacks = localPacks,
            onSelectSticker = { st ->
                showStickerPackPicker = false
                cloudViewModel.sendTeamStickerOrPack(channel, st, null, replyTarget)
                replyTarget = null
            },
            onSelectPack = { pk ->
                showStickerPackPicker = false
                cloudViewModel.sendTeamStickerOrPack(channel, null, pk, replyTarget)
                replyTarget = null
            },
            onDismiss = { showStickerPackPicker = false }
        )
    }

    reactionTarget?.let { targetMsg ->
        AlertDialog(
            onDismissRequest = { reactionTarget = null },
            containerColor = ElevatedSurface,
            title = { Text("Réagir au message", color = PureWhite) },
            text = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CHANNEL_EMOJIS.forEach { emoji ->
                        TextButton(onClick = {
                            reactionTarget = null
                            cloudViewModel.toggleTeamReaction(channel.id, targetMsg, emoji)
                        }) { Text(emoji, style = MaterialTheme.typography.headlineSmall) }
                    }
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun TeamChatBubble(
    msg: TeamMessage,
    isMine: Boolean,
    isPlayingAudio: Boolean,
    isAudioPaused: Boolean,
    onPlayVoice: () -> Unit,
    onOpenAttachment: () -> Unit,
    onReply: () -> Unit,
    onReactClick: () -> Unit,
    onDeleteForAll: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isMine) CrimsonContainer else ElevatedSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(0.84f).border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!isMine) {
                    Text(msg.senderUsername, color = CrimsonHighlight, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                if (!msg.replyToSnippet.isNullOrBlank()) {
                    Surface(color = ObsidianBlack.copy(alpha = 0.5f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text("${msg.replyToSender ?: ""}: ${msg.replyToSnippet}", color = CoolGrey, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(6.dp))
                    }
                }
                if (msg.deletedForAll) {
                    Text("Message supprimé", color = MutedGrey, style = MaterialTheme.typography.bodySmall)
                } else {
                    when (msg.typeEnum()) {
                        ChatMessageType.VOICE -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onPlayVoice) {
                                    Icon(
                                        if (isPlayingAudio && !isAudioPaused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Lire message vocal",
                                        tint = PureWhite
                                    )
                                }
                                Text("Vocal • ${(msg.durationMs ?: 0L) / 1000}s", color = PureWhite)
                            }
                        }
                        ChatMessageType.IMAGE, ChatMessageType.STICKER -> {
                            Base64ImagePreview(
                                base64 = msg.attachmentBase64,
                                contentDescription = msg.typeEnum().labelFr,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(160.dp).clip(RoundedCornerShape(10.dp))
                            )
                        }
                        ChatMessageType.PACK -> {
                            Text("Pack partagé : ${msg.sharedTitle ?: ""}", color = PureWhite, fontWeight = FontWeight.SemiBold)
                            Text(msg.text.orEmpty(), color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                        }
                        ChatMessageType.VIDEO, ChatMessageType.DOCUMENT, ChatMessageType.FILE -> {
                            OutlinedButton(onClick = onOpenAttachment) {
                                Text("${msg.typeEnum().labelFr} : ${msg.attachmentName ?: "Ouvrir"}", color = PureWhite)
                            }
                        }
                        else -> {
                            Text(msg.text.orEmpty(), color = PureWhite)
                        }
                    }
                }
                if (msg.reactions.isNotEmpty()) {
                    Text(msg.reactions.values.distinct().joinToString(" ") + " (${msg.reactions.size})", style = MaterialTheme.typography.labelSmall, color = PureWhite)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Répondre", color = CoolGrey, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable(onClick = onReply))
                    Text("Réagir", color = CoolGrey, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable(onClick = onReactClick))
                    if (isMine && !msg.deletedForAll) {
                        Text("Suppr.", color = CrimsonHighlight, style = MaterialTheme.typography.labelSmall, modifier = Modifier.clickable(onClick = onDeleteForAll))
                    }
                }
            }
        }
    }
}

@Composable
fun StickerOrPackPickerDialog(
    title: String,
    localPacks: List<PackWithStickers>,
    onSelectSticker: (StickerItemEntity) -> Unit,
    onSelectPack: ((PackWithStickers) -> Unit)?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text(title, color = PureWhite) },
        text = {
            if (localPacks.isEmpty()) {
                Text("Aucun pack local disponible.", color = CoolGrey)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                    items(localPacks, key = { it.pack.id }) { pw ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(pw.pack.name, color = PureWhite, fontWeight = FontWeight.Bold)
                                if (onSelectPack != null) {
                                    TextButton(onClick = { onSelectPack(pw) }) {
                                        Text("Envoyer le pack", color = CrimsonHighlight)
                                    }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(pw.orderedStickers, key = { it.id }) { st ->
                                    StickerFilePreview(
                                        filePath = st.filePath,
                                        stickerType = st.type,
                                        contentDescription = "Sticker",
                                        modifier = Modifier.size(56.dp).clickable { onSelectSticker(st) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fermer", color = CoolGrey) } }
    )
}
