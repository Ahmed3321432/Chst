package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ChatRepository
import com.example.data.local.ContactsReader
import com.example.data.local.ReadReceiptStore
import com.example.data.model.FindFriendsResult
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupVisibility
import com.example.data.model.MatchedFriend
import com.example.data.model.OnlineStatus
import com.example.data.model.PrivateChat
import com.example.data.model.PrivateMessage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val readReceiptStore: ReadReceiptStore,
    val currentUserId: String,
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _phonePromptSkipped = MutableStateFlow(
        readReceiptStore.isPhoneOnboardingSkipped(currentUserId)
    )
    val phonePromptSkipped: StateFlow<Boolean> = _phonePromptSkipped.asStateFlow()

    private val _activePrivateChatId = MutableStateFlow<String?>(null)

    private val _findFriendsState = MutableStateFlow<UiState<FindFriendsResult>?>(null)
    val findFriendsState: StateFlow<UiState<FindFriendsResult>?> = _findFriendsState.asStateFlow()

    init {
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null && currentUser.uid == currentUserId) {
            viewModelScope.launch {
                repository.ensureUserProvisioned(currentUser)
                    .onFailure { error ->
                        _actionMessage.value = error.localizedMessage ?: "تعذر تهيئة الملف الشخصي"
                    }
            }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(tagLabel: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tagLabel", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "حدث خطأ أثناء تحميل البيانات"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val myProfile: StateFlow<UiState<UserProfile?>> =
        repository.observeMyProfile(currentUserId).toUiStateFlow("myProfile")

    val discoverableUsers: StateFlow<UiState<List<PublicProfile>>> =
        repository.observeDiscoverableUsers().toUiStateFlow("discoverableUsers")

    val privateChats: StateFlow<UiState<List<PrivateChat>>> =
        repository.observePrivateChats(currentUserId).toUiStateFlow("privateChats")

    val unreadCounts: StateFlow<Map<String, Int>> =
        privateChats.flatMapLatest { state ->
            val chats = (state as? UiState.Success)?.data.orEmpty()
            if (chats.isEmpty()) {
                flowOf(emptyMap())
            } else {
                val perChatMessageFlows = chats.map { chat ->
                    repository.observePrivateMessages(chat.id)
                        .map { msgs -> chat.id to msgs }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            Log.w(TAG, "Error counting unread for chat ${chat.id}", firestoreError ?: error)
                            emit(chat.id to emptyList())
                        }
                }
                val combinedMessagesFlow: Flow<Map<String, List<PrivateMessage>>> =
                    combine(perChatMessageFlows) { pairs -> pairs.toMap() }

                combine(
                    combinedMessagesFlow,
                    readReceiptStore.readVersion,
                    _activePrivateChatId,
                ) { messagesByChat, _, activeChatId ->
                    messagesByChat.mapValues { (chatId, messages) ->
                        if (chatId == activeChatId) {
                            0
                        } else {
                            val lastReadMillis = readReceiptStore.getLastReadAtMillis(currentUserId, chatId)
                            messages.count { msg ->
                                msg.senderId != currentUserId &&
                                    (msg.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > lastReadMillis
                            }
                        }
                    }
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyMap(),
        )

    val myGroups: StateFlow<UiState<List<GroupChat>>> =
        repository.observeMyGroups(currentUserId).toUiStateFlow("myGroups")

    val publicGroups: StateFlow<UiState<List<GroupChat>>> =
        repository.observePublicGroups().toUiStateFlow("publicGroups")

    fun observePrivateMessages(chatId: String): Flow<UiState<List<PrivateMessage>>> =
        repository.observePrivateMessages(chatId)
            .map<List<PrivateMessage>, UiState<List<PrivateMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing private messages", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "تعذر تحميل الرسائل"))
            }

    fun observeGroupMessages(groupId: String, visibility: GroupVisibility): Flow<UiState<List<GroupMessage>>> =
        repository.observeGroupMessages(groupId, visibility)
            .map<List<GroupMessage>, UiState<List<GroupMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing group messages", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "تعذر تحميل رسائل المجموعة"))
            }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun skipPhoneOnboarding() {
        readReceiptStore.setPhoneOnboardingSkipped(currentUserId, true)
        _phonePromptSkipped.value = true
    }

    fun savePhoneNumber(
        phoneNumberE164: String,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.savePhoneNumber(phoneNumberE164)
                .onSuccess {
                    _actionMessage.value = "تم حفظ رقم الهاتف بنجاح"
                    onSuccess()
                }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر حفظ رقم الهاتف"
                }
            _isBusy.value = false
        }
    }

    fun setActivePrivateChat(chatId: String?) {
        _activePrivateChatId.value = chatId
        if (!chatId.isNullOrBlank()) {
            markPrivateChatRead(chatId)
        }
    }

    fun markPrivateChatRead(chatId: String, timestampMillis: Long = System.currentTimeMillis()) {
        readReceiptStore.markChatRead(
            userId = currentUserId,
            chatId = chatId,
            timestampMillis = maxOf(timestampMillis, System.currentTimeMillis()),
        )
    }

    fun updateProfile(
        displayName: String,
        handle: String,
        phoneNumber: String,
        bio: String,
        onlineStatus: OnlineStatus,
        avatarColorIndex: Int,
        discoverable: Boolean,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateProfile(
                displayName = displayName,
                handle = handle,
                phoneNumber = phoneNumber,
                bio = bio,
                onlineStatus = onlineStatus,
                avatarColorIndex = avatarColorIndex,
                discoverable = discoverable,
            ).onSuccess {
                _actionMessage.value = "تم تحديث الملف الشخصي بنجاح"
                onSuccess()
            }.onFailure { error ->
                _actionMessage.value = error.localizedMessage ?: "تعذر تحديث الملف الشخصي"
            }
            _isBusy.value = false
        }
    }

    fun updateSettings(
        darkModeEnabled: Boolean,
        notificationsEnabled: Boolean,
        discoverable: Boolean,
    ) {
        viewModelScope.launch {
            repository.updateSettings(
                darkModeEnabled = darkModeEnabled,
                notificationsEnabled = notificationsEnabled,
                discoverable = discoverable,
            ).onFailure { error ->
                _actionMessage.value = error.localizedMessage ?: "تعذر حفظ الإعدادات"
            }
        }
    }

    fun startOrOpenPrivateChat(
        myProfile: UserProfile,
        otherUser: PublicProfile,
        onOpened: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.startOrOpenPrivateChat(myProfile, otherUser)
                .onSuccess { chatId ->
                    markPrivateChatRead(chatId)
                    onOpened(chatId)
                }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر بدء المحادثة"
                }
            _isBusy.value = false
        }
    }

    fun findFriendsFromContacts(context: Context, myPhoneNumber: String?) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _findFriendsState.value = UiState.Loading
            try {
                val contacts = ContactsReader.readNormalizedContacts(appContext)
                    .filter { it.phoneNumberE164 != myPhoneNumber }
                if (contacts.isEmpty()) {
                    _findFriendsState.value = UiState.Success(
                        FindFriendsResult(onTawasul = emptyList(), toInvite = emptyList())
                    )
                    return@launch
                }

                repository.findUsersByPhoneNumbers(contacts.map { it.phoneNumberE164 })
                    .onSuccess { matchedProfiles ->
                        val matchedByPhone = matchedProfiles
                            .filter { !it.phoneNumber.isNullOrBlank() }
                            .associateBy { it.phoneNumber!! }
                        val onTawasul = mutableListOf<MatchedFriend>()
                        val toInvite = mutableListOf<com.example.data.model.DeviceContact>()
                        contacts.forEach { contact ->
                            val userDoc = matchedByPhone[contact.phoneNumberE164]
                            if (userDoc != null) {
                                onTawasul += MatchedFriend(
                                    user = PublicProfile(
                                        id = userDoc.userId,
                                        userId = userDoc.userId,
                                        displayName = userDoc.displayName,
                                        handle = userDoc.handle,
                                        bio = userDoc.bio,
                                        onlineStatus = userDoc.onlineStatus,
                                        avatarColorIndex = userDoc.avatarColorIndex,
                                        discoverable = userDoc.discoverable,
                                        createdAt = userDoc.createdAt,
                                        updatedAt = userDoc.updatedAt,
                                    ),
                                    phoneNumberE164 = contact.phoneNumberE164,
                                    contactName = contact.displayName,
                                )
                            } else {
                                toInvite += contact
                            }
                        }
                        _findFriendsState.value = UiState.Success(
                            FindFriendsResult(
                                onTawasul = onTawasul.distinctBy { it.user.userId },
                                toInvite = toInvite,
                            )
                        )
                    }
                    .onFailure { error ->
                        _findFriendsState.value = UiState.Error(
                            error.localizedMessage ?: "تعذر البحث عن الأصدقاء في جهات الاتصال"
                        )
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _findFriendsState.value = UiState.Error(
                    e.localizedMessage ?: "تعذر قراءة جهات الاتصال"
                )
            }
        }
    }

    fun clearFindFriendsState() {
        _findFriendsState.value = null
    }

    fun sendPrivateMessage(
        chat: PrivateChat,
        senderName: String,
        text: String,
        replyToMessageId: String? = null,
        replyToText: String? = null,
        onSent: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.sendPrivateMessage(
                chat = chat,
                senderName = senderName,
                text = text,
                replyToMessageId = replyToMessageId,
                replyToText = replyToText,
            )
                .onSuccess {
                    markPrivateChatRead(chat.id)
                    onSent()
                }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر إرسال الرسالة"
                }
        }
    }

    fun createGroup(
        name: String,
        description: String,
        visibility: GroupVisibility,
        avatarColorIndex: Int,
        ownerProfile: UserProfile,
        initialMemberUids: List<String>,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.createGroup(
                name = name,
                description = description,
                visibility = visibility,
                avatarColorIndex = avatarColorIndex,
                ownerProfile = ownerProfile,
                initialMemberUids = initialMemberUids,
            ).onSuccess { groupId ->
                _actionMessage.value = "تم إنشاء المجموعة بنجاح"
                onCreated(groupId)
            }.onFailure { error ->
                _actionMessage.value = error.localizedMessage ?: "تعذر إنشاء المجموعة"
            }
            _isBusy.value = false
        }
    }

    fun joinPublicGroup(group: GroupChat, onJoined: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinPublicGroup(group)
                .onSuccess {
                    _actionMessage.value = "تم الانضمام إلى المجموعة"
                    onJoined()
                }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر الانضمام للمجموعة"
                }
            _isBusy.value = false
        }
    }

    fun leaveGroup(group: GroupChat, onLeft: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.leaveGroup(group)
                .onSuccess {
                    _actionMessage.value = "تمت مغادرة المجموعة"
                    onLeft()
                }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر مغادرة المجموعة"
                }
            _isBusy.value = false
        }
    }

    fun addMemberToGroup(group: GroupChat, newMemberUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addMemberToGroup(group, newMemberUid)
                .onSuccess { _actionMessage.value = "تمت إضافة العضو للمجموعة" }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر إضافة العضو"
                }
            _isBusy.value = false
        }
    }

    fun sendGroupMessage(
        group: GroupChat,
        senderProfile: UserProfile,
        text: String,
        replyToMessageId: String? = null,
        replyToText: String? = null,
        onSent: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.sendGroupMessage(
                group = group,
                senderProfile = senderProfile,
                text = text,
                replyToMessageId = replyToMessageId,
                replyToText = replyToText,
            )
                .onSuccess { onSent() }
                .onFailure { error ->
                    _actionMessage.value = error.localizedMessage ?: "تعذر إرسال الرسالة"
                }
        }
    }

    private companion object {
        const val TAG = "ChatViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
