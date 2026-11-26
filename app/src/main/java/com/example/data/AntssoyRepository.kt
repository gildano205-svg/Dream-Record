package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.DirectoryEntry
import com.example.model.StatusUpdate
import com.example.model.UserPrivate
import com.example.ui.theme.AvatarPaletteHex
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

class AntssoyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "L'utilisateur doit être connecté avec Google." }
        return uid
    }

    private fun pickAvatarColor(uid: String): String {
        val idx = abs(uid.hashCode()) % AvatarPaletteHex.size
        return AvatarPaletteHex[idx]
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        if (uid.isBlank()) return Result.failure(IllegalStateException("UID invalide"))
        val userRef = db.collection("users").document(uid)
        val dirRef = db.collection("directory").document(uid)

        return try {
            val existingPrivate = userRef.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Utilisateur Antssoy").take(60)
            val color = pickAvatarColor(uid)

            if (!existingPrivate.exists()) {
                val privatePayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "bio" to "Disponible sur Antssoy 🌸",
                    "avatarColor" to color,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val email = user.email?.take(120)
                if (!email.isNullOrBlank()) {
                    privatePayload["email"] = email
                }
                userRef.set(privatePayload).await()
            }

            val existingDir = dirRef.get().await()
            if (!existingDir.exists()) {
                val dirName = existingPrivate.getString("displayName")?.take(60) ?: displayName
                val dirBio = existingPrivate.getString("bio")?.take(180) ?: "Disponible sur Antssoy 🌸"
                val dirColor = existingPrivate.getString("avatarColor") ?: color
                val dirPayload = mapOf(
                    "userId" to uid,
                    "displayName" to dirName,
                    "bio" to dirBio,
                    "avatarColor" to dirColor,
                    "discoverable" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                dirRef.set(dirPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    fun observeCurrentUserProfile(uid: String): Flow<UserPrivate?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    rethrowIfPureCancellation(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeDirectory(uid: String): Flow<List<DirectoryEntry>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "directory"
        emitAll(
            db.collection(path)
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DirectoryEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    rethrowIfPureCancellation(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeChats(uid: String): Flow<List<Chat>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Chat::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowIfPureCancellation(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeChat(chatId: String, uid: String): Flow<Chat?> = flow {
        if (uid.isBlank() || chatId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    rethrowIfPureCancellation(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank() || chatId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp.now() }
                }
                .catch { error ->
                    rethrowIfPureCancellation(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeStatuses(uid: String): Flow<List<StatusUpdate>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "statuses"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StatusUpdate::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowIfPureCancellation(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun openOrCreateSelfChat(myName: String): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val chatId = "self_$uid"
        val chatRef = db.collection("chats").document(chatId)
        return try {
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "memberUids" to listOf(uid),
                    "createdBy" to uid,
                    "group" to false,
                    "title" to "Mon bloc-notes (Moi)",
                    "memberNames" to mapOf(uid to myName.ifBlank { "Moi" }.take(60)),
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to mapOf(uid to 0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun openOrCreateDirectChat(
        myName: String,
        target: DirectoryEntry
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        if (target.userId == uid) {
            return openOrCreateSelfChat(myName)
        }
        val sorted = listOf(uid, target.userId).sorted()
        val chatId = "direct_${sorted[0]}_${sorted[1]}"
        val chatRef = db.collection("chats").document(chatId)
        return try {
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "memberUids" to sorted,
                    "createdBy" to uid,
                    "group" to false,
                    "title" to "",
                    "memberNames" to mapOf(
                        uid to myName.ifBlank { "Moi" }.take(60),
                        target.userId to target.displayName.ifBlank { "Contact" }.take(60)
                    ),
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to mapOf(uid to 0L, target.userId to 0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(
        myName: String,
        groupTitle: String,
        members: List<DirectoryEntry>
    ): Result<String> {
        val trimmedTitle = groupTitle.trim().take(80)
        if (trimmedTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Le nom du groupe est requis."))
        }
        val chatRef = db.collection("chats").document()
        return try {
            val uid = requireUserId()
            val allUids = (listOf(uid) + members.map { it.userId }).distinct().take(50)
            val memberNames = buildMap {
                put(uid, myName.ifBlank { "Moi" }.take(60))
                members.forEach { entry ->
                    put(entry.userId, entry.displayName.ifBlank { "Contact" }.take(60))
                }
            }
            val unreadCounts = allUids.associateWith { 0L }
            val payload = mapOf(
                "memberUids" to allUids,
                "createdBy" to uid,
                "group" to true,
                "title" to trimmedTitle,
                "memberNames" to memberNames,
                "lastMessageText" to "Groupe « $trimmedTitle » créé",
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts" to unreadCounts,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            chatRef.set(payload).await()
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: Chat,
        senderName: String,
        rawText: String,
        imageBase64: String? = null,
        replyTo: ChatMessage? = null
    ): Result<Unit> {
        val cleanText = rawText.trim().take(2000)
        val cleanImage = imageBase64?.takeIf { it.isNotBlank() && it.length <= 300_000 }
        if (cleanText.isEmpty() && cleanImage == null) {
            return Result.failure(IllegalArgumentException("Le message ne peut pas être vide."))
        }
        val chatRef = db.collection("chats").document(chat.id)
        val msgRef = chatRef.collection("messages").document()
        return try {
            val uid = requireUserId()
            val safeMembers = chat.memberUids.ifEmpty { listOf(uid) }
            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "Moi" }.take(60),
                "memberUids" to safeMembers,
                "text" to cleanText,
                "imageBase64" to cleanImage,
                "replyToId" to replyTo?.id?.takeIf { it.isNotBlank() }?.take(128),
                "replyToText" to replyTo?.let {
                    if (it.deleted) "Message supprimé"
                    else it.text.ifBlank { "📷 Photo" }.take(300)
                },
                "replyToSenderName" to replyTo?.senderName?.takeIf { it.isNotBlank() }?.take(60),
                "reactions" to emptyMap<String, String>(),
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val updatedUnread = safeMembers.associateWith { memberUid ->
                if (memberUid == uid) 0L
                else ((chat.unreadCounts[memberUid] as? Number)?.toLong() ?: 0L) + 1L
            }
            val previewText = when {
                cleanText.isNotBlank() -> cleanText.take(500)
                cleanImage != null -> "📷 Photo"
                else -> ""
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                chatRef,
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to updatedUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun markChatAsRead(chat: Chat): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (chat.unreadFor(uid) == 0) return Result.success(Unit)
        val chatRef = db.collection("chats").document(chat.id)
        return try {
            val updatedUnread = chat.unreadCounts.toMutableMap().apply {
                put(uid, 0L)
            }
            chatRef.update(
                mapOf(
                    "unreadCounts" to updatedUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, chatRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(
        chatId: String,
        message: ChatMessage,
        emoji: String
    ): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(message.id)
        return try {
            val uid = requireUserId()
            val updated = message.reactions.toMutableMap()
            if (updated[uid] == emoji) {
                updated.remove(uid)
            } else {
                updated[uid] = emoji
            }
            msgRef.update(
                mapOf(
                    "reactions" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteMessage(chatId: String, messageId: String): Result<Unit> {
        val msgRef = db.collection("chats").document(chatId).collection("messages").document(messageId)
        return try {
            requireUserId()
            msgRef.update(
                mapOf(
                    "text" to "",
                    "deleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        photoBase64: String?
    ): Result<Unit> {
        val cleanName = displayName.trim().take(60)
        val cleanBio = bio.trim().take(180)
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Le nom ne peut pas être vide."))
        }
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non connecté"))
        val userRef = db.collection("users").document(uid)
        val dirRef = db.collection("directory").document(uid)

        return try {
            val privateUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val dirUpdates = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "bio" to cleanBio,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val validPhoto = photoBase64?.takeIf { it.isNotBlank() && it.length <= 120_000 }
            if (validPhoto != null) {
                privateUpdates["photoBase64"] = validPhoto
                dirUpdates["photoBase64"] = validPhoto
            }

            val batch = db.batch()
            batch.update(userRef, privateUpdates)
            batch.update(dirRef, dirUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, userRef.path)
            Result.failure(e)
        }
    }

    suspend fun publishStatus(
        authorName: String,
        text: String,
        colorHex: String
    ): Result<Unit> {
        val cleanText = text.trim().take(280)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Écrivez un message pour votre statut."))
        }
        val statusRef = db.collection("statuses").document()
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "userId" to uid,
                "authorName" to authorName.ifBlank { "Moi" }.take(60),
                "text" to cleanText,
                "colorHex" to colorHex.take(16),
                "active" to true,
                "viewerUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            statusRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, statusRef.path)
            Result.failure(e)
        }
    }

    suspend fun markStatusViewed(status: StatusUpdate): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (uid in status.viewerUids || status.userId == uid) return Result.success(Unit)
        val statusRef = db.collection("statuses").document(status.id)
        return try {
            val updated = (status.viewerUids + uid).distinct().take(200)
            statusRef.update(
                mapOf(
                    "viewerUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, statusRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        val statusRef = db.collection("statuses").document(statusId)
        return try {
            requireUserId()
            statusRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, statusRef.path)
            Result.failure(e)
        }
    }

    private fun rethrowIfPureCancellation(
        error: Throwable,
        opType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, opType, path)
        }
    }
}
