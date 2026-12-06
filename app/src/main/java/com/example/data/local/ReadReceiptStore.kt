package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ReadReceiptStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _readVersion = MutableStateFlow(0L)
    val readVersion: StateFlow<Long> = _readVersion.asStateFlow()

    fun getLastReadAtMillis(userId: String, chatId: String): Long {
        if (userId.isBlank() || chatId.isBlank()) return 0L
        return prefs.getLong(readKey(userId, chatId), 0L)
    }

    fun markChatRead(userId: String, chatId: String, timestampMillis: Long) {
        if (userId.isBlank() || chatId.isBlank()) return
        val key = readKey(userId, chatId)
        val current = prefs.getLong(key, 0L)
        val updated = maxOf(current, timestampMillis)
        if (updated > current) {
            prefs.edit().putLong(key, updated).apply()
            _readVersion.update { it + 1L }
        }
    }

    fun isPhoneOnboardingSkipped(userId: String): Boolean {
        if (userId.isBlank()) return false
        return prefs.getBoolean(skipPhoneKey(userId), false)
    }

    fun setPhoneOnboardingSkipped(userId: String, skipped: Boolean) {
        if (userId.isBlank()) return
        prefs.edit().putBoolean(skipPhoneKey(userId), skipped).apply()
    }

    private fun readKey(userId: String, chatId: String): String = "last_read_${userId}_$chatId"

    private fun skipPhoneKey(userId: String): String = "skip_phone_$userId"

    private companion object {
        const val PREFS_NAME = "tawasul_local_state"
    }
}
