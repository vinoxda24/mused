package com.mused.multi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.Display
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mused.multi.ui.MuseColors
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.mused.multi.ui.AccountFilter
import com.mused.multi.ui.AccountStatus
import com.mused.multi.ui.AccountSwitcherScreen
import com.mused.multi.ui.AddAccountSheet
import com.mused.multi.ui.DailyActivityPoint
import com.mused.multi.ui.GroupAttachment
import com.mused.multi.ui.MessageAttachment
import com.mused.multi.ui.HomeTab
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.LocalGroupMessage
import com.mused.multi.ui.HomeTelemetry
import com.mused.multi.ui.MuseAccount
import com.mused.multi.ui.MuseUsageQuota
import com.mused.multi.ui.MuseVaultTheme
import com.mused.multi.ui.PermissionsOnboardingDialog
import com.mused.multi.ui.CardStyleState
import com.mused.multi.ui.PillState
import com.mused.multi.ui.ThemeState
import com.mused.multi.ui.WebViewWorkspaceScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private val FILE_PROVIDER_AUTHORITY = BuildConfig.APPLICATION_ID + ".fileprovider"
private const val MAX_ATTACHMENT_BYTES = 50L * 1024L * 1024L

/** v1.9.178: batas total lampiran sekali kirim (foto + file). */
private const val MAX_PENDING_ATTACHMENTS = 12

class MainActivity : ComponentActivity() {
    private lateinit var accountRepository: AccountRepository
    private lateinit var groupRepository: GroupRepository
    private lateinit var telemetryCollector: TelemetryCollector
    private val webViewManager = MuseWebViewManager.shared

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionRefreshTick++ }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@registerForActivityResult

        val data = result.data
        val uris = parseFileChooserResult(result.resultCode, data)
        callback.onReceiveValue(uris)
    }

    // v1.9.178: Foto bisa memilih banyak sekaligus (maks 12 total lampiran).
    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PENDING_ATTACHMENTS)
    ) { uris -> handlePickedAttachments(uris) }

    private val videoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let { handlePickedAttachment(it) } }

    // v1.9.178: File bisa memilih banyak sekaligus.
    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> handlePickedAttachments(uris) }

    // v1.9.82: pemilih audio untuk lampiran grup (menu "Audio").
    private val audioPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { handlePickedAttachment(it) } }

    // v1.9.82: izin baca media HP (READ_MEDIA_* / READ_EXTERNAL_STORAGE).
    private val mediaPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionRefreshTick++ }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshTick++
        if (granted) launchCamera()
        else Toast.makeText(this, "Izin kamera dibutuhkan untuk foto.", Toast.LENGTH_SHORT).show()
    }

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (ok && file != null && file.exists()) {
            addPendingAttachments(
                listOf(
                    GroupAttachment(
                        uri = FileProvider.getUriForFile(this, FILE_PROVIDER_AUTHORITY, file),
                        name = file.name.substringAfter("_", file.name),
                        mime = "image/jpeg",
                        size = file.length()
                    )
                )
            )
        }
    }

    private var accounts by mutableStateOf<List<MuseAccount>>(emptyList())
    private var groups by mutableStateOf<List<LocalGroup>>(emptyList())
    private var groupMessages by mutableStateOf<List<LocalGroupMessage>>(emptyList())
    private var selectedHomeTab by mutableStateOf(HomeTab.HOME)
    private var selectedFilter by mutableStateOf(AccountFilter.ALL)
    private var activeAccountId by mutableStateOf<String?>(null)
    private var showAddSheet by mutableStateOf(false)
    private var telemetry by mutableStateOf(HomeTelemetry())
    private var dailyActivity by mutableStateOf<List<DailyActivityPoint>>(emptyList())
    private var cookieAccountIds by mutableStateOf<Set<String>>(emptySet())
    private var warmAccountIds by mutableStateOf<Set<String>>(emptySet())
    private var webViewRenderEpoch by mutableIntStateOf(0)
    private var sessionStartElapsedMs: Long = 0L

    // --- Rotasi grup (v1.9.82: loop berjalan di AutoRelayService; Activity
    // hanya menyimpan cermin status untuk UI, diperbarui lewat broadcast
    // progres service) ---
    private var relayRunningGroupId by mutableStateOf<String?>(null)
    // v1.9.174: pesan chat pribadi yang dikirim saat balasan sebelumnya
    // masih berjalan — dulu dibuang diam-diam (balasan terasa lama/tidak
    // datang), sekarang diantre dan dikirim begitu giliran selesai.
    private val pendingPrivateTriggers = mutableMapOf<String, MutableList<String>>()
    private val suppressedQueueGroups = mutableSetOf<String>()
    private var relayStartedAtMs: Long = 0L
    private var relayStatusText by mutableStateOf("")
    private var relayStageAccountId by mutableStateOf<String?>(null)

    // --- Mode Otomatis (cermin status service, seperti rotasi) ---
    private var autoRunningGroupId by mutableStateOf<String?>(null)

    // --- Perizinan baterai (v1.9.82): ditawarkan sekali per sesi aplikasi
    // saat rotasi/otomatis dimulai. ---
    private var batteryPromptShownThisSession = false

    // --- Onboarding perizinan (v1.9.82): sekali saat fresh install. ---
    private var showPermissionsOnboarding by mutableStateOf(false)
    private var permissionRefreshTick by mutableIntStateOf(0)

    private val stopAutoReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                AutoRelayService.ACTION_STOP_AUTO -> stopAutoMode()
                AutoRelayService.ACTION_STOP_RELAY -> stopRelay()
                AutoRelayService.ACTION_STOP_ALL -> {
                    stopRelay()
                    stopAutoMode()
                }
            }
        }
    }

    // v1.9.139: muat ulang pesan dari penyimpanan dikoales (broadcast
    // beruntun = satu parse), di IO, dan instance pesan lama dipakai
    // ulang per id supaya bubble yang tidak berubah tidak recompose.
    // Sebelumnya tiap broadcast parse ulang SEMUA pesan dan mengganti
    // seluruh daftar dengan objek baru.
    private var reloadMessagesJob: Job? = null
    // v1.9.181: reload yang ditunda selama WebView akun terbuka —
    // diterapkan begitu kembali ke layar utama (lihat LaunchedEffect
    // activeAccountId). Pesan tetap tersimpan service + notifikasi
    // tetap masuk; yang ditunda hanya refresh UI-nya.
    private var pendingReloadGroupMessages = false
    private var pendingLagNotificationMs: Long? = null
    private fun scheduleReloadGroupMessages() {
        // v1.9.181: WebView akun sedang terbuka — jangan ganggu main
        // thread/render WebView dengan merge + recompose layar utama
        // yang tidak terlihat. Chat grup yang sedang dibuka berada di
        // layar utama (activeAccountId null), jadi tetap realtime.
        if (activeAccountId != null) {
            pendingReloadGroupMessages = true
            return
        }
        reloadMessagesJob?.cancel()
        reloadMessagesJob = lifecycleScope.launch {
            delay(250L)
            // Snapshot referensi state saat ini; merge di background
            // memakai snapshot ini, main thread hanya menerapkan hasil.
            val messagesSnapshot = groupMessages
            val groupsSnapshot = groups
            val accountsSnapshot = accounts
            val loaded = withContext(Dispatchers.IO) { groupRepository.loadMessages() }
            // v1.9.173: service bisa membuat ruang chat pribadi baru.
            val loadedGroups = withContext(Dispatchers.IO) { groupRepository.loadGroups() }
            // v1.9.174: foto profil dari marker Bridge ditulis service ke
            // penyimpanan akun — muat ulang supaya daftar Chat pribadi
            // langsung menampilkan foto baru tanpa restart app.
            val loadedAccounts = withContext(Dispatchers.IO) { accountRepository.loadAccounts() }
            // v1.9.181: seluruh merge + perbandingan daftar (sebelumnya
            // di main thread, ikut berebut dengan render WebView saat
            // notifikasi Bridge masuk) sekarang di Default.
            val mergeStart = SystemClock.elapsedRealtime()
            val result = withContext(Dispatchers.Default) {
                val nextGroups = if (loadedGroups != groupsSnapshot) {
                    val localOnlyGroups = groupsSnapshot.filter { local ->
                        loadedGroups.none { it.id == local.id }
                    }
                    loadedGroups + localOnlyGroups
                } else {
                    null
                }
                val existingById = messagesSnapshot.associateBy { it.id }
                val loadedIds = loaded.mapTo(HashSet()) { it.id }
                val merged = loaded.map { existingById[it.id] ?: it }
                val localOnly = messagesSnapshot.filter { it.id !in loadedIds }
                val next = if (localOnly.isEmpty()) merged else merged + localOnly
                val nextAccounts =
                    if (loadedAccounts.map { it.id to it.avatarUri } !=
                        accountsSnapshot.map { it.id to it.avatarUri }
                    ) {
                        accountsSnapshot.map { current ->
                            loadedAccounts.firstOrNull { it.id == current.id }
                                ?.let { current.copy(avatarUri = it.avatarUri) } ?: current
                        }
                    } else {
                        null
                    }
                // v1.9.165: isi sama (instance sama per id) jangan ganti
                // daftar — penggantian memicu recompose chat (berkedip).
                Triple(
                    nextGroups,
                    nextAccounts,
                    if (next != messagesSnapshot) next else null
                )
            }
            // WebView akun dibuka di tengah proses — tunda penerapan.
            if (activeAccountId != null) {
                pendingReloadGroupMessages = true
                return@launch
            }
            // State berubah selama merge (mis. pesan lokal baru) —
            // jangan timpa dengan hasil snapshot lama; jadwalkan ulang.
            if (groupMessages !== messagesSnapshot ||
                groups !== groupsSnapshot ||
                accounts !== accountsSnapshot
            ) {
                scheduleReloadGroupMessages()
                return@launch
            }
            val mergeMs = SystemClock.elapsedRealtime() - mergeStart
            val uiStart = SystemClock.elapsedRealtime()
            result.first?.let { groups = it }
            result.second?.let { accounts = it }
            result.third?.let { groupMessages = it }
            pendingLagNotificationMs?.let { notificationMs ->
                WebViewLagLog.record(
                    notificationMs,
                    mergeMs,
                    SystemClock.elapsedRealtime() - uiStart
                )
                pendingLagNotificationMs = null
            }
        }
    }

    /** v1.9.82: cermin status lari dari service — indikator titik, teks
     *  status, akun giliran, dan muat ulang pesan grup (service juga
     *  menulis pesan ke penyimpanan yang sama). */
    private val relayProgressReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AutoRelayService.ACTION_RELAY_PROGRESS) return
            val groupId = intent.getStringExtra(AutoRelayService.EXTRA_PROGRESS_GROUP_ID) ?: return
            val running = intent.getBooleanExtra(AutoRelayService.EXTRA_PROGRESS_RUNNING, false)
            val mode = intent.getStringExtra(AutoRelayService.EXTRA_PROGRESS_MODE)
            val status = intent.getStringExtra(AutoRelayService.EXTRA_PROGRESS_STATUS) ?: ""
            val stageAccount = intent.getStringExtra(AutoRelayService.EXTRA_PROGRESS_STAGE_ACCOUNT)
            if (running) {
                if (mode == RelayRun.MODE_AUTO) {
                    autoRunningGroupId = groupId
                    relayRunningGroupId = null
                } else {
                    relayRunningGroupId = groupId
                    autoRunningGroupId = null
                }
                relayStatusText = status
                relayStageAccountId = stageAccount
            } else {
                if (relayRunningGroupId == groupId) relayRunningGroupId = null
                if (autoRunningGroupId == groupId) autoRunningGroupId = null
                relayStatusText = ""
                relayStageAccountId = null
                // v1.9.174: kirim antrean chat pribadi berikutnya — kecuali
                // lari dihentikan pengguna (siaran berhenti datang saat
                // lari tersimpan masih ada; siaran selesai berikutnya
                // membuang antrean, bukan menjalankannya).
                if (RelayRunStore.load(this@MainActivity) != null) {
                    suppressedQueueGroups.add(groupId)
                } else if (suppressedQueueGroups.remove(groupId)) {
                    pendingPrivateTriggers.remove(groupId)
                }
                val queued = if (groupId in suppressedQueueGroups) null
                    else pendingPrivateTriggers.remove(groupId)
                if (!queued.isNullOrEmpty()) {
                    groups.firstOrNull { it.id == groupId }?.let { target ->
                        startRelay(target, queued.joinToString("\n"))
                    }
                } else if (groupId !in suppressedQueueGroups &&
                    relayRunningGroupId == null && autoRunningGroupId == null &&
                    pendingPrivateTriggers.isNotEmpty()
                ) {
                    // v1.9.179: lanjutkan antrean chat pribadi grup lain
                    // (pesan masal ke banyak akun lokal berjalan berurutan).
                    val nextEntry = pendingPrivateTriggers.entries.first()
                    pendingPrivateTriggers.remove(nextEntry.key)
                    groups.firstOrNull { it.id == nextEntry.key }?.let { target ->
                        startRelay(target, nextEntry.value.joinToString("\n"))
                    }
                }
            }
            // Pesan baru dari service — muat ulang di IO (v1.9.138),
            // gabung per id agar append lokal belum tersimpan tidak hilang.
            scheduleReloadGroupMessages()
        }
    }

    /** v1.9.94: pesan Bridge dari service latar — muat ulang chat grup. */
    private val bridgeMessagesReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BridgePollingService.ACTION_BRIDGE_MESSAGES) return
            if (activeAccountId != null) {
                pendingLagNotificationMs =
                    intent.getLongExtra(BridgePollingService.EXTRA_NOTIFICATION_MS, 0L)
            }
            scheduleReloadGroupMessages()
        }
    }

    // --- Lampiran grup (foto/video/file, dua arah) ---
    private var pendingGroupAttachments by mutableStateOf<List<GroupAttachment>>(emptyList())
    private var relayPendingAttachmentUri: Uri? = null
    @Volatile
    private var relayAttachmentDelivered = false
    private var pendingCameraFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // v1.9.52: terapkan tema tersimpan sebelum UI pertama digambar.
        // v1.9.169: startup defensif — data lama rusak tidak boleh FC.
        runCatching { ThemeState.loadAndApply(this) }
        runCatching { PillState.loadAndApply(this) }
        runCatching { CardStyleState.loadAndApply(this) }
        runCatching { ProxyManager.applySaved(this) }

        enableHighRefreshRate()
        configureSystemBars(isHome = true)

        accountRepository = AccountRepository(this)
        groupRepository = GroupRepository(this)
        RelayLog.init(this)
        WebViewLagLog.init(this)
        // v1.9.174: catat crash ke log teknis sebelum proses mati, supaya
        // "app restart sendiri" bisa didiagnosis dari Log bug.
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                RelayLog.add(
                    "CRASH",
                    "${error.javaClass.simpleName}: ${error.message} " +
                        "di ${thread.name} — " +
                        error.stackTrace.take(6).joinToString(" <- ") {
                            "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
                        }
                )
            }
            previousHandler?.uncaughtException(thread, error)
        }
        groups = runCatching { groupRepository.loadGroups() }.getOrDefault(emptyList())
        // v1.9.184: app dibuka (cold start) langsung ke grup yang
        // di-pin — GroupsPage membuka grup pin itu sendiri. Tanpa
        // grup pin perilaku lama (tab Akun). Ketukan notifikasi di
        // handleNotificationIntent tetap menimpa pilihan ini.
        if (groups.any { it.pinned && it.privateAccountId == null }) {
            selectedHomeTab = HomeTab.GROUPS
        }
        groupMessages = runCatching { groupRepository.loadMessages() }.getOrDefault(emptyList())
        // v1.9.36: hapus gelembung info "Grup dibuat/diubah" yang
        // sudah tersimpan (Yagi: "Ini APUS") — gelembung sistem lain
        // (Rotasi dimulai/selesai, Mode Otomatis) tetap dipertahankan.
        val privateGroupIds = groups.filter { it.privateAccountId != null }.mapTo(HashSet()) { it.id }
        val purgedMessages = groupMessages.filterNot {
            it.senderId == "system" &&
                (it.text.startsWith("Grup dibuat") || it.text.startsWith("Grup diubah") ||
                    // v1.9.174: gelembung sistem rotasi lama di chat pribadi dibuang.
                    (it.groupId in privateGroupIds && it.text.startsWith("Rotasi")))
        }
        if (purgedMessages.size != groupMessages.size) {
            groupMessages = purgedMessages
            groupRepository.saveMessages(purgedMessages)
            groups.forEach { saveTranscriptFile(it) }
        }
        telemetryCollector = TelemetryCollector(this)
        runCatching { BridgePollingService.startIfNeeded(this) }
        accounts = runCatching { accountRepository.loadAccounts() }.getOrDefault(emptyList())
        dailyActivity = runCatching { accountRepository.loadRecentDailyActivity() }.getOrDefault(emptyList())
        runCatching { MuseNotificationHelper.ensureChannels(this) }
        requestNotificationPermissionIfNeeded()
        runCatching { handleNotificationIntent(intent) }
        ContextCompat.registerReceiver(
            this,
            stopAutoReceiver,
            IntentFilter().apply {
                addAction(AutoRelayService.ACTION_STOP_AUTO)
                addAction(AutoRelayService.ACTION_STOP_RELAY)
                addAction(AutoRelayService.ACTION_STOP_ALL)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            relayProgressReceiver,
            IntentFilter(AutoRelayService.ACTION_RELAY_PROGRESS),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            bridgeMessagesReceiver,
            IntentFilter(BridgePollingService.ACTION_BRIDGE_MESSAGES),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        // v1.9.82: bila ada lari service yang aktif (mis. Activity dibuka
        // lagi setelah di-swipe), pulihkan cermin statusnya dari penyimpanan.
        runCatching { RelayRunStore.load(this) }.getOrNull()?.let { activeRun ->
            if (activeRun.isAuto) autoRunningGroupId = activeRun.groupId
            else relayRunningGroupId = activeRun.groupId
        }
        showPermissionsOnboarding = !isPermissionsOnboarded()

        if (!webViewManager.isMultiProfileSupported) {
            Toast.makeText(
                this,
                "WebView perangkat tidak mendukung Multi-Profile terisolasi.",
                Toast.LENGTH_LONG
            ).show()
        }

        setContent {
            MuseVaultTheme {
                val activeAccount = accounts.firstOrNull { it.id == activeAccountId }

                // v1.9.77: warna bar sistem ikut tema — CanvasBg
                // berubah tiap ganti tema, jadi terapkan ulang.
                LaunchedEffect(MuseColors.CanvasBg) {
                    configureSystemBars(isHome = activeAccountId == null)
                }

                LaunchedEffect(activeAccountId, selectedHomeTab) {
                    configureSystemBars(isHome = activeAccountId == null)
                    if (activeAccountId == null) {
                        // v1.9.181: terapkan reload pesan yang ditunda
                        // selama WebView akun terbuka.
                        if (pendingReloadGroupMessages) {
                            pendingReloadGroupMessages = false
                            scheduleReloadGroupMessages()
                        }
                        val isTelemetryTab = selectedHomeTab != HomeTab.ACCOUNTS
                        refreshTelemetry(probeNetwork = telemetry.museOnline == null, checkCookies = true)
                        if (isTelemetryTab) {
                            while (activeAccountId == null && selectedHomeTab != HomeTab.ACCOUNTS) {
                                delay(5000L)
                                refreshTelemetry(probeNetwork = false, checkCookies = false)
                            }
                        }
                    }
                }

                if (activeAccount == null) {
                    AccountSwitcherScreen(
                        accounts = accounts,
                        groups = groups,
                        groupMessages = groupMessages,
                        selectedHomeTab = selectedHomeTab,
                        selectedFilter = selectedFilter,
                        telemetry = telemetry,
                        dailyActivity = dailyActivity,
                        warmAccountIds = warmAccountIds,
                        cookieAccountIds = cookieAccountIds,
                        onHomeTabSelected = { selectedHomeTab = it },
                        onFilterSelected = { selectedFilter = it },
                        onRefreshTelemetry = { refreshTelemetry(probeNetwork = true, checkCookies = true) },
                        onOpenAccount = { target -> openAccount(target) },
                        onOpenPrivateChat = { target -> openPrivateChat(target) },
                        onOpenPrivateGroup = { target ->
                            GroupChatNavigation.pendingOpenGroupId = target.id
                            selectedHomeTab = HomeTab.GROUPS
                        },
                        onOpenPrivateSender = { senderName, account ->
                            openPrivateSender(senderName, account)
                        },
                        onChangeAccountPhoto = { target, uriString ->
                            setAccountPhoto(target, uriString)
                        },
                        onChangeSenderPhoto = { senderName, uriString ->
                            setSenderPhoto(senderName, uriString)
                        },
                        onAddAccountClick = { showAddSheet = true },
                        onRenameAccount = { target, newLabel -> renameAccount(target, newLabel) },
                        onSetAccountTitle = { target, title -> setAccountTitle(target, title) },
                        onResetSession = { target -> resetAccountSession(target) },
                        onDeleteAccount = { target -> deleteAccount(target) },
                        onDeleteAccounts = { targets -> targets.forEach { deleteAccount(it) } },
                        onBroadcastPrivate = { keys, text -> broadcastPrivate(keys, text) },
                        onOpenGroup = { target ->
                            GroupChatNavigation.pendingOpenGroupId = target.id
                            selectedHomeTab = HomeTab.GROUPS
                        },
                        onReorderAccounts = { ordered -> reorderAccounts(ordered) },
                        onCloseWarmTab = { target -> closeWarmTab(target) },
                        onCloseAllWarmTabs = { closeAllWarmTabs() },
                        onCreateGroup = { name, memberIds -> createGroup(name, memberIds) },
                        onCreateBertigaGroup = { createBertigaGroup() },
                        onDeleteGroup = { target -> deleteGroup(target) },
                        onToggleGroupPin = { target -> toggleGroupPin(target) },
                        onUpdateGroup = { target, name, memberIds ->
                            updateGroup(target, name, memberIds)
                        },
                        onSendGroupMessage = { target, text, attachment, replyTo ->
                            sendGroupMessage(target, text, attachment, replyTo)
                        },
                        onEditGroupMessage = { target, message, text ->
                            editGroupMessage(target, message, text)
                        },
                        pendingGroupAttachments = pendingGroupAttachments,
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onPickVideo = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onPickFile = { filePickerLauncher.launch("*/*") },
                        onPickAudio = { audioPickerLauncher.launch("audio/*") },
                        onTakePhoto = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onRemovePendingAttachment = { att -> pendingGroupAttachments = pendingGroupAttachments - att },
                        onOpenAttachment = { uriString -> openAttachment(uriString) },
                        relayRunningGroupId = relayRunningGroupId,
                        relayStatusText = relayStatusText,
                        relayStageAccountId = relayStageAccountId,
                        onToggleGroupRelay = { target, enabled, rounds ->
                            setGroupRelay(target, enabled, rounds)
                        },
                        onSetQaMode = { target, enabled ->
                            setGroupQaMode(target, enabled)
                        },
                        onStopRelay = { stopRelay() },
                        autoRunningGroupId = autoRunningGroupId,
                        onSetAutoSettings = { target, maxTurns, delaySec ->
                            setAutoSettings(target, maxTurns, delaySec)
                        },
                        onSetTransportMode = { target, mode ->
                            setTransportMode(target, mode)
                        },
                        onStartAutoMode = { target -> startAutoMode(target) },
                        onStopAutoMode = { stopAutoMode() },
                        onWakeAllMembers = { target -> wakeAllMembers(target) },
                        onDownloadGroupTranscript = { target -> downloadGroupTranscript(target) },
                        onShareGroupTranscript = { target ->
                            shareText("Log percakapan grup ${target.name}", buildTranscript(target))
                        },
                        onDownloadTechLog = { downloadTechLog() },
                        onShareTechLog = {
                            shareText("Log lag WebView", WebViewLagLog.fullText())
                        }
                    )

                    if (showAddSheet) {
                        AddAccountSheet(
                            suggestedLabel = accountRepository.nextSuggestedLabel(accounts),
                            groups = groups,
                            accounts = accounts,
                            onDismiss = { showAddSheet = false },
                            onCreateAndOpen = { label, accentId ->
                                showAddSheet = false
                                createAndOpenAccount(label, accentId)
                            },
                            onCreateGroup = { name ->
                                showAddSheet = false
                                createGroup(name, accounts.map { it.id })
                                selectedHomeTab = HomeTab.GROUPS
                                GroupChatNavigation.pendingOpenGroupId = groups.lastOrNull()?.id
                            },
                            onOpenGroup = { group ->
                                showAddSheet = false
                                selectedHomeTab = HomeTab.GROUPS
                                GroupChatNavigation.pendingOpenGroupId = group.id
                            },
                            onToggleGroupPin = { group -> toggleGroupPin(group) },
                            onUpdateGroup = { group, name, memberIds ->
                                updateGroup(group, name, memberIds)
                            }
                        )
                    }
                } else {
                    WebViewWorkspaceScreen(
                        activeAccount = activeAccount,
                        allAccounts = accounts,
                        renderEpoch = webViewRenderEpoch,
                        webViewFactory = { context, account, onProgressChanged ->
                            registerAccountEventCallbacks(account)
                            webViewManager.getOrCreateWebView(
                                context = context,
                                account = account,
                                onProgressChanged = onProgressChanged,
                                onUsageCaptured = { captured, isManual ->
                                    handleUsageCaptured(account.id, captured, showToast = isManual)
                                },
                                onUsageSyncFailed = {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Pastikan akun sudah login di muse.ai untuk sync kuota.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onRendererGone = {
                                    warmAccountIds = webViewManager.warmAccountIds
                                    if (activeAccountId == account.id) {
                                        webViewRenderEpoch++
                                    }
                                },
                                onShowFileChooser = ::launchFileChooser
                            ).also {
                                warmAccountIds = webViewManager.warmAccountIds
                            }
                        },
                        onBackToAccounts = { returnToHome() },
                        onSwitchAccount = { nextAccount -> openAccount(nextAccount) },
                        onSyncUsage = { webView ->
                            webViewManager.scanUsageNow(webView)
                        },
                        onWebAction = { testId ->
                            webViewManager.triggerWebAction(activeAccount.id, testId)
                        },
                        onSetTitle = { title -> setAccountTitle(activeAccount, title) }
                    )
                }

                // Panggung rotasi permanen (v1.7.0) — hidup selama Activity,
                // di luar pergantian tab/layar, supaya giliran tidak mati
                // saat layar grup ditinggal.
                RelayStageHost(
                    stageAccountId = relayStageAccountId,
                    accounts = accounts
                )

                // v1.9.82: layar daftar perizinan saat fresh install.
                key(permissionRefreshTick) {
                    if (showPermissionsOnboarding) {
                        PermissionsOnboardingDialog(
                            notificationGranted = isNotificationGranted(),
                            onRequestNotifications = { requestNotificationPermissionIfNeeded() },
                            batteryExempt = BatteryOpt.isExempt(this@MainActivity),
                            onRequestBattery = { BatteryOpt.requestExemption(this@MainActivity) },
                            cameraGranted = isCameraGranted(),
                            onRequestCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                            mediaGranted = isMediaGranted(),
                            onRequestMedia = { mediaPermissionLauncher.launch(mediaPermissions()) },
                            onContinue = {
                                markPermissionsOnboarded()
                                showPermissionsOnboarding = false
                            }
                        )
                    }
                }
            }
        }

        // v1.6.7: panaskan sesi anggota grup di latar supaya rotasi tidak
        // mulai dari nol tiap giliran (lihat warmGroupSessions).
        warmGroupSessions()
    }

    override fun onResume() {
        super.onResume()
        GroupChatNavigation.appInForeground = true
        BridgePollingService.startIfNeeded(this)
        // v1.9.82: segarkan status izin (mis. kembali dari layar sistem baterai).
        permissionRefreshTick++
        val currentId = activeAccountId
        if (currentId != null) {
            if (sessionStartElapsedMs == 0L) {
                sessionStartElapsedMs = SystemClock.elapsedRealtime()
            }
            webViewManager.resumeActiveWebView(currentId)
        } else {
            refreshTelemetry(probeNetwork = false, checkCookies = true)
        }
    }

    override fun onPause() {
        GroupChatNavigation.appInForeground = false
        flushActiveSessionDuration()
        webViewManager.flushAllCookies()
        // v1.9.45: saat rotasi/otomatis berjalan, JANGAN pause WebView sama
        // sekali — Yagi: lari tidak jalan di latar belakang. v1.7.0 hanya
        // mengecualikan giliran yang sedang jalan, tapi WebView anggota
        // berikutnya ikut ter-pause; begitu gilirannya tiba halamannya beku
        // dan balasan tidak mengalir. Saat tidak ada lari, pause seperti
        // biasa (hemat baterai).
        if (relayRunningGroupId == null && autoRunningGroupId == null) {
            webViewManager.pauseAllWebViews()
        }
        super.onPause()
    }

    // v1.9.174: tekanan memori (banyak WebView hangat) — pause WebView
    // saat tidak ada lari, supaya sistem tidak membunuh proses (app
    // terasa restart sendiri).
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW &&
            relayRunningGroupId == null && autoRunningGroupId == null
        ) {
            webViewManager.pauseAllWebViews()
        }
    }

    private fun refreshTelemetry(probeNetwork: Boolean, checkCookies: Boolean = true) {
        lifecycleScope.launch {
            warmAccountIds = webViewManager.warmAccountIds
            val detectedCookies = if (checkCookies) {
                webViewManager.accountsWithCookies(accounts.map { it.id }).also {
                    cookieAccountIds = it
                }
            } else {
                cookieAccountIds
            }
            if (checkCookies) {
                dailyActivity = accountRepository.loadRecentDailyActivity()
            }

            val snapshot = withContext(Dispatchers.IO) {
                telemetryCollector.collectLocalSnapshot(
                    multiProfileSupported = webViewManager.isMultiProfileSupported,
                    warmWebViewCount = webViewManager.warmCount,
                    cookieProfileCount = detectedCookies.size,
                    previous = telemetry
                )
            }
            telemetry = if (probeNetwork) snapshot.copy(isProbing = true) else snapshot

            if (probeNetwork) {
                telemetry = telemetryCollector.probeMuseEndpoint(telemetry)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun enableHighRefreshRate() {
        runCatching {
            val currentDisplay: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display ?: windowManager.defaultDisplay
            } else {
                windowManager.defaultDisplay
            } ?: return

            val currentMode = currentDisplay.mode ?: return
            val bestMode = currentDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return

            if (bestMode.modeId != currentMode.modeId) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = bestMode.modeId
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun configureSystemBars(isHome: Boolean) {
        if (isHome) {
            // v1.9.81: bar sistem transparan + edge-to-edge — background
            // (canvas + motif) mengalir sampai tepi layar, jadi bar atas/
            // bawah tidak lagi keliatan seperti strip terpotong. Semua
            // tab home sudah pakai statusBarsPadding/navigationBarsPadding,
            // jadi konten tetap di bawah bar sistem.
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = true
            }
        } else {
            // v1.9.141: layar akun juga edge-to-edge seperti home.
            // Sebelumnya decorFitsSystemWindows=true di sini sementara
            // WebViewWorkspaceScreen ikut memakai statusBarsPadding +
            // padding atas 56dp, jadi inset atas bertumpuk dan header
            // muse.ai terdorong turun dengan celah hitam besar di
            // atasnya. Sekarang inset ditangani sekali di Compose.
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val obsidian = 0xFF060A07.toInt()
            window.statusBarColor = obsidian
            window.navigationBarColor = obsidian
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    /** v1.9.173: chat pribadi memakai tampilan chat grup, TIDAK membuka
     *  WebView. Satu ruang per akun (anggota tunggal), riwayat tersimpan
     *  lokal seperti pesan grup; kirim lewat relay satu anggota. */
    private fun ensurePrivateChatGroup(account: MuseAccount): LocalGroup {
        val privateId = "private_${account.id}"
        val existing = groups.firstOrNull { it.id == privateId }
        if (existing == null) {
            val group = LocalGroup(
                id = privateId,
                name = account.label,
                memberIds = listOf(account.id),
                createdAtEpochMs = System.currentTimeMillis(),
                relayEnabled = true,
                relayRounds = 1,
                qaMode = true,
                transportMode = "webview",
                privateAccountId = account.id
            )
            groups = groups + group
            groupRepository.saveGroups(groups)
        } else if (existing.name != account.label || existing.privateAccountId != account.id) {
            groups = groups.map {
                if (it.id == privateId) it.copy(
                    name = account.label,
                    memberIds = listOf(account.id),
                    relayEnabled = true,
                    qaMode = true,
                    privateAccountId = account.id
                ) else it
            }
            groupRepository.saveGroups(groups)
        }
        return groups.first { it.id == privateId }
    }

    private fun openPrivateChat(account: MuseAccount) {
        val group = ensurePrivateChatGroup(account)
        GroupChatNavigation.pendingOpenGroupId = group.id
        selectedHomeTab = HomeTab.GROUPS
    }

    /** v1.9.179: pesan masal ke chat pribadi terpilih — jalur kirim
     *  yang sama seperti chat satu-satu (Bridge [pribadi:Nama] untuk
     *  anggota Bridge, relay pribadi untuk akun lokal). Akun lokal
     *  berurutan lewat antrean pribadi supaya tidak hilang kena guard
     *  relay; antrean dilanjutkan ke grup berikutnya saat lari selesai. */
    private fun broadcastPrivate(keys: List<String>, text: String) {
        val clean = text.trim()
        if (clean.isBlank() || keys.isEmpty()) return
        keys.forEach { key ->
            val group = when {
                key.startsWith("acc:") -> accounts
                    .firstOrNull { it.id == key.removePrefix("acc:") }
                    ?.let { ensurePrivateChatGroup(it) }
                key.startsWith("grp:") -> groups
                    .firstOrNull { it.id == key.removePrefix("grp:") }
                else -> null
            }
            if (group != null) sendGroupMessage(group, clean)
        }
        RelayLog.add("ROTASI", "pesan masal dikirim ke ${keys.size} chat pribadi")
    }

    /** v1.9.173: tombol Message di popup profil — buka chat pribadi
     *  pengirim (akun lokal bila ada, selain itu ruang Bridge). */
    private fun openPrivateSender(senderName: String, account: MuseAccount?) {
        if (account != null) {
            openPrivateChat(account)
            return
        }
        val group = PrivateBridge.ensurePrivateGroup(this, senderName)
        val loadedGroups = groupRepository.loadGroups()
        if (loadedGroups != groups) {
            val localOnlyGroups = groups.filter { local ->
                loadedGroups.none { it.id == local.id }
            }
            groups = loadedGroups + localOnlyGroups
        }
        GroupChatNavigation.pendingOpenGroupId = group.id
        selectedHomeTab = HomeTab.GROUPS
    }

    /** v1.9.173: ganti foto profil akun gaya Telegram — salin foto
     *  pilihan ke penyimpanan app supaya tetap ada. */
    private fun setAccountPhoto(account: MuseAccount, uriString: String) {
        val savedUri = runCatching {
            val dir = java.io.File(filesDir, "avatars").apply { mkdirs() }
            val out = java.io.File(dir, "${account.id}_${System.currentTimeMillis()}.img")
            contentResolver.openInputStream(android.net.Uri.parse(uriString))?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } ?: return
            android.net.Uri.fromFile(out).toString()
        }.getOrNull() ?: return
        accounts = accounts.map {
            if (it.id == account.id) it.copy(avatarUri = savedUri) else it
        }
        accountRepository.saveAccounts(accounts)
    }

    /** v1.9.173: Bos mengganti foto profil anggota Bridge dari app. */
    private fun setSenderPhoto(senderName: String, uriString: String) {
        val savedUri = runCatching {
            val dir = java.io.File(filesDir, "avatars").apply { mkdirs() }
            val out = java.io.File(
                dir,
                "bridge_${PrivateBridge.normalize(senderName)}_${System.currentTimeMillis()}.img"
            )
            contentResolver.openInputStream(android.net.Uri.parse(uriString))?.use { input ->
                out.outputStream().use { input.copyTo(it) }
            } ?: return
            android.net.Uri.fromFile(out).toString()
        }.getOrNull() ?: return
        ProfilePhotoStore.set(this, senderName, savedUri)
        // Paksa recompose daftar/bubble supaya foto baru tampil.
        groupMessages = groupMessages.toList()
    }

    private fun createGroup(name: String, memberIds: List<String>) {
        val group = LocalGroup(
            id = groupRepository.newGroupId(),
            name = name.trim(),
            memberIds = memberIds,
            createdAtEpochMs = System.currentTimeMillis()
        )
        groups = groups + group
        groupRepository.saveGroups(groups)
        // v1.9.36: gelembung info "Grup dibuat • Anggota: ..." +
        // penjelasan rotasi dihapus (Yagi: "Ini APUS") — tidak lagi
        // dibuat saat grup baru dibuat.
    }

    /** v1.9.197: tombol Bertiga di daftar Grup — buat/buka grup SKY
     *  khusus Bos + NFD + Blackxda (room "bertiga"). */
    private fun createBertigaGroup() {
        val existing = groups.firstOrNull {
            it.privateAccountId == null && it.name.equals("Bertiga", ignoreCase = true)
        }
        val group = if (existing != null) {
            if (existing.transportMode != "realtime") {
                val updated = existing.copy(transportMode = "realtime")
                groups = groups.map { if (it.id == existing.id) updated else it }
                groupRepository.saveGroups(groups)
                updated
            } else existing
        } else {
            val wanted = setOf("nfd", "nofoundaction", "blackxda")
            val memberIds = accounts.filter { account ->
                listOf(account.label, account.detectedName.orEmpty()).any {
                    it.trim().lowercase() in wanted
                }
            }.map { it.id }
            LocalGroup(
                id = groupRepository.newGroupId(),
                name = "Bertiga",
                memberIds = memberIds,
                createdAtEpochMs = System.currentTimeMillis(),
                transportMode = "realtime"
            ).also {
                groups = groups + it
                groupRepository.saveGroups(groups)
            }
        }
        GroupChatNavigation.pendingOpenGroupId = group.id
        selectedHomeTab = HomeTab.GROUPS
        BridgePollingService.startIfNeeded(this)
    }

    private fun toggleGroupPin(group: LocalGroup) {
        groups = groups.map {
            if (it.id == group.id) it.copy(pinned = !it.pinned) else it
        }
        groupRepository.saveGroups(groups)
    }

    private fun updateGroup(group: LocalGroup, name: String, memberIds: List<String>) {
        val trimmed = name.trim()
        if (trimmed.isBlank() || memberIds.isEmpty()) return
        groups = groups.map {
            if (it.id == group.id) it.copy(name = trimmed, memberIds = memberIds) else it
        }
        groupRepository.saveGroups(groups)
        // v1.9.36: gelembung info "Grup diubah • Nama: ... • Anggota: ..."
        // dihapus (Yagi: "Ini APUS") — tidak lagi dibuat saat grup diedit.
    }

    private fun deleteGroup(group: LocalGroup) {
        if (autoRunningGroupId == group.id || relayRunningGroupId == group.id) {
            AutoRelayService.requestStop(this)
            autoRunningGroupId = null
            relayRunningGroupId = null
        }
        groups = groups.filterNot { it.id == group.id }
        groupRepository.saveGroups(groups)
        groupMessages = groupMessages.filterNot { it.groupId == group.id }
        groupRepository.saveMessages(groupMessages)
        BridgePollingService.startIfNeeded(this)
    }

    private fun sendGroupMessage(
        group: LocalGroup,
        text: String,
        attachments: List<GroupAttachment> = emptyList(),
        replyTo: LocalGroupMessage? = null
    ) {
        val clean = text.trim()
        if (clean.isBlank() && attachments.isEmpty()) return
        appendGroupMessage(
            group, "Kamu", clean, attachments = attachments,
            replyToLabel = replyTo?.senderLabel, replyToText = replyTo?.let { BridgeQuote.displayText(it.text) }
        )
        pendingGroupAttachments = emptyList()
        // v1.9.173: ruang pribadi anggota Bridge (tanpa akun lokal) —
        // balasan Bos dikirim lewat Bridge dengan marker pribadi.
        if (group.privateAccountId?.startsWith("bridge:") == true) {
            sendBridgeMessage(group, PrivateBridge.encode(group.name, clean), attachments)
            return
        }
        if (group.transportMode == "bridge") {
            val bridgeText = replyTo?.let {
                BridgeQuote.encode(it.senderLabel, BridgeQuote.displayText(it.text), clean)
            } ?: clean
            sendBridgeMessage(group, bridgeText, attachments)
            return
        }
        // v1.9.182: backend realtime punya Bos — marker quote sama,
        // kirim POST /rest/v1/messages, terima via WebSocket service.
        if (group.transportMode == "realtime") {
            val realtimeText = replyTo?.let {
                BridgeQuote.encode(it.senderLabel, BridgeQuote.displayText(it.text), clean)
            } ?: clean
            sendRealtimeMessage(group, realtimeText, attachments)
            return
        }
        if (group.relayEnabled || group.privateAccountId != null) {
            val quotePrefix = replyTo?.let {
                "[membalas ${it.senderLabel}: ${BridgeQuote.displayText(it.text).take(200)}] "
            } ?: ""
            val triggerText = if (attachments.isNotEmpty()) {
                (if (clean.isEmpty()) "" else "$clean\n") +
                    attachments.joinToString("\n") { "[lampiran: ${it.name}]" }
            } else clean
            clearStaleRelayState()
            if (relayRunningGroupId == null && autoRunningGroupId == null) {
                startRelay(group, quotePrefix + triggerText, attachments.map { it.uri })
            } else if (group.privateAccountId != null) {
                // v1.9.174: jangan buang — antre, dikirim setelah balasan
                // yang sedang berjalan selesai.
                pendingPrivateTriggers.getOrPut(group.id) { mutableListOf() }
                    .add(quotePrefix + triggerText)
                RelayLog.add("ROTASI", "chat pribadi \"${group.name}\": pesan diantre (balasan sebelumnya masih jalan)")
            } else {
                startRelay(group, quotePrefix + triggerText, attachments.map { it.uri })
            }
        }
    }

    private fun editGroupMessage(group: LocalGroup, message: LocalGroupMessage, text: String) {
        if (message.senderId != "user") return
        val clean = text.trim()
        if (clean.isBlank() && message.attachmentUri == null) return
        groupMessages = groupMessages.map {
            if (it.id == message.id && it.groupId == group.id) it.copy(text = clean) else it
        }
        groupRepository.saveMessages(groupMessages)
        saveTranscriptFile(group)
    }

    private fun setTransportMode(group: LocalGroup, mode: String) {
        val cleanMode = when (mode) {
            "bridge" -> "bridge"
            "realtime" -> "realtime"
            else -> "webview"
        }
        val updated = groups.map { item ->
            if (item.id == group.id) item.copy(transportMode = cleanMode) else item
        }
        groups = updated
        groupRepository.saveGroups(updated)
        RelayLog.add("BRIDGE", "mode grup \"${group.name}\" = $cleanMode")
        BridgePollingService.startIfNeeded(this)
        if (cleanMode == "bridge") {
            val fresh = updated.firstOrNull { it.id == group.id } ?: return
            lifecycleScope.launch { syncBridgeGroup(fresh, null, reportError = true) }
        }
    }

    private fun sendBridgeMessage(
        group: LocalGroup,
        text: String,
        attachments: List<GroupAttachment> = emptyList()
    ) {
        lifecycleScope.launch {
            syncBridgeGroup(group, text, reportError = true, attachments = attachments)
        }
    }

    /**
     * v1.9.182: kirim ke backend realtime. Lampiran tetap diunggah ke
     * bucket bridge-files yang sama, URL-nya disimpan di kolom
     * attachment jsonb (bukan marker teks). Pesan sendiri sudah tampil
     * lokal; barisnya yang kembali lewat WebSocket dilewati service
     * karena sender = nama anggota Bos.
     */
    private fun sendRealtimeMessage(
        group: LocalGroup,
        text: String,
        attachments: List<GroupAttachment> = emptyList()
    ) {
        val settings = BridgeSettingsStore.load(this)
        if (!settings.isConfigured) {
            appendGroupMessage(
                group, "Sistem",
                "SKY belum diatur. Isi Supabase URL, kunci anon, nama anggota, dan token di Pengaturan global."
            )
            return
        }
        lifecycleScope.launch {
            runCatching {
                val markerRegex = Regex(
                    """\[lampiran-storage: ([^|\]]+)\|([^|\]]+)\|(\d+)\|(https?://[^\]]+)\]"""
                )
                val uploaded = attachments.map { attachment ->
                    val marker = MuseTalkBridgeClient.uploadAttachment(
                        this@MainActivity, settings, attachment
                    )
                    val match = markerRegex.find(marker)
                        ?: error("Upload lampiran gagal dibaca")
                    JSONObject()
                        .put("name", match.groupValues[1])
                        .put("mime", match.groupValues[2])
                        .put("size", match.groupValues[3].toLongOrNull() ?: 0L)
                        .put("url", match.groupValues[4])
                }
                val attachmentJson = if (uploaded.isEmpty()) {
                    null
                } else {
                    JSONObject().put(
                        "attachments",
                        JSONArray().apply { uploaded.forEach { put(it) } }
                    )
                }
                MuseRealtimeClient.post(
                    settings, text, attachmentJson,
                    MuseRealtimeClient.roomForGroup(group.name)
                )
            }.onSuccess {
                RelayLog.add("REALTIME", "pesan terkirim ke backend realtime")
                BridgePollingService.startIfNeeded(this@MainActivity)
            }.onFailure { error ->
                RelayLog.add(
                    "REALTIME",
                    "gagal: ${error.message ?: error.javaClass.simpleName}"
                )
                appendGroupMessage(
                    group, "Sistem",
                    "SKY gagal: ${error.message ?: "tidak diketahui"}"
                )
            }
        }
    }

    private suspend fun syncBridgeGroup(
        group: LocalGroup,
        outgoingText: String?,
        reportError: Boolean,
        attachments: List<GroupAttachment> = emptyList()
    ) {
        val settings = BridgeSettingsStore.load(this)
        if (!settings.isConfigured) {
            if (reportError) {
                appendGroupMessage(
                    group, "Sistem",
                    "Bridge belum diatur. Isi Supabase URL, kunci anon, nama anggota, dan token di Pengaturan global."
                )
            }
            return
        }
        BridgeSyncLock.mutex.withLock {
            val cursorBefore = BridgeSettingsStore.cursor(this, group.id)
            runCatching {
                // v1.9.178: unggah semua lampiran, marker semuanya dalam
                // satu pesan Bridge (album).
                val markers = attachments.map {
                    MuseTalkBridgeClient.uploadAttachment(this, settings, it)
                }
                val combinedText = (listOfNotNull(
                    outgoingText?.takeIf { it.isNotBlank() }
                ) + markers).joinToString("\n").takeIf { it.isNotBlank() }
                MuseTalkBridgeClient.sync(
                    settings = settings,
                    cursor = cursorBefore,
                    outgoingText = combinedText
                )
            }.onSuccess { result ->
                // v1.9.127: marker fitur tim diimpor ke data lokal,
                // tidak ditampilkan sebagai chat. v1.9.139: impor di
                // IO, bukan main thread.
                val nonTeamMessages = withContext(Dispatchers.IO) {
                    result.messages.filter { message ->
                        !(TeamStore.isTeamMarker(message.text) &&
                            runCatching { TeamStore.importMarker(this@MainActivity, message.text) }.getOrDefault(true))
                    }
                }
                // v1.9.173: marker [pribadi:bos] ke ruang Chat pribadi
                // pengirim; ruang pribadi tidak mengimpor obrolan ruangan.
                val privateIncoming = nonTeamMessages.mapNotNull { message ->
                    PrivateBridge.toLocalMessage(
                        this@MainActivity, message, settings.memberName
                    )
                }
                if (privateIncoming.isNotEmpty()) {
                    val loadedGroups = groupRepository.loadGroups()
                    if (loadedGroups != groups) {
                        val localOnlyGroups = groups.filter { local ->
                            loadedGroups.none { it.id == local.id }
                        }
                        groups = loadedGroups + localOnlyGroups
                    }
                    privateIncoming
                        .groupBy { it.first }
                        .forEach { (privateGroup, pairs) ->
                            val freshPrivate = pairs.map { it.second }.filter { local ->
                                groupMessages.none { it.id == local.id }
                            }
                            if (freshPrivate.isNotEmpty()) {
                                appendBridgeMessages(privateGroup, freshPrivate)
                                if (cursorBefore != 0L &&
                                    !(GroupChatNavigation.appInForeground &&
                                        GroupChatNavigation.openGroupId == privateGroup.id)
                                ) {
                                    MuseNotificationHelper.showBridgeMessages(
                                        context = applicationContext,
                                        groupId = privateGroup.id,
                                        groupName = privateGroup.name,
                                        messages = freshPrivate.map {
                                            it.senderLabel to it.text
                                        }
                                    )
                                }
                            }
                        }
                }
                withContext(Dispatchers.IO) {
                    result.profileMarkers.forEach { message ->
                        ProfilePhotoStore.applyMarker(
                            this@MainActivity, message.from, message.text,
                            message.id
                        )
                    }
                }
                // v1.9.174: segarkan avatar di memori setelah marker foto.
                val reloadedAccounts = withContext(Dispatchers.IO) { accountRepository.loadAccounts() }
                if (reloadedAccounts.map { it.id to it.avatarUri } != accounts.map { it.id to it.avatarUri }) {
                    accounts = accounts.map { current ->
                        reloadedAccounts.firstOrNull { it.id == current.id }
                            ?.let { current.copy(avatarUri = it.avatarUri) } ?: current
                    }
                }
                val visibleMessages = if (group.privateAccountId != null) {
                    emptyList()
                } else {
                    nonTeamMessages.filter {
                        PrivateBridge.parseToBos(it.text) == null &&
                            ProfilePhotoStore.parseMarkerUrl(it.text) == null
                    }
                }
                // v1.9.138: satu batch = satu update state + satu simpan,
                // bukan per pesan (serialize semua pesan + transkrip tiap balasan).
                val localBridgeMessages = visibleMessages.map { message ->
                    val quote = BridgeQuote.parse(message.text)
                    LocalGroupMessage(
                        id = groupRepository.newMessageId(),
                        groupId = group.id,
                        senderLabel = message.from,
                        text = quote?.text ?: message.text,
                        epochMs = System.currentTimeMillis(),
                        senderId = "bridge:${message.from}",
                        attachmentUri = message.attachmentUri,
                        attachmentName = message.attachmentName,
                        attachmentMime = message.attachmentMime,
                        attachmentSize = message.attachmentSize,
                        attachments = message.attachments,
                        replyToLabel = quote?.label,
                        replyToText = quote?.quotedText
                    )
                }
                appendBridgeMessages(group, localBridgeMessages)
                if (cursorBefore != 0L) {
                    localBridgeMessages.filter {
                        MuseNotificationHelper.mentionsBos(it.text)
                    }.forEach { local ->
                        MuseNotificationHelper.showMention(
                            context = applicationContext,
                            groupId = group.id,
                            groupName = group.name,
                            sender = local.senderLabel,
                            text = local.text,
                            localMessageId = local.id
                        )
                    }
                }
                if (
                    cursorBefore != 0L && visibleMessages.isNotEmpty() &&
                    !(GroupChatNavigation.appInForeground &&
                        GroupChatNavigation.openGroupId == group.id)
                ) {
                    MuseNotificationHelper.showBridgeMessages(
                        context = applicationContext,
                        groupId = group.id,
                        groupName = group.name,
                        messages = visibleMessages.map { it.from to it.text }
                    )
                }
                BridgeSettingsStore.saveCursor(this, group.id, result.cursor)
                if (!outgoingText.isNullOrBlank()) {
                    RelayLog.add("BRIDGE", "pesan terkirim ke ruang Muse Talk Bridge")
                }
            }.onFailure { error ->
                RelayLog.add("BRIDGE", "gagal: ${error.message ?: error.javaClass.simpleName}")
                if (reportError) {
                    appendGroupMessage(
                        group, "Sistem",
                        "Bridge gagal: ${error.message ?: "tidak diketahui"}"
                    )
                }
            }
        }
    }

    private fun appendGroupMessage(
        group: LocalGroup,
        senderLabel: String,
        text: String,
        senderId: String = when (senderLabel) {
            "Kamu" -> "user"
            "Sistem" -> "system"
            else -> "user"
        },
        attachments: List<GroupAttachment> = emptyList(),
        replyToLabel: String? = null,
        replyToText: String? = null
    ) {
        // v1.9.82: saat ada lari service, service juga menulis pesan —
        // muat ulang dulu supaya pesan service tidak tertimpa simpanan lokal
        // yang kedaluwarsa.
        if (relayRunningGroupId != null || autoRunningGroupId != null) {
            groupMessages = groupRepository.loadMessages()
        }
        if (text.isBlank() && attachments.isEmpty()) return
        val message = LocalGroupMessage(
            id = groupRepository.newMessageId(),
            groupId = group.id,
            senderLabel = senderLabel,
            text = text,
            epochMs = System.currentTimeMillis(),
            senderId = senderId,
            attachmentUri = attachments.firstOrNull()?.uri?.toString(),
            attachmentName = attachments.firstOrNull()?.name,
            attachmentMime = attachments.firstOrNull()?.mime,
            attachmentSize = attachments.firstOrNull()?.size ?: 0L,
            attachments = attachments.map {
                MessageAttachment(it.uri.toString(), it.name, it.mime, it.size)
            },
            replyToLabel = replyToLabel,
            replyToText = replyToText
        )
        groupMessages = groupMessages + message
        if (text.contains("skill-count", ignoreCase = true)) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { TeamStore.importEmbeddedSkillCounts(this@MainActivity, text) }
            }
        }
        schedulePersistMessages(group)
    }

    private fun appendBridgeMessages(group: LocalGroup, incoming: List<LocalGroupMessage>) {
        if (incoming.isEmpty()) return
        if (relayRunningGroupId != null || autoRunningGroupId != null) {
            val loaded = groupRepository.loadMessages()
            val loadedIds = loaded.mapTo(HashSet()) { it.id }
            groupMessages = loaded + groupMessages.filter { it.id !in loadedIds }
        }
        groupMessages = groupMessages + incoming
        val skillTexts = incoming.map { it.text }
            .filter { it.contains("skill-count", ignoreCase = true) }
        if (skillTexts.isNotEmpty()) {
            lifecycleScope.launch(Dispatchers.IO) {
                skillTexts.forEach { text ->
                    runCatching { TeamStore.importEmbeddedSkillCounts(this@MainActivity, text) }
                }
            }
        }
        schedulePersistMessages(group)
    }

    // v1.9.138: simpan pesan + transkrip didebounce 600ms di IO.
    // Sebelumnya tiap balasan masuk men-serialize SEMUA pesan dan
    // menulis ulang transkrip penuh di main thread -> lag.
    private var persistMessagesJob: Job? = null
    private fun schedulePersistMessages(group: LocalGroup) {
        persistMessagesJob?.cancel()
        persistMessagesJob = lifecycleScope.launch {
            delay(600L)
            val snapshot = groupMessages
            val accountsSnapshot = accounts
            withContext(Dispatchers.IO) {
                groupRepository.saveMessages(snapshot)
                GroupTranscript.saveTranscriptFile(
                    this@MainActivity, group, snapshot, accountsSnapshot
                )
            }
        }
    }

    // ------------------------------------------------------------------
    // log.txt: transkrip percakapan grup yang selalu terbarui otomatis.
    // ------------------------------------------------------------------

    private fun buildTranscript(group: LocalGroup): String {
        return GroupTranscript.buildTranscript(group, groupMessages, accounts)
    }

    private fun saveTranscriptFile(group: LocalGroup) {
        GroupTranscript.saveTranscriptFile(this, group, groupMessages, accounts)
    }

    private fun transcriptFileName(group: LocalGroup): String {
        val safe = group.name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "grup" }
        return "log-$safe.txt"
    }

    private fun saveTextToDownloads(fileName: String, text: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, values
                ) ?: error("URI unduhan null")
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray())
                } ?: error("stream unduhan null")
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS
                )
                File(dir, fileName).writeText(text)
            }
            true
        }.getOrDefault(false)
    }

    private fun shareText(subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, subject))
    }

    private fun downloadGroupTranscript(group: LocalGroup) {
        val fileName = transcriptFileName(group)
        val ok = saveTextToDownloads(fileName, buildTranscript(group))
        Toast.makeText(
            this,
            if (ok) "Log tersimpan: Unduhan/$fileName" else "Gagal menyimpan log",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun downloadTechLog() {
        val fileName = "log-teknis-rotasi.txt"
        val text = RelayLog.fullText().ifBlank { "(log rotasi masih kosong)" }
        val ok = saveTextToDownloads(fileName, text)
        Toast.makeText(
            this,
            if (ok) "Log rotasi tersimpan: Unduhan/$fileName" else "Gagal menyimpan log rotasi",
            Toast.LENGTH_LONG
        ).show()
    }

    // ------------------------------------------------------------------
    // Lampiran grup: pilih, salin ke penyimpanan aplikasi, dan buka.
    // ------------------------------------------------------------------

    private fun queryAttachmentInfo(uri: Uri): Triple<String, String?, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val fallback = uri.lastPathSegment?.substringAfterLast('/') ?: "lampiran"
        return Triple(
            name?.ifBlank { fallback } ?: fallback,
            contentResolver.getType(uri),
            size
        )
    }

    private fun copyAttachmentToStorage(sourceUri: Uri, displayName: String): File? {
        return runCatching {
            val dir = File(filesDir, "group_attachments").apply { mkdirs() }
            val safe = displayName.replace(Regex("[^a-zA-Z0-9._-]+"), "_").take(100)
            val dest = File(dir, UUID.randomUUID().toString().take(8) + "_$safe")
            contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    var copied = 0L
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        if (copied > MAX_ATTACHMENT_BYTES) {
                            dest.delete()
                            return@runCatching null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return@runCatching null
            dest
        }.getOrNull()
    }

    private fun handlePickedAttachment(sourceUri: Uri) =
        handlePickedAttachments(listOf(sourceUri))

    /** v1.9.178: salin semua pilihan ke penyimpanan app, tambahkan ke
     *  daftar pending (maks [MAX_PENDING_ATTACHMENTS] total). Yang gagal
     *  dibaca/terlalu besar dilaporkan, tidak hilang diam-diam. */
    private fun handlePickedAttachments(sourceUris: List<Uri>) {
        if (sourceUris.isEmpty()) return
        val room = MAX_PENDING_ATTACHMENTS - pendingGroupAttachments.size
        if (room <= 0) {
            Toast.makeText(
                this,
                "Maksimal $MAX_PENDING_ATTACHMENTS lampiran sekali kirim.",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val picked = mutableListOf<GroupAttachment>()
        var failed = 0
        sourceUris.take(room).forEach { sourceUri ->
            val (name, mime, _) = queryAttachmentInfo(sourceUri)
            val copied = copyAttachmentToStorage(sourceUri, name)
            if (copied == null) {
                failed++
            } else {
                picked += GroupAttachment(
                    uri = FileProvider.getUriForFile(this, FILE_PROVIDER_AUTHORITY, copied),
                    name = name,
                    mime = mime,
                    size = copied.length()
                )
            }
        }
        addPendingAttachments(picked)
        val skipped = sourceUris.size - minOf(sourceUris.size, room)
        if (failed > 0 || skipped > 0) {
            Toast.makeText(
                this,
                buildString {
                    if (failed > 0) append("$failed lampiran gagal dibaca/terlalu besar (maks 50 MB). ")
                    if (skipped > 0) append("$skipped dilewati, maksimal $MAX_PENDING_ATTACHMENTS lampiran.")
                }.trim(),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun addPendingAttachments(newOnes: List<GroupAttachment>) {
        if (newOnes.isEmpty()) return
        val merged = (pendingGroupAttachments + newOnes)
            .distinctBy { it.uri.toString() }
        if (merged.size > MAX_PENDING_ATTACHMENTS) {
            Toast.makeText(
                this,
                "Maksimal $MAX_PENDING_ATTACHMENTS lampiran sekali kirim.",
                Toast.LENGTH_LONG
            ).show()
        }
        pendingGroupAttachments = merged.take(MAX_PENDING_ATTACHMENTS)
    }

    private fun launchCamera() {
        val dir = File(filesDir, "group_attachments").apply { mkdirs() }
        val file = File(dir, UUID.randomUUID().toString().take(8) + "_foto.jpg")
        pendingCameraFile = file
        val uri = FileProvider.getUriForFile(this, FILE_PROVIDER_AUTHORITY, file)
        takePictureLauncher.launch(uri)
    }

    private fun openAttachment(uriString: String) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, contentResolver.getType(uri) ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { startActivity(intent) }.onFailure {
            Toast.makeText(this, "Tidak ada aplikasi untuk membuka file ini.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun registerAccountEventCallbacks(account: MuseAccount) {
        webViewManager.setAccountEventCallbacks(
            accountId = account.id,
            onIdentityDetected = { name ->
                updateAccountField(account.id) { it.copy(detectedName = name) }
            },
            onSessionStatus = { vmState, vmName, expired ->
                updateAccountField(account.id) {
                    it.copy(
                        vmState = vmState ?: it.vmState,
                        vmName = vmName ?: it.vmName,
                        sessionExpired = expired
                    )
                }
            },
            onIncomingMessage = { preview ->
                val isForegroundAccount = activeAccountId == account.id
                if (isForegroundAccount) {
                    updateAccountField(account.id) { it.copy(lastMessagePreview = preview.trim()) }
                } else {
                    updateAccountField(account.id) { it.copy(unreadCount = it.unreadCount + 1, lastMessagePreview = preview.trim()) }
                    val label = accounts.firstOrNull { it.id == account.id }?.label ?: account.label
                    MuseNotificationHelper.showIncomingMessage(this@MainActivity, account.id, label, preview)
                }
            },
            onApprovalsUpdated = { count ->
                updateAccountField(account.id) { it.copy(pendingApprovalsCount = count) }
            },
            onScheduledTasksUpdated = { tasks ->
                updateAccountField(account.id) { it.copy(scheduledTasks = tasks) }
            }
        )
    }

    // ------------------------------------------------------------------
    // Rotasi grup: pesan diteruskan bergiliran ke sesi muse.ai tiap akun.
    // ------------------------------------------------------------------

    private fun setGroupRelay(group: LocalGroup, enabledIn: Boolean, rounds: Int) {
        // v1.9.174: chat pribadi selalu meneruskan pesan (itu jalurnya
        // membalas) dan tanpa gelembung sistem "Rotasi dimatikan/aktif".
        val enabled = if (group.privateAccountId != null) true else enabledIn
        RelayLog.add("ROTASI", "mode ${if (enabled) "AKTIF" else "MATI"} untuk grup \"${group.name}\" • $rounds putaran")
        val updated = groups.map { item ->
            if (item.id == group.id) {
                item.copy(relayEnabled = enabled, relayRounds = rounds.coerceIn(1, 100))
            } else {
                item
            }
        }
        groups = updated
        groupRepository.saveGroups(updated)
        val fresh = updated.firstOrNull { it.id == group.id } ?: return
        if (group.privateAccountId == null) {
            if (enabled) {
                appendGroupMessage(fresh, "Sistem", "Rotasi aktif • ${fresh.relayRounds} putaran.")
            } else {
                appendGroupMessage(fresh, "Sistem", "Rotasi dimatikan.")
            }
        }
    }

    /** Mode Tanya Jawab per grup (v1.8.0): disimpan, tanpa gelembung sistem
     *  — statusnya terlihat di panel pengaturan grup. */
    private fun setGroupQaMode(group: LocalGroup, enabled: Boolean) {
        RelayLog.add("ROTASI", "mode TANYA JAWAB ${if (enabled) "AKTIF" else "MATI"} untuk grup \"${group.name}\"")
        val updated = groups.map { item ->
            if (item.id == group.id) item.copy(qaMode = enabled) else item
        }
        groups = updated
        groupRepository.saveGroups(updated)
    }

    private fun stopRelay() {
        // v1.9.179: berhenti juga membuang antrean pesan masal berikutnya.
        pendingPrivateTriggers.clear()
        if (relayRunningGroupId != null) {
            relayStatusText = ""
            relayRunningGroupId = null
            relayStageAccountId = null
            RelayRunStore.clear(this)
            AutoRelayService.requestStop(this)
        }
    }

    /** v1.9.174: cermin status bisa basi bila service mati tanpa siaran
     *  selesai — pesan berikutnya lalu tidak pernah terkirim. Bila sudah
     *  >10 dtk dan tidak ada lari tersimpan, anggap tidak berjalan. */
    private fun clearStaleRelayState() {
        if (relayRunningGroupId != null &&
            System.currentTimeMillis() - relayStartedAtMs > 10_000L &&
            RelayRunStore.load(this) == null
        ) {
            relayRunningGroupId = null
            relayStatusText = ""
            relayStageAccountId = null
        }
    }

    private fun startRelay(group: LocalGroup, triggerText: String, triggerAttachmentUris: List<Uri> = emptyList()) {
        val members = group.memberIds.mapNotNull { id -> accounts.firstOrNull { it.id == id } }
        if (members.isEmpty() || (group.privateAccountId == null && members.size < 2)) {
            appendGroupMessage(group, "Sistem", "Rotasi butuh minimal 2 akun anggota di grup ini.")
            return
        }
        if (autoRunningGroupId != null) {
            appendGroupMessage(group, "Sistem", "Rotasi tidak bisa dimulai saat Mode Otomatis sedang berjalan.")
            return
        }
        clearStaleRelayState()
        if (relayRunningGroupId != null) return
        // v1.9.82: lari diserahkan ke service (loop tidak lagi di Activity).
        // Pesan "Rotasi dimulai" ditulis service supaya tetap muncul walau
        // Activity sudah mati.
        // v1.9.174: chat pribadi langsung jalan, tanpa dialog baterai
        // yang menahan kiriman pertama.
        val launch = {
            relayRunningGroupId = group.id
            relayStartedAtMs = System.currentTimeMillis()
            relayStatusText = if (group.privateAccountId != null) "Menunggu balasan…" else "Memulai rotasi…"
            AutoRelayService.startRun(this, group, RelayRun.MODE_RELAY, triggerText, triggerAttachmentUris)
        }
        if (group.privateAccountId != null) launch() else maybeRequestBatteryExemption(launch)
    }

    /**
     * Satu lari rotasi (relayRounds putaran): tiap anggota membalas bergiliran
     * lewat sesi muse.ai-nya. Dipakai rotasi manual maupun Mode Otomatis.
     * [onMemberTurn] dipanggil setiap satu giliran anggota selesai (untuk
     * menghitung cap Mode Otomatis); [statusTextFor] boleh mengganti teks
     * status tiap giliran (progres Mode Otomatis).
     */
    // ------------------------------------------------------------------
    // Mode Otomatis: akun anggota terus saling membalas sendiri di latar
    // belakang (untuk riset). Satu lari = satu rotasi penuh; antar lari
    // ada jeda; tiap giliran anggota yang selesai dihitung ke cap.
    // Berhenti bila: cap tercapai, tombol Berhenti, atau error (kuota/auth/
    // timeout). Loop berjalan di AutoRelayService (v1.9.82) — tahan
    // di-swipe dari recents, service restart dan lanjut dari posisi tersimpan.
    // ------------------------------------------------------------------

    private fun setAutoSettings(group: LocalGroup, maxTurns: Int, delaySec: Int) {
        val updated = groups.map { item ->
            if (item.id == group.id) {
                item.copy(
                    autoMaxTurns = maxTurns.coerceIn(1, 100),
                    autoDelaySec = delaySec.coerceIn(0, 120)
                )
            } else {
                item
            }
        }
        groups = updated
        groupRepository.saveGroups(updated)
    }

    /** Entri transkrip terbaru (tanpa pesan sistem) sebagai benih lari berikutnya. */
    private fun latestTranscriptEntries(group: LocalGroup, maxEntries: Int = 8): List<Pair<String, String>> {
        return groupMessages
            .filter { it.groupId == group.id && it.senderId != "system" && it.text.isNotBlank() }
            .takeLast(maxEntries)
            .map { it.senderLabel to it.text }
    }

    private fun startAutoMode(group: LocalGroup) {
        val members = group.memberIds.mapNotNull { id -> accounts.firstOrNull { it.id == id } }
        if (members.size < 2) {
            appendGroupMessage(group, "Sistem", "Mode Otomatis butuh minimal 2 akun anggota di grup ini.")
            return
        }
        if (autoRunningGroupId != null && RelayRunStore.load(this) == null) {
            autoRunningGroupId = null
        }
        if (relayRunningGroupId != null && RelayRunStore.load(this) == null) {
            relayRunningGroupId = null
        }
        if (autoRunningGroupId != null) return
        if (relayRunningGroupId != null) {
            appendGroupMessage(group, "Sistem", "Mode Otomatis tidak bisa dimulai saat rotasi sedang berjalan.")
            return
        }
        if (latestTranscriptEntries(group).isEmpty()) {
            appendGroupMessage(
                group, "Sistem",
                "Mode Otomatis butuh setidaknya satu pesan di grup dulu. " +
                    "Kirim pesan (atau jalankan rotasi sekali), lalu mulai Mode Otomatis."
            )
            return
        }
        // v1.9.82: lari diserahkan ke service (loop tidak lagi di Activity).
        maybeRequestBatteryExemption {
            autoRunningGroupId = group.id
            relayStatusText = "Memulai Mode Otomatis…"
            AutoRelayService.startRun(this, group, RelayRun.MODE_AUTO, "Lanjutkan diskusi.", emptyList())
        }
    }

    private fun stopAutoMode() {
        if (autoRunningGroupId != null) {
            relayStatusText = ""
            autoRunningGroupId = null
            relayStageAccountId = null
            RelayRunStore.clear(this)
            AutoRelayService.requestStop(this)
        }
    }

    /** v1.9.82: sebelum lari pertama tiap sesi aplikasi, tawarkan
     *  pengecualian optimasi baterai supaya service bisa restart setelah
     *  di-swipe. Tidak memblokir lari — "Nanti" tetap lanjut seperti biasa. */
    private fun maybeRequestBatteryExemption(onContinue: () -> Unit) {
        if (batteryPromptShownThisSession || BatteryOpt.isExempt(this)) {
            onContinue()
            return
        }
        batteryPromptShownThisSession = true
        AlertDialog.Builder(this)
            .setTitle("Izinkan berjalan di latar belakang")
            .setMessage("Biar rotasi tetap jalan setelah aplikasi di-swipe dari recents, izinkan Mused mengabaikan optimasi baterai.")
            .setPositiveButton("Izinkan") { _, _ ->
                BatteryOpt.requestExemption(this)
                onContinue()
            }
            .setNegativeButton("Nanti") { _, _ -> onContinue() }
            .setOnCancelListener { onContinue() }
            .show()
    }

    /** Status izin untuk layar onboarding perizinan (v1.9.82). */
    private fun isNotificationGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun isCameraGranted(): Boolean =
        ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

    private fun mediaPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private fun isMediaGranted(): Boolean =
        mediaPermissions().all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun isPermissionsOnboarded(): Boolean =
        getSharedPreferences(ThemeState.PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("permissions_onboarded", false)

    private fun markPermissionsOnboarded() {
        getSharedPreferences(ThemeState.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("permissions_onboarded", true).apply()
    }

    /** Pemanasan sesi saat aplikasi dibuka (v1.6.7, v1.6.9).
     *  Rotasi memakai WebView yang sama dengan tab Akun (obtainRelayWebView
     *  mengambil dari cache hangat dulu), jadi kalau sesi sudah dimuat sejak
     *  aplikasi dibuka, giliran pertama tidak perlu menunggu WebView dibuat
     *  + halaman muse.ai dimuat dari nol.
     *  Berjalan di latar, satu akun per satu, hanya untuk akun yang punya
     *  cookie (sudah login). Urutan: anggota grup dulu, lalu akun lain yang
     *  login — sampai batas 10 WebView hangat (MAX_WARM_WEBVIEWS). */
    private fun warmGroupSessions() {
        lifecycleScope.launch {
            val memberIds = groups.flatMap { it.memberIds }.distinct()
            val orderedIds = (memberIds + accounts.map { it.id }).distinct()
            val warmable = orderedIds.mapNotNull { id -> accounts.firstOrNull { it.id == id } }
                .filter { webViewManager.peekWebView(it.id) == null }
                .take(10)
            if (warmable.isEmpty()) return@launch
            RelayLog.add("ROTASI", "pemanasan sesi saat aplikasi dibuka: ${warmable.size} akun")
            val withCookies = webViewManager.accountsWithCookies(warmable.map { it.id })
            for (account in warmable) {
                // v1.7.0: pemanasan BERHENTI begitu rotasi/otomatis mulai —
                // membuat WebView baru mem-pause WebView lain (pauseOthers),
                // jadi pemanasan yang jalan berbarengan dengan giliran bisa
                // membekukan halaman giliran itu (log 09:54: eosxda tidak
                // pernah dapat composer sementara pemanasan denzxda jalan).
                if (relayRunningGroupId != null || autoRunningGroupId != null) {
                    RelayLog.add("ROTASI", "pemanasan dihentikan — rotasi/otomatis sedang berjalan")
                    return@launch
                }
                if (account.id !in withCookies) {
                    RelayLog.add("ROTASI", "lewati ${account.label} (belum login — tanpa cookie)")
                    continue
                }
                val webView = runCatching { obtainRelayWebView(account) }.getOrNull()
                if (webView == null) {
                    RelayLog.add("ROTASI", "pemanasan ${account.label} gagal")
                    continue
                }
                // Tunggu sampai kolom chat benar-benar terlihat — baru
                // sesinya terhitung hangat; kalau tidak, pemanasan sia-sia.
                val readyStart = System.currentTimeMillis()
                var ready = false
                while (System.currentTimeMillis() - readyStart < 30_000L) {
                    if (GroupRelay.checkComposer(webView) == "ready") { ready = true; break }
                    delay(1_000L)
                }
                if (ready) {
                    RelayLog.add("ROTASI", "sesi ${account.label} hangat")
                } else {
                    RelayLog.add("ROTASI", "sesi ${account.label} belum siap setelah 30 detik")
                }
                delay(1_500L)
            }
        }
    }

    /** Wadah panggung rotasi permanen (v1.7.0) — diisi composable RelayStageHost. */
    private var relayStageContainer: FrameLayout? = null

    /** Menempelkan WebView giliran ke panggung permanen, bila belum menempel
     *  di mana pun (mis. baru dibuat, atau lepas saat layar sesi ditutup).
     *  WebView yang sedang tampil di layar sesi TIDAK dicuri — giliran tetap
     *  jalan di WebView yang terlihat itu. */
    private fun attachToRelayStage(webView: WebView) {
        val container = relayStageContainer ?: return
        if (webView.parent != null) return
        container.removeAllViews()
        container.addView(
            webView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        webView.resumeTimers()
        webView.onResume()
    }

    /** v1.9.45: buat halaman mengira dirinya terlihat — saat aplikasi
     *  diminimize, Chromium menandai halaman tersembunyi
     *  (document.hidden) dan muse.ai bisa menahan/menunda balasan.
     *  Dipanggil tiap giliran setelah halaman termuat (dan setelah muat
     *  ulang) supaya lari tetap jalan di latar belakang. */
    /** v1.9.19: "bangunkan hantu" v3 — ketuk di AREA PESAN (di atas composer),
     *  bukan di tengah WebView. v1.9.15 (ghost v2) masih memunculkan keyboard
     *  sekali (video 17:54, giliran Blackxda): bila sesi sedang di halaman
     *  beranda, composer "Kirim pesan" berada di tengah layar sehingga
     *  ketukan tengah mengenainya. v3 membaca kotak composer lewat JS lalu
     *  mengetuk 40dp di ATAS tepi atas composer (area pesan, tidak pernah
     *  composer); bila kotak tidak terbaca, jatuh ke seperempat atas layar.
     *  Tetap tanpa focus() dan dengan jaring pengaman sembunyikan keyboard
     *  700ms setelah ketuk. Mengembalikan cara bangunkan, untuk log teknis. */
    /**
     * Panggung rotasi permanen (v1.7.0). WebView giliran rotasi tinggal di
     * sini — di root Activity, di luar layar grup — supaya pindah tab, tutup
     * layar grup, atau buka tab lain tidak melepas WebView dari jendela.
     * Sebelum ini panggungnya ada di dalam GroupChatView: begitu layar grup
     * ditinggal, AndroidView-nya dibuang, WebView lepas dari jendela dan
     * halamannya membeku (log 09:32 & 09:54: composer tidak pernah muncul,
     * balasan tidak mengalir).
     * v1.9.4: panggung TERLIHAT sebagai jendela kecil saat rotasi berjalan —
     * sesi muse.ai hanya aktif kalau dibuka (terlihat) dan diklik. Saat tidak
     * ada lari, panggung kembali tersembunyi (alpha 0, di luar layar).
     * v1.9.5: jendela bisa digeser (seret bilah atas) dan dikecilkan/dibesarkan
     * (ketuk ⤢/⤡) — keluhan "nutupin". Satu AndroidView yang sama dipertahankan
     * di semua keadaan supaya WebView tidak pernah lepas.
     */
    @Composable
    /** Panggung rotasi — SELALU tersembunyi (v1.9.9). WebView giliran tetap
     *  terpasang di sini (satu FrameLayout, satu AndroidView, key tetap) agar
     *  sesi tetap hidup dan bisa dibangunkan lewat ketukan composer; jendelanya
     *  sendiri tidak pernah muncul di layar (Yagi: "tab ngga perlu muncul").
     *  Bangunkan manual lewat titik indikator di gir setelan. */
    private fun RelayStageHost(stageAccountId: String?, accounts: List<MuseAccount>) {
        val containerRef = remember { mutableStateOf<FrameLayout?>(null) }
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .alpha(0f)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(0, 0) { placeable.placeRelative(3000, 0) }
                    }
                    .fillMaxWidth()
            ) {
                key("relay-stage-view") {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().height(210.dp),
                        factory = { ctx -> FrameLayout(ctx).also { relayStageContainer = it; containerRef.value = it } }
                    )
                }
            }
        }
        LaunchedEffect(stageAccountId) {
            val id = stageAccountId ?: return@LaunchedEffect
            val account = accounts.firstOrNull { it.id == id } ?: return@LaunchedEffect
            if (containerRef.value == null) return@LaunchedEffect
            val webView = obtainRelayWebView(account)
            attachToRelayStage(webView)
            if (webView.url.isNullOrBlank() || webView.url == "about:blank") {
                webView.loadUrl(account.targetUrl)
            }
        }
    }

    /** v1.9.9: bangunkan semua anggota grup secara manual — dipicu dari titik
     *  indikator di gir setelan. Tiap akun: pastikan WebView-nya terpasang di
     *  panggung dan termuat, tunggu composer siap (maks 15 detik), lalu ketuk
     *  composer tepat sasaran (wakeRelayWebView) supaya sesi aktif. Panggung
     *  tetap tersembunyi; ketukan bekerja pada WebView yang terpasang.
     *  Ditolak bila rotasi / mode otomatis grup itu sedang jalan. */
    // v1.9.41: penjaga wake-all — ketukan titik indikator berulang
    // (log 21:29: 185 entri wake-all dalam 5 detik, ~17 lari tumpang
    // tindih) membuat keyboard terus muncul-tenggelam di layar grup:
    // tiap lari memanggil requestFocus() + ketuk hantu di WebView
    // tersembunyi, dan sembunyikan-keyboard 700ms tiap anggota tidak
    // pernah menetap karena lari lain mengetuk lagi. Selama satu
    // wake-all grup masih jalan, ketukan berikutnya diabaikan.
    private var wakeAllRunningGroupId: String? = null

    private fun wakeAllMembers(group: LocalGroup) {
        if (relayRunningGroupId == group.id || autoRunningGroupId == group.id) {
            Toast.makeText(this, "Rotasi sedang jalan — tunggu selesai dulu.", Toast.LENGTH_SHORT).show()
            return
        }
        if (wakeAllRunningGroupId == group.id) {
            RelayLog.add("wake-all", "masih jalan — ketukan diabaikan")
            return
        }
        wakeAllRunningGroupId = group.id
        lifecycleScope.launch {
            try {
            val members = accounts.filter { it.id in group.memberIds }
            if (members.isEmpty()) {
                Toast.makeText(this@MainActivity, "Grup ini belum punya anggota.", Toast.LENGTH_SHORT).show()
                return@launch
            }
            // v1.9.37: toast "Membangunkan N akun…" dihapus (Yagi:
            // "Ini juga hapus") — proses bangun jalan diam-diam,
            // hasilnya tercatat di log rotasi.
            for (member in members) {
                try {
                    val webView = obtainRelayWebView(member)
                    withContext(Dispatchers.Main) {
                        attachToRelayStage(webView)
                        if (webView.url.isNullOrBlank() || webView.url == "about:blank") {
                            webView.loadUrl(member.targetUrl)
                        }
                    }
                    var ready = GroupRelay.checkComposer(webView) == "ready"
                    if (!ready) {
                        val start = System.currentTimeMillis()
                        while (System.currentTimeMillis() - start < 15_000L) {
                            if (GroupRelay.checkComposer(webView) == "ready") { ready = true; break }
                            delay(1_000L)
                        }
                    }
                    if (!ready) {
                        RelayLog.add("wake-all", "${member.label}: composer tidak siap — dilewati")
                        continue
                    }
                    val how = wakeRelayWebView(webView)
                    RelayLog.add("wake-all", "bangunkan sesi ${member.label} (ghost: $how)")
                } catch (e: Exception) {
                    RelayLog.add("wake-all", "${member.label}: gagal — ${e.message}")
                }
            }
            // v1.9.37: toast selesai "Selesai: X dari N akun
            // dibangunkan." juga dihapus — satu paket dengan toast
            // "Membangunkan…" di atas. Peringatan (rotasi sedang
            // jalan / grup belum punya anggota) tetap dipertahankan.
            } finally {
                wakeAllRunningGroupId = null
                // v1.9.41: pastikan keyboard turun setelah seluruh
                // lari wake-all selesai (bukan hanya tiap anggota).
                withContext(Dispatchers.Main) {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
                }
            }
        }
    }

    private suspend fun obtainRelayWebView(account: MuseAccount): WebView {
        webViewManager.peekWebView(account.id)?.let { return it }
        return withContext(Dispatchers.Main) {
            registerAccountEventCallbacks(account)
            webViewManager.getOrCreateWebView(
                context = this@MainActivity,
                account = account,
                onProgressChanged = {},
                onUsageCaptured = { captured, isManual ->
                    handleUsageCaptured(account.id, captured, showToast = isManual)
                },
                onUsageSyncFailed = {},
                onRendererGone = { warmAccountIds = webViewManager.warmAccountIds },
                onShowFileChooser = ::launchFileChooser
            ).also { warmAccountIds = webViewManager.warmAccountIds }
        }
    }

    private fun returnToHome() {
        flushActiveSessionDuration()
        webViewManager.flushAllCookies()
        webViewManager.pauseAllWebViews()
        activeAccountId = null
        refreshTelemetry(probeNetwork = true, checkCookies = true)
    }

    private fun flushActiveSessionDuration() {
        val currentId = activeAccountId ?: return
        if (sessionStartElapsedMs <= 0L) return

        val elapsedSeconds = ((SystemClock.elapsedRealtime() - sessionStartElapsedMs) / 1000L)
            .coerceAtLeast(0L)
        sessionStartElapsedMs = 0L
        if (elapsedSeconds == 0L) return

        val updated = accounts.map { item ->
            if (item.id == currentId) {
                item.copy(totalSessionSeconds = item.totalSessionSeconds + elapsedSeconds)
            } else {
                item
            }
        }
        accounts = updated
        accountRepository.saveAccounts(updated)
    }

    private fun reorderAccounts(orderedFiltered: List<MuseAccount>) {
        // v1.9.42: susun ulang kartu profil — urutan baru dari layar
        // Akun (yang terfilter) digabung kembali ke daftar penuh:
        // akun yang tidak terfilter tetap di tempatnya.
        val filteredIds = orderedFiltered.map { it.id }.toSet()
        val iterator = orderedFiltered.iterator()
        val updated = accounts.map { if (it.id in filteredIds) iterator.next() else it }
        accounts = updated
        accountRepository.saveAccounts(updated)
    }

    private fun openAccount(account: MuseAccount) {
        ProxyManager.applyForAccount(this, account.id)
        if (activeAccountId != null && activeAccountId != account.id) {
            flushActiveSessionDuration()
        }

        val nowMs = System.currentTimeMillis()
        val updated = accounts.map { item ->
            if (item.id == account.id) {
                item.copy(
                    status = AccountStatus.ACTIVE,
                    lastOpenedText = accountRepository.formatOpenedTimestamp(),
                    openCount = item.openCount + 1,
                    lastOpenedEpochMs = nowMs,
                    unreadCount = 0
                )
            } else {
                item
            }
        }
        accounts = updated
        accountRepository.saveAccounts(updated)
        accountRepository.recordDailyOpen()
        dailyActivity = accountRepository.loadRecentDailyActivity()
        sessionStartElapsedMs = SystemClock.elapsedRealtime()
        activeAccountId = account.id
    }

    private fun createAndOpenAccount(label: String, accentId: String) {
        val nowMs = System.currentTimeMillis()
        val newAccount = MuseAccount(
            id = accountRepository.newProfileId(),
            label = label,
            status = AccountStatus.ACTIVE,
            accentId = accentId,
            lastOpenedText = accountRepository.formatOpenedTimestamp(),
            openCount = 1,
            lastOpenedEpochMs = nowMs
        )
        val updated = accounts + newAccount
        accounts = updated
        accountRepository.saveAccounts(updated)
        accountRepository.recordDailyOpen()
        dailyActivity = accountRepository.loadRecentDailyActivity()
        sessionStartElapsedMs = SystemClock.elapsedRealtime()
        activeAccountId = newAccount.id
    }

    private fun setAccountTitle(account: MuseAccount, title: String) {
        val updated = accounts.map { item ->
            if (item.id == account.id) item.copy(title = title.trim()) else item
        }
        accounts = updated
        accountRepository.saveAccounts(updated)
    }

    private fun renameAccount(account: MuseAccount, newLabel: String) {
        val updated = accounts.map { item ->
            if (item.id == account.id) item.copy(label = newLabel) else item
        }
        accounts = updated
        accountRepository.saveAccounts(updated)
    }

    private fun resetAccountSession(account: MuseAccount) {
        if (activeAccountId == account.id) {
            flushActiveSessionDuration()
            activeAccountId = null
        }
        webViewManager.resetOrDeleteProfile(account.id)
        warmAccountIds = webViewManager.warmAccountIds
        val updated = accounts.map { item ->
            if (item.id == account.id) {
                item.copy(
                    status = AccountStatus.NEW,
                    lastOpenedText = "Sesi direset",
                    usageQuota = null
                )
            } else {
                item
            }
        }
        accounts = updated
        accountRepository.saveAccounts(updated)
        refreshTelemetry(probeNetwork = false, checkCookies = true)
    }

    private fun handleUsageCaptured(
        accountId: String,
        captured: MuseUsageQuota,
        showToast: Boolean
    ) {
        val target = accounts.firstOrNull { it.id == accountId } ?: return
        val normalized = captured.copy(syncedAtText = accountRepository.formatSyncTimestamp())
        val previous = target.usageQuota
        val valuesChanged = previous == null ||
            previous.planName != normalized.planName ||
            previous.weeklyUsedPercent != normalized.weeklyUsedPercent ||
            previous.weeklyResetText != normalized.weeklyResetText ||
            previous.additionalUsedPercent != normalized.additionalUsedPercent ||
            previous.additionalLeftText != normalized.additionalLeftText ||
            previous.additionalPermanent != normalized.additionalPermanent

        val updated = accounts.map { item ->
            if (item.id == accountId) item.copy(usageQuota = normalized) else item
        }
        accounts = updated
        accountRepository.saveAccounts(updated)

        if (showToast) {
            val parts = buildList {
                normalized.weeklyUsedPercent?.let { add("Weekly $it%") }
                normalized.additionalUsedPercent?.let { add("Extra $it%") }
            }.joinToString(" • ")
            val suffix = if (parts.isNotEmpty()) ": $parts" else ""
            Toast.makeText(
                this,
                "Kuota ${target.label} tersimpan$suffix",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun deleteAccount(account: MuseAccount) {
        if (activeAccountId == account.id) {
            sessionStartElapsedMs = 0L
            activeAccountId = null
        }
        webViewManager.resetOrDeleteProfile(account.id)
        warmAccountIds = webViewManager.warmAccountIds
        val updated = accounts.filterNot { it.id == account.id }
        accounts = updated
        accountRepository.saveAccounts(updated)
        refreshTelemetry(probeNetwork = false, checkCookies = true)
    }

    private fun closeWarmTab(account: MuseAccount) {
        webViewManager.destroyWebView(account.id, clearCache = false)
        warmAccountIds = webViewManager.warmAccountIds
        refreshTelemetry(probeNetwork = false, checkCookies = false)
    }

    private fun closeAllWarmTabs() {
        webViewManager.destroyAll()
        warmAccountIds = webViewManager.warmAccountIds
        refreshTelemetry(probeNetwork = false, checkCookies = false)
    }

    private fun launchFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean {
        // Cabang programatik (rotasi): lampiran yang sedang dikirim langsung
        // diserahkan ke chooser tanpa membuka pemilih file.
        val relayUri = relayPendingAttachmentUri
        if (relayUri != null) {
            relayPendingAttachmentUri = null
            relayAttachmentDelivered = true
            filePathCallback.onReceiveValue(arrayOf(relayUri))
            return true
        }
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = filePathCallback

        val intent = runCatching {
            fileChooserParams.createIntent().apply {
                if (fileChooserParams.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
        }.getOrElse {
            pendingFileCallback = null
            filePathCallback.onReceiveValue(null)
            return false
        }

        return runCatching {
            fileChooserLauncher.launch(intent)
            true
        }.getOrElse {
            pendingFileCallback = null
            filePathCallback.onReceiveValue(null)
            false
        }
    }

    private fun parseFileChooserResult(resultCode: Int, data: Intent?): Array<Uri>? {
        if (resultCode != Activity.RESULT_OK || data == null) return null

        val clipData = data.clipData
        if (clipData != null && clipData.itemCount > 0) {
            return Array(clipData.itemCount) { index ->
                clipData.getItemAt(index).uri
            }
        }
        return WebChromeClient.FileChooserParams.parseResult(resultCode, data)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        // v1.9.0: ketukan notifikasi obrolan grup -> buka tab Grup + grup itu.
        val targetGroupId = intent?.getStringExtra(MuseNotificationHelper.EXTRA_GROUP_ID)
        if (targetGroupId != null && groups.any { it.id == targetGroupId }) {
            // v1.9.154: langsung masuk ruangan grup walau app sedang
            // terbuka — keluar dari layar akun WebView, tutup panel/dialog
            // yang menutupi, lalu buka tab Grup + grup tujuan.
            if (activeAccountId != null) returnToHome()
            showAddSheet = false
            showPermissionsOnboarding = false
            selectedHomeTab = HomeTab.GROUPS
            GroupChatNavigation.pendingOpenGroupId = targetGroupId
            GroupChatNavigation.pendingMentionMessageId =
                intent.getStringExtra(MuseNotificationHelper.EXTRA_MESSAGE_ID)
            GroupChatNavigation.openRequestTick++
            return
        }
        val targetAccountId = intent?.getStringExtra(MuseNotificationHelper.EXTRA_ACCOUNT_ID) ?: return
        val target = accounts.firstOrNull { it.id == targetAccountId } ?: return
        openAccount(target)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun updateAccountField(accountId: String, transform: (MuseAccount) -> MuseAccount) {
        val updated = accounts.map { if (it.id == accountId) transform(it) else it }
        accounts = updated
        accountRepository.saveAccounts(updated)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(stopAutoReceiver) }
        runCatching { unregisterReceiver(relayProgressReceiver) }
        runCatching { unregisterReceiver(bridgeMessagesReceiver) }
        flushActiveSessionDuration()
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        // v1.9.82: jangan hancurkan WebView bila ada lari service yang aktif —
        // service masih memakainya setelah Activity digeser dari recents.
        if (relayRunningGroupId == null && autoRunningGroupId == null && RelayRunStore.load(this) == null) {
            webViewManager.destroyAll()
        }
        super.onDestroy()
    }
}
