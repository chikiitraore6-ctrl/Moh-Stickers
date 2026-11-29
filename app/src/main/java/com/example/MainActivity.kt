package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.db.PackWithStickers
import com.example.data.remote.MohAuthManager
import com.example.ui.CloudNavTarget
import com.example.ui.CloudViewModel
import com.example.ui.MohViewModel
import com.example.ui.components.AutoRecoveryDialog
import com.example.ui.components.MohRoseEmblem
import com.example.ui.components.PublishPackToCommunityDialog
import com.example.ui.components.ZipImportPreviewDialog
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.CommunityScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MessengerScreen
import com.example.ui.screens.MohAuthScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PackDetailScreen
import com.example.ui.screens.ProfileAndAdminScreen
import com.example.ui.screens.SmartSuiteScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CoolGrey
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonHighlight
import com.example.ui.theme.ElevatedSurface
import com.example.ui.theme.MohStickerTheme
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureWhite
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

const val ROUTE_LIBRARY = "library"
const val ROUTE_STUDIO = "studio"
const val ROUTE_TOOLS = "tools"
const val ROUTE_COMMUNITY = "community"
const val ROUTE_CHANNELS = "channels"
const val ROUTE_MESSENGER = "messenger"
const val ROUTE_NOTIFICATIONS = "notifications"
const val ROUTE_PROFILE = "profile"
const val ROUTE_PACK_DETAIL = "pack_detail/{packId}"

private data class MohNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private val viewModel: MohViewModel by viewModels {
        val app = application as MohApplication
        MohViewModel.Factory(this, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.handleIncomingIntent(intent)
        setContent {
            MohStickerTheme {
                MohStickerMakerRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handleIncomingIntent(intent)
    }
}

@Composable
fun MohStickerMakerRoot(viewModel: MohViewModel) {
    val currentUser by remember { MohAuthManager.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (currentUser != null) {
        key(currentUser!!.uid) {
            val context = LocalContext.current
            val cloudViewModel: CloudViewModel = viewModel(
                key = "cloud_${currentUser!!.uid}",
                factory = CloudViewModel.Factory(context, viewModel.container, currentUser!!)
            )
            MohMainScaffold(
                viewModel = viewModel,
                currentUser = currentUser,
                cloudViewModel = cloudViewModel
            )
        }
    } else {
        MohMainScaffold(
            viewModel = viewModel,
            currentUser = null,
            cloudViewModel = null
        )
    }
}

@Composable
private fun MohMainScaffold(
    viewModel: MohViewModel,
    currentUser: FirebaseUser?,
    cloudViewModel: CloudViewModel?
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val activePacks by viewModel.activePacks.collectAsStateWithLifecycle()
    val trashPacks by viewModel.trashPacks.collectAsStateWithLifecycle()
    val pendingRecoveryDraft by viewModel.pendingRecoveryDraft.collectAsStateWithLifecycle()
    val resumeDraftRequest by viewModel.resumeDraftRequest.collectAsStateWithLifecycle()
    val zipPreview by viewModel.zipPreview.collectAsStateWithLifecycle()
    val pendingCloudDeepLink by viewModel.pendingCloudDeepLink.collectAsStateWithLifecycle()

    val unreadCount = if (cloudViewModel != null) {
        cloudViewModel.unreadNotificationCount.collectAsStateWithLifecycle().value
    } else 0

    var studioTargetPackId by remember { mutableStateOf<String?>(null) }
    var batchEditTargetPackId by remember { mutableStateOf<String?>(null) }
    var packPendingPublish by remember { mutableStateOf<PackWithStickers?>(null) }

    // Cross-screen cloud routing arguments
    var communityInitialPostId by remember { mutableStateOf<String?>(null) }
    var communityInitialCreatorUid by remember { mutableStateOf<String?>(null) }
    var channelInitialId by remember { mutableStateOf<String?>(null) }
    var channelInitialTab by remember { mutableIntStateOf(0) }
    var channelInviteCode by remember { mutableStateOf<String?>(null) }
    var dmInitialChatId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(cloudViewModel) {
        cloudViewModel?.snackbarMessage?.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Handle external deep links (mohsticker://invite/{code}, mohsticker://community/{postId})
    LaunchedEffect(pendingCloudDeepLink) {
        val raw = pendingCloudDeepLink ?: return@LaunchedEffect
        val parsed = android.net.Uri.parse(raw)
        when (parsed.host) {
            "invite" -> {
                channelInviteCode = parsed.lastPathSegment ?: raw.substringAfter("mohsticker://invite/")
                navigateTopLevel(ROUTE_CHANNELS)
            }
            "community" -> {
                communityInitialPostId = parsed.lastPathSegment
                navigateTopLevel(ROUTE_COMMUNITY)
            }
        }
        viewModel.consumeCloudDeepLink()
    }

    // Handle internal notification/share routing
    val cloudNavTarget = if (cloudViewModel != null) {
        cloudViewModel.pendingNavTarget.collectAsStateWithLifecycle().value
    } else null

    LaunchedEffect(cloudNavTarget) {
        val target = cloudNavTarget ?: return@LaunchedEffect
        when (target) {
            is CloudNavTarget.OpenCommunityPost -> {
                communityInitialPostId = target.postId
                communityInitialCreatorUid = null
                navigateTopLevel(ROUTE_COMMUNITY)
            }
            is CloudNavTarget.OpenCreatorProfile -> {
                communityInitialCreatorUid = target.creatorUid
                communityInitialPostId = null
                navigateTopLevel(ROUTE_COMMUNITY)
            }
            is CloudNavTarget.OpenChannel -> {
                channelInitialId = target.channelId
                channelInitialTab = target.initialTab
                navigateTopLevel(ROUTE_CHANNELS)
            }
            is CloudNavTarget.OpenDmChat -> {
                dmInitialChatId = target.chatId
                navigateTopLevel(ROUTE_MESSENGER)
            }
            is CloudNavTarget.JoinInviteCode -> {
                channelInviteCode = target.inviteCode
                navigateTopLevel(ROUTE_CHANNELS)
            }
        }
        cloudViewModel?.consumeNavTarget()
    }

    val navTabs = remember {
        listOf(
            MohNavTab(
                route = ROUTE_LIBRARY,
                label = "Bibliothèque",
                selectedIcon = Icons.Rounded.CollectionsBookmark,
                unselectedIcon = Icons.Outlined.CollectionsBookmark
            ),
            MohNavTab(
                route = ROUTE_STUDIO,
                label = "Studio",
                selectedIcon = Icons.Rounded.Brush,
                unselectedIcon = Icons.Outlined.Brush
            ),
            MohNavTab(
                route = ROUTE_COMMUNITY,
                label = "Communauté",
                selectedIcon = Icons.Rounded.Public,
                unselectedIcon = Icons.Outlined.Public
            ),
            MohNavTab(
                route = ROUTE_CHANNELS,
                label = "Chaînes",
                selectedIcon = Icons.Rounded.Campaign,
                unselectedIcon = Icons.Outlined.Campaign
            ),
            MohNavTab(
                route = ROUTE_MESSENGER,
                label = "Messages",
                selectedIcon = Icons.Rounded.Chat,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline
            )
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topRoutes = remember {
        setOf(ROUTE_LIBRARY, ROUTE_STUDIO, ROUTE_COMMUNITY, ROUTE_CHANNELS, ROUTE_MESSENGER)
    }
    val showTopLevelNav = currentRoute in topRoutes

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ElevatedSurface,
                        contentColor = PureWhite,
                        actionColor = CrimsonHighlight
                    )
                }
            },
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    NavigationBar(
                        containerColor = CharcoalSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                alwaysShowLabel = true,
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = PureWhite,
                                    selectedTextColor = PureWhite,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = CoolGrey,
                                    unselectedTextColor = CoolGrey
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail(
                        containerColor = CharcoalSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(16.dp))
                        MohRoseEmblem(size = 34.dp)
                        Spacer(Modifier.height(20.dp))
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = PureWhite,
                                    selectedTextColor = PureWhite,
                                    indicatorColor = CrimsonContainer,
                                    unselectedIconColor = CoolGrey,
                                    unselectedTextColor = CoolGrey
                                )
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (showTopLevelNav) {
                        MohQuickHeaderBar(
                            unreadNotifCount = unreadCount,
                            isSignedIn = currentUser != null,
                            onOpenTools = { navController.navigate(ROUTE_TOOLS) },
                            onOpenNotifications = { navController.navigate(ROUTE_NOTIFICATIONS) },
                            onOpenProfile = { navController.navigate(ROUTE_PROFILE) }
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_LIBRARY
                        ) {
                            composable(ROUTE_LIBRARY) {
                                LibraryScreen(
                                    packs = activePacks,
                                    onOpenPack = { packId ->
                                        navController.navigate("pack_detail/$packId")
                                    },
                                    onOpenStudio = {
                                        studioTargetPackId = null
                                        navigateTopLevel(ROUTE_STUDIO)
                                    },
                                    onOpenSmartTools = {
                                        batchEditTargetPackId = null
                                        navController.navigate(ROUTE_TOOLS)
                                    },
                                    onCreatePack = { name, author, coverUri ->
                                        viewModel.createPack(name, author, coverUri) { newId ->
                                            navController.navigate("pack_detail/$newId")
                                        }
                                    },
                                    onImportZipUri = { uri -> viewModel.previewZipImport(uri) },
                                    onImportMohLink = { link -> viewModel.previewMohLink(link) },
                                    onDeletePackToTrash = { packId -> viewModel.movePackToTrash(packId) },
                                    onSendToWhatsApp = { pack -> viewModel.sendToWhatsApp(pack) }
                                )
                            }

                            composable(ROUTE_STUDIO) {
                                StudioScreen(
                                    viewModel = viewModel,
                                    packs = activePacks,
                                    initialTargetPackId = studioTargetPackId,
                                    resumeDraft = resumeDraftRequest,
                                    onConsumeResumeDraft = { viewModel.consumeResumeDraftRequest() },
                                    onStickerSavedToPack = { savedPackId ->
                                        navController.navigate("pack_detail/$savedPackId") {
                                            popUpTo(ROUTE_LIBRARY)
                                        }
                                    }
                                )
                            }

                            composable(ROUTE_TOOLS) {
                                SmartSuiteScreen(
                                    viewModel = viewModel,
                                    packs = activePacks,
                                    trashPacks = trashPacks,
                                    initialBatchEditPackId = batchEditTargetPackId,
                                    onOpenPack = { packId ->
                                        navController.navigate("pack_detail/$packId")
                                    }
                                )
                            }

                            composable(ROUTE_COMMUNITY) {
                                if (cloudViewModel == null) {
                                    MohAuthScreen(
                                        featureName = "MOH Community",
                                        onAuthenticated = {},
                                        onBackToLocalLibrary = { navigateTopLevel(ROUTE_LIBRARY) }
                                    )
                                } else {
                                    CommunityScreen(
                                        cloudViewModel = cloudViewModel,
                                        localPacks = activePacks,
                                        initialPostId = communityInitialPostId,
                                        initialCreatorUid = communityInitialCreatorUid,
                                        onConsumeInitialRoute = {
                                            communityInitialPostId = null
                                            communityInitialCreatorUid = null
                                        },
                                        onOpenImportedLocalPack = { packId ->
                                            navController.navigate("pack_detail/$packId")
                                        },
                                        onOpenDmChat = { chatId ->
                                            dmInitialChatId = chatId
                                            navigateTopLevel(ROUTE_MESSENGER)
                                        }
                                    )
                                }
                            }

                            composable(ROUTE_CHANNELS) {
                                if (cloudViewModel == null) {
                                    MohAuthScreen(
                                        featureName = "MOH Channels & Workspace",
                                        onAuthenticated = {},
                                        onBackToLocalLibrary = { navigateTopLevel(ROUTE_LIBRARY) }
                                    )
                                } else {
                                    ChannelsScreen(
                                        cloudViewModel = cloudViewModel,
                                        localPacks = activePacks,
                                        initialChannelId = channelInitialId,
                                        initialChannelTab = channelInitialTab,
                                        initialInviteCode = channelInviteCode,
                                        onConsumeInitialRoute = {
                                            channelInitialId = null
                                            channelInitialTab = 0
                                            channelInviteCode = null
                                        },
                                        onOpenImportedLocalPack = { packId ->
                                            navController.navigate("pack_detail/$packId")
                                        },
                                        onOpenDmChat = { chatId ->
                                            dmInitialChatId = chatId
                                            navigateTopLevel(ROUTE_MESSENGER)
                                        }
                                    )
                                }
                            }

                            composable(ROUTE_MESSENGER) {
                                if (cloudViewModel == null) {
                                    MohAuthScreen(
                                        featureName = "MOH Messenger",
                                        onAuthenticated = {},
                                        onBackToLocalLibrary = { navigateTopLevel(ROUTE_LIBRARY) }
                                    )
                                } else {
                                    MessengerScreen(
                                        cloudViewModel = cloudViewModel,
                                        localPacks = activePacks,
                                        initialChatId = dmInitialChatId,
                                        onConsumeInitialRoute = { dmInitialChatId = null },
                                        onOpenSharedCommunityPost = { postId ->
                                            communityInitialPostId = postId
                                            navigateTopLevel(ROUTE_COMMUNITY)
                                        },
                                        onOpenSharedChannel = { cid ->
                                            channelInitialId = cid
                                            channelInitialTab = 0
                                            navigateTopLevel(ROUTE_CHANNELS)
                                        }
                                    )
                                }
                            }

                            composable(ROUTE_NOTIFICATIONS) {
                                if (cloudViewModel == null) {
                                    MohAuthScreen(
                                        featureName = "les notifications MOH",
                                        onAuthenticated = {},
                                        onBackToLocalLibrary = { navController.popBackStack() }
                                    )
                                } else {
                                    NotificationsScreen(
                                        cloudViewModel = cloudViewModel,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            composable(ROUTE_PROFILE) {
                                if (cloudViewModel == null) {
                                    MohAuthScreen(
                                        featureName = "votre profil MOH",
                                        onAuthenticated = {},
                                        onBackToLocalLibrary = { navController.popBackStack() }
                                    )
                                } else {
                                    ProfileAndAdminScreen(
                                        cloudViewModel = cloudViewModel,
                                        onOpenCommunityPost = { postId ->
                                            communityInitialPostId = postId
                                            navigateTopLevel(ROUTE_COMMUNITY)
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            composable(
                                route = ROUTE_PACK_DETAIL,
                                arguments = listOf(navArgument("packId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val packId = backStackEntry.arguments?.getString("packId") ?: return@composable
                                PackDetailScreen(
                                    packId = packId,
                                    viewModel = viewModel,
                                    onBack = { navController.popBackStack() },
                                    onAddStickerToPack = { targetId ->
                                        studioTargetPackId = targetId
                                        navigateTopLevel(ROUTE_STUDIO)
                                    },
                                    onOpenBatchEdit = { targetId ->
                                        batchEditTargetPackId = targetId
                                        navController.navigate(ROUTE_TOOLS)
                                    },
                                    onPublishToCommunity = { pack ->
                                        if (cloudViewModel != null) {
                                            packPendingPublish = pack
                                        } else {
                                            viewModel.emitMessage("Connectez votre compte Google pour publier dans MOH Community.")
                                            navController.navigate(ROUTE_PROFILE)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    packPendingPublish?.let { pack ->
        if (cloudViewModel != null) {
            PublishPackToCommunityDialog(
                packs = activePacks,
                initialPackId = pack.pack.id,
                onConfirmPublish = { selected, title, desc, cat, tagsCsv ->
                    packPendingPublish = null
                    cloudViewModel.publishLocalPackToCommunity(selected, title, desc, cat, tagsCsv) { postId ->
                        communityInitialPostId = postId
                        navigateTopLevel(ROUTE_COMMUNITY)
                    }
                },
                onDismiss = { packPendingPublish = null }
            )
        }
    }

    pendingRecoveryDraft?.let { draft ->
        AutoRecoveryDialog(
            draft = draft,
            onResume = {
                studioTargetPackId = draft.targetPackId
                viewModel.acceptAutoRecovery()
                navigateTopLevel(ROUTE_STUDIO)
            },
            onDiscard = {
                viewModel.dismissAndDiscardAutoRecovery()
            }
        )
    }

    zipPreview?.let { preview ->
        ZipImportPreviewDialog(
            preview = preview,
            onConfirmImport = {
                viewModel.confirmZipImport { importedPackId ->
                    navController.navigate("pack_detail/$importedPackId")
                }
            },
            onDismiss = { viewModel.cancelZipPreview() }
        )
    }
}

@Composable
private fun MohQuickHeaderBar(
    unreadNotifCount: Int,
    isSignedIn: Boolean,
    onOpenTools: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Surface(color = CharcoalSurface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MohRoseEmblem(size = 26.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "MOH STICKER",
                    style = MaterialTheme.typography.labelLarge,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenTools, modifier = Modifier.testTag("header_tools_button")) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = "Atelier Pro", tint = CoolGrey)
                }
                IconButton(onClick = onOpenNotifications, modifier = Modifier.testTag("header_notifications_button")) {
                    BadgedBox(
                        badge = {
                            if (unreadNotifCount > 0) {
                                Badge(containerColor = CrimsonHighlight, contentColor = PureWhite) {
                                    Text(if (unreadNotifCount > 99) "99+" else unreadNotifCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = PureWhite)
                    }
                }
                IconButton(onClick = onOpenProfile, modifier = Modifier.testTag("header_profile_button")) {
                    Icon(
                        Icons.Outlined.AccountCircle,
                        contentDescription = "Profil",
                        tint = if (isSignedIn) CrimsonHighlight else CoolGrey
                    )
                }
            }
        }
    }
}
