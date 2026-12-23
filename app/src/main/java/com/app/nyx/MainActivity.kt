package com.app.nyx

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.NyxLocalStore
import com.app.nyx.data.NyxPreferences
import com.app.nyx.data.NyxAutoVault
import com.app.nyx.data.NyxVaultFallback
import com.app.nyx.data.NyxTab
import com.app.nyx.data.NyxThemeMode
import com.app.nyx.data.WaChatSummary
import com.app.nyx.data.WaMessage
import com.app.nyx.service.NyxEngineService
import com.app.nyx.service.NyxNotificationListener
import com.app.nyx.ui.components.NyxLiquidDock
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import com.app.nyx.ui.screens.ChatDetailScreen
import com.app.nyx.ui.screens.ChatListScreen
import com.app.nyx.ui.screens.DeletedRadarScreen
import com.app.nyx.ui.screens.MediaPreviewOverlay
import com.app.nyx.ui.screens.NyxLockOverlay
import com.app.nyx.ui.screens.PairingSheet
import com.app.nyx.ui.screens.SearchScreen
import com.app.nyx.ui.screens.SettingsScreen
import com.app.nyx.ui.screens.ViewOnceMediaScreen
import com.app.nyx.ui.theme.NyxTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private lateinit var prefs: NyxPreferences
    private lateinit var engineClient: NyxEngineClient
    private lateinit var localStore: NyxLocalStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prefs = NyxPreferences(this)
        engineClient = NyxEngineClient(prefs.getOrCreateEngineToken())
        localStore = NyxLocalStore.getInstance(this)

        requestNotificationPermissionIfNeeded()
        if (prefs.shieldEnabled) NyxEngineService.start(this)

        setContent {
            NyxRoot(
                prefs = prefs,
                client = engineClient,
                localStore = localStore,
                onPromptBiometric = { onSuccess -> launchBiometricPrompt(onSuccess) },
                checkListenerEnabled = { NyxNotificationListener.isEnabled(this) },
                onSetEngineRunning = { run ->
                    if (run) NyxEngineService.start(this) else NyxEngineService.stop(this)
                }
            )
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
    }

    private fun launchBiometricPrompt(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val canAuth = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) return

        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Buka Kunci NYX")
            .setSubtitle("Verifikasi untuk mengakses arsip pesan & View-Once")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }
}

@Composable
private fun NyxRoot(
    prefs: NyxPreferences,
    client: NyxEngineClient,
    localStore: NyxLocalStore,
    onPromptBiometric: (onSuccess: () -> Unit) -> Unit,
    checkListenerEnabled: () -> Boolean,
    onSetEngineRunning: (Boolean) -> Unit
) {
    var shieldEnabled by remember { mutableStateOf(prefs.shieldEnabled) }
    var lockEnabled by remember { mutableStateOf(prefs.lockEnabled) }
    var isLocked by remember { mutableStateOf(prefs.lockEnabled && prefs.hasPin()) }
    var selectedTab by remember { mutableStateOf(NyxTab.CHATS) }
    var activeChat by remember { mutableStateOf<WaChatSummary?>(null) }
    var activeChatMessages by remember { mutableStateOf<List<WaMessage>>(emptyList()) }
    var previewMedia by remember { mutableStateOf<WaMessage?>(null) }
    var showSearch by remember { mutableStateOf(false) }
    var showPairing by remember { mutableStateOf(false) }

    var engineStatus by remember { mutableStateOf(EngineStatus()) }
    var chats by remember { mutableStateOf<List<WaChatSummary>>(emptyList()) }
    var deletedMessages by remember { mutableStateOf<List<WaMessage>>(emptyList()) }
    var mediaMessages by remember { mutableStateOf<List<WaMessage>>(emptyList()) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    suspend fun refreshAll() {
        val status = client.getStatus()
        if (status.engineReachable) {
            engineStatus = status
            chats = client.getChats()
            deletedMessages = client.getDeletedMessages()
            mediaMessages = client.getViewOnceMedia()
            activeChat?.let { open ->
                activeChatMessages = client.getMessages(open.chatJid)
            }
        } else {
            // Engine is OFF or starting: keep EVERY chat, deleted msg, photo & session status visible from local SQLite!
            val (tot, del, vo) = NyxVaultFallback.readCounts(context)
            val savedWa = NyxVaultFallback.readSavedWaSession(context)
            engineStatus = engineStatus.copy(
                engineReachable = false,
                connected = false,
                loggedIn = savedWa.loggedIn,
                jid = if (savedWa.loggedIn) savedWa.jid.ifBlank { engineStatus.jid } else "",
                pushName = if (savedWa.loggedIn) savedWa.pushName.ifBlank { engineStatus.pushName } else "",
                messageCount = tot,
                deletedCount = del,
                viewOnceCount = vo
            )
            chats = NyxVaultFallback.readChats(context)
            deletedMessages = NyxVaultFallback.readDeleted(context)
            mediaMessages = NyxVaultFallback.readViewOnce(context)
            activeChat?.let { open ->
                activeChatMessages = NyxVaultFallback.readMessages(context, open.chatJid)
            }
        }
    }

    // Auto-restore from /Documents/NYX/ if freshly installed/reset, then live poll + auto-sync
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var tick = 0
            if (NyxAutoVault.autoRestoreIfNeeded(context)) {
                if (shieldEnabled) {
                    onSetEngineRunning(false)
                    delay(350L)
                    onSetEngineRunning(true)
                    delay(500L)
                }
            }
            while (isActive) {
                refreshAll()
                if (tick % 4 == 1) {
                    NyxAutoVault.autoSyncToExternal(context)
                }
                tick++
                delay(2_500L)
            }
        }
    }

    // Load messages immediately when opening a chat
    LaunchedEffect(activeChat?.chatJid) {
        val open = activeChat
        if (open != null) {
            val live = client.getMessages(open.chatJid)
            activeChatMessages = if (live.isNotEmpty() || engineStatus.engineReachable) live
            else NyxVaultFallback.readMessages(context, open.chatJid)
        } else {
            activeChatMessages = emptyList()
        }
    }

    // Trigger biometric automatically when locked
    LaunchedEffect(isLocked) {
        if (isLocked && prefs.biometricEnabled) {
            onPromptBiometric { isLocked = false }
        }
    }

    BackHandler(enabled = previewMedia != null || showSearch || activeChat != null) {
        when {
            previewMedia != null -> previewMedia = null
            showSearch -> showSearch = false
            activeChat != null -> activeChat = null
        }
    }

    NyxTheme(themeMode = NyxThemeMode.SYSTEM) {
        val backdrop = rememberLayerBackdrop {
            drawRect(Color.Transparent)
            drawContent()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            // Main tabbed content captured into Liquid Glass backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
            ) {
                when (selectedTab) {
                    NyxTab.CHATS -> ChatListScreen(
                        status = engineStatus,
                        shieldEnabled = shieldEnabled,
                        chats = chats,
                        onToggleShield = { enable ->
                            shieldEnabled = enable
                            prefs.shieldEnabled = enable
                            onSetEngineRunning(enable)
                            if (!enable) engineStatus = engineStatus.copy(connected = false, engineReachable = false)
                        },
                        onOpenChat = { activeChat = it },
                        onOpenPairing = {
                            if (!shieldEnabled) {
                                shieldEnabled = true
                                prefs.shieldEnabled = true
                                onSetEngineRunning(true)
                            }
                            showPairing = true
                        },
                        onOpenSettings = { selectedTab = NyxTab.SETTINGS },
                        onOpenSearch = { showSearch = true },
                        onRefresh = { scope.launch { refreshAll() } }
                    )

                    NyxTab.DELETED -> DeletedRadarScreen(
                        deletedMessages = deletedMessages,
                        onPreviewMedia = { previewMedia = it },
                        onDeleteItem = { msg ->
                            deletedMessages = deletedMessages.filterNot { it.id == msg.id }
                            scope.launch {
                                NyxVaultFallback.deleteMessage(context, msg.id, msg.mediaPath)
                                refreshAll()
                            }
                        },
                        onClearAll = {
                            deletedMessages = emptyList()
                            scope.launch {
                                NyxVaultFallback.clearDeletedHistory(context)
                                refreshAll()
                            }
                        }
                    )

                    NyxTab.VIEW_ONCE -> ViewOnceMediaScreen(
                        mediaMessages = mediaMessages,
                        onPreviewMedia = { previewMedia = it },
                        onDeleteSavedOnly = { items ->
                            val dropIds = items.map { it.id }.toSet()
                            mediaMessages = mediaMessages.filterNot { it.id in dropIds }
                            scope.launch {
                                NyxVaultFallback.deleteMessagesByIds(context, items.map { it.id to it.mediaPath })
                                refreshAll()
                            }
                        },
                        onClearAll = { viewOnceOnly ->
                            mediaMessages = if (viewOnceOnly) mediaMessages.filterNot { it.isViewOnce } else emptyList()
                            scope.launch {
                                NyxVaultFallback.clearMediaHistory(context, viewOnceOnly)
                                refreshAll()
                            }
                        }
                    )

                    NyxTab.SETTINGS -> SettingsScreen(
                        status = engineStatus,
                        shieldEnabled = shieldEnabled,
                        lockEnabled = lockEnabled,
                        hasPin = prefs.hasPin(),
                        onToggleShield = { enable ->
                            shieldEnabled = enable
                            prefs.shieldEnabled = enable
                            onSetEngineRunning(enable)
                            if (!enable) engineStatus = engineStatus.copy(connected = false, engineReachable = false)
                        },
                        onToggleLock = { enable, pin ->
                            if (!pin.isNullOrBlank()) prefs.setPin(pin)
                            lockEnabled = enable
                            prefs.lockEnabled = enable
                        },
                        onOpenPairing = {
                            if (!shieldEnabled) {
                                shieldEnabled = true
                                prefs.shieldEnabled = true
                                onSetEngineRunning(true)
                            }
                            showPairing = true
                        },
                        onLogoutWa = {
                            scope.launch {
                                client.logout()
                                refreshAll()
                            }
                        },
                        onClearHistory = {
                            scope.launch {
                                client.clearHistory()
                                localStore.clearAll()
                                refreshAll()
                            }
                        },
                        onStorageGranted = {
                            scope.launch {
                                delay(1200L)
                                if (NyxAutoVault.autoRestoreIfNeeded(context) && shieldEnabled) {
                                    onSetEngineRunning(false)
                                    delay(350L)
                                    onSetEngineRunning(true)
                                    delay(500L)
                                }
                                refreshAll()
                            }
                        }
                    )
                }
            }

            // Floating 120fps Liquid Glass Dock + Search Orb
            if (activeChat == null && !showSearch && previewMedia == null && !showPairing) {
                NyxLiquidDock(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    onOpenSearch = { showSearch = true },
                    backdrop = backdrop,
                    deletedBadge = engineStatus.deletedCount,
                    viewOnceBadge = engineStatus.viewOnceCount,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            // Ghost Chat Detail Overlay
            AnimatedVisibility(
                visible = activeChat != null,
                enter = slideInHorizontally(animationSpec = spring(dampingRatio = 0.85f, stiffness = 322.3f), initialOffsetX = { it }) + fadeIn(),
                exit = slideOutHorizontally(animationSpec = spring(dampingRatio = 0.85f, stiffness = 322.3f), targetOffsetX = { it }) + fadeOut()
            ) {
                activeChat?.let { chat ->
                    ChatDetailScreen(
                        chat = chat,
                        messages = activeChatMessages,
                        onBack = { activeChat = null },
                        onPreviewMedia = { previewMedia = it },
                        onDeleteMessage = { msg ->
                            activeChatMessages = activeChatMessages.filterNot { it.id == msg.id }
                            deletedMessages = deletedMessages.filterNot { it.id == msg.id }
                            mediaMessages = mediaMessages.filterNot { it.id == msg.id }
                            scope.launch {
                                NyxVaultFallback.deleteMessage(context, msg.id, msg.mediaPath)
                                refreshAll()
                            }
                        },
                        onSendMessage = { text ->
                            val res = client.sendMessage(chat.chatJid, text)
                            if (res.isSuccess) {
                                activeChatMessages = client.getMessages(chat.chatJid)
                                chats = client.getChats()
                            }
                            res
                        }
                    )
                }
            }

            // Unified Search Overlay
            AnimatedVisibility(
                visible = showSearch,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                SearchScreen(
                    onSearchWa = { q -> if (engineStatus.engineReachable) client.searchMessages(q) else NyxVaultFallback.searchMessages(context, q) },
                    onSearchVault = { q -> localStore.searchNotifications(q) },
                    onClose = { showSearch = false }
                )
            }

            // Full-Screen Decrypted View-Once Lightbox
            AnimatedVisibility(
                visible = previewMedia != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                previewMedia?.let { msg ->
                    MediaPreviewOverlay(
                        msg = msg,
                        onClose = { previewMedia = null },
                        onDelete = {
                            previewMedia = null
                            mediaMessages = mediaMessages.filterNot { it.id == msg.id }
                            deletedMessages = deletedMessages.filterNot { it.id == msg.id }
                            activeChatMessages = activeChatMessages.filterNot { it.id == msg.id }
                            scope.launch {
                                NyxVaultFallback.deleteMessage(context, msg.id, msg.mediaPath)
                                refreshAll()
                            }
                        }
                    )
                }
            }

            // WhatsApp 8-Digit Pairing Sheet
            if (showPairing) {
                PairingSheet(
                    status = engineStatus,
                    initialPhone = prefs.lastPhoneInput,
                    onRequestPair = { phone -> client.requestPairCode(phone) },
                    onSavePhone = { prefs.lastPhoneInput = it },
                    onDismiss = { showPairing = false }
                )
            }



            // Biometric / PIN Lock Guard
            if (isLocked) {
                NyxLockOverlay(
                    onVerifyPin = { prefs.verifyPin(it) },
                    onRequestBiometric = { onPromptBiometric { isLocked = false } },
                    onUnlocked = { isLocked = false }
                )
            }
        }
    }
}
