package com.app.nyx.data

import androidx.compose.runtime.Immutable

@Immutable
data class EngineStatus(
    val engineReachable: Boolean = false,
    val connected: Boolean = false,
    val loggedIn: Boolean = false,
    val jid: String = "",
    val pushName: String = "",
    val pairingCode: String = "",
    val lastError: String = "",
    val messageCount: Int = 0,
    val deletedCount: Int = 0,
    val viewOnceCount: Int = 0
)

@Immutable
data class PairResult(
    val ok: Boolean,
    val code: String = "",
    val alreadyLoggedIn: Boolean = false,
    val error: String = ""
)

@Immutable
data class WaChatSummary(
    val chatJid: String,
    val chatName: String,
    val lastText: String,
    val lastMediaType: String,
    val lastTimestamp: Long,
    val totalCount: Int,
    val deletedCount: Int,
    val viewOnceCount: Int,
    val unreadCount: Int = 0,
    val avatarPath: String = ""
)

@Immutable
data class TypingState(
    val chatJid: String,
    val senderJid: String,
    val senderName: String,
    val media: String = "text", // "text" or "audio"
    val updatedAt: Long = 0L
)

@Immutable
data class WaMessage(
    val id: String,
    val chatJid: String,
    val chatName: String,
    val senderJid: String,
    val senderName: String,
    val isFromMe: Boolean,
    val text: String,
    val mediaType: String,
    val mimeType: String,
    val mediaPath: String,
    val isViewOnce: Boolean,
    val isDeleted: Boolean,
    val deletedAt: Long,
    val timestamp: Long,
    val quotedId: String = "",
    val quotedSender: String = "",
    val quotedText: String = "",
    val reactions: String = "",
    val audioDuration: Int = 0,
    val isPtt: Boolean = false,
    val audioWaveform: String = "",
    val mentionsJson: String = ""
)

@Immutable
data class CapturedNotification(
    val id: Long,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val otpCode: String,
    val isChatApp: Boolean,
    val timestamp: Long
)


@Immutable
data class WaStatusItem(
    val id: String,
    val senderJid: String,
    val senderName: String,
    val text: String,
    val mediaType: String,
    val mimeType: String,
    val mediaPath: String,
    val isDeleted: Boolean,
    val timestamp: Long,
    val avatarPath: String = ""
)

@Immutable
data class WaStatusGroup(
    val senderJid: String,
    val senderName: String,
    val avatarPath: String,
    val latestTimestamp: Long,
    val items: List<WaStatusItem>
)

enum class NyxTab(val label: String) {
    CHATS("Pesan"),
    DELETED("Dihapus"),
    VIEW_ONCE("Media"),
    SETTINGS("Setelan")
}

enum class NyxThemeMode(val id: String, val label: String) {
    SYSTEM("system", "Sistem"),
    DARK("dark", "Gelap"),
    OLED("oled", "Obsidian"),
    LIGHT("light", "Terang");

    companion object {
        fun fromId(id: String?): NyxThemeMode = entries.firstOrNull { it.id == id } ?: DARK
    }
}
