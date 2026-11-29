package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.db.PackWithStickers
import com.example.data.local.db.StickerItemEntity
import com.example.data.remote.ChannelWorkspaceRepository
import com.example.data.remote.CommunityRepository
import com.example.data.remote.MessengerAndNotificationRepository
import com.example.data.remote.MohAuthManager
import com.example.data.remote.toFrenchFirestoreMessage
import com.example.domain.model.BlockedUser
import com.example.domain.model.ChannelActivityLog
import com.example.domain.model.ChannelPost
import com.example.domain.model.ChannelReaction
import com.example.domain.model.ChannelSubscriber
import com.example.domain.model.ChatMessageType
import com.example.domain.model.CommunityPost
import com.example.domain.model.DmChat
import com.example.domain.model.DmMessage
import com.example.domain.model.FollowEdge
import com.example.domain.model.FollowerEdge
import com.example.domain.model.ModerationReport
import com.example.domain.model.MohChannel
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationTargetType
import com.example.domain.model.PostComment
import com.example.domain.model.PostLike
import com.example.domain.model.PostStickerItem
import com.example.domain.model.PrivateAccount
import com.example.domain.model.PublicProfile
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportStatus
import com.example.domain.model.ReportTargetType
import com.example.domain.model.SavedPost
import com.example.domain.model.TeamMessage
import com.example.domain.model.UiState
import com.example.domain.model.WorkspaceItem
import com.example.domain.model.WorkspaceProject
import com.example.domain.model.WorkspaceStatus
import com.example.engine.AppMediaCodec
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

sealed interface CloudNavTarget {
    data class OpenCommunityPost(val postId: String) : CloudNavTarget
    data class OpenCreatorProfile(val creatorUid: String) : CloudNavTarget
    data class OpenChannel(val channelId: String, val initialTab: Int = 0) : CloudNavTarget
    data class OpenDmChat(val chatId: String) : CloudNavTarget
    data class JoinInviteCode(val inviteCode: String) : CloudNavTarget
}

@OptIn(ExperimentalCoroutinesApi::class)
class CloudViewModel(
    private val context: Context,
    val container: AppContainer,
    private val user: FirebaseUser
) : ViewModel() {

    val userId: String = user.uid
    val isFounder: Boolean = MohAuthManager.isFounderAdmin(user)

    private val notifRepo = MessengerAndNotificationRepository(context)
    private val communityRepo = CommunityRepository(
        context = context,
        localStickerRepository = container.repository,
        fileStorage = container.fileStorage,
        notifRepo = notifRepo
    )
    private val channelRepo = ChannelWorkspaceRepository(
        context = context,
        localStickerRepository = container.repository,
        fileStorage = container.fileStorage,
        notifRepo = notifRepo
    )

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _pendingNavTarget = MutableStateFlow<CloudNavTarget?>(null)
    val pendingNavTarget: StateFlow<CloudNavTarget?> = _pendingNavTarget.asStateFlow()

    // Voice Recording & Playback State
    private var voiceOutputFile: File? = null
    private var recordingStartMs: Long = 0L
    private var timerJob: Job? = null

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0L)
    val recordingSeconds: StateFlow<Long> = _recordingSeconds.asStateFlow()

    private val _playingAudioKey = MutableStateFlow<String?>(null)
    val playingAudioKey: StateFlow<String?> = _playingAudioKey.asStateFlow()

    private val _isAudioPaused = MutableStateFlow(false)
    val isAudioPaused: StateFlow<Boolean> = _isAudioPaused.asStateFlow()

    // Core User & Feed StateFlows
    val myProfile: StateFlow<UiState<PublicProfile?>> = communityRepo.observeMyProfile(userId)
        .map<PublicProfile?, UiState<PublicProfile?>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(toFrenchFirestoreMessage(e)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val privateAccount: StateFlow<PrivateAccount?> = communityRepo.observePrivateAccount(userId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val publicProfiles: StateFlow<UiState<List<PublicProfile>>> = communityRepo.observePublicProfiles(isFounder)
        .map<List<PublicProfile>, UiState<List<PublicProfile>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(toFrenchFirestoreMessage(e)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val publishedPosts: StateFlow<UiState<List<CommunityPost>>> = communityRepo.observePublishedPosts()
        .map<List<CommunityPost>, UiState<List<CommunityPost>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(toFrenchFirestoreMessage(e)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val myPosts: StateFlow<List<CommunityPost>> = communityRepo.observeMyPosts(userId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val following: StateFlow<List<FollowEdge>> = communityRepo.observeFollowing(userId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedPosts: StateFlow<List<SavedPost>> = communityRepo.observeSavedPosts(userId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedUsers: StateFlow<List<BlockedUser>> = notifRepo.observeBlockedUsers(userId)
        .catch { e -> if (e is CancellationException) throw e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val channels: StateFlow<UiState<List<MohChannel>>> = channelRepo.observeChannels(isFounder)
        .map<List<MohChannel>, UiState<List<MohChannel>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(toFrenchFirestoreMessage(e)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val dmChats: StateFlow<UiState<List<DmChat>>> = notifRepo.observeMyDmChats(userId)
        .map<List<DmChat>, UiState<List<DmChat>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(toFrenchFirestoreMessage(e)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val notifications: StateFlow<UiState<List<NotificationItem>>> = notifRepo.observeNotifications(userId)
        .map<List<NotificationItem>, UiState<List<NotificationItem>>> { UiState.Success(it) }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(UiState.Error(toFrenchFirestoreMessage(e)))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val unreadNotificationCount: StateFlow<Int> = notifications
        .map { state -> (state as? UiState.Success)?.data?.count { !it.readFlag } ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val founderReports: StateFlow<List<ModerationReport>> =
        if (isFounder) {
            communityRepo.observeAllReportsForFounder()
                .catch { e -> if (e is CancellationException) throw e }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        } else {
            MutableStateFlow(emptyList())
        }

    // Selected Detail Scopes
    private val _selectedPostId = MutableStateFlow<String?>(null)
    private val _selectedChannelId = MutableStateFlow<String?>(null)
    private val _selectedWorkspaceProjectId = MutableStateFlow<String?>(null)
    private val _selectedDmChatId = MutableStateFlow<String?>(null)

    val selectedPostLikes: StateFlow<List<PostLike>> = _selectedPostId
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else communityRepo.observePostLikes(pid).catch { if (it is CancellationException) throw it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedPostComments: StateFlow<List<PostComment>> = _selectedPostId
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else communityRepo.observeComments(pid).catch { if (it is CancellationException) throw it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedChannel: StateFlow<MohChannel?> = _selectedChannelId
        .flatMapLatest { cid ->
            if (cid.isNullOrBlank()) flowOf(null)
            else channelRepo.observeChannel(cid).catch { if (it is CancellationException) throw it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedChannelPosts: StateFlow<List<ChannelPost>> = _selectedChannelId
        .flatMapLatest { cid ->
            if (cid.isNullOrBlank()) flowOf(emptyList())
            else channelRepo.observeChannelPosts(cid).catch { if (it is CancellationException) throw it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val myChannelSubscription: StateFlow<ChannelSubscriber?> = _selectedChannelId
        .flatMapLatest { cid ->
            if (cid.isNullOrBlank()) flowOf(null)
            else channelRepo.observeMyChannelSubscription(cid, userId).catch { if (it is CancellationException) throw it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedChannelSubscribers: StateFlow<List<ChannelSubscriber>> = combine(
        _selectedChannelId,
        selectedChannel
    ) { cid, ch ->
        if (!cid.isNullOrBlank() && ch != null && userId in ch.teamMemberUids) cid else null
    }.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList())
        else channelRepo.observeChannelSubscribers(cid, userId).catch { if (it is CancellationException) throw it }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedChannelLogs: StateFlow<List<ChannelActivityLog>> = combine(
        _selectedChannelId,
        selectedChannel
    ) { cid, ch ->
        if (!cid.isNullOrBlank() && ch != null && userId in ch.teamMemberUids) cid else null
    }.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList())
        else channelRepo.observeActivityLogs(cid, userId).catch { if (it is CancellationException) throw it }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedWorkspaceProjects: StateFlow<List<WorkspaceProject>> = combine(
        _selectedChannelId,
        selectedChannel
    ) { cid, ch ->
        if (!cid.isNullOrBlank() && ch != null && userId in ch.teamMemberUids) cid else null
    }.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList())
        else channelRepo.observeWorkspaceProjects(cid, userId).catch { if (it is CancellationException) throw it }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedWorkspaceItems: StateFlow<List<WorkspaceItem>> = combine(
        _selectedChannelId,
        _selectedWorkspaceProjectId,
        selectedChannel
    ) { cid, pid, ch ->
        if (!cid.isNullOrBlank() && !pid.isNullOrBlank() && ch != null && userId in ch.teamMemberUids) {
            cid to pid
        } else null
    }.flatMapLatest { pair ->
        if (pair == null) flowOf(emptyList())
        else channelRepo.observeWorkspaceItems(pair.first, pair.second, userId).catch { if (it is CancellationException) throw it }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedTeamMessages: StateFlow<List<TeamMessage>> = combine(
        _selectedChannelId,
        selectedChannel
    ) { cid, ch ->
        if (!cid.isNullOrBlank() && ch != null && userId in ch.teamMemberUids) cid else null
    }.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList())
        else channelRepo.observeTeamMessages(cid, userId).catch { if (it is CancellationException) throw it }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedDmMessages: StateFlow<List<DmMessage>> = _selectedDmChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(emptyList())
            else notifRepo.observeDmMessages(chatId, userId).catch { if (it is CancellationException) throw it }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val res = communityRepo.ensureAccountAndProfile(user)
            res.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    private fun currentProfileOrWarn(): PublicProfile? {
        val prof = (myProfile.value as? UiState.Success)?.data
        if (prof == null) emitMsg("Profil en cours d'initialisation, patientez un instant…")
        return prof
    }

    fun emitMsg(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    fun requestNavTarget(target: CloudNavTarget) {
        _pendingNavTarget.value = target
    }

    fun consumeNavTarget() {
        _pendingNavTarget.value = null
    }

    fun setSelectedPostId(postId: String?) {
        _selectedPostId.value = postId
        if (!postId.isNullOrBlank()) {
            viewModelScope.launch { communityRepo.recordPostView(postId) }
        }
    }

    fun setSelectedChannelId(channelId: String?) {
        _selectedChannelId.value = channelId
        if (channelId == null) _selectedWorkspaceProjectId.value = null
    }

    fun setSelectedWorkspaceProjectId(projectId: String?) {
        _selectedWorkspaceProjectId.value = projectId
    }

    fun setSelectedDmChatId(chatId: String?) {
        _selectedDmChatId.value = chatId
    }

    // --- PROFILE & VERIFICATION ---

    fun updateProfile(username: String, bio: String, avatarUri: Uri?, onDone: () -> Unit = {}) {
        val prof = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val avatarB64 = withContext(Dispatchers.IO) {
                avatarUri?.let { AppMediaCodec.decodeUriToThumbnailBase64(context, it) }
            }
            val res = communityRepo.updatePublicProfile(prof, username, bio, avatarB64)
            _isBusy.value = false
            res.onSuccess {
                emitMsg("Profil public mis à jour.")
                onDone()
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun requestVerification(note: String) {
        viewModelScope.launch {
            val res = communityRepo.requestVerificationBadge(note)
            res.onSuccess { emitMsg("Demande de badge MOH VERIFIED envoyée au fondateur.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleFollow(target: PublicProfile, isCurrentlyFollowing: Boolean) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = communityRepo.toggleFollow(me, target, isCurrentlyFollowing)
            res.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    suspend fun loadFollowers(targetUid: String): List<FollowerEdge> =
        communityRepo.observeFollowersOnce(targetUid)

    // --- COMMUNITY PUBLISHING, INTERACTIONS, FAVORITES & IMPORT ---

    fun publishLocalPackToCommunity(
        packWithStickers: PackWithStickers,
        title: String,
        description: String,
        category: String,
        hashtagsCsv: String,
        onPublished: (String) -> Unit = {}
    ) {
        val me = currentProfileOrWarn() ?: return
        if (me.suspended) {
            emitMsg("Votre compte est suspendu par la modération.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val followers = communityRepo.observeFollowersOnce(userId)
            val tags = hashtagsCsv.split(",", " ", ";").map { it.trim() }.filter { it.isNotBlank() }
            val res = communityRepo.publishLocalPackToCommunity(
                author = me,
                packWithStickers = packWithStickers,
                title = title,
                description = description,
                category = category,
                hashtags = tags,
                followersToNotify = followers
            )
            _isBusy.value = false
            res.onSuccess { postId ->
                emitMsg("Pack publié dans MOH Community !")
                onPublished(postId)
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun updateCommunityPost(postId: String, title: String, description: String, category: String, hashtagsCsv: String, published: Boolean) {
        viewModelScope.launch {
            val tags = hashtagsCsv.split(",", " ", ";").map { it.trim() }.filter { it.isNotBlank() }
            val res = communityRepo.updateCommunityPost(postId, title, description, category, tags, published)
            res.onSuccess { emitMsg("Publication mise à jour.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun withdrawCommunityPost(postId: String) {
        viewModelScope.launch {
            val res = communityRepo.withdrawCommunityPost(postId)
            res.onSuccess { emitMsg("Publication retirée de la communauté (votre pack local reste intact).") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    suspend fun fetchPostStickers(postId: String): List<PostStickerItem> =
        communityRepo.fetchPostStickers(postId)

    fun importCommunityPostLocally(post: CommunityPost, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = communityRepo.importCommunityPostToLocalLibrary(post)
            _isBusy.value = false
            res.onSuccess { newPackId ->
                emitMsg("Pack « ${post.title} » importé en copie locale indépendante !")
                onImported(newPackId)
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleLikePost(post: CommunityPost, currentlyLiked: Boolean) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = communityRepo.toggleLike(post, me, currentlyLiked)
            res.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun addComment(post: CommunityPost, text: String, parentComment: PostComment?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = communityRepo.addCommentOrReply(post, me, text, parentComment)
            res.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun savePostToCollection(post: CommunityPost, collectionName: String) {
        viewModelScope.launch {
            val res = communityRepo.savePostToCollection(post, collectionName)
            res.onSuccess { emitMsg("Enregistré dans « $collectionName ».") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun removeSavedPost(postId: String) {
        viewModelScope.launch {
            val res = communityRepo.removeSavedPost(postId)
            res.onSuccess { emitMsg("Retiré des favoris.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun shareCommunityPostExternally(post: CommunityPost) {
        viewModelScope.launch { communityRepo.recordPostShare(post.id) }
        val link = "mohsticker://community/${post.id}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Pack MOH : ${post.title}")
            putExtra(
                Intent.EXTRA_TEXT,
                "Découvre le pack « ${post.title} » par ${post.authorUsername} sur MOH STICKER MAKER (${post.stickerCount} stickers).\n$link"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Partager la publication").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // --- REPORTS & FOUNDER ADMIN ---

    fun submitReport(
        targetType: ReportTargetType,
        targetId: String,
        targetOwnerUid: String,
        reason: ReportReason,
        details: String,
        secondaryId: String? = null,
        snippet: String? = null
    ) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = communityRepo.submitReport(me, targetType, targetId, targetOwnerUid, reason, details, secondaryId, snippet)
            res.onSuccess { emitMsg("Signalement transmis au fondateur MOH HOUTAROU.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun founderResolveReport(
        report: ModerationReport,
        newStatus: ReportStatus,
        note: String,
        removeContent: Boolean,
        suspendUser: Boolean
    ) {
        viewModelScope.launch {
            val res = communityRepo.founderResolveReport(report, newStatus, note, removeContent, suspendUser)
            res.onSuccess { emitMsg("Décision de modération enregistrée.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun founderSetVerified(targetUid: String, verified: Boolean) {
        viewModelScope.launch {
            val res = communityRepo.founderSetProfileVerified(targetUid, verified)
            res.onSuccess { emitMsg(if (verified) "Badge MOH VERIFIED attribué." else "Badge retiré.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun founderSetSuspended(targetUid: String, suspended: Boolean) {
        viewModelScope.launch {
            val res = communityRepo.founderSetProfileSuspended(targetUid, suspended)
            res.onSuccess { emitMsg(if (suspended) "Profil suspendu." else "Profil réactivé.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    // --- MOH CHANNELS, TEAM INVITES, WORKSPACE & TEAM CHAT ---

    fun createChannel(name: String, description: String, photoUri: Uri?, onCreated: (String) -> Unit = {}) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val photoB64 = withContext(Dispatchers.IO) {
                photoUri?.let { AppMediaCodec.decodeUriToThumbnailBase64(context, it) }
            }
            val res = channelRepo.createChannel(me, name, description, photoB64)
            _isBusy.value = false
            res.onSuccess { cid ->
                emitMsg("Chaîne créée ! Partagez le lien d'équipe (5 à 10 membres).")
                onCreated(cid)
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun updateChannelInfo(channel: MohChannel, name: String, description: String, photoUri: Uri?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val photoB64 = withContext(Dispatchers.IO) {
                photoUri?.let { AppMediaCodec.decodeUriToThumbnailBase64(context, it) }
            }
            val res = channelRepo.updateChannelInfo(channel, me, name, description, photoB64)
            _isBusy.value = false
            res.onSuccess { emitMsg("Chaîne mise à jour.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun joinChannelViaInvite(codeOrLink: String, onJoined: (String) -> Unit = {}) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = channelRepo.joinTeamViaInvite(codeOrLink, me)
            _isBusy.value = false
            res.onSuccess { cid ->
                emitMsg("Vous faites maintenant partie de l'équipe administratrice !")
                onJoined(cid)
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun removeTeamMember(channel: MohChannel, targetUid: String, targetUsername: String) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.removeTeamMemberAsOwner(channel, me, targetUid, targetUsername)
            res.onSuccess { emitMsg("$targetUsername retiré de l'équipe.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun leaveTeam(channel: MohChannel) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.leaveTeam(channel, me)
            res.onSuccess { emitMsg("Vous avez quitté l'équipe de « ${channel.name} ».") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun transferOwnership(channel: MohChannel, newOwner: PublicProfile) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.transferChannelOwnership(channel, me, newOwner)
            res.onSuccess { emitMsg("Propriété transférée à ${newOwner.username}.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleSubscribeChannel(channel: MohChannel, currentlySubscribed: Boolean) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.toggleSubscribeChannel(channel, me, currentlySubscribed)
            res.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleChannelAlerts(channelId: String, enabled: Boolean) {
        viewModelScope.launch {
            val res = channelRepo.toggleSubscriberNotifications(channelId, enabled)
            res.onSuccess {
                emitMsg(if (enabled) "Notifications de la chaîne activées." else "Notifications en sourdine.")
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun removeSubscriberAsTeam(channel: MohChannel, targetSubUid: String) {
        viewModelScope.launch {
            val res = channelRepo.removeSubscriberAsTeam(channel, targetSubUid)
            res.onSuccess { emitMsg("Abonné retiré.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun publishPackToChannel(channel: MohChannel, pack: PackWithStickers, title: String, desc: String, collective: Boolean) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = channelRepo.publishLocalPackToChannel(channel, me, pack, title, desc, collective)
            _isBusy.value = false
            res.onSuccess { emitMsg("Pack diffusé sur « ${channel.name} » !") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun editChannelPost(channel: MohChannel, postId: String, title: String, desc: String, collective: Boolean) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.editChannelPost(channel, me, postId, title, desc, collective)
            res.onSuccess { emitMsg("Publication modifiée.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun deleteChannelPost(channel: MohChannel, post: ChannelPost) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.deleteChannelPost(channel, me, post)
            res.onSuccess { emitMsg("Publication supprimée.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun observeMyReaction(channelId: String, postId: String) =
        channelRepo.observeMyReactionOnChannelPost(channelId, postId, userId)

    fun toggleChannelPostReaction(channel: MohChannel, post: ChannelPost, emoji: String, current: ChannelReaction?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.toggleChannelPostReaction(channel, post, me, emoji, current)
            res.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun importChannelPostLocally(post: ChannelPost, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = channelRepo.importChannelPostToLocalLibrary(post)
            _isBusy.value = false
            res.onSuccess { newPackId ->
                emitMsg("Pack « ${post.title} » importé localement !")
                onImported(newPackId)
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun shareChannelExternally(channel: MohChannel, post: ChannelPost? = null) {
        if (post != null) {
            viewModelScope.launch { channelRepo.recordChannelPostShare(channel.id, post.id) }
        }
        val text = if (post != null) {
            "Chaîne MOH « ${channel.name} » — Pack « ${post.title} » (${post.stickerCount} stickers)."
        } else {
            "Rejoins la chaîne MOH « ${channel.name} » sur MOH STICKER MAKER !"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Partager").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareInviteLink(channel: MohChannel) {
        val link = "mohsticker://invite/${channel.inviteCode}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Invitation équipe admin MOH Channels pour « ${channel.name} ».\nCode : ${channel.inviteCode}\nLien direct : $link"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Partager l'invitation d'équipe").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // Workspace actions
    fun createWorkspaceProject(channel: MohChannel, title: String, desc: String, collective: Boolean) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = channelRepo.createWorkspaceProject(channel, me, title, desc, collective)
            res.onSuccess { pid ->
                _selectedWorkspaceProjectId.value = pid
                emitMsg("Projet Workspace créé.")
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun updateWorkspaceStatus(channelId: String, project: WorkspaceProject, status: WorkspaceStatus) {
        viewModelScope.launch {
            channelRepo.updateWorkspaceProjectStatus(channelId, project, status)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun addStickerToWorkspace(channel: MohChannel, project: WorkspaceProject, sticker: StickerItemEntity) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val b64 = withContext(Dispatchers.IO) { AppMediaCodec.encodeFileBase64(File(sticker.filePath)) }
            if (b64 == null) {
                emitMsg("Fichier sticker introuvable.")
                return@launch
            }
            channelRepo.addWorkspaceItem(
                channel = channel,
                project = project,
                contributor = me,
                itemType = "STICKER",
                fileName = File(sticker.filePath).name,
                note = "Sticker ${sticker.type.labelFr}",
                payloadBase64 = b64
            ).onSuccess { emitMsg("Sticker ajouté au Workspace.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun addNoteToWorkspace(channel: MohChannel, project: WorkspaceProject, title: String, note: String) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            channelRepo.addWorkspaceItem(channel, project, me, "NOTE", title.ifBlank { "Note créative" }, note, null)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun addFileToWorkspace(channel: MohChannel, project: WorkspaceProject, uri: Uri) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val name = resolveDisplayName(uri)
            val bytes = withContext(Dispatchers.IO) { AppMediaCodec.readUriBytesBounded(context, uri, maxBytes = 520_000) }
            if (bytes == null) {
                emitMsg("Fichier trop volumineux pour le Workspace (max ~520 Ko).")
                return@launch
            }
            val b64 = AppMediaCodec.encodeBytesBase64(bytes)
            channelRepo.addWorkspaceItem(channel, project, me, "FILE", name, null, b64)
                .onSuccess { emitMsg("Fichier partagé dans le Workspace.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun deleteWorkspaceItem(channelId: String, projectId: String, item: WorkspaceItem) {
        viewModelScope.launch {
            channelRepo.deleteWorkspaceItem(channelId, projectId, item)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun publishWorkspaceProject(channel: MohChannel, project: WorkspaceProject, items: List<WorkspaceItem>) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = channelRepo.publishWorkspaceProjectToChannel(channel, project, items, me)
            _isBusy.value = false
            res.onSuccess { emitMsg("Projet Workspace publié officiellement dans la chaîne !") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    // Team Admin Chat
    fun sendTeamTextMessage(channel: MohChannel, text: String, replyTo: TeamMessage?) {
        val me = currentProfileOrWarn() ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            channelRepo.sendTeamMessage(channel, me, ChatMessageType.TEXT, text = text.trim(), replyTo = replyTo)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun sendTeamStickerOrPack(channel: MohChannel, sticker: StickerItemEntity?, pack: PackWithStickers?, replyTo: TeamMessage?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            if (sticker != null) {
                val b64 = withContext(Dispatchers.IO) { AppMediaCodec.encodeFileBase64(File(sticker.filePath)) }
                channelRepo.sendTeamMessage(
                    channel = channel,
                    sender = me,
                    messageType = ChatMessageType.STICKER,
                    attachmentBase64 = b64,
                    attachmentName = File(sticker.filePath).name,
                    attachmentMime = "image/webp",
                    replyTo = replyTo
                ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
            } else if (pack != null) {
                val coverB64 = withContext(Dispatchers.IO) {
                    pack.pack.trayIconPath?.let { File(it) }?.takeIf { it.exists() }?.let {
                        AppMediaCodec.encodeFileBase64(it)
                    }
                }
                channelRepo.sendTeamMessage(
                    channel = channel,
                    sender = me,
                    messageType = ChatMessageType.PACK,
                    text = "${pack.stickers.size} stickers",
                    attachmentBase64 = coverB64,
                    sharedRefId = pack.pack.id,
                    sharedTitle = pack.pack.name,
                    replyTo = replyTo
                ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
            }
        }
    }

    fun sendTeamMediaUri(channel: MohChannel, uri: Uri, type: ChatMessageType, replyTo: TeamMessage?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val name = resolveDisplayName(uri)
            val mime = context.contentResolver.getType(uri) ?: "*/*"
            val b64 = withContext(Dispatchers.IO) {
                if (type == ChatMessageType.IMAGE) {
                    AppMediaCodec.encodePhotoUriBase64(context, uri, maxRawBytes = 420_000)
                } else {
                    AppMediaCodec.readUriBytesBounded(context, uri, maxBytes = 580_000)?.let {
                        AppMediaCodec.encodeBytesBase64(it)
                    }
                }
            }
            _isBusy.value = false
            if (b64 == null) {
                emitMsg("Fichier trop volumineux pour le chat d'équipe (max ~580 Ko).")
                return@launch
            }
            channelRepo.sendTeamMessage(
                channel = channel,
                sender = me,
                messageType = type,
                attachmentBase64 = b64,
                attachmentName = name,
                attachmentMime = mime,
                replyTo = replyTo
            ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleTeamReaction(channelId: String, msg: TeamMessage, emoji: String) {
        viewModelScope.launch {
            channelRepo.toggleTeamMessageReaction(channelId, msg, emoji)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun deleteTeamMessageForAll(channelId: String, msg: TeamMessage) {
        viewModelScope.launch {
            channelRepo.deleteTeamMessageForAll(channelId, msg)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    // --- 1-ON-1 PRIVATE MESSENGER ---

    fun openOrStartDmWith(peer: PublicProfile, onOpened: (String) -> Unit) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val res = notifRepo.openOrCreateDmChat(me, peer)
            res.onSuccess { chatId ->
                _selectedDmChatId.value = chatId
                onOpened(chatId)
            }.onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun sendDmText(chat: DmChat, text: String, replyTo: DmMessage?) {
        val me = currentProfileOrWarn() ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            notifRepo.sendDmMessage(chat, me, ChatMessageType.TEXT, text = text.trim(), replyTo = replyTo)
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun sendDmStickerOrPack(chat: DmChat, sticker: StickerItemEntity?, pack: PackWithStickers?, replyTo: DmMessage?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            if (sticker != null) {
                val b64 = withContext(Dispatchers.IO) { AppMediaCodec.encodeFileBase64(File(sticker.filePath)) }
                notifRepo.sendDmMessage(
                    chat = chat,
                    senderProfile = me,
                    messageType = ChatMessageType.STICKER,
                    attachmentBase64 = b64,
                    attachmentName = File(sticker.filePath).name,
                    attachmentMime = "image/webp",
                    replyTo = replyTo
                ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
            } else if (pack != null) {
                val coverB64 = withContext(Dispatchers.IO) {
                    pack.pack.trayIconPath?.let { File(it) }?.takeIf { it.exists() }?.let {
                        AppMediaCodec.encodeFileBase64(it)
                    }
                }
                notifRepo.sendDmMessage(
                    chat = chat,
                    senderProfile = me,
                    messageType = ChatMessageType.PACK,
                    text = "${pack.stickers.size} stickers • Par ${pack.pack.author}",
                    attachmentBase64 = coverB64,
                    sharedRefId = pack.pack.id,
                    sharedTitle = pack.pack.name,
                    replyTo = replyTo
                ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
            }
        }
    }

    fun sendDmMediaUri(chat: DmChat, uri: Uri, type: ChatMessageType, replyTo: DmMessage?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val name = resolveDisplayName(uri)
            val mime = context.contentResolver.getType(uri) ?: "*/*"
            val b64 = withContext(Dispatchers.IO) {
                if (type == ChatMessageType.IMAGE) {
                    AppMediaCodec.encodePhotoUriBase64(context, uri, maxRawBytes = 500_000)
                } else {
                    AppMediaCodec.readUriBytesBounded(context, uri, maxBytes = 2_400_000)?.let {
                        AppMediaCodec.encodeBytesBase64(it)
                    }
                }
            }
            _isBusy.value = false
            if (b64 == null) {
                emitMsg("Fichier trop volumineux (max 2,4 Mo en pièce jointe directe).")
                return@launch
            }
            notifRepo.sendDmMessage(
                chat = chat,
                senderProfile = me,
                messageType = type,
                attachmentBase64 = b64,
                attachmentName = name,
                attachmentMime = mime,
                replyTo = replyTo
            ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    @SuppressLint("MissingPermission")
    fun sendCurrentGpsLocationDm(chat: DmChat, replyTo: DmMessage?) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val client = LocationServices.getFusedLocationProviderClient(context)
                val loc = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
                    ?: client.lastLocation.await()
                if (loc == null) {
                    _isBusy.value = false
                    emitMsg("Position GPS indisponible pour le moment. Vérifiez le GPS.")
                    return@launch
                }
                val label = withContext(Dispatchers.IO) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        val addresses = Geocoder(context, Locale.FRANCE).getFromLocation(loc.latitude, loc.longitude, 1)
                        val addr = addresses?.firstOrNull()
                        listOfNotNull(addr?.thoroughfare, addr?.locality, addr?.countryName)
                            .joinToString(", ")
                            .ifBlank { "${"%.5f".format(loc.latitude)}, ${"%.5f".format(loc.longitude)}" }
                    }.getOrDefault("${"%.5f".format(loc.latitude)}, ${"%.5f".format(loc.longitude)}")
                }
                _isBusy.value = false
                notifRepo.sendDmMessage(
                    chat = chat,
                    senderProfile = me,
                    messageType = ChatMessageType.LOCATION,
                    text = label,
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    locationLabel = label,
                    replyTo = replyTo
                ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
            } catch (e: SecurityException) {
                _isBusy.value = false
                emitMsg("Permission de localisation requise.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _isBusy.value = false
                emitMsg(e.localizedMessage ?: "Erreur de localisation.")
            }
        }
    }

    fun shareCommunityPostToDm(chat: DmChat, post: CommunityPost) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            communityRepo.recordPostShare(post.id)
            notifRepo.sendDmMessage(
                chat = chat,
                senderProfile = me,
                messageType = ChatMessageType.COMMUNITY_SHARE,
                text = "Pack communautaire par ${post.authorUsername} (${post.stickerCount} stickers)",
                attachmentBase64 = post.coverBase64,
                sharedRefId = post.id,
                sharedTitle = post.title
            ).onSuccess { emitMsg("Publication envoyée en message privé.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun shareChannelToDm(chat: DmChat, channel: MohChannel, post: ChannelPost? = null) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            if (post != null) channelRepo.recordChannelPostShare(channel.id, post.id)
            notifRepo.sendDmMessage(
                chat = chat,
                senderProfile = me,
                messageType = ChatMessageType.CHANNEL_SHARE,
                text = if (post != null) "Chaîne ${channel.name} • Pack ${post.title}" else channel.description,
                attachmentBase64 = post?.coverBase64 ?: channel.photoBase64,
                sharedRefId = channel.id,
                sharedTitle = channel.name
            ).onSuccess { emitMsg("Chaîne partagée en message privé.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun forwardDmMessage(targetChat: DmChat, original: DmMessage) {
        val me = currentProfileOrWarn() ?: return
        viewModelScope.launch {
            val bytes = notifRepo.loadDmAttachmentBytes(original.chatId, original)
            val b64 = bytes?.let { AppMediaCodec.encodeBytesBase64(it) } ?: original.attachmentBase64
            notifRepo.sendDmMessage(
                chat = targetChat,
                senderProfile = me,
                messageType = original.typeEnum(),
                text = original.text,
                attachmentBase64 = b64,
                attachmentName = original.attachmentName,
                attachmentMime = original.attachmentMime,
                durationMs = original.durationMs,
                latitude = original.latitude,
                longitude = original.longitude,
                locationLabel = original.locationLabel,
                sharedRefId = original.sharedRefId,
                sharedTitle = original.sharedTitle,
                forwarded = true
            ).onSuccess { emitMsg("Message transféré.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleDmReaction(chatId: String, msg: DmMessage, emoji: String) {
        viewModelScope.launch {
            notifRepo.toggleDmReaction(chatId, msg, emoji).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun deleteDmMessageForMe(chatId: String, msg: DmMessage) {
        viewModelScope.launch {
            notifRepo.deleteDmMessageForMe(chatId, msg).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun deleteDmMessageForAll(chatId: String, msg: DmMessage) {
        viewModelScope.launch {
            notifRepo.deleteDmMessageForAll(chatId, msg).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun deleteDmConversation(chat: DmChat, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            notifRepo.deleteConversationForMe(chat)
                .onSuccess {
                    emitMsg("Conversation supprimée de votre liste.")
                    onDeleted()
                }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun blockUser(targetUid: String, targetUsername: String, reason: String? = null) {
        viewModelScope.launch {
            notifRepo.blockUser(targetUid, targetUsername, reason)
                .onSuccess { emitMsg("$targetUsername bloqué.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            notifRepo.unblockUser(targetUid)
                .onSuccess { emitMsg("Utilisateur débloqué.") }
                .onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun openAttachmentFromMessage(chatId: String?, dmMessage: DmMessage?, teamMessage: TeamMessage?) {
        viewModelScope.launch {
            _isBusy.value = true
            val bytes = withContext(Dispatchers.IO) {
                when {
                    dmMessage != null && chatId != null -> notifRepo.loadDmAttachmentBytes(chatId, dmMessage)
                    teamMessage != null -> AppMediaCodec.decodeBase64ToBytes(teamMessage.attachmentBase64)
                    else -> null
                }
            }
            _isBusy.value = false
            if (bytes == null) {
                emitMsg("Impossible d'ouvrir cette pièce jointe.")
                return@launch
            }
            val fileName = dmMessage?.attachmentName ?: teamMessage?.attachmentName ?: "fichier_moh"
            val mime = dmMessage?.attachmentMime ?: teamMessage?.attachmentMime ?: "*/*"
            val ext = fileName.substringAfterLast('.', "bin").take(8)
            val tmpFile = withContext(Dispatchers.IO) {
                container.fileStorage.createTempFile("moh_open", ext).apply { writeBytes(bytes) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmpFile)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(Intent.createChooser(viewIntent, fileName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                emitMsg("Aucune application compatible trouvée pour $fileName.")
            }
        }
    }

    // --- VOICE NOTE RECORD & PLAY / PAUSE / RESUME ---

    fun startVoiceNoteRecording() {
        val outFile = container.fileStorage.createTempFile("voice_note", "m4a")
        val ok = container.audioRecorderManager.startVoiceNoteRecording(outFile)
        if (!ok) {
            emitMsg("Impossible de démarrer l'enregistrement vocal.")
            return
        }
        voiceOutputFile = outFile
        recordingStartMs = System.currentTimeMillis()
        _isRecordingVoice.value = true
        _recordingSeconds.value = 0L
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_isRecordingVoice.value) {
                _recordingSeconds.value = (System.currentTimeMillis() - recordingStartMs) / 1000L
                delay(250)
            }
        }
    }

    fun cancelVoiceNoteRecording() {
        timerJob?.cancel()
        _isRecordingVoice.value = false
        _recordingSeconds.value = 0L
        container.audioRecorderManager.stopRecording()?.delete()
        voiceOutputFile = null
    }

    fun stopAndSendVoiceDm(chat: DmChat, replyTo: DmMessage?) {
        val me = currentProfileOrWarn() ?: return
        timerJob?.cancel()
        _isRecordingVoice.value = false
        val durationMs = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(500L)
        val recorded = container.audioRecorderManager.stopRecording() ?: voiceOutputFile
        voiceOutputFile = null
        _recordingSeconds.value = 0L
        if (recorded == null || !recorded.exists()) {
            emitMsg("Enregistrement vocal vide.")
            return
        }
        viewModelScope.launch {
            val b64 = withContext(Dispatchers.IO) { AppMediaCodec.encodeFileBase64(recorded) }
            recorded.delete()
            if (b64 == null) {
                emitMsg("Impossible d'encoder le message vocal.")
                return@launch
            }
            notifRepo.sendDmMessage(
                chat = chat,
                senderProfile = me,
                messageType = ChatMessageType.VOICE,
                attachmentBase64 = b64,
                attachmentName = "vocal.m4a",
                attachmentMime = "audio/mp4",
                durationMs = durationMs,
                replyTo = replyTo
            ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun stopAndSendVoiceTeam(channel: MohChannel, replyTo: TeamMessage?) {
        val me = currentProfileOrWarn() ?: return
        timerJob?.cancel()
        _isRecordingVoice.value = false
        val durationMs = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(500L)
        val recorded = container.audioRecorderManager.stopRecording() ?: voiceOutputFile
        voiceOutputFile = null
        _recordingSeconds.value = 0L
        if (recorded == null || !recorded.exists()) {
            emitMsg("Enregistrement vocal vide.")
            return
        }
        viewModelScope.launch {
            val b64 = withContext(Dispatchers.IO) { AppMediaCodec.encodeFileBase64(recorded) }
            recorded.delete()
            if (b64 == null) {
                emitMsg("Impossible d'encoder le message vocal.")
                return@launch
            }
            channelRepo.sendTeamMessage(
                channel = channel,
                sender = me,
                messageType = ChatMessageType.VOICE,
                attachmentBase64 = b64,
                attachmentName = "vocal.m4a",
                attachmentMime = "audio/mp4",
                durationMs = durationMs,
                replyTo = replyTo
            ).onFailure { emitMsg(toFrenchFirestoreMessage(it)) }
        }
    }

    fun toggleVoicePlayback(messageKey: String, chatId: String?, dmMessage: DmMessage?, teamMessage: TeamMessage?) {
        if (_playingAudioKey.value == messageKey) {
            if (container.audioRecorderManager.isPlaying()) {
                container.audioRecorderManager.pausePlayback()
                _isAudioPaused.value = true
                return
            } else if (container.audioRecorderManager.isPaused()) {
                container.audioRecorderManager.resumePlayback()
                _isAudioPaused.value = false
                return
            }
        }

        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                when {
                    dmMessage != null && chatId != null -> notifRepo.loadDmAttachmentBytes(chatId, dmMessage)
                    teamMessage != null -> AppMediaCodec.decodeBase64ToBytes(teamMessage.attachmentBase64)
                    else -> null
                }
            }
            if (bytes == null) {
                emitMsg("Audio introuvable.")
                return@launch
            }
            val tmpAudio = withContext(Dispatchers.IO) {
                container.fileStorage.createTempFile("play_voice", "m4a").apply { writeBytes(bytes) }
            }
            _playingAudioKey.value = messageKey
            _isAudioPaused.value = false
            container.audioRecorderManager.playAudio(tmpAudio) {
                _playingAudioKey.value = null
                _isAudioPaused.value = false
                tmpAudio.delete()
            }
        }
    }

    // --- NOTIFICATIONS ---

    fun onNotificationClicked(item: NotificationItem) {
        if (!item.readFlag) {
            viewModelScope.launch { notifRepo.markNotificationRead(item.id) }
        }
        val target = when (item.targetEnum()) {
            NotificationTargetType.COMMUNITY_POST -> CloudNavTarget.OpenCommunityPost(item.targetId)
            NotificationTargetType.PROFILE -> CloudNavTarget.OpenCreatorProfile(item.targetId)
            NotificationTargetType.CHANNEL -> CloudNavTarget.OpenChannel(item.targetId, initialTab = 0)
            NotificationTargetType.CHANNEL_POST -> CloudNavTarget.OpenChannel(item.targetId, initialTab = 0)
            NotificationTargetType.TEAM_CHAT -> CloudNavTarget.OpenChannel(item.targetId, initialTab = 2)
            NotificationTargetType.TEAM_INVITE -> CloudNavTarget.OpenChannel(item.targetId, initialTab = 3)
            NotificationTargetType.DM_CHAT -> CloudNavTarget.OpenDmChat(item.targetId)
        }
        requestNavTarget(target)
    }

    fun markAllNotificationsRead(list: List<NotificationItem>) {
        viewModelScope.launch {
            notifRepo.markAllNotificationsRead(list).onSuccess { emitMsg("Toutes les notifications marquées lues.") }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx)
            }
        }
        return uri.lastPathSegment ?: "fichier"
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        container.audioRecorderManager.stopPlayback()
        container.audioRecorderManager.stopRecording()
    }

    class Factory(
        private val context: Context,
        private val container: AppContainer,
        private val user: FirebaseUser
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CloudViewModel(context.applicationContext, container, user) as T
        }
    }
}
