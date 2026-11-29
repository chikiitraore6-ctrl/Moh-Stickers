package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.db.PackWithStickers
import com.example.domain.model.CommunityCategory
import com.example.domain.model.CommunityPost
import com.example.domain.model.PostComment
import com.example.domain.model.PostStickerItem
import com.example.domain.model.PublicProfile
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportTargetType
import com.example.domain.model.UiState
import com.example.engine.AppMediaCodec
import com.example.ui.CloudViewModel
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.CheckerboardBackground
import com.example.ui.components.MohAvatar
import com.example.ui.components.MohSectionHeader
import com.example.ui.components.MohStatusChip
import com.example.ui.components.MohVerifiedBadge
import com.example.ui.components.PublishPackToCommunityDialog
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

private data class PendingCommunityReport(
    val targetType: ReportTargetType,
    val targetId: String,
    val ownerUid: String,
    val secondaryId: String? = null,
    val label: String,
    val snippet: String? = null
)

@Composable
fun CommunityScreen(
    cloudViewModel: CloudViewModel,
    localPacks: List<PackWithStickers>,
    initialPostId: String? = null,
    initialCreatorUid: String? = null,
    onConsumeInitialRoute: () -> Unit = {},
    onOpenImportedLocalPack: (String) -> Unit,
    onOpenDmChat: (String) -> Unit
) {
    val postsState by cloudViewModel.publishedPosts.collectAsStateWithLifecycle()
    val profilesState by cloudViewModel.publicProfiles.collectAsStateWithLifecycle()
    val following by cloudViewModel.following.collectAsStateWithLifecycle()
    val savedPosts by cloudViewModel.savedPosts.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CommunityCategory.ALL) }
    var feedMode by remember { mutableIntStateOf(0) } // 0=Tendances, 1=Nouveautés, 2=Abonnements, 3=Créateurs
    var openedPostId by remember { mutableStateOf<String?>(initialPostId) }
    var openedCreatorUid by remember { mutableStateOf<String?>(initialCreatorUid) }
    var showPublishDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialPostId, initialCreatorUid) {
        if (initialPostId != null) {
            openedPostId = initialPostId
            onConsumeInitialRoute()
        } else if (initialCreatorUid != null) {
            openedCreatorUid = initialCreatorUid
            onConsumeInitialRoute()
        }
    }

    LaunchedEffect(openedPostId) {
        cloudViewModel.setSelectedPostId(openedPostId)
    }

    val allPosts = (postsState as? UiState.Success)?.data.orEmpty()
    val allProfiles = (profilesState as? UiState.Success)?.data.orEmpty()
    val followingSet = remember(following) { following.map { it.targetUserId }.toSet() }
    val savedIds = remember(savedPosts) { savedPosts.map { it.postId }.toSet() }

    val openedPost = remember(allPosts, openedPostId) {
        openedPostId?.let { id -> allPosts.firstOrNull { it.id == id } }
    }
    val openedCreator = remember(allProfiles, openedCreatorUid) {
        openedCreatorUid?.let { uid -> allProfiles.firstOrNull { it.userId == uid } }
    }

    if (openedPost != null) {
        CommunityPostDetailScreen(
            cloudViewModel = cloudViewModel,
            post = openedPost,
            isSaved = openedPost.id in savedIds,
            allProfiles = allProfiles,
            onBack = { openedPostId = null },
            onOpenCreator = { creatorUid ->
                openedPostId = null
                openedCreatorUid = creatorUid
            },
            onOpenImportedLocalPack = onOpenImportedLocalPack,
            onOpenDmChat = onOpenDmChat
        )
        return
    }

    if (openedCreator != null) {
        PublicCreatorProfileScreen(
            cloudViewModel = cloudViewModel,
            creator = openedCreator,
            creatorPosts = allPosts.filter { it.authorUid == openedCreator.userId },
            isFollowing = openedCreator.userId in followingSet,
            onBack = { openedCreatorUid = null },
            onOpenPost = { pid ->
                openedCreatorUid = null
                openedPostId = pid
            },
            onOpenDmChat = onOpenDmChat
        )
        return
    }

    val filteredPosts = remember(allPosts, searchQuery, selectedCategory, feedMode, followingSet) {
        val q = searchQuery.trim().removePrefix("#").lowercase()
        val base = allPosts.filter { post ->
            val catOk = selectedCategory == CommunityCategory.ALL || post.category == selectedCategory.labelFr
            val modeOk = feedMode != 2 || post.authorUid in followingSet
            val queryOk = q.isBlank() ||
                post.title.contains(q, ignoreCase = true) ||
                post.authorUsername.contains(q, ignoreCase = true) ||
                (post.description ?: "").contains(q, ignoreCase = true) ||
                post.hashtags.any { it.contains(q, ignoreCase = true) }
            catOk && modeOk && queryOk
        }
        when (feedMode) {
            0 -> base.sortedByDescending { it.likesCount * 2L + it.downloadsCount * 3L + it.viewsCount }
            else -> base.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    val filteredCreators = remember(allProfiles, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allProfiles.filter { !it.suspended && (q.isBlank() || it.username.contains(q, ignoreCase = true) || (it.bio ?: "").contains(q, ignoreCase = true)) }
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
                        Text("MOH Community", style = MaterialTheme.typography.headlineMedium, color = PureWhite, fontWeight = FontWeight.Bold)
                        Text("Découvrez et partagez les créations publiques", style = MaterialTheme.typography.bodySmall, color = CoolGrey)
                    }
                    Button(
                        onClick = { showPublishDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("open_publish_community")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Publier")
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Rechercher packs, #hashtags ou créateurs…", color = MutedGrey) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = CoolGrey) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Effacer", tint = CoolGrey)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("community_search_input")
                )
            }

            // Feed mode chips
            item {
                val modes = listOf("Tendances", "Nouveautés", "Abonnements", "Créateurs")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(modes.size) { idx ->
                        FilterChip(
                            selected = feedMode == idx,
                            onClick = { feedMode = idx },
                            label = { Text(modes[idx]) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CrimsonPrimary,
                                selectedLabelColor = PureWhite
                            )
                        )
                    }
                }
            }

            if (feedMode != 3) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CommunityCategory.entries) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.labelFr) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonContainer,
                                    selectedLabelColor = PureWhite
                                )
                            )
                        }
                    }
                }
            }

            if (postsState is UiState.Loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CrimsonHighlight)
                    }
                }
            } else if (postsState is UiState.Error) {
                item {
                    Text((postsState as UiState.Error).message, color = CrimsonHighlight)
                }
            } else if (feedMode == 3) {
                // Creators Directory
                if (filteredCreators.isEmpty()) {
                    item { Text("Aucun créateur trouvé.", color = CoolGrey) }
                } else {
                    items(filteredCreators, key = { it.userId }) { prof ->
                        CreatorDirectoryCard(
                            profile = prof,
                            isMe = prof.userId == cloudViewModel.userId,
                            isFollowing = prof.userId in followingSet,
                            onOpenProfile = { openedCreatorUid = prof.userId },
                            onToggleFollow = { cloudViewModel.toggleFollow(prof, prof.userId in followingSet) }
                        )
                    }
                }
            } else if (filteredPosts.isEmpty()) {
                item {
                    Surface(
                        color = ElevatedSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Aucune publication affichée", color = PureWhite, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (feedMode == 2) "Abonnez-vous à des créateurs pour suivre leurs nouveaux packs ici."
                                else "Soyez le premier à publier un pack depuis votre bibliothèque locale !",
                                color = CoolGrey,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                items(filteredPosts, key = { it.id }) { post ->
                    CommunityPostCard(
                        post = post,
                        isSaved = post.id in savedIds,
                        onOpenPost = { openedPostId = post.id },
                        onOpenCreator = { openedCreatorUid = post.authorUid }
                    )
                }
            }
        }
    }

    if (showPublishDialog) {
        PublishPackToCommunityDialog(
            packs = localPacks,
            onConfirmPublish = { pack, title, desc, cat, tagsCsv ->
                showPublishDialog = false
                cloudViewModel.publishLocalPackToCommunity(pack, title, desc, cat, tagsCsv)
            },
            onDismiss = { showPublishDialog = false }
        )
    }
}

@Composable
private fun CreatorDirectoryCard(
    profile: PublicProfile,
    isMe: Boolean,
    isFollowing: Boolean,
    onOpenProfile: () -> Unit,
    onToggleFollow: () -> Unit
) {
    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenProfile)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            MohAvatar(profile.avatarBase64, profile.username, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(profile.username, color = PureWhite, fontWeight = FontWeight.Bold)
                    if (profile.verified) {
                        Spacer(Modifier.width(5.dp))
                        MohVerifiedBadge(size = 15.dp)
                    }
                }
                Text(
                    "${profile.followersCount} abonnés • ${profile.packsCount} packs",
                    color = CoolGrey,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            if (!isMe) {
                Button(
                    onClick = onToggleFollow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFollowing) CardSurfaceHigh else CrimsonPrimary
                    )
                ) {
                    Text(if (isFollowing) "Abonné" else "Suivre")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    isSaved: Boolean,
    onOpenPost: () -> Unit,
    onOpenCreator: () -> Unit
) {
    Surface(
        color = ElevatedSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onOpenPost)
            .testTag("community_post_${post.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).clickable(onClick = onOpenCreator)
                ) {
                    MohAvatar(post.authorAvatarBase64, post.authorUsername, size = 38.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(post.authorUsername, color = PureWhite, fontWeight = FontWeight.SemiBold)
                            if (post.authorVerified) {
                                Spacer(Modifier.width(4.dp))
                                MohVerifiedBadge(size = 14.dp)
                            }
                        }
                        Text("${post.category} • ${post.stickerCount} stickers", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (isSaved) {
                    Icon(Icons.Outlined.BookmarkAdded, contentDescription = "Enregistré", tint = CrimsonHighlight)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Base64ImagePreview(
                    base64 = post.coverBase64,
                    contentDescription = post.title,
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp))
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(post.title, style = MaterialTheme.typography.titleMedium, color = PureWhite, fontWeight = FontWeight.Bold)
                    if (!post.description.isNullOrBlank()) {
                        Text(post.description, color = CoolGrey, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (!post.stickerTypeSummary.isNullOrBlank()) {
                        MohStatusChip(label = post.stickerTypeSummary, isPositive = true)
                    }
                }
            }

            if (post.hashtags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    post.hashtags.take(5).forEach { tag ->
                        Text("#$tag", color = CrimsonHighlight, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${post.likesCount} j'aime • ${post.commentsCount} comms • ${post.downloadsCount} imports", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                Text("Ouvrir", color = CrimsonHighlight, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CommunityPostDetailScreen(
    cloudViewModel: CloudViewModel,
    post: CommunityPost,
    isSaved: Boolean,
    allProfiles: List<PublicProfile>,
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit,
    onOpenImportedLocalPack: (String) -> Unit,
    onOpenDmChat: (String) -> Unit
) {
    BackHandler { onBack() }

    val likes by cloudViewModel.selectedPostLikes.collectAsStateWithLifecycle()
    val comments by cloudViewModel.selectedPostComments.collectAsStateWithLifecycle()
    val isBusy by cloudViewModel.isBusy.collectAsStateWithLifecycle()

    var stickers by remember(post.id) { mutableStateOf<List<PostStickerItem>>(emptyList()) }
    var commentDraft by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<PostComment?>(null) }
    var pendingReport by remember { mutableStateOf<PendingCommunityReport?>(null) }
    var showSaveCollectionDialog by remember { mutableStateOf(false) }
    var showDmShareDialog by remember { mutableStateOf(false) }

    val hasLiked = remember(likes, cloudViewModel.userId) { likes.any { it.userId == cloudViewModel.userId } }

    LaunchedEffect(post.id) {
        stickers = cloudViewModel.fetchPostStickers(post.id)
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TopAppBar(
            title = { Text(post.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = PureWhite) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                IconButton(onClick = {
                    pendingReport = PendingCommunityReport(
                        targetType = ReportTargetType.POST,
                        targetId = post.id,
                        ownerUid = post.authorUid,
                        label = post.title,
                        snippet = post.description ?: post.title
                    )
                }) {
                    Icon(Icons.Outlined.Flag, contentDescription = "Signaler la publication", tint = CoolGrey)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 680.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = ElevatedSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { onOpenCreator(post.authorUid) }
                        ) {
                            MohAvatar(post.authorAvatarBase64, post.authorUsername, size = 44.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(post.authorUsername, color = PureWhite, fontWeight = FontWeight.Bold)
                                    if (post.authorVerified) {
                                        Spacer(Modifier.width(4.dp))
                                        MohVerifiedBadge(size = 16.dp)
                                    }
                                }
                                Text("${post.category} • ${post.viewsCount} vues • ${post.downloadsCount} imports", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                            }
                            Text("Voir profil", color = CrimsonHighlight, style = MaterialTheme.typography.labelMedium)
                        }

                        if (!post.description.isNullOrBlank()) {
                            Text(post.description, color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                        }

                        if (post.hashtags.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                post.hashtags.forEach { Text("#$it", color = CrimsonHighlight, style = MaterialTheme.typography.labelMedium) }
                            }
                        }

                        // Action Buttons
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    cloudViewModel.importCommunityPostLocally(post) { newPackId ->
                                        onOpenImportedLocalPack(newPackId)
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("import_community_pack")
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Importer pack")
                            }
                            OutlinedButton(
                                onClick = { cloudViewModel.toggleLikePost(post, hasLiked) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(
                                    if (hasLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "J'aime",
                                    tint = if (hasLiked) CrimsonHighlight else PureWhite
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("${likes.size}", color = PureWhite)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (isSaved) cloudViewModel.removeSavedPost(post.id) else showSaveCollectionDialog = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSaved) "Favori" else "Collection", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showDmShareDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Envoyer DM", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { cloudViewModel.shareCommunityPostExternally(post) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Partager", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Sticker previews
            item {
                MohSectionHeader(title = "Stickers inclus (${stickers.size}/${post.stickerCount})")
            }
            if (stickers.isEmpty()) {
                item { Text("Chargement des stickers…", color = CoolGrey) }
            } else {
                item {
                    val rows = stickers.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rows.forEach { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { st ->
                                    val bmp = remember(st.id) { AppMediaCodec.decodeBase64ToBitmap(st.stickerBase64) }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                                    ) {
                                        CheckerboardBackground(Modifier.fillMaxSize())
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Sticker",
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier.fillMaxSize().padding(6.dp)
                                            )
                                        }
                                    }
                                }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            // Comments & Replies
            item {
                MohSectionHeader(title = "Commentaires (${comments.size})")
            }
            val topLevel = comments.filter { it.parentCommentId.isNullOrBlank() }
            val repliesMap = comments.filter { !it.parentCommentId.isNullOrBlank() }.groupBy { it.parentCommentId!! }

            if (topLevel.isEmpty()) {
                item { Text("Aucun commentaire pour l'instant. Lancez la discussion !", color = CoolGrey) }
            } else {
                topLevel.forEach { parent ->
                    item(key = parent.id) {
                        CommentItemCard(
                            comment = parent,
                            isReply = false,
                            onReply = { replyTarget = parent },
                            onReport = {
                                pendingReport = PendingCommunityReport(
                                    targetType = ReportTargetType.COMMENT,
                                    targetId = parent.id,
                                    ownerUid = parent.authorUid,
                                    secondaryId = post.id,
                                    label = "Commentaire de ${parent.authorUsername}",
                                    snippet = parent.text
                                )
                            },
                            onOpenAuthor = { onOpenCreator(parent.authorUid) }
                        )
                    }
                    val childReplies = repliesMap[parent.id].orEmpty()
                    items(childReplies, key = { it.id }) { rep ->
                        CommentItemCard(
                            comment = rep,
                            isReply = true,
                            onReply = { replyTarget = parent },
                            onReport = {
                                pendingReport = PendingCommunityReport(
                                    targetType = ReportTargetType.COMMENT,
                                    targetId = rep.id,
                                    ownerUid = rep.authorUid,
                                    secondaryId = post.id,
                                    label = "Réponse de ${rep.authorUsername}",
                                    snippet = rep.text
                                )
                            },
                            onOpenAuthor = { onOpenCreator(rep.authorUid) }
                        )
                    }
                }
            }
        }

        // Comment Composer
        Surface(color = ElevatedSurface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (replyTarget != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                    ) {
                        Text("Réponse à ${replyTarget?.authorUsername}", color = CrimsonHighlight, style = MaterialTheme.typography.labelSmall)
                        IconButton(onClick = { replyTarget = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Annuler réponse", tint = CoolGrey, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        placeholder = { Text("Écrire un commentaire…", color = MutedGrey) },
                        singleLine = true,
                        colors = mohFieldColors(),
                        modifier = Modifier.weight(1f).testTag("comment_input")
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (commentDraft.isNotBlank()) {
                                cloudViewModel.addComment(post, commentDraft, replyTarget)
                                commentDraft = ""
                                replyTarget = null
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("send_comment_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Publier commentaire", tint = CrimsonHighlight)
                    }
                }
            }
        }
    }

    if (showSaveCollectionDialog) {
        var colName by remember { mutableStateOf("Favoris") }
        AlertDialog(
            onDismissRequest = { showSaveCollectionDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Enregistrer dans une collection", color = PureWhite) },
            text = {
                OutlinedTextField(
                    value = colName,
                    onValueChange = { colName = it },
                    label = { Text("Nom de la collection") },
                    singleLine = true,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveCollectionDialog = false
                        cloudViewModel.savePostToCollection(post, colName)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Enregistrer") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveCollectionDialog = false }) { Text("Annuler", color = CoolGrey) }
            }
        )
    }

    if (showDmShareDialog) {
        SelectCreatorForDmDialog(
            title = "Envoyer cette publication en privé",
            profiles = allProfiles,
            myUid = cloudViewModel.userId,
            onSelect = { peer ->
                showDmShareDialog = false
                cloudViewModel.openOrStartDmWith(peer) { chatId ->
                    val tempChat = com.example.domain.model.DmChat(
                        id = chatId,
                        participantUids = listOf(cloudViewModel.userId, peer.userId).sorted()
                    )
                    cloudViewModel.shareCommunityPostToDm(tempChat, post)
                    onOpenDmChat(chatId)
                }
            },
            onDismiss = { showDmShareDialog = false }
        )
    }

    pendingReport?.let { rep ->
        ReportContentDialog(
            targetType = rep.targetType,
            targetLabel = rep.label,
            onSubmit = { reason, details ->
                pendingReport = null
                cloudViewModel.submitReport(rep.targetType, rep.targetId, rep.ownerUid, reason, details, rep.secondaryId, rep.snippet)
            },
            onDismiss = { pendingReport = null }
        )
    }
}

@Composable
private fun CommentItemCard(
    comment: PostComment,
    isReply: Boolean,
    onReply: () -> Unit,
    onReport: () -> Unit,
    onOpenAuthor: () -> Unit
) {
    Surface(
        color = if (isReply) CardSurfaceHigh else ElevatedSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 28.dp else 0.dp)
            .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).clickable(onClick = onOpenAuthor)) {
                    MohAvatar(comment.authorAvatarBase64, comment.authorUsername, size = 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(comment.authorUsername, color = PureWhite, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    if (comment.authorVerified) {
                        Spacer(Modifier.width(4.dp))
                        MohVerifiedBadge(size = 13.dp)
                    }
                }
                IconButton(onClick = onReply, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = "Répondre", tint = CoolGrey, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onReport, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.Flag, contentDescription = "Signaler", tint = MutedGrey, modifier = Modifier.size(16.dp))
                }
            }
            if (!comment.replyToUsername.isNullOrBlank()) {
                Text("En réponse à @${comment.replyToUsername}", color = CrimsonHighlight, style = MaterialTheme.typography.labelSmall)
            }
            Text(comment.text, color = PureWhite, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PublicCreatorProfileScreen(
    cloudViewModel: CloudViewModel,
    creator: PublicProfile,
    creatorPosts: List<CommunityPost>,
    isFollowing: Boolean,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenDmChat: (String) -> Unit
) {
    BackHandler { onBack() }
    var showReportDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TopAppBar(
            title = { Text(creator.username, color = PureWhite) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                if (creator.userId != cloudViewModel.userId) {
                    IconButton(onClick = { showReportDialog = true }) {
                        Icon(Icons.Outlined.Flag, contentDescription = "Signaler ce profil", tint = CoolGrey)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 680.dp).align(Alignment.CenterHorizontally),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = ElevatedSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MohAvatar(creator.avatarBase64, creator.username, size = 64.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(creator.username, style = MaterialTheme.typography.headlineSmall, color = PureWhite, fontWeight = FontWeight.Bold)
                                    if (creator.verified) {
                                        Spacer(Modifier.width(6.dp))
                                        MohVerifiedBadge(size = 18.dp)
                                    }
                                }
                                Text(
                                    creator.bio.orEmpty().ifBlank { "Créateur sur MOH STICKER MAKER" },
                                    color = CoolGrey,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        Text(
                            "${creator.followersCount} abonnés • ${creator.followingCount} abonnements • ${creatorPosts.size} packs publiés",
                            color = PureWhite,
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (creator.userId != cloudViewModel.userId) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { cloudViewModel.toggleFollow(creator, isFollowing) },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (isFollowing) CardSurfaceHigh else CrimsonPrimary),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text(if (isFollowing) "Abonné" else "S'abonner")
                                }
                                OutlinedButton(
                                    onClick = {
                                        cloudViewModel.openOrStartDmWith(creator) { chatId ->
                                            onOpenDmChat(chatId)
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Message privé")
                                }
                            }
                        }
                    }
                }
            }

            item {
                MohSectionHeader(title = "Packs publiés (${creatorPosts.size})")
            }
            if (creatorPosts.isEmpty()) {
                item { Text("Aucun pack publié actuellement.", color = CoolGrey) }
            } else {
                items(creatorPosts, key = { it.id }) { p ->
                    CommunityPostCard(post = p, isSaved = false, onOpenPost = { onOpenPost(p.id) }, onOpenCreator = {})
                }
            }
        }
    }

    if (showReportDialog) {
        ReportContentDialog(
            targetType = ReportTargetType.PROFILE,
            targetLabel = creator.username,
            onSubmit = { reason, details ->
                showReportDialog = false
                cloudViewModel.submitReport(ReportTargetType.PROFILE, creator.userId, creator.userId, reason, details, snippet = creator.bio)
            },
            onDismiss = { showReportDialog = false }
        )
    }
}
