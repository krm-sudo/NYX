package com.app.nyx.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.NyxPostedStatusStore
import com.app.nyx.data.PostedHdStatus
import com.app.nyx.data.StatusPrivacyInfo
import com.app.nyx.service.NyxHdStatusUploader
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HdStatusSelection(
    val uri: Uri,
    val mediaType: String, // "image" or "video"
    val fileName: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationSeconds: Int,
    val mimeType: String,
    val previewBitmap: Bitmap?,
    val thumbJpegBytes: ByteArray
)

@Composable
fun HdStatusScreen(
    status: EngineStatus,
    client: NyxEngineClient,
    onBack: () -> Unit,
    onPosted: () -> Unit
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selection by remember { mutableStateOf<HdStatusSelection?>(null) }
    var caption by remember { mutableStateOf("") }
    var isInspecting by remember { mutableStateOf(false) }
    val isPosting = NyxHdStatusUploader.isPosting
    var privacyInfo by remember { mutableStateOf<StatusPrivacyInfo?>(null) }
    var isLoadingPrivacy by remember { mutableStateOf(false) }
    var recentPosted by remember { mutableStateOf(NyxPostedStatusStore.listActive(context)) }
    var pendingRevoke by remember { mutableStateOf<PostedHdStatus?>(null) }
    var revokingId by remember { mutableStateOf<String?>(null) }

    fun refreshPrivacy() {
        if (!status.loggedIn || !status.connected || isPosting) return
        scope.launch {
            isLoadingPrivacy = true
            privacyInfo = client.getStatusPrivacy()
            isLoadingPrivacy = false
        }
    }

    LaunchedEffect(status.loggedIn, status.connected) {
        if (status.loggedIn && status.connected && !isPosting) {
            isLoadingPrivacy = true
            privacyInfo = client.getStatusPrivacy()
            isLoadingPrivacy = false
        }
    }
    val uploadStage = NyxHdStatusUploader.uploadStage
    val uploadPercent = NyxHdStatusUploader.uploadPercent
    val errorMessage = NyxHdStatusUploader.lastError
    val completedId = NyxHdStatusUploader.completedEventId
    var initialCompletedId by remember { mutableStateOf(NyxHdStatusUploader.completedEventId) }

    LaunchedEffect(completedId) {
        recentPosted = NyxPostedStatusStore.listActive(context)
        if (completedId > initialCompletedId) {
            initialCompletedId = completedId
            Toast.makeText(context, "Status HD berhasil diposting!", Toast.LENGTH_SHORT).show()
            onPosted()
        }
    }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrBlank()) {
            Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
        }
    }

    fun cancelUploadOrClear() {
        if (isPosting) {
            NyxHdStatusUploader.cancelUpload(context)
            Toast.makeText(context, "Unggahan dibatalkan", Toast.LENGTH_SHORT).show()
        } else {
            selection = null
            caption = ""
            NyxHdStatusUploader.clearError()
            cleanupHdStatusTmp(context)
        }
    }

    fun handlePickedUri(uri: Uri?, forcedType: String) {
        if (uri == null) return
        scope.launch {
            isInspecting = true
            val info = inspectSelectedMedia(context, uri, forcedType)
            isInspecting = false
            if (info == null) {
                Toast.makeText(context, "Gagal membaca file media", Toast.LENGTH_SHORT).show()
            } else {
                selection = info
                NyxHdStatusUploader.clearError()
            }
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedUri(uri, "image") }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedUri(uri, "video") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // 1. Clean Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surface)
                        .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                        .bouncyClickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Back,
                        contentDescription = "Kembali",
                        tint = c.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = "Status HD",
                    color = c.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.3).sp
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft)
                    .border(1.dp, c.accentBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Tanpa Kompresi",
                    color = c.accent,
                    fontFamily = NyxMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        HorizontalDivider(color = c.divider, thickness = 1.dp)

        // 2. Scrollable Body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Picker Row (Foto HD / Video HD)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selection?.mediaType == "image") c.accentSoft else c.surface)
                        .border(
                            1.dp,
                            if (selection?.mediaType == "image") c.accentBorder else c.divider,
                            RoundedCornerShape(12.dp)
                        )
                        .bouncyClickable(scaleDown = 0.97f) {
                            if (!isPosting) {
                                pickPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Pilih Foto HD",
                        color = if (selection?.mediaType == "image") c.accent else c.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selection?.mediaType == "video") c.accentSoft else c.surface)
                        .border(
                            1.dp,
                            if (selection?.mediaType == "video") c.accentBorder else c.divider,
                            RoundedCornerShape(12.dp)
                        )
                        .bouncyClickable(scaleDown = 0.97f) {
                            if (!isPosting) {
                                pickVideoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Pilih Video HD",
                        color = if (selection?.mediaType == "video") c.accent else c.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Preview Area
            when {
                isInspecting -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = c.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Membaca kualitas media...",
                                color = c.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                selection == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(c.accentSoft)
                                    .border(1.dp, c.accentBorder, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NyxIcons.ArrowUp,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Kirim Status Kualitas Asli",
                                color = c.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "File diunggah apa adanya tanpa kompresi ulang, mengikuti privasi Status WhatsApp-mu, dan cache otomatis terhapus selesai unggah.",
                                color = c.textSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                else -> {
                    val sel = selection!!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (sel.previewBitmap != null) {
                                Image(
                                    bitmap = sel.previewBitmap.asImageBitmap(),
                                    contentDescription = sel.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (sel.mediaType == "video") {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.56f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = NyxIcons.Play,
                                        contentDescription = "Video",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Metadata telemetry strip
                        val resLabel = if (sel.width > 0 && sel.height > 0) "${sel.width}×${sel.height}" else "HD"
                        val sizeLabel = formatBytesCompact(sel.sizeBytes)
                        val durLabel = if (sel.mediaType == "video" && sel.durationSeconds > 0) " · ${sel.durationSeconds} dtk" else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = sel.fileName,
                                color = c.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "$resLabel$durLabel · $sizeLabel",
                                color = c.accent,
                                fontFamily = NyxMonoFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Quick actions: swap video/photo or cancel selection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.divider, RoundedCornerShape(9.dp))
                                    .bouncyClickable(scaleDown = 0.96f) {
                                        if (!isPosting) {
                                            if (sel.mediaType == "video") {
                                                pickVideoLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                )
                                            } else {
                                                pickPhotoLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (sel.mediaType == "video") "Ganti Video" else "Ganti Foto",
                                    color = c.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.divider, RoundedCornerShape(9.dp))
                                    .bouncyClickable(scaleDown = 0.96f) {
                                        if (!isPosting) {
                                            if (sel.mediaType == "video") {
                                                pickPhotoLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            } else {
                                                pickVideoLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                                )
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (sel.mediaType == "video") "Pilih Foto" else "Pilih Video",
                                    color = c.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.danger.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                                    .bouncyClickable(scaleDown = 0.96f) {
                                        if (!isPosting) cancelUploadOrClear()
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Batal",
                                    color = c.danger,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Gentle warning if large or > 60s
                    val sizeMb = sel.sizeBytes / (1024.0 * 1024.0)
                    if (sizeMb > 25.0 || (sel.mediaType == "video" && sel.durationSeconds > 60)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceElevated)
                                .border(1.dp, c.warning.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = buildString {
                                    if (sizeMb > 25.0) append("Ukuran file cukup besar (${formatBytesCompact(sel.sizeBytes)}). ")
                                    if (sel.mediaType == "video" && sel.durationSeconds > 60) {
                                        append("Durasi lebih dari 60 detik dapat terpotong otomatis di HP penerima.")
                                    } else {
                                        append("Pastikan koneksi stabil saat mengunggah.")
                                    }
                                },
                                color = c.warning,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            // Caption Field
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Caption (opsional)",
                    color = c.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.divider, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (caption.isEmpty()) {
                        Text(
                            text = "Tambahkan keterangan status...",
                            color = c.textMuted,
                            fontSize = 14.sp
                        )
                    }
                    BasicTextField(
                        value = caption,
                        onValueChange = { if (!isPosting && it.length <= 700) caption = it },
                        enabled = !isPosting,
                        textStyle = TextStyle(
                            color = c.textPrimary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(c.accent),
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            errorMessage?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceElevated)
                        .border(1.dp, c.danger.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = err,
                        color = c.danger,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            // Live Status Privacy indicator so user always sees exact WA server audience before posting
            val priv = privacyInfo
            val isAllContacts = priv != null && priv.ok && priv.type == "contacts"
            val isRestricted = priv != null && priv.ok && (priv.type == "whitelist" || priv.type == "blacklist")
            val privBorder = when {
                isAllContacts -> c.warning.copy(alpha = 0.55f)
                isRestricted -> c.success.copy(alpha = 0.45f)
                priv != null && !priv.ok -> c.danger.copy(alpha = 0.45f)
                else -> c.divider
            }
            val privTint = when {
                isAllContacts -> c.warning
                isRestricted -> c.success
                priv != null && !priv.ok -> c.danger
                else -> c.textMuted
            }
            val privText = when {
                isLoadingPrivacy -> "Memeriksa privasi Status WhatsApp..."
                !status.connected -> "Menunggu koneksi untuk cek privasi Status..."
                priv == null -> "Privasi Status belum dicek"
                priv.ok -> "Privasi WA aktif: ${priv.label}"
                else -> "Privasi WA gagal dibaca (ketuk refresh)"
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(1.dp, privBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = NyxIcons.ShieldCheck,
                    contentDescription = null,
                    tint = privTint,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = privText,
                        color = if (priv != null && priv.ok) c.textPrimary else privTint,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isAllContacts) {
                        Text(
                            text = "Peringatan: server WA sedang set ke Semua Kontak. Ubah di WA jika ingin privat.",
                            color = c.warning,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    } else {
                        Text(
                            text = "Otomatis mengikuti pengaturan privasi Status di WhatsApp kamu.",
                            color = c.textMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
                if (isLoadingPrivacy) {
                    CircularProgressIndicator(
                        strokeWidth = 1.8.dp,
                        color = c.accent,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(c.surfaceElevated)
                            .bouncyClickable(scaleDown = 0.9f) { refreshPrivacy() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Refresh,
                            contentDescription = "Segarkan privasi",
                            tint = c.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            if (recentPosted.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surface)
                        .border(1.dp, c.divider, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Status HD Terkirim (24 Jam)",
                            color = c.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Hapus bersih di semua HP",
                            color = c.textMuted,
                            fontSize = 11.sp
                        )
                    }
                    recentPosted.forEachIndexed { idx, item ->
                        if (idx > 0) {
                            HorizontalDivider(color = c.divider.copy(alpha = 0.6f), thickness = 0.7.dp)
                        }
                        val isVideoItem = item.mediaType == "video"
                        val isDeletingThis = revokingId == item.id
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val thumbBmp = remember(item.thumbPath) {
                                if (item.thumbPath.isNotBlank()) {
                                    runCatching {
                                        val f = File(item.thumbPath)
                                        if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath) else null
                                    }.getOrNull()
                                } else null
                            }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.divider, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumbBmp != null) {
                                    Image(
                                        bitmap = thumbBmp.asImageBitmap(),
                                        contentDescription = if (isVideoItem) "Thumbnail video" else "Thumbnail foto",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isVideoItem) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(3.dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.68f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = NyxIcons.Play,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(9.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = if (isVideoItem) "VIDEO" else "FOTO",
                                        color = c.accent,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.caption.ifBlank {
                                        if (isVideoItem) "Video Status HD" else "Foto Status HD"
                                    },
                                    color = c.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatStatusAge(item.timestampMs),
                                    color = c.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (isDeletingThis) {
                                CircularProgressIndicator(
                                    strokeWidth = 1.8.dp,
                                    color = c.danger,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.surfaceElevated)
                                        .border(1.dp, c.danger.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .bouncyClickable(scaleDown = 0.94f) {
                                            if (!isPosting && revokingId == null) {
                                                if (!status.engineReachable) {
                                                    Toast.makeText(context, "Nyalakan NYX Shield dulu untuk menghapus status", Toast.LENGTH_SHORT).show()
                                                } else if (!status.loggedIn || !status.connected) {
                                                    Toast.makeText(context, "WhatsApp belum terhubung", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    pendingRevoke = item
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Hapus",
                                        color = c.danger,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingRevoke?.let { target ->
            AlertDialog(
                onDismissRequest = { if (revokingId == null) pendingRevoke = null },
                containerColor = c.surface,
                titleContentColor = c.textPrimary,
                textContentColor = c.textSecondary,
                title = {
                    Text(
                        text = "Hapus Status HD?",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary
                    )
                },
                text = {
                    Text(
                        text = "Status ini akan ditarik langsung melalui NYX agar terhapus bersih di HP kamu dan di semua kontak penerima.",
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = c.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (!status.engineReachable || !status.connected) {
                                pendingRevoke = null
                                Toast.makeText(context, "Nyalakan NYX Shield dulu untuk menghapus status", Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            val idToRevoke = target.id
                            pendingRevoke = null
                            scope.launch {
                                revokingId = idToRevoke
                                val res = client.revokeHdStatus(idToRevoke)
                                revokingId = null
                                res.onSuccess {
                                    NyxPostedStatusStore.remove(context, idToRevoke)
                                    recentPosted = NyxPostedStatusStore.listActive(context)
                                    Toast.makeText(context, "Status HD berhasil dihapus untuk semua kontak", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.message ?: "Gagal menghapus status HD",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    ) {
                        Text("Hapus", color = c.danger, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRevoke = null }) {
                        Text("Batal", color = c.textSecondary)
                    }
                }
            )
        }

        // 3. Bottom Action Bar (with instant Batal during upload)
        HorizontalDivider(color = c.divider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isPosting) {
                val animatedProgress by animateFloatAsState(
                    targetValue = (uploadPercent.coerceIn(0, 100) / 100f),
                    animationSpec = tween(durationMillis = 240),
                    label = "hdStatusUploadProgress"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceElevated)
                        .border(1.dp, c.divider, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uploadStage,
                            color = c.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${uploadPercent.coerceIn(0, 100)}%",
                            color = c.accent,
                            fontFamily = NyxMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = c.accent,
                        trackColor = c.divider,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }

                Box(
                    modifier = Modifier
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surface)
                        .border(1.dp, c.danger.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .bouncyClickable(scaleDown = 0.96f) { cancelUploadOrClear() }
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Batal",
                        color = c.danger,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                val canPost = selection != null && !isInspecting && status.loggedIn && status.connected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (canPost) c.ctaBg else c.surfaceElevated)
                        .bouncyClickable(scaleDown = 0.98f) {
                            if (!canPost) {
                                if (!status.loggedIn || !status.connected) {
                                    Toast.makeText(context, "WhatsApp belum terhubung", Toast.LENGTH_SHORT).show()
                                }
                                return@bouncyClickable
                            }
                            val sel = selection ?: return@bouncyClickable
                            NyxHdStatusUploader.clearError()
                            NyxHdStatusUploader.startUpload(
                                context = context,
                                client = client,
                                uri = sel.uri,
                                mediaType = sel.mediaType,
                                caption = caption.trim(),
                                width = sel.width,
                                height = sel.height,
                                seconds = sel.durationSeconds,
                                thumbBytes = sel.thumbJpegBytes
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (!status.connected) "Menunggu koneksi WhatsApp..." else "Posting Status HD",
                        color = if (canPost) c.ctaText else c.textMuted,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private suspend fun inspectSelectedMedia(
    context: Context,
    uri: Uri,
    forcedType: String
): HdStatusSelection? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: if (forcedType == "video") "video/mp4" else "image/jpeg"
        val resolvedType = when {
            mime.startsWith("video/") -> "video"
            mime.startsWith("image/") -> "image"
            else -> forcedType
        }
        var name = if (resolvedType == "video") "video_hd.mp4" else "foto_hd.jpg"
        var size = 0L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0) c.getString(nIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                if (sIdx >= 0) size = c.getLong(sIdx)
            }
        }

        var width = 0
        var height = 0
        var durationSec = 0
        var previewBmp: Bitmap? = null
        var thumbBytes = ByteArray(0)

        if (resolvedType == "video") {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) {
                    val tmp = width
                    width = height
                    height = tmp
                }
                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                durationSec = ((durMs + 500L) / 1000L).toInt().coerceAtLeast(1)
                val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    previewBmp = scaleBitmapMax(frame, 640)
                    thumbBytes = bitmapToThumbJpeg(scaleBitmapMax(frame, 240))
                }
            } finally {
                runCatching { retriever.release() }
            }
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            width = opts.outWidth.coerceAtLeast(0)
            height = opts.outHeight.coerceAtLeast(0)

            val sample = computeInSampleSize(width, height, 640)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            if (bmp != null) {
                previewBmp = bmp
                thumbBytes = bitmapToThumbJpeg(scaleBitmapMax(bmp, 240))
            }
        }

        HdStatusSelection(
            uri = uri,
            mediaType = resolvedType,
            fileName = name,
            sizeBytes = size,
            width = width,
            height = height,
            durationSeconds = durationSec,
            mimeType = mime,
            previewBitmap = previewBmp,
            thumbJpegBytes = thumbBytes
        )
    }.getOrNull()
}

private fun scaleBitmapMax(src: Bitmap, maxDim: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= maxDim && h <= maxDim) return src
    val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
    val nw = (w * ratio).toInt().coerceAtLeast(1)
    val nh = (h * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(src, nw, nh, true)
}

private fun bitmapToThumbJpeg(bmp: Bitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 76, out)
    return out.toByteArray()
}

private fun computeInSampleSize(width: Int, height: Int, reqMax: Int): Int {
    var inSampleSize = 1
    var curMax = maxOf(width, height)
    while (curMax / 2 >= reqMax) {
        inSampleSize *= 2
        curMax /= 2
    }
    return inSampleSize
}

private fun formatBytesCompact(bytes: Long): String {
    if (bytes <= 0L) return "Asli"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    }
}

private fun cleanupHdStatusTmp(context: Context) {
    runCatching {
        val dir = File(context.cacheDir, "nyx_hd_tmp")
        if (dir.exists()) dir.deleteRecursively()
    }
}

private fun formatStatusAge(timestampMs: Long): String {
    val clock = runCatching {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
    }.getOrDefault("")
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
    val rel = when {
        diffSec < 60L -> "Baru saja"
        diffSec < 3600L -> "${diffSec / 60L} menit lalu"
        else -> "${diffSec / 3600L} jam lalu"
    }
    return if (clock.isNotEmpty()) "$clock · $rel" else rel
}
