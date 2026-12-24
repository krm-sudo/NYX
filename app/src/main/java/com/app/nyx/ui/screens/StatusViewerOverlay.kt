package com.app.nyx.ui.screens

import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.WaStatusGroup
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.launch
import java.io.File

/**
 * Full-screen Ghost Mode WhatsApp Status Viewer (Foto, Video & Teks):
 * - Tap left/right halves to step through all captured statuses from the sender
 * - Zero WhatsApp read receipt sent (captured silently via status@broadcast)
 * - 1-Tap Simpan ke Galeri for both Foto (Pictures/NYX) and Video (Movies/NYX)
 */
@Composable
fun StatusViewerOverlay(
    group: WaStatusGroup,
    onDismiss: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val orderedItems = remember(group.items) { group.items.sortedBy { it.timestamp } }
    if (orderedItems.isEmpty()) {
        onDismiss()
        return
    }

    var currentIndex by remember(group.senderJid) { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, orderedItems.lastIndex)
    val item = orderedItems[safeIndex]
    var saving by remember(item.id) { mutableStateOf(false) }
    var savedOnce by remember(item.id) { mutableStateOf(false) }

    val mediaFile = remember(item.mediaPath) {
        if (item.mediaPath.isNotBlank()) File(item.mediaPath) else null
    }
    val hasMedia = mediaFile != null && mediaFile.exists() && mediaFile.length() > 0L

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0B))
    ) {
        // 1. Main Status Media / Text Canvas
        when {
            item.mediaType == "video" && hasMedia && mediaFile != null -> {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                            }
                        }
                    },
                    update = { vv ->
                        val targetUri = Uri.fromFile(mediaFile)
                        if (vv.tag != item.id) {
                            vv.tag = item.id
                            vv.setVideoURI(targetUri)
                            vv.start()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            item.mediaType == "image" && hasMedia && mediaFile != null -> {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(mediaFile)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Status Foto",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            item.mediaType == "text" || !hasMedia -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF231838),
                                    Color(0xFF141418),
                                    Color(0xFF0E0E10)
                                )
                            )
                        )
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.text.ifBlank {
                            if (item.mediaType == "video") "Mengunduh video status..."
                            else if (item.mediaType == "image") "Mengunduh foto status..."
                            else "Status WhatsApp"
                        },
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 33.sp,
                        color = Color(0xFFEDEDED),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // 2. Invisible Left / Right Tap Navigation Zones
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 110.dp, bottom = 120.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (safeIndex > 0) currentIndex = safeIndex - 1
                    }
            )
            Box(
                modifier = Modifier
                    .weight(2f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (safeIndex < orderedItems.lastIndex) {
                            currentIndex = safeIndex + 1
                        } else {
                            onDismiss()
                        }
                    }
            )
        }

        // 3. Top Scrim + Progress Segments + Sender Header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                orderedItems.forEachIndexed { idx, _ ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx <= safeIndex) Color(0xFFEDEDED)
                                else Color.White.copy(alpha = 0.28f)
                            )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasAvatar = group.avatarPath.isNotBlank() && File(group.avatarPath).exists()
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF251F36))
                        .border(1.dp, palette.accent.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasAvatar) {
                        AsyncImage(
                            model = File(group.avatarPath),
                            contentDescription = group.senderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = NyxFormatters.initialsFor(group.senderName),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFEDEDED)
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = group.senderName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFEDEDED),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.isDeleted) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.danger.copy(alpha = 0.25f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Dihapus",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.danger
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(
                                when (item.mediaType) {
                                    "video" -> "Video"
                                    "image" -> "Foto"
                                    "audio" -> "Audio"
                                    else -> "Teks"
                                }
                            )
                            append(" · ")
                            append(NyxFormatters.formatTimestamp(item.timestamp))
                            append(" · Nyx Mode")
                        },
                        fontSize = 12.sp,
                        color = Color(0xFFA1A1A6)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .bouncyClickable(scaleDown = 0.90f, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Close,
                        contentDescription = "Tutup",
                        tint = Color(0xFFEDEDED),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 4. Bottom Scrim + Caption + Save to Gallery Action
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (item.mediaType != "text" && item.text.isNotBlank()) {
                Text(
                    text = item.text,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = Color(0xFFEDEDED),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            if (hasMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (savedOnce) Color(0xFF1D3329) else Color(0xFFEDEDED))
                        .then(
                            if (savedOnce) Modifier.border(1.dp, Color(0x4D6EE7B7), RoundedCornerShape(12.dp))
                            else Modifier
                        )
                        .bouncyClickable(scaleDown = 0.96f) {
                            if (saving) return@bouncyClickable
                            saving = true
                            scope.launch {
                                NyxEngineClient.saveStatusToGallery(context, item)
                                    .onSuccess { savedPath ->
                                        savedOnce = true
                                        Toast.makeText(
                                            context,
                                            "Tersimpan di $savedPath",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Gagal menyimpan status",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                saving = false
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (savedOnce) NyxIcons.Check else NyxIcons.Download,
                        contentDescription = null,
                        tint = if (savedOnce) Color(0xFF6EE7B7) else Color(0xFF0F0F10),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            saving -> "Menyimpan..."
                            savedOnce -> "Tersimpan di Galeri"
                            item.mediaType == "video" -> "Download Video ke Galeri"
                            else -> "Download Foto ke Galeri"
                        },
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (savedOnce) Color(0xFF6EE7B7) else Color(0xFF0F0F10)
                    )
                }
            } else if (item.mediaType == "text" && item.text.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFEDEDED))
                        .bouncyClickable(scaleDown = 0.96f) {
                            NyxFormatters.copyToClipboard(context, "Status WA", item.text, "Teks status disalin")
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = NyxIcons.Copy,
                        contentDescription = null,
                        tint = Color(0xFF0F0F10),
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Salin Teks Status",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0F0F10)
                    )
                }
            }
        }
    }
}
