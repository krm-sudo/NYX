package com.app.nyx.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, 100% local Android Contacts sync for Nyx.
 * Maps normalized phone numbers from the user's device address book to display names
 * so chats, statuses, and group senders match the exact names saved on the phone.
 */
object NyxContactResolver {
    @Volatile
    private var phoneToName: Map<String, String> = emptyMap()

    fun hasPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun syncFromDevice(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext false
        val map = HashMap<String, String>(256)
        runCatching {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (nameIdx < 0 || numIdx < 0) return@use
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx)?.trim().orEmpty()
                    val rawNum = cursor.getString(numIdx)?.trim().orEmpty()
                    if (name.isEmpty() || rawNum.isEmpty()) continue
                    val digits = extractDigits(rawNum)
                    if (digits.length < 7) continue
                    map.putIfAbsent(digits, name)
                    if (digits.startsWith("0") && digits.length >= 9) {
                        map.putIfAbsent("62" + digits.substring(1), name)
                    } else if (digits.startsWith("62") && digits.length >= 10) {
                        map.putIfAbsent("0" + digits.substring(2), name)
                    }
                    if (digits.length >= 10) {
                        map.putIfAbsent("tail:" + digits.takeLast(10), name)
                    }
                }
            }
        }
        if (map.isNotEmpty()) {
            phoneToName = map
            true
        } else {
            false
        }
    }

    fun lookupName(jidOrPhone: String): String? {
        val cache = phoneToName
        if (cache.isEmpty() || jidOrPhone.isBlank()) return null
        if (jidOrPhone.endsWith("@g.us")) return null
        val userPart = jidOrPhone.substringBefore("@").substringBefore(":")
        val digits = extractDigits(userPart)
        if (digits.length < 7) return null
        cache[digits]?.let { return it }
        if (digits.startsWith("0") && digits.length >= 9) {
            cache["62" + digits.substring(1)]?.let { return it }
        }
        if (digits.length >= 10) {
            cache["tail:" + digits.takeLast(10)]?.let { return it }
        }
        return null
    }

    fun resolveChatName(chatJid: String, currentName: String): String {
        if (chatJid.endsWith("@g.us")) return currentName
        lookupName(chatJid)?.let { return it }
        val trimmed = currentName.trim()
        if (trimmed.startsWith("+") || (trimmed.length >= 8 && trimmed.all { it.isDigit() || it == ' ' || it == '-' })) {
            lookupName(trimmed)?.let { return it }
        }
        return currentName
    }

    fun resolveChats(list: List<WaChatSummary>): List<WaChatSummary> {
        if (phoneToName.isEmpty() || list.isEmpty()) return list
        return list.map { chat ->
            val resolved = resolveChatName(chat.chatJid, chat.chatName)
            if (resolved != chat.chatName) chat.copy(chatName = resolved) else chat
        }
    }

    fun resolveMessages(list: List<WaMessage>): List<WaMessage> {
        if (phoneToName.isEmpty() || list.isEmpty()) return list
        return list.map { msg ->
            val newChatName = resolveChatName(msg.chatJid, msg.chatName)
            val newSenderName = if (msg.isFromMe) {
                msg.senderName
            } else {
                lookupName(msg.senderJid) ?: resolveChatName(msg.senderJid, msg.senderName)
            }
            if (newChatName != msg.chatName || newSenderName != msg.senderName) {
                msg.copy(chatName = newChatName, senderName = newSenderName)
            } else {
                msg
            }
        }
    }

    fun resolveStatusGroups(list: List<WaStatusGroup>): List<WaStatusGroup> {
        if (phoneToName.isEmpty() || list.isEmpty()) return list
        return list.map { grp ->
            val resolved = resolveChatName(grp.senderJid, grp.senderName)
            if (resolved != grp.senderName) {
                grp.copy(
                    senderName = resolved,
                    items = grp.items.map { it.copy(senderName = resolved) }
                )
            } else {
                grp
            }
        }
    }

    private fun extractDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') sb.append(ch)
        }
        return sb.toString()
    }
}
