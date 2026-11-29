package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.domain.model.BlockedUser
import com.example.domain.model.ChatMessageType
import com.example.domain.model.DmChat
import com.example.domain.model.DmMessage
import com.example.domain.model.NotificationItem
import com.example.domain.model.NotificationTargetType
import com.example.domain.model.NotificationType
import com.example.domain.model.PublicProfile
import com.example.engine.AppMediaCodec
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MessengerAndNotificationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Connexion Google requise.")

    // --- NOTIFICATIONS INBOX ---

    fun observeNotifications(userId: String): Flow<List<NotificationItem>> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId/notifications"
        val stream = db.collection("users").document(userId).collection("notifications")
            .snapshots()
            .map { snap ->
                snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                }
                throw error
            }
        stream.collect { emit(it) }
    }

    suspend fun sendNotification(
        recipientUid: String,
        senderProfile: PublicProfile,
        type: NotificationType,
        title: String,
        body: String,
        targetType: NotificationTargetType,
        targetId: String,
        secondaryId: String? = null
    ): Result<Unit> {
        if (recipientUid.isBlank() || recipientUid == senderProfile.userId) return Result.success(Unit)
        val notifId = "n_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$recipientUid/notifications/$notifId"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "recipientUid" to recipientUid,
                "senderUid" to uid,
                "senderUsername" to senderProfile.username.take(40).ifBlank { "Créateur" },
                "senderAvatarBase64" to senderProfile.avatarBase64,
                "notifType" to type.name,
                "title" to title.take(120).ifBlank { type.labelFr },
                "body" to body.take(300).ifBlank { type.labelFr },
                "targetType" to targetType.name,
                "targetId" to targetId.take(160),
                "secondaryId" to secondaryId?.take(160),
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(path).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "users/$uid/notifications/$notifId"
        return try {
            db.document(path).update("readFlag", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<NotificationItem>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val unread = notifications.filter { !it.readFlag && it.id.isNotBlank() }
        if (unread.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            unread.take(450).forEach { n ->
                val ref = db.collection("users").document(uid).collection("notifications").document(n.id)
                batch.update(ref, "readFlag", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications")
            Result.failure(e)
        }
    }

    // --- BLOCKING ---

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId/blocked"
        db.collection("users").document(userId).collection("blocked")
            .snapshots()
            .map { snap -> snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun blockUser(targetUid: String, targetUsername: String, reason: String? = null): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "users/$uid/blocked/$targetUid"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "blockedUserId" to targetUid,
                "blockedUsername" to targetUsername.take(40),
                "reason" to reason?.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(path).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUid: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "users/$uid/blocked/$targetUid"
        return try {
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 1-ON-1 PRIVATE MESSENGER ---

    fun computeDmChatId(uidA: String, uidB: String): String =
        if (uidA <= uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"

    fun observeMyDmChats(userId: String): Flow<List<DmChat>> = flow {
        if (userId.isBlank()) return@flow
        db.collection("dm_chats")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(DmChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { userId !in it.deletedByUids }
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.LIST, "dm_chats")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun openOrCreateDmChat(myProfile: PublicProfile, peer: PublicProfile): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (peer.userId.isBlank() || peer.userId == uid) {
            return Result.failure(IllegalArgumentException("Destinataire invalide."))
        }
        val chatId = computeDmChatId(uid, peer.userId)
        val path = "dm_chats/$chatId"
        return try {
            val docRef = db.document(path)
            val snap = docRef.get().await()
            val orderedUids = listOf(uid, peer.userId).sorted()
            val names = mapOf(uid to myProfile.username, peer.userId to peer.username)
            val avatars = buildMap {
                myProfile.avatarBase64?.let { put(uid, it) }
                peer.avatarBase64?.let { put(peer.userId, it) }
            }
            if (!snap.exists()) {
                val payload = mapOf(
                    "participantUids" to orderedUids,
                    "participantNames" to names,
                    "participantAvatars" to avatars,
                    "lastMessagePreview" to "Nouvelle conversation privée",
                    "lastMessageType" to ChatMessageType.TEXT.name,
                    "lastSenderUid" to uid,
                    "deletedByUids" to emptyList<String>(),
                    "clearedAtMillis" to emptyMap<String, Long>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val existing = snap.toObject(DmChat::class.java)
                val updatedDeleted = (existing?.deletedByUids ?: emptyList()).filter { it != uid }
                docRef.update(
                    mapOf(
                        "participantNames" to names,
                        "participantAvatars" to avatars,
                        "deletedByUids" to updatedDeleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeDmMessages(chatId: String, myUid: String): Flow<List<DmMessage>> = flow {
        if (chatId.isBlank() || myUid.isBlank()) return@flow
        val path = "dm_chats/$chatId/messages"
        db.collection("dm_chats").document(chatId).collection("messages")
            .whereArrayContains("participantUids", myUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(DmMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { myUid !in it.hiddenForUids }
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun sendDmMessage(
        chat: DmChat,
        senderProfile: PublicProfile,
        messageType: ChatMessageType,
        text: String? = null,
        attachmentBase64: String? = null,
        attachmentName: String? = null,
        attachmentMime: String? = null,
        durationMs: Long? = null,
        latitude: Double? = null,
        longitude: Double? = null,
        locationLabel: String? = null,
        sharedRefId: String? = null,
        sharedTitle: String? = null,
        replyTo: DmMessage? = null,
        forwarded: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val msgPath = "dm_chats/${chat.id}/messages/$msgId"
        return try {
            val rawAttachment = attachmentBase64
            var inlineBase64: String? = null
            var chunks: List<String> = emptyList()
            if (!rawAttachment.isNullOrBlank()) {
                if (rawAttachment.length <= 750_000) {
                    inlineBase64 = rawAttachment
                } else {
                    chunks = AppMediaCodec.splitBase64IntoChunks(rawAttachment, 550_000)
                    if (chunks.size > 6) {
                        return Result.failure(IllegalArgumentException("Fichier trop volumineux pour le transfert Firestore (max ~2,4 Mo)."))
                    }
                }
            }

            val previewText = when (messageType) {
                ChatMessageType.TEXT -> text.orEmpty().take(80)
                ChatMessageType.VOICE -> "Message vocal (${(durationMs ?: 0L) / 1000}s)"
                ChatMessageType.IMAGE -> "Photo"
                ChatMessageType.VIDEO -> "Vidéo"
                ChatMessageType.STICKER -> "Sticker"
                ChatMessageType.PACK -> "Pack : ${sharedTitle ?: "Stickers"}"
                ChatMessageType.DOCUMENT -> "Document : ${attachmentName ?: "PDF/Doc"}"
                ChatMessageType.FILE -> "Fichier : ${attachmentName ?: "Pièce jointe"}"
                ChatMessageType.LOCATION -> "Position : ${locationLabel ?: "Localisation"}"
                ChatMessageType.COMMUNITY_SHARE -> "Publication MOH : ${sharedTitle ?: ""}"
                ChatMessageType.CHANNEL_SHARE -> "Chaîne MOH : ${sharedTitle ?: ""}"
            }.take(240)

            val payload = mapOf(
                "chatId" to chat.id,
                "participantUids" to chat.participantUids,
                "senderUid" to uid,
                "senderUsername" to senderProfile.username.take(40),
                "messageType" to messageType.name,
                "text" to text?.take(2000),
                "attachmentBase64" to inlineBase64,
                "attachmentName" to attachmentName?.take(160),
                "attachmentMime" to attachmentMime?.take(100),
                "attachmentChunkCount" to if (chunks.isNotEmpty()) chunks.size.toLong() else null,
                "durationMs" to durationMs,
                "latitude" to latitude,
                "longitude" to longitude,
                "locationLabel" to locationLabel?.take(200),
                "sharedRefId" to sharedRefId?.take(160),
                "sharedTitle" to sharedTitle?.take(120),
                "replyToId" to replyTo?.id,
                "replyToSnippet" to replyTo?.let {
                    if (it.deletedForAll) "Message supprimé" else it.text ?: it.typeEnum().labelFr
                }?.take(200),
                "replyToSender" to replyTo?.senderUsername?.take(40),
                "reactions" to emptyMap<String, String>(),
                "hiddenForUids" to emptyList<String>(),
                "deletedForAll" to false,
                "forwarded" to forwarded,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.document(msgPath).set(payload).await()

            chunks.forEachIndexed { idx, chunkStr ->
                val chunkPayload = mapOf(
                    "participantUids" to chat.participantUids,
                    "senderUid" to uid,
                    "index" to idx.toLong(),
                    "dataBase64" to chunkStr,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.document("$msgPath/chunks/chunk_$idx").set(chunkPayload).await()
            }

            db.collection("dm_chats").document(chat.id).update(
                mapOf(
                    "lastMessagePreview" to previewText,
                    "lastMessageType" to messageType.name,
                    "lastSenderUid" to uid,
                    "deletedByUids" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val peerUid = chat.participantUids.firstOrNull { it != uid }
            if (!peerUid.isNullOrBlank()) {
                sendNotification(
                    recipientUid = peerUid,
                    senderProfile = senderProfile,
                    type = NotificationType.PRIVATE_MESSAGE,
                    title = "Message de ${senderProfile.username}",
                    body = previewText,
                    targetType = NotificationTargetType.DM_CHAT,
                    targetId = chat.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgPath)
            Result.failure(e)
        }
    }

    suspend fun loadDmAttachmentBytes(chatId: String, message: DmMessage): ByteArray? {
        if (!message.attachmentBase64.isNullOrBlank()) {
            return AppMediaCodec.decodeBase64ToBytes(message.attachmentBase64)
        }
        val chunkCount = (message.attachmentChunkCount ?: 0L).toInt()
        if (chunkCount <= 0) return null
        val uid = auth.currentUser?.uid ?: return null
        return try {
            val snap = db.collection("dm_chats").document(chatId)
                .collection("messages").document(message.id)
                .collection("chunks")
                .whereArrayContains("participantUids", uid)
                .get().await()
            val assembled = snap.documents
                .sortedBy { (it.getLong("index") ?: 0L) }
                .joinToString(separator = "") { it.getString("dataBase64").orEmpty() }
            AppMediaCodec.decodeBase64ToBytes(assembled)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "dm_chats/$chatId/messages/${message.id}/chunks")
            null
        }
    }

    suspend fun toggleDmReaction(chatId: String, message: DmMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "dm_chats/$chatId/messages/${message.id}"
        return try {
            val updated = message.reactions.toMutableMap()
            if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
            db.document(path).update("reactions", updated).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDmMessageForMe(chatId: String, message: DmMessage): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "dm_chats/$chatId/messages/${message.id}"
        return try {
            val updated = (message.hiddenForUids + uid).distinct()
            db.document(path).update("hiddenForUids", updated).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDmMessageForAll(chatId: String, message: DmMessage): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (message.senderUid != uid) {
            return Result.failure(IllegalStateException("Seul l'expéditeur peut supprimer pour tous."))
        }
        val path = "dm_chats/$chatId/messages/${message.id}"
        return try {
            db.document(path).update(
                mapOf(
                    "deletedForAll" to true,
                    "text" to "Message supprimé",
                    "attachmentBase64" to null
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversationForMe(chat: DmChat): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "dm_chats/${chat.id}"
        return try {
            val deleted = (chat.deletedByUids + uid).distinct()
            val cleared = chat.clearedAtMillis.toMutableMap().apply {
                put(uid, System.currentTimeMillis())
            }
            db.document(path).update(
                mapOf(
                    "deletedByUids" to deleted,
                    "clearedAtMillis" to cleared,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
