package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.data.remote.ChannelWorkspaceRepository
import com.example.domain.model.ChannelPost
import com.example.domain.model.DmChat
import com.example.domain.model.MohChannel
import com.example.domain.model.PublicProfile
import com.example.domain.model.UiState
import com.example.ui.CloudViewModel
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.MohAvatar
import com.example.ui.components.MohConfirmDialog
import com.example.ui.components.MohSectionHeader
import com.example.ui.components.MohStatusChip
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

private val CHANNEL_REACTION_EMOJIS = listOf("❤️", "🔥", "😂", "👏", "😮", "💯")

@Composable
fun ChannelsScreen(
    cloudViewModel: CloudViewModel,
    localPacks: List<PackWithStickers>,
    initialChannelId: String? = null,
    initialChannelTab: Int = 0,
    initialInviteCode: String? = null,
    onConsumeInitialRoute: () -> Unit = {},
    onOpenImportedLocalPack: (String) -> Unit,
    onOpenDmChat: (String) -> Unit
) {
    val channelsState by cloudViewModel.channels.collectAsStateWithLifecycle()
    val profilesState by cloudViewModel.publicProfiles.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var openedChannelId by remember { mutableStateOf(initialChannelId) }
    var detailTab by remember { mutableIntStateOf(initialChannelTab) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinInviteDialog by remember { mutableStateOf(initialInviteCode != null) }
    var inviteInput by remember(initialInviteCode) { mutableStateOf(initialInviteCode.orEmpty()) }

    LaunchedEffect(initialChannelId, initialChannelTab, initialInviteCode) {
        if (initialChannelId != null) {
            openedChannelId = initialChannelId
            detailTab = initialChannelTab
            onConsumeInitialRoute()
        } else if (initialInviteCode != null) {
            inviteInput = initialInviteCode
            showJoinInviteDialog = true
            onConsumeInitialRoute()
        }
    }

    LaunchedEffect(openedChannelId) {
        cloudViewModel.setSelectedChannelId(openedChannelId)
    }

    val allChannels = (channelsState as? UiState.Success)?.data.orEmpty()
    val allProfiles = (profilesState as? UiState.Success)?.data.orEmpty()

    if (openedChannelId != null) {
        ChannelDetailScreen(
            cloudViewModel = cloudViewModel,
            localPacks = localPacks,
            allProfiles = allProfiles,
            initialTab = detailTab,
            onBack = { openedChannelId = null },
            onOpenImportedLocalPack = onOpenImportedLocalPack,
            onOpenDmChat = onOpenDmChat
        )
        return
    }

    val filtered = remember(allChannels, searchQuery) {
        if (searchQuery.isBlank()) allChannels
        else allChannels.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true) ||
                it.ownerUsername.contains(searchQuery, ignoreCase = true)
        }
    }

    val myTeamChannels = filtered.filter { cloudViewModel.userId in it.teamMemberUids }
    val otherChannels = filtered.filter { cloudViewModel.userId !in it.teamMemberUids }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text("MOH Channels", style = MaterialTheme.typography.headlineMedium, color = PureWhite, fontWeight = FontWeight.Bold)
                    Text("Chaînes de diffusion, équipes admin et MOH Workspace", style = MaterialTheme.typography.bodySmall, color = CoolGrey)
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("create_channel_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Créer chaîne")
                    }
                    OutlinedButton(
                        onClick = { showJoinInviteDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("join_team_invite_button")
                    ) {
                        Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp), tint = PureWhite)
                        Spacer(Modifier.width(6.dp))
                        Text("Rejoindre équipe", color = PureWhite)
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Rechercher une chaîne…", color = MutedGrey) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = CoolGrey) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Effacer", tint = CoolGrey)
                            }
                        }
                    },
                    singleLine = true,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (channelsState is UiState.Loading) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CrimsonHighlight) } }
            } else {
                if (myTeamChannels.isNotEmpty()) {
                    item {
                        MohSectionHeader(
                            title = "Mes équipes & chaînes (${myTeamChannels.size})",
                            subtitle = "Accès complet : publications, Workspace et discussion d'équipe"
                        )
                    }
                    items(myTeamChannels, key = { it.id }) { ch ->
                        ChannelSummaryCard(ch, isTeam = true, onOpen = { detailTab = 0; openedChannelId = ch.id })
                    }
                }

                item {
                    MohSectionHeader(
                        title = "Découvrir les chaînes (${otherChannels.size})",
                        subtitle = "Abonnez-vous et réagissez par emojis (aucun commentaire)"
                    )
                }
                if (otherChannels.isEmpty() && myTeamChannels.isEmpty()) {
                    item {
                        Surface(
                            color = ElevatedSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                        ) {
                            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.Campaign, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(36.dp))
                                Text("Aucune chaîne disponible", color = PureWhite, fontWeight = FontWeight.Bold)
                                Text("Créez la première chaîne MOH et invitez votre équipe de 5 à 10 créateurs.", color = CoolGrey)
                            }
                        }
                    }
                } else {
                    items(otherChannels, key = { it.id }) { ch ->
                        ChannelSummaryCard(ch, isTeam = false, onOpen = { detailTab = 0; openedChannelId = ch.id })
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrEditChannelDialog(
            title = "Créer une chaîne MOH",
            onConfirm = { name, desc, uri ->
                showCreateDialog = false
                cloudViewModel.createChannel(name, desc, uri) { newCid ->
                    detailTab = 3 // Open Team & Invite tab immediately
                    openedChannelId = newCid
                }
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    if (showJoinInviteDialog) {
        AlertDialog(
            onDismissRequest = { showJoinInviteDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Rejoindre une équipe admin", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Collez le code d'invitation ou le lien mohsticker://invite/… envoyé par le propriétaire de la chaîne (équipe de 5 à 10 admins).",
                        color = CoolGrey
                    )
                    OutlinedTextField(
                        value = inviteInput,
                        onValueChange = { inviteInput = it },
                        label = { Text("Code ou lien d'invitation") },
                        singleLine = true,
                        colors = mohFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("invite_code_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showJoinInviteDialog = false
                        cloudViewModel.joinChannelViaInvite(inviteInput) { cid ->
                            detailTab = 2
                            openedChannelId = cid
                        }
                    },
                    enabled = inviteInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Rejoindre") }
            },
            dismissButton = { TextButton(onClick = { showJoinInviteDialog = false }) { Text("Annuler", color = CoolGrey) } }
        )
    }
}

@Composable
private fun ChannelSummaryCard(channel: MohChannel, isTeam: Boolean, onOpen: () -> Unit) {
    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpen)
            .testTag("channel_card_${channel.id}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Base64ImagePreview(
                base64 = channel.photoBase64,
                contentDescription = channel.name,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(channel.name, color = PureWhite, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (channel.description.isNotBlank()) {
                    Text(channel.description, color = CoolGrey, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "${channel.subscribersCount} abonné(s) • ${channel.postsCount} packs",
                    color = MutedGrey,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            if (isTeam) {
                MohStatusChip(label = "Équipe ${channel.teamMemberUids.size}/10", isPositive = true)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelDetailScreen(
    cloudViewModel: CloudViewModel,
    localPacks: List<PackWithStickers>,
    allProfiles: List<PublicProfile>,
    initialTab: Int,
    onBack: () -> Unit,
    onOpenImportedLocalPack: (String) -> Unit,
    onOpenDmChat: (String) -> Unit
) {
    BackHandler { onBack() }

    val channel by cloudViewModel.selectedChannel.collectAsStateWithLifecycle()
    val posts by cloudViewModel.selectedChannelPosts.collectAsStateWithLifecycle()
    val mySub by cloudViewModel.myChannelSubscription.collectAsStateWithLifecycle()
    val subscribers by cloudViewModel.selectedChannelSubscribers.collectAsStateWithLifecycle()
    val logs by cloudViewModel.selectedChannelLogs.collectAsStateWithLifecycle()

    val ch = channel
    if (ch == null) {
        Box(Modifier.fillMaxSize().background(ObsidianBlack), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CrimsonHighlight)
        }
        return
    }

    val isTeam = cloudViewModel.userId in ch.teamMemberUids
    val isOwner = ch.ownerUid == cloudViewModel.userId
    var selectedTab by remember(isTeam, initialTab) {
        mutableIntStateOf(if (isTeam) initialTab.coerceIn(0, 3) else 0)
    }

    var showPublishPackDialog by remember { mutableStateOf(false) }
    var editingPost by remember { mutableStateOf<ChannelPost?>(null) }
    var showEditChannelDialog by remember { mutableStateOf(false) }
    var shareTargetPost by remember { mutableStateOf<ChannelPost?>(null) }
    var showDmSharePicker by remember { mutableStateOf(false) }
    var showTransferOwnerDialog by remember { mutableStateOf(false) }
    var memberToRemove by remember { mutableStateOf<Pair<String, String>?>(null) }

    val teamProfiles = remember(allProfiles, ch.teamMemberUids) {
        ch.teamMemberUids.map { uid ->
            allProfiles.firstOrNull { it.userId == uid } ?: PublicProfile(userId = uid, username = if (uid == ch.ownerUid) ch.ownerUsername else "Admin")
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TopAppBar(
            title = { Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = PureWhite) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                if (mySub != null) {
                    val alertsOn = mySub?.notificationsEnabled == true
                    IconButton(onClick = { cloudViewModel.toggleChannelAlerts(ch.id, !alertsOn) }) {
                        Icon(
                            if (alertsOn) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                            contentDescription = "Notifications chaîne",
                            tint = if (alertsOn) CrimsonHighlight else CoolGrey
                        )
                    }
                }
                IconButton(onClick = { cloudViewModel.shareChannelExternally(ch) }) {
                    Icon(Icons.Outlined.Share, contentDescription = "Partager la chaîne", tint = PureWhite)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        // Channel Header Banner
        Surface(color = ElevatedSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Base64ImagePreview(ch.photoBase64, ch.name, modifier = Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ch.description.ifBlank { "Chaîne officielle MOH" }, color = CoolGrey, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        Text("${ch.subscribersCount} abonné(s) • Équipe ${ch.teamMemberUids.size}/10", color = MutedGrey, style = MaterialTheme.typography.labelSmall)
                    }
                    Button(
                        onClick = { cloudViewModel.toggleSubscribeChannel(ch, mySub != null) },
                        colors = ButtonDefaults.buttonColors(containerColor = if (mySub != null) CardSurfaceHigh else CrimsonPrimary)
                    ) {
                        Text(if (mySub != null) "Abonné" else "S'abonner")
                    }
                }
            }
        }

        if (isTeam) {
            val teamTabs = listOf("Publications", "Workspace", "Équipe Chat", "Équipe & Log")
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ObsidianBlack,
                contentColor = PureWhite,
                indicator = { pos -> SecondaryIndicator(Modifier.tabIndicatorOffset(pos[selectedTab]), color = CrimsonHighlight) }
            ) {
                teamTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (selectedTab == idx) PureWhite else CoolGrey) }
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> {
                    // Publications (Broadcast Feed — EMOJI REACTIONS ONLY, NO COMMENTS!)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).align(Alignment.TopCenter),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isTeam) {
                            item {
                                Button(
                                    onClick = { showPublishPackDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("publish_channel_post_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Publier un pack sur la chaîne")
                                }
                            }
                        }

                        if (posts.isEmpty()) {
                            item {
                                Text("Aucune publication diffusée dans cette chaîne pour l'instant.", color = CoolGrey)
                            }
                        } else {
                            items(posts, key = { it.id }) { post ->
                                ChannelPostBroadcastCard(
                                    cloudViewModel = cloudViewModel,
                                    channel = ch,
                                    post = post,
                                    isTeam = isTeam,
                                    onImport = {
                                        cloudViewModel.importChannelPostLocally(post) { newPackId ->
                                            onOpenImportedLocalPack(newPackId)
                                        }
                                    },
                                    onShareDm = {
                                        shareTargetPost = post
                                        showDmSharePicker = true
                                    },
                                    onShareExternal = { cloudViewModel.shareChannelExternally(ch, post) },
                                    onEdit = { editingPost = post },
                                    onDelete = { cloudViewModel.deleteChannelPost(ch, post) }
                                )
                            }
                        }
                    }
                }
                1 -> if (isTeam) {
                    ChannelWorkspaceTab(cloudViewModel = cloudViewModel, channel = ch, localPacks = localPacks)
                }
                2 -> if (isTeam) {
                    ChannelTeamChatTab(cloudViewModel = cloudViewModel, channel = ch, localPacks = localPacks)
                }
                3 -> if (isTeam) {
                    // Team Management, 5-10 Limits, Ownership Transfer, Subscribers & Audit Log
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).align(Alignment.TopCenter),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            val size = ch.teamMemberUids.size
                            Surface(
                                color = ElevatedSurface,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Équipe privée (${size}/10)", color = PureWhite, fontWeight = FontWeight.Bold)
                                        MohStatusChip(
                                            label = when {
                                                size >= ChannelWorkspaceRepository.MAX_TEAM_MEMBERS -> "Équipe complète (10/10)"
                                                size < ChannelWorkspaceRepository.MIN_TEAM_MEMBERS -> "Minimum recommandé : 5 (${ChannelWorkspaceRepository.MIN_TEAM_MEMBERS - size} restants)"
                                                else -> "Actif (5-10 membres)"
                                            },
                                            isPositive = size >= ChannelWorkspaceRepository.MIN_TEAM_MEMBERS
                                        )
                                    }
                                    Text("Code d'invitation : ${ch.inviteCode}", color = CrimsonHighlight, fontWeight = FontWeight.SemiBold)
                                    Text("Lien : mohsticker://invite/${ch.inviteCode}", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = { cloudViewModel.shareInviteLink(ch) },
                                            enabled = size < ChannelWorkspaceRepository.MAX_TEAM_MEMBERS,
                                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Inviter", maxLines = 1)
                                        }
                                        OutlinedButton(onClick = { showEditChannelDialog = true }, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Modifier chaîne", maxLines = 1)
                                        }
                                    }
                                    if (isOwner && teamProfiles.size > 1) {
                                        OutlinedButton(
                                            onClick = { showTransferOwnerDialog = true },
                                            modifier = Modifier.fillMaxWidth().testTag("transfer_ownership_button")
                                        ) {
                                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Transférer la propriété de la chaîne", color = PureWhite)
                                        }
                                    } else if (!isOwner) {
                                        OutlinedButton(
                                            onClick = { cloudViewModel.leaveTeam(ch) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Quitter l'équipe", color = CrimsonHighlight)
                                        }
                                    }
                                }
                            }
                        }

                        item { MohSectionHeader(title = "Administrateurs (${teamProfiles.size}/10)") }
                        items(teamProfiles, key = { "tm_prof_${it.userId}" }) { member ->
                            Surface(
                                color = ElevatedSurface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                    MohAvatar(member.avatarBase64, member.username, size = 38.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.username, color = PureWhite, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            if (member.userId == ch.ownerUid) "Propriétaire" else "Administrateur",
                                            color = if (member.userId == ch.ownerUid) CrimsonHighlight else CoolGrey,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    if (isOwner && member.userId != ch.ownerUid) {
                                        IconButton(onClick = { memberToRemove = member.userId to member.username }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Retirer membre", tint = CrimsonHighlight)
                                        }
                                    }
                                }
                            }
                        }

                        item { MohSectionHeader(title = "Abonnés (${subscribers.size})") }
                        if (subscribers.isEmpty()) {
                            item { Text("Aucun abonné inscrit pour le moment.", color = CoolGrey) }
                        } else {
                            items(subscribers, key = { "sub_${it.userId}" }) { sub ->
                                Surface(
                                    color = ElevatedSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                        MohAvatar(sub.avatarBase64, sub.username, size = 34.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Text(sub.username, color = PureWhite, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { cloudViewModel.removeSubscriberAsTeam(ch, sub.userId) }) {
                                            Text("Retirer", color = CoolGrey)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.History, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Journal d'activité de l'équipe (${logs.size})", color = PureWhite, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        items(logs, key = { it.id }) { log ->
                            Surface(color = CardSurfaceHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(log.summary, color = PureWhite, style = MaterialTheme.typography.bodySmall)
                                    Text(log.actorUsername, color = MutedGrey, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPublishPackDialog) {
        PublishLocalPackToChannelDialog(
            localPacks = localPacks,
            onPublish = { pack, title, desc, collective ->
                showPublishPackDialog = false
                cloudViewModel.publishPackToChannel(ch, pack, title, desc, collective)
            },
            onDismiss = { showPublishPackDialog = false }
        )
    }

    editingPost?.let { post ->
        EditChannelPostDialog(
            post = post,
            onSave = { title, desc, collective ->
                editingPost = null
                cloudViewModel.editChannelPost(ch, post.id, title, desc, collective)
            },
            onDismiss = { editingPost = null }
        )
    }

    if (showEditChannelDialog) {
        CreateOrEditChannelDialog(
            title = "Modifier la chaîne",
            initialName = ch.name,
            initialDescription = ch.description,
            onConfirm = { name, desc, uri ->
                showEditChannelDialog = false
                cloudViewModel.updateChannelInfo(ch, name, desc, uri)
            },
            onDismiss = { showEditChannelDialog = false }
        )
    }

    if (showDmSharePicker) {
        SelectCreatorForDmDialog(
            title = "Partager en message privé MOH",
            profiles = allProfiles,
            myUid = cloudViewModel.userId,
            onSelect = { peer ->
                showDmSharePicker = false
                val postToShare = shareTargetPost
                cloudViewModel.openOrStartDmWith(peer) { chatId ->
                    cloudViewModel.shareChannelToDm(
                        DmChat(id = chatId, participantUids = listOf(cloudViewModel.userId, peer.userId).sorted()),
                        ch,
                        postToShare
                    )
                    onOpenDmChat(chatId)
                }
            },
            onDismiss = { showDmSharePicker = false }
        )
    }

    if (showTransferOwnerDialog) {
        val eligible = teamProfiles.filter { it.userId != ch.ownerUid }
        AlertDialog(
            onDismissRequest = { showTransferOwnerDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Transférer la propriété", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("L'équipe, les abonnés et les publications seront conservés. Choisissez le nouveau propriétaire :", color = CoolGrey)
                    eligible.forEach { member ->
                        Surface(
                            color = CardSurfaceHigh,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable {
                                showTransferOwnerDialog = false
                                cloudViewModel.transferOwnership(ch, member)
                            }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                MohAvatar(member.avatarBase64, member.username, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(member.username, color = PureWhite, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showTransferOwnerDialog = false }) { Text("Annuler", color = CoolGrey) } }
        )
    }

    memberToRemove?.let { (targetUid, targetName) ->
        MohConfirmDialog(
            title = "Retirer $targetName ?",
            message = "Ce membre perdra l'accès au Workspace et au chat privé de la chaîne.",
            confirmLabel = "Retirer",
            isDestructive = true,
            onConfirm = {
                memberToRemove = null
                cloudViewModel.removeTeamMember(ch, targetUid, targetName)
            },
            onDismiss = { memberToRemove = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChannelPostBroadcastCard(
    cloudViewModel: CloudViewModel,
    channel: MohChannel,
    post: ChannelPost,
    isTeam: Boolean,
    onImport: () -> Unit,
    onShareDm: () -> Unit,
    onShareExternal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val myReaction by remember(channel.id, post.id) {
        cloudViewModel.observeMyReaction(channel.id, post.id)
    }.collectAsStateWithLifecycle(initialValue = null)

    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Base64ImagePreview(post.coverBase64, post.title, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(post.title, color = PureWhite, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${post.stickerCount} stickers • ${if (post.collective) "Création collective" else "Par ${post.authorUsername}"}",
                        color = CoolGrey,
                        style = MaterialTheme.typography.labelSmall
                    )
                    if (!post.description.isNullOrBlank()) {
                        Text(post.description, color = PureWhite, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // Emoji-only Reactions Bar (NO comments section on channels)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CHANNEL_REACTION_EMOJIS.forEach { emoji ->
                    val count = post.reactionCounts[emoji] ?: 0L
                    val selected = myReaction?.emoji == emoji
                    FilterChip(
                        selected = selected,
                        onClick = { cloudViewModel.toggleChannelPostReaction(channel, post, emoji, myReaction) },
                        label = { Text(if (count > 0) "$emoji $count" else emoji) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CrimsonContainer,
                            selectedLabelColor = PureWhite
                        )
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onImport,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Importer (${post.importsCount})", maxLines = 1)
                }
                OutlinedButton(onClick = onShareDm) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Envoyer DM", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = onShareExternal) {
                    Icon(Icons.Outlined.Share, contentDescription = "Partager", modifier = Modifier.size(16.dp))
                }
            }

            if (isTeam) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onEdit) { Text("Modifier", color = CoolGrey) }
                    TextButton(onClick = onDelete) { Text("Supprimer", color = CrimsonHighlight) }
                }
            }
        }
    }
}

@Composable
private fun CreateOrEditChannelDialog(
    title: String,
    initialName: String = "",
    initialDescription: String = "",
    onConfirm: (name: String, description: String, photoUri: Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var desc by remember { mutableStateOf(initialDescription) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text(title, color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (photoUri != null) "Photo sélectionnée" else "Photo de la chaîne (galerie)", color = PureWhite)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la chaîne") },
                    singleLine = true,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("channel_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") },
                    maxLines = 3,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, desc, photoUri) },
                enabled = name.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                modifier = Modifier.testTag("confirm_create_channel")
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PublishLocalPackToChannelDialog(
    localPacks: List<PackWithStickers>,
    onPublish: (PackWithStickers, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val nonEmpty = remember(localPacks) { localPacks.filter { it.stickers.isNotEmpty() } }
    var selected by remember(nonEmpty) { mutableStateOf(nonEmpty.firstOrNull()) }
    var title by remember(selected) { mutableStateOf(selected?.pack?.name.orEmpty()) }
    var desc by remember { mutableStateOf("") }
    var collective by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Diffuser sur la chaîne", color = PureWhite) },
        text = {
            if (nonEmpty.isEmpty()) {
                Text("Aucun pack local avec stickers disponible.", color = CoolGrey)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        nonEmpty.forEach { p ->
                            FilterChip(
                                selected = selected?.pack?.id == p.pack.id,
                                onClick = { selected = p; title = p.pack.name },
                                label = { Text("${p.pack.name} (${p.stickers.size})") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CrimsonContainer, selectedLabelColor = PureWhite)
                            )
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Titre") }, singleLine = true, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Message de diffusion") }, maxLines = 2, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { collective = !collective }) {
                        Checkbox(checked = collective, onCheckedChange = { collective = it }, colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary))
                        Text("Marquer comme création collective d'équipe", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            if (selected != null) {
                Button(
                    onClick = { selected?.let { onPublish(it, title, desc, collective) } },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Diffuser") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) } }
    )
}

@Composable
private fun EditChannelPostDialog(
    post: ChannelPost,
    onSave: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(post.title) }
    var desc by remember { mutableStateOf(post.description.orEmpty()) }
    var collective by remember { mutableStateOf(post.collective) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Modifier la publication", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Titre") }, singleLine = true, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 3, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { collective = !collective }) {
                    Checkbox(checked = collective, onCheckedChange = { collective = it }, colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary))
                    Text("Création collective", color = PureWhite)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, desc, collective) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) } }
    )
}
