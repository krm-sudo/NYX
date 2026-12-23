package com.app.nyx.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.app.nyx.data.NyxLocalStore

/**
 * Companion NotificationListenerService:
 * Captures all Android notifications into the NYX Notif Vault & auto-extracts 4-8 digit OTP codes.
 */
class NyxNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val body = bigText.ifBlank { normalText }

        if (title.isBlank() && body.isBlank()) return

        val appLabel = resolveAppLabel(pkg)
        val otp = extractOtp("$title $body")
        val isChat = CHAT_PACKAGES.contains(pkg)

        NyxLocalStore.getInstance(applicationContext).insertNotification(
            packageName = pkg,
            appLabel = appLabel,
            title = title.ifBlank { appLabel },
            text = body,
            otpCode = otp,
            isChatApp = isChat,
            timestamp = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrElse { pkg.substringAfterLast('.') }
    }

    companion object {
        private val CHAT_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "org.telegram.messenger",
            "org.telegram.messenger.web",
            "com.instagram.android",
            "com.facebook.orca",
            "jp.naver.line.android",
            "com.discord"
        )

        private val OTP_KEYWORD_REGEX = Regex(
            "(?i)(otp|kode|code|verifikasi|verification|pin|sandi|rahasia|auth|login|masuk|token)[^0-9]{0,24}([0-9]{4,8})"
        )
        private val OTP_FALLBACK_REGEX = Regex("(?<!\\d)(\\d{6})(?!\\d)")

        fun extractOtp(text: String): String {
            val match = OTP_KEYWORD_REGEX.find(text)
            if (match != null) return match.groupValues[2]
            if (text.contains("OTP", ignoreCase = true) ||
                text.contains("kode", ignoreCase = true) ||
                text.contains("code", ignoreCase = true)
            ) {
                return OTP_FALLBACK_REGEX.find(text)?.groupValues?.get(1).orEmpty()
            }
            return ""
        }

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            val expected = ComponentName(context, NyxNotificationListener::class.java).flattenToString()
            return flat.contains(expected) || flat.contains(context.packageName)
        }
    }
}
