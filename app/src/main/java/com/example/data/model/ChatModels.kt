package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class OnlineStatus(val arabicLabel: String) {
    ONLINE("متصل الآن"),
    BUSY("مشغول"),
    AWAY("بالخارج");

    companion object {
        fun fromRaw(raw: String): OnlineStatus =
            entries.firstOrNull { it.name == raw } ?: ONLINE
    }
}

enum class GroupVisibility(val arabicLabel: String) {
    PUBLIC("عامة (يمكن لأي شخص الانضمام)"),
    PRIVATE("خاصة (للمدعوين فقط)");

    companion object {
        fun fromRaw(raw: String): GroupVisibility =
            entries.firstOrNull { it.name == raw } ?: PUBLIC
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val bio: String = "",
    val onlineStatus: String = OnlineStatus.ONLINE.name,
    val avatarColorIndex: Int = 0,
    val discoverable: Boolean = true,
    val darkModeEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val bio: String = "",
    val onlineStatus: String = OnlineStatus.ONLINE.name,
    val avatarColorIndex: Int = 0,
    val discoverable: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivateChat(
    @DocumentId val id: String = "",
    val userOneId: String = "",
    val userOneName: String = "",
    val userOneColor: Int = 0,
    val userTwoId: String = "",
    val userTwoName: String = "",
    val userTwoColor: Int = 0,
    val participantUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivateMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val participantUids: List<String> = emptyList(),
    val replyToMessageId: String? = null,
    val replyToText: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupChat(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val visibility: String = GroupVisibility.PUBLIC.name,
    val avatarColorIndex: Int = 0,
    val memberUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageSenderName: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GroupMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderColorIndex: Int = 0,
    val text: String = "",
    val groupVisibility: String = GroupVisibility.PUBLIC.name,
    val memberUids: List<String> = emptyList(),
    val replyToMessageId: String? = null,
    val replyToText: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class DeviceContact(
    val displayName: String,
    val phoneNumberE164: String,
)

data class MatchedFriend(
    val user: PublicProfile,
    val phoneNumberE164: String,
    val contactName: String,
)

data class FindFriendsResult(
    val onTawasul: List<MatchedFriend>,
    val toInvite: List<DeviceContact>,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
