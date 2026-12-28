package com.app.nyx.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

enum class NyxLockMode(val id: String, val label: String, val subtitle: String) {
    OFF("off", "Nonaktif", "Buka langsung tanpa kunci"),
    BIOMETRIC_ONLY("biometric", "Biometrik / Kunci HP", "Sidik jari, wajah, atau kunci layar HP"),
    PIN_ONLY("pin", "PIN 4 Digit Nyx", "Keypad PIN khusus Nyx saja"),
    BOTH("both", "Biometrik + PIN Nyx", "Otomatis biometrik, PIN sebagai cadangan");


    companion object {
        fun fromId(raw: String?): NyxLockMode =
            entries.firstOrNull { it.id == raw } ?: OFF
    }
}

class NyxPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreateEngineToken(): String {
        val existing = prefs.getString(KEY_ENGINE_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_ENGINE_TOKEN, token).apply()
        return token
    }

    var themeMode: NyxThemeMode
        get() = NyxThemeMode.fromId(prefs.getString(KEY_THEME_MODE, NyxThemeMode.SYSTEM.id))
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.id).apply()
        }

    var shieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_SHIELD_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SHIELD_ENABLED, value).apply()
        }

    var lockMode: NyxLockMode
        get() {
            val saved = prefs.getString(KEY_LOCK_MODE, null)
            if (saved != null) return NyxLockMode.fromId(saved)
            // Backward compatibility with legacy boolean flags
            val legacyEnabled = prefs.getBoolean(KEY_LOCK_ENABLED, false)
            if (!legacyEnabled) return NyxLockMode.OFF
            return if (hasPin()) NyxLockMode.PIN_ONLY else NyxLockMode.BIOMETRIC_ONLY
        }
        set(value) {
            prefs.edit()
                .putString(KEY_LOCK_MODE, value.id)
                .putBoolean(KEY_LOCK_ENABLED, value != NyxLockMode.OFF)
                .putBoolean(
                    KEY_BIOMETRIC_ENABLED,
                    value == NyxLockMode.BIOMETRIC_ONLY || value == NyxLockMode.BOTH
                )
                .apply()
        }

    var lockEnabled: Boolean
        get() = lockMode != NyxLockMode.OFF
        set(value) {
            if (!value) lockMode = NyxLockMode.OFF
        }

    var biometricEnabled: Boolean
        get() = lockMode == NyxLockMode.BIOMETRIC_ONLY || lockMode == NyxLockMode.BOTH
        set(value) {
            if (value && lockMode == NyxLockMode.PIN_ONLY) lockMode = NyxLockMode.BOTH
        }

    var pinHash: String
        get() = prefs.getString(KEY_PIN_HASH, "") ?: ""
        private set(value) {
            prefs.edit().putString(KEY_PIN_HASH, value).apply()
        }

    fun hasPin(): Boolean = pinHash.isNotEmpty()

    fun setPin(pin: String) {
        pinHash = sha256("nyx_pin_v1:$pin")
    }

    fun clearPin() {
        pinHash = ""
    }

    fun verifyPin(pin: String): Boolean {
        val stored = pinHash
        if (stored.isEmpty()) return true
        return stored == sha256("nyx_pin_v1:$pin")
    }

    var lastPhoneInput: String
        get() = prefs.getString(KEY_LAST_PHONE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_PHONE, value).apply()
        }

    // ---- Pinned & Archived Chats ----
    fun getPinnedChats(): Set<String> =
        prefs.getStringSet(KEY_PINNED_CHATS, emptySet())?.toSet() ?: emptySet()

    fun togglePinChat(chatJid: String): Set<String> {
        val next = getPinnedChats().toMutableSet()
        if (!next.add(chatJid)) next.remove(chatJid)
        prefs.edit().putStringSet(KEY_PINNED_CHATS, next).apply()
        return next
    }

    fun getArchivedChats(): Set<String> =
        prefs.getStringSet(KEY_ARCHIVED_CHATS, emptySet())?.toSet() ?: emptySet()

    fun getDownloadedViewOnceIds(): Set<String> =
        prefs.getStringSet(KEY_DOWNLOADED_VO_IDS, emptySet())?.toSet() ?: emptySet()

    fun markViewOnceDownloaded(msgId: String): Set<String> {
        if (msgId.isBlank()) return getDownloadedViewOnceIds()
        val next = getDownloadedViewOnceIds().toMutableSet()
        next.add(msgId)
        prefs.edit().putStringSet(KEY_DOWNLOADED_VO_IDS, next).apply()
        return next
    }

    fun toggleArchiveChat(chatJid: String): Set<String> {
        val next = getArchivedChats().toMutableSet()
        val nowArchived = next.add(chatJid)
        if (!nowArchived) next.remove(chatJid)
        prefs.edit().putStringSet(KEY_ARCHIVED_CHATS, next).apply()
        // If archived, unpin automatically like WhatsApp/Telegram
        if (nowArchived) {
            val pins = getPinnedChats().toMutableSet()
            if (pins.remove(chatJid)) {
                prefs.edit().putStringSet(KEY_PINNED_CHATS, pins).apply()
            }
        }
        return next
    }

    fun removeChatMetadata(chatJid: String) {
        val pins = getPinnedChats().toMutableSet().apply { remove(chatJid) }
        val arch = getArchivedChats().toMutableSet().apply { remove(chatJid) }
        prefs.edit()
            .putStringSet(KEY_PINNED_CHATS, pins)
            .putStringSet(KEY_ARCHIVED_CHATS, arch)
            .remove(KEY_WP_PREFIX + chatJid)
            .remove(KEY_WP_DIM_PREFIX + chatJid)
            .apply()
    }

    // ---- Chat Wallpapers (per-chat or global) ----
    fun getGlobalWallpaperSpec(): String =
        prefs.getString(KEY_WP_GLOBAL, "nyx") ?: "nyx"

    fun getGlobalWallpaperDim(): Float =
        prefs.getFloat(KEY_WP_DIM_GLOBAL, 0.45f)

    fun setGlobalWallpaper(spec: String, dim: Float, clearPerChatOverrides: Boolean = true) {
        val editor = prefs.edit()
            .putString(KEY_WP_GLOBAL, spec)
            .putFloat(KEY_WP_DIM_GLOBAL, dim)
        if (clearPerChatOverrides) {
            prefs.all.keys.forEach { k ->
                if (k.startsWith(KEY_WP_PREFIX) || k.startsWith(KEY_WP_DIM_PREFIX)) {
                    editor.remove(k)
                }
            }
        }
        editor.apply()
    }

    fun getWallpaperSpec(chatJid: String): String {
        val perChat = prefs.getString(KEY_WP_PREFIX + chatJid, null)
        if (!perChat.isNullOrBlank()) return perChat
        return prefs.getString(KEY_WP_GLOBAL, "nyx") ?: "nyx"
    }

    fun getWallpaperDim(chatJid: String): Float {
        if (prefs.contains(KEY_WP_DIM_PREFIX + chatJid)) {
            return prefs.getFloat(KEY_WP_DIM_PREFIX + chatJid, 0.45f)
        }
        return prefs.getFloat(KEY_WP_DIM_GLOBAL, 0.45f)
    }

    fun setWallpaper(chatJid: String, spec: String, dim: Float, applyToAll: Boolean) {
        if (applyToAll) {
            setGlobalWallpaper(spec, dim, clearPerChatOverrides = true)
            return
        }
        prefs.edit()
            .putString(KEY_WP_PREFIX + chatJid, spec)
            .putFloat(KEY_WP_DIM_PREFIX + chatJid, dim)
            .apply()
    }

    fun copyWallpaperPhoto(context: Context, uri: Uri, scopeKey: String): String? {
        return runCatching {
            val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            val safeKey = sha256(scopeKey).take(16)
            val dest = File(dir, "wp_${safeKey}_${System.currentTimeMillis()}.jpg")
            // Clean up older copies for this scope so storage stays tidy
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith("wp_${safeKey}_") && f.absolutePath != dest.absolutePath) {
                    runCatching { f.delete() }
                }
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (dest.exists() && dest.length() > 0L) "file:${dest.absolutePath}" else null
        }.getOrNull()
    }

    fun clearAllAppChatData() {
        val editor = prefs.edit()
            .remove(KEY_PINNED_CHATS)
            .remove(KEY_ARCHIVED_CHATS)
            .remove(KEY_DOWNLOADED_VO_IDS)
            .remove(KEY_WP_GLOBAL)
            .remove(KEY_WP_DIM_GLOBAL)
        prefs.all.keys.forEach { k ->
            if (k.startsWith(KEY_WP_PREFIX) || k.startsWith(KEY_WP_DIM_PREFIX)) {
                editor.remove(k)
            }
        }
        editor.apply()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "nyx_prefs_v1"
        private const val KEY_ENGINE_TOKEN = "engine_token"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SHIELD_ENABLED = "shield_enabled"
        private const val KEY_LOCK_ENABLED = "lock_enabled"
        private const val KEY_LOCK_MODE = "lock_mode_v2"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_LAST_PHONE = "last_phone"
        private const val KEY_PINNED_CHATS = "pinned_chats"
        private const val KEY_ARCHIVED_CHATS = "archived_chats"
        private const val KEY_DOWNLOADED_VO_IDS = "downloaded_vo_ids"
        private const val KEY_WP_GLOBAL = "wallpaper_global"
        private const val KEY_WP_DIM_GLOBAL = "wallpaper_dim_global"
        private const val KEY_WP_PREFIX = "wallpaper_chat_"
        private const val KEY_WP_DIM_PREFIX = "wallpaper_dim_chat_"
    }
}
