package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.domain.model.ChatMessageType
import com.example.domain.model.DmChat
import com.example.domain.model.DmMessage
import com.example.domain.model.PublicProfile
import com.example.domain.model.ReportTargetType
import com.example.domain.model.UiState
import com.example.ui.CloudViewModel
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.MohAvatar
import com.example.ui.components.MohConfirmDialog
import com.example.ui.components.MohSectionHeader
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.SelectCreatorForDmDialog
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

private val DM_REACTION_EMOJIS = listOf("❤️", "👍", "😂", "🔥", "😮", "😢")

@Composable
fun MessengerScreen(
    cloudViewModel: CloudViewModel,
    localPacks: List<PackWithStickers>,
    initialChatId: String? = null,
    onConsumeInitialRoute: () -> Unit = {},
    onOpenSharedCommunityPost: (String) -> Unit,
    onOpenSharedChannel: (String) -> Unit
) {
    val chatsState by cloudViewModel.dmChats.collectAsStateWithLifecycle()
    val profilesState by cloudViewModel.publicProfiles.collectAsStateWithLifecycle()
    val blockedUsers by cloudViewModel.blockedUsers.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var openedChatId by remember { mutableStateOf(initialChatId) }
    var showNewChatDialog by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialChatId) {
        if (initialChatId != null) {
            openedChatId = initialChatId
            onConsumeInitialRoute()
        }
    }

    LaunchedEffect(openedChatId) {
        cloudViewModel.setSelectedDmChatId(openedChatId)
    }

    val allChats = (chatsState as? UiState.Success)?.data.orEmpty()
    val allProfiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val openedChat = remember(allChats, openedChatId) {
        openedChatId?.let { id -> allChats.firstOrNull { it.id == id } }
    }

    if (openedChat != null) {
        DmConversationScreen(
            cloudViewModel = cloudViewModel,
            chat = openedChat,
            localPacks = localPacks,
            allProfiles = allProfiles,
            isPeerBlocked = blockedUsers.any { b -> b.blockedUserId == openedChat.participantUids.firstOrNull { it != cloudViewModel.userId } },
            onBack = { openedChatId = null },
            onOpenSharedCommunityPost = onOpenSharedCommunityPost,
            onOpenSharedChannel = onOpenSharedChannel
        )
        return
    }

    val filteredChats = remember(allChats, searchQuery, cloudViewModel.userId) {
        if (searchQuery.isBlank()) allChats
        else allChats.filter { chat ->
            val peerUid = chat.participantUids.firstOrNull { it != cloudViewModel.userId }.orEmpty()
            val peerName = chat.participantNames[peerUid].orEmpty()
            peerName.contains(searchQuery, ignoreCase = true) || chat.lastMessagePreview.contains(searchQuery, ignoreCase = true)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MOH Messenger", style = MaterialTheme.typography.headlineMedium, color = PureWhite, fontWeight = FontWeight.Bold)
                        Text("Discussions privées 1-à-1 uniquement", style = MaterialTheme.typography.bodySmall, color = CoolGrey)
                    }
                    Button(
                        onClick = { showNewChatDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("new_dm_chat_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nouveau")
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Rechercher une conversation…", color = MutedGrey) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = CoolGrey) },
                        singleLine = true,
                        colors = mohFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { showBlockedDialog = true }, modifier = Modifier.height(54.dp)) {
                        Icon(Icons.Outlined.Block, contentDescription = "Bloqués", tint = CoolGrey)
                    }
                }
            }

            if (chatsState is UiState.Loading) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CrimsonHighlight) } }
            } else if (filteredChats.isEmpty()) {
                item {
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Aucune conversation privée", color = PureWhite, fontWeight = FontWeight.Bold)
                            Text("Démarrez une discussion 1-à-1 avec un créateur de MOH Community.", color = CoolGrey)
                            Button(
                                onClick = { showNewChatDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                            ) { Text("Démarrer une conversation") }
                        }
                    }
                }
            } else {
                items(filteredChats, key = { it.id }) { chat ->
                    val peerUid = chat.participantUids.firstOrNull { it != cloudViewModel.userId }.orEmpty()
                    val peerName = chat.participantNames[peerUid] ?: "Créateur MOH"
                    val peerAvatar = chat.participantAvatars[peerUid]
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                            .clickable { openedChatId = chat.id }
                            .testTag("dm_chat_card_${chat.id}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                            MohAvatar(peerAvatar, peerName, size = 48.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, color = PureWhite, fontWeight = FontWeight.Bold)
                                Text(chat.lastMessagePreview, color = CoolGrey, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatDialog) {
        SelectCreatorForDmDialog(
            title = "Nouvelle discussion 1-à-1",
            profiles = allProfiles,
            myUid = cloudViewModel.userId,
            onSelect = { peer ->
                showNewChatDialog = false
                cloudViewModel.openOrStartDmWith(peer) { chatId ->
                    openedChatId = chatId
                }
            },
            onDismiss = { showNewChatDialog = false }
        )
    }

    if (showBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showBlockedDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Utilisateurs bloqués (${blockedUsers.size})", color = PureWhite) },
            text = {
                if (blockedUsers.isEmpty()) {
                    Text("Aucun utilisateur bloqué.", color = CoolGrey)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(240.dp)) {
                        items(blockedUsers, key = { it.blockedUserId }) { b ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(b.blockedUsername, color = PureWhite, modifier = Modifier.weight(1f))
                                TextButton(onClick = { cloudViewModel.unblockUser(b.blockedUserId) }) {
                                    Text("Débloquer", color = CrimsonHighlight)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBlockedDialog = false }) { Text("Fermer", color = PureWhite) } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DmConversationScreen(
    cloudViewModel: CloudViewModel,
    chat: DmChat,
    localPacks: List<PackWithStickers>,
    allProfiles: List<PublicProfile>,
    isPeerBlocked: Boolean,
    onBack: () -> Unit,
    onOpenSharedCommunityPost: (String) -> Unit,
    onOpenSharedChannel: (String) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val messages by cloudViewModel.selectedDmMessages.collectAsStateWithLifecycle()
    val isRecording by cloudViewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val recordingSec by cloudViewModel.recordingSeconds.collectAsStateWithLifecycle()
    val playingKey by cloudViewModel.playingAudioKey.collectAsStateWithLifecycle()
    val isPaused by cloudViewModel.isAudioPaused.collectAsStateWithLifecycle()

    val peerUid = chat.participantUids.firstOrNull { it != cloudViewModel.userId }.orEmpty()
    val peerName = chat.participantNames[peerUid] ?: "Créateur MOH"
    val peerAvatar = chat.participantAvatars[peerUid]
    val clearedCutoff = chat.clearedAtMillis[cloudViewModel.userId] ?: 0L
    val visibleMessages = remember(messages, clearedCutoff) {
        messages.filter { msg ->
            val msgTime = msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE
            msgTime > clearedCutoff
        }
    }

    var draftText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<DmMessage?>(null) }
    var actionTarget by remember { mutableStateOf<DmMessage?>(null) }
    var forwardTarget by remember { mutableStateOf<DmMessage?>(null) }
    var reportTarget by remember { mutableStateOf<DmMessage?>(null) }
    var showAttachDialog by remember { mutableStateOf(false) }
    var showStickerPackDialog by remember { mutableStateOf(false) }
    var showDeleteChatConfirm by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cloudViewModel.startVoiceNoteRecording()
        else cloudViewModel.emitMsg("Permission microphone refusée.")
    }
    val locPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cloudViewModel.sendCurrentGpsLocationDm(chat, replyTarget).also { replyTarget = null }
        else cloudViewModel.emitMsg("Permission localisation refusée.")
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cloudViewModel.sendDmMediaUri(chat, uri, ChatMessageType.IMAGE, replyTarget).also { replyTarget = null }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) cloudViewModel.sendDmMediaUri(chat, uri, ChatMessageType.VIDEO, replyTarget).also { replyTarget = null }
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) cloudViewModel.sendDmMediaUri(chat, uri, ChatMessageType.DOCUMENT, replyTarget).also { replyTarget = null }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) cloudViewModel.sendDmMediaUri(chat, uri, ChatMessageType.FILE, replyTarget).also { replyTarget = null }
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MohAvatar(peerAvatar, peerName, size = 34.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(peerName, color = PureWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                IconButton(onClick = {
                    if (isPeerBlocked) cloudViewModel.unblockUser(peerUid) else showBlockConfirm = true
                }) {
                    Icon(Icons.Outlined.Block, contentDescription = "Bloquer / Débloquer", tint = if (isPeerBlocked) CrimsonHighlight else CoolGrey)
                }
                IconButton(onClick = { showDeleteChatConfirm = true }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Supprimer conversation", tint = CoolGrey)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        if (isPeerBlocked) {
            Surface(color = CrimsonContainer, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Text("Vous avez bloqué $peerName.", color = PureWhite, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { cloudViewModel.unblockUser(peerUid) }) { Text("Débloquer", color = CrimsonHighlight) }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 680.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (visibleMessages.isEmpty()) {
                item {
                    Text("Démarrez votre conversation privée 1-à-1 avec $peerName.", color = CoolGrey)
                }
            } else {
                items(visibleMessages, key = { it.id }) { msg ->
                    val isMine = msg.senderUid == cloudViewModel.userId
                    DmMessageBubble(
                        msg = msg,
                        isMine = isMine,
                        isPlayingAudio = playingKey == "dm_${msg.id}",
                        isAudioPaused = isPaused,
                        onPlayVoice = { cloudViewModel.toggleVoicePlayback("dm_${msg.id}", chat.id, msg, null) },
                        onOpenAttachment = { cloudViewModel.openAttachmentFromMessage(chat.id, msg, null) },
                        onOpenLocation = {
                            if (msg.latitude != null && msg.longitude != null) {
                                val geoUri = Uri.parse("geo:${msg.latitude},${msg.longitude}?q=${msg.latitude},${msg.longitude}(${Uri.encode(msg.locationLabel ?: peerName)})")
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, geoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }.onFailure {
                                    cloudViewModel.emitMsg("Position : ${msg.latitude}, ${msg.longitude}")
                                }
                            }
                        },
                        onOpenShared = {
                            val ref = msg.sharedRefId ?: return@DmMessageBubble
                            when (msg.typeEnum()) {
                                ChatMessageType.COMMUNITY_SHARE -> onOpenSharedCommunityPost(ref)
                                ChatMessageType.CHANNEL_SHARE -> onOpenSharedChannel(ref)
                                else -> {}
                            }
                        },
                        onClickBubble = { actionTarget = msg }
                    )
                }
            }
        }

        // Composer (Text, Voice, Photo, Video, Stickers, Pack, Document, File, GPS Location)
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
                                cloudViewModel.stopAndSendVoiceDm(chat, replyTarget)
                                replyTarget = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Envoyer")
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showAttachDialog = true }, modifier = Modifier.testTag("dm_attach_button")) {
                            Icon(Icons.Outlined.AttachFile, contentDescription = "Pièce jointe", tint = CoolGrey)
                        }
                        IconButton(onClick = { showStickerPackDialog = true }) {
                            Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Stickers / Packs", tint = CoolGrey)
                        }
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = { Text("Message privé…", color = MutedGrey) },
                            singleLine = true,
                            colors = mohFieldColors(),
                            modifier = Modifier.weight(1f).testTag("dm_message_input")
                        )
                        if (draftText.isBlank()) {
                            IconButton(onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (granted) cloudViewModel.startVoiceNoteRecording()
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }) {
                                Icon(Icons.Outlined.Mic, contentDescription = "Vocal", tint = CrimsonHighlight)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    cloudViewModel.sendDmText(chat, draftText, replyTarget)
                                    draftText = ""
                                    replyTarget = null
                                },
                                modifier = Modifier.testTag("dm_send_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer", tint = CrimsonHighlight)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachDialog) {
        AlertDialog(
            onDismissRequest = { showAttachDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Envoyer une pièce jointe", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showAttachDialog = false; photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Image, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Photo", color = PureWhite)
                    }
                    OutlinedButton(onClick = { showAttachDialog = false; videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Videocam, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Vidéo courte (≤ 2,4 Mo)", color = PureWhite)
                    }
                    OutlinedButton(onClick = { showAttachDialog = false; docPicker.launch(arrayOf("application/pdf", "text/*", "application/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Description, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Document (PDF, etc.)", color = PureWhite)
                    }
                    OutlinedButton(onClick = { showAttachDialog = false; filePicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Autre fichier", color = PureWhite)
                    }
                    OutlinedButton(onClick = {
                        showAttachDialog = false
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (granted) cloudViewModel.sendCurrentGpsLocationDm(chat, replyTarget).also { replyTarget = null }
                        else locPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = CrimsonHighlight); Spacer(Modifier.width(8.dp)); Text("Partager ma position GPS", color = PureWhite)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAttachDialog = false }) { Text("Fermer", color = CoolGrey) } }
        )
    }

    if (showStickerPackDialog) {
        StickerOrPackPickerDialog(
            title = "Envoyer un sticker ou un pack",
            localPacks = localPacks,
            onSelectSticker = { st ->
                showStickerPackDialog = false
                cloudViewModel.sendDmStickerOrPack(chat, st, null, replyTarget)
                replyTarget = null
            },
            onSelectPack = { pk ->
                showStickerPackDialog = false
                cloudViewModel.sendDmStickerOrPack(chat, null, pk, replyTarget)
                replyTarget = null
            },
            onDismiss = { showStickerPackDialog = false }
        )
    }

    actionTarget?.let { msg ->
        val isMine = msg.senderUid == cloudViewModel.userId
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            containerColor = ElevatedSurface,
            title = { Text("Actions sur le message", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        DM_REACTION_EMOJIS.forEach { emoji ->
                            TextButton(onClick = {
                                actionTarget = null
                                cloudViewModel.toggleDmReaction(chat.id, msg, emoji)
                            }) { Text(emoji, style = MaterialTheme.typography.headlineSmall) }
                        }
                    }
                    OutlinedButton(onClick = { actionTarget = null; replyTarget = msg }, modifier = Modifier.fillMaxWidth()) {
                        Text("Répondre", color = PureWhite)
                    }
                    OutlinedButton(onClick = { actionTarget = null; forwardTarget = msg }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Transférer à un autre contact", color = PureWhite)
                    }
                    OutlinedButton(onClick = { actionTarget = null; cloudViewModel.deleteDmMessageForMe(chat.id, msg) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Supprimer pour moi", color = CoolGrey)
                    }
                    if (isMine && !msg.deletedForAll) {
                        OutlinedButton(onClick = { actionTarget = null; cloudViewModel.deleteDmMessageForAll(chat.id, msg) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Supprimer pour tous", color = CrimsonHighlight)
                        }
                    }
                    if (!isMine) {
                        OutlinedButton(onClick = { actionTarget = null; reportTarget = msg }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Flag, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Signaler ce message", color = CrimsonHighlight)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { actionTarget = null }) { Text("Fermer", color = CoolGrey) } }
        )
    }

    forwardTarget?.let { msg ->
        SelectCreatorForDmDialog(
            title = "Transférer le message vers…",
            profiles = allProfiles,
            myUid = cloudViewModel.userId,
            onSelect = { peer ->
                forwardTarget = null
                cloudViewModel.openOrStartDmWith(peer) { targetChatId ->
                    cloudViewModel.forwardDmMessage(
                        DmChat(id = targetChatId, participantUids = listOf(cloudViewModel.userId, peer.userId).sorted()),
                        msg
                    )
                }
            },
            onDismiss = { forwardTarget = null }
        )
    }

    reportTarget?.let { msg ->
        ReportContentDialog(
            targetType = ReportTargetType.PRIVATE_MESSAGE,
            targetLabel = "Message de ${msg.senderUsername}",
            onSubmit = { reason, details ->
                reportTarget = null
                cloudViewModel.submitReport(
                    targetType = ReportTargetType.PRIVATE_MESSAGE,
                    targetId = msg.id,
                    targetOwnerUid = msg.senderUid,
                    reason = reason,
                    details = details,
                    secondaryId = chat.id,
                    snippet = msg.text ?: msg.typeEnum().labelFr
                )
            },
            onDismiss = { reportTarget = null }
        )
    }

    if (showDeleteChatConfirm) {
        MohConfirmDialog(
            title = "Supprimer cette conversation ?",
            message = "L'historique sera masqué de votre liste MOH Messenger.",
            confirmLabel = "Supprimer",
            isDestructive = true,
            onConfirm = {
                showDeleteChatConfirm = false
                cloudViewModel.deleteDmConversation(chat) { onBack() }
            },
            onDismiss = { showDeleteChatConfirm = false }
        )
    }

    if (showBlockConfirm) {
        MohConfirmDialog(
            title = "Bloquer $peerName ?",
            message = "Cet utilisateur ne pourra plus vous envoyer de messages privés.",
            confirmLabel = "Bloquer",
            isDestructive = true,
            onConfirm = {
                showBlockConfirm = false
                cloudViewModel.blockUser(peerUid, peerName)
            },
            onDismiss = { showBlockConfirm = false }
        )
    }
}

@Composable
private fun DmMessageBubble(
    msg: DmMessage,
    isMine: Boolean,
    isPlayingAudio: Boolean,
    isAudioPaused: Boolean,
    onPlayVoice: () -> Unit,
    onOpenAttachment: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenShared: () -> Unit,
    onClickBubble: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isMine) CrimsonContainer else ElevatedSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                .clickable(onClick = onClickBubble)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (msg.forwarded) {
                    Text("Transféré", color = MutedGrey, style = MaterialTheme.typography.labelSmall)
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
                                        contentDescription = "Lire / Pause",
                                        tint = PureWhite
                                    )
                                }
                                Text("Message vocal • ${(msg.durationMs ?: 0L) / 1000}s", color = PureWhite)
                            }
                        }
                        ChatMessageType.IMAGE, ChatMessageType.STICKER -> {
                            Base64ImagePreview(
                                base64 = msg.attachmentBase64,
                                contentDescription = msg.typeEnum().labelFr,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(170.dp).clip(RoundedCornerShape(10.dp))
                            )
                        }
                        ChatMessageType.PACK -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Base64ImagePreview(msg.attachmentBase64, msg.sharedTitle ?: "Pack", modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Pack : ${msg.sharedTitle ?: ""}", color = PureWhite, fontWeight = FontWeight.Bold)
                                    Text(msg.text.orEmpty(), color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        ChatMessageType.LOCATION -> {
                            OutlinedButton(onClick = onOpenLocation) {
                                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = CrimsonHighlight)
                                Spacer(Modifier.width(6.dp))
                                Text(msg.locationLabel ?: "Position GPS", color = PureWhite)
                            }
                        }
                        ChatMessageType.COMMUNITY_SHARE, ChatMessageType.CHANNEL_SHARE -> {
                            Surface(
                                color = CardSurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenShared)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                                    Base64ImagePreview(msg.attachmentBase64, msg.sharedTitle ?: "Partage", modifier = Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text("${msg.typeEnum().labelFr} : ${msg.sharedTitle ?: ""}", color = CrimsonHighlight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                        Text(msg.text.orEmpty(), color = PureWhite, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                    }
                                }
                            }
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
            }
        }
    }
}
