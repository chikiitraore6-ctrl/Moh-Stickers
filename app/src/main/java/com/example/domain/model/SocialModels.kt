package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class CommunityCategory(val labelFr: String) {
    ALL("Tout"),
    HUMOR("Humour"),
    ANIME("Anime & Manga"),
    GAMING("Gaming"),
    REACTIONS("Réactions"),
    LOVE("Amour & Cœur"),
    ART("Art & Design"),
    TEXT("Textes & Citations")
}

enum class ReportTargetType(val labelFr: String) {
    POST("Publication"),
    PROFILE("Profil"),
    COMMENT("Commentaire"),
    PACK("Pack"),
    PRIVATE_MESSAGE("Message privé")
}

enum class ReportReason(val labelFr: String) {
    HARASSMENT("Harcèlement"),
    IMPERSONATION("Usurpation d'identité"),
    SPAM("Spam"),
    INAPPROPRIATE("Contenu inapproprié"),
    COPYRIGHT("Violation de droits d'auteur"),
    SCAM("Arnaque"),
    OTHER("Autre")
}

enum class ReportStatus(val labelFr: String) {
    OPEN("En attente"),
    REVIEWED("En cours"),
    RESOLVED("Résolu"),
    DISMISSED("Rejeté")
}

enum class NotificationType(val labelFr: String) {
    NEW_FOLLOWER("Nouvel abonné"),
    POST_LIKE("Nouveau j'aime"),
    POST_COMMENT("Commentaire"),
    COMMENT_REPLY("Réponse"),
    PRIVATE_MESSAGE("Message privé"),
    FOLLOWED_CREATOR_PACK("Nouveau pack suivi"),
    CHANNEL_POST("Publication de chaîne"),
    CHANNEL_REACTION("Réaction chaîne"),
    TEAM_CHAT_MESSAGE("Discussion équipe"),
    TEAM_INVITE("Invitation équipe"),
    ADMIN_NOTICE("Modération MOH")
}

enum class NotificationTargetType {
    PROFILE,
    COMMUNITY_POST,
    CHANNEL,
    CHANNEL_POST,
    DM_CHAT,
    TEAM_CHAT,
    TEAM_INVITE
}

enum class WorkspaceStatus(val labelFr: String) {
    DRAFT("Brouillon"),
    REVIEW("Révision"),
    READY("Prêt"),
    PUBLISHED("Publié")
}

enum class ChannelActionType(val labelFr: String) {
    POST_CREATED("Publication créée"),
    POST_EDITED("Publication modifiée"),
    POST_DELETED("Publication supprimée"),
    MEMBER_JOINED("Nouveau membre"),
    MEMBER_LEFT("Départ membre"),
    MEMBER_REMOVED("Membre retiré"),
    CHANNEL_UPDATED("Chaîne mise à jour"),
    OWNERSHIP_TRANSFERRED("Transfert de propriété"),
    WORKSPACE_PUBLISHED("Publication depuis Workspace")
}

enum class ChatMessageType(val labelFr: String) {
    TEXT("Texte"),
    VOICE("Vocal"),
    IMAGE("Photo"),
    VIDEO("Vidéo"),
    STICKER("Sticker"),
    PACK("Pack"),
    DOCUMENT("Document"),
    FILE("Fichier"),
    LOCATION("Position"),
    COMMUNITY_SHARE("Publication MOH"),
    CHANNEL_SHARE("Chaîne MOH")
}

@Keep
@IgnoreExtraProperties
data class PrivateAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val googleDisplayName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val avatarBase64: String? = null,
    val bio: String? = null,
    val verified: Boolean = false,
    val verificationRequested: Boolean = false,
    val verificationNote: String? = null,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val postsCount: Long = 0L,
    val packsCount: Long = 0L,
    val suspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowEdge(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetUserId: String = "",
    val targetUsername: String = "",
    val targetAvatarBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowerEdge(
    @DocumentId val id: String = "",
    val followerUid: String = "",
    val followerUsername: String = "",
    val followerAvatarBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedPost(
    @DocumentId val id: String = "",
    val userId: String = "",
    val postId: String = "",
    val collectionName: String = "Favoris",
    val title: String = "",
    val coverBase64: String? = null,
    val authorUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val blockedUserId: String = "",
    val blockedUsername: String = "",
    val reason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val senderUid: String = "",
    val senderUsername: String = "",
    val senderAvatarBase64: String? = null,
    val notifType: String = NotificationType.NEW_FOLLOWER.name,
    val title: String = "",
    val body: String = "",
    val targetType: String = NotificationTargetType.COMMUNITY_POST.name,
    val targetId: String = "",
    val secondaryId: String? = null,
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): NotificationType =
        NotificationType.entries.firstOrNull { it.name == notifType } ?: NotificationType.NEW_FOLLOWER

    fun targetEnum(): NotificationTargetType =
        NotificationTargetType.entries.firstOrNull { it.name == targetType } ?: NotificationTargetType.COMMUNITY_POST
}

@Keep
@IgnoreExtraProperties
data class CommunityPost(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorUsername: String = "",
    val authorAvatarBase64: String? = null,
    val authorVerified: Boolean = false,
    val localPackId: String = "",
    val title: String = "",
    val description: String? = null,
    val category: String = CommunityCategory.REACTIONS.labelFr,
    val hashtags: List<String> = emptyList(),
    val coverBase64: String? = null,
    val stickerCount: Long = 0L,
    val stickerTypeSummary: String? = null,
    val published: Boolean = true,
    val viewsCount: Long = 0L,
    val downloadsCount: Long = 0L,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    val removedByAdmin: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostStickerItem(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val fileName: String = "",
    val stickerType: String = StickerType.STATIC.name,
    val stickerBase64: String = "",
    val audioBase64: String? = null,
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostLike(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorUid: String = "",
    val authorUsername: String = "",
    val authorAvatarBase64: String? = null,
    val authorVerified: Boolean = false,
    val parentCommentId: String? = null,
    val replyToUsername: String? = null,
    val text: String = "",
    val removedByAdmin: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MohChannel(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val photoBase64: String? = null,
    val ownerUid: String = "",
    val ownerUsername: String = "",
    val teamMemberUids: List<String> = emptyList(),
    val inviteCode: String = "",
    val subscribersCount: Long = 0L,
    val postsCount: Long = 0L,
    val suspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelInvite(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val channelId: String = "",
    val channelName: String = "",
    val channelPhotoBase64: String? = null,
    val ownerUid: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelSubscriber(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val userId: String = "",
    val username: String = "",
    val avatarBase64: String? = null,
    val teamMemberUids: List<String> = emptyList(),
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelPost(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val channelName: String = "",
    val authorUid: String = "",
    val authorUsername: String = "",
    val title: String = "",
    val description: String? = null,
    val coverBase64: String? = null,
    val stickerCount: Long = 0L,
    val collective: Boolean = false,
    val workspaceProjectId: String? = null,
    val reactionCounts: Map<String, Long> = emptyMap(),
    val sharesCount: Long = 0L,
    val importsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelReaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val emoji: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelActivityLog(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val actorUid: String = "",
    val actorUsername: String = "",
    val teamMemberUids: List<String> = emptyList(),
    val actionType: String = ChannelActionType.CHANNEL_UPDATED.name,
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkspaceProject(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val title: String = "",
    val description: String? = null,
    val collective: Boolean = true,
    val leadUid: String = "",
    val leadUsername: String = "",
    val teamMemberUids: List<String> = emptyList(),
    val status: String = WorkspaceStatus.DRAFT.name,
    val coverBase64: String? = null,
    val stickersCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): WorkspaceStatus =
        WorkspaceStatus.entries.firstOrNull { it.name == status } ?: WorkspaceStatus.DRAFT
}

@Keep
@IgnoreExtraProperties
data class WorkspaceItem(
    @DocumentId val id: String = "",
    val projectId: String = "",
    val contributorUid: String = "",
    val contributorUsername: String = "",
    val teamMemberUids: List<String> = emptyList(),
    val itemType: String = "STICKER",
    val fileName: String = "",
    val note: String? = null,
    val payloadBase64: String? = null,
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamMessage(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val senderUid: String = "",
    val senderUsername: String = "",
    val senderAvatarBase64: String? = null,
    val teamMemberUids: List<String> = emptyList(),
    val messageType: String = ChatMessageType.TEXT.name,
    val text: String? = null,
    val attachmentBase64: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val durationMs: Long? = null,
    val sharedRefId: String? = null,
    val sharedTitle: String? = null,
    val replyToId: String? = null,
    val replyToSnippet: String? = null,
    val replyToSender: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val deletedForAll: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): ChatMessageType =
        ChatMessageType.entries.firstOrNull { it.name == messageType } ?: ChatMessageType.TEXT
}

@Keep
@IgnoreExtraProperties
data class DmChat(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantAvatars: Map<String, String> = emptyMap(),
    val lastMessagePreview: String = "",
    val lastMessageType: String = ChatMessageType.TEXT.name,
    val lastSenderUid: String = "",
    val deletedByUids: List<String> = emptyList(),
    val clearedAtMillis: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DmMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val participantUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderUsername: String = "",
    val messageType: String = ChatMessageType.TEXT.name,
    val text: String? = null,
    val attachmentBase64: String? = null,
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val attachmentChunkCount: Long? = null,
    val durationMs: Long? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationLabel: String? = null,
    val sharedRefId: String? = null,
    val sharedTitle: String? = null,
    val replyToId: String? = null,
    val replyToSnippet: String? = null,
    val replyToSender: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    val hiddenForUids: List<String> = emptyList(),
    val deletedForAll: Boolean = false,
    val forwarded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): ChatMessageType =
        ChatMessageType.entries.firstOrNull { it.name == messageType } ?: ChatMessageType.TEXT
}

@Keep
@IgnoreExtraProperties
data class ModerationReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val reporterUsername: String = "",
    val targetType: String = ReportTargetType.POST.name,
    val targetId: String = "",
    val targetOwnerUid: String = "",
    val secondaryId: String? = null,
    val targetSnippet: String? = null,
    val reason: String = ReportReason.INAPPROPRIATE.name,
    val details: String? = null,
    val status: String = ReportStatus.OPEN.name,
    val adminActionNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun reasonEnum(): ReportReason =
        ReportReason.entries.firstOrNull { it.name == reason } ?: ReportReason.OTHER

    fun targetEnum(): ReportTargetType =
        ReportTargetType.entries.firstOrNull { it.name == targetType } ?: ReportTargetType.POST

    fun statusEnum(): ReportStatus =
        ReportStatus.entries.firstOrNull { it.name == status } ?: ReportStatus.OPEN
}
