package com.app.nyx.ui.screens

import androidx.compose.animation.core.spring
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import kotlinx.coroutines.delay
import com.app.nyx.ui.components.TelegramTypingBubble
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.core.Animatable
import android.provider.OpenableColumns
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.DisposableEffect
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.app.nyx.data.TypingState
import com.app.nyx.data.WaChatSummary
import com.app.nyx.data.WaMessage
import com.app.nyx.data.saveStatusToGallery
import com.app.nyx.ui.components.AppleMotion
import com.app.nyx.ui.components.IosTypingDots
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.components.formatDayHeader
import com.app.nyx.ui.components.formatTypingLabel
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class WallpaperPreset(
    val id: String,
    val label: String,
    val darkColors: List<Color>,
    val lightColors: List<Color>,
    val hasPattern: Boolean = false
)

private val WALLPAPER_PRESETS = listOf(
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

/**
 * Total Rebuild — Unslopped Beeper Nocturnal Instrument Chat Room:
 * - PART 1: Zero Liquid Glass in chat header/composer/bubbles
 * - PART 3: True Column + imePadding() + LazyColumn(weight 1f) + IME auto-scroll (bubbles NEVER covered!)
 * - PART 4: BackHandler(enabled = showFullProfile) + completely redesigned Beeper Contact Profile
 * - PART 6: Optimistic UI instant send (text clears & bubble appears in <16ms, syncs in background)
 * - PART 8: Vector Canvas patterned default "Nyx" wallpaper (like WA/Telegram) + calm organic bubbles
 * - PART 11: Connected focused bubble long-press overlay (selected bubble + attached vertical menu)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    chat: WaChatSummary,
    messages: List<WaMessage>,
    typingState: TypingState?,
    isPinned: Boolean,
    isArchived: Boolean,
    wallpaperSpec: String,
    wallpaperDim: Float,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onPreviewMedia: (WaMessage) -> Unit,
    downloadedIds: Set<String> = emptySet(),
    onDeleteMessage: (WaMessage) -> Unit,
    onDeleteMessages: (List<WaMessage>) -> Unit = { list -> list.forEach(onDeleteMessage) },
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDeleteChat: () -> Unit,
    onSaveWallpaper: (spec: String, dim: Float, applyAll: Boolean) -> Unit,
    onSendMessage: suspend (String) -> Result<Unit>,
    onSendMedia: suspend (android.net.Uri, String, String) -> Result<Unit>
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var showFullProfile by remember { mutableStateOf(false) }
    var showAllMedia by remember { mutableStateOf(false) }
    var selectedMessage by remember { mutableStateOf<WaMessage?>(null) }
    var infoMessage by remember { mutableStateOf<WaMessage?>(null) }
    var draftText by remember { mutableStateOf("") }
    var pendingLocalMessages by remember(chat.chatJid) { mutableStateOf<List<WaMessage>>(emptyList()) }
    var showAttachPicker by remember { mutableStateOf(false) }
    var pendingAttachUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingAttachType by remember { mutableStateOf("") }
    var pendingAttachName by remember { mutableStateOf("") }
    var sendingMedia by remember { mutableStateOf(false) }

    fun resolveDisplayName(uri: android.net.Uri, fallback: String): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val got = c.getString(idx)
                    if (!got.isNullOrBlank()) return got
                }
            }
        }
        return fallback
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pendingAttachUri = uri
            pendingAttachType = "image"
            pendingAttachName = resolveDisplayName(uri, "Foto")
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            pendingAttachUri = uri
            pendingAttachType = "video"
            pendingAttachName = resolveDisplayName(uri, "Video")
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingAttachUri = uri
            pendingAttachType = "document"
            pendingAttachName = resolveDisplayName(uri, "Dokumen")
        }
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(showFullProfile, showAttachPicker, selectedMessage != null, infoMessage != null) {
        if (showFullProfile || showAttachPicker || selectedMessage != null || infoMessage != null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    // PART 4 FIX: System Back inside Profile returns to Chat Room, NOT Chat List!
    BackHandler(enabled = showFullProfile && !showAllMedia) {
        showFullProfile = false
    }
    BackHandler(enabled = selectedMessage != null && !showFullProfile) {
        selectedMessage = null
    }

    // Merge real messages with any in-flight optimistic messages not yet echoed by DB
    val combinedMessages = remember(messages, pendingLocalMessages) {
        if (pendingLocalMessages.isEmpty()) {
            messages
        } else {
            val remaining = pendingLocalMessages.filter { pending ->
                messages.none { real ->
                    real.isFromMe && real.text == pending.text && kotlin.math.abs(real.timestamp - pending.timestamp) < 60_000L
                }
            }
            messages + remaining
        }
    }

    // Auto-prune pending list once server confirms
    LaunchedEffect(messages) {
        if (pendingLocalMessages.isNotEmpty()) {
            pendingLocalMessages = pendingLocalMessages.filter { pending ->
                messages.none { real ->
                    real.isFromMe && real.text == pending.text && kotlin.math.abs(real.timestamp - pending.timestamp) < 60_000L
                }
            }
        }
    }

    val listState = rememberLazyListState()
    val imeBottomPx = WindowInsets.ime.getBottom(density)

    // Smooth auto-scroll on new messages, typing bubble, and every IME frame so last bubble is NEVER covered
    val totalListItems = combinedMessages.size + (if (typingState != null) 1 else 0) + 1
    LaunchedEffect(combinedMessages.size, typingState != null) {
        if (totalListItems > 0) {
            listState.animateScrollToItem(totalListItems - 1)
        }
    }
    LaunchedEffect(selectedMessage?.id) {
        val sel = selectedMessage ?: return@LaunchedEffect
        if (combinedMessages.lastOrNull()?.id == sel.id && totalListItems > 0) {
            delay(120)
            listState.animateScrollToItem(totalListItems - 1)
        }
    }
    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > 0 && totalListItems > 0) {
            listState.scrollToItem(totalListItems - 1)
        }
    }

    val isGroup = chat.chatJid.endsWith("@g.us")
    val displayName = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") }

    Box(modifier = Modifier.fillMaxSize()) {
        // MAIN CHAT ROOM: True Column + imePadding() so composer & keyboard NEVER cover bubbles
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.background)
                .imePadding()
        ) {
            // 1. CLEAN 60DP SOLID BEEPER TOP BAR (NO floating Liquid Glass pills)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(2f)
                    .background(c.background)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showFullProfile = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChatAvatarCircle(chat = chat, sizeDp = 36)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                color = c.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (typingState != null) {
                                    IosTypingDots(color = c.accent, dotSize = 4.5.dp, spacing = 2.dp)
                                    Text(
                                        text = formatTypingLabel(typingState, isGroup, short = false),
                                        color = c.accent,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(c.accent)
                                    )
                                    Text(
                                        text = "Nyx Mode",
                                        color = c.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                            .bouncyClickable { showFullProfile = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Info,
                            contentDescription = "Info Kontak",
                            tint = c.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                HorizontalDivider(color = c.divider, thickness = 1.dp)
            }

            // 2. MESSAGE STREAM OVER PATTERNED WALLPAPER (weight 1f — clipped strictly between top bar & composer!)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                ChatWallpaperLayer(
                    spec = wallpaperSpec,
                    dim = wallpaperDim,
                    isDark = c.isDark,
                    fallbackColor = c.background
                )

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(selectedMessage) {
                            if (selectedMessage != null) {
                                detectTapGestures(onTap = { selectedMessage = null })
                            }
                        },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(combinedMessages, key = { _, m -> m.id }) { idx, msg ->
                        val prev = combinedMessages.getOrNull(idx - 1)
                        val curDay = formatDayHeader(msg.timestamp)
                        val prevDay = prev?.let { formatDayHeader(it.timestamp) }

                        if (curDay != prevDay) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = curDay,
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.surface.copy(alpha = 0.86f))
                                        .border(1.dp, c.divider, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        val isPending = msg.id.startsWith("local_")
                        val isSelected = selectedMessage?.id == msg.id
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (msg.isFromMe) Alignment.End else Alignment.Start
                        ) {
                            BeeperMessageBubble(
                                msg = msg,
                                isGroup = isGroup,
                                isPending = isPending,
                                hasActiveSelection = selectedMessage != null,
                                onDismissSelection = { selectedMessage = null },
                                onPreviewMedia = {
                                    if (selectedMessage != null) selectedMessage = null else onPreviewMedia(msg)
                                },
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedMessage = if (isSelected) null else msg
                                }
                            )

                            // Inline silky-spreading WhatsApp-style action pill: bubbles above/below smoothly part to make space!
                            AnimatedVisibility(
                                visible = isSelected,
                                enter = expandVertically(
                                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 115f),
                                    expandFrom = Alignment.Top
                                ) + fadeIn(tween(380)),
                                exit = shrinkVertically(
                                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 125f),
                                    shrinkTowards = Alignment.Top
                                ) + fadeOut(tween(260))
                            ) {
                                val actions = buildList {
                                    if (msg.text.isNotBlank()) {
                                        add(Triple("Salin", NyxIcons.Copy, c.textPrimary) to {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Pesan", msg.text))
                                            Toast.makeText(context, "Pesan disalin", Toast.LENGTH_SHORT).show()
                                            selectedMessage = null
                                        })
                                    }
                                    if (msg.mediaPath.isNotBlank()) {
                                        add(Triple("Simpan", NyxIcons.Download, c.accent) to {
                                            val target = msg
                                            selectedMessage = null
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    saveStatusToGallery(context, target.mediaPath, target.mediaType.ifBlank { "image" })
                                                }
                                                res.onSuccess {
                                                    Toast.makeText(context, "Tersimpan di Galeri (NYX)", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            Unit
                                        })
                                    }
                                    add(Triple("Info", NyxIcons.Info, c.textPrimary) to {
                                        infoMessage = msg
                                        selectedMessage = null
                                    })
                                    add(Triple("Hapus", NyxIcons.DeletedRadar, c.danger) to {
                                        selectedMessage = null
                                        onDeleteMessage(msg)
                                    })
                                }

                                Box(
                                    modifier = Modifier
                                        .padding(top = 8.dp, bottom = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(24.dp))
                                            .background(c.surface)
                                            .border(1.dp, c.hairlineStrong, RoundedCornerShape(24.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        actions.forEachIndexed { aIdx, (meta, action) ->
                                            val (label, icon, tint) = meta
                                            val itemPop = remember(msg.id, aIdx) { Animatable(0f) }
                                            LaunchedEffect(msg.id, aIdx) {
                                                delay(aIdx * 55L)
                                                itemPop.animateTo(
                                                    1f,
                                                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 135f)
                                                )
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .graphicsLayer {
                                                        val p = itemPop.value
                                                        scaleX = 0.72f + 0.28f * p
                                                        scaleY = 0.72f + 0.28f * p
                                                        translationY = (1f - p) * 10f
                                                        alpha = p.coerceIn(0f, 1f)
                                                    }
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .bouncyClickable(scaleDown = 0.92f) { action() }
                                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = icon,
                                                    contentDescription = label,
                                                    tint = tint,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = label,
                                                    color = tint,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (typingState != null) {
                        item(key = "typing_bubble") {
                            TelegramTypingBubble(
                                typing = typingState,
                                isGroup = isGroup
                            )
                        }
                    }
                    item(key = "bottom_spacer") {
                        Spacer(Modifier.height(14.dp))
                    }
                }
            }

            // 3. CLEAN BEEPER COMPOSER BAR (Solid surface, attachment preview + picker, off-white CTA send)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.background)
            ) {
                HorizontalDivider(color = c.divider, thickness = 1.dp)

                // Pending Attachment Preview Strip (Foto / Video / File)
                pendingAttachUri?.let { attachUri ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surface)
                            .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (pendingAttachType == "image") {
                                AsyncImage(
                                    model = attachUri,
                                    contentDescription = "Preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = if (pendingAttachType == "video") NyxIcons.Play else NyxIcons.Wallpaper,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pendingAttachName.ifBlank { "Lampiran" },
                                color = c.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when (pendingAttachType) {
                                    "image" -> "Foto · siap dikirim"
                                    "video" -> "Video · siap dikirim"
                                    else -> "Dokumen · siap dikirim"
                                },
                                color = c.textMuted,
                                fontSize = 11.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceElevated)
                                .bouncyClickable {
                                    if (!sendingMedia) {
                                        pendingAttachUri = null
                                        pendingAttachType = ""
                                        pendingAttachName = ""
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Close,
                                contentDescription = "Batal lampiran",
                                tint = c.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Attachment button (Foto / Video / File)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surface)
                            .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                            .bouncyClickable(scaleDown = 0.92f) {
                                if (!sendingMedia) showAttachPicker = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Wallpaper,
                            contentDescription = "Lampirkan media atau file",
                            tint = if (pendingAttachUri != null) c.accent else c.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surface)
                            .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draftText.isEmpty()) {
                            Text(
                                text = if (pendingAttachUri != null) "Tambah keterangan..." else "Pesan...",
                                color = c.textMuted,
                                fontSize = 14.5.sp
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            maxLines = 4,
                            textStyle = TextStyle(
                                color = c.textPrimary,
                                fontSize = 14.5.sp
                            ),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val canSend = !sendingMedia && (draftText.trim().isNotEmpty() || pendingAttachUri != null)
                    val sendAlpha by animateFloatAsState(
                        targetValue = if (canSend) 1f else 0.42f,
                        animationSpec = tween(260),
                        label = "send_btn_alpha"
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.ctaBg.copy(alpha = sendAlpha))
                            .bouncyClickable(scaleDown = 0.92f) {
                                if (sendingMedia) return@bouncyClickable
                                val attach = pendingAttachUri
                                if (attach != null) {
                                    val mType = pendingAttachType.ifBlank { "document" }
                                    val cap = draftText.trim()
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    sendingMedia = true
                                    scope.launch {
                                        val res = onSendMedia(attach, mType, cap)
                                        sendingMedia = false
                                        res.onSuccess {
                                            pendingAttachUri = null
                                            pendingAttachType = ""
                                            pendingAttachName = ""
                                            draftText = ""
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "Gagal mengirim lampiran",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                    return@bouncyClickable
                                }

                                val textToSend = draftText.trim()
                                if (textToSend.isEmpty()) return@bouncyClickable
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                draftText = ""
                                val optimistic = WaMessage(
                                    id = "local_${System.currentTimeMillis()}",
                                    chatJid = chat.chatJid,
                                    chatName = displayName,
                                    senderJid = "me",
                                    senderName = "Saya",
                                    isFromMe = true,
                                    text = textToSend,
                                    mediaType = "",
                                    mimeType = "",
                                    mediaPath = "",
                                    isViewOnce = false,
                                    isDeleted = false,
                                    deletedAt = 0L,
                                    timestamp = System.currentTimeMillis()
                                )
                                pendingLocalMessages = pendingLocalMessages + optimistic
                                scope.launch {
                                    val res = onSendMessage(textToSend)
                                    res.onFailure { err ->
                                        pendingLocalMessages = pendingLocalMessages.filterNot { it.id == optimistic.id }
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Gagal mengirim pesan",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (sendingMedia) {
                            CircularProgressIndicator(
                                color = c.ctaText,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = NyxIcons.ArrowUp,
                                contentDescription = "Kirim",
                                tint = c.ctaText,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // PART 4: COMPLETELY REDESIGNED BEEPER CONTACT PROFILE OVERLAY
        AnimatedVisibility(
            visible = showFullProfile,
            enter = slideInHorizontally(animationSpec = AppleMotion.pagePush(), initialOffsetX = { it }) + fadeIn(tween(340)),
            exit = slideOutHorizontally(animationSpec = AppleMotion.pagePush(), targetOffsetX = { it }) + fadeOut(tween(260))
        ) {
            BeeperContactProfileScreen(
                chat = chat,
                messages = combinedMessages,
                isPinned = isPinned,
                isArchived = isArchived,
                currentSpec = wallpaperSpec,
                currentDim = wallpaperDim,
                onBack = { showFullProfile = false },
                onOpenSearch = {
                    showFullProfile = false
                    onOpenSearch()
                },
                onPreviewMedia = onPreviewMedia,
                onOpenAllMedia = { showAllMedia = true },
                onTogglePin = onTogglePin,
                onToggleArchive = onToggleArchive,
                onDeleteChat = {
                    showFullProfile = false
                    onDeleteChat()
                },
                onSaveWallpaper = onSaveWallpaper
            )
        }

        AnimatedVisibility(
            visible = showAllMedia,
            enter = slideInHorizontally(animationSpec = AppleMotion.pagePush(), initialOffsetX = { it }) + fadeIn(tween(260)),
            exit = slideOutHorizontally(animationSpec = AppleMotion.pagePush(), targetOffsetX = { it }) + fadeOut(tween(220))
        ) {
            ChatAllMediaOverlay(
                chatTitle = displayName,
                messages = combinedMessages,
                downloadedIds = downloadedIds,
                onBack = { showAllMedia = false },
                onPreviewMedia = onPreviewMedia,
                onDeleteMessages = onDeleteMessages
            )
        }
    }

    // Attachment Picker Dialog (Foto / Video / Dokumen)
    if (showAttachPicker) {
        Dialog(
            onDismissRequest = { showAttachPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.54f))
                    .clickable { showAttachPicker = false },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 18.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.surface)
                        .border(1.dp, c.hairlineStrong, RoundedCornerShape(20.dp))
                        .clickable(enabled = false) {}
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Kirim Lampiran",
                        color = c.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AttachOptionTile(
                            label = "Foto",
                            icon = NyxIcons.Wallpaper,
                            tint = c.accent,
                            modifier = Modifier.weight(1f)
                        ) {
                            showAttachPicker = false
                            imagePicker.launch("image/*")
                        }
                        AttachOptionTile(
                            label = "Video",
                            icon = NyxIcons.Play,
                            tint = c.success,
                            modifier = Modifier.weight(1f)
                        ) {
                            showAttachPicker = false
                            videoPicker.launch("video/*")
                        }
                        AttachOptionTile(
                            label = "File",
                            icon = NyxIcons.Archive,
                            tint = c.textPrimary,
                            modifier = Modifier.weight(1f)
                        ) {
                            showAttachPicker = false
                            filePicker.launch(arrayOf("*/*"))
                        }
                    }
                }
            }
        }
    }

    // Message Info Dialog
    infoMessage?.let { msg ->
        Dialog(
            onDismissRequest = { infoMessage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(16.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Info Pesan", color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                HorizontalDivider(color = c.divider, thickness = 1.dp)
                InfoDetailLine("Pengirim", msg.senderName.ifBlank { if (msg.isFromMe) "Saya" else displayName })
                InfoDetailLine("Waktu", "${formatDayHeader(msg.timestamp)} · ${formatChatTime(msg.timestamp)}")
                InfoDetailLine(
                    "Status",
                    when {
                        msg.isDeleted -> "Dihapus pengirim (Terselamatkan)"
                        msg.isViewOnce -> if (msg.mediaType.isBlank() && msg.mediaPath.isBlank()) "Teks 1× Sekali Lihat" else "Media 1× Sekali Lihat"
                        msg.isFromMe -> "Terkirim"
                        else -> "Diterima · Nyx Mode"
                    }
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceElevated)
                        .bouncyClickable { infoMessage = null },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Tutup", color = c.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun QuotedReplyCard(
    sender: String,
    text: String,
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current
    val accent = remember(sender, c.isDark) {
        if (sender == "Anda" || sender == "Saya" || sender.isBlank()) c.accent
        else groupSenderColor(sender, c.isDark)
    }
    val boxBg = if (c.isDark) Color(0x42000000) else Color(0x11000000)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(boxBg)
            .drawBehind {
                drawRect(
                    color = accent,
                    topLeft = Offset.Zero,
                    size = Size(3.dp.toPx(), size.height)
                )
            }
            .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
    ) {
        if (sender.isNotBlank()) {
            Text(
                text = sender,
                color = accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
        }
        Text(
            text = text.ifBlank { "Pesan" },
            color = c.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun groupSenderColor(senderKey: String, isDark: Boolean): Color {
    val palette = if (isDark) {
        listOf(
            Color(0xFFFB923C), // Warm Amber
            Color(0xFFF472B6), // Coral Rose
            Color(0xFF34D399), // Mint
            Color(0xFF60A5FA), // Sky
            Color(0xFFA78BFA), // Lavender
            Color(0xFFFBBF24), // Gold
            Color(0xFF2DD4BF), // Teal
            Color(0xFFFB7185)  // Salmon
        )
    } else {
        listOf(
            Color(0xFFC2410C),
            Color(0xFFBE185D),
            Color(0xFF047857),
            Color(0xFF1D4ED8),
            Color(0xFF6D28D9),
            Color(0xFFB45309),
            Color(0xFF0F766E),
            Color(0xFFBE123C)
        )
    }
    val idx = (senderKey.hashCode() and Int.MAX_VALUE) % palette.size
    return palette[idx]
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BeeperMessageBubble(
    msg: WaMessage,
    isGroup: Boolean,
    isPending: Boolean,
    hasActiveSelection: Boolean = false,
    onDismissSelection: () -> Unit = {},
    onPreviewMedia: () -> Unit,
    onLongPress: () -> Unit
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val showGroupSender = isGroup && !msg.isFromMe && msg.senderName.isNotBlank()
    val senderTint = remember(msg.senderName, c.isDark) {
        groupSenderColor(msg.senderName, c.isDark)
    }
    val hasQuoted = msg.quotedText.isNotBlank() || msg.quotedSender.isNotBlank()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isFromMe) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier.widthIn(max = 290.dp),
            horizontalAlignment = if (msg.isFromMe) Alignment.End else Alignment.Start
        ) {

            when {
                // 1. Forensic Deleted Intercept Card (3dp crimson left bar, mono header)
                msg.isDeleted -> {
                    val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp)
                    val crimson = c.danger
                    val delFile = remember(msg.mediaPath) {
                        if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
                    }
                    val hasDelThumb = delFile != null && delFile.exists() &&
                        (msg.mediaType == "image" || msg.mediaType == "video" || msg.mediaType == "sticker")
                    Column(
                        modifier = Modifier
                            .then(if (hasDelThumb) Modifier.width(236.dp) else Modifier)
                            .clip(shape)
                            .background(c.surface)
                            .border(1.dp, c.divider, shape)
                            .drawBehind {
                                drawRect(
                                    color = crimson,
                                    topLeft = Offset.Zero,
                                    size = Size(3.dp.toPx(), size.height)
                                )
                            }
                            .combinedClickable(
                                onClick = {
                                    if (hasActiveSelection) onDismissSelection()
                                    else if (msg.mediaPath.isNotBlank()) onPreviewMedia()
                                },
                                onLongClick = onLongPress
                            )
                            .padding(
                                start = if (hasDelThumb) 8.dp else 14.dp,
                                end = if (hasDelThumb) 8.dp else 14.dp,
                                top = 8.dp,
                                bottom = 9.dp
                            )
                    ) {
                        if (showGroupSender) {
                            Text(
                                text = msg.senderName,
                                color = senderTint,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(
                                    start = if (hasDelThumb) 4.dp else 0.dp,
                                    bottom = 4.dp
                                )
                            )
                        }
                        if (hasQuoted) {
                            QuotedReplyCard(
                                sender = msg.quotedSender,
                                text = msg.quotedText,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                        if (hasDelThumb) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            if (c.isDark) listOf(Color(0xFF241D35), Color(0xFF151519))
                                            else listOf(Color(0xFFECE7F7), Color(0xFFF3F3F7))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = delFile,
                                    contentDescription = "Media dihapus",
                                    contentScale = if (msg.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (msg.mediaType == "video") {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xAA0A0A0D))
                                            .border(1.dp, Color(0x40FFFFFF), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = NyxIcons.Play,
                                            contentDescription = "Putar Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            if (msg.text.isNotBlank()) {
                                Text(
                                    text = msg.text,
                                    color = c.textPrimary,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Dihapus",
                                    color = c.danger,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (msg.isViewOnce) {
                                    Text(
                                        text = "·",
                                        color = c.textMuted,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "1×",
                                        color = c.accent,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "·",
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = formatChatTime(msg.timestamp),
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp
                                )
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Dihapus",
                                    color = c.danger,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (msg.isViewOnce) {
                                    Text(
                                        text = "·",
                                        color = c.textMuted,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "1×",
                                        color = c.accent,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "·",
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = formatChatTime(msg.timestamp),
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = msg.text.ifBlank { "Media dihapus" },
                                color = c.textPrimary,
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }

                // 1b. Frameless WhatsApp-Style Sticker (compact, no bubble box)
                msg.mediaType == "sticker" && !msg.isDeleted -> {
                    val file = remember(msg.mediaPath) {
                        if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
                    }
                    Column(
                        horizontalAlignment = if (msg.isFromMe) Alignment.End else Alignment.Start,
                        modifier = Modifier.combinedClickable(
                            onClick = onPreviewMedia,
                            onLongClick = onLongPress
                        )
                    ) {
                        if (showGroupSender) {
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.surface.copy(alpha = 0.82f))
                                    .border(0.75.dp, c.divider.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = msg.senderName,
                                    color = senderTint,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(148.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (file != null && file.exists()) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = "Stiker",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(c.surface.copy(alpha = 0.72f))
                                        .border(1.dp, c.divider, RoundedCornerShape(14.dp)),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = NyxIcons.Wallpaper,
                                        contentDescription = null,
                                        tint = c.textMuted,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Stiker",
                                        color = c.textMuted,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surface.copy(alpha = 0.78f))
                                .border(0.75.dp, c.divider.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = formatChatTime(msg.timestamp),
                                color = c.textMuted,
                                fontFamily = NyxMonoFontFamily,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }

                // 2. Media / 1x Captured Media Card (Nested radius 16dp outer -> 12dp inner)
                msg.mediaPath.isNotBlank() || (msg.isViewOnce && msg.mediaType.isNotBlank()) -> {
                    val shape = if (msg.isFromMe) {
                        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
                    } else {
                        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
                    }
                    Column(
                        modifier = Modifier
                            .width(236.dp)
                            .clip(shape)
                            .background(c.surface)
                            .border(1.dp, c.divider, shape)
                            .combinedClickable(
                                onClick = onPreviewMedia,
                                onLongClick = onLongPress
                            )
                            .padding(4.dp)
                    ) {
                        if (showGroupSender) {
                            Text(
                                text = msg.senderName,
                                color = senderTint,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 5.dp)
                            )
                        }
                        if (hasQuoted) {
                            QuotedReplyCard(
                                sender = msg.quotedSender,
                                text = msg.quotedText,
                                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 5.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(176.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        if (c.isDark) listOf(Color(0xFF241D35), Color(0xFF151519))
                                        else listOf(Color(0xFFECE7F7), Color(0xFFF3F3F7))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val file = remember(msg.mediaPath) {
                                if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
                            }
                            val canThumb = file != null && file.exists() &&
                                (msg.mediaType == "image" || msg.mediaType == "video" || msg.mediaType == "sticker")
                            if (canThumb) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = "Media",
                                    contentScale = if (msg.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (msg.mediaType == "video") {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xAA0A0A0D))
                                            .border(1.dp, Color(0x40FFFFFF), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = NyxIcons.Play,
                                            contentDescription = "Putar Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = if (msg.mediaType == "video") NyxIcons.Play else NyxIcons.Wallpaper,
                                        contentDescription = null,
                                        tint = c.textSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (msg.isViewOnce) "Media 1× Terdekripsi" else msg.mediaType.ifBlank { "Media" },
                                        color = c.textMuted,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }

                        if (msg.text.isNotBlank()) {
                            Text(
                                text = msg.text,
                                color = c.textPrimary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (msg.isViewOnce) {
                                    Text(
                                        text = "1×",
                                        color = c.accent,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "·",
                                        color = c.textMuted,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.5.sp
                                    )
                                }
                                Text(
                                    text = formatChatTime(msg.timestamp),
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }

                            if (msg.mediaPath.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.surfaceElevated)
                                        .border(1.dp, c.divider, RoundedCornerShape(8.dp))
                                        .bouncyClickable {
                                            scope.launch {
                                                val res = withContext(Dispatchers.IO) {
                                                    saveStatusToGallery(context, msg.mediaPath, msg.mediaType.ifBlank { "image" })
                                                }
                                                res.onSuccess {
                                                    Toast.makeText(context, "Tersimpan di Galeri (NYX)", Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = NyxIcons.Download,
                                        contentDescription = "Simpan",
                                        tint = c.textPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Calm Organic Text Bubble (Incoming or Outgoing)
                else -> {
                    val shape = if (msg.isFromMe) {
                        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
                    } else {
                        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
                    }
                    val bg = if (msg.isFromMe) c.bubbleOutgoing else c.bubbleIncoming
                    val stroke = if (msg.isFromMe || msg.isViewOnce) c.accentBorder else c.divider

                    Column(
                        modifier = Modifier
                            .clip(shape)
                            .background(bg)
                            .border(1.dp, stroke, shape)
                            .combinedClickable(
                                onClick = { if (hasActiveSelection) onDismissSelection() },
                                onLongClick = onLongPress
                            )
                            .padding(
                                start = 14.dp,
                                end = 14.dp,
                                top = if (showGroupSender) 8.dp else 10.dp,
                                bottom = 10.dp
                            )
                    ) {
                        if (showGroupSender) {
                            Text(
                                text = msg.senderName,
                                color = senderTint,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        if (hasQuoted) {
                            QuotedReplyCard(
                                sender = msg.quotedSender,
                                text = msg.quotedText,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                        Text(
                            text = msg.text.ifBlank { msg.mediaType.ifBlank { "Pesan" } },
                            color = c.textPrimary,
                            fontSize = 14.5.sp,
                            lineHeight = 20.5.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (msg.isViewOnce) {
                                Text(
                                    text = "1×",
                                    color = c.accent,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "·",
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 10.5.sp
                                )
                            }
                            Text(
                                text = if (isPending) "Mengirim..." else formatChatTime(msg.timestamp),
                                color = c.textMuted,
                                fontFamily = NyxMonoFontFamily,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }

            if (msg.reactions.isNotBlank()) {
                val reactionSummary = remember(msg.reactions) {
                    val tokens = msg.reactions.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                    val unique = linkedSetOf<String>()
                    tokens.forEach { unique.add(it) }
                    Pair(unique.take(3), tokens.size)
                }
                if (reactionSummary.second > 0) {
                    Row(
                        modifier = Modifier
                            .offset(y = (-6).dp)
                            .padding(
                                start = if (msg.isFromMe) 0.dp else 10.dp,
                                end = if (msg.isFromMe) 10.dp else 0.dp
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surfaceElevated)
                            .border(1.5.dp, c.background, RoundedCornerShape(14.dp))
                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        reactionSummary.first.forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (reactionSummary.second > 1) {
                            Text(
                                text = reactionSummary.second.toString(),
                                color = c.textSecondary,
                                fontFamily = NyxMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * PART 8: Default Vector-Patterned Chat Wallpaper (like WhatsApp / Telegram) + Custom Gallery Photo Support
 */
@Composable
fun ChatWallpaperLayer(
    spec: String,
    dim: Float,
    isDark: Boolean,
    fallbackColor: Color
) {
    Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
        if (spec.startsWith("uri:")) {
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
                                // 0: Minimalist Chat Bubble
                                0 -> {
                                    drawRoundRect(
                                        color = patternTint,
                                        topLeft = Offset(cx - 9.dp.toPx(), cy - 7.dp.toPx()),
                                        size = Size(18.dp.toPx(), 13.dp.toPx()),
                                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                        style = stroke
                                    )
                                }
                                // 1: Crescent / Nocturnal Arc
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
                                // 2: Diamond Sparkle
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
                                // 3: Privacy Lock Silhouette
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
                                // 4: Minimalist Eye / Nyx Mode glyph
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
 * PART 4: Completely Redesigned Beeper Nocturnal Instrument Contact Profile Screen
 * (Zero old Telegram red full-bleed hero cover!)
 */
@Composable
private fun BeeperContactProfileScreen(
    chat: WaChatSummary,
    messages: List<WaMessage>,
    isPinned: Boolean,
    isArchived: Boolean,
    currentSpec: String,
    currentDim: Float,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onPreviewMedia: (WaMessage) -> Unit,
    onOpenAllMedia: () -> Unit = {},
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDeleteChat: () -> Unit,
    onSaveWallpaper: (spec: String, dim: Float, applyAll: Boolean) -> Unit
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current

    var draftSpec by remember(currentSpec) {
        mutableStateOf(if (currentSpec.isBlank() || currentSpec == "telegram") "nyx" else currentSpec)
    }
    var draftDim by remember(currentDim) { mutableFloatStateOf(currentDim) }
    val smoothDim by animateFloatAsState(
        targetValue = draftDim,
        animationSpec = AppleMotion.Smooth,
        label = "wp_dim_smooth"
    )

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            draftSpec = "uri:$uri"
        }
    }

    val displayName = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") }
    val phoneLabel = remember(chat.chatJid) {
        val raw = chat.chatJid.substringBefore("@")
        if (chat.chatJid.endsWith("@g.us")) "Grup WhatsApp"
        else if (raw.all { it.isDigit() }) "+$raw"
        else raw
    }
    val mediaItems = remember(messages) {
        messages.filter { m ->
            m.mediaPath.isNotBlank() && File(m.mediaPath).exists() && File(m.mediaPath).length() > 0L
        }.reversed()
    }
    val viewOnceCount = remember(messages) { messages.count { it.isViewOnce } }
    val deletedCount = remember(messages) { messages.count { it.isDeleted } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
    ) {
        // 1. Clean 56dp Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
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
                text = "Info Kontak",
                color = c.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surface)
                    .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                    .bouncyClickable { galleryPicker.launch(arrayOf("image/*")) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Galeri",
                    color = c.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        HorizontalDivider(color = c.divider, thickness = 1.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 2. Clean Identity Card + 4 Squared 12dp Action Tiles
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ChatAvatarCircle(chat = chat, sizeDp = 80)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = displayName,
                    color = c.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$phoneLabel · Nyx Mode",
                    color = c.textSecondary,
                    fontFamily = NyxMonoFontFamily,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileTileAction(
                        icon = NyxIcons.Search,
                        label = "Cari",
                        active = false,
                        danger = false,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSearch
                    )
                    ProfileTileAction(
                        icon = NyxIcons.Pin,
                        label = if (isPinned) "Lepas" else "Semat",
                        active = isPinned,
                        danger = false,
                        modifier = Modifier.weight(1f),
                        onClick = onTogglePin
                    )
                    ProfileTileAction(
                        icon = NyxIcons.Archive,
                        label = if (isArchived) "Batal" else "Arsip",
                        active = isArchived,
                        danger = false,
                        modifier = Modifier.weight(1f),
                        onClick = onToggleArchive
                    )
                    ProfileTileAction(
                        icon = NyxIcons.DeletedRadar,
                        label = "Hapus",
                        active = false,
                        danger = true,
                        modifier = Modifier.weight(1f),
                        onClick = onDeleteChat
                    )
                }
            }

            // 3. Clean 3-Column Mono Stats Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProfileStatColumn("Total Pesan", messages.size.toString(), c.textPrimary)
                ProfileStatColumn("Sekali Lihat", viewOnceCount.toString(), c.accent)
                ProfileStatColumn("Dihapus", deletedCount.toString(), c.danger)
            }

            // 4. Nested-Radius Media Strip
            if (mediaItems.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.surface)
                        .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Media & Sekali Lihat (${mediaItems.size})",
                            color = c.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accent.copy(alpha = 0.14f))
                                .border(1.dp, c.accent.copy(alpha = 0.32f), RoundedCornerShape(8.dp))
                                .bouncyClickable { onOpenAllMedia() }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Semua Media",
                                color = c.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(mediaItems.take(12), key = { it.id }) { m ->
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.surfaceElevated)
                                    .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                                    .bouncyClickable { onPreviewMedia(m) },
                                contentAlignment = Alignment.Center
                            ) {
                                val f = remember(m.mediaPath) {
                                    if (m.mediaPath.isNotBlank()) File(m.mediaPath) else null
                                }
                                val canThumb = f != null && f.exists() &&
                                    (m.mediaType == "image" || m.mediaType == "video" || m.mediaType == "sticker")
                                if (canThumb) {
                                    AsyncImage(
                                        model = f,
                                        contentDescription = null,
                                        contentScale = if (m.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (m.mediaType == "video") {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xAA0A0A0D))
                                                .border(0.75.dp, Color(0x40FFFFFF), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = NyxIcons.Play,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Icon(
                                        imageVector = NyxIcons.Wallpaper,
                                        contentDescription = null,
                                        tint = c.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (m.isViewOnce) {
                                    Text(
                                        text = "1×",
                                        color = Color.White,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(c.accent)
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Wallpaper Chat Card (Live preview + Pattern Presets + Smooth Dim Slider + Off-white Selesai)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Wallpaper Chat",
                    color = c.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(WALLPAPER_PRESETS, key = { it.id }) { preset ->
                        val selected = draftSpec == preset.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(58.dp)
                                .bouncyClickable { draftSpec = preset.id }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                            .bouncyClickable {
                                onSaveWallpaper(draftSpec, draftDim, true)
                                Toast.makeText(context, "Wallpaper diterapkan ke semua chat", Toast.LENGTH_SHORT).show()
                                onBack()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Semua Chat",
                            color = c.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.ctaBg)
                            .bouncyClickable {
                                onSaveWallpaper(draftSpec, draftDim, false)
                                Toast.makeText(context, "Wallpaper disimpan", Toast.LENGTH_SHORT).show()
                                onBack()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Selesai",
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

@Composable
private fun ProfileTileAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    danger: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalNyxPalette.current
    val bg = when {
        danger -> c.dangerSoft
        active -> c.accentSoft
        else -> c.surfaceElevated
    }
    val fg = when {
        danger -> c.danger
        active -> c.accent
        else -> c.textPrimary
    }
    Column(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, if (active) c.accentBorder else c.divider, RoundedCornerShape(12.dp))
            .bouncyClickable(scaleDown = 0.94f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(4.dp))
        Text(text = label, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProfileStatColumn(label: String, value: String, valueColor: Color) {
    val c = LocalNyxPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = valueColor,
            fontFamily = NyxMonoFontFamily,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = c.textMuted,
            fontSize = 11.5.sp
        )
    }
}

@Composable
private fun BubbleMenuRow(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
    }
}

@Composable
private fun InfoDetailLine(label: String, value: String) {
    val c = LocalNyxPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = c.textMuted, fontSize = 13.sp)
        Text(
            text = value,
            color = c.textPrimary,
            fontFamily = NyxMonoFontFamily,
            fontSize = 12.5.sp
        )
    }
}


@Composable
private fun AttachOptionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalNyxPalette.current
    Column(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceElevated)
            .border(1.dp, c.divider, RoundedCornerShape(14.dp))
            .bouncyClickable(scaleDown = 0.94f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = c.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
