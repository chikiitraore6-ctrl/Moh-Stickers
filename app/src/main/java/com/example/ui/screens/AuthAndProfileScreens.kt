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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.MohAuthManager
import com.example.domain.model.CommunityCategory
import com.example.domain.model.CommunityPost
import com.example.domain.model.FollowerEdge
import com.example.domain.model.ModerationReport
import com.example.domain.model.PublicProfile
import com.example.domain.model.ReportStatus
import com.example.domain.model.UiState
import com.example.ui.CloudViewModel
import com.example.ui.components.Base64ImagePreview
import com.example.ui.components.MohAvatar
import com.example.ui.components.MohRoseEmblem
import com.example.ui.components.MohSectionHeader
import com.example.ui.components.MohStatusChip
import com.example.ui.components.MohVerifiedBadge
import com.example.ui.components.mohFieldColors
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

@Composable
fun MohAuthScreen(
    featureName: String,
    onAuthenticated: () -> Unit,
    onBackToLocalLibrary: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        MohAuthManager.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthenticated,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = ElevatedSurface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .border(1.dp, SubtleBorder, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MohRoseEmblem(size = 56.dp)
                Text(
                    text = "MOH STICKER MAKER",
                    style = MaterialTheme.typography.labelLarge,
                    color = CrimsonHighlight
                )
                Text(
                    text = "Rejoindre $featureName",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Connectez votre compte Google pour accéder à MOH Community, MOH Channels, Workspace et MOH Messenger. Votre adresse e-mail reste strictement privée et vos packs locaux restent indépendants.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoolGrey,
                    textAlign = TextAlign.Center
                )

                if (errorMsg != null) {
                    Surface(
                        color = CrimsonContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = CrimsonHighlight,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        isSigningIn = true
                        errorMsg = null
                        MohAuthManager.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isSigningIn = false
                                onAuthenticated()
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                errorMsg = msg
                            },
                            onAuthCancelled = { isSigningIn = false },
                            scope = scope
                        )
                    },
                    enabled = !isSigningIn,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = PureWhite, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Login, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Se connecter avec Google", fontWeight = FontWeight.SemiBold)
                    }
                }

                TextButton(
                    onClick = onBackToLocalLibrary,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("Continuer en mode local (Bibliothèque / Studio)", color = CoolGrey)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAndAdminScreen(
    cloudViewModel: CloudViewModel,
    onOpenCommunityPost: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val myProfileState by cloudViewModel.myProfile.collectAsStateWithLifecycle()
    val privateAccount by cloudViewModel.privateAccount.collectAsStateWithLifecycle()
    val myPosts by cloudViewModel.myPosts.collectAsStateWithLifecycle()
    val following by cloudViewModel.following.collectAsStateWithLifecycle()
    val savedPosts by cloudViewModel.savedPosts.collectAsStateWithLifecycle()
    val founderReports by cloudViewModel.founderReports.collectAsStateWithLifecycle()
    val allProfilesState by cloudViewModel.publicProfiles.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showVerifyRequestDialog by remember { mutableStateOf(false) }
    var showFollowersDialog by remember { mutableStateOf(false) }
    var showFollowingDialog by remember { mutableStateOf(false) }
    var followersList by remember { mutableStateOf<List<FollowerEdge>>(emptyList()) }
    var postToEdit by remember { mutableStateOf<CommunityPost?>(null) }
    var reportToResolve by remember { mutableStateOf<ModerationReport?>(null) }

    val profile = (myProfileState as? UiState.Success)?.data
    val allProfiles = (allProfilesState as? UiState.Success)?.data.orEmpty()

    val tabs = remember(cloudViewModel.isFounder) {
        buildList {
            add("Mon Profil")
            add("Mes Publications (${myPosts.size})")
            add("Favoris (${savedPosts.size})")
            if (cloudViewModel.isFounder) add("Admin MOH")
        }
    }

    LaunchedEffect(showFollowersDialog, profile?.userId) {
        if (showFollowersDialog && profile != null) {
            followersList = cloudViewModel.loadFollowers(profile.userId)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        TopAppBar(
            title = { Text("Profil & Compte MOH", color = PureWhite) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = PureWhite)
                }
            },
            actions = {
                if (profile != null) {
                    IconButton(
                        onClick = { showEditProfileDialog = true },
                        modifier = Modifier.testTag("edit_profile_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Modifier mon profil", tint = PureWhite)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ObsidianBlack)
        )

        TabRow(
            selectedTabIndex = selectedTab.coerceIn(0, tabs.lastIndex),
            containerColor = ObsidianBlack,
            contentColor = PureWhite,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab.coerceIn(0, tabs.lastIndex)]),
                    color = CrimsonHighlight
                )
            }
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selectedTab == idx) PureWhite else CoolGrey
                        )
                    }
                )
            }
        }

        if (myProfileState is UiState.Loading || profile == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = CrimsonHighlight)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        // Public Profile Header (No cover banner, no private mode)
                        item {
                            Surface(
                                color = ElevatedSurface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                            ) {
                                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        MohAvatar(profile.avatarBase64, profile.username, size = 68.dp)
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    profile.username,
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    color = PureWhite,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (profile.verified) {
                                                    Spacer(Modifier.width(6.dp))
                                                    MohVerifiedBadge(size = 20.dp)
                                                }
                                            }
                                            Text(
                                                profile.bio.orEmpty().ifBlank { "Aucune biographie pour le moment." },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = CoolGrey
                                            )
                                            if (profile.suspended) {
                                                MohStatusChip(label = "Compte suspendu", isPositive = false)
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        ProfileStatColumn(
                                            value = profile.followersCount.toString(),
                                            label = "Abonnés",
                                            onClick = { showFollowersDialog = true }
                                        )
                                        ProfileStatColumn(
                                            value = profile.followingCount.toString(),
                                            label = "Abonnements",
                                            onClick = { showFollowingDialog = true }
                                        )
                                        ProfileStatColumn(
                                            value = myPosts.count { it.published && !it.removedByAdmin }.toString(),
                                            label = "Packs publiés",
                                            onClick = { selectedTab = 1 }
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { showEditProfileDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Modifier profil", maxLines = 1)
                                        }
                                        if (!profile.verified) {
                                            Button(
                                                onClick = { showVerifyRequestDialog = true },
                                                enabled = !profile.verificationRequested,
                                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                                modifier = Modifier.weight(1f).testTag("request_verified_button")
                                            ) {
                                                Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    if (profile.verificationRequested) "Demande envoyée" else "MOH VERIFIED",
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Private Creator Stats
                        item {
                            val totalViews = myPosts.sumOf { it.viewsCount }
                            val totalDownloads = myPosts.sumOf { it.downloadsCount }
                            val totalLikes = myPosts.sumOf { it.likesCount }
                            val totalComments = myPosts.sumOf { it.commentsCount }
                            val totalShares = myPosts.sumOf { it.sharesCount }

                            Surface(
                                color = ElevatedSurface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, SubtleBorder, RoundedCornerShape(18.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.BarChart, contentDescription = null, tint = CrimsonHighlight)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Statistiques privées créateur", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        ProfileStatColumn(totalViews.toString(), "Vues", null)
                                        ProfileStatColumn(totalDownloads.toString(), "Imports", null)
                                        ProfileStatColumn(totalLikes.toString(), "J'aime", null)
                                        ProfileStatColumn(totalComments.toString(), "Comms", null)
                                        ProfileStatColumn(totalShares.toString(), "Partages", null)
                                    }
                                }
                            }
                        }

                        // Private Google Account Card (Strictly Isolated)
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
                                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = CoolGrey)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Compte Google privé (jamais public)", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                    }
                                    Text(
                                        text = privateAccount?.email?.ifBlank { "Compte Google connecté" } ?: "Chargement…",
                                        color = CoolGrey,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            MohAuthManager.signOut(credentialManager, scope) {
                                                onBack()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = CrimsonHighlight)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Se déconnecter du compte cloud", color = CrimsonHighlight)
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // Creator Published & Withdrawn Packs
                        item {
                            MohSectionHeader(
                                title = "Mes publications communautaires",
                                subtitle = "Retirer une publication ne supprime jamais votre pack local."
                            )
                        }
                        if (myPosts.isEmpty()) {
                            item {
                                Text(
                                    "Aucune publication pour le moment. Ouvrez un pack dans votre bibliothèque ou MOH Community pour le publier.",
                                    color = CoolGrey
                                )
                            }
                        } else {
                            items(myPosts, key = { it.id }) { post ->
                                Surface(
                                    color = ElevatedSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, SubtleBorder, RoundedCornerShape(16.dp))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Base64ImagePreview(
                                                base64 = post.coverBase64,
                                                contentDescription = post.title,
                                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(post.title, color = PureWhite, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "${post.category} • ${post.viewsCount} vues • ${post.downloadsCount} imports",
                                                    color = CoolGrey,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            MohStatusChip(
                                                label = when {
                                                    post.removedByAdmin -> "Modéré"
                                                    post.published -> "Public"
                                                    else -> "Retiré"
                                                },
                                                isPositive = post.published && !post.removedByAdmin
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = { onOpenCommunityPost(post.id) }) {
                                                Text("Voir", color = PureWhite)
                                            }
                                            TextButton(onClick = { postToEdit = post }) {
                                                Text("Modifier", color = CrimsonHighlight)
                                            }
                                            if (post.published && !post.removedByAdmin) {
                                                TextButton(onClick = { cloudViewModel.withdrawCommunityPost(post.id) }) {
                                                    Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp), tint = CoolGrey)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Retirer", color = CoolGrey)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Personal Saved Collections & Favorites
                        item {
                            MohSectionHeader(
                                title = "Collections & Favoris personnels",
                                subtitle = "Packs enregistrés depuis la communauté"
                            )
                        }
                        if (savedPosts.isEmpty()) {
                            item {
                                Text("Aucun pack enregistré dans vos favoris.", color = CoolGrey)
                            }
                        } else {
                            val grouped = savedPosts.groupBy { it.collectionName }
                            grouped.forEach { (colName, itemsInCol) ->
                                item(key = "col_hdr_$colName") {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                        Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("$colName (${itemsInCol.size})", color = PureWhite, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                                items(itemsInCol, key = { it.id }) { saved ->
                                    Surface(
                                        color = ElevatedSurface,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                                            .clickable { onOpenCommunityPost(saved.postId) }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                                            Base64ImagePreview(
                                                base64 = saved.coverBase64,
                                                contentDescription = saved.title,
                                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(saved.title, color = PureWhite, fontWeight = FontWeight.SemiBold)
                                                Text("Par ${saved.authorUsername}", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                                            }
                                            IconButton(onClick = { cloudViewModel.removeSavedPost(saved.postId) }) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Retirer", tint = MutedGrey)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> if (cloudViewModel.isFounder) {
                        // Single Founder Admin Dashboard — MOH HOUTAROU
                        item {
                            Surface(
                                color = CrimsonContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                                    Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = CrimsonHighlight, modifier = Modifier.size(28.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text("Console Fondateur Unique — MOH HOUTAROU", color = PureWhite, fontWeight = FontWeight.Bold)
                                        Text(
                                            "Modération post-publication, validation MOH VERIFIED et gestion des comptes.",
                                            color = CoolGrey,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            val pendingRequests = allProfiles.filter { it.verificationRequested && !it.verified }
                            MohSectionHeader(
                                title = "Demandes MOH VERIFIED (${pendingRequests.size})",
                                subtitle = "Attribution ou retrait du badge officiel"
                            )
                        }
                        val verificationCandidates = allProfiles.filter { it.verificationRequested || it.verified }
                        items(verificationCandidates, key = { "adm_ver_${it.userId}" }) { p ->
                            Surface(
                                color = ElevatedSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                                    MohAvatar(p.avatarBase64, p.username, size = 40.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(p.username, color = PureWhite, fontWeight = FontWeight.SemiBold)
                                            if (p.verified) {
                                                Spacer(Modifier.width(4.dp))
                                                MohVerifiedBadge(size = 15.dp)
                                            }
                                        }
                                        if (!p.verificationNote.isNullOrBlank()) {
                                            Text(p.verificationNote, color = CoolGrey, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Button(
                                        onClick = { cloudViewModel.founderSetVerified(p.userId, !p.verified) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (p.verified) CardSurfaceHigh else CrimsonPrimary
                                        )
                                    ) {
                                        Text(if (p.verified) "Retirer" else "Vérifier")
                                    }
                                }
                            }
                        }

                        item {
                            MohSectionHeader(
                                title = "Signalements reçus (${founderReports.size})",
                                subtitle = "Traitement complet des signalements communautaires et privés"
                            )
                        }
                        if (founderReports.isEmpty()) {
                            item { Text("Aucun signalement en attente.", color = CoolGrey) }
                        } else {
                            items(founderReports, key = { it.id }) { rep ->
                                Surface(
                                    color = ElevatedSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, SubtleBorder, RoundedCornerShape(14.dp))
                                        .clickable { reportToResolve = rep }
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("${rep.targetEnum().labelFr} • ${rep.reasonEnum().labelFr}", color = PureWhite, fontWeight = FontWeight.Bold)
                                            MohStatusChip(
                                                label = rep.statusEnum().labelFr,
                                                isPositive = rep.statusEnum() == ReportStatus.RESOLVED || rep.statusEnum() == ReportStatus.DISMISSED
                                            )
                                        }
                                        Text("Signalé par ${rep.reporterUsername}", color = CoolGrey, style = MaterialTheme.typography.labelSmall)
                                        if (!rep.targetSnippet.isNullOrBlank()) {
                                            Text("« ${rep.targetSnippet} »", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                                        }
                                        if (!rep.details.isNullOrBlank()) {
                                            Text(rep.details, color = CoolGrey, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text("Appuyez pour traiter le signalement", color = CrimsonHighlight, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        item {
                            MohSectionHeader(title = "Créateurs inscrits (${allProfiles.size})")
                        }
                        items(allProfiles, key = { "adm_u_${it.userId}" }) { p ->
                            if (p.userId != cloudViewModel.userId) {
                                Surface(
                                    color = ElevatedSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                                        MohAvatar(p.avatarBase64, p.username, size = 36.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.username, color = PureWhite, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                if (p.suspended) "Suspendu" else "Actif • ${p.postsCount} pubs",
                                                color = if (p.suspended) CrimsonHighlight else CoolGrey,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        TextButton(onClick = { cloudViewModel.founderSetSuspended(p.userId, !p.suspended) }) {
                                            Text(if (p.suspended) "Réactiver" else "Suspendre", color = CrimsonHighlight)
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

    if (showEditProfileDialog && profile != null) {
        EditProfileDialog(
            current = profile,
            onSave = { name, bio, avatarUri ->
                showEditProfileDialog = false
                cloudViewModel.updateProfile(name, bio, avatarUri)
            },
            onDismiss = { showEditProfileDialog = false }
        )
    }

    if (showVerifyRequestDialog) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showVerifyRequestDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Demander le badge MOH VERIFIED", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Expliquez brièvement votre activité créative sur MOH STICKER MAKER. Le fondateur MOH HOUTAROU examinera votre demande.",
                        color = CoolGrey
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Présentation / motif") },
                        maxLines = 3,
                        colors = mohFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showVerifyRequestDialog = false
                        cloudViewModel.requestVerification(note)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) { Text("Envoyer la demande") }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyRequestDialog = false }) { Text("Annuler", color = CoolGrey) }
            }
        )
    }

    if (showFollowersDialog) {
        AlertDialog(
            onDismissRequest = { showFollowersDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Abonnés (${followersList.size})", color = PureWhite) },
            text = {
                if (followersList.isEmpty()) {
                    Text("Aucun abonné pour le moment.", color = CoolGrey)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(260.dp)) {
                        items(followersList, key = { it.followerUid }) { f ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MohAvatar(f.followerAvatarBase64, f.followerUsername, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(f.followerUsername, color = PureWhite)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFollowersDialog = false }) { Text("Fermer", color = PureWhite) }
            }
        )
    }

    if (showFollowingDialog) {
        AlertDialog(
            onDismissRequest = { showFollowingDialog = false },
            containerColor = ElevatedSurface,
            title = { Text("Abonnements (${following.size})", color = PureWhite) },
            text = {
                if (following.isEmpty()) {
                    Text("Vous ne suivez encore aucun créateur.", color = CoolGrey)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(260.dp)) {
                        items(following, key = { it.targetUserId }) { f ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MohAvatar(f.targetAvatarBase64, f.targetUsername, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(f.targetUsername, color = PureWhite)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFollowingDialog = false }) { Text("Fermer", color = PureWhite) }
            }
        )
    }

    postToEdit?.let { editing ->
        EditCommunityPostDialog(
            post = editing,
            onSave = { title, desc, cat, tags, published ->
                postToEdit = null
                cloudViewModel.updateCommunityPost(editing.id, title, desc, cat, tags, published)
            },
            onDismiss = { postToEdit = null }
        )
    }

    reportToResolve?.let { rep ->
        FounderResolveReportDialog(
            report = rep,
            onResolve = { status, note, removeContent, suspendUser ->
                reportToResolve = null
                cloudViewModel.founderResolveReport(rep, status, note, removeContent, suspendUser)
            },
            onDismiss = { reportToResolve = null }
        )
    }
}

@Composable
private fun ProfileStatColumn(value: String, label: String, onClick: (() -> Unit)?) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(8.dp) else Modifier.padding(4.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = PureWhite, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = CoolGrey)
    }
}

@Composable
private fun EditProfileDialog(
    current: PublicProfile,
    onSave: (username: String, bio: String, avatarUri: Uri?) -> Unit,
    onDismiss: () -> Unit
) {
    var username by remember { mutableStateOf(current.username) }
    var bio by remember { mutableStateOf(current.bio.orEmpty()) }
    var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pickedAvatarUri = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Modifier le profil public", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (pickedAvatarUri != null) "Nouvelle photo sélectionnée" else "Changer la photo de profil", color = PureWhite)
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Pseudo unique (3-30 car.)") },
                    singleLine = true,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("edit_username_input")
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Biographie") },
                    maxLines = 4,
                    colors = mohFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(username, bio, pickedAvatarUri) },
                enabled = username.trim().length >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) }
        }
    )
}

@Composable
private fun EditCommunityPostDialog(
    post: CommunityPost,
    onSave: (title: String, desc: String, category: String, tagsCsv: String, published: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(post.title) }
    var desc by remember { mutableStateOf(post.description.orEmpty()) }
    var category by remember { mutableStateOf(post.category) }
    var tagsCsv by remember { mutableStateOf(post.hashtags.joinToString(", ")) }
    var published by remember { mutableStateOf(post.published) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Modifier la publication", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Titre") }, singleLine = true, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, maxLines = 3, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tagsCsv, onValueChange = { tagsCsv = it }, label = { Text("Hashtags") }, singleLine = true, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { published = !published }) {
                    Checkbox(checked = published, onCheckedChange = { published = it }, colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary))
                    Text("Visible dans la communauté publique", color = PureWhite)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, desc, category, tagsCsv, published) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler", color = CoolGrey) }
        }
    )
}

@Composable
private fun FounderResolveReportDialog(
    report: ModerationReport,
    onResolve: (ReportStatus, String, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember { mutableStateOf(report.adminActionNote.orEmpty()) }
    var removeContent by remember { mutableStateOf(false) }
    var suspendUser by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ElevatedSurface,
        title = { Text("Modération MOH HOUTAROU", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${report.targetEnum().labelFr} — ${report.reasonEnum().labelFr}", color = CrimsonHighlight, fontWeight = FontWeight.Bold)
                if (!report.targetSnippet.isNullOrBlank()) {
                    Text("Contenu : « ${report.targetSnippet} »", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note administrative") }, maxLines = 2, colors = mohFieldColors(), modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { removeContent = !removeContent }) {
                    Checkbox(checked = removeContent, onCheckedChange = { removeContent = it }, colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary))
                    Text("Retirer la publication / le commentaire signalé", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { suspendUser = !suspendUser }) {
                    Checkbox(checked = suspendUser, onCheckedChange = { suspendUser = it }, colors = CheckboxDefaults.colors(checkedColor = CrimsonPrimary))
                    Text("Suspendre le compte visé", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onResolve(ReportStatus.RESOLVED, note, removeContent, suspendUser) },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) { Text("Résoudre") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onResolve(ReportStatus.DISMISSED, note, false, false) }) {
                    Text("Rejeter", color = CoolGrey)
                }
                TextButton(onClick = onDismiss) { Text("Annuler", color = MutedGrey) }
            }
        }
    )
}
