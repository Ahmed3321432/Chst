package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupVisibility
import com.example.data.model.OnlineStatus
import com.example.data.model.PrivateChat
import com.example.data.model.PrivateMessage
import com.example.data.model.PublicProfile
import com.example.data.model.UserProfile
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

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("يجب تسجيل الدخول أولاً قبل الوصول إلى المحادثات.")
        }
        return uid
    }

    private fun sanitizeHandle(raw: String, fallbackUid: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9_.]"), "_")
            .trim('_')
        return when {
            cleaned.length >= 2 -> cleaned.take(30)
            else -> "user_${fallbackUid.take(6).lowercase()}"
        }
    }

    private fun <T> Flow<T>.logAndRethrow(
        expectedUid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    suspend fun ensureUserProvisioned(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        val privatePath = "users/$uid"
        val publicPath = "public_profiles/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "تعارض في معرف المستخدم المسجل" }

            val userDocRef = db.collection("users").document(uid)
            val publicDocRef = db.collection("public_profiles").document(uid)

            val userSnapshot = userDocRef.get().await()
            val publicSnapshot = publicDocRef.get().await()

            val displayName = (firebaseUser.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: firebaseUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: "مستخدم تواصل").take(50)
            val handleSeed = firebaseUser.email?.substringBefore("@") ?: "user_${uid.take(6)}"
            val handle = sanitizeHandle(handleSeed, uid)
            val colorIndex = abs(uid.hashCode()) % 8

            if (!userSnapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "handle" to handle,
                    "email" to firebaseUser.email?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                    "phoneNumber" to firebaseUser.phoneNumber?.trim()?.takeIf { it.isNotBlank() }?.take(25),
                    "bio" to "مرحباً! أستخدم تطبيق تواصل.",
                    "onlineStatus" to OnlineStatus.ONLINE.name,
                    "avatarColorIndex" to colorIndex,
                    "discoverable" to true,
                    "darkModeEnabled" to false,
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                userDocRef.set(payload).await()
            }

            if (!publicSnapshot.exists()) {
                val publicPayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "handle" to handle,
                    "bio" to "مرحباً! أستخدم تطبيق تواصل.",
                    "onlineStatus" to OnlineStatus.ONLINE.name,
                    "avatarColorIndex" to colorIndex,
                    "discoverable" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                publicDocRef.set(publicPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "$privatePath | $publicPath")
            Result.failure(e)
        }
    }

    fun observeMyProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "لا يمكن قراءة ملف شخصي لمستخدم آخر" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logAndRethrow(uid, OperationType.GET, path)
        )
    }

    fun observeDiscoverableUsers(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection("public_profiles")
                .whereEqualTo("discoverable", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun updateProfile(
        displayName: String,
        handle: String,
        phoneNumber: String,
        bio: String,
        onlineStatus: OnlineStatus,
        avatarColorIndex: Int,
        discoverable: Boolean,
    ): Result<Unit> {
        var currentPath = "users"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(50)
            require(cleanName.isNotEmpty()) { "يرجى إدخال الاسم" }
            val cleanHandle = handle.trim().lowercase()
            require(cleanHandle.length in 2..30 && cleanHandle.matches(Regex("^[a-zA-Z0-9_.]+$"))) {
                "المعرّف يجب أن يحتوي على أحرف إنجليزية أو أرقام أو _ أو . (من 2 إلى 30 حرفاً)"
            }
            val cleanBio = bio.trim().take(200)
            val cleanPhone = phoneNumber.trim().take(25)
            val safeColor = avatarColorIndex.coerceIn(0, 7)

            currentPath = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "phoneNumber" to cleanPhone,
                    "bio" to cleanBio,
                    "onlineStatus" to onlineStatus.name,
                    "avatarColorIndex" to safeColor,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            currentPath = "public_profiles/$uid"
            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "bio" to cleanBio,
                    "onlineStatus" to onlineStatus.name,
                    "avatarColorIndex" to safeColor,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(
        darkModeEnabled: Boolean,
        notificationsEnabled: Boolean,
        discoverable: Boolean,
    ): Result<Unit> {
        var currentPath = "users"
        return try {
            val uid = requireUserId()
            currentPath = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "darkModeEnabled" to darkModeEnabled,
                    "notificationsEnabled" to notificationsEnabled,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            currentPath = "public_profiles/$uid"
            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun savePhoneNumber(phoneNumberE164: String): Result<Unit> {
        var currentPath = "users"
        return try {
            val uid = requireUserId()
            val trimmed = phoneNumberE164.trim()
            require(trimmed.length <= 25 && trimmed.matches(Regex("^\\+[1-9]\\d{6,14}$"))) {
                "يرجى إدخال رقم هاتف صحيح بالصيغة الدولية"
            }
            currentPath = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "phoneNumber" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun findUsersByPhoneNumbers(e164Numbers: List<String>): Result<List<UserProfile>> {
        val path = "users"
        return try {
            val uid = requireUserId()
            val cleaned = e164Numbers
                .map { it.trim() }
                .filter { it.length >= 7 && it.length <= 25 }
                .distinct()
            if (cleaned.isEmpty()) {
                return Result.success(emptyList())
            }
            val matched = mutableListOf<UserProfile>()
            cleaned.chunked(10).forEach { batch ->
                val snap = db.collection("users")
                    .whereIn("phoneNumber", batch)
                    .get()
                    .await()
                val docs = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                matched += docs.filter { it.userId != uid && !it.phoneNumber.isNullOrBlank() }
            }
            Result.success(matched.distinctBy { it.userId })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observePrivateChats(userId: String): Flow<List<PrivateChat>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "private_chats"
        emitAll(
            db.collection("private_chats")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PrivateChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun startOrOpenPrivateChat(
        myProfile: UserProfile,
        otherUser: PublicProfile,
    ): Result<String> {
        var path = "private_chats"
        return try {
            val uid = requireUserId()
            require(otherUser.userId.isNotBlank() && otherUser.userId != uid) {
                "لا يمكن فتح محادثة مع هذا المستخدم"
            }
            val sortedIds = listOf(uid, otherUser.userId).sorted()
            val chatId = "${sortedIds[0]}_${sortedIds[1]}"
            path = "private_chats/$chatId"
            val docRef = db.collection("private_chats").document(chatId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val myName = myProfile.displayName.ifBlank { "مستخدم" }.take(50)
                val myColor = myProfile.avatarColorIndex.coerceIn(0, 7)
                val otherName = otherUser.displayName.ifBlank { "عضو" }.take(50)
                val otherColor = otherUser.avatarColorIndex.coerceIn(0, 7)
                val isSelfFirst = sortedIds[0] == uid

                val payload = mapOf(
                    "userOneId" to if (isSelfFirst) uid else otherUser.userId,
                    "userOneName" to if (isSelfFirst) myName else otherName,
                    "userOneColor" to if (isSelfFirst) myColor else otherColor,
                    "userTwoId" to if (isSelfFirst) otherUser.userId else uid,
                    "userTwoName" to if (isSelfFirst) otherName else myName,
                    "userTwoColor" to if (isSelfFirst) otherColor else myColor,
                    "participantUids" to sortedIds,
                    "lastMessageText" to "",
                    "lastMessageSenderId" to "",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observePrivateMessages(chatId: String): Flow<List<PrivateMessage>> = flow {
        val uid = requireUserId()
        val path = "private_chats/$chatId/messages"
        emitAll(
            db.collection("private_chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PrivateMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendPrivateMessage(
        chat: PrivateChat,
        senderName: String,
        text: String,
        replyToMessageId: String? = null,
        replyToText: String? = null,
    ): Result<Unit> {
        var path = "private_chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.isNotEmpty() && cleanText.length <= 2000) {
                "الرسالة يجب أن تكون بين 1 و 2000 حرف"
            }
            require(chat.id.isNotBlank() && uid in chat.participantUids) {
                "المحادثة غير صالحة"
            }
            val safeSenderName = senderName.trim().ifBlank { "مستخدم" }.take(50)
            val cleanReplyId = replyToMessageId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
            val cleanReplyText = replyToText?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val msgRef = db.collection("private_chats").document(chat.id)
                .collection("messages").document()
            path = msgRef.path

            val msgPayload = mapOf(
                "senderId" to uid,
                "senderName" to safeSenderName,
                "text" to cleanText,
                "participantUids" to chat.participantUids,
                "replyToMessageId" to cleanReplyId,
                "replyToText" to cleanReplyText,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            msgRef.set(msgPayload).await()

            path = "private_chats/${chat.id}"
            db.collection("private_chats").document(chat.id).update(
                mapOf(
                    "lastMessageText" to cleanText.take(500),
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeMyGroups(userId: String): Flow<List<GroupChat>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "groups"
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroupChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    fun observePublicGroups(): Flow<List<GroupChat>> = flow {
        val uid = requireUserId()
        val path = "groups"
        emitAll(
            db.collection("groups")
                .whereEqualTo("visibility", GroupVisibility.PUBLIC.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroupChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun createGroup(
        name: String,
        description: String,
        visibility: GroupVisibility,
        avatarColorIndex: Int,
        ownerProfile: UserProfile,
        initialMemberUids: List<String>,
    ): Result<String> {
        var path = "groups"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(60)
            require(cleanName.length >= 2) { "اسم المجموعة يجب أن يكون حرفين على الأقل" }
            val cleanDesc = description.trim().take(250)
            val members = (listOf(uid) + initialMemberUids.filter { it.isNotBlank() }).distinct().take(50)
            val docRef = db.collection("groups").document()
            path = docRef.path

            val payload = mapOf(
                "name" to cleanName,
                "description" to cleanDesc,
                "ownerId" to uid,
                "ownerName" to ownerProfile.displayName.ifBlank { "مستخدم" }.take(50),
                "visibility" to visibility.name,
                "avatarColorIndex" to avatarColorIndex.coerceIn(0, 7),
                "memberUids" to members,
                "lastMessageText" to "",
                "lastMessageSenderName" to "",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinPublicGroup(group: GroupChat): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            require(group.id.isNotBlank())
            require(group.visibility == GroupVisibility.PUBLIC.name) { "المجموعة ليست عامة" }
            require(uid !in group.memberUids) { "أنت عضو بالفعل في هذه المجموعة" }
            require(group.memberUids.size < 50) { "اكتمل الحد الأقصى لأعضاء المجموعة (50)" }

            db.collection("groups").document(group.id).update(
                mapOf(
                    "memberUids" to (group.memberUids + uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun leaveGroup(group: GroupChat): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            require(group.ownerId != uid) { "لا يمكن لمنشئ المجموعة مغادرتها" }
            require(uid in group.memberUids) { "أنت لست عضواً في هذه المجموعة" }

            db.collection("groups").document(group.id).update(
                mapOf(
                    "memberUids" to (group.memberUids - uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun addMemberToGroup(group: GroupChat, newMemberUid: String): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            require(group.ownerId == uid) { "فقط منشئ المجموعة يمكنه إضافة أعضاء" }
            require(newMemberUid.isNotBlank() && newMemberUid !in group.memberUids) {
                "العضو موجود بالفعل أو المعرف غير صالح"
            }
            require(group.memberUids.size < 50) { "اكتمل الحد الأقصى لأعضاء المجموعة (50)" }

            val updatedMembers = group.memberUids + newMemberUid
            db.collection("groups").document(group.id).update(
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // Propagate updated membership to private group message history so the added member can read it
            if (group.visibility == GroupVisibility.PRIVATE.name) {
                val msgDocs = db.collection("groups").document(group.id)
                    .collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .get()
                    .await()
                val chunks = msgDocs.documents.chunked(400)
                for (chunk in chunks) {
                    val batch = db.batch()
                    chunk.forEach { doc ->
                        batch.update(doc.reference, "memberUids", updatedMembers)
                    }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeGroupMessages(groupId: String, visibility: GroupVisibility): Flow<List<GroupMessage>> = flow {
        val uid = requireUserId()
        val path = "groups/$groupId/messages"
        val query = if (visibility == GroupVisibility.PUBLIC) {
            db.collection("groups").document(groupId).collection("messages")
                .whereEqualTo("groupVisibility", GroupVisibility.PUBLIC.name)
        } else {
            db.collection("groups").document(groupId).collection("messages")
                .whereArrayContains("memberUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GroupMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .logAndRethrow(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendGroupMessage(
        group: GroupChat,
        senderProfile: UserProfile,
        text: String,
        replyToMessageId: String? = null,
        replyToText: String? = null,
    ): Result<Unit> {
        var path = "groups/${group.id}/messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            require(cleanText.isNotEmpty() && cleanText.length <= 2000) {
                "الرسالة يجب أن تكون بين 1 و 2000 حرف"
            }
            require(group.id.isNotBlank() && uid in group.memberUids) {
                "يجب أن تكون عضواً لإرسال الرسائل"
            }
            val safeSenderName = senderProfile.displayName.ifBlank { "مستخدم" }.take(50)
            val cleanReplyId = replyToMessageId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
            val cleanReplyText = replyToText?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            val msgRef = db.collection("groups").document(group.id)
                .collection("messages").document()
            path = msgRef.path

            val msgPayload = mapOf(
                "senderId" to uid,
                "senderName" to safeSenderName,
                "senderColorIndex" to senderProfile.avatarColorIndex.coerceIn(0, 7),
                "text" to cleanText,
                "groupVisibility" to group.visibility,
                "memberUids" to group.memberUids,
                "replyToMessageId" to cleanReplyId,
                "replyToText" to cleanReplyText,
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            msgRef.set(msgPayload).await()

            path = "groups/${group.id}"
            db.collection("groups").document(group.id).update(
                mapOf(
                    "lastMessageText" to cleanText.take(500),
                    "lastMessageSenderName" to safeSenderName,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
