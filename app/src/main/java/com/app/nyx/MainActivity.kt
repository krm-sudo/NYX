package com.app.nyx

import com.app.nyx.security.NyxTamperedOverlay
import com.app.nyx.security.NyxIntegrityGuard
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import com.app.nyx.ui.theme.LocalNyxPalette
import androidx.compose.foundation.background
import android.Manifest
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import com.app.nyx.ui.components.AppleMotion
import com.app.nyx.data.TypingState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.app.nyx.data.NyxAutoVault
import com.app.nyx.data.NyxContactResolver
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.NyxLocalStore
import com.app.nyx.data.NyxLockMode
import com.app.nyx.data.NyxPreferences
import com.app.nyx.data.NyxTab
import com.app.nyx.data.NyxThemeMode
import com.app.nyx.data.NyxVaultFallback
import com.app.nyx.data.WaChatSummary
import com.app.nyx.data.WaMessage
import com.app.nyx.data.WaStatusGroup
import com.app.nyx.data.WaStatusItem
import com.app.nyx.service.NyxEngineService
import com.app.nyx.service.NyxHdStatusUploader
import com.app.nyx.service.NyxNotificationListener
import com.app.nyx.ui.components.NyxLiquidDock
import com.app.nyx.ui.components.NyxSplashOverlay
import com.app.nyx.ui.screens.ChatDetailScreen
import com.app.nyx.ui.screens.ChatListScreen
import com.app.nyx.ui.screens.DeletedRadarScreen
import com.app.nyx.ui.screens.HdStatusScreen
import com.app.nyx.ui.screens.MediaPreviewOverlay
import com.app.nyx.ui.screens.NyxLockOverlay
import com.app.nyx.ui.screens.PairingSheet
import com.app.nyx.ui.screens.SearchScreen
import com.app.nyx.ui.screens.SettingsScreen
import com.app.nyx.ui.screens.StatusViewerOverlay
import com.app.nyx.ui.screens.ViewOnceMediaScreen
import com.app.nyx.ui.theme.NyxTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MainActivity : FragmentActivity() {

    private lateinit var prefs: NyxPreferences
    private lateinit var engineClient: NyxEngineClient
    private lateinit var localStore: NyxLocalStore
    private var pendingDeviceLockSuccess: (() -> Unit)? = null

    private val deviceLockLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = pendingDeviceLockSuccess
        pendingDeviceLockSuccess = null
        if (result.resultCode == RESULT_OK) {
            cb?.invoke()
        }
    }

    override fun onStart() {
        super.onStart()
        NyxHdStatusUploader.setAppForeground(this, true)
    }

    override fun onStop() {
        super.onStop()
        NyxHdStatusUploader.setAppForeground(this, false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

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
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_CONTACTS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.READ_CONTACTS)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1001)
        }
    }

    private fun launchBiometricPrompt(onSuccess: () -> Unit) {
        val keyguard = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard == null || !keyguard.isDeviceSecure) {
            Toast.makeText(
                this,
                "Kunci layar HP belum diaktifkan di pengaturan perangkat",
                Toast.LENGTH_SHORT
            ).show()
            onSuccess()
            return
        }

        // Device Screen Lock ONLY (PIN/Pola/Sandi HP — tanpa biometrik)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val manager = BiometricManager.from(this)
            val canAuth = manager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            if (canAuth == BiometricManager.BIOMETRIC_SUCCESS) {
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
                    .setTitle("Buka Kunci Nyx")
                    .setSubtitle("Masukkan kunci layar HP untuk membuka Nyx")
                    .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    .build()
                prompt.authenticate(info)
                return
            }
        }

        // Fallback for Android 8-10 (API 26-29): native Keyguard screen-lock prompt
        @Suppress("DEPRECATION")
        val confirmIntent = keyguard.createConfirmDeviceCredentialIntent(
            "Buka Kunci Nyx",
            "Masukkan kunci layar HP untuk membuka Nyx"
        )
        if (confirmIntent != null) {
            pendingDeviceLockSuccess = onSuccess
            deviceLockLauncher.launch(confirmIntent)
        } else {
            onSuccess()
        }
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
    var pairingEngineActive by remember { mutableStateOf(false) }
    var lockMode by remember { mutableStateOf(prefs.lockMode) }
    var isLocked by remember {
        mutableStateOf(
            when (prefs.lockMode) {
                NyxLockMode.OFF -> false
                NyxLockMode.BIOMETRIC_ONLY -> true
                NyxLockMode.PIN_ONLY, NyxLockMode.BOTH -> prefs.hasPin()
            }
        )
    }
    var selectedTab by remember { mutableStateOf(NyxTab.CHATS) }
    var activeChat by remember { mutableStateOf<WaChatSummary?>(null) }
    var activeChatMessages by remember { mutableStateOf<List<WaMessage>>(emptyList()) }
    var previewMedia by remember { mutableStateOf<WaMessage?>(null) }
    var activeStatusGroup by remember { mutableStateOf<WaStatusGroup?>(null) }
    var statusStartAtEnd by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var downloadedVoIds by remember { mutableStateOf(prefs.getDownloadedViewOnceIds()) }
    var showPairing by remember { mutableStateOf(false) }
    var showHdStatus by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }
    var tempCacheBytes by remember { mutableStateOf(0L) }

    var initialLoaded by remember { mutableStateOf(false) }
    var engineStatus by remember { mutableStateOf(EngineStatus()) }
    var chats by remember { mutableStateOf<List<WaChatSummary>>(emptyList()) }
    var statusGroups by remember { mutableStateOf<List<WaStatusGroup>>(emptyList()) }
    var deletedMessages by remember { mutableStateOf<List<WaMessage>>(emptyList()) }
    var mediaMessages by remember { mutableStateOf<List<WaMessage>>(emptyList()) }
    var typingStates by remember { mutableStateOf<Map<String, TypingState>>(emptyMap()) }

    var pinnedJids by remember { mutableStateOf(prefs.getPinnedChats()) }
    var archivedJids by remember { mutableStateOf(prefs.getArchivedChats()) }
    var wallpaperVersion by remember { mutableIntStateOf(0) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var refreshCycle by remember { mutableIntStateOf(0) }
    val refreshMutex = remember { Mutex() }
    val pendingRealtimeRefresh = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    suspend fun refreshAll(forceFull: Boolean = false, fromRealtime: Boolean = false) {
        if (refreshMutex.isLocked) {
            if (fromRealtime) pendingRealtimeRefresh.set(true)
            if (!forceFull) return
        }
        refreshMutex.withLock {
        var pass = 0
        do {
            pendingRealtimeRefresh.set(false)
            val passForceFull = forceFull && pass == 0
            pass++
        val cycle = refreshCycle
        refreshCycle = cycle + 1
        val fullSync = passForceFull || cycle == 0 || (cycle % 4 == 0)

        // Auto-sync device Contacts if permission was just granted mid-session
        if (NyxContactResolver.isEmpty() && NyxContactResolver.hasPermission(context)) {
            NyxContactResolver.syncFromDevice(context)
        }

        // Keep Shield state synced if disabled directly from the Notification action button
        val prefShield = prefs.shieldEnabled
        if (prefShield != shieldEnabled) {
            shieldEnabled = prefShield
        }

        val status = client.getStatus()
        if (status.engineReachable) {
            if (status != engineStatus) engineStatus = status
            val open = activeChat
            if (open != null) {
                coroutineScope {
                    val msgsDef = async { NyxContactResolver.resolveMessages(client.getMessages(open.chatJid)) }
                    val chatsDef = if (fullSync) async { NyxContactResolver.resolveChats(client.getChats()) } else null
                    val freshMsgs = msgsDef.await()
                    if (freshMsgs != activeChatMessages) activeChatMessages = freshMsgs
                    chatsDef?.await()?.let { freshChats ->
                        if (freshChats != chats) chats = freshChats
                        freshChats.firstOrNull { it.chatJid == open.chatJid }?.let { fresh ->
                            if (fresh != open) activeChat = fresh
                        }
                    }
                }
            } else {
                coroutineScope {
                    val chatsDef = async { NyxContactResolver.resolveChats(client.getChats()) }
                    val statusesDef = if (fullSync || selectedTab == NyxTab.CHATS || activeStatusGroup != null) {
                        async { client.getStatuses() }
                    } else null
                    val delDef = if (fullSync || selectedTab == NyxTab.DELETED) {
                        async { NyxContactResolver.resolveMessages(client.getDeletedMessages()) }
                    } else null
                    val mediaDef = if (fullSync || selectedTab == NyxTab.VIEW_ONCE) {
                        async { NyxContactResolver.resolveMessages(client.getViewOnceMedia()) }
                    } else null
                    val cacheDef = if (selectedTab == NyxTab.SETTINGS) {
                        async {
                            val engBytes = client.getTempCacheBytes()
                            val coilDir = java.io.File(context.cacheDir, "nyx_img_cache")
                            val coilBytes = coilDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                            (if (engBytes >= 0L) engBytes else 0L) + coilBytes
                        }
                    } else null

                    val freshChats = chatsDef.await()
                    if (freshChats != chats) chats = freshChats

                    statusesDef?.await()?.let { rawStatuses ->
                        val freshStatuses = NyxContactResolver.resolveStatusGroups(groupStatuses(rawStatuses, freshChats))
                        if (freshStatuses != statusGroups) {
                            statusGroups = freshStatuses
                            activeStatusGroup?.let { openGroup ->
                                freshStatuses.firstOrNull { it.senderJid == openGroup.senderJid }?.let { updated ->
                                    if (updated != openGroup) activeStatusGroup = updated
                                }
                            }
                        }
                    }
                    delDef?.await()?.let { freshDel ->
                        if (freshDel != deletedMessages) deletedMessages = freshDel
                    }
                    mediaDef?.await()?.let { freshMedia ->
                        if (freshMedia != mediaMessages) mediaMessages = freshMedia
                    }
                    cacheDef?.await()?.let { bytes ->
                        tempCacheBytes = bytes
                    }
                }
            }
        } else {
            val (tot, del, vo) = NyxVaultFallback.readCounts(context)
            val savedWa = NyxVaultFallback.readSavedWaSession(context)
            val nextStatus = engineStatus.copy(
                engineReachable = false,
                connected = false,
                loggedIn = savedWa.loggedIn,
                jid = if (savedWa.loggedIn) savedWa.jid.ifBlank { engineStatus.jid } else "",
                pushName = if (savedWa.loggedIn) savedWa.pushName.ifBlank { engineStatus.pushName } else "",
                messageCount = tot,
                deletedCount = del,
                viewOnceCount = vo
            )
            if (nextStatus != engineStatus) engineStatus = nextStatus
            val freshChats = NyxContactResolver.resolveChats(NyxVaultFallback.readChats(context))
            if (freshChats != chats) chats = freshChats
            if (fullSync) {
                val freshStatuses = NyxContactResolver.resolveStatusGroups(groupStatuses(NyxVaultFallback.readStatuses(context), freshChats))
                if (freshStatuses != statusGroups) statusGroups = freshStatuses
                val freshDel = NyxContactResolver.resolveMessages(NyxVaultFallback.readDeleted(context))
                if (freshDel != deletedMessages) deletedMessages = freshDel
                val freshMedia = NyxContactResolver.resolveMessages(NyxVaultFallback.readViewOnce(context))
                if (freshMedia != mediaMessages) mediaMessages = freshMedia
            }
            activeChat?.let { open ->
                val freshMsgs = NyxContactResolver.resolveMessages(NyxVaultFallback.readMessages(context, open.chatJid))
                if (freshMsgs != activeChatMessages) activeChatMessages = freshMsgs
            }
        }
        } while (pendingRealtimeRefresh.compareAndSet(true, false) && pass < 3)
        }
    }

    // Auto-restore from /Documents/NYX/ if freshly installed/reset, then live poll + auto-sync
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var tick = 0
            launch {
                if (NyxContactResolver.syncFromDevice(context)) {
                    refreshAll(forceFull = true)
                }
            }
            if (NyxAutoVault.autoRestoreIfNeeded(context)) {
                if (prefs.shieldEnabled) {
                    onSetEngineRunning(false)
                    delay(350L)
                    onSetEngineRunning(true)
                    delay(500L)
                }
            }
            // Instant real-time update listener (<80ms when a new WhatsApp message arrives, 0% idle CPU)
            launch {
                var lastSeq = 0L
                while (isActive) {
                    if (prefs.shieldEnabled || pairingEngineActive) {
                        val nextSeq = client.waitForUpdate(lastSeq)
                        if (nextSeq != null && nextSeq != lastSeq) {
                            lastSeq = nextSeq
                            delay(30L)
                            refreshAll(fromRealtime = true)
                        } else if (nextSeq == null) {
                            delay(1_200L)
                        }
                    } else {
                        delay(1_500L)
                    }
                }
            }
            while (isActive) {
                refreshAll()
                if (!initialLoaded) initialLoaded = true
                tick++
                delay(4_000L)
            }
        }
    }

    // Fast 1s lightweight typing-indicator poller (in-memory loopback, zero DB load)
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                val needsTyping = activeChat != null || selectedTab == NyxTab.CHATS
                if (needsTyping && prefs.shieldEnabled && engineStatus.engineReachable) {
                    val freshTyping = client.getTypingStates()
                    if (freshTyping != typingStates) typingStates = freshTyping
                } else if (!prefs.shieldEnabled && typingStates.isNotEmpty()) {
                    typingStates = emptyMap()
                }
                delay(1_000L)
            }
        }
    }

    fun markChatReadLocal(chatJid: String, latestTs: Long) {
        val ts = maxOf(latestTs, System.currentTimeMillis())
        chats = chats.map {
            if (it.chatJid == chatJid && it.unreadCount > 0) it.copy(unreadCount = 0) else it
        }
        scope.launch {
            val ok = client.markChatRead(chatJid, ts)
            if (!ok) {
                NyxVaultFallback.markChatRead(context, chatJid, ts)
            }
        }
    }

    // Load messages immediately when opening a chat & mark as read locally in Nyx
    LaunchedEffect(activeChat?.chatJid) {
        val open = activeChat
        if (open != null) {
            markChatReadLocal(open.chatJid, open.lastTimestamp)
            val live = NyxContactResolver.resolveMessages(client.getMessages(open.chatJid))
            activeChatMessages = if (live.isNotEmpty() || engineStatus.engineReachable) live
            else NyxContactResolver.resolveMessages(NyxVaultFallback.readMessages(context, open.chatJid))
        } else {
            activeChatMessages = emptyList()
        }
    }

    // Keep chat marked read when new incoming messages arrive while user is inside the chat
    LaunchedEffect(activeChat?.chatJid, activeChatMessages.lastOrNull()?.timestamp) {
        val open = activeChat ?: return@LaunchedEffect
        val latestMsgTs = activeChatMessages.lastOrNull()?.timestamp ?: open.lastTimestamp
        if (latestMsgTs > 0L) {
            markChatReadLocal(open.chatJid, latestMsgTs)
        }
    }

    // Trigger device screen lock automatically ONLY when user selected BIOMETRIC_ONLY
    LaunchedEffect(isLocked, lockMode) {
        if (isLocked && lockMode == NyxLockMode.BIOMETRIC_ONLY) {
            onPromptBiometric { isLocked = false }
        }
    }

    BackHandler(enabled = activeStatusGroup != null || previewMedia != null || showSearch || showHdStatus || activeChat != null) {
        when {
            activeStatusGroup != null -> activeStatusGroup = null
            previewMedia != null -> previewMedia = null
            showSearch -> showSearch = false
            showHdStatus -> showHdStatus = false
            activeChat != null -> activeChat = null
        }
    }

    val systemIsDark = isSystemInDarkTheme()
    NyxTheme(themeMode = themeMode) {
        val backdrop = rememberLayerBackdrop {
            drawRect(Color.Transparent)
            drawContent()
        }

        val overlayActive = activeChat != null || activeStatusGroup != null || showSearch || showPairing || showHdStatus
        val bgParallaxScale by animateFloatAsState(
            targetValue = if (overlayActive) 0.94f else 1f,
            animationSpec = AppleMotion.PagePush,
            label = "bg_parallax_scale"
        )
        val bgParallaxAlpha by animateFloatAsState(
            targetValue = if (overlayActive) 0.72f else 1f,
            animationSpec = AppleMotion.Smooth,
            label = "bg_parallax_alpha"
        )

        val isAuthenticApk = remember { NyxIntegrityGuard.isAuthentic(context) }
        if (!isAuthenticApk) {
            NyxTamperedOverlay()
            return@NyxTheme
        }

        val rootBg = LocalNyxPalette.current.background
        val globalFocusManager = LocalFocusManager.current
        val globalKeyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(
            selectedTab,
            activeChat?.chatJid,
            activeStatusGroup != null,
            showSearch,
            previewMedia != null,
            showPairing,
            showHdStatus,
            isLocked
        ) {
            if (!showSearch) {
                globalFocusManager.clearFocus(force = true)
                globalKeyboard?.hide()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(rootBg)
        ) {
            // Main tabbed content captured into Liquid Glass backdrop (solid canvas prevents purple windowBackground flash)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rootBg)
                    .graphicsLayer {
                        scaleX = bgParallaxScale
                        scaleY = bgParallaxScale
                        alpha = bgParallaxAlpha
                    }
                    .layerBackdrop(backdrop)
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        (fadeIn(tween(400)) + scaleIn(initialScale = 0.97f, animationSpec = AppleMotion.PagePush))
                            .togetherWith(fadeOut(tween(320)))
                    },
                    label = "main_tab_motion"
                ) { currentTab ->
                when (currentTab) {
                    NyxTab.CHATS -> ChatListScreen(
                        status = engineStatus,
                        shieldEnabled = shieldEnabled,
                        isLoading = !initialLoaded,
                        chats = chats,
                        statuses = statusGroups,
                        typingStates = typingStates,
                        pinnedJids = pinnedJids,
                        archivedJids = archivedJids,
                        onToggleShield = { enable ->
                            val isPairedNow = engineStatus.loggedIn || engineStatus.jid.isNotBlank()
                            if (enable && !isPairedNow) {
                                Toast.makeText(context, "Tautkan nomor WhatsApp terlebih dahulu", Toast.LENGTH_SHORT).show()
                            } else {
                                shieldEnabled = enable
                                prefs.shieldEnabled = enable
                                onSetEngineRunning(enable)
                                if (!enable) engineStatus = engineStatus.copy(connected = false, engineReachable = false)
                            }
                        },
                        onOpenChat = { activeChat = it },
                        onOpenStatus = { statusStartAtEnd = false; activeStatusGroup = it },
                        onOpenHdStatus = { showHdStatus = true },
                        onOpenPairing = {
                            if (!shieldEnabled && !pairingEngineActive) {
                                pairingEngineActive = true
                                onSetEngineRunning(true)
                            }
                            showPairing = true
                        },
                        onOpenSettings = { selectedTab = NyxTab.SETTINGS },
                        onOpenSearch = { showSearch = true },
                        onToggleTheme = {
                            val currentlyDark = when (themeMode) {
                                NyxThemeMode.LIGHT -> false
                                NyxThemeMode.DARK, NyxThemeMode.OLED -> true
                                NyxThemeMode.SYSTEM -> systemIsDark
                            }
                            val next = if (currentlyDark) NyxThemeMode.LIGHT else NyxThemeMode.DARK
                            themeMode = next
                            prefs.themeMode = next
                        },
                        onTogglePin = { jid ->
                            pinnedJids = prefs.togglePinChat(jid)
                        },
                        onToggleArchive = { jid ->
                            archivedJids = prefs.toggleArchiveChat(jid)
                            pinnedJids = prefs.getPinnedChats()
                        },
                        onDeleteChat = { chat ->
                            chats = chats.filterNot { it.chatJid == chat.chatJid }
                            prefs.removeChatMetadata(chat.chatJid)
                            pinnedJids = prefs.getPinnedChats()
                            archivedJids = prefs.getArchivedChats()
                            scope.launch {
                                NyxVaultFallback.deleteChat(context, chat.chatJid)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onArchiveChats = { jids ->
                            jids.forEach { jid ->
                                archivedJids = prefs.toggleArchiveChat(jid)
                            }
                            pinnedJids = prefs.getPinnedChats()
                        },
                        onDeleteChats = { chosen ->
                            val dropJids = chosen.map { it.chatJid }.toSet()
                            chats = chats.filterNot { it.chatJid in dropJids }
                            dropJids.forEach { prefs.removeChatMetadata(it) }
                            pinnedJids = prefs.getPinnedChats()
                            archivedJids = prefs.getArchivedChats()
                            scope.launch {
                                dropJids.forEach { jid ->
                                    NyxVaultFallback.deleteChat(context, jid)
                                }
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        }
                    )

                    NyxTab.DELETED -> DeletedRadarScreen(
                        deletedMessages = deletedMessages,
                        downloadedIds = downloadedVoIds,
                        onPreviewMedia = { previewMedia = it },
                        onDeleteItem = { msg ->
                            deletedMessages = deletedMessages.filterNot { it.id == msg.id }
                            scope.launch {
                                NyxVaultFallback.deleteMessage(context, msg.id, msg.mediaPath)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onDeleteItems = { items ->
                            val dropIds = items.map { it.id }.toSet()
                            deletedMessages = deletedMessages.filterNot { it.id in dropIds }
                            scope.launch {
                                NyxVaultFallback.deleteMessagesByIds(context, items.map { it.id to it.mediaPath })
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onClearAll = {
                            deletedMessages = emptyList()
                            scope.launch {
                                NyxVaultFallback.clearDeletedHistory(context)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        }
                    )

                    NyxTab.VIEW_ONCE -> ViewOnceMediaScreen(
                        mediaMessages = mediaMessages,
                        downloadedIds = downloadedVoIds,
                        onPreviewMedia = { previewMedia = it },
                        onDeleteSavedOnly = { items ->
                            val dropIds = items.map { it.id }.toSet()
                            mediaMessages = mediaMessages.filterNot { it.id in dropIds }
                            scope.launch {
                                NyxVaultFallback.deleteMessagesByIds(context, items.map { it.id to it.mediaPath })
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onClearAll = { viewOnceOnly ->
                            mediaMessages = if (viewOnceOnly) mediaMessages.filterNot { it.isViewOnce } else emptyList()
                            scope.launch {
                                NyxVaultFallback.clearMediaHistory(context, viewOnceOnly)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        }
                    )

                    NyxTab.SETTINGS -> SettingsScreen(
                        status = engineStatus,
                        shieldEnabled = shieldEnabled,
                        lockMode = lockMode,
                        hasPin = prefs.hasPin(),
                        globalWallpaperSpec = remember(wallpaperVersion) { prefs.getGlobalWallpaperSpec() },
                        globalWallpaperDim = remember(wallpaperVersion) { prefs.getGlobalWallpaperDim() },
                        onSaveGlobalWallpaper = { spec, dim ->
                            prefs.setGlobalWallpaper(spec, dim, clearPerChatOverrides = true)
                            wallpaperVersion++
                        },
                        onToggleShield = { enable ->
                            val isPairedNow = engineStatus.loggedIn || engineStatus.jid.isNotBlank()
                            if (enable && !isPairedNow) {
                                Toast.makeText(context, "Tautkan nomor WhatsApp terlebih dahulu", Toast.LENGTH_SHORT).show()
                            } else {
                                shieldEnabled = enable
                                prefs.shieldEnabled = enable
                                onSetEngineRunning(enable)
                                if (!enable) engineStatus = engineStatus.copy(connected = false, engineReachable = false)
                            }
                        },
                        onChangeLockMode = { mode, pin ->
                            if (!pin.isNullOrBlank()) prefs.setPin(pin)
                            lockMode = mode
                            prefs.lockMode = mode
                        },
                        onOpenPairing = {
                            if (!shieldEnabled && !pairingEngineActive) {
                                pairingEngineActive = true
                                onSetEngineRunning(true)
                            }
                            showPairing = true
                        },
                        onLogoutWa = {
                            engineStatus = engineStatus.copy(
                                loggedIn = false,
                                connected = false,
                                jid = "",
                                pushName = "",
                                pairingCode = ""
                            )
                            activeChat = null
                            activeChatMessages = emptyList()
                            activeStatusGroup = null
                            Toast.makeText(context, "Memutuskan tautan WhatsApp...", Toast.LENGTH_SHORT).show()
                            scope.launch {
                                val ok = client.logout()
                                if (!ok) {
                                    // Fallback if Shield/engine was paused: clear session DB in nyx_engine dir directly
                                    val engineDir = java.io.File(context.filesDir, "nyx_engine")
                                    listOf(
                                        "nyx_wa_session.db",
                                        "nyx_wa_session.db-wal",
                                        "nyx_wa_session.db-shm"
                                    ).forEach { name ->
                                        runCatching { java.io.File(engineDir, name).delete() }
                                        runCatching { java.io.File(context.filesDir, name).delete() }
                                    }
                                }
                                shieldEnabled = false
                                prefs.shieldEnabled = false
                                pairingEngineActive = false
                                onSetEngineRunning(false)
                                refreshAll(forceFull = true)
                                Toast.makeText(context, "Tautan WhatsApp diputuskan", Toast.LENGTH_SHORT).show()
                            }
                        },
                        tempCacheSizeLabel = if (tempCacheBytes < 1024L * 1024L) {
                            "${(tempCacheBytes / 1024L).coerceAtLeast(0L)} KB"
                        } else {
                            String.format(java.util.Locale.US, "%.1f MB", tempCacheBytes / (1024.0 * 1024.0))
                        },
                        onClearTempCache = {
                            scope.launch {
                                client.clearTempCache()
                                runCatching { java.io.File(context.cacheDir, "nyx_img_cache").deleteRecursively() }
                                tempCacheBytes = 0L
                                Toast.makeText(context, "Cache sementara dibersihkan (Sekali Lihat & Dihapus tetap aman)", Toast.LENGTH_SHORT).show()
                                refreshAll()
                            }
                        },
                        onClearHistory = {
                            chats = emptyList()
                            statusGroups = emptyList()
                            deletedMessages = emptyList()
                            mediaMessages = emptyList()
                            activeChat = null
                            activeChatMessages = emptyList()
                            pinnedJids = emptySet()
                            archivedJids = emptySet()
                            downloadedVoIds = emptySet()
                            prefs.clearAllAppChatData()
                            wallpaperVersion++
                            scope.launch {
                                val engineCleared = client.clearHistory()
                                if (!engineCleared) {
                                    NyxVaultFallback.clearAllHistory(context)
                                }
                                runCatching { java.io.File(context.cacheDir, "nyx_img_cache").deleteRecursively() }
                                localStore.clearAll()
                                NyxAutoVault.clearExternalVault(context)
                                refreshAll(forceFull = true)
                            }
                        },
                        onStorageGranted = {
                            scope.launch {
                                if (shieldEnabled) {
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
            }

            // Floating 120fps Liquid Glass Dock + Search Orb (slow Apple liquid glide)
            AnimatedVisibility(
                visible = activeChat == null && activeStatusGroup == null && !showSearch && !showHdStatus && previewMedia == null && !showPairing,
                enter = slideInVertically(
                    animationSpec = AppleMotion.sheetOpen(),
                    initialOffsetY = { it / 2 }
                ) + fadeIn(tween(260)) + scaleIn(initialScale = 0.93f, animationSpec = AppleMotion.SheetOpen),
                exit = slideOutVertically(
                    animationSpec = AppleMotion.swipeSettle(),
                    targetOffsetY = { it / 2 }
                ) + fadeOut(tween(200)) + scaleOut(targetScale = 0.94f, animationSpec = AppleMotion.Smooth),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                NyxLiquidDock(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    onOpenSearch = { showSearch = true },
                    backdrop = backdrop,
                    deletedBadge = engineStatus.deletedCount,
                    viewOnceBadge = engineStatus.viewOnceCount
                )
            }

            // Telegram iOS Liquid Glass Chat Detail Overlay
            AnimatedVisibility(
                visible = activeChat != null,
                enter = slideInHorizontally(animationSpec = AppleMotion.pagePush(), initialOffsetX = { it }) + fadeIn(tween(380)),
                exit = slideOutHorizontally(animationSpec = AppleMotion.pagePush(), targetOffsetX = { it }) + fadeOut(tween(320))
            ) {
                activeChat?.let { chat ->
                    val wpSpec = remember(chat.chatJid, wallpaperVersion) { prefs.getWallpaperSpec(chat.chatJid) }
                    val wpDim = remember(chat.chatJid, wallpaperVersion) { prefs.getWallpaperDim(chat.chatJid) }
                    ChatDetailScreen(
                        chat = chat,
                        messages = activeChatMessages,
                        typingState = typingStates[chat.chatJid],
                        isPinned = chat.chatJid in pinnedJids,
                        isArchived = chat.chatJid in archivedJids,
                        wallpaperSpec = wpSpec,
                        wallpaperDim = wpDim,
                        onBack = { activeChat = null },
                        onOpenSearch = { showSearch = true },
                        onPreviewMedia = { previewMedia = it },
                        downloadedIds = downloadedVoIds,
                        onDeleteMessages = { items ->
                            val dropIds = items.map { it.id }.toSet()
                            activeChatMessages = activeChatMessages.filterNot { it.id in dropIds }
                            deletedMessages = deletedMessages.filterNot { it.id in dropIds }
                            mediaMessages = mediaMessages.filterNot { it.id in dropIds }
                            scope.launch {
                                NyxVaultFallback.deleteMessagesByIds(context, items.map { it.id to it.mediaPath })
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onDeleteMessage = { msg ->
                            activeChatMessages = activeChatMessages.filterNot { it.id == msg.id }
                            deletedMessages = deletedMessages.filterNot { it.id == msg.id }
                            mediaMessages = mediaMessages.filterNot { it.id == msg.id }
                            scope.launch {
                                NyxVaultFallback.deleteMessage(context, msg.id, msg.mediaPath)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onTogglePin = {
                            pinnedJids = prefs.togglePinChat(chat.chatJid)
                        },
                        onToggleArchive = {
                            archivedJids = prefs.toggleArchiveChat(chat.chatJid)
                            pinnedJids = prefs.getPinnedChats()
                        },
                        onDeleteChat = {
                            activeChat = null
                            chats = chats.filterNot { it.chatJid == chat.chatJid }
                            prefs.removeChatMetadata(chat.chatJid)
                            pinnedJids = prefs.getPinnedChats()
                            archivedJids = prefs.getArchivedChats()
                            scope.launch {
                                NyxVaultFallback.deleteChat(context, chat.chatJid)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        },
                        onClearChat = {
                            activeChatMessages = emptyList()
                            deletedMessages = deletedMessages.filterNot { it.chatJid == chat.chatJid }
                            mediaMessages = mediaMessages.filterNot { it.chatJid == chat.chatJid }
                            scope.launch {
                                val clearedEngine = client.clearChat(chat.chatJid)
                                if (!clearedEngine) {
                                    NyxVaultFallback.clearChatMessages(context, chat.chatJid)
                                }
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                Toast.makeText(context, "Isi chat berhasil dibersihkan", Toast.LENGTH_SHORT).show()
                                refreshAll(forceFull = true)
                            }
                        },
                        onSaveWallpaper = { spec, dim, applyAll ->
                            prefs.setWallpaper(chat.chatJid, spec, dim, applyAll)
                            wallpaperVersion++
                        },
                        onSendMessage = { text, replyTarget ->
                            val replySenderJid = replyTarget?.let {
                                if (it.senderJid.isNotBlank() && it.senderJid != "me") it.senderJid else ""
                            }.orEmpty()
                            val replySenderName = replyTarget?.let {
                                if (it.isFromMe) "Saya" else it.senderName.ifBlank { chat.chatName }
                            }.orEmpty()
                            val replyText = replyTarget?.text.orEmpty()
                            val res = client.sendMessage(
                                chatJid = chat.chatJid,
                                text = text,
                                quotedId = replyTarget?.id.orEmpty(),
                                quotedSender = replySenderName,
                                quotedSenderJid = replySenderJid,
                                quotedText = replyText
                            )
                            if (res.isSuccess) {
                                activeChatMessages = NyxContactResolver.resolveMessages(client.getMessages(chat.chatJid))
                                val updated = NyxContactResolver.resolveChats(client.getChats())
                                chats = updated
                                updated.firstOrNull { it.chatJid == chat.chatJid }?.let { fresh ->
                                    if (activeChat?.chatJid == fresh.chatJid) activeChat = fresh
                                }
                            }
                            res
                        },
                        onSendMedia = { uri, mediaType, caption ->
                            val res = client.sendMedia(context, chat.chatJid, uri, mediaType, caption)
                            if (res.isSuccess) {
                                activeChatMessages = NyxContactResolver.resolveMessages(client.getMessages(chat.chatJid))
                                val updated = NyxContactResolver.resolveChats(client.getChats())
                                chats = updated
                                updated.firstOrNull { it.chatJid == chat.chatJid }?.let { fresh ->
                                    if (activeChat?.chatJid == fresh.chatJid) activeChat = fresh
                                }
                            }
                            res
                        }
                    )
                }
            }

            // Unified Search Overlay (iOS Spotlight slow zoom-glide)
            AnimatedVisibility(
                visible = showSearch,
                enter = scaleIn(initialScale = 0.94f, animationSpec = AppleMotion.PopupOpen) +
                    slideInVertically(animationSpec = AppleMotion.sheetOpen(), initialOffsetY = { -it / 14 }) +
                    fadeIn(tween(240)),
                exit = scaleOut(targetScale = 0.96f, animationSpec = AppleMotion.Smooth) + fadeOut(tween(260))
            ) {
                SearchScreen(
                    onSearchWa = { q -> if (engineStatus.engineReachable) client.searchMessages(q) else NyxVaultFallback.searchMessages(context, q) },
                    onSearchVault = { q -> localStore.searchNotifications(q) },
                    onClose = { showSearch = false }
                )
            }

            // Isolated HD Status Uploader (Zero compression, auto-cleans temp files)
            AnimatedVisibility(
                visible = showHdStatus,
                enter = slideInHorizontally(animationSpec = AppleMotion.pagePush(), initialOffsetX = { it }) + fadeIn(tween(380)),
                exit = slideOutHorizontally(animationSpec = AppleMotion.pagePush(), targetOffsetX = { it }) + fadeOut(tween(320))
            ) {
                HdStatusScreen(
                    status = engineStatus,
                    client = client,
                    onBack = { showHdStatus = false },
                    onPosted = {
                        showHdStatus = false
                        scope.launch { refreshAll(forceFull = true) }
                    }
                )
            }

            // Full-Screen Decrypted Media Lightbox (Apple Photos slow zoom transition)
            AnimatedVisibility(
                visible = previewMedia != null,
                enter = scaleIn(initialScale = 0.88f, animationSpec = AppleMotion.SheetOpen) + fadeIn(tween(260)),
                exit = scaleOut(targetScale = 0.90f, animationSpec = AppleMotion.Smooth) + fadeOut(tween(280))
            ) {
                previewMedia?.let { snap ->
                    val msg = remember(snap, activeChatMessages, mediaMessages, deletedMessages) {
                        activeChatMessages.firstOrNull { it.id == snap.id }
                            ?: mediaMessages.firstOrNull { it.id == snap.id }
                            ?: deletedMessages.firstOrNull { it.id == snap.id }
                            ?: snap
                    }
                    MediaPreviewOverlay(
                        msg = msg,
                        isAlreadyDownloaded = msg.id in downloadedVoIds,
                        onDownloaded = { id -> downloadedVoIds = prefs.markViewOnceDownloaded(id) },
                        onClose = { previewMedia = null },
                        onDelete = {
                            previewMedia = null
                            mediaMessages = mediaMessages.filterNot { it.id == msg.id }
                            deletedMessages = deletedMessages.filterNot { it.id == msg.id }
                            activeChatMessages = activeChatMessages.filterNot { it.id == msg.id }
                            scope.launch {
                                NyxVaultFallback.deleteMessage(context, msg.id, msg.mediaPath)
                                NyxAutoVault.autoSyncToExternal(context, forceAllowEmpty = true, pruneDeletedMedia = true)
                                refreshAll()
                            }
                        }
                    )
                }
            }

            // Full-Screen Nyx Mode WhatsApp Status Viewer (Foto, Video & Teks + 1-Tap Download)
            AnimatedVisibility(
                visible = activeStatusGroup != null,
                enter = scaleIn(initialScale = 0.92f, animationSpec = AppleMotion.SheetOpen) + fadeIn(tween(220)),
                exit = scaleOut(targetScale = 0.94f, animationSpec = AppleMotion.Smooth) + fadeOut(tween(200))
            ) {
                activeStatusGroup?.let { group ->
                    val effectiveGroups = if (statusGroups.any { it.senderJid == group.senderJid }) {
                        statusGroups
                    } else {
                        listOf(group) + statusGroups
                    }
                    val groupIdx = effectiveGroups.indexOfFirst { it.senderJid == group.senderJid }.coerceAtLeast(0)
                    StatusViewerOverlay(
                        groups = effectiveGroups,
                        initialGroupIndex = groupIdx,
                        onDismiss = {
                            statusStartAtEnd = false
                            activeStatusGroup = null
                        }
                    )
                }
            }

            // Auto-enable Nyx Shield the moment pairing succeeds
            LaunchedEffect(engineStatus.loggedIn) {
                if (engineStatus.loggedIn && pairingEngineActive) {
                    pairingEngineActive = false
                    if (!shieldEnabled) {
                        shieldEnabled = true
                        prefs.shieldEnabled = true
                    }
                }
            }

            // WhatsApp 8-Digit Pairing Sheet
            if (showPairing) {
                PairingSheet(
                    status = engineStatus,
                    initialPhone = prefs.lastPhoneInput,
                    onRequestPair = { phone ->
                        if (!shieldEnabled && !pairingEngineActive) {
                            pairingEngineActive = true
                            onSetEngineRunning(true)
                        }
                        var res = client.requestPairCode(phone)
                        var retries = 0
                        while (!res.ok && res.error.contains("belum siap", ignoreCase = true) && retries < 6) {
                            delay(500L)
                            res = client.requestPairCode(phone)
                            retries++
                        }
                        if (res.ok) Result.success(res.code)
                        else Result.failure(Exception(res.error.ifBlank { "Gagal membuat kode pairing" }))
                    },
                    onSavePhone = { prefs.lastPhoneInput = it },
                    onDismiss = {
                        showPairing = false
                        val isPairedNow = engineStatus.loggedIn || engineStatus.jid.isNotBlank()
                        if (!isPairedNow && !shieldEnabled && pairingEngineActive) {
                            pairingEngineActive = false
                            onSetEngineRunning(false)
                        }
                    }
                )
            }



            // Mode-Aware Lock Guard (Apple Face ID slow bloom-unlock transition)
            AnimatedVisibility(
                visible = isLocked,
                enter = fadeIn(tween(300)),
                exit = scaleOut(targetScale = 1.06f, animationSpec = AppleMotion.Smooth) + fadeOut(tween(360))
            ) {
                NyxLockOverlay(
                    lockMode = lockMode,
                    onVerifyPin = { prefs.verifyPin(it) },
                    onRequestBiometric = { onPromptBiometric { isLocked = false } },
                    onUnlocked = { isLocked = false }
                )
            }

            // Animated Ghost Peek Splash Screen (eyes glance left -> right -> center)
            NyxSplashOverlay(
                visible = showSplash,
                onFinished = { showSplash = false }
            )
        }
    }
}


private fun groupStatuses(
    items: List<WaStatusItem>,
    chats: List<WaChatSummary>
): List<WaStatusGroup> {
    if (items.isEmpty()) return emptyList()
    val avatarByJid = chats.associate { it.chatJid to it.avatarPath }
    return items
        .groupBy { it.senderJid }
        .map { (jid, list) ->
            val sorted = list.sortedBy { it.timestamp }
            val latest = sorted.last()
            val avatar = list.firstOrNull { it.avatarPath.isNotBlank() }?.avatarPath
                ?: avatarByJid[jid].orEmpty()
            WaStatusGroup(
                senderJid = jid,
                senderName = latest.senderName.ifBlank { jid.substringBefore("@") },
                avatarPath = avatar,
                latestTimestamp = latest.timestamp,
                items = sorted
            )
        }
        .sortedByDescending { it.latestTimestamp }
}
