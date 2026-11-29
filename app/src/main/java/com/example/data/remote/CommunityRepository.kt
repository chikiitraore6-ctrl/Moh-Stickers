package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.db.PackWithStickers
import com.example.data.local.repository.StickerRepository
import com.example.data.local.storage.LocalFileStorage
import com.example.domain.model.CommunityPost
import com.example.domain.model.FollowEdge
import com.example.domain.model.FollowerEdge
import com.example.domain.model.ModerationReport
import com.example.domain.model.NotificationTargetType
import com.example.domain.model.NotificationType
import com.example.domain.model.PostComment
import com.example.domain.model.PostLike
import com.example.domain.model.PostStickerItem
import com.example.domain.model.PrivateAccount
import com.example.domain.model.PublicProfile
import com.example.domain.model.ReportReason
import com.example.domain.model.ReportStatus
import com.example.domain.model.ReportTargetType
import com.example.domain.model.SavedPost
import com.example.domain.model.StickerType
import com.example.engine.AppMediaCodec
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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

class CommunityRepository(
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

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Connexion Google requise.")

    private fun sanitizeUsernameSlug(raw: String): String =
        raw.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "")

    // --- ACCOUNT BOOTSTRAP (SEPARATING GOOGLE ACCOUNT PII FROM PUBLIC PROFILE) ---

    suspend fun ensureAccountAndProfile(user: FirebaseUser): Result<PublicProfile> {
        val uid = user.uid
        val privPath = "users/$uid/private/account"
        val pubPath = "public_profiles/$uid"
        return try {
            val privRef = db.document(privPath)
            val privSnap = privRef.get().await()
            val email = user.email.orEmpty().take(200)
            val gName = user.displayName.orEmpty().ifBlank { "Créateur MOH" }.take(120)
            if (!privSnap.exists()) {
                privRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "googleDisplayName" to gName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                privRef.update(
                    mapOf(
                        "email" to email,
                        "googleDisplayName" to gName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val pubRef = db.document(pubPath)
            val pubSnap = pubRef.get().await()
            if (pubSnap.exists()) {
                val existing = pubSnap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }

            // Generate a clean unique public pseudo (never exposing email)
            val baseRaw = user.displayName?.trim()?.takeIf { it.length >= 3 } ?: "Createur_${uid.take(5)}"
            val baseSlug = sanitizeUsernameSlug(baseRaw).ifBlank { "createur" }.take(20)
            var candidateSlug = if (baseSlug.length >= 3) baseSlug else "moh_$baseSlug"
            var candidateDisplay = baseRaw.take(24).ifBlank { candidateSlug }

            val claimRef = db.collection("usernames").document(candidateSlug)
            val existingClaim = claimRef.get().await()
            if (existingClaim.exists() && existingClaim.getString("userId") != uid) {
                val suffix = uid.take(4).lowercase()
                candidateSlug = "${candidateSlug.take(22)}_$suffix"
                candidateDisplay = "${candidateDisplay.take(22)}_$suffix"
            }

            db.collection("usernames").document(candidateSlug).set(
                mapOf(
                    "userId" to uid,
                    "username" to candidateDisplay.take(30),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val newProfileMap = mapOf(
                "userId" to uid,
                "username" to candidateDisplay.take(30),
                "usernameLower" to candidateSlug,
                "bio" to "Créateur de stickers sur MOH STICKER MAKER",
                "verified" to false,
                "verificationRequested" to false,
                "followersCount" to 0L,
                "followingCount" to 0L,
                "postsCount" to 0L,
                "packsCount" to 0L,
                "suspended" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            pubRef.set(newProfileMap).await()
            val created = pubRef.get().await().toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: PublicProfile(userId = uid, username = candidateDisplay, usernameLower = candidateSlug)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, pubPath)
            Result.failure(e)
        }
    }

    fun observePrivateAccount(userId: String): Flow<PrivateAccount?> = flow {
        if (userId.isBlank()) return@flow
        val path = "users/$userId/private/account"
        db.document(path).snapshots()
            .map { it.toObject(PrivateAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMyProfile(userId: String): Flow<PublicProfile?> = flow {
        if (userId.isBlank()) return@flow
        val path = "public_profiles/$userId"
        db.document(path).snapshots()
            .map { it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
            .collect { emit(it) }
    }

    fun observePublicProfiles(isFounder: Boolean): Flow<List<PublicProfile>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) return@flow
        val baseQuery = if (isFounder) {
            db.collection("public_profiles")
        } else {
            db.collection("public_profiles").whereEqualTo("suspended", false)
        }
        baseQuery.snapshots()
            .map { snap ->
                snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.followersCount }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.LIST, "public_profiles")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun updatePublicProfile(
        current: PublicProfile,
        newUsername: String,
        newBio: String,
        newAvatarBase64: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val trimmedName = newUsername.trim()
        if (trimmedName.length < 3 || trimmedName.length > 30) {
            return Result.failure(IllegalArgumentException("Le pseudo doit contenir entre 3 et 30 caractères."))
        }
        val newSlug = sanitizeUsernameSlug(trimmedName)
        if (newSlug.length < 3) {
            return Result.failure(IllegalArgumentException("Le pseudo doit contenir au moins 3 lettres ou chiffres."))
        }
        return try {
            if (newSlug != current.usernameLower) {
                val targetClaim = db.collection("usernames").document(newSlug).get().await()
                if (targetClaim.exists() && targetClaim.getString("userId") != uid) {
                    return Result.failure(IllegalStateException("Ce pseudo est déjà utilisé par un autre créateur."))
                }
                if (current.usernameLower.isNotBlank()) {
                    runCatching { db.collection("usernames").document(current.usernameLower).delete().await() }
                }
                db.collection("usernames").document(newSlug).set(
                    mapOf(
                        "userId" to uid,
                        "username" to trimmedName,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val updates = mutableMapOf<String, Any>(
                "username" to trimmedName,
                "usernameLower" to newSlug,
                "bio" to newBio.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newAvatarBase64 != null) {
                updates["avatarBase64"] = newAvatarBase64
            }
            db.collection("public_profiles").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun requestVerificationBadge(note: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        return try {
            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "verificationRequested" to true,
                    "verificationNote" to note.trim().take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    // --- FOLLOWS ---

    fun observeFollowing(userId: String): Flow<List<FollowEdge>> = flow {
        if (userId.isBlank()) return@flow
        db.collection("users").document(userId).collection("following")
            .snapshots()
            .map { it.toObjects(FollowEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/following")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun observeFollowersOnce(targetUid: String): List<FollowerEdge> = try {
        db.collection("public_profiles").document(targetUid).collection("followers")
            .get().await()
            .toObjects(FollowerEdge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "public_profiles/$targetUid/followers")
        emptyList()
    }

    suspend fun toggleFollow(myProfile: PublicProfile, target: PublicProfile, currentlyFollowing: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (target.userId == uid) return Result.failure(IllegalArgumentException("Action impossible sur votre propre profil."))
        val followingRef = db.collection("users").document(uid).collection("following").document(target.userId)
        val followerRef = db.collection("public_profiles").document(target.userId).collection("followers").document(uid)
        return try {
            if (currentlyFollowing) {
                followingRef.delete().await()
                followerRef.delete().await()
                db.collection("public_profiles").document(target.userId).update(
                    mapOf("followersCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                db.collection("public_profiles").document(uid).update(
                    mapOf("followingCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            } else {
                followingRef.set(
                    mapOf(
                        "userId" to uid,
                        "targetUserId" to target.userId,
                        "targetUsername" to target.username.take(40),
                        "targetAvatarBase64" to target.avatarBase64,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                ).await()
                followerRef.set(
                    mapOf(
                        "followerUid" to uid,
                        "followerUsername" to myProfile.username.take(40),
                        "followerAvatarBase64" to myProfile.avatarBase64,
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                ).await()
                db.collection("public_profiles").document(target.userId).update(
                    mapOf("followersCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                db.collection("public_profiles").document(uid).update(
                    mapOf("followingCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                notifRepo.sendNotification(
                    recipientUid = target.userId,
                    senderProfile = myProfile,
                    type = NotificationType.NEW_FOLLOWER,
                    title = "Nouvel abonné",
                    body = "${myProfile.username} s'est abonné à votre profil.",
                    targetType = NotificationTargetType.PROFILE,
                    targetId = uid
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "public_profiles/${target.userId}/followers")
            Result.failure(e)
        }
    }

    // --- COMMUNITY POSTS & PACK PUBLISHING ---

    fun observePublishedPosts(): Flow<List<CommunityPost>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) return@flow
        db.collection("community_posts")
            .whereEqualTo("published", true)
            .whereEqualTo("removedByAdmin", false)
            .snapshots()
            .map { snap ->
                snap.toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.LIST, "community_posts")
                throw error
            }
            .collect { emit(it) }
    }

    fun observeMyPosts(userId: String): Flow<List<CommunityPost>> = flow {
        if (userId.isBlank()) return@flow
        db.collection("community_posts")
            .whereEqualTo("authorUid", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(CommunityPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.LIST, "community_posts")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun publishLocalPackToCommunity(
        author: PublicProfile,
        packWithStickers: PackWithStickers,
        title: String,
        description: String,
        category: String,
        hashtags: List<String>,
        followersToNotify: List<FollowerEdge>
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (packWithStickers.stickers.isEmpty()) {
            return Result.failure(IllegalArgumentException("Ajoutez au moins 1 sticker au pack avant publication."))
        }
        val postId = "post_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val postPath = "community_posts/$postId"
        return try {
            val coverBase64 = withContext(Dispatchers.IO) {
                val trayFile = packWithStickers.pack.trayIconPath?.let { File(it) }?.takeIf { it.exists() }
                if (trayFile != null) {
                    AppMediaCodec.decodeBase64ToBitmap(AppMediaCodec.encodeFileBase64(trayFile))?.let {
                        val enc = AppMediaCodec.encodeCoverBitmapBase64(it)
                        it.recycle()
                        enc
                    }
                } else null
            }

            val cleanTags = hashtags
                .map { it.trim().removePrefix("#").lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(10)

            val hasAnimated = packWithStickers.stickers.any { it.type.isAnimatedVisual }
            val hasSound = packWithStickers.stickers.any { it.type == StickerType.SOUND_CLIP }
            val typeSummary = buildList {
                add(if (hasAnimated) "Animé" else "Statique")
                if (hasSound) add("Sonore")
            }.joinToString(" • ")

            val postPayload = mapOf(
                "authorUid" to uid,
                "authorUsername" to author.username.take(30),
                "authorAvatarBase64" to author.avatarBase64,
                "authorVerified" to author.verified,
                "localPackId" to packWithStickers.pack.id,
                "title" to title.trim().take(80).ifBlank { packWithStickers.pack.name.take(80) },
                "description" to description.trim().take(500),
                "category" to category.take(40),
                "hashtags" to cleanTags,
                "coverBase64" to coverBase64,
                "stickerCount" to packWithStickers.stickers.size.toLong().coerceAtMost(30L),
                "stickerTypeSummary" to typeSummary,
                "published" to true,
                "viewsCount" to 0L,
                "downloadsCount" to 0L,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "sharesCount" to 0L,
                "removedByAdmin" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.document(postPath).set(postPayload).await()

            withContext(Dispatchers.IO) {
                packWithStickers.stickers.take(30).forEachIndexed { idx, sticker ->
                    val stickerFile = File(sticker.filePath)
                    val stickerB64 = AppMediaCodec.encodeFileBase64(stickerFile) ?: return@forEachIndexed
                    if (stickerB64.length > 740_000) return@forEachIndexed
                    val audioB64 = sticker.audioPath?.let { File(it) }?.let { af ->
                        AppMediaCodec.encodeFileBase64(af)?.takeIf { it.length <= 340_000 }
                    }
                    val stickerPayload = mapOf(
                        "authorUid" to uid,
                        "fileName" to stickerFile.name.take(100),
                        "stickerType" to sticker.type.name,
                        "stickerBase64" to stickerB64,
                        "audioBase64" to audioB64,
                        "orderIndex" to idx.toLong(),
                        "createdAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    db.document("$postPath/stickers/st_$idx").set(stickerPayload).await()
                }
            }

            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "postsCount" to FieldValue.increment(1L),
                    "packsCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            followersToNotify.take(25).forEach { follower ->
                notifRepo.sendNotification(
                    recipientUid = follower.followerUid,
                    senderProfile = author,
                    type = NotificationType.FOLLOWED_CREATOR_PACK,
                    title = "Nouveau pack de ${author.username}",
                    body = "A publié « ${title.trim().take(60)} » dans MOH Community.",
                    targetType = NotificationTargetType.COMMUNITY_POST,
                    targetId = postId
                )
            }
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, postPath)
            Result.failure(e)
        }
    }

    suspend fun updateCommunityPost(
        postId: String,
        title: String,
        description: String,
        category: String,
        hashtags: List<String>,
        published: Boolean
    ): Result<Unit> {
        val path = "community_posts/$postId"
        return try {
            requireUserId()
            val cleanTags = hashtags.map { it.trim().removePrefix("#").lowercase() }.filter { it.isNotBlank() }.distinct().take(10)
            db.document(path).update(
                mapOf(
                    "title" to title.trim().take(80),
                    "description" to description.trim().take(500),
                    "category" to category.take(40),
                    "hashtags" to cleanTags,
                    "published" to published,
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

    suspend fun withdrawCommunityPost(postId: String): Result<Unit> {
        val path = "community_posts/$postId"
        return try {
            requireUserId()
            // Withdraw from public community WITHOUT deleting the original local pack!
            db.document(path).update(
                mapOf(
                    "published" to false,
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

    suspend fun fetchPostStickers(postId: String): List<PostStickerItem> {
        val path = "community_posts/$postId/stickers"
        return try {
            db.collection("community_posts").document(postId).collection("stickers")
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

    suspend fun importCommunityPostToLocalLibrary(post: CommunityPost): Result<String> {
        return try {
            val items = fetchPostStickers(post.id)
            if (items.isEmpty()) {
                return Result.failure(IllegalStateException("Aucun sticker récupérable dans cette publication."))
            }
            val coverBmp = AppMediaCodec.decodeBase64ToBitmap(post.coverBase64)
            val createdPack = localStickerRepository.createPack(
                name = post.title,
                author = post.authorUsername,
                coverBitmap = coverBmp,
                sourceOrigin = "MOH_COMMUNITY"
            )
            coverBmp?.recycle()

            withContext(Dispatchers.IO) {
                items.forEach { item ->
                    val bytes = AppMediaCodec.decodeBase64ToBytes(item.stickerBase64) ?: return@forEach
                    val tmpSticker = fileStorage.createTempFile("comm_st", "webp")
                    tmpSticker.writeBytes(bytes)
                    val tmpAudio = item.audioBase64?.let { aB64 ->
                        AppMediaCodec.decodeBase64ToBytes(aB64)?.let { aBytes ->
                            fileStorage.createTempFile("comm_aud", "m4a").apply { writeBytes(aBytes) }
                        }
                    }
                    val type = StickerType.entries.firstOrNull { it.name == item.stickerType } ?: StickerType.STATIC
                    localStickerRepository.addStickerToPack(
                        packId = createdPack.id,
                        stickerFile = tmpSticker,
                        sourceOriginalFile = tmpSticker,
                        audioFile = tmpAudio,
                        type = type,
                        historyMessage = "Importé depuis MOH Community (${post.authorUsername})"
                    )
                    tmpSticker.delete()
                    tmpAudio?.delete()
                }
            }

            runCatching {
                db.collection("community_posts").document(post.id).update(
                    mapOf("downloadsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(createdPack.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "community_posts/${post.id}")
            Result.failure(e)
        }
    }

    suspend fun recordPostView(postId: String) {
        runCatching {
            db.collection("community_posts").document(postId).update(
                mapOf("viewsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    suspend fun recordPostShare(postId: String) {
        runCatching {
            db.collection("community_posts").document(postId).update(
                mapOf("sharesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    // --- LIKES, COMMENTS, REPLIES, FAVORITES/COLLECTIONS ---

    fun observePostLikes(postId: String): Flow<List<PostLike>> = flow {
        if (postId.isBlank()) return@flow
        db.collection("community_posts").document(postId).collection("likes")
            .snapshots()
            .map { it.toObjects(PostLike::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.LIST, "community_posts/$postId/likes")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun toggleLike(post: CommunityPost, myProfile: PublicProfile, currentlyLiked: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val likeRef = db.collection("community_posts").document(post.id).collection("likes").document(uid)
        val postRef = db.collection("community_posts").document(post.id)
        return try {
            if (currentlyLiked) {
                likeRef.delete().await()
                postRef.update(mapOf("likesCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())).await()
            } else {
                likeRef.set(
                    mapOf(
                        "userId" to uid,
                        "username" to myProfile.username.take(40),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                postRef.update(mapOf("likesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())).await()
                notifRepo.sendNotification(
                    recipientUid = post.authorUid,
                    senderProfile = myProfile,
                    type = NotificationType.POST_LIKE,
                    title = "Nouveau j'aime",
                    body = "${myProfile.username} a aimé votre pack « ${post.title} ».",
                    targetType = NotificationTargetType.COMMUNITY_POST,
                    targetId = post.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "community_posts/${post.id}/likes/$uid")
            Result.failure(e)
        }
    }

    fun observeComments(postId: String): Flow<List<PostComment>> = flow {
        if (postId.isBlank()) return@flow
        db.collection("community_posts").document(postId).collection("comments")
            .whereEqualTo("removedByAdmin", false)
            .snapshots()
            .map { snap ->
                snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null) handleFirestoreError(fsErr ?: error, OperationType.LIST, "community_posts/$postId/comments")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun addCommentOrReply(
        post: CommunityPost,
        myProfile: PublicProfile,
        text: String,
        parentComment: PostComment? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val clean = text.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Commentaire vide."))
        val commentId = "c_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "community_posts/${post.id}/comments/$commentId"
        return try {
            val payload = mapOf(
                "postId" to post.id,
                "authorUid" to uid,
                "authorUsername" to myProfile.username.take(40),
                "authorAvatarBase64" to myProfile.avatarBase64,
                "authorVerified" to myProfile.verified,
                "parentCommentId" to parentComment?.id,
                "replyToUsername" to parentComment?.authorUsername?.take(40),
                "text" to clean.take(500),
                "removedByAdmin" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.document(path).set(payload).await()
            db.collection("community_posts").document(post.id).update(
                mapOf("commentsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()

            if (parentComment != null && parentComment.authorUid != uid) {
                notifRepo.sendNotification(
                    recipientUid = parentComment.authorUid,
                    senderProfile = myProfile,
                    type = NotificationType.COMMENT_REPLY,
                    title = "Réponse de ${myProfile.username}",
                    body = clean.take(120),
                    targetType = NotificationTargetType.COMMUNITY_POST,
                    targetId = post.id,
                    secondaryId = commentId
                )
            } else if (post.authorUid != uid) {
                notifRepo.sendNotification(
                    recipientUid = post.authorUid,
                    senderProfile = myProfile,
                    type = NotificationType.POST_COMMENT,
                    title = "Commentaire de ${myProfile.username}",
                    body = "Sur « ${post.title} » : ${clean.take(100)}",
                    targetType = NotificationTargetType.COMMUNITY_POST,
                    targetId = post.id,
                    secondaryId = commentId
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

    fun observeSavedPosts(userId: String): Flow<List<SavedPost>> = flow {
        if (userId.isBlank()) return@flow
        db.collection("users").document(userId).collection("saved_posts")
            .snapshots()
            .map { snap ->
                snap.toObjects(SavedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) handleFirestoreError(fsErr ?: error, OperationType.LIST, "users/$userId/saved_posts")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun savePostToCollection(post: CommunityPost, collectionName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "users/$uid/saved_posts/${post.id}"
        return try {
            db.document(path).set(
                mapOf(
                    "userId" to uid,
                    "postId" to post.id,
                    "collectionName" to collectionName.trim().take(40).ifBlank { "Favoris" },
                    "title" to post.title.take(80),
                    "coverBase64" to post.coverBase64,
                    "authorUsername" to post.authorUsername.take(40),
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeSavedPost(postId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val path = "users/$uid/saved_posts/$postId"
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

    // --- REPORTS & SINGLE FOUNDER ADMIN DASHBOARD (MOH HOUTAROU) ---

    suspend fun submitReport(
        reporter: PublicProfile,
        targetType: ReportTargetType,
        targetId: String,
        targetOwnerUid: String,
        reason: ReportReason,
        details: String,
        secondaryId: String? = null,
        targetSnippet: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "reports/$reportId"
        return try {
            db.document(path).set(
                mapOf(
                    "reporterUid" to uid,
                    "reporterUsername" to reporter.username.take(40),
                    "targetType" to targetType.name,
                    "targetId" to targetId.take(160),
                    "targetOwnerUid" to targetOwnerUid.take(128),
                    "secondaryId" to secondaryId?.take(160),
                    "targetSnippet" to targetSnippet?.take(300),
                    "reason" to reason.name,
                    "details" to details.trim().take(600),
                    "status" to ReportStatus.OPEN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAllReportsForFounder(): Flow<List<ModerationReport>> = flow {
        if (!MohAuthManager.isFounderAdmin(auth.currentUser)) return@flow
        db.collection("reports")
            .snapshots()
            .map { snap ->
                snap.toObjects(ModerationReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (MohAuthManager.isFounderAdmin(auth.currentUser)) handleFirestoreError(fsErr ?: error, OperationType.LIST, "reports")
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun founderResolveReport(
        report: ModerationReport,
        newStatus: ReportStatus,
        adminNote: String,
        removeReportedContent: Boolean,
        suspendTargetUser: Boolean
    ): Result<Unit> {
        if (!MohAuthManager.isFounderAdmin(auth.currentUser)) {
            return Result.failure(IllegalAccessException("Réservé au fondateur MOH HOUTAROU."))
        }
        return try {
            db.collection("reports").document(report.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "adminActionNote" to adminNote.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (removeReportedContent) {
                when (report.targetEnum()) {
                    ReportTargetType.POST, ReportTargetType.PACK -> {
                        runCatching {
                            db.collection("community_posts").document(report.targetId).update(
                                mapOf("removedByAdmin" to true, "published" to false, "updatedAt" to FieldValue.serverTimestamp())
                            ).await()
                        }
                    }
                    ReportTargetType.COMMENT -> {
                        val postId = report.secondaryId
                        if (!postId.isNullOrBlank()) {
                            runCatching {
                                db.collection("community_posts").document(postId)
                                    .collection("comments").document(report.targetId)
                                    .update(mapOf("removedByAdmin" to true, "updatedAt" to FieldValue.serverTimestamp()))
                                    .await()
                            }
                        }
                    }
                    else -> {}
                }
            }
            if (suspendTargetUser && report.targetOwnerUid.isNotBlank()) {
                runCatching {
                    db.collection("public_profiles").document(report.targetOwnerUid).update(
                        mapOf("suspended" to true, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/${report.id}")
            Result.failure(e)
        }
    }

    suspend fun founderSetProfileVerified(targetUid: String, verified: Boolean): Result<Unit> {
        if (!MohAuthManager.isFounderAdmin(auth.currentUser)) {
            return Result.failure(IllegalAccessException("Réservé au fondateur MOH HOUTAROU."))
        }
        return try {
            db.collection("public_profiles").document(targetUid).update(
                mapOf(
                    "verified" to verified,
                    "verificationRequested" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun founderSetProfileSuspended(targetUid: String, suspended: Boolean): Result<Unit> {
        if (!MohAuthManager.isFounderAdmin(auth.currentUser)) {
            return Result.failure(IllegalAccessException("Réservé au fondateur MOH HOUTAROU."))
        }
        return try {
            db.collection("public_profiles").document(targetUid).update(
                mapOf("suspended" to suspended, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$targetUid")
            Result.failure(e)
        }
    }
}
