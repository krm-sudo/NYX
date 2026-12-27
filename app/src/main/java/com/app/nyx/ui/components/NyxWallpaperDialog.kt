package com.app.nyx.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.app.nyx.data.NyxPreferences
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class WallpaperPreset(
    val id: String,
    val label: String,
    val darkColors: List<Color>,
    val lightColors: List<Color>,
    val hasPattern: Boolean = false
)

val WALLPAPER_PRESETS = listOf(
    WallpaperPreset(
        id = "nyx",
        label = "Nyx",
        darkColors = listOf(Color(0xFF15141A), Color(0xFF111114), Color(0xFF16131D)),
        lightColors = listOf(Color(0xFFF3F1F8), Color(0xFFF7F7FA), Color(0xFFEEEBF6)),
        hasPattern = true
    ),
    WallpaperPreset(
        id = "solid",
        label = "Polos",
        darkColors = listOf(Color(0xFF141415), Color(0xFF141415)),
        lightColors = listOf(Color(0xFFFAFAFA), Color(0xFFFAFAFA)),
        hasPattern = false
    ),
    WallpaperPreset(
        id = "midnight",
        label = "Midnight",
        darkColors = listOf(Color(0xFF111626), Color(0xFF0D101B)),
        lightColors = listOf(Color(0xFFE8EEF8), Color(0xFFF4F7FC)),
        hasPattern = true
    ),
    WallpaperPreset(
        id = "aurora",
        label = "Aurora",
        darkColors = listOf(Color(0xFF1B162C), Color(0xFF111A22)),
        lightColors = listOf(Color(0xFFEDE7FA), Color(0xFFE6F4F1)),
        hasPattern = true
    ),
    WallpaperPreset(
        id = "ocean",
        label = "Ocean",
        darkColors = listOf(Color(0xFF0E212D), Color(0xFF0D141B)),
        lightColors = listOf(Color(0xFFE2F1F8), Color(0xFFF0F7FA)),
        hasPattern = true
    ),
    WallpaperPreset(
        id = "obsidian",
        label = "Obsidian",
        darkColors = listOf(Color(0xFF0B0B0D), Color(0xFF131316)),
        lightColors = listOf(Color(0xFFECECEF), Color(0xFFF5F5F7)),
        hasPattern = false
    )
)

fun wallpaperLabelForSpec(spec: String): String {
    return when {
        spec.startsWith("file:") || spec.startsWith("uri:") -> "Foto Galeri"
        spec.isBlank() || spec == "telegram" || spec == "default" || spec == "nyx" -> "Nyx"
        else -> WALLPAPER_PRESETS.firstOrNull { it.id == spec.lowercase() }?.label ?: "Nyx"
    }
}

/**
 * Renders chat wallpaper:
 * - Supports local copied files (`file:<path>`) so gallery photos never expire across restarts
 * - Preserves legacy `uri:<contentUri>` support
 * - Renders vector-patterned presets (`nyx`, `midnight`, `aurora`, `ocean`, `solid`, `obsidian`)
 */
@Composable
fun ChatWallpaperLayer(
    spec: String,
    dim: Float,
    isDark: Boolean,
    fallbackColor: Color
) {
    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val isLocalFile = spec.startsWith("file:")
        val isContentUri = spec.startsWith("uri:")
        if (isLocalFile || isContentUri) {
            val fileModel = remember(spec) {
                if (isLocalFile) File(spec.removePrefix("file:")) else null
            }
            val validLocal = fileModel != null && fileModel.exists() && fileModel.length() > 0L
            if (validLocal) {
                AsyncImage(
                    model = fileModel,
                    contentDescription = "Wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f)))
                )
            } else if (isContentUri) {
                val uriStr = spec.removePrefix("uri:")
                AsyncImage(
                    model = Uri.parse(uriStr),
                    contentDescription = "Wallpaper",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f)))
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(fallbackColor))
            }
        } else {
            val normalizedId = when (spec.lowercase()) {
                "", "telegram", "default", "nyx" -> "nyx"
                else -> spec.lowercase()
            }
            val preset = WALLPAPER_PRESETS.firstOrNull { it.id == normalizedId } ?: WALLPAPER_PRESETS.first()
            val gradColors = if (isDark) preset.darkColors else preset.lightColors

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(gradColors))
            )

            if (preset.hasPattern) {
                val patternTint = if (isDark) Color(0xFFEDEDED).copy(alpha = 0.055f) else Color(0xFF171717).copy(alpha = 0.06f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cell = 68.dp.toPx()
                    val cols = (size.width / cell).toInt() + 2
                    val rows = (size.height / cell).toInt() + 2
                    val stroke = Stroke(width = 1.25.dp.toPx())

                    for (r in 0..rows) {
                        val offsetX = if (r % 2 == 0) 0f else cell * 0.5f
                        for (col in 0..cols) {
                            val cx = col * cell + offsetX
                            val cy = r * cell
                            when ((r * 3 + col) % 5) {
                                0 -> {
                                    drawRoundRect(
                                        color = patternTint,
                                        topLeft = Offset(cx - 9.dp.toPx(), cy - 7.dp.toPx()),
                                        size = Size(18.dp.toPx(), 13.dp.toPx()),
                                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                        style = stroke
                                    )
                                }
                                1 -> {
                                    drawCircle(
                                        color = patternTint,
                                        radius = 6.5.dp.toPx(),
                                        center = Offset(cx, cy),
                                        style = stroke
                                    )
                                    drawCircle(
                                        color = patternTint,
                                        radius = 2.dp.toPx(),
                                        center = Offset(cx + 10.dp.toPx(), cy - 6.dp.toPx())
                                    )
                                }
                                2 -> {
                                    val s = 6.5.dp.toPx()
                                    val path = Path().apply {
                                        moveTo(cx, cy - s)
                                        lineTo(cx + s * 0.72f, cy)
                                        lineTo(cx, cy + s)
                                        lineTo(cx - s * 0.72f, cy)
                                        close()
                                    }
                                    drawPath(path, color = patternTint, style = stroke)
                                }
                                3 -> {
                                    drawRoundRect(
                                        color = patternTint,
                                        topLeft = Offset(cx - 6.dp.toPx(), cy - 2.dp.toPx()),
                                        size = Size(12.dp.toPx(), 9.dp.toPx()),
                                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                        style = stroke
                                    )
                                    drawArc(
                                        color = patternTint,
                                        startAngle = 180f,
                                        sweepAngle = 180f,
                                        useCenter = false,
                                        topLeft = Offset(cx - 4.dp.toPx(), cy - 7.dp.toPx()),
                                        size = Size(8.dp.toPx(), 8.dp.toPx()),
                                        style = stroke
                                    )
                                }
                                else -> {
                                    val w = 16.dp.toPx()
                                    val h = 9.dp.toPx()
                                    drawOval(
                                        color = patternTint,
                                        topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                        size = Size(w, h),
                                        style = stroke
                                    )
                                    drawCircle(
                                        color = patternTint,
                                        radius = 2.4.dp.toPx(),
                                        center = Offset(cx, cy),
                                        style = stroke
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (dim > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isDark) Color.Black.copy(alpha = (dim * 0.55f).coerceIn(0f, 0.65f))
                            else Color.Black.copy(alpha = (dim * 0.16f).coerceIn(0f, 0.25f))
                        )
                )
            }
        }
    }
}

/**
 * Reusable Wallpaper Picker Dialog used by:
 * - Chat room 3-dot menu (single chat room only)
 * - Setelan -> Wallpaper Chat (all chat rooms at once)
 * Uses native Android Photo Picker (`PickVisualMedia.ImageOnly`) and copies chosen photo to
 * internal storage (`file:<path>`) so it loads immediately and never loses permission.
 */
@Composable
fun WallpaperPickerDialog(
    title: String,
    subtitle: String,
    initialSpec: String,
    initialDim: Float,
    scopeKey: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSave: (spec: String, dim: Float) -> Unit
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var draftSpec by remember(initialSpec) {
        mutableStateOf(if (initialSpec.isBlank() || initialSpec == "telegram") "nyx" else initialSpec)
    }
    var draftDim by remember(initialDim) { mutableFloatStateOf(initialDim) }
    var copyingPhoto by remember { mutableStateOf(false) }

    val smoothDim by animateFloatAsState(
        targetValue = draftDim,
        animationSpec = AppleMotion.Smooth,
        label = "wp_dialog_dim_smooth"
    )

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            copyingPhoto = true
            scope.launch {
                val savedSpec: String? = withContext(Dispatchers.IO) {
                    NyxPreferences(context).copyWallpaperPhoto(context, uri, scopeKey)
                }
                copyingPhoto = false
                if (savedSpec != null) {
                    draftSpec = savedSpec
                } else {
                    Toast.makeText(context, "Gagal memuat foto dari galeri", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.60f))
                .clickable { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(22.dp))
                    .clickable(enabled = false) {}
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = c.textPrimary,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            color = c.textMuted,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                            .bouncyClickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Close,
                            contentDescription = "Tutup",
                            tint = c.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Live Preview Stage
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                ) {
                    ChatWallpaperLayer(
                        spec = draftSpec,
                        dim = smoothDim,
                        isDark = c.isDark,
                        fallbackColor = c.background
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp))
                                .background(c.bubbleIncoming)
                                .border(1.dp, c.divider, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Preview tampilan ruang chat",
                                color = c.textPrimary,
                                fontSize = 13.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.End)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 4.dp, bottomStart = 14.dp))
                                .background(c.bubbleOutgoing)
                                .border(1.dp, c.accentBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomEnd = 4.dp, bottomStart = 14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Cakep, langsung cocok!",
                                color = c.textPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Photo Picker CTA button (opens native Android Photo Picker)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.accentSoft)
                        .border(1.dp, c.accentBorder, RoundedCornerShape(12.dp))
                        .bouncyClickable(enabled = !copyingPhoto, scaleDown = 0.97f) {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Wallpaper,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (copyingPhoto) "Memuat foto..." else "Pilih Foto dari Galeri",
                        color = c.accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Pattern Presets
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(WALLPAPER_PRESETS, key = { it.id }) { preset ->
                        val selected = draftSpec == preset.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(56.dp)
                                .bouncyClickable { draftSpec = preset.id }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            if (c.isDark) preset.darkColors else preset.lightColors
                                        )
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) c.accent else c.hairlineStrong,
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = NyxIcons.Check,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = preset.label,
                                color = if (selected) c.textPrimary else c.textMuted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Dim slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Redupkan Latar", color = c.textSecondary, fontSize = 13.5.sp)
                        Text(
                            text = "${(smoothDim * 100).toInt()}%",
                            color = c.textMuted,
                            fontFamily = NyxMonoFontFamily,
                            fontSize = 12.sp
                        )
                    }
                    Slider(
                        value = draftDim,
                        onValueChange = { draftDim = it },
                        valueRange = 0f..0.85f,
                        colors = SliderDefaults.colors(
                            thumbColor = c.ctaBg,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.surfaceElevated
                        )
                    )
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(c.surfaceElevated)
                            .border(1.dp, c.divider, RoundedCornerShape(11.dp))
                            .bouncyClickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Batal",
                            color = c.textSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.4f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(c.ctaBg)
                            .bouncyClickable(enabled = !copyingPhoto) {
                                onSave(draftSpec, draftDim)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = confirmLabel,
                            color = c.ctaText,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
