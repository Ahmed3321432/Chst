package com.example.data.local

import android.content.Context
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import com.example.data.model.DeviceContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ContactsReader {

    suspend fun readNormalizedContacts(context: Context): List<DeviceContact> =
        withContext(Dispatchers.IO) {
            val byE164 = LinkedHashMap<String, DeviceContact>()
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
            )

            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC",
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val rawNumber = if (numberCol >= 0) cursor.getString(numberCol) else null
                    if (rawNumber.isNullOrBlank()) continue
                    val normalized = normalizePhoneToE164Eg(rawNumber) ?: continue
                    val rawName = if (nameCol >= 0) cursor.getString(nameCol)?.trim() else null
                    val displayName = rawName?.takeIf { it.isNotEmpty() } ?: normalized
                    val existing = byE164[normalized]
                    if (existing == null || (existing.displayName == normalized && displayName != normalized)) {
                        byE164[normalized] = DeviceContact(
                            displayName = displayName,
                            phoneNumberE164 = normalized,
                        )
                    }
                }
            }

            byE164.values.toList()
        }

    fun normalizePhoneToE164Eg(rawInput: String): String? {
        val ascii = buildString {
            rawInput.trim().forEach { ch ->
                when (ch) {
                    in '٠'..'٩' -> append('0' + (ch - '٠'))
                    in '۰'..'۹' -> append('0' + (ch - '۰'))
                    else -> append(ch)
                }
            }
        }
        val compact = ascii.replace(Regex("[\\s\\-().]"), "")
        if (compact.isBlank()) return null

        val systemNormalized = PhoneNumberUtils.formatNumberToE164(compact, "EG")
        if (!systemNormalized.isNullOrBlank() &&
            systemNormalized.length <= 25 &&
            systemNormalized.matches(Regex("^\\+[1-9]\\d{6,14}$"))
        ) {
            return systemNormalized
        }

        val fallback = when {
            compact.startsWith("+") -> "+" + compact.drop(1).filter { it.isDigit() }
            compact.startsWith("00") -> "+" + compact.drop(2).filter { it.isDigit() }
            compact.startsWith("0") -> "+20" + compact.filter { it.isDigit() }.trimStart('0')
            else -> "+20" + compact.filter { it.isDigit() }
        }
        return if (fallback.length <= 25 && fallback.matches(Regex("^\\+[1-9]\\d{6,14}$"))) {
            fallback
        } else {
            null
        }
    }
}
