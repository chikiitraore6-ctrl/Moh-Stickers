package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.db.PackWithStickers
import com.example.data.local.repository.StickerRepository
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.ChannelActionType
import com.example.domain.model.ChannelActivityLog
import com.example.domain.model.ChannelInvite
import com.example.domain.model.ChannelPost
import com.example.domain.model.ChannelReaction
import com.example.domain.model.ChannelSubscriber
import com.example.domain.model.ChatMessageType
import com.example.domain.model.MohChannel
import com.example.domain.model.NotificationTargetType
import com.example.domain.model.NotificationType
import com.example.domain.model.PostStickerItem
import com.example.domain.model.PublicProfile
import com.example.domain.model.StickerType
import com.example.domain.model.TeamMessage
import com.example.domain.model.WorkspaceItem
import com.example.domain.model.WorkspaceProject
import com.example.domain.model.WorkspaceStatus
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ChannelWorkspaceRepository(
    private val db: FirebaseFirestore,
    private val localStickerRepository: StickerRepository,
    private val fileStorage: LocalFileStorage,
    private val notifRepo: MessengerAndNotificationRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(
        context: Context,
        localStickerRepository: StickerRepository,
        fileStorage: LocalFileStorage,
        notifRepo: MessengerAndNotificationRepository
    ) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localStickerRepository = localStickerRepository,
        fileStorage = fileStorage,
        notifRepo = notifRepo
    )

    companion object {
        const val MIN_TEAM_MEMBERS = 5
        const val MAX_TEAM_MEMBERS = 10
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Connexion Google requise.")

    // --- CHANNELS DISCOVERY & MANAGEMENT ---

    fun observeChannels(isFounder: Boolean): Flow<List<MohChannel>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) return@flow
        val query = if (isFounder) {
            db.collection("channels")
        } else {
            db.collection("channels").whereEqualTo("suspended", false)
        }
        query.snapshots()
            .map { snap ->
                snap.toObjects(MohChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.subscribersCount }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.LIST, "channels")
                throw error
            }
            .collect { emit(it) }
    }

    fun observeChannel(channelId: String): Flow<MohChannel?> = flow {
        if (channelId.isBlank()) return@flow
        val path = "channels/$channelId"
        db.document(path).snapshots()
            .map { it.toObject(MohChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun createChannel(
        owner: PublicProfile,
        name: String,
        description: String,
        photoBase64: String?
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val cleanName = name.trim()
        if (cleanName.length < 2 || cleanName.length > 60) {
            return Result.failure(IllegalArgumentException("Le nom de la chaîne doit contenir entre 2 et 60 caractères."))
        }
        val channelId = "ch_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val inviteCode = "MOH${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
        val channelPath = "channels/$channelId"
        return try {
            val payload = mapOf(
                "name" to cleanName,
                "description" to description.trim().take(400),
                "photoBase64" to photoBase64,
                "ownerUid" to uid,
                "ownerUsername" to owner.username.take(40),
                "teamMemberUids" to listOf(uid),
                "inviteCode" to inviteCode,
                "subscribersCount" to 0L,
                "postsCount" to 0L,
                "suspended" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(channelPath).set(payload).await()

            val invitePayload = mapOf(
                "inviteCode" to inviteCode,
                "channelId" to channelId,
                "channelName" to cleanName,
                "channelPhotoBase64" to photoBase64,
                "ownerUid" to uid,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("channel_invites").document(inviteCode).set(invitePayload).await()

            appendActivityLog(
                channelId = channelId,
                actor = owner,
                teamUids = listOf(uid),
                action = ChannelActionType.CHANNEL_UPDATED,
                summary = "Chaîne créée par ${owner.username} (équipe 1/${MAX_TEAM_MEMBERS})"
            )
            Result.success(channelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, channelPath)
            Result.failure(e)
        }
    }

    suspend fun updateChannelInfo(
        channel: MohChannel,
        actor: PublicProfile,
        name: String,
        description: String,
        photoBase64: String?
    ): Result<Unit> {
        val cleanName = name.trim()
        if (cleanName.length < 2 || cleanName.length > 60) {
            return Result.failure(IllegalArgumentException("Nom de chaîne invalide (2 à 60 caractères)."))
        }
        val path = "channels/${channel.id}"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "name" to cleanName,
                "description" to description.trim().take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (photoBase64 != null) {
                updates["photoBase64"] = photoBase64
            }
            db.document(path).update(updates).await()
            if (channel.inviteCode.isNotBlank()) {
                val invUpdates = mutableMapOf<String, Any>("channelName" to cleanName)
                if (photoBase64 != null) invUpdates["channelPhotoBase64"] = photoBase64
                runCatching { db.collection("channel_invites").document(channel.inviteCode).update(invUpdates).await() }
            }
            appendActivityLog(
                channelId = channel.id,
                actor = actor,
                teamUids = channel.teamMemberUids,
                action = ChannelActionType.CHANNEL_UPDATED,
                summary = "${actor.username} a mis à jour les informations de la chaîne."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- SUBSCRIBERS ---

    fun observeMyChannelSubscription(channelId: String, userId: String): Flow<ChannelSubscriber?> = flow {
        if (channelId.isBlank() || userId.isBlank()) return@flow
        val path = "channels/$channelId/subscribers/$userId"
        db.document(path).snapshots()
            .map { it.toObject(ChannelSubscriber::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeChannelSubscribers(channelId: String, myUid: String): Flow<List<ChannelSubscriber>> = flow {
        if (channelId.isBlank() || myUid.isBlank()) return@flow
        val path = "channels/$channelId/subscribers"
        db.collection("channels").document(channelId).collection("subscribers")
            .whereArrayContains("teamMemberUids", myUid)
            .snapshots()
            .map { it.toObjects(ChannelSubscriber::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun toggleSubscribeChannel(
        channel: MohChannel,
        myProfile: PublicProfile,
        currentlySubscribed: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val subRef = db.collection("channels").document(channel.id).collection("subscribers").document(uid)
        val chRef = db.collection("channels").document(channel.id)
        return try {
            if (currentlySubscribed) {
                subRef.delete().await()
                chRef.update(mapOf("subscribersCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())).await()
            } else {
                val payload = mapOf(
                    "channelId" to channel.id,
                    "userId" to uid,
                    "username" to myProfile.username.take(40),
                    "avatarBase64" to myProfile.avatarBase64,
                    "teamMemberUids" to channel.teamMemberUids,
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                subRef.set(payload).await()
                chRef.update(mapOf("subscribersCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "channels/${channel.id}/subscribers/$uid")
            Result.failure(e)
        }
    }

    suspend fun toggleSubscriberNotifications(channelId: String, enabled: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "channels/$channelId/subscribers/$uid"
        return try {
            db.document(path).update("notificationsEnabled", enabled).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeSubscriberAsTeam(channel: MohChannel, targetSubscriberUid: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("channels").document(channel.id).collection("subscribers")
                .document(targetSubscriberUid).delete().await()
            db.collection("channels").document(channel.id).update(
                mapOf("subscribersCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "channels/${channel.id}/subscribers/$targetSubscriberUid")
            Result.failure(e)
        }
    }

    // --- PRIVATE ADMIN TEAM (MIN 5 / MAX 10, INVITE LINK, OWNER-ONLY REMOVAL & TRANSFER) ---

    suspend fun joinTeamViaInvite(rawInviteCodeOrLink: String, myProfile: PublicProfile): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val code = rawInviteCodeOrLink.trim()
            .substringAfter("mohsticker://invite/", missingDelimiterValue = rawInviteCodeOrLink.trim())
            .substringBefore("?")
            .trim()
        if (code.isBlank()) return Result.failure(IllegalArgumentException("Code d'invitation invalide."))
        return try {
            val inviteSnap = db.collection("channel_invites").document(code).get().await()
            val invite = inviteSnap.toObject(ChannelInvite::class.java)
                ?: return Result.failure(IllegalStateException("Invitation introuvable ou expirée."))
            if (!invite.active) {
                return Result.failure(IllegalStateException("Cette invitation a été désactivée."))
            }

            val chRef = db.collection("channels").document(invite.channelId)
            val channel = chRef.get().await().toObject(MohChannel::class.java)
                ?: return Result.failure(IllegalStateException("Chaîne introuvable."))

            if (uid in channel.teamMemberUids) {
                return Result.success(channel.id)
            }
            if (channel.teamMemberUids.size >= MAX_TEAM_MEMBERS) {
                return Result.failure(IllegalStateException("Équipe complète : la limite maximale de $MAX_TEAM_MEMBERS administrateurs est atteinte."))
            }

            val updatedTeam = (channel.teamMemberUids + uid).distinct()
            chRef.update(
                mapOf(
                    "teamMemberUids" to updatedTeam,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            propagateTeamMembershipToSubcollections(channel.id, updatedTeam)

            appendActivityLog(
                channelId = channel.id,
                actor = myProfile,
                teamUids = updatedTeam,
                action = ChannelActionType.MEMBER_JOINED,
                summary = "${myProfile.username} a rejoint l'équipe (${updatedTeam.size}/$MAX_TEAM_MEMBERS)."
            )

            notifRepo.sendNotification(
                recipientUid = channel.ownerUid,
                senderProfile = myProfile,
                type = NotificationType.TEAM_INVITE,
                title = "Nouvel administrateur",
                body = "${myProfile.username} a rejoint l'équipe de « ${channel.name} ».",
                targetType = NotificationTargetType.CHANNEL,
                targetId = channel.id
            )
            Result.success(channel.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "channel_invites/$code")
            Result.failure(e)
        }
    }

    suspend fun removeTeamMemberAsOwner(
        channel: MohChannel,
        owner: PublicProfile,
        targetMemberUid: String,
        targetMemberUsername: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (channel.ownerUid != uid) {
            return Result.failure(IllegalAccessException("Seul le propriétaire de la chaîne peut retirer un administrateur."))
        }
        if (targetMemberUid == channel.ownerUid) {
            return Result.failure(IllegalArgumentException("Transférez d'abord la propriété avant de quitter l'équipe."))
        }
        if (channel.teamMemberUids.size >= MIN_TEAM_MEMBERS && channel.teamMemberUids.size - 1 < MIN_TEAM_MEMBERS) {
            return Result.failure(IllegalStateException("Impossible de descendre sous le minimum requis de $MIN_TEAM_MEMBERS administrateurs."))
        }
        val updatedTeam = channel.teamMemberUids.filter { it != targetMemberUid }
        return try {
            db.collection("channels").document(channel.id).update(
                mapOf("teamMemberUids" to updatedTeam, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            propagateTeamMembershipToSubcollections(channel.id, updatedTeam)
            appendActivityLog(
                channelId = channel.id,
                actor = owner,
                teamUids = updatedTeam,
                action = ChannelActionType.MEMBER_REMOVED,
                summary = "$targetMemberUsername a été retiré de l'équipe par ${owner.username}."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channels/${channel.id}")
            Result.failure(e)
        }
    }

    suspend fun leaveTeam(channel: MohChannel, member: PublicProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (channel.ownerUid == uid) {
            return Result.failure(IllegalStateException("Le propriétaire doit transférer la chaîne avant de quitter l'équipe."))
        }
        val updatedTeam = channel.teamMemberUids.filter { it != uid }
        return try {
            appendActivityLog(
                channelId = channel.id,
                actor = member,
                teamUids = updatedTeam,
                action = ChannelActionType.MEMBER_LEFT,
                summary = "${member.username} a quitté l'équipe."
            )
            propagateTeamMembershipToSubcollections(channel.id, updatedTeam)
            db.collection("channels").document(channel.id).update(
                mapOf("teamMemberUids" to updatedTeam, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channels/${channel.id}")
            Result.failure(e)
        }
    }

    suspend fun transferChannelOwnership(
        channel: MohChannel,
        currentOwner: PublicProfile,
        newOwnerProfile: PublicProfile
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (channel.ownerUid != uid) {
            return Result.failure(IllegalAccessException("Seul le propriétaire actuel peut transférer la chaîne."))
        }
        if (newOwnerProfile.userId !in channel.teamMemberUids || newOwnerProfile.userId == uid) {
            return Result.failure(IllegalArgumentException("Sélectionnez un membre actuel de l'équipe."))
        }
        val path = "channels/${channel.id}"
        return try {
            db.document(path).update(
                mapOf(
                    "ownerUid" to newOwnerProfile.userId,
                    "ownerUsername" to newOwnerProfile.username.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendActivityLog(
                channelId = channel.id,
                actor = currentOwner,
                teamUids = channel.teamMemberUids,
                action = ChannelActionType.OWNERSHIP_TRANSFERRED,
                summary = "Propriété transférée à ${newOwnerProfile.username} (équipe et historique conservés)."
            )
            notifRepo.sendNotification(
                recipientUid = newOwnerProfile.userId,
                senderProfile = currentOwner,
                type = NotificationType.TEAM_INVITE,
                title = "Propriété transférée",
                body = "${currentOwner.username} vous a transféré la chaîne « ${channel.name} ».",
                targetType = NotificationTargetType.CHANNEL,
                targetId = channel.id
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchTeamMemberProfiles(uids: List<String>): List<PublicProfile> {
        if (uids.isEmpty()) return emptyList()
        return uids.mapNotNull { uid ->
            runCatching {
                db.collection("public_profiles").document(uid).get().await()
                    .toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
        }
    }

    private suspend fun propagateTeamMembershipToSubcollections(channelId: String, updatedTeam: List<String>) {
        val chRef = db.collection("channels").document(channelId)
        val targets = listOf("workspace_projects", "team_messages", "activity_logs", "subscribers")
        targets.forEach { sub ->
            runCatching {
                val docs = chRef.collection(sub).get().await()
                val batch = db.batch()
                docs.documents.forEach { d ->
                    batch.update(d.reference, "teamMemberUids", updatedTeam)
                }
                batch.commit().await()
                if (sub == "workspace_projects") {
                    docs.documents.forEach { projDoc ->
                        val items = projDoc.reference.collection("items").get().await()
                        val itemBatch = db.batch()
                        items.documents.forEach { itemDoc ->
                            itemBatch.update(itemDoc.reference, "teamMemberUids", updatedTeam)
                        }
                        itemBatch.commit().await()
                    }
                }
            }
        }
    }

    // --- CHANNEL POSTS & EMOJI REACTIONS ONLY (NO COMMENTS) ---

    fun observeChannelPosts(channelId: String): Flow<List<ChannelPost>> = flow {
        if (channelId.isBlank()) return@flow
        val path = "channels/$channelId/posts"
        db.collection("channels").document(channelId).collection("posts")
            .whereEqualTo("channelId", channelId)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChannelPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMyReactionOnChannelPost(channelId: String, postId: String, myUid: String): Flow<ChannelReaction?> = flow {
        if (channelId.isBlank() || postId.isBlank() || myUid.isBlank()) return@flow
        val path = "channels/$channelId/posts/$postId/reactions/$myUid"
        db.document(path).snapshots()
            .map { it.toObject(ChannelReaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun publishLocalPackToChannel(
        channel: MohChannel,
        author: PublicProfile,
        packWithStickers: PackWithStickers,
        title: String,
        description: String,
        collective: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (packWithStickers.stickers.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ce pack est vide."))
        }
        val postId = "cp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val postPath = "channels/${channel.id}/posts/$postId"
        return try {
            val coverB64 = withContext(Dispatchers.IO) {
                val trayFile = packWithStickers.pack.trayIconPath?.let { File(it) }?.takeIf { it.exists() }
                if (trayFile != null) {
                    AppMediaCodec.decodeBase64ToBitmap(AppMediaCodec.encodeFileBase64(trayFile))?.let {
                        val enc = AppMediaCodec.encodeCoverBitmapBase64(it)
                        it.recycle()
                        enc
                    }
                } else null
            }

            val cleanTitle = title.trim().ifBlank { packWithStickers.pack.name }.take(80)
            val payload = mapOf(
                "channelId" to channel.id,
                "channelName" to channel.name.take(60),
                "authorUid" to uid,
                "authorUsername" to author.username.take(40),
                "title" to cleanTitle,
                "description" to description.trim().take(500),
                "coverBase64" to coverB64,
                "stickerCount" to packWithStickers.stickers.size.toLong().coerceAtMost(30L),
                "collective" to collective,
                "reactionCounts" to emptyMap<String, Long>(),
                "sharesCount" to 0L,
                "importsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(postPath).set(payload).await()

            withContext(Dispatchers.IO) {
                packWithStickers.stickers.take(30).forEachIndexed { idx, st ->
                    val f = File(st.filePath)
                    val b64 = AppMediaCodec.encodeFileBase64(f) ?: return@forEachIndexed
                    if (b64.length > 740_000) return@forEachIndexed
                    val audioB64 = st.audioPath?.let { File(it) }?.let { af ->
                        AppMediaCodec.encodeFileBase64(af)?.takeIf { it.length <= 340_000 }
                    }
                    val stickerPayload = mapOf(
                        "authorUid" to uid,
                        "fileName" to f.name.take(100),
                        "stickerType" to st.type.name,
                        "stickerBase64" to b64,
                        "audioBase64" to audioB64,
                        "orderIndex" to idx.toLong(),
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    db.document("$postPath/stickers/st_$idx").set(stickerPayload).await()
                }
            }

            db.collection("channels").document(channel.id).update(
                mapOf("postsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()

            appendActivityLog(
                channelId = channel.id,
                actor = author,
                teamUids = channel.teamMemberUids,
                action = ChannelActionType.POST_CREATED,
                summary = "${author.username} a publié le pack « $cleanTitle »."
            )

            notifyChannelSubscribers(channel, author, cleanTitle, postId)
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, postPath)
            Result.failure(e)
        }
    }

    suspend fun editChannelPost(
        channel: MohChannel,
        actor: PublicProfile,
        postId: String,
        title: String,
        description: String,
        collective: Boolean
    ): Result<Unit> {
        val path = "channels/${channel.id}/posts/$postId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "title" to title.trim().take(80),
                    "description" to description.trim().take(500),
                    "collective" to collective,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendActivityLog(
                channelId = channel.id,
                actor = actor,
                teamUids = channel.teamMemberUids,
                action = ChannelActionType.POST_EDITED,
                summary = "${actor.username} a modifié « ${title.trim().take(60)} »."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChannelPost(channel: MohChannel, actor: PublicProfile, post: ChannelPost): Result<Unit> {
        val path = "channels/${channel.id}/posts/${post.id}"
        return try {
            requireUserId()
            db.document(path).delete().await()
            db.collection("channels").document(channel.id).update(
                mapOf("postsCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            appendActivityLog(
                channelId = channel.id,
                actor = actor,
                teamUids = channel.teamMemberUids,
                action = ChannelActionType.POST_DELETED,
                summary = "${actor.username} a supprimé la publication « ${post.title} »."
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleChannelPostReaction(
        channel: MohChannel,
        post: ChannelPost,
        myProfile: PublicProfile,
        emoji: String,
        currentReaction: ChannelReaction?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val reactPath = "channels/${channel.id}/posts/${post.id}/reactions/$uid"
        val postPath = "channels/${channel.id}/posts/${post.id}"
        return try {
            val counts = post.reactionCounts.toMutableMap()
            val prevEmoji = currentReaction?.emoji
            if (prevEmoji == emoji) {
                db.document(reactPath).delete().await()
                val next = ((counts[emoji] ?: 1L) - 1L).coerceAtLeast(0L)
                if (next == 0L) counts.remove(emoji) else counts[emoji] = next
            } else {
                if (!prevEmoji.isNullOrBlank()) {
                    val dec = ((counts[prevEmoji] ?: 1L) - 1L).coerceAtLeast(0L)
                    if (dec == 0L) counts.remove(prevEmoji) else counts[prevEmoji] = dec
                }
                db.document(reactPath).set(
                    mapOf(
                        "userId" to uid,
                        "emoji" to emoji,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                counts[emoji] = (counts[emoji] ?: 0L) + 1L

                notifRepo.sendNotification(
                    recipientUid = post.authorUid,
                    senderProfile = myProfile,
                    type = NotificationType.CHANNEL_REACTION,
                    title = "Réaction dans ${channel.name}",
                    body = "${myProfile.username} a réagi $emoji à « ${post.title} ».",
                    targetType = NotificationTargetType.CHANNEL_POST,
                    targetId = channel.id,
                    secondaryId = post.id
                )
            }
            db.document(postPath).update(
                mapOf(
                    "reactionCounts" to counts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, reactPath)
            Result.failure(e)
        }
    }

    suspend fun fetchChannelPostStickers(channelId: String, postId: String): List<PostStickerItem> {
        val path = "channels/$channelId/posts/$postId/stickers"
        return try {
            db.document("channels/$channelId/posts/$postId").collection("stickers")
                .get().await()
                .toObjects(PostStickerItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.orderIndex }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun importChannelPostToLocalLibrary(post: ChannelPost): Result<String> {
        return try {
            val items = fetchChannelPostStickers(post.channelId, post.id)
            if (items.isEmpty()) {
                return Result.failure(IllegalStateException("Aucun sticker disponible dans cette publication."))
            }
            val coverBmp = AppMediaCodec.decodeBase64ToBitmap(post.coverBase64)
            val createdPack = localStickerRepository.createPack(
                name = post.title,
                author = post.channelName.ifBlank { post.authorUsername },
                coverBitmap = coverBmp,
                sourceOrigin = "MOH_CHANNEL"
            )
            coverBmp?.recycle()

            withContext(Dispatchers.IO) {
                items.forEach { item ->
                    val bytes = AppMediaCodec.decodeBase64ToBytes(item.stickerBase64) ?: return@forEach
                    val tmpSticker = fileStorage.createTempFile("ch_st", "webp")
                    tmpSticker.writeBytes(bytes)
                    val tmpAudio = item.audioBase64?.let { aB64 ->
                        AppMediaCodec.decodeBase64ToBytes(aB64)?.let { aBytes ->
                            fileStorage.createTempFile("ch_aud", "m4a").apply { writeBytes(aBytes) }
                        }
                    }
                    val type = StickerType.entries.firstOrNull { it.name == item.stickerType } ?: StickerType.STATIC
                    localStickerRepository.addStickerToPack(
                        packId = createdPack.id,
                        stickerFile = tmpSticker,
                        sourceOriginalFile = tmpSticker,
                        audioFile = tmpAudio,
                        type = type,
                        historyMessage = "Importé depuis la chaîne ${post.channelName}"
                    )
                    tmpSticker.delete()
                    tmpAudio?.delete()
                }
            }

            runCatching {
                db.document("channels/${post.channelId}/posts/${post.id}").update(
                    mapOf("importsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(createdPack.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "channels/${post.channelId}/posts/${post.id}")
            Result.failure(e)
        }
    }

    suspend fun recordChannelPostShare(channelId: String, postId: String) {
        runCatching {
            db.document("channels/$channelId/posts/$postId").update(
                mapOf("sharesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    // --- ACTIVITY LOGS ---

    fun observeActivityLogs(channelId: String, myUid: String): Flow<List<ChannelActivityLog>> = flow {
        if (channelId.isBlank() || myUid.isBlank()) return@flow
        val path = "channels/$channelId/activity_logs"
        db.collection("channels").document(channelId).collection("activity_logs")
            .whereArrayContains("teamMemberUids", myUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChannelActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    private suspend fun appendActivityLog(
        channelId: String,
        actor: PublicProfile,
        teamUids: List<String>,
        action: ChannelActionType,
        summary: String
    ) {
        val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "channels/$channelId/activity_logs/$logId"
        runCatching {
            db.document(path).set(
                mapOf(
                    "channelId" to channelId,
                    "actorUid" to actor.userId,
                    "actorUsername" to actor.username.take(40),
                    "teamMemberUids" to teamUids,
                    "actionType" to action.name,
                    "summary" to summary.take(240),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun notifyChannelSubscribers(
        channel: MohChannel,
        actor: PublicProfile,
        postTitle: String,
        postId: String
    ) {
        runCatching {
            val subs = db.collection("channels").document(channel.id).collection("subscribers")
                .whereArrayContains("teamMemberUids", actor.userId)
                .get().await()
                .toObjects(ChannelSubscriber::class.java)
            subs.filter { it.notificationsEnabled && it.userId != actor.userId }.take(40).forEach { sub ->
                notifRepo.sendNotification(
                    recipientUid = sub.userId,
                    senderProfile = actor,
                    type = NotificationType.CHANNEL_POST,
                    title = "Nouveau dans ${channel.name}",
                    body = "Nouveau pack publié : « $postTitle »",
                    targetType = NotificationTargetType.CHANNEL_POST,
                    targetId = channel.id,
                    secondaryId = postId
                )
            }
        }
    }

    // --- MOH WORKSPACE (INTEGRATED PER-CHANNEL PRIVATE ADMIN WORKSPACE) ---

    fun observeWorkspaceProjects(channelId: String, myUid: String): Flow<List<WorkspaceProject>> = flow {
        if (channelId.isBlank() || myUid.isBlank()) return@flow
        val path = "channels/$channelId/workspace_projects"
        db.collection("channels").document(channelId).collection("workspace_projects")
            .whereArrayContains("teamMemberUids", myUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WorkspaceProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun createWorkspaceProject(
        channel: MohChannel,
        lead: PublicProfile,
        title: String,
        description: String,
        collective: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Titre requis."))
        val projId = "wp_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "channels/${channel.id}/workspace_projects/$projId"
        return try {
            val payload = mapOf(
                "channelId" to channel.id,
                "title" to cleanTitle.take(80),
                "description" to description.trim().take(400),
                "collective" to collective,
                "leadUid" to uid,
                "leadUsername" to lead.username.take(40),
                "teamMemberUids" to channel.teamMemberUids,
                "status" to WorkspaceStatus.DRAFT.name,
                "stickersCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.document(path).set(payload).await()
            Result.success(projId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWorkspaceProjectStatus(channelId: String, project: WorkspaceProject, status: WorkspaceStatus): Result<Unit> {
        val path = "channels/$channelId/workspace_projects/${project.id}"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("status" to status.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeWorkspaceItems(channelId: String, projectId: String, myUid: String): Flow<List<WorkspaceItem>> = flow {
        if (channelId.isBlank() || projectId.isBlank() || myUid.isBlank()) return@flow
        val path = "channels/$channelId/workspace_projects/$projectId/items"
        db.collection("channels").document(channelId)
            .collection("workspace_projects").document(projectId)
            .collection("items")
            .whereArrayContains("teamMemberUids", myUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WorkspaceItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.orderIndex }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == myUid) handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun addWorkspaceItem(
        channel: MohChannel,
        project: WorkspaceProject,
        contributor: PublicProfile,
        itemType: String,
        fileName: String,
        note: String?,
        payloadBase64: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (!project.collective && project.leadUid != uid) {
            return Result.failure(IllegalAccessException("Projet individuel réservé à ${project.leadUsername}."))
        }
        val itemId = "wi_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "channels/${channel.id}/workspace_projects/${project.id}/items/$itemId"
        return try {
            val payload = mapOf(
                "projectId" to project.id,
                "contributorUid" to uid,
                "contributorUsername" to contributor.username.take(40),
                "teamMemberUids" to channel.teamMemberUids,
                "itemType" to itemType,
                "fileName" to fileName.trim().take(120),
                "note" to note?.trim()?.take(500),
                "payloadBase64" to payloadBase64?.takeIf { it.length <= 740_000 },
                "orderIndex" to project.stickersCount,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(path).set(payload).await()

            val projUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (itemType == "STICKER") {
                projUpdates["stickersCount"] = FieldValue.increment(1L)
                if (project.coverBase64 == null && payloadBase64 != null) {
                    val bmp = AppMediaCodec.decodeBase64ToBitmap(payloadBase64)
                    if (bmp != null) {
                        projUpdates["coverBase64"] = AppMediaCodec.encodeCoverBitmapBase64(bmp)
                        bmp.recycle()
                    }
                }
            }
            db.document("channels/${channel.id}/workspace_projects/${project.id}").update(projUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkspaceItem(channelId: String, projectId: String, item: WorkspaceItem): Result<Unit> {
        val path = "channels/$channelId/workspace_projects/$projectId/items/${item.id}"
        return try {
            requireUserId()
            db.document(path).delete().await()
            if (item.itemType == "STICKER") {
                db.document("channels/$channelId/workspace_projects/$projectId").update(
                    mapOf("stickersCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun publishWorkspaceProjectToChannel(
        channel: MohChannel,
        project: WorkspaceProject,
        items: List<WorkspaceItem>,
        actor: PublicProfile
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val stickerItems = items.filter { it.itemType == "STICKER" && !it.payloadBase64.isNullOrBlank() }
        if (stickerItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ajoutez au moins 1 sticker au projet Workspace avant publication."))
        }
        val postId = "cp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val postPath = "channels/${channel.id}/posts/$postId"
        return try {
            val payload = mapOf(
                "channelId" to channel.id,
                "channelName" to channel.name.take(60),
                "authorUid" to uid,
                "authorUsername" to actor.username.take(40),
                "title" to project.title.take(80),
                "description" to project.description.orEmpty().take(500),
                "coverBase64" to project.coverBase64,
                "stickerCount" to stickerItems.size.toLong().coerceAtMost(30L),
                "collective" to project.collective,
                "workspaceProjectId" to project.id,
                "reactionCounts" to emptyMap<String, Long>(),
                "sharesCount" to 0L,
                "importsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(postPath).set(payload).await()

            stickerItems.take(30).forEachIndexed { idx, wi ->
                val stickerPayload = mapOf(
                    "authorUid" to uid,
                    "fileName" to wi.fileName.take(100),
                    "stickerType" to StickerType.STATIC.name,
                    "stickerBase64" to wi.payloadBase64.orEmpty(),
                    "orderIndex" to idx.toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                db.document("$postPath/stickers/st_$idx").set(stickerPayload).await()
            }

            db.document("channels/${channel.id}/workspace_projects/${project.id}").update(
                mapOf("status" to WorkspaceStatus.PUBLISHED.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("channels").document(channel.id).update(
                mapOf("postsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()

            appendActivityLog(
                channelId = channel.id,
                actor = actor,
                teamUids = channel.teamMemberUids,
                action = ChannelActionType.WORKSPACE_PUBLISHED,
                summary = "${actor.username} a publié le projet Workspace « ${project.title} »."
            )
            notifyChannelSubscribers(channel, actor, project.title, postId)
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, postPath)
            Result.failure(e)
        }
    }

    // --- PRIVATE CHANNEL TEAM ADMIN CHAT (WHATSAPP-STYLE COLLECTIVE GROUP) ---

    fun observeTeamMessages(channelId: String, myUid: String): Flow<List<TeamMessage>> = flow {
        if (channelId.isBlank() || myUid.isBlank()) return@flow
        val path = "channels/$channelId/team_messages"
        db.collection("channels").document(channelId).collection("team_messages")
            .whereArrayContains("teamMemberUids", myUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TeamMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun sendTeamMessage(
        channel: MohChannel,
        sender: PublicProfile,
        messageType: ChatMessageType,
        text: String? = null,
        attachmentBase64: String? = null,
        attachmentName: String? = null,
        attachmentMime: String? = null,
        durationMs: Long? = null,
        sharedRefId: String? = null,
        sharedTitle: String? = null,
        replyTo: TeamMessage? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (!attachmentBase64.isNullOrBlank() && attachmentBase64.length > 840_000) {
            return Result.failure(IllegalArgumentException("Pièce jointe trop volumineuse pour le chat d'équipe (max ~600 Ko)."))
        }
        val msgId = "tm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "channels/${channel.id}/team_messages/$msgId"
        return try {
            val payload = mapOf(
                "channelId" to channel.id,
                "senderUid" to uid,
                "senderUsername" to sender.username.take(40),
                "senderAvatarBase64" to sender.avatarBase64,
                "teamMemberUids" to channel.teamMemberUids,
                "messageType" to messageType.name,
                "text" to text?.take(2000),
                "attachmentBase64" to attachmentBase64,
                "attachmentName" to attachmentName?.take(160),
                "attachmentMime" to attachmentMime?.take(100),
                "durationMs" to durationMs,
                "sharedRefId" to sharedRefId?.take(160),
                "sharedTitle" to sharedTitle?.take(120),
                "replyToId" to replyTo?.id,
                "replyToSnippet" to replyTo?.let {
                    if (it.deletedForAll) "Message supprimé" else it.text ?: it.typeEnum().labelFr
                }?.take(200),
                "replyToSender" to replyTo?.senderUsername?.take(40),
                "reactions" to emptyMap<String, String>(),
                "deletedForAll" to false,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(path).set(payload).await()

            val preview = text?.take(80) ?: messageType.labelFr
            channel.teamMemberUids.filter { it != uid }.forEach { memberUid ->
                notifRepo.sendNotification(
                    recipientUid = memberUid,
                    senderProfile = sender,
                    type = NotificationType.TEAM_CHAT_MESSAGE,
                    title = "Équipe ${channel.name}",
                    body = "${sender.username} : $preview",
                    targetType = NotificationTargetType.TEAM_CHAT,
                    targetId = channel.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTeamMessageReaction(channelId: String, message: TeamMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "channels/$channelId/team_messages/${message.id}"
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

    suspend fun deleteTeamMessageForAll(channelId: String, message: TeamMessage): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (message.senderUid != uid) {
            return Result.failure(IllegalStateException("Seul l'expéditeur peut supprimer ce message."))
        }
        val path = "channels/$channelId/team_messages/${message.id}"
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
}
