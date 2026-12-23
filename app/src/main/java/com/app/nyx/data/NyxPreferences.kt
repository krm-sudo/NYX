package com.app.nyx.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom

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
        get() = NyxThemeMode.fromId(prefs.getString(KEY_THEME_MODE, NyxThemeMode.DARK.id))
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.id).apply()
        }

    var shieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_SHIELD_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SHIELD_ENABLED, value).apply()
        }

    var lockEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCK_ENABLED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LOCK_ENABLED, value).apply()
        }

    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, value).apply()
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
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_LAST_PHONE = "last_phone"
    }
}
