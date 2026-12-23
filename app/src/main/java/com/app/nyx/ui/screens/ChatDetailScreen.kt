package com.app.nyx.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.TypingState
import com.app.nyx.data.WaChatSummary
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.components.AppleMotion
import com.app.nyx.ui.components.IosTypingDots
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.TelegramTypingBubble
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatTypingLabel
import com.app.nyx.ui.components.telegramLiquidGlass
import com.app.nyx.ui.theme.LocalNyxPalette
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class WallpaperPreset(
    val id: String,
    val label: String,
    val darkColors: List<Color>,
    val lightColors: List<Color>
)

private val WALLPAPER_PRESETS = listOf(
    WallpaperPreset(
        "none",
        "Telegram",
        listOf(Color(0xFF0E1B2A), Color(0xFF0B1522), Color(0xFF070C14)),
        listOf(Color(0xFFCDE2F7), Color(0xFFDDE7FA), Color(0xFFE7E1F6))
    ),
    WallpaperPreset(
        "solid",
        "Polos",
        listOf(Color(0xFF000000), Color(0xFF000000)),
        listOf(Color(0xFFF2F2F7), Color(0xFFF2F2F7))
    ),
    WallpaperPreset(
        "preset_midnight",
        "Midnight",
        listOf(Color(0xFF0A1228), Color(0xFF060812)),
        listOf(Color(0xFFBFD4F2), Color(0xFFD6E2F5))
    ),
    WallpaperPreset(
        "preset_aurora",
        "Aurora",
        listOf(Color(0xFF0D2832), Color(0xFF14183A), Color(0xFF090B14)),
        listOf(Color(0xFFC4EAE6), Color(0xFFD5DCF5), Color(0xFFE6DCF2))
    ),
    WallpaperPreset(
        "preset_ocean",
        "Ocean",
        listOf(Color(0xFF0A2444), Color(0xFF0F3B5E), Color(0xFF061322)),
        listOf(Color(0xFFB8DCF5), Color(0xFFD3ECFA), Color(0xFFE1F2FC))
    ),
    WallpaperPreset(
        "preset_obsidian",
        "Obsidian",
        listOf(Color(0xFF1E1E24), Color(0xFF0C0C10)),
        listOf(Color(0xFFE5E5EA), Color(0xFFD1D1D6))
    ),
    WallpaperPreset(
        "preset_dusk",
        "Dusk",
        listOf(Color(0xFF2B182E), Color(0xFF141024), Color(0xFF0A0A12)),
        listOf(Color(0xFFEDD6F0), Color(0xFFDFDAF5), Color(0xFFEBE4F5))
    )
)

/**
 * 1:1 Telegram iOS Liquid Glass Chat Detail Screen + Screen-3 Full Profile & Wallpaper Overlay:
 * - Real Liquid Glass (`telegramLiquidGlass`) refraction on floating top bar & bottom composer
 * - Real-time WhatsApp Typing Indicator in header capsule + animated incoming typing bubble
 * - Slow & smooth Apple motion graphic transitions (parallax depth scale, bouncy bubble entry)
 * - Strictly preserves "1× Sekali Lihat" and "Dihapus" badges inside grouped bubbles
 * - Full-Screen Telegram iOS Screen-3 Profile Hero + 4 circular glass action orbs + Media strip + Wallpaper presets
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
    onDeleteMessage: (WaMessage) -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDeleteChat: () -> Unit,
    onSaveWallpaper: (spec: String, dim: Float, applyAll: Boolean) -> Unit,
    onSendMessage: suspend (String) -> Result<Unit>,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var selectedMenuMsg by remember { mutableStateOf<WaMessage?>(null) }
    var infoDialogMsg by remember { mutableStateOf<WaMessage?>(null) }
    var showFullProfile by remember { mutableStateOf(false) }
    var confirmDeleteChat by remember { mutableStateOf(false) }

    val isGroup = chat.chatJid.endsWith("@g.us")
    val hasAvatar = chat.avatarPath.isNotBlank() && File(chat.avatarPath).exists()

    val chatBackdrop = rememberLayerBackdrop {
        drawRect(palette.background)
        drawContent()
    }

    // Parallax depth scale when Screen-3 Profile opens over Screen-2 Chat
    val chatDepthScale by animateFloatAsState(
        targetValue = if (showFullProfile) 0.94f else 1f,
        animationSpec = AppleMotion.Smooth,
        label = "chat_profile_depth_scale"
    )
    val chatDepthAlpha by animateFloatAsState(
        targetValue = if (showFullProfile) 0.68f else 1f,
        animationSpec = AppleMotion.Smooth,
        label = "chat_profile_depth_alpha"
    )

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val savedPath = copyWallpaperToInternal(context, uri)
                if (savedPath != null) {
                    onSaveWallpaper("file:$savedPath", wallpaperDim, false)
                    Toast.makeText(context, "Wallpaper dipasang untuk chat ini", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal memuat gambar galeri", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(messages.size, typingState != null) {
        val targetIdx = (messages.size + if (typingState != null) 0 else -1).coerceAtLeast(0)
        if (messages.isNotEmpty() || typingState != null) {
            listState.animateScrollToItem(targetIdx)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Screen 2: Chat Wallpaper + Messages + Floating Liquid Glass Chrome
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = chatDepthScale
                    scaleY = chatDepthScale
                    alpha = chatDepthAlpha
                }
        ) {
            // Layer captured by Liquid Glass top bar & bottom composer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(chatBackdrop)
            ) {
                // 1. Custom Chat Wallpaper Background Layer
                ChatWallpaperLayer(
                    spec = wallpaperSpec,
                    dim = wallpaperDim,
                    isDark = palette.isDark,
                    fallbackColor = palette.background
                )

                // 2. Message List + Animated Typing Bubble (imePadding here keeps wallpaper locked!)
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 104.dp,
                        bottom = 92.dp
                    )
                ) {
                    itemsIndexed(messages, key = { _, m -> m.id }) { idx, msg ->
                        val prev = messages.getOrNull(idx - 1)
                        val next = messages.getOrNull(idx + 1)

                        val showDateHeader = prev == null || !isSameDay(prev.timestamp, msg.timestamp)
                        val sameAsPrev = prev != null &&
                            !showDateHeader &&
                            prev.isFromMe == msg.isFromMe &&
                            prev.senderJid == msg.senderJid &&
                            (msg.timestamp - prev.timestamp) < 180_000L
                        val sameAsNext = next != null &&
                            isSameDay(msg.timestamp, next.timestamp) &&
                            next.isFromMe == msg.isFromMe &&
                            next.senderJid == msg.senderJid &&
                            (next.timestamp - msg.timestamp) < 180_000L

                        Column(
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(380),
                                placementSpec = spring(dampingRatio = 0.88f, stiffness = 220f),
                                fadeOutSpec = tween(260)
                            )
                        ) {
                            if (showDateHeader) {
                                DateSeparatorPill(timestamp = msg.timestamp)
                            }
                            Spacer(Modifier.height(if (sameAsPrev) 2.5.dp else 9.dp))
                            TelegramChatBubble(
                                msg = msg,
                                isGroup = isGroup,
                                showSenderName = !msg.isFromMe && isGroup && !sameAsPrev,
                                connectedTop = sameAsPrev,
                                connectedBottom = sameAsNext,
                                onPreviewMedia = onPreviewMedia,
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    selectedMenuMsg = msg
                                }
                            )
                        }
                    }

                    // Animated Telegram iOS Incoming Typing Bubble
                    item(key = "typing_indicator_bubble") {
                        AnimatedVisibility(
                            visible = typingState != null,
                            enter = scaleIn(
                                initialScale = 0.84f,
                                animationSpec = AppleMotion.Bouncy
                            ) + slideInVertically(
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 220f),
                                initialOffsetY = { it / 2 }
                            ) + fadeIn(tween(420)),
                            exit = scaleOut(
                                targetScale = 0.86f,
                                animationSpec = tween(280)
                            ) + fadeOut(tween(260))
                        ) {
                            typingState?.let { activeTyping ->
                                TelegramTypingBubble(
                                    typing = activeTyping,
                                    isGroup = isGroup
                                )
                            }
                        }
                    }
                }
            }

            // 3. Floating 1:1 Telegram iOS Liquid Glass Top Bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: 44dp circular Liquid Glass Back button (Apple HIG)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .bouncyClickable(scaleDown = 0.90f, onClick = onBack)
                        .telegramLiquidGlass(
                            backdrop = chatBackdrop,
                            shape = CircleShape,
                            isDark = palette.isDark
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Back,
                        contentDescription = "Kembali",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // Center: Floating Liquid Glass Name + Live Typing / Mode Hantu capsule
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 10.dp)
                        .bouncyClickable(scaleDown = 0.94f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showFullProfile = true
                        }
                        .telegramLiquidGlass(
                            backdrop = chatBackdrop,
                            shape = RoundedCornerShape(24.dp),
                            isDark = palette.isDark
                        )
                        .padding(horizontal = 18.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = chat.chatName,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AnimatedContent(
                        targetState = typingState,
                        transitionSpec = {
                            (fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 2 })
                                .togetherWith(fadeOut(tween(260)) + slideOutVertically(tween(260)) { -it / 2 })
                        },
                        label = "header_typing_subtitle"
                    ) { activeTyping ->
                        if (activeTyping != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                IosTypingDots(
                                    color = palette.accent,
                                    dotSize = 4.dp,
                                    spacing = 2.5.dp,
                                    bounceHeightPx = 3f
                                )
                                Text(
                                    text = formatTypingLabel(activeTyping, isGroup, short = false),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = "Mode Hantu",
                                fontSize = 11.5.sp,
                                color = palette.accent
                            )
                        }
                    }
                }

                // Right: 44dp circular Avatar orb with Liquid Glass rim
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .bouncyClickable(scaleDown = 0.90f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showFullProfile = true
                        }
                        .telegramLiquidGlass(
                            backdrop = chatBackdrop,
                            shape = CircleShape,
                            isDark = palette.isDark
                        )
                        .padding(2.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasAvatar) {
                        AsyncImage(
                            model = File(chat.avatarPath),
                            contentDescription = chat.chatName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = NyxFormatters.initialsFor(chat.chatName),
                            color = palette.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            // 4. Floating 1:1 Telegram iOS Liquid Glass Composer Pill + Detached 44dp Send Orb
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .telegramLiquidGlass(
                            backdrop = chatBackdrop,
                            shape = RoundedCornerShape(24.dp),
                            isDark = palette.isDark
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "Pesan...",
                            color = palette.textMuted,
                            fontSize = 15.5.sp
                        )
                    }
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.5.sp,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val canSend = draft.isNotBlank() && !sending
                val sendScale by animateFloatAsState(
                    targetValue = if (canSend) 1f else 0.90f,
                    animationSpec = AppleMotion.Bouncy,
                    label = "send_orb_scale"
                )
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer {
                            scaleX = sendScale
                            scaleY = sendScale
                        }
                        .clip(CircleShape)
                        .background(
                            if (canSend) palette.accent
                            else palette.surfaceElevated.copy(alpha = 0.82f)
                        )
                        .bouncyClickable(scaleDown = 0.88f) {
                            val textToSend = draft.trim()
                            if (textToSend.isEmpty() || sending) return@bouncyClickable
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sending = true
                            scope.launch {
                                val res = onSendMessage(textToSend)
                                sending = false
                                res.onSuccess {
                                    draft = ""
                                }.onFailure { err ->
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
                    if (sending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = NyxIcons.ArrowUp,
                            contentDescription = "Kirim",
                            tint = if (canSend) Color.White else palette.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 5. Redesigned 250dp Apple HIG / Telegram Long-Press Action Menu Overlay (slow & smooth)
        AnimatedVisibility(
            visible = selectedMenuMsg != null,
            enter = fadeIn(animationSpec = tween(320)),
            exit = fadeOut(animationSpec = tween(260)),
            modifier = Modifier.fillMaxSize()
        ) {
            val menuMsg = selectedMenuMsg
            if (menuMsg != null) {
                val hasMedia = menuMsg.mediaPath.isNotBlank() && File(menuMsg.mediaPath).exists()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (palette.isDark) 0.68f else 0.40f))
                        .clickable { selectedMenuMsg = null },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedVisibility(
                        visible = true,
                        enter = scaleIn(
                            initialScale = 0.90f,
                            animationSpec = AppleMotion.Snappy
                        ) + fadeIn(tween(300)),
                        exit = scaleOut(targetScale = 0.94f) + fadeOut(tween(220))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 28.dp),
                            horizontalAlignment = if (menuMsg.isFromMe) Alignment.End else Alignment.Start
                        ) {
                            // Rich Focused Message Preview Card
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 180.dp, max = 280.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        when {
                                            menuMsg.isDeleted -> palette.bubbleDeletedBg
                                            menuMsg.isFromMe -> palette.bubbleOutgoing
                                            else -> palette.surfaceElevated
                                        }
                                    )
                                    .border(
                                        0.6.dp,
                                        palette.divider.copy(alpha = 0.5f),
                                        RoundedCornerShape(20.dp)
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (menuMsg.isViewOnce || menuMsg.isDeleted) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (menuMsg.isViewOnce) {
                                            Text(
                                                text = "1× Sekali Lihat",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.accent
                                            )
                                        }
                                        if (menuMsg.isDeleted) {
                                            Text(
                                                text = "Dihapus",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.danger
                                            )
                                        }
                                    }
                                }
                                if (hasMedia && (menuMsg.mediaType == "image" || menuMsg.mediaType == "sticker")) {
                                    AsyncImage(
                                        model = File(menuMsg.mediaPath),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                } else if (menuMsg.mediaType == "audio" || menuMsg.mediaType == "ptt") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = NyxIcons.AudioWave,
                                            contentDescription = null,
                                            tint = if (menuMsg.isFromMe) Color.White else palette.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Voice Note",
                                            color = if (menuMsg.isFromMe && !menuMsg.isDeleted) Color.White else palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                if (menuMsg.text.isNotBlank() || (!hasMedia && menuMsg.mediaType != "audio" && menuMsg.mediaType != "ptt")) {
                                    Text(
                                        text = menuMsg.text.ifBlank {
                                            NyxFormatters.mediaBadgeLabel(menuMsg.mediaType, menuMsg.isViewOnce)
                                        },
                                        color = if (menuMsg.isFromMe && !menuMsg.isDeleted) Color.White else palette.textPrimary,
                                        fontSize = 15.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = NyxFormatters.formatFullDateTime(menuMsg.timestamp),
                                    fontSize = 11.sp,
                                    color = if (menuMsg.isFromMe && !menuMsg.isDeleted) {
                                        Color.White.copy(alpha = 0.75f)
                                    } else {
                                        palette.textMuted
                                    }
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            // 250dp Apple HIG Grouped Action Menu Card
                            Column(
                                modifier = Modifier
                                    .width(250.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.surfaceElevated)
                                    .border(0.6.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                            ) {
                                var needsDivider = false
                                if (menuMsg.text.isNotBlank()) {
                                    IosContextActionRow(
                                        label = "Salin Teks",
                                        icon = NyxIcons.Copy,
                                        onClick = {
                                            NyxFormatters.copyToClipboard(context, "Pesan Nyx", menuMsg.text, "Pesan disalin")
                                            selectedMenuMsg = null
                                        }
                                    )
                                    needsDivider = true
                                }
                                if (hasMedia) {
                                    if (needsDivider) HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                    IosContextActionRow(
                                        label = if (menuMsg.mediaType == "video") "Putar Video" else "Lihat Media",
                                        icon = if (menuMsg.mediaType == "video") NyxIcons.Play else NyxIcons.ViewOnceEye,
                                        onClick = {
                                            val target = menuMsg
                                            selectedMenuMsg = null
                                            onPreviewMedia(target)
                                        }
                                    )
                                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                    IosContextActionRow(
                                        label = "Simpan ke Galeri",
                                        icon = NyxIcons.Download,
                                        onClick = {
                                            val target = menuMsg
                                            selectedMenuMsg = null
                                            scope.launch {
                                                val ok = NyxEngineClient.saveMediaToGallery(context, target).isSuccess
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "Tersimpan ke Galeri" else "Gagal menyimpan",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    )
                                    needsDivider = true
                                }
                                if (needsDivider) HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                IosContextActionRow(
                                    label = "Info Pesan",
                                    icon = NyxIcons.ShieldCheck,
                                    onClick = {
                                        val target = menuMsg
                                        selectedMenuMsg = null
                                        infoDialogMsg = target
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                IosContextActionRow(
                                    label = "Hapus dari Nyx",
                                    icon = NyxIcons.DeletedRadar,
                                    tint = palette.danger,
                                    onClick = {
                                        val target = menuMsg
                                        selectedMenuMsg = null
                                        onDeleteMessage(target)
                                        Toast.makeText(context, "Pesan dihapus dari Nyx", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Screen 3: Full-Screen 1:1 Telegram iOS Profile & Wallpaper View (slow motion-graphic push)
        AnimatedVisibility(
            visible = showFullProfile,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 200f),
                initialOffsetX = { it }
            ) + fadeIn(tween(380)),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 220f),
                targetOffsetX = { it }
            ) + fadeOut(tween(300)),
            modifier = Modifier.fillMaxSize()
        ) {
            TelegramFullProfileOverlay(
                chat = chat,
                messages = messages,
                isPinned = isPinned,
                isArchived = isArchived,
                currentSpec = wallpaperSpec,
                currentDim = wallpaperDim,
                onBack = { showFullProfile = false },
                onOpenSearch = {
                    showFullProfile = false
                    onOpenSearch()
                },
                onPreviewMedia = {
                    showFullProfile = false
                    onPreviewMedia(it)
                },
                onTogglePin = {
                    onTogglePin()
                    Toast.makeText(context, if (isPinned) "Sematan dilepas" else "Chat disematkan", Toast.LENGTH_SHORT).show()
                },
                onToggleArchive = {
                    onToggleArchive()
                    Toast.makeText(context, if (isArchived) "Dikeluarkan dari Arsip" else "Chat diarsipkan", Toast.LENGTH_SHORT).show()
                },
                onPickGallery = { galleryPicker.launch("image/*") },
                onApplyWallpaper = { spec, dim, all ->
                    onSaveWallpaper(spec, dim, all)
                    Toast.makeText(
                        context,
                        if (all) "Wallpaper dipasang untuk semua chat" else "Wallpaper dipasang untuk chat ini",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onRequestDeleteChat = {
                    showFullProfile = false
                    confirmDeleteChat = true
                }
            )
        }

        // Message Info Dialog
        val infoMsg = infoDialogMsg
        if (infoMsg != null) {
            AlertDialog(
                onDismissRequest = { infoDialogMsg = null },
                containerColor = palette.surfaceElevated,
                title = {
                    Text(
                        text = "Info Pesan",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    val statusTag = buildString {
                        if (infoMsg.isViewOnce) append("1× Sekali Lihat • ")
                        if (infoMsg.isDeleted) append("Dihapus pengirim • ")
                        append(if (infoMsg.isFromMe) "Terkirim" else "Diterima")
                    }
                    Text(
                        text = "Pengirim: ${infoMsg.senderName.ifBlank { infoMsg.chatName }}\nWaktu: ${NyxFormatters.formatFullDateTime(infoMsg.timestamp)}\nStatus: $statusTag",
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = { infoDialogMsg = null }) {
                        Text("Tutup", color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        if (confirmDeleteChat) {
            AlertDialog(
                onDismissRequest = { confirmDeleteChat = false },
                containerColor = palette.surfaceElevated,
                title = {
                    Text(
                        text = "Hapus Chat dari Nyx?",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(
                        text = "Semua riwayat pesan & media dari \"${chat.chatName}\" di Nyx akan dihapus permanen.",
                        color = palette.textSecondary
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteChat = false
                        onDeleteChat()
                    }) {
                        Text("Hapus", color = palette.danger, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteChat = false }) {
                        Text("Batal", color = palette.textMuted)
                    }
                }
            )
        }
    }
}

@Composable
private fun ChatWallpaperLayer(
    spec: String,
    dim: Float,
    isDark: Boolean,
    fallbackColor: Color
) {
    when {
        spec == "solid" -> {
            Box(modifier = Modifier.fillMaxSize().background(fallbackColor))
        }
        spec.startsWith("file:") -> {
            val file = File(spec.removePrefix("file:"))
            if (file.exists()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = file,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = dim.coerceIn(0f, 0.85f)))
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize().background(fallbackColor))
            }
        }
        else -> {
            val preset = WALLPAPER_PRESETS.firstOrNull { it.id == spec } ?: WALLPAPER_PRESETS.first()
            val gradColors = if (isDark) preset.darkColors else preset.lightColors
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(gradColors))
            ) {
                if (dim > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = (dim * 0.55f).coerceIn(0f, 0.65f)))
                    )
                }
            }
        }
    }
}

/**
 * 1:1 Telegram iOS Screen-3 Full-Screen Profile & Wallpaper View:
 * - Edge-to-edge 320dp Hero Avatar photo with smooth bottom scrim
 * - Floating Liquid Glass Back orb (top-left) + Galeri pill (top-right)
 * - Name + Phone overlaid at bottom-left + 4 circular frosted glass action buttons
 * - Grouped iOS rounded cards below: Contact Info, Chat Media Strip, and Wallpaper Presets + Dim Slider
 */
@Composable
private fun TelegramFullProfileOverlay(
    chat: WaChatSummary,
    messages: List<WaMessage>,
    isPinned: Boolean,
    isArchived: Boolean,
    currentSpec: String,
    currentDim: Float,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onPreviewMedia: (WaMessage) -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onPickGallery: () -> Unit,
    onApplyWallpaper: (spec: String, dim: Float, applyAll: Boolean) -> Unit,
    onRequestDeleteChat: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selectedSpec by remember(currentSpec) { mutableStateOf(currentSpec) }
    var dimValue by remember(currentDim) { mutableFloatStateOf(currentDim) }

    val hasAvatar = chat.avatarPath.isNotBlank() && File(chat.avatarPath).exists()
    val isGroup = chat.chatJid.endsWith("@g.us")
    val isLid = chat.chatJid.endsWith("@lid")
    val rawDigits = remember(chat.chatJid) {
        chat.chatJid.substringBefore("@").filter { it.isDigit() }
    }
    val hasRealPhone = !isGroup && !isLid && rawDigits.length in 8..14
    val phoneSub = remember(chat.chatJid, hasRealPhone, rawDigits, isGroup) {
        when {
            isGroup -> "Grup WhatsApp"
            hasRealPhone -> "+$rawDigits"
            else -> "Kontak WhatsApp"
        }
    }
    val chatMedia = remember(messages) {
        messages.filter {
            it.mediaPath.isNotBlank() &&
                (it.mediaType == "image" || it.mediaType == "video" || it.mediaType == "sticker") &&
                File(it.mediaPath).exists()
        }.reversed()
    }

    val heroBackdrop = rememberLayerBackdrop {
        drawRect(palette.background)
        drawContent()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
        ) {
            // 1. Full-Bleed Telegram iOS Hero Photo Header (330dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp)
            ) {
                // Hero visual captured into heroBackdrop for floating buttons
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(heroBackdrop),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasAvatar) {
                        AsyncImage(
                            model = File(chat.avatarPath),
                            contentDescription = chat.chatName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFF1A3A5C),
                                            Color(0xFF0F2038),
                                            Color(0xFF0A1220)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = NyxFormatters.initialsFor(chat.chatName),
                                fontSize = 72.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }

                    // Bottom gradient scrim for crisp white text & action orbs
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.25f),
                                    0.42f to Color.Transparent,
                                    0.72f to Color.Black.copy(alpha = 0.55f),
                                    1.0f to Color.Black.copy(alpha = 0.88f)
                                )
                            )
                    )
                }

                // Floating Top Row: Back Orb (Left) + Galeri Pill (Right)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .bouncyClickable(scaleDown = 0.90f, onClick = onBack)
                            .telegramLiquidGlass(
                                backdrop = heroBackdrop,
                                shape = CircleShape,
                                isDark = true,
                                tintAlpha = 0.36f
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Back,
                            contentDescription = "Kembali",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .bouncyClickable(scaleDown = 0.92f, onClick = onPickGallery)
                            .telegramLiquidGlass(
                                backdrop = heroBackdrop,
                                shape = RoundedCornerShape(19.dp),
                                isDark = true,
                                tintAlpha = 0.36f
                            )
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Galeri",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                // Bottom Overlay: Contact Name + Subtitle + 4 Circular Frosted Action Orbs
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = chat.chatName,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Mode Hantu • $phoneSub",
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.78f)
                    )

                    Spacer(Modifier.height(16.dp))

                    // 4 Telegram iOS Circular Glass Action Orbs (Cari, Wallpaper, Buka WA/Salin, Hapus)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TelegramHeroActionOrb(
                            icon = NyxIcons.Search,
                            label = "Cari",
                            onClick = onOpenSearch
                        )
                        TelegramHeroActionOrb(
                            icon = NyxIcons.Wallpaper,
                            label = "Wallpaper",
                            onClick = onPickGallery
                        )
                        TelegramHeroActionOrb(
                            icon = if (hasRealPhone) NyxIcons.Share else NyxIcons.Copy,
                            label = if (hasRealPhone) "Buka WA" else "Salin",
                            onClick = {
                                if (hasRealPhone) {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$rawDigits"))
                                        context.startActivity(intent)
                                    }.onFailure {
                                        NyxFormatters.copyToClipboard(context, "Nomor", phoneSub, "Disalin: $phoneSub")
                                    }
                                } else {
                                    NyxFormatters.copyToClipboard(context, "Nama", chat.chatName, "Nama kontak disalin")
                                }
                            }
                        )
                        TelegramHeroActionOrb(
                            icon = NyxIcons.DeletedRadar,
                            label = "Hapus",
                            danger = true,
                            onClick = onRequestDeleteChat
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 2. Grouped iOS Info Card (Real Phone / Group + Vault Stats — hides raw @lid IDs)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
            ) {
                if (hasRealPhone || isGroup) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                NyxFormatters.copyToClipboard(context, "Kontak", phoneSub, "Disalin: $phoneSub")
                            }
                            .padding(horizontal = 16.dp, vertical = 13.dp)
                    ) {
                        Text(
                            text = if (isGroup) "grup" else "ponsel",
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = phoneSub,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.accent
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        thickness = 0.5.dp,
                        color = palette.divider
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ProfileStatItem(label = "Total Pesan", value = "${chat.totalCount}")
                    ProfileStatItem(label = "Sekali Lihat", value = "${chat.viewOnceCount}", accent = palette.accent)
                    ProfileStatItem(label = "Dihapus", value = "${chat.deletedCount}", accent = palette.danger)
                }
            }

            // 3. Chat Media & Sekali Lihat Preview Strip (if media exists)
            if (chatMedia.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.surface)
                        .padding(vertical = 14.dp)
                ) {
                    Text(
                        text = "MEDIA & SEKALI LIHAT (${chatMedia.size})",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        color = palette.textMuted,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(chatMedia.take(16), key = { "prof_m_${it.id}" }) { mediaMsg ->
                            Box(
                                modifier = Modifier
                                    .size(74.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .bouncyClickable(scaleDown = 0.92f) { onPreviewMedia(mediaMsg) }
                            ) {
                                AsyncImage(
                                    model = File(mediaMsg.mediaPath),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (mediaMsg.isViewOnce) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "1×",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Wallpaper Presets + Dim Slider Card (edge-to-edge LazyRow, zero right-edge clipping!)
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
                    .padding(vertical = 16.dp)
            ) {
                Text(
                    text = "WALLPAPER CHAT",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    color = palette.textMuted,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(10.dp))

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(WALLPAPER_PRESETS, key = { it.id }) { preset ->
                        val isSel = selectedSpec == preset.id || (selectedSpec.isBlank() && preset.id == "none")
                        val swatchColors = if (palette.isDark) preset.darkColors else preset.lightColors
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(64.dp)
                                .bouncyClickable(scaleDown = 0.92f) {
                                    selectedSpec = preset.id
                                    onApplyWallpaper(preset.id, dimValue, false)
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Brush.verticalGradient(swatchColors))
                                    .border(
                                        width = if (isSel) 2.dp else 0.8.dp,
                                        color = if (isSel) palette.accent else palette.divider,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSel) {
                                    Icon(
                                        imageVector = NyxIcons.Check,
                                        contentDescription = null,
                                        tint = if (palette.isDark) Color.White else palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = preset.label,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                color = if (isSel) palette.accent else palette.textSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Redupkan Latar",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "${(dimValue * 100).toInt()}%",
                        fontSize = 13.sp,
                        color = palette.textSecondary
                    )
                }
                Slider(
                    value = dimValue,
                    onValueChange = { dimValue = it },
                    onValueChangeFinished = { onApplyWallpaper(selectedSpec, dimValue, false) },
                    valueRange = 0f..0.85f,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent
                    )
                )

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surfaceElevated)
                            .bouncyClickable {
                                onApplyWallpaper(selectedSpec, dimValue, true)
                                onBack()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Terapkan Semua Chat",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .bouncyClickable {
                                onApplyWallpaper(selectedSpec, dimValue, false)
                                onBack()
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Selesai",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun TelegramHeroActionOrb(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val bg = when {
        danger -> palette.danger.copy(alpha = 0.34f)
        active -> palette.accent.copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.20f)
    }
    val iconTint = if (danger) Color(0xFFFF6961) else Color.White

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(70.dp)
            .bouncyClickable(scaleDown = 0.90f, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(bg)
                .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1
        )
    }
}

@Composable
private fun ProfileStatItem(
    label: String,
    value: String,
    accent: Color = Color.Unspecified
) {
    val palette = LocalNyxPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = if (accent != Color.Unspecified) accent else palette.textPrimary
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            color = palette.textMuted
        )
    }
}

@Composable
private fun IosContextActionRow(
    label: String,
    icon: ImageVector,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val effectiveTint = if (tint == Color.Unspecified) palette.textPrimary else tint
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Normal,
            color = effectiveTint
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = effectiveTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun DateSeparatorPill(timestamp: Long) {
    val palette = LocalNyxPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (palette.isDark) Color(0x991C1C1E) else Color(0xB8FFFFFF)
                )
                .padding(horizontal = 11.dp, vertical = 4.dp)
        ) {
            Text(
                text = formatDayLabel(timestamp),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textSecondary
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TelegramChatBubble(
    msg: WaMessage,
    isGroup: Boolean,
    showSenderName: Boolean,
    connectedTop: Boolean,
    connectedBottom: Boolean,
    onPreviewMedia: (WaMessage) -> Unit,
    onLongPress: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isMe = msg.isFromMe
    val bubbleBg = when {
        msg.isDeleted -> palette.bubbleDeletedBg
        isMe -> palette.bubbleOutgoing
        else -> palette.bubbleIncoming
    }
    val textColor = when {
        msg.isDeleted -> palette.textPrimary
        isMe -> Color.White
        else -> palette.textPrimary
    }
    val timeColor = when {
        msg.isDeleted -> palette.textMuted
        isMe -> Color.White.copy(alpha = 0.78f)
        else -> palette.textMuted
    }

    val bubbleShape = if (isMe) {
        RoundedCornerShape(
            topStart = 20.dp,
            topEnd = if (connectedTop) 6.dp else 20.dp,
            bottomStart = 20.dp,
            bottomEnd = if (connectedBottom) 6.dp else 20.dp
        )
    } else {
        RoundedCornerShape(
            topStart = if (connectedTop) 6.dp else 20.dp,
            topEnd = 20.dp,
            bottomStart = if (connectedBottom) 6.dp else 20.dp,
            bottomEnd = 20.dp
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        if (showSenderName && isGroup) {
            Text(
                text = msg.senderName,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accent,
                modifier = Modifier.padding(start = 12.dp, bottom = 3.dp)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 292.dp)
                .clip(bubbleShape)
                .background(bubbleBg)
                .then(
                    if (msg.isDeleted) Modifier.border(0.8.dp, palette.danger.copy(alpha = 0.48f), bubbleShape)
                    else Modifier
                )
                .combinedClickable(
                    onClick = {
                        if (msg.mediaPath.isNotBlank() && File(msg.mediaPath).exists()) {
                            onPreviewMedia(msg)
                        }
                    },
                    onLongClick = onLongPress
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Strictly keep 1× Sekali Lihat & Dihapus badges clearly visible!
            if (msg.isViewOnce || msg.isDeleted) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    if (msg.isViewOnce) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isMe) Color.White.copy(alpha = 0.22f) else palette.accent.copy(alpha = 0.18f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "1× Sekali Lihat",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isMe) Color.White else palette.accent
                            )
                        }
                    }
                    if (msg.isDeleted) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.danger.copy(alpha = 0.22f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Dihapus",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.danger
                            )
                        }
                    }
                }
            }

            // Media / Video / Voice Note block
            val mediaFile = remember(msg.mediaPath) {
                if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
            }
            val hasFile = mediaFile != null && mediaFile.exists()

            if (hasFile && mediaFile != null) {
                when (msg.mediaType) {
                    "image", "sticker", "video" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 150.dp, max = 240.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .clickable { onPreviewMedia(msg) }
                        ) {
                            AsyncImage(
                                model = mediaFile,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (msg.mediaType == "video") {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.58f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = NyxIcons.Play,
                                        contentDescription = "Putar",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            // 40dp comfortable quick-download button
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.60f))
                                    .bouncyClickable {
                                        scope.launch {
                                            val ok = NyxEngineClient.saveMediaToGallery(context, msg).isSuccess
                                            Toast.makeText(
                                                context,
                                                if (ok) "Tersimpan ke Galeri" else "Gagal menyimpan",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NyxIcons.Download,
                                    contentDescription = "Unduh",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        if (msg.text.isNotBlank()) Spacer(Modifier.height(6.dp))
                    }
                    "audio", "ptt" -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isMe) Color.White.copy(alpha = 0.16f) else palette.surfaceElevated
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = NyxIcons.AudioWave,
                                contentDescription = null,
                                tint = if (isMe) Color.White else palette.accent,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Voice Note",
                                color = textColor,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (isMe) Color.White.copy(alpha = 0.24f) else palette.accent)
                                    .bouncyClickable {
                                        scope.launch {
                                            val ok = NyxEngineClient.saveMediaToGallery(context, msg).isSuccess
                                            Toast.makeText(
                                                context,
                                                if (ok) "Voice Note tersimpan" else "Gagal menyimpan",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NyxIcons.Download,
                                    contentDescription = "Unduh",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (msg.text.isNotBlank()) Spacer(Modifier.height(6.dp))
                    }
                }
            }

            // Inline compact timestamp on short text bubbles (Telegram iOS density)
            val bodyText = when {
                msg.text.isNotBlank() -> msg.text
                !hasFile -> NyxFormatters.mediaBadgeLabel(msg.mediaType, msg.isViewOnce)
                else -> ""
            }
            val timeStr = NyxFormatters.formatTimestamp(msg.timestamp)

            if (bodyText.isNotBlank() && bodyText.length <= 26 && !bodyText.contains('\n')) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = bodyText,
                        color = textColor,
                        fontSize = 15.5.sp,
                        lineHeight = 20.5.sp
                    )
                    Text(
                        text = timeStr,
                        fontSize = 10.5.sp,
                        color = timeColor,
                        modifier = Modifier.padding(bottom = 1.dp)
                    )
                }
            } else {
                if (bodyText.isNotBlank()) {
                    Text(
                        text = bodyText,
                        color = textColor,
                        fontSize = 15.5.sp,
                        lineHeight = 20.5.sp
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = timeStr,
                    fontSize = 10.5.sp,
                    color = timeColor,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}

private suspend fun copyWallpaperToInternal(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
        val outFile = File(dir, "wp_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
        if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
    }.getOrNull()
}

private fun isSameDay(ts1: Long, ts2: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = ts1 }
    val c2 = Calendar.getInstance().apply { timeInMillis = ts2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

private fun formatDayLabel(ts: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = ts }
    if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) return "Hari Ini"
    now.add(Calendar.DAY_OF_YEAR, -1)
    if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) return "Kemarin"
    return SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date(ts))
}
