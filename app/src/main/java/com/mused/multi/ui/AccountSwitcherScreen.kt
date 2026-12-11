package com.mused.multi.ui

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.mused.multi.BackupManager
import com.mused.multi.GroupChatNavigation
import com.mused.multi.ProxyManager
import com.mused.multi.UpdateChecker
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.key
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mused.multi.BatteryOpt
import com.mused.multi.BridgePollingService
import com.mused.multi.BridgeSettings
import com.mused.multi.BridgeSettingsStore
import com.mused.multi.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AccountSwitcherScreen(
    accounts: List<MuseAccount>,
    groups: List<LocalGroup>,
    groupMessages: List<LocalGroupMessage>,
    selectedHomeTab: HomeTab,
    selectedFilter: AccountFilter,
    telemetry: HomeTelemetry,
    dailyActivity: List<DailyActivityPoint>,
    warmAccountIds: Set<String>,
    cookieAccountIds: Set<String>,
    onHomeTabSelected: (HomeTab) -> Unit,
    onFilterSelected: (AccountFilter) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onOpenAccount: (MuseAccount) -> Unit,
    onOpenPrivateChat: (MuseAccount) -> Unit,
    onOpenPrivateGroup: (LocalGroup) -> Unit,
    onOpenPrivateSender: (String, MuseAccount?) -> Unit,
    onChangeAccountPhoto: (MuseAccount, String) -> Unit,
    onChangeSenderPhoto: (String, String) -> Unit,
    onAddAccountClick: () -> Unit,
    onRenameAccount: (MuseAccount, String) -> Unit,
    onSetAccountTitle: (MuseAccount, String) -> Unit,
    onResetSession: (MuseAccount) -> Unit,
    onDeleteAccount: (MuseAccount) -> Unit,
    onDeleteAccounts: (List<MuseAccount>) -> Unit = {},
    onBroadcastPrivate: (List<String>, String) -> Unit = { _, _ -> },
    onOpenGroup: (LocalGroup) -> Unit = {},
    onReorderAccounts: (List<MuseAccount>) -> Unit,
    onCloseWarmTab: (MuseAccount) -> Unit,
    onCloseAllWarmTabs: () -> Unit,
    onCreateGroup: (String, List<String>) -> Unit,
    onCreateBertigaGroup: () -> Unit = {},
    onDeleteGroup: (LocalGroup) -> Unit,
    onToggleGroupPin: (LocalGroup) -> Unit,
    onUpdateGroup: (LocalGroup, String, List<String>) -> Unit,
    onSendGroupMessage: (LocalGroup, String, List<GroupAttachment>, LocalGroupMessage?) -> Unit,
    onEditGroupMessage: (LocalGroup, LocalGroupMessage, String) -> Unit,
    pendingGroupAttachments: List<GroupAttachment>,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFile: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemovePendingAttachment: (GroupAttachment) -> Unit,
    onOpenAttachment: (String) -> Unit,
    relayRunningGroupId: String?,
    relayStatusText: String,
    relayStageAccountId: String?,
    onToggleGroupRelay: (LocalGroup, Boolean, Int) -> Unit,
    onSetQaMode: (LocalGroup, Boolean) -> Unit,
    onStopRelay: () -> Unit,
    autoRunningGroupId: String?,
    onSetAutoSettings: (LocalGroup, Int, Int) -> Unit,
    onSetTransportMode: (LocalGroup, String) -> Unit,
    onStartAutoMode: (LocalGroup) -> Unit,
    onStopAutoMode: () -> Unit,
    onWakeAllMembers: (LocalGroup) -> Unit,
    onDownloadGroupTranscript: (LocalGroup) -> Unit,
    onShareGroupTranscript: (LocalGroup) -> Unit,
    onDownloadTechLog: () -> Unit,
    onShareTechLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var renamingAccount by remember { mutableStateOf<MuseAccount?>(null) }
    var titleAccount by remember { mutableStateOf<MuseAccount?>(null) }
    var titleInput by remember { mutableStateOf("") }
    var showAppSettings by remember { mutableStateOf(false) }
    var resettingAccount by remember { mutableStateOf<MuseAccount?>(null) }
    var deletingAccount by remember { mutableStateOf<MuseAccount?>(null) }

    // v1.9.154: ketukan notifikasi grup menutup dialog yang sedang terbuka
    // supaya ruangan grup langsung kelihatan.
    val groupOpenTick = GroupChatNavigation.openRequestTick
    LaunchedEffect(groupOpenTick) {
        if (groupOpenTick > 0) {
            renamingAccount = null
            titleAccount = null
            showAppSettings = false
            resettingAccount = null
            deletingAccount = null
        }
    }

    MonitorCanvasBackground(modifier = modifier) {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = selectedHomeTab,
                animationSpec = tween(durationMillis = 150),
                label = "home_tab_crossfade"
            ) { tab ->
                when (tab) {
                    // Mused v0.1.0: Home Nocturne — orbit konstelasi
                    // akun, statistik, perhatian, aksi cepat.
                    HomeTab.HOME -> NocturneHomePage(
                        accounts = accounts,
                        groups = groups,
                        onOpenAccount = onOpenAccount,
                        onHomeTabSelected = onHomeTabSelected,
                        onRefreshTelemetry = onRefreshTelemetry,
                        onAddAccountClick = onAddAccountClick
                    )

                    HomeTab.ACCOUNTS -> AccountsPage(
                        accounts = accounts,
                        selectedFilter = selectedFilter,
                        telemetry = telemetry,
                        warmAccountIds = warmAccountIds,
                        cookieAccountIds = cookieAccountIds,
                        onFilterSelected = onFilterSelected,
                        onRefreshTelemetry = onRefreshTelemetry,
                        onOpenAccount = onOpenAccount,
                        onOpenPrivateChat = onOpenPrivateChat,
                        onOpenPrivateGroup = onOpenPrivateGroup,
                        groups = groups,
                        groupMessages = groupMessages,
                        onAddAccountClick = onAddAccountClick,
                        onRename = { renamingAccount = it },
                        onKasihTitel = { titleAccount = it; titleInput = it.title.orEmpty() },
                        onReset = { resettingAccount = it },
                        onDelete = { deletingAccount = it },
                        onReorderAccounts = onReorderAccounts,
                        onCreateGroup = onCreateGroup,
                        onCreateBertigaGroup = onCreateBertigaGroup,
                        onDeleteAccounts = onDeleteAccounts,
                        onBroadcastPrivate = onBroadcastPrivate,
                        onOpenGroup = onOpenGroup,
                        onDeleteGroup = onDeleteGroup,
                        onToggleGroupPin = onToggleGroupPin,
                        onUpdateGroup = onUpdateGroup,
                        onChangeAccountPhoto = onChangeAccountPhoto,
                        onChangeSenderPhoto = onChangeSenderPhoto,
                        projectCount = groups.count { it.privateAccountId == null }
                    )

                    HomeTab.GROUPS -> key(groupOpenTick) { GroupsPage(
                        accounts = accounts,
                        groups = groups,
                        messages = groupMessages,
                        onCreateGroup = onCreateGroup,
                        onDeleteGroup = onDeleteGroup,
                        onToggleGroupPin = onToggleGroupPin,
                        onUpdateGroup = onUpdateGroup,
                        onSendMessage = onSendGroupMessage,
                        onOpenAccount = onOpenAccount,
                        onBackToMain = { onHomeTabSelected(HomeTab.HOME) },
                        onEditMessage = onEditGroupMessage,
                        pendingGroupAttachments = pendingGroupAttachments,
                        onPickPhoto = onPickPhoto,
                        onPickVideo = onPickVideo,
                        onPickAudio = onPickAudio,
                        onPickFile = onPickFile,
                        onTakePhoto = onTakePhoto,
                        onRemovePendingAttachment = onRemovePendingAttachment,
                        onOpenAttachment = onOpenAttachment,
                        relayRunningGroupId = relayRunningGroupId,
                        relayStatusText = relayStatusText,
                        relayStageAccountId = relayStageAccountId,
                        onToggleGroupRelay = onToggleGroupRelay,
                        onSetQaMode = onSetQaMode,
                        onStopRelay = onStopRelay,
                        autoRunningGroupId = autoRunningGroupId,
                        onSetAutoSettings = onSetAutoSettings,
                        onSetTransportMode = onSetTransportMode,
                        onStartAutoMode = onStartAutoMode,
                        onStopAutoMode = onStopAutoMode,
                        onWakeAllMembers = onWakeAllMembers,
                        onDownloadGroupTranscript = onDownloadGroupTranscript,
                        onShareGroupTranscript = onShareGroupTranscript,
                        onDownloadTechLog = onDownloadTechLog,
                        onShareTechLog = onShareTechLog,
                        onOpenPrivateSender = onOpenPrivateSender,
                        onChangeAccountPhoto = onChangeAccountPhoto,
                        onChangeSenderPhoto = onChangeSenderPhoto,
                        onBroadcastPrivate = onBroadcastPrivate
                    ) }

                    HomeTab.MONITOR -> MonitorPage(
                        accounts = accounts,
                        telemetry = telemetry,
                        dailyActivity = dailyActivity,
                        onRefreshTelemetry = onRefreshTelemetry
                    )

                    HomeTab.SESSIONS -> SessionsPage(
                        accounts = accounts,
                        telemetry = telemetry,
                        warmAccountIds = warmAccountIds,
                        cookieAccountIds = cookieAccountIds,
                        onRefreshTelemetry = onRefreshTelemetry,
                        onOpenAccount = onOpenAccount,
                        onCloseWarmTab = onCloseWarmTab,
                        onCloseAllWarmTabs = onCloseAllWarmTabs,
                        onResetSession = { resettingAccount = it },
                        dailyActivity = dailyActivity
                    )
                }
            }

            // Floating Mobile Bottom Nav Dock + Quick Add FAB (on Akun tab)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MuseColors.CanvasBg.copy(alpha = 0.88f),
                                MuseColors.CanvasBg
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MobileFloatingNavDock(
                        selectedTab = selectedHomeTab,
                        accountsCount = accounts.size,
                        groupsCount = groups.count { it.privateAccountId == null },
                        warmCount = warmAccountIds.size,
                        museOnline = telemetry.museOnline,
                        onTabSelected = onHomeTabSelected,
                        modifier = Modifier.weight(1f)
                    )

                    if (selectedHomeTab == HomeTab.ACCOUNTS) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // v1.9.74: tombol pengaturan bundar di atas
                            // tombol tambah (Yagi: "kasih tombol
                            // pengaturan di atas Tambah background
                            // bundar") — buka dialog Pengaturan (tema +
                            // warna pil).
                            Surface(
                                onClick = { showAppSettings = true },
                                shape = CircleShape,
                                // v1.9.160: kembali aksen terang tema
                                // seperti sebelum v1.9.159.
                                color = MuseColors.Teal,
                                border = BorderStroke(2.dp, MuseColors.OnTeal),
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "Pengaturan",
                                        tint = MuseColors.OnTeal,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            // v1.9.74: tombol tambah jadi (+) bundar saja
                            // (Yagi: "yg (+Tambah) ubah jadi (+)
                            // background bundar").
                            Surface(
                                onClick = onAddAccountClick,
                                shape = CircleShape,
                                color = MuseColors.Teal,
                                border = BorderStroke(2.dp, MuseColors.OnTeal),
                                shadowElevation = 4.dp,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Tambah Akun",
                                        tint = MuseColors.OnTeal,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    titleAccount?.let { target ->
        AlertDialog(
            onDismissRequest = { titleAccount = null },
            title = { Text("Kasih titel") },
            text = {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { if (it.length <= 32) titleInput = it },
                    singleLine = true,
                    label = { Text("Titel ${target.label}") },
                    placeholder = { Text("Kosongkan untuk menghapus") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetAccountTitle(target, titleInput)
                    titleAccount = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { titleAccount = null }) { Text("Batal") }
            }
        )
    }

    renamingAccount?.let { target ->
        RenameAccountDialog(
            account = target,
            onDismiss = { renamingAccount = null },
            onConfirm = { newLabel ->
                onRenameAccount(target, newLabel)
                renamingAccount = null
            }
        )
    }

    if (showAppSettings) {
        AppSettingsDialog(accounts = accounts, onDismiss = { showAppSettings = false })
    }

    resettingAccount?.let { target ->
        ConfirmActionDialog(
            title = "Reset Sesi Akun?",
            message = "Cookie dan penyimpanan lokal untuk \"${target.label}\" akan dibersihkan. Anda perlu login ulang ke muse.ai pada profil ini.",
            confirmLabel = "Reset Sesi",
            isDestructive = true,
            onDismiss = { resettingAccount = null },
            onConfirm = {
                onResetSession(target)
                resettingAccount = null
            }
        )
    }

    deletingAccount?.let { target ->
        ConfirmActionDialog(
            title = "Hapus Profil Akun?",
            message = "Profil \"${target.label}\" beserta seluruh data sesinya akan dihapus permanen dari perangkat ini.",
            confirmLabel = "Hapus",
            isDestructive = true,
            onDismiss = { deletingAccount = null },
            onConfirm = {
                onDeleteAccount(target)
                deletingAccount = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
// Mused v0.1.0: Home Nocturne dari simulasi — orbit konstelasi akun
// (obsidian + champagne gold), statistik, daftar akun tanpa kartu,
// aksi cepat. Fungsi lain tetap memakai halaman aslinya.
private fun NocturneHomePage(
    accounts: List<MuseAccount>,
    groups: List<LocalGroup>,
    onOpenAccount: (MuseAccount) -> Unit,
    onHomeTabSelected: (HomeTab) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onAddAccountClick: () -> Unit
) {
    val scroll = rememberScrollState()
    val active = accounts.filter { !it.sessionExpired }
    val hot = accounts.filter { (it.usageQuota?.weeklyUsedPercent ?: 0) >= 90 }
    val attention = accounts.filter {
        (it.usageQuota?.weeklyUsedPercent ?: 0) >= 90 || it.sessionExpired
    }
    // Mused v0.1.1: posisi satelit persis simulasi Nocturne — fraksi
    // kiri/atas kartu orbit (Auriga, Vega, Lyra, Orion, Cassia, Cygnus).
    val positions = listOf(
        0.16f to 0.26f, 0.76f to 0.18f, 0.86f to 0.58f,
        0.62f to 0.80f, 0.24f to 0.78f, 0.06f to 0.55f
    )
    var sheetAccount by remember { mutableStateOf<MuseAccount?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp, bottom = 130.dp)
    ) {
        // Mused v0.1.1: header editorial simulasi — sapaan jam + judul
        // "Konstelasi Muse Anda" (Muse emas miring) + lingkaran "B".
        NocturneHeader(
            kicker = nocturneGreetingKicker(),
            titleFirst = "Konstelasi ",
            titleGold = "Muse",
            titleRest = " Anda",
            rightText = "B"
        )
        // Mused v0.1.1: orbit simulasi — caption kiri atas, cincin
        // 120dp solid + 196dp putus-putus di tengah 50%/54%, inti
        // jumlah sesi aktif, satelit di posisi fraksi simulasi.
        // Ketuk satelit = detail sheet (bukan langsung buka akun).
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MuseColors.SurfaceWhite)
                .border(1.dp, MuseColors.Teal.copy(alpha = 0.28f), RoundedCornerShape(28.dp))
        ) {
            val cardW = maxWidth
            val centerX = cardW * 0.5f
            val centerY = 196.dp * 0.54f
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = MuseColors.Teal.copy(alpha = 0.22f),
                    radius = 60.dp.toPx(),
                    center = Offset(centerX.toPx(), centerY.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = MuseColors.Teal.copy(alpha = 0.6f),
                    radius = 98.dp.toPx(),
                    center = Offset(centerX.toPx(), centerY.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                )
            }
            Text(
                text = "✦ SEMUA AKUN DALAM SATU ORBIT",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    letterSpacing = 1.4.sp
                ),
                color = MuseColors.TextSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp)
            )
            Column(
                modifier = Modifier.offset(
                    x = centerX - 40.dp,
                    y = centerY - 30.dp
                ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${active.size}",
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 40.sp),
                    color = MuseColors.TealInk
                )
                Text(
                    text = "SESI AKTIF",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 10.sp,
                        letterSpacing = 2.4.sp
                    ),
                    color = MuseColors.TextSecondary
                )
            }
            accounts.take(6).forEachIndexed { i, account ->
                val (fx, fy) = positions[i % positions.size]
                Box(
                    modifier = Modifier
                        .offset(
                            x = cardW * fx - 19.dp,
                            y = 196.dp * fy - 19.dp
                        )
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MuseColors.SurfaceSand)
                        .border(1.dp, MuseColors.Teal.copy(alpha = 0.4f), CircleShape)
                        .clickable { sheetAccount = account },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = account.initials,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MuseColors.TealInk
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (account.sessionExpired) MuseColors.DangerRed
                                else Color(0xFF7FD6A8)
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        // Mused v0.1.1: statistik 3 sel ber-border gaya simulasi.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                "${accounts.size}" to "AKUN",
                "${groups.count { it.privateAccountId == null }}" to "GRUP",
                "${hot.size}" to "KUOTA ≥90%"
            ).forEach { (value, label) ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.02f))
                        .border(
                            1.dp,
                            MuseColors.Teal.copy(alpha = 0.16f),
                            RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 27.sp),
                        color = MuseColors.TealInk
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 10.sp,
                            letterSpacing = 1.6.sp
                        ),
                        color = MuseColors.TextSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        NocturneSectionHeader(
            title = "Perlu perhatian",
            actionLabel = "LIHAT SEMUA →",
            onAction = { onHomeTabSelected(HomeTab.ACCOUNTS) }
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (attention.isEmpty()) {
            Text(
                text = "Semua akun sehat ✦",
                style = MaterialTheme.typography.bodyMedium,
                color = MuseColors.TextSecondary,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            attention.forEach { account ->
                NocturneAccountRow(account = account, onOpen = { sheetAccount = account })
            }
        }
        Spacer(modifier = Modifier.height(22.dp))
        NocturneSectionHeader(title = "Aksi cepat")
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "✉ Broadcast perintah" to { onHomeTabSelected(HomeTab.GROUPS) },
                "⟳ Sinkron kuota" to { onRefreshTelemetry() },
                "＋ Tambah akun" to { onAddAccountClick() }
            ).forEach { (label, action) ->
                Surface(
                    onClick = action,
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MuseColors.TextPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
    // Mused v0.1.1: detail sheet simulasi — dari satelit orbit dan
    // baris "Perlu perhatian"; tombol utama membuka akun.
    sheetAccount?.let { account ->
        NocturneAccountSheet(
            account = account,
            onDismiss = { sheetAccount = null },
            onOpenAccount = onOpenAccount
        )
    }
}

// Mused v0.1.0: baris akun tanpa kartu — avatar bulat, nama, kuota,
// garis pemisah tipis (gaya daftar editorial simulasi Nocturne).
@Composable
private fun NocturneAccountRow(
    account: MuseAccount,
    onOpen: () -> Unit
) {
    val weekly = account.usageQuota?.weeklyUsedPercent ?: 0
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(account.accentColor),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = account.initials,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF14101C)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuseColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "muse.ai · ${if (account.sessionExpired) "Perlu login ulang" else "Sesi aktif"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((weekly / 100f).coerceIn(0.03f, 1f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (weekly >= 90) MuseColors.DangerRed else MuseColors.Teal
                            )
                    )
                }
            }
            Text(
                text = "$weekly%",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp),
                color = MuseColors.TealInk
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.06f))
        )
    }
}

// Mused v0.1.1: baris akun daftar Akun — visual sama seperti
// NocturneAccountRow (avatar 48, nama, sub, bar kuota 3dp, % kanan)
// ditambah tombol ⋮ untuk menu akun (foto/nama/titel/reset/hapus).
// Ketuk = detail sheet (dari AccountsPage), tahan lama = menu.
@Composable
private fun NocturneAccountListRow(
    account: MuseAccount,
    isWarmInRam: Boolean,
    hasSavedCookie: Boolean,
    onTap: () -> Unit,
    onRename: () -> Unit,
    onKasihTitel: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onChangePhoto: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val weekly = account.usageQuota?.weeklyUsedPercent ?: 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onTap,
                onLongClick = { menuExpanded = true }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AccountAvatar(
                account = account,
                label = account.label,
                size = 48.dp,
                ringColor = account.accentColor,
                showRing = false
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MuseColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "muse.ai · ${if (account.sessionExpired) "Perlu login ulang" else "Sesi aktif"}" +
                        (if (isWarmInRam) " · Warm" else "") +
                        (if (hasSavedCookie) " · Cookie" else "") +
                        " · sync ${account.usageQuota?.syncedAtText?.ifBlank { null } ?: account.lastOpenedText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((weekly / 100f).coerceIn(0.03f, 1f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (weekly >= 90) MuseColors.DangerRed else MuseColors.Teal
                            )
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$weekly%",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp),
                    color = MuseColors.TealInk
                )
                Text(
                    text = "WEEKLY",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 9.sp,
                        letterSpacing = 1.8.sp
                    ),
                    color = MuseColors.TextMuted
                )
            }
            AccountCardMenu(
                account = account,
                expanded = menuExpanded,
                onExpand = { menuExpanded = true },
                onDismiss = { menuExpanded = false },
                onRename = onRename,
                onKasihTitel = onKasihTitel,
                onReset = onReset,
                onDelete = onDelete,
                onChangePhoto = onChangePhoto,
                compact = true
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.06f))
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun AccountsPage(
    accounts: List<MuseAccount>,
    selectedFilter: AccountFilter,
    telemetry: HomeTelemetry,
    warmAccountIds: Set<String>,
    cookieAccountIds: Set<String>,
    onFilterSelected: (AccountFilter) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onOpenAccount: (MuseAccount) -> Unit,
    onOpenPrivateChat: (MuseAccount) -> Unit,
    onOpenPrivateGroup: (LocalGroup) -> Unit,
    groups: List<LocalGroup>,
    groupMessages: List<LocalGroupMessage>,
    onAddAccountClick: () -> Unit,
    onRename: (MuseAccount) -> Unit,
    onKasihTitel: (MuseAccount) -> Unit,
    onReset: (MuseAccount) -> Unit,
    onDelete: (MuseAccount) -> Unit,
    onReorderAccounts: (List<MuseAccount>) -> Unit,
    onCreateGroup: (String, List<String>) -> Unit,
    onCreateBertigaGroup: () -> Unit = {},
    onDeleteAccounts: (List<MuseAccount>) -> Unit = {},
    onBroadcastPrivate: (List<String>, String) -> Unit = { _, _ -> },
    onOpenGroup: (LocalGroup) -> Unit = {},
    onDeleteGroup: (LocalGroup) -> Unit = {},
    onToggleGroupPin: (LocalGroup) -> Unit = {},
    onUpdateGroup: (LocalGroup, String, List<String>) -> Unit = { _, _, _ -> },
    onChangeAccountPhoto: (MuseAccount, String) -> Unit,
    onChangeSenderPhoto: (String, String) -> Unit = { _, _ -> },
    projectCount: Int
) {
    var photoTarget by remember { mutableStateOf<MuseAccount?>(null) }
    var photoSenderTarget by remember { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val target = photoTarget
        val senderTarget = photoSenderTarget
        photoTarget = null
        photoSenderTarget = null
        if (uri != null && target != null) onChangeAccountPhoto(target, uri.toString())
        else if (uri != null && senderTarget != null) {
            onChangeSenderPhoto(senderTarget, uri.toString())
        }
    }
    // v1.9.176: menu "Ganti foto profil" yang jelas di baris Chat
    // pribadi (akun lokal + anggota Bridge) dan kartu akun.
    fun launchPhotoPicker() {
        photoPicker.launch(
            PickVisualMediaRequest(
                ActivityResultContracts.PickVisualMedia.ImageOnly
            )
        )
    }
    val activeCount = remember(accounts) { accounts.count { it.status == AccountStatus.ACTIVE } }
    
    // v1.9.179: multi-select Chat pribadi buat broadcast + tab Grup.
    val pinContext = androidx.compose.ui.platform.LocalContext.current
    var pinnedPrivateKeys by remember {
        mutableStateOf(
            pinContext.getSharedPreferences("muse_multi_private_pins", android.content.Context.MODE_PRIVATE)
                .getStringSet("keys", emptySet())?.toSet() ?: emptySet()
        )
    }
    fun savePinnedPrivateKeys(keys: Set<String>) {
        pinnedPrivateKeys = keys
        pinContext.getSharedPreferences("muse_multi_private_pins", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("keys", keys).apply()
    }
    var privateSelectMode by remember { mutableStateOf(false) }
    var selectedPrivateKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var broadcastText by remember { mutableStateOf("") }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var groupMenuTarget by remember { mutableStateOf<LocalGroup?>(null) }
    var groupEditTarget by remember { mutableStateOf<LocalGroup?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }
    fun exitPrivateSelect() {
        privateSelectMode = false
        selectedPrivateKeys = emptySet()
        broadcastText = ""
    }
    val maxOpens = remember(accounts) { accounts.maxOfOrNull { it.openCount }?.coerceAtLeast(1) ?: 1 }
    // Mused v0.1.1: cari + filter gaya simulasi Akun (Semua / Sesi
    // aktif / Kuota ≥90% / Perlu login) + detail sheet akun.
    var akunQuery by remember { mutableStateOf("") }
    var simFilter by remember { mutableStateOf("all") }
    var sheetAccount by remember { mutableStateOf<MuseAccount?>(null) }

    val filteredAccounts = remember(accounts, selectedFilter) {
        when (selectedFilter) {
            AccountFilter.ALL -> accounts
            AccountFilter.PRIVATE_CHAT -> accounts.filter { it.status == AccountStatus.ACTIVE }
            AccountFilter.PROJECT -> emptyList()
        }
    }

    // v1.9.42: susun ulang kartu profil — tekan lama kartu sampai
    // bergoyang, lalu geser ke posisi yang dimau (Yagi: "tekan lama
    // bergoyang geser untuk menyesuaikan lokasi / mengurut").
    // Mused v0.1.1: daftar Akun satu kolom gaya simulasi (dulu grid
    // kartu 1/2/3 kolom) — state list untuk reorder baris.
    val gridState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    var reordering by remember { mutableStateOf(false) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val displayAccounts = remember { mutableStateListOf<MuseAccount>() }
    LaunchedEffect(filteredAccounts) {
        if (draggingId == null) {
            displayAccounts.clear()
            displayAccounts.addAll(filteredAccounts)
        }
    }
    // Mused v0.1.1: daftar tampil = displayAccounts + filter simulasi.
    val shownAccounts = remember(displayAccounts.toList(), akunQuery, simFilter, selectedFilter) {
        if (selectedFilter != AccountFilter.ALL) displayAccounts
        else displayAccounts.filter { account ->
            val q = akunQuery.trim()
            val matchQuery = q.isEmpty() || account.label.contains(q, ignoreCase = true)
            val matchFilter = when (simFilter) {
                "active" -> !account.sessionExpired
                "hot" -> (account.usageQuota?.weeklyUsedPercent ?: 0) >= 90
                "relogin" -> account.sessionExpired
                else -> true
            }
            matchQuery && matchFilter
        }
    }
    val wiggleTransition = rememberInfiniteTransition(label = "wiggle")
    val wiggleAngle by wiggleTransition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wiggleAngle"
    )
    fun finishDrag() {
        val wasDragging = draggingId != null
        draggingId = null
        dragOffset = Offset.Zero
        if (wasDragging && displayAccounts.map { it.id } != filteredAccounts.map { it.id }) {
            onReorderAccounts(displayAccounts.toList())
        }
    }
    // Cari slot tujuan dari titik tengah kartu yang diseret: tukar saat
    // titik tengah masuk ke batas kartu lain, atau sudah lebih dekat ke
    // tengah kartu lain daripada ke tengahnya sendiri (aturan setengah
    // jalan — geseran kecil tidak memicu tukar).
    fun dropTarget(): Int? {
        val id = draggingId ?: return null
        val layoutInfo = gridState.layoutInfo
        val dragged = layoutInfo.visibleItemsInfo.firstOrNull { it.key == id } ?: return null
        val draggedCenter = Offset(
            x = dragged.offset.x + dragged.size.width / 2f + dragOffset.x,
            y = dragged.offset.y + dragged.size.height / 2f + dragOffset.y
        )
        val currentIndex = displayAccounts.indexOfFirst { it.id == id }
        if (currentIndex < 0) return null
        val candidates = layoutInfo.visibleItemsInfo.filter {
            val key = it.key as? String ?: return@filter false
            key != id && displayAccounts.any { acc -> acc.id == key }
        }
        if (candidates.isEmpty()) return null
        val hit = candidates.firstOrNull { item ->
            draggedCenter.x in item.offset.x.toFloat()..(item.offset.x + item.size.width).toFloat() &&
                draggedCenter.y in item.offset.y.toFloat()..(item.offset.y + item.size.height).toFloat()
        } ?: candidates.minByOrNull { item ->
            val cx = item.offset.x + item.size.width / 2f
            val cy = item.offset.y + item.size.height / 2f
            (draggedCenter.x - cx) * (draggedCenter.x - cx) + (draggedCenter.y - cy) * (draggedCenter.y - cy)
        }?.takeIf { item ->
            val cx = item.offset.x + item.size.width / 2f
            val cy = item.offset.y + item.size.height / 2f
            val candidateDistSq = (draggedCenter.x - cx) * (draggedCenter.x - cx) + (draggedCenter.y - cy) * (draggedCenter.y - cy)
            val selfDistSq = dragOffset.x * dragOffset.x + dragOffset.y * dragOffset.y
            candidateDistSq < selfDistSq
        } ?: return null
        val target = displayAccounts.indexOfFirst { it.id == hit.key }
        return if (target >= 0 && target != currentIndex) target else null
    }

    // Mused v0.1.1: satu kolom daftar tanpa kartu gaya simulasi
    // (dulu grid kartu Card 1/2/3) — padding bawah 118dp supaya
    // nav orb melayang tidak menutupi baris terakhir.
    LazyColumn(
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 10.dp,
            bottom = 118.dp
        )
    ) {
        // Mused v0.1.1: header editorial simulasi Akun.
        item(key = "accounts_header", contentType = "header") {
            NocturneHeader(
                kicker = "DAFTAR AKUN",
                titleFirst = "Semua ",
                titleGold = "Muse",
                titleRest = "",
                rightText = "${accounts.size}"
            )
        }

        // Mused v0.1.1: filter gaya simulasi — pil mode (Chat pribadi /
        // Grup / Semua) + search pill + chip Semua / Sesi aktif /
        // Kuota ≥90% / Perlu login. Fungsi mode lama tetap.
        item(key = "filter_section", contentType = "filter_section") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DarkPillFilterDock(
                    selectedFilter = selectedFilter,
                    allCount = accounts.size,
                    activeCount = activeCount,
                    projectCount = projectCount,
                    onFilterSelected = onFilterSelected
                )

                if (selectedFilter == AccountFilter.ALL) {
                    NocturneSearchPill(
                        query = akunQuery,
                        onQueryChange = { akunQuery = it },
                        placeholder = "Cari nama akun…"
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        listOf(
                            "all" to "Semua",
                            "active" to "Sesi aktif",
                            "hot" to "Kuota ≥90%",
                            "relogin" to "Perlu login"
                        ).forEach { (id, label) ->
                            NocturneFilterChip(
                                label = label,
                                selected = simFilter == id,
                                onClick = { simFilter = id }
                            )
                        }
                    }
                }

                if (reordering) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Geser baris untuk mengurutkan",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MuseColors.TextSecondary
                        )
                        Surface(
                            onClick = { reordering = false },
                            shape = CircleShape,
                            color = MuseColors.Teal
                        ) {
                            Text(
                                text = "Selesai",
                                style = MaterialTheme.typography.labelMedium,
                                color = MuseColors.OnTeal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (selectedFilter == AccountFilter.PROJECT) {
            // v1.9.179: tab "Grup" — daftar grup seperti halaman Grup,
            // bukan form Buat grup Project.
            item(key = "group_tab_header", contentType = "group_tab_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Grup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MuseColors.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onCreateBertigaGroup,
                        shape = RoundedCornerShape(18.dp),
                        color = MuseColors.CanvasBg,
                        border = BorderStroke(2.dp, MuseColors.Teal),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Bertiga",
                                tint = MuseColors.Teal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Bertiga",
                                color = MuseColors.TealInk,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                    Surface(
                        onClick = { showCreateGroup = true },
                        shape = RoundedCornerShape(18.dp),
                        color = MuseColors.Teal,
                        border = BorderStroke(2.dp, MuseColors.OnTeal),
                        shadowElevation = 4.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Buat Grup",
                                tint = MuseColors.OnTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Buat Grup",
                                color = MuseColors.OnTeal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                    }
                }
            }
            val tabGroups = groups.filter { it.privateAccountId == null }
            if (tabGroups.isEmpty()) {
                item(key = "group_tab_empty", contentType = "group_tab_empty") {
                    Text(
                        text = "Belum ada grup. Tekan Buat Grup, beri nama, lalu pilih akun anggotanya.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuseColors.TextSecondary
                    )
                }
            } else {
                items(items = tabGroups, key = { it.id }, contentType = { "group_tab_card" }) { group ->
                    GroupCard(
                        group = group,
                        members = accounts.filter { it.id in group.memberIds },
                        lastMessage = groupMessages.lastOrNull { it.groupId == group.id },
                        onClick = { onOpenGroup(group) },
                        menuExpanded = groupMenuTarget?.id == group.id,
                        onToggleMenu = {
                            groupMenuTarget = if (groupMenuTarget?.id == group.id) null else group
                        },
                        onPinClick = { onToggleGroupPin(group) },
                        onEditClick = { groupEditTarget = group }
                    )
                }
            }
        } else if ((if (selectedFilter == AccountFilter.ALL) shownAccounts else filteredAccounts).isEmpty() &&
            !(selectedFilter == AccountFilter.PRIVATE_CHAT &&
                groups.any { it.privateAccountId?.startsWith("bridge:") == true })
        ) {
            // Mused v0.1.1: empty state tanpa kartu, gaya simulasi.
            item(key = "empty_state", contentType = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Tidak ada akun yang cocok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuseColors.TextSecondary
                    )
                    if (selectedFilter == AccountFilter.ALL) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "＋ Tambah akun",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MuseColors.Teal,
                            modifier = Modifier.clickable { onAddAccountClick() }
                        )
                    }
                }
            }
        } else if (selectedFilter == AccountFilter.PRIVATE_CHAT) {
            // v1.9.179: daftar Chat pribadi satu daftar (akun lokal +
            // anggota Bridge), yang di-pin di atas, bisa multi-select
            // buat broadcast: klik tahan masuk mode pilih.
            val privateEntries = run {
                val accountEntries = displayAccounts.map { account ->
                    Triple("acc:${account.id}", account as MuseAccount?, null as LocalGroup?)
                }
                val bridgeEntries = groups
                    .filter { it.privateAccountId?.startsWith("bridge:") == true }
                    .map { group -> Triple("grp:${group.id}", null as MuseAccount?, group as LocalGroup?) }
                (accountEntries + bridgeEntries)
                    .sortedByDescending { it.first in pinnedPrivateKeys }
            }
            if (privateSelectMode) {
                item(key = "private_select_panel", contentType = "private_select_panel") {
                    Surface(shape = RoundedCornerShape(16.dp), color = MuseColors.SurfaceWhite, border = BorderStroke(1.dp, MuseColors.BorderSubtle), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${selectedPrivateKeys.size} dipilih",
                                    color = MuseColors.TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { selectedPrivateKeys = privateEntries.map { it.first }.toSet() },
                                        shape = CircleShape, color = MuseColors.Teal
                                    ) {
                                        Text("Pilih semua", color = MuseColors.OnTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    }
                                    Surface(
                                        onClick = { exitPrivateSelect() },
                                        shape = CircleShape, color = MuseColors.CanvasBg,
                                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                                    ) {
                                        Text("Batal", color = MuseColors.TealInk, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val anySelected = selectedPrivateKeys.isNotEmpty()
                                Surface(
                                    onClick = {
                                        if (anySelected) {
                                            val allPinned = selectedPrivateKeys.all { it in pinnedPrivateKeys }
                                            savePinnedPrivateKeys(
                                                if (allPinned) pinnedPrivateKeys - selectedPrivateKeys
                                                else pinnedPrivateKeys + selectedPrivateKeys
                                            )
                                        }
                                    },
                                    shape = CircleShape,
                                    color = if (anySelected) MuseColors.Teal else MuseColors.CanvasBg,
                                    border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                                ) {
                                    Text("Pin", color = if (anySelected) MuseColors.OnTeal else MuseColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                                }
                                val singleEntry = privateEntries.firstOrNull { it.first in selectedPrivateKeys }
                                    .takeIf { selectedPrivateKeys.size == 1 }
                                Surface(
                                    onClick = {
                                        val entry = singleEntry ?: return@Surface
                                        val account = entry.second
                                        if (account != null) {
                                            onRename(account)
                                        } else if (entry.third != null) {
                                            photoTarget = null
                                            photoSenderTarget = entry.third!!.name
                                            launchPhotoPicker()
                                        }
                                        exitPrivateSelect()
                                    },
                                    shape = CircleShape,
                                    color = if (singleEntry != null) MuseColors.Teal else MuseColors.CanvasBg,
                                    border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                                ) {
                                    Text("Edit", color = if (singleEntry != null) MuseColors.OnTeal else MuseColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                                }
                                Surface(
                                    onClick = { if (anySelected) confirmDeleteSelected = true },
                                    shape = CircleShape,
                                    color = if (anySelected) MuseColors.DangerRed else MuseColors.CanvasBg,
                                    border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                                ) {
                                    Text("Hapus", color = if (anySelected) Color.White else MuseColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = MuseColors.CanvasBg,
                                    border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                                ) {
                                    Text("Pesan masal", color = MuseColors.TealInk, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = broadcastText,
                                    onValueChange = { broadcastText = it },
                                    placeholder = { Text("Kotak pesan masal…") },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(24.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MuseColors.Teal,
                                        unfocusedBorderColor = MuseColors.Teal,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedTextColor = MuseColors.TextPrimary,
                                        unfocusedTextColor = MuseColors.TextPrimary,
                                        cursorColor = MuseColors.Teal
                                    )
                                )
                                val canSend = broadcastText.isNotBlank() && selectedPrivateKeys.isNotEmpty()
                                Surface(
                                    onClick = {
                                        if (!canSend) return@Surface
                                        val count = selectedPrivateKeys.size
                                        onBroadcastPrivate(selectedPrivateKeys.toList(), broadcastText.trim())
                                        Toast.makeText(pinContext, "Pesan masal dikirim ke $count chat", Toast.LENGTH_SHORT).show()
                                        exitPrivateSelect()
                                    },
                                    shape = CircleShape,
                                    color = if (canSend) MuseColors.Teal else MuseColors.CanvasBg,
                                    border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                                ) {
                                    Text("Kirim", color = if (canSend) MuseColors.OnTeal else MuseColors.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                                }
                            }
                        }
                    }
                }
            }
            items(items = privateEntries, key = { it.first }, contentType = { "private_chat_row" }) { entry ->
                val key = entry.first
                val account = entry.second
                val privateGroup = entry.third
                val name = account?.label ?: privateGroup?.name.orEmpty()
                val last = groupMessages.lastOrNull {
                    it.groupId == if (account != null) "private_${account.id}" else privateGroup?.id
                }
                val selected = key in selectedPrivateKeys
                // Mused v0.1.1: baris chat pribadi tanpa kartu.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) MuseColors.Teal.copy(alpha = 0.08f) else Color.Transparent
                        )
                        .combinedClickable(
                            onClick = {
                                if (privateSelectMode) {
                                    selectedPrivateKeys =
                                        if (selected) selectedPrivateKeys - key
                                        else selectedPrivateKeys + key
                                } else if (account != null) {
                                    onOpenPrivateChat(account)
                                } else if (privateGroup != null) {
                                    onOpenPrivateGroup(privateGroup)
                                }
                            },
                            onLongClick = {
                                if (!privateSelectMode) {
                                    privateSelectMode = true
                                    selectedPrivateKeys = setOf(key)
                                }
                            }
                        )
                ) {
                    Row(modifier = Modifier.padding(horizontal = 2.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccountAvatar(
                            account = account, label = name, size = 40.dp,
                            ringColor = account?.accentColor ?: MuseColors.Teal,
                            uriOverride = com.mused.multi.ProfilePhotoStore.get(pinContext, name)
                                ?: account?.detectedName?.let { detected ->
                                    com.mused.multi.ProfilePhotoStore.get(pinContext, detected)
                                }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (key in pinnedPrivateKeys) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Disematkan",
                                        tint = MuseColors.Teal,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(name, color = MuseColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                last?.text?.ifBlank { account?.lastMessagePreview ?: "Chat pribadi via Bridge" }
                                    ?: account?.lastMessagePreview?.ifBlank { "Ketuk untuk membuka chat pribadi" }
                                    ?: "Chat pribadi via Bridge",
                                color = MuseColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text((last?.epochMs ?: account?.lastOpenedEpochMs ?: 0L).takeIf { it > 0 }?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)) } ?: "", color = MuseColors.TextSecondary, fontSize = 11.sp)
                            if ((account?.unreadCount ?: 0) > 0) {
                                Surface(shape = CircleShape, color = MuseColors.Teal) {
                                    Text("${account!!.unreadCount}", color = MuseColors.OnTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                }
                            }
                        }
                        if (privateSelectMode) {
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MuseColors.Teal else Color.Transparent,
                                border = BorderStroke(1.5.dp, if (selected) MuseColors.Teal else MuseColors.BorderSubtle),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Terpilih",
                                            tint = MuseColors.OnTeal,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            PrivateChatPhotoMenu(
                                label = name,
                                onChangePhoto = {
                                    photoTarget = account
                                    photoSenderTarget = if (account == null) name else null
                                    launchPhotoPicker()
                                }
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.06f))
                    )
                }
            }
        } else {
            items(
                items = shownAccounts,
                key = { it.id },
                contentType = { "account_row" }
            ) { account ->
                val isDragging = draggingId == account.id
                Box(
                    modifier = Modifier
                        .then(if (isDragging) Modifier else Modifier.animateItemPlacement())
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationX = if (isDragging) dragOffset.x else 0f
                            translationY = if (isDragging) dragOffset.y else 0f
                            rotationZ = if (reordering && !isDragging) wiggleAngle else 0f
                            scaleX = if (isDragging) 1.05f else 1f
                            scaleY = if (isDragging) 1.05f else 1f
                        }
                        .pointerInput(account.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    if (!reordering) reordering = true
                                    draggingId = account.id
                                    dragOffset = Offset.Zero
                                },
                                onDragEnd = { finishDrag() },
                                onDragCancel = { finishDrag() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffset += dragAmount
                                    val currentIndex = displayAccounts.indexOfFirst { it.id == account.id }
                                    if (currentIndex < 0) return@detectDragGesturesAfterLongPress
                                    val target = dropTarget()
                                    if (target != null && target != currentIndex) {
                                        val draggedInfo = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == account.id }
                                        val targetInfo = gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == displayAccounts[target].id }
                                        val item = displayAccounts.removeAt(currentIndex)
                                        displayAccounts.add(target, item)
                                        if (draggedInfo != null && targetInfo != null) {
                                            dragOffset -= Offset(
                                                x = (targetInfo.offset.x - draggedInfo.offset.x).toFloat(),
                                                y = (targetInfo.offset.y - draggedInfo.offset.y).toFloat()
                                            )
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    // Mused v0.1.1: baris tanpa kartu gaya simulasi —
                    // ketuk = detail sheet, ⋮ / tahan lama = menu akun.
                    NocturneAccountListRow(
                        account = account,
                        isWarmInRam = account.id in warmAccountIds,
                        hasSavedCookie = account.id in cookieAccountIds,
                        onTap = {
                            if (reordering) reordering = false else sheetAccount = account
                        },
                        onRename = { onRename(account) },
                        onKasihTitel = { onKasihTitel(account) },
                        onReset = { onReset(account) },
                        onDelete = { onDelete(account) },
                        onChangePhoto = {
                            photoTarget = account
                            photoSenderTarget = null
                            launchPhotoPicker()
                        }
                    )
                }
            }
        }
    }
    // v1.9.179: dialog tab Grup + konfirmasi hapus multi-select.
    if (showCreateGroup) {
        CreateGroupDialog(
            accounts = accounts,
            onDismiss = { showCreateGroup = false },
            onCreate = { name, memberIds ->
                onCreateGroup(name, memberIds)
                showCreateGroup = false
            }
        )
    }
    groupEditTarget?.let { target ->
        CreateGroupDialog(
            accounts = accounts,
            onDismiss = { groupEditTarget = null },
            onCreate = { name, memberIds ->
                onUpdateGroup(target, name, memberIds)
                groupEditTarget = null
            },
            initialName = target.name,
            initialSelectedIds = target.memberIds.toSet(),
            dialogTitle = "Edit Grup",
            confirmLabel = "Simpan"
        )
    }
    if (confirmDeleteSelected) {
        val selectedAccounts = accounts.filter { "acc:${it.id}" in selectedPrivateKeys }
        val selectedBridgeGroups = groups.filter { "grp:${it.id}" in selectedPrivateKeys }
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("Hapus ${selectedPrivateKeys.size} chat terpilih?") },
            text = {
                Text(
                    buildString {
                        if (selectedAccounts.isNotEmpty()) {
                            append("${selectedAccounts.size} akun lokal (${selectedAccounts.joinToString { it.label }}) dihapus permanen beserta data sesinya. ")
                        }
                        if (selectedBridgeGroups.isNotEmpty()) {
                            append("${selectedBridgeGroups.size} chat Bridge (${selectedBridgeGroups.joinToString { it.name }}) dihapus beserta riwayat pesannya.")
                        }
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (selectedAccounts.isNotEmpty()) onDeleteAccounts(selectedAccounts)
                    selectedBridgeGroups.forEach { onDeleteGroup(it) }
                    savePinnedPrivateKeys(pinnedPrivateKeys - selectedPrivateKeys)
                    confirmDeleteSelected = false
                    exitPrivateSelect()
                }) { Text("Hapus", color = MuseColors.DangerRed, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) { Text("Batal") }
            }
        )
    }

    // Mused v0.1.1: detail sheet simulasi dari baris akun.
    sheetAccount?.let { account ->
        NocturneAccountSheet(
            account = account,
            onDismiss = { sheetAccount = null },
            onOpenAccount = onOpenAccount
        )
    }

}

@Composable
private fun MobileFloatingNavDock(
    selectedTab: HomeTab,
    accountsCount: Int,
    groupsCount: Int,
    warmCount: Int,
    museOnline: Boolean?,
    onTabSelected: (HomeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    // Mused v0.1.0: nav orb melayang gaya Nocturne — Grup jadi orb emas
    // di tengah, terangkat di atas bar; 4 tab lain di dalam bar.
    Box(modifier = modifier.height(74.dp)) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            color = MuseColors.SurfaceWhite,
            border = BorderStroke(1.dp, MuseColors.Teal.copy(alpha = 0.28f)),
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(HomeTab.HOME, HomeTab.ACCOUNTS, HomeTab.MONITOR, HomeTab.SESSIONS)
                    .forEachIndexed { index, tab ->
                        if (index == 2) {
                            Spacer(modifier = Modifier.width(56.dp))
                        }
                        val selected = tab == selectedTab
                        val (icon, badgeText) = when (tab) {
                            HomeTab.HOME -> Icons.Rounded.Home to null
                            HomeTab.ACCOUNTS -> Icons.Rounded.Group to "$accountsCount"
                            HomeTab.MONITOR -> Icons.Rounded.QueryStats to when (museOnline) {
                                true -> "OK"
                                false -> "!"
                                null -> null
                            }
                            HomeTab.SESSIONS -> Icons.Rounded.Memory to if (warmCount > 0) "$warmCount" else null
                            HomeTab.GROUPS -> Icons.Rounded.Forum to null
                        }
                        MobileNavDockItem(
                            label = tab.label,
                            icon = icon,
                            badge = badgeText,
                            selected = selected,
                            onClick = { onTabSelected(tab) },
                            modifier = Modifier.weight(1f)
                        )
                    }
            }
        }
        // Orb Grup emas di tengah, terangkat.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(56.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF3D6),
                            MuseColors.Teal,
                            Color(0xFF8A6F3C)
                        )
                    )
                )
                .border(3.dp, MuseColors.SurfaceWhite, CircleShape)
                .clickable { onTabSelected(HomeTab.GROUPS) },
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = "Grup",
                    tint = Color(0xFF1A150D),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "GRUP",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color(0xFF1A150D)
                )
            }
        }
    }
}

@Composable
private fun MobileNavDockItem(
    label: String,
    icon: ImageVector,
    badge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // v1.9.57: tab yang dipilih jadi pil warna tema (ikon+teks gelap);
    // yang tidak dipilih pilnya warna background utama (CanvasBg) dengan
    // ikon+teks terang — bukan transparan/tosca.
    // v1.9.75: ikon+teks tab yang tidak dipilih ikut warna tema
    // (TealInk) — Yagi: "warna text dan icon mengikuti tema".
    val contentColor = if (selected) MuseColors.OnPill else MuseColors.TealInk
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(if (selected) MuseColors.Pill else MuseColors.CanvasBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp)
                )
                if (badge != null) {
                    Box(
                        modifier = Modifier
                            .offset(x = 10.dp, y = (-4).dp)
                            .clip(CircleShape)
                            // v1.9.69: badge nav ikut warna tema (dulu kuning).
                            .background(if (selected) MuseColors.OnPill else MuseColors.Teal)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 9.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            // v1.9.75: angka badge nav terpilih ikut
                            // warna tema (TealInk), bukan putih Ink.
                            color = if (selected) MuseColors.TealInk else MuseColors.OnTeal,
                            maxLines = 1
                        )
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold
                ),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun MonitorHeaderBlock(
    eyebrow: String,
    title: String,
    telemetry: HomeTelemetry,
    onRefresh: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 0.7.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                // v1.9.29: label eyebrow (CONSOLE/TELEMETRY/RUNTIME)
                // kuning atas permintaan Yagi.
                // v1.9.69: ikut warna tema (Yagi) — TealInk, tinta
                // terang turunan aksen, tetap kebaca di semua tema.
                color = MuseColors.TealInk
            )
            Surface(
                shape = CircleShape,
                // v1.9.69: pil LIVE ikut warna tema (dulu kuning).
                color = MuseColors.TealSoft
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer { alpha = pulseAlpha }
                            .clip(CircleShape)
                            .background(MuseColors.TealDeep)
                    )
                    Text(
                        text = if (telemetry.isProbing) "SYNC..." else "LIVE • ${telemetry.lastUpdatedText}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MuseColors.TealInk,
                        maxLines = 1
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            // v1.9.160: header kembali aksen terang tema,
            // ukuran ringkas v1.9.159 dipertahankan.
            color = MuseColors.Teal,
            modifier = Modifier.fillMaxWidth()
        ) {
            // v1.9.22: isi header (logo + judul + refresh) diratakan ke
            // tengah-tengah kartu — sebelumnya barisnya nempel di atas karena
            // tinggi Box mengikuti cakram kuning 96dp, menyisakan ruang
            // kosong di bawah. Cakramnya sendiri tetap di pojok (align
            // TopEnd), hanya baris konten yang di-center.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                // v1.9.78: motif header (gambar Yagi, putih transparan)
                // di atas warna aksen banner — warna tema tetap keliatan.
                Image(
                    painter = painterResource(R.drawable.header_motif),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // v1.9.33: logo header ganti ke logo cakram
                    // (M tosca di lingkaran navy, ic_muse_logo — sama
                    // dengan avatar/launcher); ukuran 48dp, presisi
                    // sama dengan tombol refresh kuning (lingkaran
                    // 48dp). Logo ini solid (bukan transparan), jadi
                    // langsung dipakai apa adanya.
                    Image(
                        painter = painterResource(R.drawable.ic_muse_logo),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        contentScale = ContentScale.Fit
                    )

                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MuseColors.CanvasBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val (statusBg, statusTextColor, statusText) = when {
                            telemetry.isProbing -> Triple(MuseColors.YellowSoft, MuseColors.YellowInk, "Uji")
                            // v1.9.73: pil Online/Offline jadi gelap
                            // (OnTeal) + teks terang (TealInk) — latar
                            // warna pil ngga keliatan di atas banner
                            // aksen (Ungu: pil lavender ≈ banner).
                            telemetry.museOnline == true -> Triple(MuseColors.OnTeal, MuseColors.TealInk, "Online")
                            telemetry.museOnline == false -> Triple(MuseColors.OnTeal, MuseColors.TealInk, "Offline")
                            else -> Triple(MuseColors.SurfaceSand, MuseColors.Ink, "Siap")
                        }
                        Surface(
                            shape = CircleShape,
                            color = statusBg
                        ) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium,
                                color = statusTextColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onRefresh,
                        shape = CircleShape,
                        color = MuseColors.OnTeal,
                        border = BorderStroke(2.dp, MuseColors.Teal)
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Segarkan telemetri",
                                tint = MuseColors.Teal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DarkPillFilterDock(
    selectedFilter: AccountFilter,
    allCount: Int,
    activeCount: Int,
    projectCount: Int,
    onFilterSelected: (AccountFilter) -> Unit
) {
    // Mused v0.1.1: pil mode gaya simulasi — transparan + border
    // emas, yang dipilih latar emas.
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccountFilter.entries.forEach { filter ->
                val selected = filter == selectedFilter
                val count = when (filter) {
                    AccountFilter.ALL -> allCount
                    AccountFilter.PRIVATE_CHAT -> activeCount
                    AccountFilter.PROJECT -> projectCount
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (selected) MuseColors.Pill else Color.Transparent)
                        .border(
                            1.dp,
                            if (selected) MuseColors.Pill else MuseColors.Teal.copy(alpha = 0.16f),
                            CircleShape
                        )
                        .clickable { onFilterSelected(filter) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = if (selected) MuseColors.OnPill else MuseColors.TealInk,
                            maxLines = 1
                        )
                        Surface(
                            shape = CircleShape,
                            // v1.9.57: badge di pil tema jadi gelap
                            // (angka warna pil); di pil gelap jadi warna
                            // aksen (angka warna lawan aksen) supaya
                            // tetap kebaca.
                            // v1.9.69: badge pil gelap ikut warna tema
                            // (dulu kuning).
                            color = if (selected) MuseColors.OnPill else MuseColors.Teal
                        ) {
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                // v1.9.75: angka badge terpilih ikut warna
                                // tema (TealInk), bukan putih Ink.
                                color = if (selected) MuseColors.TealInk else MuseColors.OnTeal,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountProfileCard(
    layout: CardStyle = CardStyle.CARD2,
    account: MuseAccount,
    isWarmInRam: Boolean,
    hasSavedCookie: Boolean,
    maxOpens: Int,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onKasihTitel: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onChangePhoto: () -> Unit = {}
) {
    // v1.9.144: Card 3 kotak kecil ringkas. v1.9.145: rincian tetap
    // tampil di Card 3 (@Paduka: "Di 3 rincian ngga muncul"), diringkas.
    // Card 1/2 kartu penuh seperti biasa.
    if (layout == CardStyle.CARD3) {
        CompactAccountProfileCard(
            account = account,
            isWarmInRam = isWarmInRam,
            hasSavedCookie = hasSavedCookie,
            onOpen = onOpen,
            onRename = onRename,
            onKasihTitel = onKasihTitel,
            onReset = onReset,
            onDelete = onDelete,
            onChangePhoto = onChangePhoto
        )
        return
    }
    var menuExpanded by remember { mutableStateOf(false) }
    val usageRatio = (account.openCount.toFloat() / maxOpens.coerceAtLeast(1)).coerceIn(0.06f, 1f)

    BentoCard(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        containerColor = Color.Transparent,
        borderColor = Color.Transparent,
        borderWidth = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().fillMaxHeight()
    ) {
        Column(modifier = Modifier.fillMaxHeight()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 15.dp, end = 6.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    AccountAvatar(
                        account = account,
                        label = account.label,
                        size = 48.dp,
                        ringColor = account.accentColor,
                        shape = RoundedCornerShape(16.dp)
                    )
                    if (isWarmInRam) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(MuseColors.SurfaceWhite)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(MuseColors.Teal)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = account.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        // v1.9.75: nama akun ikut warna tema (TealInk).
                        color = MuseColors.TealInk,
                        // v1.9.147: teks tidak terpotong, boleh wrap.
                        maxLines = 2
                    )

                    account.detectedName?.takeIf { it.isNotBlank() }?.let { detected ->
                        Text(
                            text = "Sebagai: $detected",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MuseColors.TealInk,
                            // v1.9.68: balik 1 baris (Yagi: "1 baris ajh").
                            // Label "Sebagai:" lebih pendek dari
                            // "Terdeteksi:", jadi nama seperti Eosxda
                            // v1.9.147: boleh wrap 2 baris, tidak terpotong.
                            maxLines = 2
                        )
                    }
                }

                AccountCardMenu(
                    account = account,
                    expanded = menuExpanded,
                    onExpand = { menuExpanded = true },
                    onDismiss = { menuExpanded = false },
                    onRename = onRename,
                    onKasihTitel = onKasihTitel,
                    onReset = onReset,
                    onDelete = onDelete,
                    onChangePhoto = onChangePhoto
                )
            }

            // v1.9.130: "muse.ai" di bawah "Sebagai: ...", tepat di atas
            // baris chip Sesi Aktif/VM unknown.
            Text(
                text = "muse.ai",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = MuseColors.TextMuted,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 6.dp)
            )

            // v1.9.21: chip status pindah ke lebar penuh kartu — di kolom nama
            // yang sempit (avatar 48dp + menu ⋮), "VM unknown" dan
            // "Cookie Tersimpan" terpotong ("VM unknow" / "Cookie Tersim").
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                StatusBadge(status = account.status)

                if (account.unreadCount > 0) {
                    CompactTagPill(
                        text = "✉ ${account.unreadCount} pesan",
                        bg = MuseColors.PinkBg,
                        fg = MuseColors.PinkDeep
                    )
                }

                if (account.pendingApprovalsCount > 0) {
                    CompactTagPill(
                        text = "${account.pendingApprovalsCount} approval",
                        bg = MuseColors.YellowBg,
                        fg = MuseColors.YellowInk
                    )
                }

                VmStatePill(
                    vmState = account.vmState,
                    sessionExpired = account.sessionExpired
                )

                if (hasSavedCookie) {
                    CompactTagPill(
                        text = "Cookie Tersimpan",
                        bg = MuseColors.LavenderBg,
                        fg = MuseColors.LavenderDeep
                    )
                }

                if (isWarmInRam) {
                    CompactTagPill(
                        text = "RAM Aktif",
                        bg = MuseColors.TealSoft,
                        fg = MuseColors.TealInk
                    )
                }
            }

            account.usageQuota?.let { quota ->
                AccountUsageQuotaSection(
                    quota = quota,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 8.dp)
                )
            }

            // v1.9.21: Spacer mendorong baris Buka + bar pemakaian ke bawah
            // kartu, jadi semua kartu sebaris tingginya sama dan tombolnya
            // sejajar.
            Spacer(modifier = Modifier.weight(1f))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MuseColors.CanvasBg.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        // v1.9.130: "Nx dibuka" + durasi satu baris sejajar.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${account.openCount}x dibuka",
                                style = MaterialTheme.typography.labelMedium,
                                // v1.9.75: meta "Nx dibuka" ikut warna tema.
                                color = MuseColors.TealInk,
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MuseColors.TextMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = formatCompactDuration(account.totalSessionSeconds),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MuseColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }

                        Text(
                            // v1.9.21: awalan "Dibuka " dibuang (baris di atasnya
                            // sudah "Nx dibuka") dan boleh 2 baris supaya tidak
                            // terpotong di tengah kata ("Dibuka 0...").
                            text = if (account.lastOpenedEpochMs > 0L) {
                                SimpleDateFormat("dd-MM-yyyy, HH:mm", Locale("id", "ID"))
                                    .format(Date(account.lastOpenedEpochMs))
                            } else {
                                account.lastOpenedText.removePrefix("Dibuka ")
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = MuseColors.TextMuted,
                            maxLines = 2
                        )
                    }

                    Surface(
                        onClick = onOpen,
                        shape = CircleShape,
                        // v1.9.147: tombol Buka semua sama ikut tema.
                        color = MuseColors.Teal
                    ) {
                        Row(
                            modifier = Modifier
                                .height(28.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Buka",
                                style = MaterialTheme.typography.labelMedium,
                                color = MuseColors.OnTeal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(MuseColors.SurfaceSand)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (account.openCount > 0) usageRatio else 0f)
                        .fillMaxHeight()
                        .background(account.accentColor)
                )
            }
        }
    }
}



// v1.9.144: Card 3 — kotak kecil 3 kolom. v1.9.145: rincian tetap
// tampil (@Paduka: "Di 3 rincian ngga muncul"). v1.9.146: @Paduka
// "Ketinggian" + "Kubus" — kartu persegi (tinggi = lebar kotak),
// rincian dirapatkan supaya muat di dalam kubus.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactAccountProfileCard(
    account: MuseAccount,
    isWarmInRam: Boolean,
    hasSavedCookie: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onKasihTitel: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onChangePhoto: () -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }
    BentoCard(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color.Transparent,
        borderColor = Color.Transparent,
        borderWidth = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth().aspectRatio(1f)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    AccountAvatar(
                        account = account,
                        label = account.label,
                        size = 22.dp,
                        ringColor = account.accentColor,
                        shape = RoundedCornerShape(8.dp)
                    )
                    if (isWarmInRam) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MuseColors.SurfaceWhite)
                                .padding(1.dp)
                                .clip(CircleShape)
                                .background(MuseColors.Teal)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).padding(start = 5.dp)
                ) {
                    Text(
                        text = account.label,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 11.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MuseColors.TealInk,
                        // v1.9.147: teks tidak terpotong, boleh wrap.
                        maxLines = 2
                    )
                    val detected = account.detectedName?.takeIf { it.isNotBlank() }
                    Text(
                        text = if (detected != null) "Sebagai: $detected • muse.ai" else "muse.ai",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 7.sp, lineHeight = 8.sp),
                        color = MuseColors.TealInk,
                        // v1.9.147: subjudul wrap utuh, tidak terpotong.
                        maxLines = 2
                    )
                }
                AccountCardMenu(
                    account = account,
                    expanded = menuExpanded,
                    onExpand = { menuExpanded = true },
                    onDismiss = { menuExpanded = false },
                    onRename = onRename,
                    onKasihTitel = onKasihTitel,
                    onReset = onReset,
                    onDelete = onDelete,
                    onChangePhoto = onChangePhoto,
                    compact = true
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                StatusBadge(status = account.status, compact = true)
                if (account.unreadCount > 0) {
                    CompactTagPill(
                        text = "✉ ${account.unreadCount} pesan",
                        bg = MuseColors.PinkBg,
                        fg = MuseColors.PinkDeep,
                        compact = true
                    )
                }
                if (account.pendingApprovalsCount > 0) {
                    CompactTagPill(
                        text = "${account.pendingApprovalsCount} approval",
                        bg = MuseColors.YellowBg,
                        fg = MuseColors.YellowInk,
                        compact = true
                    )
                }
                VmStatePill(
                    vmState = account.vmState,
                    sessionExpired = account.sessionExpired,
                    compact = true
                )
                if (hasSavedCookie) {
                    CompactTagPill(
                        text = "Cookie Tersimpan",
                        bg = MuseColors.LavenderBg,
                        fg = MuseColors.LavenderDeep,
                        compact = true
                    )
                }
                if (isWarmInRam) {
                    CompactTagPill(
                        text = "RAM Aktif",
                        bg = MuseColors.TealSoft,
                        fg = MuseColors.TealInk,
                        compact = true
                    )
                }
            }
            account.usageQuota?.let { quota ->
                AccountUsageQuotaSection(
                    quota = quota,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    compact = true
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "${account.openCount}x dibuka",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 8.sp, lineHeight = 9.sp),
                    color = MuseColors.TextSecondary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    onClick = onOpen,
                    shape = CircleShape,
                    // v1.9.147: tombol Buka semua sama ikut tema.
                    // v1.9.159: dikecilin, tanpa simbol panah.
                    color = MuseColors.Teal
                ) {
                    Row(
                        modifier = Modifier.height(18.dp).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Buka",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 10.sp, lineHeight = 11.sp),
                            color = MuseColors.OnTeal,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateChatPhotoMenu(
    label: String,
    onChangePhoto: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Menu $label",
                tint = MuseColors.TealInk
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MuseColors.SurfaceWhite
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        "Ganti foto profil",
                        color = MuseColors.TealInk,
                        fontWeight = FontWeight.Bold
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = MuseColors.TealInk
                    )
                },
                onClick = {
                    expanded = false
                    onChangePhoto()
                }
            )
        }
    }
}

@Composable
private fun AccountCardMenu(
    account: MuseAccount,
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onKasihTitel: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onChangePhoto: () -> Unit = {},
    compact: Boolean = false
) {
    Box {
        IconButton(
            onClick = { onExpand() },
            modifier = if (compact) Modifier.size(22.dp) else Modifier
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Opsi akun ${account.label}",
                tint = MuseColors.TealInk,
                modifier = if (compact) Modifier.size(16.dp) else Modifier
            )
        }

        // v1.9.130: menu ⋮ ikut tema + kotak opsi radius.
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(16.dp),
            containerColor = MuseColors.SurfaceWhite
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        "Ganti foto profil",
                        color = MuseColors.TealInk,
                        fontWeight = FontWeight.Bold
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = MuseColors.TealInk
                    )
                },
                onClick = {
                    onDismiss()
                    onChangePhoto()
                }
            )
            DropdownMenuItem(
                text = { Text("Ubah Nama", color = MuseColors.TealInk) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = MuseColors.TealInk
                    )
                },
                onClick = {
                    onDismiss()
                    onRename()
                }
            )
            DropdownMenuItem(
                text = { Text("Kasih titel", color = MuseColors.TealInk) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = MuseColors.TealInk
                    )
                },
                onClick = {
                    onDismiss()
                    onKasihTitel()
                }
            )
            DropdownMenuItem(
                text = { Text("Reset Sesi", color = MuseColors.TealInk) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = MuseColors.TealInk
                    )
                },
                onClick = {
                    onDismiss()
                    onReset()
                }
            )
            DropdownMenuItem(
                text = { Text("Hapus Akun", color = MuseColors.TealInk) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MuseColors.TealInk
                    )
                },
                onClick = {
                    onDismiss()
                    onDelete()
                }
            )
        }
    }
}

@Composable
private fun AccountUsageQuotaSection(
    quota: MuseUsageQuota,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(if (compact) 10.dp else 16.dp),
        color = MuseColors.TealBg.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 6.dp else 12.dp, vertical = if (compact) 3.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Kuota Token",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 8.5.sp else 12.sp),
                        color = MuseColors.TealInk
                    )
                }
                if (quota.syncedAtText.isNotEmpty() && !compact) {
                    Text(
                        text = "Sync ${quota.syncedAtText}",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                        color = MuseColors.TextMuted,
                        // v1.9.147: teks tidak terpotong, boleh wrap.
                        maxLines = 2
                    )
                }
            }
            // v1.9.147: di Card 3 teks Sync baris sendiri supaya utuh,
            // tidak terpotong di samping judul Kuota Token.
            if (compact && quota.syncedAtText.isNotEmpty()) {
                Text(
                    text = "Sync ${quota.syncedAtText}",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 6.5.sp, lineHeight = 7.sp),
                    color = MuseColors.TextMuted,
                    maxLines = 1
                )
            }

            quota.weeklyUsedPercent?.let { weeklyPct ->
                val barColor = when {
                    weeklyPct >= 90 -> MuseColors.DangerRed
                    weeklyPct >= 70 -> MuseColors.Yellow
                    else -> MuseColors.Teal
                }
                // v1.9.21: nilai dipendekkan jadi "$pct% used" saja — tambahan
                // "• Reset Batas mingguan" membuat baris terpotong di tengah
                // kata ("Reset Batas mi..."). Detail reset tetap ada di tab
                // Monitor.
                val rightLabel = "$weeklyPct% used"
                QuotaBarRow(
                    title = "Weekly",
                    valueText = rightLabel,
                    percent = weeklyPct,
                    barColor = barColor,
                    compact = compact
                )
            }

            if (quota.additionalUsedPercent != null || quota.additionalLeftText.isNotEmpty()) {
                val extraPct = quota.additionalUsedPercent ?: 0
                // v1.9.21: judul "Additional • Permanen" terlalu panjang dan
                // nilai "0% used • 0..." terpotong — dipendekkan jadi
                // "Additional" + "0% used".
                val rightLabel = "$extraPct% used"
                val title = "Additional"
                QuotaBarRow(
                    title = title,
                    valueText = rightLabel,
                    percent = extraPct,
                    barColor = MuseColors.LavenderDeep,
                    compact = compact
                )
            }
        }
    }
}

@Composable
private fun QuotaBarRow(
    title: String,
    valueText: String,
    percent: Int,
    barColor: Color,
    compact: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 4.dp)) {
        // v1.9.146: di Card 3 kubus judul+nilai satu baris rapat.
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 8.sp, lineHeight = 9.sp),
                    color = MuseColors.TealInk,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 8.sp, lineHeight = 9.sp),
                    color = MuseColors.TextSecondary,
                    maxLines = 1
                )
            }
        } else Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                    // v1.9.75: judul kuota (Weekly/Additional) ikut warna tema.
                    color = MuseColors.TealInk,
                    maxLines = 1
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                color = MuseColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 3.dp else 6.dp)
                .clip(CircleShape)
                .background(MuseColors.SurfaceWhite)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((percent.coerceIn(0, 100) / 100f).coerceAtLeast(if (percent > 0) 0.03f else 0f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun StatusBadge(status: AccountStatus, compact: Boolean = false) {
    val (bg, fg, dot) = when (status) {
        AccountStatus.ACTIVE -> Triple(MuseColors.TealBg, MuseColors.TealInk, MuseColors.Teal)
        AccountStatus.NEW -> Triple(MuseColors.YellowBg, MuseColors.YellowInk, MuseColors.Yellow)
    }
    Surface(
        shape = CircleShape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 8.dp, vertical = if (compact) 1.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 4.dp else 6.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 7.5.sp else 12.sp),
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun VmStatePill(
    vmState: String?,
    sessionExpired: Boolean,
    compact: Boolean = false
) {
    if (sessionExpired) {
        Surface(shape = CircleShape, color = MuseColors.DangerRed.copy(alpha = 0.14f)) {
            Row(
                modifier = Modifier.padding(horizontal = if (compact) 4.dp else 8.dp, vertical = if (compact) 1.dp else 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MuseColors.DangerRed)
                )
                Text(
                    text = "Sesi Kedaluwarsa",
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 7.5.sp else 12.sp),
                    color = MuseColors.DangerInk,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        return
    }

    val state = vmState?.trim()?.lowercase().orEmpty()
    // v1.9.147: @Paduka "VM unknown diisi/disembunyikan" — status
    // diketahui tampil isinya, unknown chip-nya disembunyikan.
    if (state.isEmpty() || state == "unknown") return

    val (bg, fg, dot) = when (state) {
        "live", "running", "active" -> Triple(MuseColors.TealBg, MuseColors.TealInk, MuseColors.Teal)
        "sleeping", "sleep", "idle", "paused" -> Triple(MuseColors.SurfaceSand, MuseColors.Ink, MuseColors.TextMuted)
        "error", "failed", "dead" -> Triple(MuseColors.DangerRed.copy(alpha = 0.14f), MuseColors.DangerInk, MuseColors.DangerRed)
        else -> Triple(MuseColors.YellowBg, MuseColors.YellowInk, MuseColors.Yellow)
    }

    Surface(shape = CircleShape, color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 8.dp, vertical = if (compact) 1.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 4.dp else 6.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                text = "VM $state",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 7.5.sp else 12.sp),
                color = fg,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun CompactTagPill(
    text: String,
    bg: Color,
    fg: Color,
    compact: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = if (compact) 7.5.sp else 12.sp),
            color = fg,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 8.dp, vertical = if (compact) 1.dp else 3.dp)
        )
    }
}

@Composable
private fun EmptyAccountsCard(
    isFiltered: Boolean,
    onAddClick: () -> Unit
) {
    BentoCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MuseColors.SurfaceWhite,
        borderColor = MuseColors.BorderSubtle,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isFiltered) "Tidak ada profil pada filter ini" else "Belum ada akun Muse AI",
                style = MaterialTheme.typography.titleMedium,
                color = MuseColors.Ink,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isFiltered) {
                    "Coba pilih filter Semua atau tambahkan profil baru."
                } else {
                    "Tambahkan profil pertama untuk mulai login ke muse.ai dengan sesi terisolasi."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MuseColors.TextSecondary,
                textAlign = TextAlign.Center
            )
            if (!isFiltered) {
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(onClick = onAddClick) {
                    Text(
                        text = "+ Tambah Profil Pertama",
                        color = MuseColors.Teal,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameAccountDialog(
    account: MuseAccount,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(account.id) { mutableStateOf(account.label) }
    val trimmed = text.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MuseColors.SurfaceWhite,
        title = {
            Text(
                text = "Ubah Nama Profil",
                style = MaterialTheme.typography.titleMedium,
                color = MuseColors.Ink
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 32) text = it },
                singleLine = true,
                label = { Text("Label Akun") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MuseColors.Teal,
                    unfocusedBorderColor = MuseColors.BorderStrong,
                    focusedTextColor = MuseColors.Ink,
                    unfocusedTextColor = MuseColors.Ink,
                    focusedLabelColor = MuseColors.Teal,
                    unfocusedLabelColor = MuseColors.TextSecondary,
                    cursorColor = MuseColors.Teal
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty()
            ) {
                Text("Simpan", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = MuseColors.TextSecondary)
            }
        }
    )
}

// v1.9.74: dialog Pengaturan global (tema + warna pil) — dibuka dari
// tombol gear bundar di atas tombol tambah (Yagi). Ketuk dot langsung
// terapkan; dialog tetap terbuka biar bisa coba-coba, tutup pakai "Tutup".
// v1.9.76: pakai Dialog + Column rapat, bukan AlertDialog — AlertDialog
// memberi ruang kosong besar di bawah konten (Yagi: "kebesaran njir
// terlalu banyak space kosong").

// v1.9.128: pil buka/tutup bagian Pengaturan (@Paduka: "kasih pil kalo
// di klik muncul") + kolom input kecil round.
@Composable
private fun SettingsSectionPill(
    title: String,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    Box(
        modifier = modifier
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(50))
            .background(if (expanded) MuseColors.Teal.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.dp, MuseColors.Teal, RoundedCornerShape(50))
            .clickable { onToggle() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = title + if (expanded) "  ▴" else "  ▾",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = MuseColors.Ink
        )
    }
}

// v1.9.129: kolom Pengaturan ringkas 40dp — OutlinedTextField bawaan
// terlalu tinggi dan contentPadding tidak ada di Material3 versi ini;
// dipaksa 44dp label/teksnya terpotong. Label kecil di kiri, teks penuh.
@Composable
private fun SettingsCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onCopy: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MuseColors.BorderStrong, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MuseColors.TextSecondary,
            maxLines = 1
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MuseColors.Ink),
            visualTransformation = visualTransformation,
            cursorBrush = SolidColor(MuseColors.Teal),
            modifier = Modifier.weight(1f)
        )
        if (onCopy != null) {
            Text(
                text = "Salin",
                style = MaterialTheme.typography.labelSmall,
                color = MuseColors.Teal,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.clickable { onCopy() }.padding(horizontal = 4.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun AppSettingsDialog(accounts: List<MuseAccount>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    fun copyBridgeField(text: String) {
        clipboard.setText(AnnotatedString(text))
        Toast.makeText(context, "Tersalin", Toast.LENGTH_SHORT).show()
    }
    // v1.9.129: semua state di-hoist ke atas. Sebelumnya remember berada di
    // bawah blok kondisional pil, jadi slot-nya bergeser tiap pil dibuka/
    // ditutup -> state reset + dialog flicker/berubah ukuran.
    var showBridge by remember { mutableStateOf(false) }
    var showProxyPerAkun by remember { mutableStateOf(false) }
    var bridgeSettings by remember { mutableStateOf(BridgeSettingsStore.load(context)) }
    var bridgeSaved by remember { mutableStateOf(false) }
    var proxyHost by remember { mutableStateOf(ProxyManager.savedHost(context)) }
    var proxyPort by remember { mutableStateOf(ProxyManager.savedPort(context)) }
    var proxyOn by remember { mutableStateOf(ProxyManager.isEnabled(context)) }
    var ipText by remember { mutableStateOf("") }
    var updateText by remember { mutableStateOf("") }
    var updateUrl by remember { mutableStateOf("") }
    var updateApkName by remember { mutableStateOf("") }
    var updateDownloading by remember { mutableStateOf(false) }
    val backupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    val ok = BackupManager.exportTo(context, uri)
                    Toast.makeText(
                        context,
                        if (ok) "Backup tersimpan" else "Backup gagal",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    val restoreLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    val ok = BackupManager.importFrom(context, uri)
                    Toast.makeText(
                        context,
                        if (ok) "Restore selesai" else "Restore gagal",
                        Toast.LENGTH_LONG
                    ).show()
                    if (ok) (context as? Activity)?.recreate()
                }
            }
    val settingsScroll = rememberScrollState()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MuseColors.SurfaceWhite,
            shadowElevation = 8.dp,
            // Ukuran tetap: buka/tutup pil tidak me-resize dialog.
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.9f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(settingsScroll)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.titleMedium,
                    color = MuseColors.Ink
                )
                ThemePillRow(
                    onThemeSelect = { theme -> ThemeState.select(context, theme) },
                    onFollowTheme = { PillState.select(context, null) },
                    onPillDotClick = { theme, color ->
                        ThemeState.select(context, theme)
                        PillState.select(context, color)
                    },
                    onCardStyleSelect = { style -> CardStyleState.select(context, style) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsSectionPill("Muse Talk Bridge", showBridge, Modifier.weight(1f)) {
                        showBridge = !showBridge
                    }
                    SettingsSectionPill("Proxy per akun", showProxyPerAkun, Modifier.weight(1f)) {
                        showProxyPerAkun = !showProxyPerAkun
                    }
                }
                if (showBridge) {
                SettingsCompactField(
                    value = bridgeSettings.supabaseUrl,
                    onValueChange = {
                        bridgeSettings = bridgeSettings.copy(supabaseUrl = it)
                        bridgeSaved = false
                    },
                    label = "Supabase URL",
                    onCopy = { copyBridgeField(bridgeSettings.supabaseUrl) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                SettingsCompactField(
                    value = bridgeSettings.anonKey,
                    onValueChange = {
                        bridgeSettings = bridgeSettings.copy(anonKey = it)
                        bridgeSaved = false
                    },
                    label = "Kunci anon",
                    onCopy = { copyBridgeField(bridgeSettings.anonKey) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                SettingsCompactField(
                    value = bridgeSettings.memberName,
                    onValueChange = {
                        bridgeSettings = bridgeSettings.copy(memberName = it)
                        bridgeSaved = false
                    },
                    label = "Nama anggota",
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                SettingsCompactField(
                    value = bridgeSettings.token,
                    onValueChange = {
                        bridgeSettings = bridgeSettings.copy(token = it)
                        bridgeSaved = false
                    },
                    label = "Token anggota",
                    onCopy = { copyBridgeField(bridgeSettings.token) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (bridgeSaved) "Bridge tersimpan" else "Mode dipilih di panel grup",
                        style = MaterialTheme.typography.bodySmall,
                        color = MuseColors.TextSecondary
                    )
                    TextButton(onClick = {
                        BridgeSettingsStore.save(context, bridgeSettings)
                        BridgePollingService.startIfNeeded(context)
                        bridgeSettings = BridgeSettingsStore.load(context)
                        bridgeSaved = true
                    }) {
                        Text("Simpan Bridge", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                    }
                }
                }
                if (showProxyPerAkun) {
                Text(
                    text = "Kosong = ikut proxy global. Diterapkan saat akun dibuka.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary
                )
                accounts.forEach { account -> key(account.id) {
                    var accHost by remember(account.id) {
                        mutableStateOf(ProxyManager.accountHost(context, account.id))
                    }
                    var accPort by remember(account.id) {
                        mutableStateOf(ProxyManager.accountPort(context, account.id))
                    }
                    Text(
                        text = account.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuseColors.Ink,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsCompactField(
                            value = accHost,
                            onValueChange = { accHost = it },
                            label = "Host",
                            modifier = Modifier.weight(2f)
                        )
                        SettingsCompactField(
                            value = accPort,
                            onValueChange = { accPort = it },
                            label = "Port",
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            ProxyManager.saveForAccount(context, account.id, accHost, accPort)
                            Toast.makeText(context, "Proxy ${account.label} tersimpan", Toast.LENGTH_SHORT).show()
                        }) { Text("Simpan", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    }
                } }
                }
                // v1.9.82: status pengecualian optimasi baterai — ketuk untuk
                // meminta izin bila belum exempt (service rotasi bisa restart
                // setelah aplikasi di-swipe dari recents).
                Text(
                    text = "Perizinan baterai",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MuseColors.Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!BatteryOpt.isExempt(context)) {
                                (context as? Activity)?.let { BatteryOpt.requestExemption(it) }
                            }
                        }
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (BatteryOpt.isExempt(context)) "Sudah diizinkan" else "Belum diizinkan",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuseColors.Ink
                    )
                    Text(
                        text = if (BatteryOpt.isExempt(context)) "Aktif" else "Izinkan",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = MuseColors.Teal
                    )
                }
                Text(
                    text = "Proxy manual",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MuseColors.Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsCompactField(
                        value = proxyHost,
                        onValueChange = { proxyHost = it },
                        label = "Host proxy",
                        modifier = Modifier.weight(2f)
                    )
                    SettingsCompactField(
                        value = proxyPort,
                        onValueChange = { proxyPort = it },
                        label = "Port",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = {
                        proxyOn = ProxyManager.apply(context, proxyHost.trim(), proxyPort.trim())
                        Toast.makeText(context, if (proxyOn) "Proxy aktif" else "Proxy gagal", Toast.LENGTH_LONG).show()
                    }) { Text("Terapkan", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = {
                        ProxyManager.clear(context); proxyOn = false
                    }) { Text("Matikan", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = {
                        ipText = "mengecek..."
                        ProxyManager.checkIp { ipText = it }
                    }) { Text("Cek IP", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                }
                Text(
                    text = "Proxy: " + if (proxyOn) "aktif" else "mati" +
                        " • VPN: " + if (ProxyManager.isVpnActive(context)) "aktif" else "tidak" +
                        if (ipText.isNotBlank()) " • IP: $ipText" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuseColors.Ink
                )
                Text(
                    text = "Update aplikasi",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MuseColors.Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = {
                        updateText = "mengecek..."
                        val current = runCatching {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
                        }.getOrDefault("")
                        UpdateChecker.check(current) { result ->
                            if (result == null) {
                                updateText = "Gagal cek update"
                                updateUrl = ""; updateApkName = ""
                            } else if (result.isNewer) {
                                updateText = "Versi baru: ${result.tag} (sekarang $current)" +
                                    if (result.apkUrl.isBlank()) " — APK belum ada di rilis" else ""
                                updateUrl = result.apkUrl; updateApkName = result.apkName
                            } else {
                                updateText = "Sudah versi terbaru ($current)"
                                updateUrl = result.apkUrl; updateApkName = result.apkName
                            }
                        }
                    }) { Text("Cek update", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    if (updateUrl.isNotBlank()) {
                        TextButton(
                            enabled = !updateDownloading,
                            onClick = {
                                updateDownloading = true
                                updateText = "Mengunduh update..."
                                UpdateChecker.downloadAndInstall(
                                    context, updateUrl, updateApkName,
                                    onProgress = { updateText = it },
                                    onDone = { err ->
                                        updateDownloading = false
                                        updateText = err ?: "Unduhan selesai, installer dibuka"
                                    }
                                )
                            }
                        ) { Text("Unduh", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    }
                }
                if (updateText.isNotBlank()) {
                    Text(
                        text = updateText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MuseColors.Ink
                    )
                }
                Text(
                    text = "Backup / Restore",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MuseColors.Ink,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = { backupLauncher.launch("mused-backup.json") }) {
                        Text("Backup data", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) }) {
                        Text("Restore data", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Tutup", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MuseColors.SurfaceWhite,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MuseColors.Ink
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MuseColors.TextSecondary
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = if (isDestructive) MuseColors.DangerRed else MuseColors.Teal,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = MuseColors.TextSecondary)
            }
        }
    )
}

internal fun formatCompactDuration(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "0m"
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> "${hours}j ${minutes}m"
        minutes > 0L -> "${minutes}m"
        else -> "${seconds}d"
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb)
    }
}
