package com.app.nyx.ui.screens

import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ViewOnceMediaScreen(
    mediaMessages: List<WaMessage>,
    onPreviewMedia: (WaMessage) -> Unit,
    onDeleteSavedOnly: (List<WaMessage>) -> Unit,
    onClearAll: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    var onlyViewOnce by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val savedIds = remember(mediaMessages, showClearConfirm) {
        NyxEngineClient.getSavedMediaIds(context)
    }

    val filtered = remember(mediaMessages, onlyViewOnce) {
        mediaMessages.filter { msg ->
            (!onlyViewOnce || msg.isViewOnce) && msg.mediaPath.isNotBlank() && File(msg.mediaPath).exists()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 124.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(span = { GridItemSpan(2) }, key = "vo_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 12.dp, bottom = 8.dp)
            ) {
                if (showClearConfirm) {
                    val savedItems = filtered.filter { it.id in savedIds }
                    val unsavedCount = filtered.size - savedItems.size
                    AlertDialog(
                        onDismissRequest = { showClearConfirm = false },
                        containerColor = palette.surfaceElevated,
                        title = {
                            Text(
                                text = if (unsavedCount > 0) "Ada Media Belum Diunduh" else "Bersihkan Riwayat Media?",
                                color = palette.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        text = {
                            val msgText = when {
                                unsavedCount == 0 -> "Semua ${filtered.size} media di sini sudah tersimpan di Galeri. Bersihkan daftar sekarang?"
                                savedItems.isNotEmpty() -> "${savedItems.size} media sudah diunduh ke Galeri, tapi masih ada $unsavedCount media yang belum kamu unduh. Pilih hapus yang sudah diunduh saja atau hapus semua?"
                                else -> "Belum ada media di sini yang diunduh ke Galeri ($unsavedCount media). Tetap hapus semuanya dari Nyx?"
                            }
                            Text(text = msgText, color = palette.textSecondary)
                        },
                        confirmButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (unsavedCount > 0 && savedItems.isNotEmpty()) {
                                    TextButton(onClick = {
                                        showClearConfirm = false
                                        onDeleteSavedOnly(savedItems)
                                    }) {
                                        Text("Hapus yg Diunduh (${savedItems.size})", color = palette.accent, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                TextButton(onClick = {
                                    showClearConfirm = false
                                    onClearAll(onlyViewOnce)
                                }) {
                                    Text(
                                        text = if (unsavedCount > 0) "Hapus Semua" else "Bersihkan",
                                        color = palette.danger,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearConfirm = false }) {
                                Text("Batal", color = palette.textMuted)
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sekali Lihat",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        color = palette.textPrimary
                    )
                    if (filtered.isNotEmpty()) {
                        Text(
                            text = "Bersihkan",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.danger,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable { showClearConfirm = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                // Authentic iOS Segmented Control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.surface)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    IosSegmentItem("Semua Media", !onlyViewOnce, Modifier.weight(1f)) { onlyViewOnce = false }
                    IosSegmentItem("Khusus 1× View-Once", onlyViewOnce, Modifier.weight(1f)) { onlyViewOnce = true }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(2) }, key = "vo_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = NyxIcons.ViewOnceEye,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Belum Ada Media",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Foto, video, dan voice note Sekali Lihat yang masuk otomatis muncul di sini siap diunduh.",
                        fontSize = 14.sp,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.82f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.surface)
                        .clickable { onPreviewMedia(msg) }
                ) {
                    if (msg.mediaType == "audio") {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = NyxIcons.AudioWave,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Voice Note",
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(File(msg.mediaPath))
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (msg.isViewOnce) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "1×",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    if (msg.mediaType == "video") {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Play,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                                )
                            )
                            .padding(10.dp)
                    ) {
                        Text(
                            text = msg.senderName.ifBlank { msg.chatName },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = NyxFormatters.formatFullDateTime(msg.timestamp),
                            fontSize = 10.5.sp,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun IosSegmentItem(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.surfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) palette.textPrimary else palette.textMuted
        )
    }
}

@Composable
fun MediaPreviewOverlay(
    msg: WaMessage,
    onClose: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSaved by remember(msg.id) { mutableStateOf(NyxEngineClient.isMediaSaved(context, msg.id)) }
    var showDeleteConfirm by remember(msg.id) { mutableStateOf(false) }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = palette.surfaceElevated,
            title = {
                Text(
                    text = if (isSaved) "Hapus dari Nyx?" else "Media Belum Diunduh",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = if (isSaved) {
                        "Media ini sudah tersimpan di Galeri. Hapus riwayatnya dari Nyx?"
                    } else {
                        "Kamu belum menekan tombol Unduh ke Galeri untuk media ini. Tetap hapus permanen?"
                    },
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) {
                    Text("Hapus", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Batal", color = palette.accent)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f))
    ) {
        if (msg.mediaType == "audio") {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = NyxIcons.AudioWave,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Voice Note Terdekripsi",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Ketuk Unduh untuk menyimpan ke Music/NYX",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 13.sp
                )
            }
        } else if (msg.mediaType == "video" && File(msg.mediaPath).exists()) {
            val videoFile = File(msg.mediaPath)
            var isPlaying by remember(msg.id) { mutableStateOf(true) }
            var progress by remember(msg.id) { mutableStateOf(0f) }
            var videoViewRef by remember(msg.id) { mutableStateOf<VideoView?>(null) }

            LaunchedEffect(msg.id, isPlaying) {
                while (isPlaying) {
                    val vv = videoViewRef
                    if (vv != null && vv.duration > 0) {
                        progress = (vv.currentPosition.toFloat() / vv.duration.toFloat()).coerceIn(0f, 1f)
                    }
                    delay(120)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        val vv = videoViewRef
                        if (vv != null) {
                            if (vv.isPlaying) {
                                vv.pause()
                                isPlaying = false
                            } else {
                                vv.start()
                                isPlaying = true
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.fromFile(videoFile))
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                start()
                                isPlaying = true
                            }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (!isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.58f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Play,
                            contentDescription = "Putar",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, bottom = 86.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(msg.mediaPath))
                    .crossfade(true)
                    .build(),
                contentDescription = "Preview media",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = msg.senderName.ifBlank { msg.chatName },
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${NyxFormatters.mediaBadgeLabel(msg.mediaType, msg.isViewOnce)} • ${NyxFormatters.formatFullDateTime(msg.timestamp)}",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 12.sp
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDelete != null) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.danger.copy(alpha = 0.24f))
                            .bouncyClickable { showDeleteConfirm = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.DeletedRadar,
                            contentDescription = "Hapus",
                            tint = Color(0xFFFF6961),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .bouncyClickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Close,
                        contentDescription = "Tutup",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (msg.text.isNotBlank()) {
                Text(
                    text = msg.text,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    modifier = Modifier.padding(bottom = 14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSaved) palette.success else palette.accent)
                    .bouncyClickable {
                        scope.launch {
                            val res = NyxEngineClient.saveMediaToGallery(context, msg)
                            res.onSuccess { savedPath ->
                                isSaved = true
                                Toast.makeText(context, "Tersimpan di $savedPath", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = NyxIcons.Download,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSaved) "Tersimpan di Galeri ✓" else "Unduh ke Galeri",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
            }
        }
    }
}
