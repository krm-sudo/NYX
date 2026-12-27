package com.app.nyx.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, 100% local Android Contacts sync for Nyx.
 * Maps normalized phone numbers from the user's device address book to display names
 * so chats, statuses, and group senders always match the exact names saved on the phone
 * and never regress to raw numbers or placeholder push names when new messages arrive.
 */
object NyxContactResolver {
    @Volatile
    private var phoneToName: Map<String, String> = emptyMap()

    // Sticky JID -> verified human name cache so a contact never reverts to "Name" or raw digits
    private val stickyJidToName = ConcurrentHashMap<String, String>()

    fun isEmpty(): Boolean = phoneToName.isEmpty()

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
                    var digits = extractDigits(rawNum)
                    if (digits.startsWith("00") && digits.length > 9) {
                        digits = digits.substring(2)
                    }
                    if (digits.length < 7) continue
                    map.putIfAbsent(digits, name)
                    if (digits.startsWith("0") && digits.length >= 9) {
                        map.putIfAbsent("62" + digits.substring(1), name)
                    } else if (digits.startsWith("62") && digits.length >= 10) {
                        map.putIfAbsent("0" + digits.substring(2), name)
                    } else if (digits.startsWith("8") && digits.length in 9..13) {
                        map.putIfAbsent("62$digits", name)
                        map.putIfAbsent("0$digits", name)
                    }
                    if (digits.length >= 10) {
                        map.putIfAbsent("tail10:" + digits.takeLast(10), name)
                    }
                    if (digits.length >= 9) {
                        map.putIfAbsent("tail9:" + digits.takeLast(9), name)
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
        } else if (digits.startsWith("62") && digits.length >= 10) {
            cache["0" + digits.substring(2)]?.let { return it }
        }
        if (digits.length >= 10) {
            cache["tail10:" + digits.takeLast(10)]?.let { return it }
        }
        if (digits.length >= 9) {
            cache["tail9:" + digits.takeLast(9)]?.let { return it }
        }
        return null
    }

    private fun isPlaceholderOrPhone(name: String): Boolean {
        val t = name.trim()
        if (t.isEmpty()) return true
        val lower = t.lowercase()
        if (lower == "name" || lower == "nama" || lower == "unknown" || lower == "~" || lower == ".") return true
        if (t.contains("@")) return true
        if (t.startsWith("+")) return true
        if (t.length >= 7 && t.all { it.isDigit() || it == ' ' || it == '-' || it == '(' || it == ')' }) return true
        return false
    }

    fun resolveChatName(chatJid: String, currentName: String): String {
        if (chatJid.endsWith("@g.us")) {
            val trimmed = currentName.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("Grup ")) {
                stickyJidToName[chatJid] = trimmed
                return trimmed
            }
            return stickyJidToName[chatJid] ?: currentName
        }

        // 1. Device address book match by JID phone number ALWAYS wins
        lookupName(chatJid)?.let {
            stickyJidToName[chatJid] = it
            return it
        }

        // 2. If currentName is a phone number string, match it against device contacts too
        val trimmed = currentName.trim()
        if (trimmed.startsWith("+") || (trimmed.length >= 7 && trimmed.all { it.isDigit() || it == ' ' || it == '-' })) {
            lookupName(trimmed)?.let {
                stickyJidToName[chatJid] = it
                return it
            }
        }

        // 3. If currentName is a real non-placeholder name, remember it; otherwise keep sticky name
        if (!isPlaceholderOrPhone(trimmed)) {
            stickyJidToName[chatJid] = trimmed
            return trimmed
        }
        stickyJidToName[chatJid]?.let { return it }
        return currentName
    }

    fun resolveChats(list: List<WaChatSummary>): List<WaChatSummary> {
        if (list.isEmpty()) return list
        return list.map { chat ->
            val resolved = resolveChatName(chat.chatJid, chat.chatName)
            if (resolved != chat.chatName) chat.copy(chatName = resolved) else chat
        }
    }

    private val mentionDigitsRegex = Regex("@([0-9]{7,18})")

    fun resolveMentionsInText(text: String, mentionsJson: String): String {
        if (text.isBlank() || !text.contains('@')) return text
        var out = text
        if (mentionsJson.isNotBlank()) {
            runCatching {
                val obj = JSONObject(mentionsJson)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val rawKey = keys.next()
                    val entry = obj.optJSONObject(rawKey) ?: continue
                    val pn = entry.optString("pn", "")
                    val engineName = entry.optString("name", "")
                    val resolvedName = (if (pn.isNotBlank()) lookupName(pn) else null)
                        ?: lookupName(rawKey)
                        ?: engineName.takeIf { it.isNotBlank() && !isPlaceholderOrPhone(it) }
                        ?: (if (pn.isNotBlank()) "+$pn" else null)
                    if (!resolvedName.isNullOrBlank()) {
                        out = out.replace("@$rawKey", "@$resolvedName")
                    }
                }
            }
        }
        if (out.contains('@') && phoneToName.isNotEmpty()) {
            out = mentionDigitsRegex.replace(out) { m ->
                val digits = m.groupValues[1]
                val found = lookupName(digits)
                if (!found.isNullOrBlank()) "@$found" else m.value
            }
        }
        return out
    }

    fun resolveMessages(list: List<WaMessage>): List<WaMessage> {
        if (list.isEmpty()) return list
        return list.map { msg ->
            val newChatName = resolveChatName(msg.chatJid, msg.chatName)
            val newSenderName = if (msg.isFromMe) {
                msg.senderName
            } else {
                lookupName(msg.senderJid) ?: resolveChatName(msg.senderJid, msg.senderName)
            }
            val newQuotedSender = if (msg.quotedSender.isNotBlank() && isPlaceholderOrPhone(msg.quotedSender)) {
                lookupName(msg.quotedSender) ?: msg.quotedSender
            } else {
                msg.quotedSender
            }
            val newText = resolveMentionsInText(msg.text, msg.mentionsJson)
            val newQuotedText = if (msg.quotedText.contains('@')) {
                resolveMentionsInText(msg.quotedText, "")
            } else {
                msg.quotedText
            }
            if (newChatName != msg.chatName || newSenderName != msg.senderName ||
                newQuotedSender != msg.quotedSender || newText != msg.text || newQuotedText != msg.quotedText
            ) {
                msg.copy(
                    chatName = newChatName,
                    senderName = newSenderName,
                    quotedSender = newQuotedSender,
                    text = newText,
                    quotedText = newQuotedText
                )
            } else {
                msg
            }
        }
    }

    fun resolveStatusGroups(list: List<WaStatusGroup>): List<WaStatusGroup> {
        if (list.isEmpty()) return list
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
