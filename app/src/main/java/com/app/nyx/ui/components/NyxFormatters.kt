package com.app.nyx.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object NyxFormatters {
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateTimeFmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
    private val shortDateFmt = SimpleDateFormat("dd MMM", Locale.getDefault())

    private val avatarColors = listOf(
        Color(0xFF5E5CE6),
        Color(0xFF5E6AD2),
        Color(0xFF30D158),
        Color(0xFFFF9F0A),
        Color(0xFFFF375F),
        Color(0xFFBF5AF2),
        Color(0xFF64D2FF),
        Color(0xFFFF6961)
    )

    fun formatTimestamp(ms: Long): String {
        if (ms <= 0L) return ""
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = ms }
        return if (
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        ) {
            timeFmt.format(Date(ms))
        } else {
            shortDateFmt.format(Date(ms))
        }
    }

    fun formatFullDateTime(ms: Long): String {
        if (ms <= 0L) return ""
        return dateTimeFmt.format(Date(ms))
    }

    fun avatarColorFor(seed: String): Color {
        val idx = abs(seed.hashCode()) % avatarColors.size
        return avatarColors[idx]
    }

    fun initialsFor(name: String): String {
        val cleanWords = name.trim()
            .split(Regex("\\s+"))
            .map { word -> word.filter { it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        return when {
            cleanWords.isEmpty() -> "?"
            cleanWords.size == 1 -> cleanWords[0].take(2).uppercase()
            else -> "${cleanWords[0].first()}${cleanWords[1].first()}".uppercase()
        }
    }

    fun mediaBadgeLabel(mediaType: String, isViewOnce: Boolean): String {
        val base = when (mediaType) {
            "image" -> "Foto"
            "video" -> "Video"
            "audio" -> "Voice Note"
            "sticker" -> "Stiker"
            "document" -> "Dokumen"
            else -> "Media"
        }
        return if (isViewOnce) "Sekali Lihat • $base" else base
    }

    fun copyToClipboard(context: Context, label: String, text: String, toastMessage: String = "Disalin") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }
}


fun formatChatTime(ms: Long): String = NyxFormatters.formatTimestamp(ms)

fun formatDayHeader(ms: Long): String {
    if (ms <= 0L) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = ms }
    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Hari ini"
        sameYear && dayDiff == 1 -> "Kemarin"
        sameYear -> SimpleDateFormat("dd MMM", Locale("id", "ID")).format(Date(ms))
        else -> SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date(ms))
    }
}
