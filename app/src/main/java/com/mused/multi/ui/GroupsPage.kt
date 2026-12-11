package com.mused.multi.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import android.widget.ImageView
import java.nio.ByteBuffer
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mused.multi.R
import com.mused.multi.GroupChatNavigation
import com.mused.multi.BridgeQuote
import com.mused.multi.TeamStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GroupsPage(
    accounts: List<MuseAccount>,
    groups: List<LocalGroup>,
    messages: List<LocalGroupMessage>,
    onCreateGroup: (String, List<String>) -> Unit,
    onDeleteGroup: (LocalGroup) -> Unit,
    onToggleGroupPin: (LocalGroup) -> Unit,
    onUpdateGroup: (LocalGroup, String, List<String>) -> Unit,
    onSendMessage: (LocalGroup, String, List<GroupAttachment>, LocalGroupMessage?) -> Unit,
    onEditMessage: (LocalGroup, LocalGroupMessage, String) -> Unit,
    onOpenAccount: (MuseAccount) -> Unit,
    onBackToMain: () -> Unit,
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
    onOpenPrivateSender: (String, MuseAccount?) -> Unit = { _, _ -> },
    onChangeAccountPhoto: (MuseAccount, String) -> Unit = { _, _ -> },
    onChangeSenderPhoto: (String, String) -> Unit = { _, _ -> },
    // Mused v0.1.1: Broadcast dari layar Grup ke akun terpilih, kunci
    // threading sama seperti Akun: "acc:<id>" (lihat AccountsPage).
    onBroadcastPrivate: (List<String>, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var openGroupId by remember { mutableStateOf(groups.firstOrNull { it.pinned && it.privateAccountId == null }?.id) }
    var showCreate by remember { mutableStateOf(false) }
    val openGroup = groups.firstOrNull { it.id == openGroupId }

    // v1.9.0: cerminkan grup yang dibuka ke MainActivity (untuk melewati
    // notifikasi saat grup sedang dilihat), dan buka grup dari ketukan
    // notifikasi (pendingOpenGroupId dari MainActivity).
    DisposableEffect(openGroupId) {
        GroupChatNavigation.openGroupId = openGroupId
        onDispose { GroupChatNavigation.openGroupId = null }
    }
    val pendingGroupId = GroupChatNavigation.pendingOpenGroupId
    LaunchedEffect(pendingGroupId) {
        if (pendingGroupId != null && groups.any { it.id == pendingGroupId }) {
            openGroupId = pendingGroupId
            GroupChatNavigation.pendingOpenGroupId = null
        }
    }

    if (openGroup != null) {
        GroupChatView(
            group = openGroup,
            accounts = accounts,
            messages = remember(messages, openGroup.id) { messages.filter { it.groupId == openGroup.id } },
            onBack = {
                // v1.9.173: kembali dari chat pribadi ke daftar Chat pribadi,
                // jangan sampai tab Grup nanti membuka chat pribadi lagi.
                if (openGroup.privateAccountId != null) openGroupId = null
                onBackToMain()
            },
            onDelete = {
                onDeleteGroup(openGroup)
                openGroupId = null
            },
            onSend = { text, attachment, replyTo -> onSendMessage(openGroup, text, attachment, replyTo) },
            onEdit = { message, text -> onEditMessage(openGroup, message, text) },
            onOpenAccount = onOpenAccount,
            pendingAttachments = pendingGroupAttachments,
            onPickPhoto = onPickPhoto,
            onPickVideo = onPickVideo,
            onPickAudio = onPickAudio,
            onPickFile = onPickFile,
            onTakePhoto = onTakePhoto,
            onRemovePendingAttachment = onRemovePendingAttachment,
            onOpenAttachment = onOpenAttachment,
            relayRunning = relayRunningGroupId == openGroup.id,
            relayStatusText = relayStatusText,
            relayStageAccount = accounts.firstOrNull { it.id == relayStageAccountId },
            onToggleRelay = { enabled, rounds -> onToggleGroupRelay(openGroup, enabled, rounds) },
            onSetQaMode = { enabled -> onSetQaMode(openGroup, enabled) },
            onStopRelay = onStopRelay,
            autoRunning = autoRunningGroupId == openGroup.id,
            onSetAutoSettings = { maxTurns, delaySec ->
                onSetAutoSettings(openGroup, maxTurns, delaySec)
            },
            onSetTransportMode = { mode -> onSetTransportMode(openGroup, mode) },
            onStartAutoMode = { onStartAutoMode(openGroup) },
            onStopAutoMode = onStopAutoMode,
            onWakeAll = { onWakeAllMembers(openGroup) },
            onDownloadTranscript = { onDownloadGroupTranscript(openGroup) },
            onShareTranscript = { onShareGroupTranscript(openGroup) },
            onDownloadTechLog = onDownloadTechLog,
            onShareTechLog = onShareTechLog,
            allGroups = groups,
            onOpenPrivateSender = onOpenPrivateSender,
            onChangeAccountPhoto = onChangeAccountPhoto,
            onChangeSenderPhoto = onChangeSenderPhoto,
            onUpdateGroup = onUpdateGroup,
            modifier = modifier
        )
    } else {
        GroupListView(
            accounts = accounts,
            groups = groups,
            messages = messages,
            onOpenGroup = { openGroupId = it.id },
            onCreateClick = { showCreate = true },
            onToggleGroupPin = onToggleGroupPin,
            onUpdateGroup = onUpdateGroup,
            onBroadcastPrivate = onBroadcastPrivate,
            modifier = modifier
        )
    }

    if (showCreate) {
        CreateGroupDialog(
            accounts = accounts,
            onDismiss = { showCreate = false },
            onCreate = { name, memberIds ->
                onCreateGroup(name, memberIds)
                showCreate = false
            }
        )
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun GroupListView(
    accounts: List<MuseAccount>,
    groups: List<LocalGroup>,
    messages: List<LocalGroupMessage>,
    onOpenGroup: (LocalGroup) -> Unit,
    onCreateClick: () -> Unit,
    onToggleGroupPin: (LocalGroup) -> Unit,
    onUpdateGroup: (LocalGroup, String, List<String>) -> Unit,
    onBroadcastPrivate: (List<String>, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var menuGroup by remember { mutableStateOf<LocalGroup?>(null) }
    var editGroup by remember { mutableStateOf<LocalGroup?>(null) }
    var groupQuery by remember { mutableStateOf("") }
    var showGroupSearch by remember { mutableStateOf(false) }
    // Mused v0.1.1: chip ruangan simulasi — null = semua ruangan,
    // kalau tidak null daftar hanya menampilkan ruangan itu.
    var selectedRoomId by remember { mutableStateOf<String?>(null) }
    // Mused v0.1.1: Broadcast simulasi — chip akun + textarea.
    var broadcastSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var broadcastText by remember { mutableStateOf("") }
    val pinContext = LocalContext.current
    val roomGroups = groups.filter { it.privateAccountId == null }
    val visibleGroups = roomGroups.filter { group ->
        (selectedRoomId == null || group.id == selectedRoomId) &&
        run {
            val query = groupQuery.trim()
            query.isEmpty() || group.name.contains(query, ignoreCase = true) ||
                accounts.any { it.id in group.memberIds && it.label.contains(query, ignoreCase = true) } ||
                messages.lastOrNull { it.groupId == group.id }?.text?.contains(query, ignoreCase = true) == true
        }
    }
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 112.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "groups_header", contentType = "header") {
            // Mused v0.1.1: header editorial simulasi Nocturne.
            NocturneHeader(
                kicker = "GRUP DISKUSI",
                titleFirst = "Grup ",
                titleGold = "Diskusi",
                rightText = "${roomGroups.size}"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = {
                        showGroupSearch = !showGroupSearch
                        if (!showGroupSearch) groupQuery = ""
                    },
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, MuseColors.Teal),
                    shadowElevation = 0.dp,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari grup",
                            tint = MuseColors.Teal,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Surface(
                    onClick = onCreateClick,
                    shape = RoundedCornerShape(999.dp),
                    color = MuseColors.Pill,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Buat Grup",
                            tint = MuseColors.OnPill,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Buat Grup",
                            color = MuseColors.OnPill,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            // Mused v0.1.1: chip ruangan simulasi — ketuk nama ruangan
            // untuk menyaring daftar ke ruangan itu, ketuk lagi batal.
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                item(key = "room_all") {
                    NocturneFilterChip(
                        label = "Semua ruangan",
                        selected = selectedRoomId == null,
                        onClick = { selectedRoomId = null }
                    )
                }
                items(roomGroups, key = { "room_${it.id}" }) { room ->
                    NocturneFilterChip(
                        label = room.name,
                        selected = selectedRoomId == room.id,
                        onClick = {
                            selectedRoomId = if (selectedRoomId == room.id) null else room.id
                        }
                    )
                }
            }
        }

        if (showGroupSearch) {
        item(key = "groups_search", contentType = "search") {
            OutlinedTextField(
                value = groupQuery,
                onValueChange = { groupQuery = it },
                placeholder = { Text("Cari grup, anggota, atau pesan") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MuseColors.Teal) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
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
        }
        }

        if (groups.isEmpty()) {
            item(key = "groups_empty", contentType = "empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MuseColors.SurfaceWhite,
                    border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = MuseColors.Teal,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Belum ada grup",
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TextPrimary
                        )
                        Text(
                            text = "Tekan Buat Grup, beri nama, lalu pilih akun anggotanya.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MuseColors.TextSecondary
                        )
                    }
                }
            }
        } else if (visibleGroups.isEmpty()) {
            item(key = "groups_search_empty", contentType = "empty") {
                Text(
                    text = "Tidak ada grup yang cocok dengan pencarian.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuseColors.TextSecondary
                )
            }
        } else {
            items(visibleGroups, key = { it.id }, contentType = { "group_card" }) { group ->
                val members = accounts.filter { it.id in group.memberIds }
                val lastMessage = messages.lastOrNull { it.groupId == group.id }
                GroupCard(
                    group = group,
                    members = members,
                    lastMessage = lastMessage,
                    onClick = { onOpenGroup(group) },
                    menuExpanded = menuGroup?.id == group.id,
                    onToggleMenu = {
                        menuGroup = if (menuGroup?.id == group.id) null else group
                    },
                    onPinClick = { onToggleGroupPin(group) },
                    onEditClick = { editGroup = group }
                )
            }
        }

        // Mused v0.1.1: Broadcast simulasi — chip akun + textarea +
        // tombol emas. Kunci threading sama seperti Akun: "acc:<id>".
        item(key = "groups_broadcast", contentType = "broadcast") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NocturneSectionHeader(title = "Broadcast")
                Text(
                    text = "Satu perintah, terkirim ke banyak Muse sekaligus.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MuseColors.TextSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NocturneFilterChip(
                        label = "Semua akun",
                        selected = broadcastSelected.contains("ALL"),
                        onClick = {
                            broadcastSelected = if (broadcastSelected.contains("ALL")) emptySet() else setOf("ALL")
                        }
                    )
                    accounts.forEach { account ->
                        val key = "acc:${account.id}"
                        NocturneFilterChip(
                            label = account.label,
                            selected = broadcastSelected.contains(key),
                            onClick = {
                                broadcastSelected = if (broadcastSelected.contains(key)) {
                                    broadcastSelected - key
                                } else {
                                    (broadcastSelected - "ALL") + key
                                }
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = broadcastText,
                    onValueChange = { broadcastText = it },
                    placeholder = { Text("Tulis perintah untuk semua Muse terpilih…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MuseColors.Teal,
                        unfocusedBorderColor = MuseColors.Teal.copy(alpha = 0.4f),
                        focusedContainerColor = Color.White.copy(alpha = 0.03f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.03f),
                        focusedTextColor = MuseColors.TextPrimary,
                        unfocusedTextColor = MuseColors.TextPrimary,
                        cursorColor = MuseColors.Teal
                    )
                )
                val broadcastKeys = if (broadcastSelected.contains("ALL")) {
                    accounts.map { "acc:${it.id}" }
                } else {
                    broadcastSelected.filter { it.startsWith("acc:") }
                }
                val canBroadcast = broadcastText.isNotBlank() && broadcastKeys.isNotEmpty()
                Surface(
                    onClick = {
                        if (!canBroadcast) return@Surface
                        onBroadcastPrivate(broadcastKeys, broadcastText.trim())
                        Toast.makeText(
                            pinContext,
                            "Broadcast dikirim ke ${broadcastKeys.size} akun",
                            Toast.LENGTH_SHORT
                        ).show()
                        broadcastText = ""
                        broadcastSelected = emptySet()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = if (canBroadcast) MuseColors.Pill else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Kirim Broadcast",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (canBroadcast) MuseColors.OnPill else MuseColors.TextMuted
                        )
                    }
                }
            }
        }
    }

    if (editGroup != null) {
        val target = editGroup!!
        CreateGroupDialog(
            accounts = accounts,
            onDismiss = { editGroup = null },
            onCreate = { name, memberIds ->
                onUpdateGroup(target, name, memberIds)
                editGroup = null
            },
            initialName = target.name,
            initialSelectedIds = target.memberIds.toSet(),
            dialogTitle = "Edit Grup",
            confirmLabel = "Simpan"
        )
    }
}

@Composable
internal fun GroupCard(
    group: LocalGroup,
    members: List<MuseAccount>,
    lastMessage: LocalGroupMessage?,
    onClick: () -> Unit,
    menuExpanded: Boolean,
    onToggleMenu: () -> Unit,
    onPinClick: () -> Unit,
    onEditClick: () -> Unit
) {
    // Mused v0.1.1: baris grup tanpa kartu gaya simulasi Nocturne.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // v1.9.186/187: foto grup gaya Telegram, tekan lama avatar header; belum ada foto = stack anggota.
            val groupPhotoContext = androidx.compose.ui.platform.LocalContext.current
            val groupPhotoRevision = com.mused.multi.ProfilePhotoStore.revision
            val groupPhotoUri = remember(groupPhotoRevision, group.id) {
                com.mused.multi.ProfilePhotoStore.get(groupPhotoContext, "grup-${group.id}")
            }
            if (groupPhotoUri != null) {
                AccountAvatar(
                    account = null,
                    label = "grup-${group.id}",
                    size = 48.dp,
                    ringColor = MuseColors.Teal,
                    uriOverride = groupPhotoUri,
                    showRing = false,
                    shadowElevation = 8.dp
                )
            } else {
                MemberAvatarStack(members = members)
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (group.pinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Disematkan",
                            tint = MuseColors.Teal,
                            modifier = Modifier
                                .size(14.dp)
                                .padding(end = 2.dp)
                        )
                    }
                    Text(
                        text = group.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MuseColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "${members.size} anggota • " + when {
                        group.transportMode == "bridge" -> "Bridge aktif"
                        group.transportMode == "realtime" -> "SKY aktif"
                        group.qaMode -> "Tanya Jawab"
                        group.relayEnabled -> "Rotasi siap"
                        else -> "Grup lokal"
                    } + (lastMessage?.let { " • ${formatTime(it.epochMs)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextMuted
                )
                Text(
                    text = lastMessage?.let { "${it.senderLabel}: ${it.text}" } ?: "Belum ada pesan",
                    style = MaterialTheme.typography.bodySmall,
                    color = MuseColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(onClick = onToggleMenu) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opsi grup",
                        tint = MuseColors.TextSecondary
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = onToggleMenu,
                    // v1.9.39: warna menu disamakan dengan background
                    // utama (Yagi: "ubah sesuai background") — sebelumnya
                    // pakai warna default Material (abu-ungu #201D24).
                    containerColor = MuseColors.CanvasBg
                ) {
                    DropdownMenuItem(
                        text = { Text(if (group.pinned) "Lepas sematan" else "Sematkan") },
                        onClick = { onToggleMenu(); onPinClick() },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = MuseColors.TextSecondary
                            )
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit nama & anggota") },
                        onClick = { onToggleMenu(); onEditClick() },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = MuseColors.TextSecondary
                            )
                        }
                    )
                }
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

@Composable
private fun MemberAvatarStack(members: List<MuseAccount>) {
    // v1.9.35: avatar mengecil kalau anggota kebanyakan — tadinya
    // 10 avatar 40dp (= 392dp) menghimpit kolom teks sampai teks
    // "11 anggota • 20:16" terlipat vertikal satu huruf per baris
    // dan kartu jadi tinggi. Sekarang ukuran + jumlah tampil
    // menyesuaikan jumlah anggota (maks 138dp).
    val avatarSize = when {
        members.size <= 3 -> 40.dp
        members.size <= 6 -> 32.dp
        else -> 28.dp
    }
    val overlap = when {
        members.size <= 3 -> (-8).dp
        members.size <= 6 -> (-7).dp
        else -> (-6).dp
    }
    val visibleCount = when {
        members.size <= 3 -> members.size
        members.size <= 6 -> 6
        else -> 5
    }
    val letterSize = when {
        members.size <= 3 -> 14.sp
        members.size <= 6 -> 12.sp
        else -> 11.sp
    }
    Row(horizontalArrangement = Arrangement.spacedBy(overlap)) {
        if (members.isEmpty()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MuseColors.Teal),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = MuseColors.OnTeal,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            members.take(visibleCount).forEach { member ->
                // v1.9.177: stack avatar grup memakai foto profil,
                // bukan inisial.
                AccountAvatar(
                    account = member,
                    label = member.label,
                    size = avatarSize,
                    ringColor = member.accentColor,
                    showRing = false
                )
            }
            if (members.size > visibleCount) {
                Box(
                    modifier = Modifier
                        .size(avatarSize)
                        .clip(CircleShape)
                        .background(MuseColors.SurfaceSand),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+${members.size - visibleCount}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
private fun GroupChatView(
    group: LocalGroup,
    accounts: List<MuseAccount>,
    messages: List<LocalGroupMessage>,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onSend: (String, List<GroupAttachment>, LocalGroupMessage?) -> Unit,
    onEdit: (LocalGroupMessage, String) -> Unit,
    onOpenAccount: (MuseAccount) -> Unit,
    pendingAttachments: List<GroupAttachment>,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFile: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemovePendingAttachment: (GroupAttachment) -> Unit,
    onOpenAttachment: (String) -> Unit,
    relayRunning: Boolean,
    relayStatusText: String,
    relayStageAccount: MuseAccount?,
    onToggleRelay: (Boolean, Int) -> Unit,
    onSetQaMode: (Boolean) -> Unit,
    onStopRelay: () -> Unit,
    autoRunning: Boolean,
    onSetAutoSettings: (Int, Int) -> Unit,
    onSetTransportMode: (String) -> Unit,
    onStartAutoMode: () -> Unit,
    onStopAutoMode: () -> Unit,
    onWakeAll: () -> Unit,
    onDownloadTranscript: () -> Unit,
    onShareTranscript: () -> Unit,
    onDownloadTechLog: () -> Unit,
    onShareTechLog: () -> Unit,
    allGroups: List<LocalGroup> = emptyList(),
    onOpenPrivateSender: (String, MuseAccount?) -> Unit = { _, _ -> },
    onChangeAccountPhoto: (MuseAccount, String) -> Unit = { _, _ -> },
    onChangeSenderPhoto: (String, String) -> Unit = { _, _ -> },
    onUpdateGroup: (LocalGroup, String, List<String>) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    // v1.9.138: memo — jangan hitung ulang tiap recompose (lag balasan grup).
    val baseMembers = remember(accounts, group.memberIds) { accounts.filter { it.id in group.memberIds } }
    val latestSender = remember(messages) {
        messages.lastOrNull { it.senderId != "user" && it.senderId != "system" }
    }
    val activeMember = relayStageAccount?.takeIf { relayRunning || autoRunning }
        ?: baseMembers.firstOrNull { member ->
            latestSender != null && (latestSender.senderId == member.id ||
                latestSender.senderLabel.equals(member.label, ignoreCase = true) ||
                latestSender.senderLabel.equals(member.detectedName, ignoreCase = true))
        }
    val members = remember(baseMembers, activeMember) {
        if (activeMember == null) baseMembers
        else listOf(activeMember) + baseMembers.filter { it.id != activeMember.id }
    }
    val memberById = remember(members) { members.associateBy { it.id } }
    val memberByName = remember(members) {
        buildMap {
            members.forEach {
                put(it.label.lowercase(), it)
                it.detectedName?.takeIf { name -> name.isNotBlank() }?.let { name -> put(name.lowercase(), it) }
            }
        }
    }
    // "Sudah dibalas": cukup indeks balasan terakhir, O(n) sekali.
    val lastReplyIndex = remember(messages) {
        messages.indexOfLast { it.senderId != "user" && it.senderId != "system" }
    }
    val messageIndexById = remember(messages) {
        messages.mapIndexed { index, m -> m.id to index }.toMap()
    }
    val latestMessages by rememberUpdatedState(messages)
    val profileMessages = remember { { latestMessages } }
    // v1.9.155: gaya Telegram hanya saat tema Telegram aktif.
    val telegram = ThemeState.current == MuseTheme.TELEGRAM
    var confirmDelete by remember { mutableStateOf(false) }
    // v1.9.179: klik tahan nama grup di pojok atas -> Edit / Hapus.
    var groupTitleMenu by remember { mutableStateOf(false) }
    var editGroupMode by remember { mutableStateOf<String?>(null) }
    var replyTarget by remember { mutableStateOf<LocalGroupMessage?>(null) }
    var selectedMessageIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editTarget by remember { mutableStateOf<LocalGroupMessage?>(null) }
    var editText by remember { mutableStateOf("") }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    // v1.9.186: ganti foto grup gaya Telegram dari header grup.
    val groupPhotoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val savedUri = runCatching {
                val dir = File(context.filesDir, "avatars").apply { mkdirs() }
                val out = File(dir, "group_${group.id}_${System.currentTimeMillis()}.img")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { input.copyTo(it) }
                } ?: error("foto tidak terbaca")
                Uri.fromFile(out).toString()
            }.getOrNull()
            if (savedUri != null) {
                com.mused.multi.ProfilePhotoStore.set(context, "grup-${group.id}", savedUri)
                Toast.makeText(context, "Foto grup diganti", Toast.LENGTH_SHORT).show()
            }
        }
    }
    fun messageCopyText(message: LocalGroupMessage): String =
        BridgeQuote.displayText(message.text).ifBlank { message.attachmentUri ?: message.attachmentName ?: "Lampiran" }
    fun copyMessages(toCopy: List<LocalGroupMessage>) {
        if (toCopy.isEmpty()) return
        val text = if (toCopy.size == 1) messageCopyText(toCopy.first()) else
            toCopy.joinToString("\n") { "${it.senderLabel}: ${messageCopyText(it)}" }
        clipboardManager.setText(AnnotatedString(text))
        Toast.makeText(context, "Pesan disalin", Toast.LENGTH_SHORT).show()
    }
    var relayPanelExpanded by remember { mutableStateOf(false) }
    // v1.9.58: dialog isi manual giliran/jeda (Yagi: pil 10/25/50/100
    // dan 5/15/30 dibuang, maunya isi sendiri).
    var editRounds by remember { mutableStateOf(false) }
    var editTurns by remember { mutableStateOf(false) }
    var editDelay by remember { mutableStateOf(false) }
    var roundsInput by remember { mutableStateOf("") }
    var turnsInput by remember { mutableStateOf("") }
    var delayInput by remember { mutableStateOf("") }
    var showRelayInfo by remember { mutableStateOf(false) }
    var chatQuery by remember { mutableStateOf("") }
    var showChatSearch by remember { mutableStateOf(false) }
    var showTaskDialog by remember { mutableStateOf(false) }
    // v1.9.129: entri tugas yang dihapus dari dialog (sembunyi lokal persisten).
    var hiddenTaskIds by remember {
        mutableStateOf(
            context.getSharedPreferences("muse_multi_hidden_tasks", android.content.Context.MODE_PRIVATE)
                .getStringSet("ids", emptySet())?.toSet() ?: emptySet()
        )
    }
    var taskMenuFor by remember { mutableStateOf<LocalGroupMessage?>(null) }
    var showTeamDialog by remember { mutableStateOf(false) }
    val latestTask = remember(messages) { messages.lastOrNull { message ->
        message.senderId.startsWith("bridge:") &&
            (message.text.contains("progres:", ignoreCase = true) ||
                message.text.contains("jadi:", ignoreCase = true) ||
                message.text.contains("stuck:", ignoreCase = true) ||
                message.text.contains("gagal:", ignoreCase = true))
    } }
    val taskDotColor = when {
        latestTask == null -> MuseColors.TextMuted
        latestTask.text.contains("gagal:", ignoreCase = true) -> Color.Black
        latestTask.text.contains("stuck:", ignoreCase = true) -> MuseColors.DangerRed
        latestTask.text.contains("jadi:", ignoreCase = true) -> Color(0xFF22C55E)
        else -> Color(0xFFF6B531)
    }
    // Status tugas grup: kuning saat jalan, merah bila tidak ada
    // kemajuan 2 menit (stuck), hijau sesudah kelar.
    val taskRunning = relayRunning || autoRunning
    val currentTaskLabel = if (autoRunning) "Jawab otomatis" else "Rotasi"
    var taskStartedAt by remember { mutableStateOf<Long?>(null) }
    var taskFinishedAt by remember { mutableStateOf<Long?>(null) }
    var taskLabel by remember { mutableStateOf("") }
    var taskMember by remember { mutableStateOf("") }
    var lastProgressAt by remember { mutableStateOf(0L) }
    val progressKey = "${relayStageAccount?.id}|$relayStatusText|${messages.size}"
    LaunchedEffect(taskRunning) {
        if (taskRunning) {
            if (taskStartedAt == null) {
                taskStartedAt = System.currentTimeMillis()
                lastProgressAt = taskStartedAt!!
            }
            taskFinishedAt = null
            taskLabel = currentTaskLabel
        } else if (taskStartedAt != null && taskFinishedAt == null) {
            taskFinishedAt = System.currentTimeMillis()
        }
    }
    LaunchedEffect(progressKey, taskRunning) {
        if (taskRunning) {
            lastProgressAt = System.currentTimeMillis()
            taskLabel = currentTaskLabel
            relayStageAccount?.label?.let { taskMember = it }
        }
    }
    val visibleMessages = remember(messages, chatQuery) {
        val query = chatQuery.trim()
        if (query.isEmpty()) messages else messages.filter { message ->
            message.text.contains(query, ignoreCase = true) ||
                message.senderLabel.contains(query, ignoreCase = true)
        }
    }
    // v1.9.138: tampilkan 200 pesan terakhir dulu, sisanya dimuat
    // bertahap — daftar panjang tidak lagi dirender semua sekaligus.
    var showCount by remember(group.id) { mutableStateOf(120) }
    // v1.9.150: history aktif tiap anggota dari pesan terakhirnya di
    // grup ini; label "(5 m lalu)" di chip diperbarui real time tiap detik.
    val lastActiveByMemberId = remember(messages, members) {
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val byKey = buildMap {
            members.forEach { m ->
                put(norm(m.id), m.id)
                put(norm(m.label), m.id)
                m.detectedName?.takeIf { it.isNotBlank() }?.let { put(norm(it), m.id) }
            }
        }
        val result = mutableMapOf<String, Long>()
        messages.forEach { msg ->
            if (msg.epochMs <= 0L || msg.senderId == "user" || msg.senderId == "system") return@forEach
            val memberId = byKey[norm(msg.senderId.removePrefix("bridge:"))]
                ?: byKey[norm(msg.senderLabel)] ?: return@forEach
            if (msg.epochMs > (result[memberId] ?: 0L)) result[memberId] = msg.epochMs
        }
        result
    }
    // v1.9.165: tick 1 detik history aktif TIDAK lagi di level layar
    // (dulu recompose seluruh chat grup tiap detik = berkedip);
    // sekarang tiap label anggota tick sendiri (MemberAgoLabel).
    val displayMessages = remember(visibleMessages, showCount, chatQuery) {
        if (chatQuery.isBlank() && visibleMessages.size > showCount) {
            visibleMessages.takeLast(showCount)
        } else visibleMessages
    }
    val listState = rememberLazyListState()
    // v1.9.165: cukup boolean keyboard tampil; membaca nilai inset
    // mentah di komposisi membuat layar recompose tiap frame animasi
    // keyboard/suggestion bar (tampilan berkedip saat mengetik).
    val imeDensity = androidx.compose.ui.platform.LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeVisible by remember {
        derivedStateOf { imeInsets.getBottom(imeDensity) > 0 }
    }

    // v1.9.153: indeks item terakhir termasuk tombol "Muat pesan lama"
    // di atas dan bubble mengetik di bawah.
    fun lastListIndex(): Int {
        val typingVisible = (relayRunning || autoRunning) && relayStageAccount != null
        val loadOlder = if (displayMessages.size < visibleMessages.size) 1 else 0
        return loadOlder + displayMessages.size - 1 + if (typingVisible) 1 else 0
    }

    // Keyboard muncul: daftar langsung geser ke pesan terakhir,
    // composer pas di atas keyboard (imePadding), tanpa geser manual.
    LaunchedEffect(imeVisible) {
        if (imeVisible && displayMessages.isNotEmpty()) {
            delay(80)
            listState.scrollToItem(lastListIndex(), Int.MAX_VALUE)
        }
    }

    // v1.9.166: ketukan notifikasi mention -> scroll + highlight pesan.
    var highlightedMessageId by remember(group.id) { mutableStateOf<String?>(null) }
    var teamTick by remember(group.id) { mutableStateOf(0) }
    val chatScope = androidx.compose.runtime.rememberCoroutineScope()
    val pinnedMessage = remember(teamTick, messages.size) {
        runCatching { TeamStore.pinned(context, group.id, group.name) }.getOrNull()
    }
    val groupPolls = remember(teamTick, messages.size) {
        runCatching { TeamStore.polls(context, group.id, group.name) }.getOrDefault(emptyList())
    }
    val pendingMentionId = GroupChatNavigation.pendingMentionMessageId
    LaunchedEffect(pendingMentionId, visibleMessages.size) {
        val targetId = pendingMentionId ?: return@LaunchedEffect
        val visibleIndex = visibleMessages.indexOfFirst { it.id == targetId }
        if (visibleIndex < 0) return@LaunchedEffect
        val needed = visibleMessages.size - visibleIndex
        if (needed > showCount) showCount = needed + 20
        highlightedMessageId = targetId
        delay(350)
        val shown = visibleMessages.takeLast(showCount)
        val displayIndex = shown.indexOfFirst { it.id == targetId }
        if (displayIndex >= 0) {
            val loadOlder = if (shown.size < visibleMessages.size) 1 else 0
            listState.scrollToItem(loadOlder + displayIndex)
        }
        GroupChatNavigation.pendingMentionMessageId = null
    }

    // Pesan baru (termasuk yang baru dikirim/enter) langsung kelihatan:
    // kunci id pesan terakhir, bukan ukuran daftar — daftar dibatasi
    // showCount jadi ukurannya tetap saat pesan baru masuk.
    LaunchedEffect(displayMessages.lastOrNull()?.id, relayStageAccount?.id, relayRunning, autoRunning) {
        val lastIndex = lastListIndex()
        if (lastIndex >= 0 && displayMessages.isNotEmpty()) {
            // v1.9.165: langsung ke pesan terakhir tanpa animasi;
            // animateScrollToItem membuat daftar terlihat melompat.
            listState.scrollToItem(lastIndex, Int.MAX_VALUE)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Mused v0.1.1: header horizontal gaya simulasi — kembali,
        // foto, nama + rincian, aksi kanan; bukan lagi vertikal tengah.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali",
                    tint = MuseColors.Teal
                )
            }
            if (group.privateAccountId == null) {
                AccountAvatar(
                    account = null,
                    label = "grup-${group.id}",
                    size = 42.dp,
                    ringColor = MuseColors.Teal,
                    showRing = false,
                    shadowElevation = 10.dp,
                    onClick = {
                        groupPhotoPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    onLongClick = { groupTitleMenu = true }
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {},
                            onLongClick = {
                                if (group.privateAccountId == null) groupTitleMenu = true
                            }
                        )
                ) {
                    Text(
                        text = group.name,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = MuseColors.TealInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (group.privateAccountId != null) "chat pribadi"
                                else "${members.size} anggota • " +
                                (if (group.transportMode == "bridge") "bridge" else if (group.transportMode == "realtime") "SKY" else if (group.relayEnabled) "rotasi" else "grup lokal"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MuseColors.TealInk
                        )
                        // v1.9.11: indikator status rotasi di samping tulisan mode.
                        // v1.9.130: sembunyi di mode Bridge.
                        if (group.transportMode != "bridge" &&
                            group.transportMode != "realtime") Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clickable { onWakeAll() },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (relayRunning || autoRunning) MuseColors.Teal
                                        else MuseColors.TextMuted
                                    )
                                    .border(1.5.dp, MuseColors.CanvasBg, CircleShape)
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = groupTitleMenu,
                    onDismissRequest = { groupTitleMenu = false },
                    containerColor = MuseColors.CanvasBg
                ) {
                    DropdownMenuItem(
                        text = { Text("Ganti PP") },
                        onClick = {
                            groupTitleMenu = false
                            groupPhotoPicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = MuseColors.TextSecondary)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("edit nama") },
                        onClick = { groupTitleMenu = false; editGroupMode = "nama" },
                        leadingIcon = {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = MuseColors.TextSecondary)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit anggota") },
                        onClick = { groupTitleMenu = false; editGroupMode = "anggota" },
                        leadingIcon = {
                            Icon(Icons.Rounded.Groups, contentDescription = null, tint = MuseColors.TextSecondary)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Hapus grup") },
                        onClick = { groupTitleMenu = false; confirmDelete = true },
                        leadingIcon = {
                            Icon(Icons.Rounded.Close, contentDescription = null, tint = MuseColors.DangerRed)
                        }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = { showTaskDialog = true },
                    shape = CircleShape,
                    color = Color.Transparent,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier.size(14.dp).clip(CircleShape).background(taskDotColor)
                        )
                    }
                }
                // v1.9.130: pencarian tanpa border/background; titik tugas,
                // pencarian, dan setting dirapatkan.
                Surface(
                    onClick = {
                        showChatSearch = !showChatSearch
                        if (!showChatSearch) chatQuery = ""
                    },
                    shape = CircleShape,
                    color = Color.Transparent,
                    shadowElevation = 0.dp,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari di grup ini",
                            tint = MuseColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { relayPanelExpanded = !relayPanelExpanded },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Pengaturan rotasi",
                        tint = MuseColors.Teal
                    )
                }
            }
        }

        if (showChatSearch) {
            OutlinedTextField(
                value = chatQuery,
                onValueChange = { chatQuery = it },
                placeholder = { Text("Cari di grup ini") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MuseColors.Teal) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp),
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
            Spacer(modifier = Modifier.height(8.dp))
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(members, key = { it.id }) { member ->
                // v1.9.129: avatar M di chip anggota dihapus, cukup nama + titel.
                // v1.9.159: history aktif di belakang nama, satu baris
                // ringkas (mis. "NFD 27 d") — bukan di bawah nama.
                // v1.9.171: yang diberi pil nama anggota (+ history),
                // titel tampil teks biasa tanpa pil di luar pil nama.
                Surface(
                    onClick = { onOpenAccount(member) },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MuseColors.SurfaceWhite,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = member.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (member.id == activeMember?.id) FontWeight.Bold else FontWeight.Normal,
                                    color = if (member.id == activeMember?.id) Color(0xFF2ECC71) else MuseColors.TextPrimary,
                                    maxLines = 1
                                )
                                lastActiveByMemberId[member.id]?.let { lastMs ->
                                    MemberAgoLabel(lastMs = lastMs)
                                }
                            }
                        }
                        if (member.title.isNotBlank()) {
                            Text(
                                text = member.title,
                                fontSize = 11.sp,
                                color = Color(0xFFF6B531),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (relayPanelExpanded) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
            shape = RoundedCornerShape(16.dp),
            color = if (group.relayEnabled) MuseColors.TealBg else MuseColors.SurfaceWhite,
            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Rotasi",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MuseColors.TextPrimary
                    )
                    IconButton(
                        onClick = { showRelayInfo = true },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "Tentang rotasi",
                            tint = MuseColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        onClick = onDownloadTranscript,
                        shape = RoundedCornerShape(50),
                        color = MuseColors.Teal,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "Isi chat",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.OnTeal
                        )
                    }
                    Surface(
                        onClick = onDownloadTechLog,
                        shape = RoundedCornerShape(50),
                        color = MuseColors.Teal,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "Log bug",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.OnTeal
                        )
                    }
                    Surface(
                        onClick = onShareTechLog,
                        shape = RoundedCornerShape(50),
                        color = MuseColors.Teal,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "Log lag",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.OnTeal
                        )
                    }
                    Surface(
                        onClick = { confirmDelete = true },
                        shape = RoundedCornerShape(50),
                        color = MuseColors.Teal,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "Hapus grup",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.OnTeal
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Mode",
                        fontSize = 11.sp,
                        color = MuseColors.TextSecondary
                    )
                    listOf(
                        "webview" to "WebView",
                        "bridge" to "Bridge",
                        "realtime" to "SKY"
                    ).forEach { (mode, label) ->
                        val selected = group.transportMode == mode
                        Surface(
                            onClick = { onSetTransportMode(mode) },
                            shape = RoundedCornerShape(50),
                            color = if (selected) MuseColors.Teal else MuseColors.SurfaceWhite,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MuseColors.OnTeal else MuseColors.TextPrimary
                            )
                        }
                    }
                }
                if (group.transportMode == "bridge") {
                    Text(
                        text = "Pesan dikirim ke ruang Muse Talk Bridge. Isi Supabase di Pengaturan global.",
                        fontSize = 11.sp,
                        color = MuseColors.TextSecondary
                    )
                }
                if (group.transportMode == "realtime") {
                    Text(
                        text = "Pesan dikirim ke SKY room \"${com.mused.multi.MuseRealtimeClient.roomForGroup(group.name)}\". Isi Supabase di Pengaturan global.",
                        fontSize = 11.sp,
                        color = MuseColors.TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = { showTeamDialog = true },
                        shape = RoundedCornerShape(50),
                        color = MuseColors.Teal,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "Fitur tim",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.OnTeal
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = group.relayEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                if (autoRunning) onStopAutoMode()
                                if (relayRunning) onStopRelay()
                                onToggleRelay(false, group.relayRounds)
                            } else {
                                onToggleRelay(true, group.relayRounds)
                            }
                        }
                    )
                    Text(
                        text = "Pesan diteruskan ke setiap anggota",
                        fontSize = 11.sp,
                        color = MuseColors.TextSecondary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                }
                if (group.relayEnabled) {
                    if (!group.qaMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Putaran:",
                            fontSize = 11.sp,
                            color = MuseColors.TextSecondary
                        )
                        Surface(
                            onClick = {
                                if (!relayRunning) {
                                    roundsInput = group.relayRounds.toString()
                                    editRounds = true
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = MuseColors.Teal,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            Text(
                                text = "${group.relayRounds}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MuseColors.OnTeal
                            )
                        }
                        if (relayRunning) {
                            Spacer(modifier = Modifier.weight(1f))
                            TextButton(onClick = onStopRelay) {
                                Text("Berhenti", color = MuseColors.DangerInk, fontSize = 12.sp)
                            }
                        }
                    }
                    }
                }
                if (group.relayEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Mode Tanya Jawab",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MuseColors.TextPrimary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = group.qaMode,
                            onCheckedChange = { enabled ->
                                if (!relayRunning) onSetQaMode(enabled)
                            }
                        )
                        Text(
                            text = "Tiap anggota langsung jawab pertanyaan",
                            fontSize = 11.sp,
                            color = MuseColors.TextSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    // v1.9.59: giliran + jeda respon + tombol otomatis
                    // jadi SATU baris bersebelahan (Yagi: "Jadikan
                    // besebalahan / giliran __ respos__ otomatis").
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Rotasi",
                            fontSize = 11.sp,
                            color = MuseColors.TextSecondary
                        )
                        // v1.9.58: giliran isi manual — pil tetap (Yagi:
                        // "Input nomer pil ok"); ketuk pil untuk ketik
                        // angka sendiri (1–100), pil 10/25/50/100 dibuang.
                        Surface(
                            onClick = {
                                turnsInput = group.autoMaxTurns.toString()
                                editTurns = true
                            },
                            shape = RoundedCornerShape(50),
                            color = MuseColors.Teal,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            // v1.9.60: simbol pensil dibuang (Yagi) — pil
                            // tetap bisa diketuk untuk isi angka.
                            Text(
                                text = "${group.autoMaxTurns}",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MuseColors.OnTeal
                            )
                        }
                        Text(
                            text = "respon",
                            fontSize = 11.sp,
                            color = MuseColors.TextSecondary
                        )
                        // v1.9.58: jeda isi manual — sama seperti giliran;
                        // pil 5/15/30 dtk dibuang.
                        Surface(
                            onClick = {
                                delayInput = group.autoDelaySec.toString()
                                editDelay = true
                            },
                            shape = RoundedCornerShape(50),
                            color = MuseColors.Teal,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            Text(
                                text = "${group.autoDelaySec} dtk",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MuseColors.OnTeal
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Jawab otomatis",
                            fontSize = 11.sp,
                            color = MuseColors.TextSecondary
                        )
                        Surface(
                            onClick = {
                                when {
                                    autoRunning -> onStopAutoMode()
                                    !relayRunning -> onStartAutoMode()
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = when {
                                autoRunning -> MuseColors.Teal
                                relayRunning -> MuseColors.SurfaceSand
                                else -> MuseColors.DangerRed
                            },
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            Text(
                                text = if (autoRunning) "On" else "Off",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    autoRunning -> MuseColors.OnTeal
                                    relayRunning -> MuseColors.TextMuted
                                    else -> MuseColors.Ink
                                }
                            )
                        }
                    }
                }
                if (editRounds) {
                    val parsed = roundsInput.trim().toIntOrNull()
                    val valid = parsed != null && parsed in 1..100
                    AlertDialog(
                        onDismissRequest = { editRounds = false },
                        containerColor = MuseColors.SurfaceWhite,
                        title = {
                            Text(
                                text = "Putaran",
                                style = MaterialTheme.typography.titleMedium,
                                color = MuseColors.Ink
                            )
                        },
                        text = {
                            OutlinedTextField(
                                value = roundsInput,
                                onValueChange = { if (it.length <= 3 && it.all { c -> c.isDigit() }) roundsInput = it },
                                singleLine = true,
                                label = { Text("Jumlah putaran (1–100)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                                onClick = {
                                    if (valid) {
                                        onToggleRelay(true, parsed!!.coerceIn(1, 100))
                                        editRounds = false
                                    }
                                },
                                enabled = valid
                            ) {
                                Text("OK", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { editRounds = false }) {
                                Text("Batal", color = MuseColors.TextSecondary)
                            }
                        }
                    )
                }
                // v1.9.58: dialog isi manual giliran (1–100) dan jeda
                // respon dalam detik (0–120); Simpan aktif cuma kalau
                // angkanya valid.
                if (editTurns) {
                    val parsed = turnsInput.trim().toIntOrNull()
                    val valid = parsed != null && parsed in 1..100
                    AlertDialog(
                        onDismissRequest = { editTurns = false },
                        containerColor = MuseColors.SurfaceWhite,
                        title = {
                            Text(
                                text = "Rotasi",
                                style = MaterialTheme.typography.titleMedium,
                                color = MuseColors.Ink
                            )
                        },
                        text = {
                            OutlinedTextField(
                                value = turnsInput,
                                onValueChange = { if (it.length <= 3 && it.all { c -> c.isDigit() }) turnsInput = it },
                                singleLine = true,
                                label = { Text("Jumlah rotasi (1–100)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                                onClick = {
                                    if (valid) {
                                        onSetAutoSettings(parsed!!.coerceIn(1, 100), group.autoDelaySec)
                                        editTurns = false
                                    }
                                },
                                enabled = valid
                            ) {
                                Text("OK", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { editTurns = false }) {
                                Text("Batal", color = MuseColors.TextSecondary)
                            }
                        }
                    )
                }
                if (editDelay) {
                    val parsed = delayInput.trim().toIntOrNull()
                    val valid = parsed != null && parsed in 0..120
                    AlertDialog(
                        onDismissRequest = { editDelay = false },
                        containerColor = MuseColors.SurfaceWhite,
                        title = {
                            Text(
                                text = "respon",
                                style = MaterialTheme.typography.titleMedium,
                                color = MuseColors.Ink
                            )
                        },
                        text = {
                            OutlinedTextField(
                                value = delayInput,
                                onValueChange = { if (it.length <= 3 && it.all { c -> c.isDigit() }) delayInput = it },
                                singleLine = true,
                                label = { Text("Jeda dalam detik (0–120)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                                onClick = {
                                    if (valid) {
                                        onSetAutoSettings(group.autoMaxTurns, parsed!!.coerceIn(0, 120))
                                        editDelay = false
                                    }
                                },
                                enabled = valid
                            ) {
                                Text("OK", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { editDelay = false }) {
                                Text("Batal", color = MuseColors.TextSecondary)
                            }
                        }
                    )
                }
            }
        }
        }

        // v1.9.23: banner status "Menunggu balasan …" dihapus atas
        // permintaan Yagi — status lari tetap terlihat dari gelembung
        // "Rotasi dimulai/selesai", indikator mengetik, dan titik di
        // header grup.

        // Panggung rotasi tidak lagi di sini (v1.7.0): WebView giliran
        // tinggal di RelayStageHost di root Activity, supaya pindah tab atau
        // tutup layar grup tidak melepasnya dari jendela. Di sini tinggal
        // indikator mengetik di bawah.
        val stableOnOpenAttachment by rememberUpdatedState(onOpenAttachment)
        val bubbleOnOpenAttachment = remember { { uri: String -> stableOnOpenAttachment(uri) } }
        val bubbleOnReply = remember { { m: LocalGroupMessage -> replyTarget = m } }
        val bubbleOnCopy = remember { { m: LocalGroupMessage -> copyMessages(listOf(m)) } }
        val bubbleOnSelect = remember { { m: LocalGroupMessage -> selectedMessageIds = setOf(m.id) } }
        val bubbleOnToggleSelect = remember { { m: LocalGroupMessage ->
            selectedMessageIds = if (m.id in selectedMessageIds) selectedMessageIds - m.id
            else selectedMessageIds + m.id
        } }
        val bubbleOnEdit = remember { { m: LocalGroupMessage -> editTarget = m; editText = m.text } }
        // v1.9.170: ketuk kotak kutipan -> lompat + highlight pesan asli
        // (cocokkan nama pengirim + isi; cari terdekat sebelum pesan ini).
        val bubbleOnQuoteClick = { from: LocalGroupMessage, label: String, quoted: String ->
            runCatching {
                fun norm(t: String) = t.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
                val q = norm(quoted)
                if (q.isNotEmpty()) {
                    val fromIndex = visibleMessages.indexOfFirst { it.id == from.id }
                    val candidates = visibleMessages.withIndex().filter { (i, m) ->
                        m.id != from.id && m.senderId != "system" &&
                            (m.senderLabel.equals(label, ignoreCase = true) ||
                                (label.equals("Bos", ignoreCase = true) && m.senderId == "user") ||
                                m.senderId.removePrefix("bridge:").equals(label, ignoreCase = true))
                    }
                    fun body(m: LocalGroupMessage) = norm(BridgeQuote.displayText(m.text))
                    val exact = candidates.filter { body(it.value) == q }
                    val prefix = candidates.filter {
                        val b = body(it.value); b.startsWith(q) || q.startsWith(b)
                    }
                    val pool = exact.ifEmpty { prefix }
                    val target = pool.filter { fromIndex < 0 || it.index < fromIndex }
                        .maxByOrNull { it.index } ?: pool.minByOrNull { it.index }
                    if (target != null) {
                        val needed = visibleMessages.size - target.index
                        if (needed > showCount) showCount = needed + 20
                        highlightedMessageId = target.value.id
                        chatScope.launch {
                            delay(350)
                            val shown = visibleMessages.takeLast(showCount)
                            val displayIndex = shown.indexOfFirst { it.id == target.value.id }
                            if (displayIndex >= 0) {
                                val loadOlder = if (shown.size < visibleMessages.size) 1 else 0
                                listState.scrollToItem(loadOlder + displayIndex)
                            }
                        }
                    }
                }
            }
            Unit
        }
        if (pinnedMessage != null) {
            Surface(
                onClick = {
                    highlightedMessageId = pinnedMessage.messageId
                    val idx = displayMessages.indexOfFirst { it.id == pinnedMessage.messageId }
                    if (idx >= 0) {
                        val loadOlder = if (displayMessages.size < visibleMessages.size) 1 else 0
                        chatScope.launch {
                            listState.scrollToItem(loadOlder + idx)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                // v1.9.175: background teks pin transparan (permintaan Bos).
                color = Color.Transparent,
                border = BorderStroke(1.dp, MuseColors.Teal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("📌", fontSize = 14.sp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pesan dipin • ${pinnedMessage.label}", fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, color = MuseColors.TealInk)
                        Text(pinnedMessage.text, fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = MuseColors.TextPrimary)
                    }
                    TextButton(onClick = {
                        TeamStore.sendMarker(context, TeamStore.unpinMessage(context, group.name))
                        TeamStore.sendMarker(context, "📌 Pin dilepas oleh Bos.")
                        teamTick++
                    }) { Text("Lepas", color = MuseColors.Teal, fontSize = 12.sp) }
                }
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (displayMessages.size < visibleMessages.size) {
                item(key = "load_older") {
                    TextButton(onClick = { showCount += 200 }) {
                        Text("Muat pesan lama", color = MuseColors.Teal, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (visibleMessages.isEmpty()) {
                item(key = "chat_empty") {
                    Text(
                        text = if (chatQuery.isBlank()) {
                            "Belum ada pesan. Tulis pesan pertama di bawah."
                        } else {
                            "Tidak ada pesan yang cocok dengan pencarian."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MuseColors.TextMuted
                    )
                }
            }
            items(displayMessages, key = { it.id }, contentType = { "group_message" }) { message ->
                MessageBubble(
                    message = message,
                    member = memberById[message.senderId]
                        ?: memberByName[message.senderLabel.lowercase()],
                    answered = message.senderId == "user" &&
                        (messageIndexById[message.id] ?: -1) in 0 until lastReplyIndex,
                    onOpenAttachment = bubbleOnOpenAttachment,
                    onReply = bubbleOnReply,
                    selected = message.id in selectedMessageIds ||
                        message.id == highlightedMessageId,
                    selectionMode = selectedMessageIds.isNotEmpty(),
                    onCopy = bubbleOnCopy,
                    onSelect = bubbleOnSelect,
                    onToggleSelect = bubbleOnToggleSelect,
                    onEdit = bubbleOnEdit,
                    onPin = { m ->
                        TeamStore.sendMarker(context, TeamStore.pinMessage(
                            context, group.id, group.name, m.id, m.senderLabel, m.text))
                        TeamStore.sendMarker(context,
                            "📌 Pesan dipin oleh Bos: ${m.senderLabel}: ${BridgeQuote.displayText(m.text).take(200)}")
                        teamTick++
                    },
                    onQuoteClick = bubbleOnQuoteClick,
                    profileMessages = profileMessages,
                    sharedGroups = allGroups.filter { grp ->
                        grp.privateAccountId == null && (
                            grp.id == group.id ||
                                memberById[message.senderId]?.id in grp.memberIds ||
                                memberByName[message.senderLabel.lowercase()]?.id in grp.memberIds
                            )
                    },
                    onOpenPrivateSender = onOpenPrivateSender,
                    onChangeAccountPhoto = onChangeAccountPhoto,
                    onChangeSenderPhoto = onChangeSenderPhoto
                )
            }
            items(groupPolls.distinctBy { it.id }, key = { "poll_" + it.id }) { poll ->
                PollBubble(poll = poll, onVote = { index ->
                    TeamStore.sendMarker(context, TeamStore.votePoll(context, poll.id, index, group.name))
                    teamTick++
                })
            }
            if ((relayRunning || autoRunning) && relayStageAccount != null) {
                item(key = "typing_indicator") {
                    TypingIndicator(member = relayStageAccount)
                }
            }
        }

        if (selectedMessageIds.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
                color = MuseColors.SurfaceWhite,
                border = BorderStroke(1.dp, MuseColors.Teal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${selectedMessageIds.size} dipilih",
                        fontWeight = FontWeight.Bold,
                        color = MuseColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        copyMessages(messages.filter { it.id in selectedMessageIds })
                        selectedMessageIds = emptySet()
                    }) { Text("Salin", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
                    TextButton(onClick = { selectedMessageIds = emptySet() }) {
                        Text("Batal", color = MuseColors.TextSecondary)
                    }
                }
            }
        }

        if (pendingAttachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pendingAttachments, key = { it.uri.toString() }) { att ->
                    PendingAttachmentChip(
                        attachment = att,
                        onRemove = { onRemovePendingAttachment(att) }
                    )
                }
            }
        }

        if (replyTarget != null) {
            val target = replyTarget!!
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(12.dp),
                color = MuseColors.SurfaceSand
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Membalas ${target.senderLabel}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.Teal
                        )
                        Text(
                            text = BridgeQuote.displayText(target.text).ifBlank { target.attachmentName ?: "Lampiran" },
                            fontSize = 12.sp,
                            color = MuseColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { replyTarget = null },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Batalkan balasan",
                            tint = MuseColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // v1.9.165: composer terpisah — state draft di dalamnya,
        // ketikan tidak lagi recompose seluruh layar chat (berkedip).
        // v1.9.166: imePadding dipindah ke pembungkus composer yang
        // membaca inset IME langsung; boolean derivedStateOf v1.9.165
        // membuat composer tidak naik saat keyboard muncul di HP Bos.
        ComposerImeContainer {
        GroupComposer(
            members = members,
            telegram = telegram,
            hasPendingAttachment = pendingAttachments.isNotEmpty(),
            onSendText = { text ->
                onSend(text, pendingAttachments, replyTarget)
                replyTarget = null
            },
            onTakePhoto = onTakePhoto,
            onPickPhoto = onPickPhoto,
            onPickVideo = onPickVideo,
            onPickAudio = onPickAudio,
            onPickFile = onPickFile,
            onCreatePoll = { question, options ->
                TeamStore.sendMarker(context,
                    TeamStore.addPoll(context, group.id, group.name, question, options))
                teamTick++
            }
        )
        }
    }

    if (showTeamDialog) {
        TeamFeaturesDialog(
            group = group,
            messages = messages,
            memberNames = remember(baseMembers) {
                baseMembers.flatMap { listOfNotNull(it.label, it.detectedName) }
            },
            onDismiss = { showTeamDialog = false }
        )
    }

    if (showTaskDialog) {
        val taskMessages = messages.filter { message ->
            message.senderId.startsWith("bridge:") &&
                (message.text.contains("progres:", ignoreCase = true) ||
                    message.text.contains("jadi:", ignoreCase = true) ||
                    message.text.contains("stuck:", ignoreCase = true) ||
                    message.text.contains("gagal:", ignoreCase = true))
        }
        val latestPerMember = taskMessages
            .filter { it.id !in hiddenTaskIds }
            .groupBy { it.senderLabel }
            .values.map { it.last() }
            .sortedByDescending { it.epochMs }
        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            containerColor = MuseColors.SurfaceWhite,
            title = { Text("Tugas lagi dikerjakan", color = MuseColors.Ink) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (latestPerMember.isEmpty()) {
                        Text("Belum ada tugas yang dilaporkan.", color = MuseColors.TextSecondary)
                    }
                    latestPerMember.forEach { message ->
                        val lower = message.text.lowercase()
                        val dotColor = when {
                            lower.contains("gagal:") -> Color.Black
                            lower.contains("stuck:") -> MuseColors.DangerRed
                            lower.contains("jadi:") -> Color(0xFF22C55E)
                            else -> Color(0xFFF6B531)
                        }
                        Box {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = {},
                                onLongClick = { taskMenuFor = message }
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Column {
                                Text(
                                    text = message.senderLabel,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lower.contains("gagal:")) MuseColors.TextMuted else dotColor
                                )
                                Text(message.text, color = MuseColors.TextSecondary, fontSize = 13.sp)
                            }
                        }
                        DropdownMenu(
                            expanded = taskMenuFor?.id == message.id,
                            onDismissRequest = { taskMenuFor = null },
                            containerColor = MuseColors.CanvasBg
                        ) {
                            DropdownMenuItem(
                                text = { Text("Hapus") },
                                onClick = {
                                    val updated = hiddenTaskIds + message.id
                                    hiddenTaskIds = updated
                                    context.getSharedPreferences("muse_multi_hidden_tasks", android.content.Context.MODE_PRIVATE)
                                        .edit().putStringSet("ids", updated).apply()
                                    taskMenuFor = null
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Tag trigger") },
                                onClick = {
                                    taskMenuFor = null
                                    showTaskDialog = false
                                    onSend("@${message.senderLabel} udah nyampe mana prosesnya", emptyList(), null)
                                }
                            )
                        }
                        }
                    }
                    Spacer(modifier = Modifier.height(44.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("berjalan", Color(0xFFF6B531), Color(0xFFF6B531)),
                            Triple("stuk", MuseColors.DangerRed, MuseColors.DangerRed),
                            Triple("selesai", Color(0xFF22C55E), Color(0xFF22C55E)),
                            Triple("gagal", Color.Black, MuseColors.TextPrimary)
                        ).forEach { (label, dotColor, textColor) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(8.dp).clip(CircleShape)
                                        .background(dotColor)
                                        .border(0.5.dp, MuseColors.TextMuted, CircleShape)
                                )
                                Text(text = label, color = textColor, fontSize = 11.sp)
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = { showTaskDialog = false }) { Text("Tutup") }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (editTarget != null) {
        val target = editTarget!!
        val canSave = editText.isNotBlank() || target.attachmentUri != null
        AlertDialog(
            onDismissRequest = { editTarget = null },
            containerColor = MuseColors.SurfaceWhite,
            title = { Text("Edit pesan", color = MuseColors.Ink) },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 6,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MuseColors.Teal,
                        unfocusedBorderColor = MuseColors.BorderStrong,
                        focusedTextColor = MuseColors.Ink,
                        unfocusedTextColor = MuseColors.Ink,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        cursorColor = MuseColors.Teal
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEdit(target, editText.trim())
                        editTarget = null
                    },
                    enabled = canSave
                ) { Text("Simpan", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editTarget = null }) {
                    Text("Batal", color = MuseColors.TextSecondary)
                }
            }
        )
    }

    if (editGroupMode != null) {
        CreateGroupDialog(
            accounts = accounts,
            onDismiss = { editGroupMode = null },
            onCreate = { name, memberIds ->
                onUpdateGroup(group, name, memberIds)
                editGroupMode = null
            },
            initialName = group.name,
            initialSelectedIds = group.memberIds.toSet(),
            dialogTitle = if (editGroupMode == "nama") "Edit nama" else "Anggota",
            confirmLabel = "Simpan",
            showName = editGroupMode == "nama",
            showMembers = editGroupMode == "anggota"
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus grup?") },
            text = { Text("Grup \"${group.name}\" dan semua pesannya akan dihapus dari perangkat ini.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text("Hapus", color = MuseColors.DangerInk)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showRelayInfo) {
        AlertDialog(
            onDismissRequest = { showRelayInfo = false },
            title = { Text("Rotasi") },
            text = {
                Text(
                    "Pesan yang kamu kirim diteruskan ke sesi muse.ai tiap akun anggota secara bergiliran, " +
                        "dan balasan mereka muncul di sini. Tetap di halaman grup ini selama rotasi berjalan.\n\n" +
                        "Mode Tanya Jawab: tiap anggota menjawab pertanyaanmu langsung (satu putaran, tiap anggota jawab sekali), " +
                        "tanpa menanggapi jawaban anggota lain.\n\n" +
                        "Mode Otomatis: akun anggota terus saling membalas sendiri di latar belakang (riset) " +
                        "sampai batas giliran tercapai. Transkrip tersimpan otomatis di log.txt."
                )
            },
            confirmButton = {
                TextButton(onClick = { showRelayInfo = false }) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
private fun TypingIndicator(member: MuseAccount) {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AccountAvatar(
            account = member,
            label = member.label,
            size = 30.dp,
            ringColor = member.accentColor,
            showRing = false
        )
        Column(modifier = Modifier.weight(1f)) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 18.dp
                ),
                color = MuseColors.SurfaceWhite,
                border = BorderStroke(1.dp, MuseColors.BorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    repeat(3) { index ->
                        val dotAlpha by transition.animateFloat(
                            initialValue = 0.25f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(
                                    durationMillis = 480,
                                    delayMillis = index * 160
                                ),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "typingDot$index"
                        )
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(dotAlpha)
                                .clip(CircleShape)
                                .background(MuseColors.TextSecondary)
                        )
                    }
                    Text(
                        text = "${member.label} sedang mengetik…",
                        fontSize = 12.sp,
                        color = MuseColors.TextSecondary,
                        modifier = Modifier.padding(start = 5.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(32.dp))
    }
}

@Composable
private fun attachmentBitmap(context: Context, uriString: String): ImageBitmap? {
    var remoteBitmap by remember(uriString) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uriString) {
        if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
            remoteBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = URL(uriString).openStream().use { it.readBytes() }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    val largest = maxOf(bounds.outWidth, bounds.outHeight)
                    while (largest / sample > 1024) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
        return remoteBitmap
    }
    return remember(uriString) {
        runCatching {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val largest = maxOf(bounds.outWidth, bounds.outHeight)
            while (largest / sample > 1024) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }?.asImageBitmap()
        }.getOrNull()
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> ""
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}

@Composable
private fun PendingAttachmentChip(
    attachment: GroupAttachment,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isImage = (attachment.mime ?: "").startsWith("image/")
    Surface(
        modifier = modifier.width(220.dp),
        shape = RoundedCornerShape(14.dp),
        color = MuseColors.SurfaceSand,
        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isImage) {
                val bitmap = attachmentBitmap(context, attachment.uri.toString())
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = attachment.name,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = MuseColors.Teal,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MuseColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatSize(attachment.size),
                    fontSize = 11.sp,
                    color = MuseColors.TextSecondary
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Hapus lampiran",
                    tint = MuseColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Menyalin lampiran grup ke folder Unduhan publik (di thread latar) agar
 * pemilik bisa membuka/melihatnya dari aplikasi lain. Nama dibuat unik bila
 * sudah ada file dengan nama yang sama.
 */
private fun downloadAttachment(context: Context, uriString: String, fileName: String?) {
    Thread {
        val main = Handler(Looper.getMainLooper())
        try {
            val uri = Uri.parse(uriString)
            val base = (fileName?.takeIf { it.isNotBlank() } ?: "lampiran")
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloads.exists()) downloads.mkdirs()
            var target = File(downloads, base)
            var n = 1
            while (target.exists()) {
                val stem = base.substringBeforeLast('.', base)
                val ext = base.substringAfterLast('.', "")
                target = File(
                    downloads,
                    if (ext.isEmpty() || ext == base) "$stem ($n)" else "$stem ($n).$ext"
                )
                n++
            }
            val input = if (uri.scheme == "http" || uri.scheme == "https") {
                URL(uriString).openStream()
            } else if (uri.scheme == "file") {
                FileInputStream(File(uri.path ?: throw IllegalStateException("path kosong")))
            } else {
                context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("tidak bisa membaca file")
            }
            input.use { src ->
                FileOutputStream(target).use { dst -> src.copyTo(dst) }
            }
            main.post {
                Toast.makeText(context, "Tersimpan di Unduhan: ${target.name}", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            main.post {
                Toast.makeText(context, "Gagal mengunduh: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }.start()
}


@Composable
private fun AnimatedAttachment(uriString: String, modifier: Modifier = Modifier) {
    var bytes by remember(uriString) { mutableStateOf<ByteArray?>(null) }
    LaunchedEffect(uriString) {
        if (uriString.startsWith("http")) {
            bytes = withContext(Dispatchers.IO) { runCatching { URL(uriString).openStream().use { it.readBytes() } }.getOrNull() }
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && (!uriString.startsWith("http") || bytes != null)) {
        AndroidView(factory = { ctx ->
            ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        }, update = { view ->
            runCatching {
                val source = if (uriString.startsWith("http")) ImageDecoder.createSource(ByteBuffer.wrap(bytes!!))
                    else ImageDecoder.createSource(view.context.contentResolver, Uri.parse(uriString))
                val drawable = ImageDecoder.decodeDrawable(source)
                view.setImageDrawable(drawable)
                (drawable as? AnimatedImageDrawable)?.start()
            }
        }, modifier = modifier)
    }
}

@Composable
private fun AttachmentView(message: LocalGroupMessage, onOpenAttachment: (String) -> Unit) {
    val atts = message.effectiveAttachments()
    if (atts.isEmpty()) return
    val context = LocalContext.current
    val images = atts.filter { (it.mime ?: "").startsWith("image/") }
    val files = atts.filterNot { (it.mime ?: "").startsWith("image/") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // v1.9.178: album foto — grid 2 kolom (1 foto tampil lebar).
        images.chunked(2).forEach { rowImages ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowImages.forEach { att ->
                    Box(modifier = Modifier.weight(1f)) {
                        val bitmap = attachmentBitmap(context, att.uri)
                        Surface(
                            onClick = { onOpenAttachment(att.uri) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, MuseColors.Teal),
                            color = MuseColors.SurfaceSand
                        ) {
                            if ((att.mime ?: "").contains("gif", true) || att.uri.contains(".gif", true)) {
                                AnimatedAttachment(att.uri, Modifier.fillMaxWidth().height(if (images.size == 1) 240.dp else 140.dp))
                            } else if (bitmap != null) {
                                Image(
                                    bitmap = bitmap,
                                    contentDescription = att.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (images.size == 1) 240.dp else 140.dp),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (images.size == 1) 240.dp else 140.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = att.name ?: "Foto",
                                        fontSize = 12.sp,
                                        color = MuseColors.TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (rowImages.size == 1 && images.size > 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        files.forEach { att ->
            val isVideo = (att.mime ?: "").startsWith("video/")
            Surface(
                onClick = { onOpenAttachment(att.uri) },
                shape = RoundedCornerShape(12.dp),
                color = MuseColors.SurfaceSand,
                border = BorderStroke(1.5.dp, MuseColors.Teal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.PlayArrow else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MuseColors.Teal,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = att.name ?: "Lampiran",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (att.size > 0) {
                            Text(
                                text = formatSize(att.size),
                                fontSize = 11.sp,
                                color = MuseColors.TextSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = { downloadAttachment(context, att.uri, att.name) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Unduh",
                            tint = MuseColors.Teal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuoteBlock(label: String, text: String, onClick: () -> Unit = {}) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(bottom = 4.dp)
            .background(MuseColors.SurfaceSand, RoundedCornerShape(18.dp))
            .border(1.dp, MuseColors.Teal, RoundedCornerShape(18.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(30.dp)
                .background(MuseColors.Teal, RoundedCornerShape(2.dp))
        )
        Column {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MuseColors.Teal
            )
            Text(
                text = text,
                fontSize = 12.sp,
                color = MuseColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun linkedMessageText(text: String, linkColor: Color): AnnotatedString {
    val pattern = Regex("""(https?://|www\.)[^\s]+|@[A-Za-z0-9_.-]+""", RegexOption.IGNORE_CASE)
    return buildAnnotatedString {
        var cursor = 0
        for (match in pattern.findAll(text)) {
            val raw = match.value
            val trimmed = raw.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            if (trimmed.isEmpty()) continue
            append(text.substring(cursor, match.range.first))
            if (trimmed.startsWith("@")) {
                withStyle(
                    SpanStyle(color = linkColor, fontWeight = FontWeight.Bold)
                ) {
                    append(trimmed)
                }
            } else {
                val url = if (trimmed.startsWith("www.", ignoreCase = true)) {
                    "https://$trimmed"
                } else {
                    trimmed
                }
                withLink(
                    LinkAnnotation.Url(
                        url,
                        TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                ) {
                    append(trimmed)
                }
            }
            cursor = match.range.first + trimmed.length
        }
        append(text.substring(cursor))
    }
}

@Composable
private fun RoleBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MuseColors.TealBg,
        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = MuseColors.TealInk
        )
    }
}

@Composable
private fun MessageActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onCopy: () -> Unit,
    onSelect: () -> Unit,
    canEdit: Boolean = false,
    onEdit: () -> Unit = {},
    onPin: () -> Unit = {}
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = MuseColors.CanvasBg
    ) {
        DropdownMenuItem(
            text = { Text("Balas", color = MuseColors.TextPrimary) },
            onClick = { onDismiss(); onReply() }
        )
        DropdownMenuItem(
            text = { Text("Salin", color = MuseColors.TextPrimary) },
            onClick = { onDismiss(); onCopy() }
        )
        DropdownMenuItem(
            text = { Text("Pin", color = MuseColors.TextPrimary) },
            onClick = { onDismiss(); onPin() }
        )
        DropdownMenuItem(
            text = { Text("Pilih", color = MuseColors.TextPrimary) },
            onClick = { onDismiss(); onSelect() }
        )
        if (canEdit) {
            DropdownMenuItem(
                text = { Text("Edit", color = MuseColors.TextPrimary) },
                onClick = { onDismiss(); onEdit() }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: LocalGroupMessage,
    member: MuseAccount?,
    answered: Boolean,
    onOpenAttachment: (String) -> Unit,
    onReply: (LocalGroupMessage) -> Unit,
    selected: Boolean,
    selectionMode: Boolean,
    onCopy: (LocalGroupMessage) -> Unit,
    onSelect: (LocalGroupMessage) -> Unit,
    onToggleSelect: (LocalGroupMessage) -> Unit,
    onEdit: (LocalGroupMessage) -> Unit,
    onPin: (LocalGroupMessage) -> Unit = {},
    onQuoteClick: (LocalGroupMessage, String, String) -> Unit = { _, _, _ -> },
    profileMessages: () -> List<LocalGroupMessage> = { emptyList() },
    sharedGroups: List<LocalGroup> = emptyList(),
    onOpenPrivateSender: (String, MuseAccount?) -> Unit = { _, _ -> },
    onChangeAccountPhoto: (MuseAccount, String) -> Unit = { _, _ -> },
    onChangeSenderPhoto: (String, String) -> Unit = { _, _ -> }
) {
    var showProfile by remember(message.id) { mutableStateOf(false) }
    var menuExpanded by remember(message.id) { mutableStateOf(false) }
    // v1.9.155: bubble gaya Telegram hanya saat tema Telegram aktif.
    val telegram = ThemeState.current == MuseTheme.TELEGRAM
    // v1.9.167: parse marker kutip saat render juga — pesan yang
    // terimpor sebelum v1.9.166 tersimpan mentah, marker sebaris
    // maupun baris pertama harus jadi kotak kutipan, bukan teks.
    val parsedQuote = remember(message.text) { BridgeQuote.parse(message.text) }
    val displayText = parsedQuote?.text ?: message.text
    val quoteLabel = parsedQuote?.label ?: message.replyToLabel
    val quoteText = parsedQuote?.quotedText ?: message.replyToText
    val messageModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(19.dp))
        .background(if (selected) MuseColors.TealBg else Color.Transparent)
        .combinedClickable(
            onClick = { if (selectionMode) onToggleSelect(message) },
            onLongClick = {
                if (selectionMode) onToggleSelect(message) else menuExpanded = true
            }
        )
        .padding(4.dp)
    if (message.senderId == "system" || message.senderLabel == "Sistem") {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MuseColors.SurfaceSand,
                border = BorderStroke(1.dp, MuseColors.Teal)
            ) {
                Text(
                    text = message.text,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                    color = MuseColors.TextSecondary,
                    // v1.9.24: teks gelembung sistem rata tengah (permintaan
                    // Yagi untuk gelembung "Otomatis rotasi …").
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    if (message.senderId != "user" || member != null) {
        // Balasan akun anggota rotasi: rata kiri dengan identitas akun.
        Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = messageModifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccountAvatar(
                account = member,
                label = message.senderLabel,
                size = 30.dp,
                ringColor = member?.accentColor ?: MuseColors.Teal,
                onClick = { showProfile = true },
                uriOverride = com.mused.multi.ProfilePhotoStore.get(
                    LocalContext.current, message.senderLabel
                ),
                showRing = false
            )
            Column(modifier = Modifier.weight(1f)) {
                if (!telegram) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 2.dp, start = 2.dp)
                ) {
                    // v1.9.159: nama pengirim ikut warna ring profil akun.
                    Text(
                        text = message.senderLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = member?.accentColor ?: MuseColors.TealInk,
                        maxLines = 1
                    )
                    Text(
                        text = "• ${formatTime(message.epochMs)}",
                        fontSize = 10.sp,
                        color = MuseColors.TextMuted,
                        maxLines = 1
                    )
                    val badgeText = member?.title?.takeIf { it.isNotBlank() }
                        ?: null
                    if (badgeText != null) {
                        RoleBadge(text = badgeText)
                    }
                }
                }
                if (quoteText != null) {
                    QuoteBlock(
                        label = quoteLabel ?: "",
                        text = quoteText,
                        onClick = { onQuoteClick(message, quoteLabel ?: "", quoteText) }
                    )
                }
                if (displayText.isNotBlank()) {
                    Surface(
                        shape = if (telegram) RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = 4.dp,
                            bottomEnd = 18.dp
                        ) else RoundedCornerShape(
                            // Mused v0.1.1: radius bubble simulasi — 19dp,
                            // ekor 7dp di bawah kiri (pengirim lain).
                            topStart = 19.dp,
                            topEnd = 19.dp,
                            bottomStart = 7.dp,
                            bottomEnd = 19.dp
                        ),
                        color = if (telegram) Color(0xFF182533) else MuseColors.SurfaceWhite,
                        border = if (telegram) null else BorderStroke(1.5.dp, MuseColors.Teal)
                    ) {
                        if (telegram) {
                            Column(
                                modifier = Modifier.padding(
                                    start = 12.dp, end = 12.dp, top = 7.dp, bottom = 5.dp
                                )
                            ) {
                                Text(
                                    text = message.senderLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = member?.accentColor ?: Color(0xFF2AABEE)
                                )
                                Text(
                                    text = remember(displayText) {
                                        linkedMessageText(displayText, Color(0xFF6AB3F3))
                                    },
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = formatTime(message.epochMs),
                                    fontSize = 10.sp,
                                    color = Color(0xFF6D7F8F),
                                    modifier = Modifier.align(Alignment.End)
                                )
                            }
                        } else {
                            Text(
                                text = remember(displayText) { linkedMessageText(displayText, MuseColors.Teal) },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                color = MuseColors.TextPrimary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                if (message.effectiveAttachments().isNotEmpty()) {
                    AttachmentView(message = message, onOpenAttachment = onOpenAttachment)
                }
            }
            Spacer(modifier = Modifier.width(32.dp))
        }
        MessageActionMenu(
            expanded = menuExpanded,
            onDismiss = { menuExpanded = false },
            onReply = { onReply(message) },
            onCopy = { onCopy(message) },
            onSelect = { onSelect(message) },
            onPin = { onPin(message) }
        )
        }
        if (showProfile) {
            MemberProfileDialog(
                message = message, member = member,
                allMessages = profileMessages(),
                sharedGroups = sharedGroups,
                onMessage = {
                    showProfile = false
                    onOpenPrivateSender(message.senderLabel, member)
                },
                onChangePhoto = { uriString ->
                    if (member != null) onChangeAccountPhoto(member, uriString)
                    else onChangeSenderPhoto(message.senderLabel, uriString)
                }
            ) { showProfile = false }
        }
        return
    }

    Box(
        modifier = messageModifier,
        contentAlignment = Alignment.CenterEnd
    ) {
        Column(horizontalAlignment = Alignment.End) {
            if (quoteText != null) {
                QuoteBlock(
                    label = quoteLabel ?: "",
                    text = quoteText,
                    onClick = { onQuoteClick(message, quoteLabel ?: "", quoteText) }
                )
            }
            if (displayText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(
                        // Mused v0.1.1: radius bubble simulasi — 19dp,
                        // ekor 7dp di bawah kanan (pesan sendiri).
                        topStart = 19.dp,
                        topEnd = 19.dp,
                        bottomStart = 19.dp,
                        bottomEnd = 7.dp
                    ),
                    color = if (telegram) Color(0xFF2B5278) else MuseColors.Teal,
                    border = if (telegram) null else BorderStroke(1.5.dp, MuseColors.Teal)
                ) {
                    if (telegram) {
                        Column(
                            modifier = Modifier.padding(
                                start = 12.dp, end = 12.dp, top = 7.dp, bottom = 5.dp
                            )
                        ) {
                            Text(
                                text = linkedMessageText(displayText, Color(0xFF9CC8E8)),
                                color = Color.White,
                                fontSize = 14.sp
                            )
                            Text(
                                text = formatTime(message.epochMs),
                                fontSize = 10.sp,
                                color = Color(0xFF8AA6BE),
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    } else {
                        Text(
                            text = linkedMessageText(displayText, MuseColors.OnTeal),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            color = MuseColors.OnTeal,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            if (message.effectiveAttachments().isNotEmpty()) {
                AttachmentView(message = message, onOpenAttachment = onOpenAttachment)
            }
            if (!telegram) Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 2.dp, end = 4.dp)
            ) {
                if (answered) RoleBadge(text = "✓ Sudah dibalas")
                Text(
                    text = "${message.senderLabel} • ${formatTime(message.epochMs)}",
                    fontSize = 10.sp,
                    color = MuseColors.TextMuted
                )
            }
        }
        MessageActionMenu(
            expanded = menuExpanded,
            onDismiss = { menuExpanded = false },
            onReply = { onReply(message) },
            onCopy = { onCopy(message) },
            onSelect = { onSelect(message) },
            canEdit = message.senderId == "user",
            onEdit = { onEdit(message) },
            onPin = { onPin(message) }
        )
    }
}

@Composable
private fun MemberProfileDialog(
    message: LocalGroupMessage,
    member: MuseAccount?,
    allMessages: List<LocalGroupMessage>,
    sharedGroups: List<LocalGroup> = emptyList(),
    onMessage: () -> Unit = {},
    onChangePhoto: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val mine = remember(allMessages, message.id) { allMessages.filter {
        it.senderId == message.senderId ||
            it.senderLabel.equals(message.senderLabel, ignoreCase = true)
    } }
    val cutoff = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    val count7 = mine.count { it.epochMs >= cutoff }
    val last = mine.maxOfOrNull { it.epochMs } ?: message.epochMs
    val lastText = if (last > 0) SimpleDateFormat("dd-MM-yyyy HH:mm", Locale("id", "ID")).format(Date(last)) else "-"
    // v1.9.137: pindai juga pesan di memori dialog (belum tentu sudah
    // tersimpan di repository, mis. grup Bridge) sebelum membaca data.
    // v1.9.138: pindai marker sekali per dialog/pesan baru, bukan tiap render.
    remember(message.id, allMessages.size) {
        runCatching {
            allMessages.filter { it.text.contains("skill-count", ignoreCase = true) }
                .forEach { TeamStore.importEmbeddedSkillCounts(context, it.text) }
        }
        true
    }
    val wantedNames = listOfNotNull(message.senderLabel, member?.label, member?.detectedName)
        .map { TeamStore.normalizeSkillName(it) }.filter { it.isNotBlank() }.toSet()
    val sc = remember(message.id, allMessages.size) {
        runCatching { TeamStore.skillCounts(context) }.getOrDefault(emptyList()).firstOrNull {
            TeamStore.normalizeSkillName(it.name) in wantedNames
        }
    }
    val expertise = sc?.expertise?.takeIf { it.isNotBlank() }
        ?: member?.title?.takeIf { it.isNotBlank() }
        ?: if (count7 > 0) "Aktif di grup ini ($count7 pesan 7 hari)" else "Belum dilaporkan"
    // v1.9.173: popup profil gaya Telegram — avatar besar, nama,
    // terakhir aktif, icon chat + info, skill/info/aktivitas, grup bersama.
    var showInfo by remember(message.id) { mutableStateOf(true) }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onChangePhoto(uri.toString()) }
    val username = member?.detectedName?.takeIf { it.isNotBlank() }
        ?: member?.label ?: message.senderLabel
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MuseColors.CanvasBg,
        titleContentColor = MuseColors.TextPrimary,
        textContentColor = MuseColors.TextPrimary,
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AccountAvatar(
                    account = member,
                    label = message.senderLabel,
                    size = 64.dp,
                    ringColor = member?.accentColor ?: MuseColors.Teal,
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    uriOverride = com.mused.multi.ProfilePhotoStore.get(
                        LocalContext.current, message.senderLabel
                    )
                )
                // v1.9.176: tombol menu yang jelas, bukan cuma ketuk foto.
                Surface(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
                    shape = CircleShape,
                    color = MuseColors.Teal
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            tint = MuseColors.OnTeal,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Ganti foto profil",
                            color = MuseColors.OnTeal,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    message.senderLabel,
                    color = MuseColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "terakhir aktif $lastText",
                    color = MuseColors.TextSecondary,
                    fontSize = 12.sp
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            onClick = onMessage,
                            shape = CircleShape,
                            color = MuseColors.Teal,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Forum,
                                    contentDescription = "Chat pribadi",
                                    tint = MuseColors.OnTeal,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Text("Message", color = MuseColors.TealInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            onClick = { showInfo = !showInfo },
                            shape = CircleShape,
                            color = MuseColors.SurfaceWhite,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = "Info",
                                    tint = MuseColors.Teal,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Text("Info", color = MuseColors.TealInk, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showInfo) {
                    Text("Info", color = MuseColors.TealInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("@$username", color = MuseColors.TextPrimary, fontSize = 13.sp)
                    member?.title?.takeIf { it.isNotBlank() }?.let {
                        Text("Titel: $it", color = Color(0xFFF6B531), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Jumlah skills: " + (sc?.count?.toString() ?: "belum dilaporkan") +
                            if (sc != null) " (basis: " + sc.basis.ifBlank { "tidak disebut" } + ")" else "",
                        color = MuseColors.TextPrimary, fontSize = 13.sp
                    )
                    Text("Paling ahli: $expertise", color = MuseColors.TextPrimary, fontSize = 13.sp)
                    Text("Aktivitas", color = MuseColors.TealInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("Pesan 7 hari: $count7", color = MuseColors.TextPrimary, fontSize = 13.sp)
                    Text("Total pesan di grup ini: ${mine.size}", color = MuseColors.TextPrimary, fontSize = 13.sp)
                    Text("Terakhir aktif: $lastText", color = MuseColors.TextPrimary, fontSize = 13.sp)
                }
                if (sharedGroups.isNotEmpty()) {
                    Text("Grup bersama", color = MuseColors.TealInk, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    sharedGroups.forEach { grp ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = grp.name,
                                tint = MuseColors.Teal,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(grp.name, color = MuseColors.TextPrimary, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", color = MuseColors.Teal, fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
internal fun CreateGroupDialog(
    accounts: List<MuseAccount>,
    onDismiss: () -> Unit,
    onCreate: (String, List<String>) -> Unit,
    initialName: String = "",
    initialSelectedIds: Set<String> = emptySet(),
    dialogTitle: String = "Buat Grup Lokal",
    confirmLabel: String = "Buat Grup",
    showName: Boolean = true,
    showMembers: Boolean = true
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedIds by remember { mutableStateOf(initialSelectedIds) }
    // Anggota grup = semua akun yang sudah login (status Sesi Aktif), tanpa batas jumlah.
    val loginAccounts = accounts.filter { it.status == AccountStatus.ACTIVE }
    // Anggota lama tetap terlihat walau sesinya sedang tidak aktif.
    val pickerAccounts = remember(accounts, initialSelectedIds) {
        (accounts.filter { it.id in initialSelectedIds } + loginAccounts).distinctBy { it.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showName) OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama grup") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (showMembers) {
                Text(
                    text = "Pilih anggota:",
                    fontWeight = FontWeight.Bold,
                    color = MuseColors.TextPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { selectedIds = pickerAccounts.map { it.id }.toSet() },
                        shape = RoundedCornerShape(50),
                        color = MuseColors.TealBg,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "Pilih semua",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TextPrimary
                        )
                    }
                    Text(
                        text = "${selectedIds.size} dipilih dari ${pickerAccounts.size} akun",
                        fontSize = 11.sp,
                        color = MuseColors.TextSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
                if (pickerAccounts.isEmpty()) {
                    Text(
                        text = "Belum ada akun yang login. Buka akun dulu di tab Akun sampai statusnya Sesi Aktif.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MuseColors.TextSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(pickerAccounts, key = { it.id }) { account ->
                            val checked = account.id in selectedIds
                            Surface(
                                onClick = {
                                    selectedIds = if (checked) {
                                        selectedIds - account.id
                                    } else {
                                        selectedIds + account.id
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (checked) MuseColors.TealBg else Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(if (checked) account.accentColor else Color.Transparent)
                                            .border(2.dp, account.accentColor, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (checked) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            AccountAvatar(
                                                account = account,
                                                label = account.label,
                                                size = 28.dp,
                                                ringColor = account.accentColor,
                                                showRing = false
                                            )
                                        }
                                    }
                                    Text(
                                        text = account.label,
                                        modifier = Modifier.weight(1f),
                                        color = MuseColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedIds = if (isChecked) {
                                                selectedIds + account.id
                                            } else {
                                                selectedIds - account.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim(), selectedIds.toList()) },
                enabled = (!showName || name.isNotBlank()) &&
                    (!showMembers || selectedIds.isNotEmpty())
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private fun formatTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale("id", "ID")).format(Date(epochMs))
}

/** v1.9.165: label history aktif anggota; tick 1 detik hanya di sini. */
@Composable
private fun MemberAgoLabel(lastMs: Long) {
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            nowMs = System.currentTimeMillis()
        }
    }
    val diffSec = ((nowMs - lastMs) / 1000).coerceAtLeast(0)
    val ago = when {
        diffSec < 60 -> "$diffSec d"
        diffSec < 3600 -> "${diffSec / 60} m"
        diffSec < 86400 -> "${diffSec / 3600} j"
        else -> "${diffSec / 86400} h"
    }
    Text(
        text = ago,
        fontSize = 10.sp,
        color = Color(0xFF2ECC71),
        maxLines = 1
    )
}

/**
 * v1.9.165: composer chat grup terpisah dari layar. State draft dan
 * menu lampiran tinggal di sini, jadi tiap ketikan hanya recompose
 * composer — bukan header, chip anggota, dan daftar pesan.
 */
@Composable
private fun PollBubble(poll: com.mused.multi.TeamPoll, onVote: (Int) -> Unit) {
    val total = poll.options.sumOf { it.votes }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MuseColors.SurfaceWhite,
        border = BorderStroke(1.dp, MuseColors.Teal)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("📊 Polling", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MuseColors.Teal)
            Text(poll.question, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = MuseColors.TextPrimary)
            poll.options.forEachIndexed { index, option ->
                val percent = if (total <= 0) 0 else (option.votes.coerceAtLeast(0) * 100 / total).coerceIn(0, 100)
                Surface(
                    onClick = { onVote(index) },
                    shape = RoundedCornerShape(10.dp),
                    color = MuseColors.TealBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(option.text, fontSize = 13.sp, color = MuseColors.TextPrimary,
                                modifier = Modifier.weight(1f))
                            Text("$percent% • ${option.votes}", fontSize = 12.sp,
                                fontWeight = FontWeight.Bold, color = MuseColors.TealInk)
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                .clip(RoundedCornerShape(3.dp)).background(MuseColors.CanvasBg)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth(percent / 100f).height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)).background(MuseColors.Teal)
                            )
                        }
                    }
                }
            }
            Text("$total suara • ${poll.id}", fontSize = 11.sp, color = MuseColors.TextMuted)
        }
    }
}

@Composable
private fun ComposerImeContainer(content: @Composable () -> Unit) {
    // Baca inset IME langsung di komposisi pembungkus kecil ini:
    // composer naik mengikuti keyboard, recompose hanya di sini.
    val imeBottom = WindowInsets.ime.getBottom(
        androidx.compose.ui.platform.LocalDensity.current
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(bottom = if (imeBottom > 0) 0.dp else 96.dp)
    ) {
        content()
    }
}

@Composable
private fun GroupComposer(
    members: List<MuseAccount>,
    telegram: Boolean,
    hasPendingAttachment: Boolean,
    onSendText: (String) -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickFile: () -> Unit,
    onCreatePoll: (String, List<String>) -> Unit = { _, _ -> }
) {
    var draft by remember { mutableStateOf("") }
    var showPollDialog by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptions by remember { mutableStateOf("") }
    var showAttachMenu by remember { mutableStateOf(false) }
    Column {
        val mentionToken = draft.substringAfterLast(' ').substringAfterLast('\n')
        val mentionQuery = if (mentionToken.startsWith("@")) {
            mentionToken.drop(1)
        } else {
            null
        }
        val mentionCandidates = if (mentionQuery == null) {
            emptyList()
        } else {
            members.filter {
                mentionQuery.isEmpty() || it.label.contains(mentionQuery, ignoreCase = true)
            }.take(6)
        }
        if (mentionQuery != null && (mentionCandidates.isNotEmpty() || "all".startsWith(mentionQuery, ignoreCase = true))) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if ("all".startsWith(mentionQuery.orEmpty(), ignoreCase = true)) {
                    item(key = "mention_all") {
                        Surface(
                            onClick = {
                                val prefix = draft.dropLast(mentionToken.length)
                                draft = prefix + "@all "
                            },
                            shape = RoundedCornerShape(50),
                            color = MuseColors.Teal,
                            border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                        ) {
                            Text(
                                text = "@all",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MuseColors.OnTeal
                            )
                        }
                    }
                }
                items(mentionCandidates, key = { it.id }) { member ->
                    Surface(
                        onClick = {
                            val prefix = draft.dropLast(mentionToken.length)
                            draft = prefix + "@" + member.label + " "
                        },
                        shape = RoundedCornerShape(50),
                        color = MuseColors.TealBg,
                        border = BorderStroke(1.dp, MuseColors.BorderSubtle)
                    ) {
                        Text(
                            text = "@${member.label}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MuseColors.TealInk
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                IconButton(
                    onClick = { showAttachMenu = true }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Lampirkan",
                        tint = MuseColors.Teal,
                        modifier = Modifier.size(22.dp)
                    )
                }
                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false },
                    // v1.9.39: sama seperti menu grup — samakan dengan
                    // background utama, bukan warna default Material.
                    containerColor = MuseColors.CanvasBg
                ) {
                    DropdownMenuItem(
                        text = { Text("Kamera") },
                        onClick = { showAttachMenu = false; onTakePhoto() }
                    )
                    DropdownMenuItem(
                        text = { Text("Foto") },
                        onClick = { showAttachMenu = false; onPickPhoto() }
                    )
                    DropdownMenuItem(
                        text = { Text("Video") },
                        onClick = { showAttachMenu = false; onPickVideo() }
                    )
                    DropdownMenuItem(
                        text = { Text("Audio") },
                        onClick = { showAttachMenu = false; onPickAudio() }
                    )
                    DropdownMenuItem(
                        text = { Text("File") },
                        onClick = { showAttachMenu = false; onPickFile() }
                    )
                    DropdownMenuItem(
                        text = { Text("Polling") },
                        onClick = { showAttachMenu = false; showPollDialog = true }
                    )
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text("Tulis pesan grup...")
                },
                modifier = Modifier.weight(1f),
                // Mused v0.1.1: composer pill simulasi (radius 999).
                shape = RoundedCornerShape(999.dp),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    // v1.9.155: composer pill gelap Telegram tanpa border.
                    focusedBorderColor = if (telegram) Color.Transparent else MuseColors.Teal,
                    unfocusedBorderColor = if (telegram) Color.Transparent else MuseColors.Teal.copy(alpha = 0.4f),
                    focusedContainerColor = if (telegram) Color(0xFF17212B) else Color.White.copy(alpha = 0.03f),
                    unfocusedContainerColor = if (telegram) Color(0xFF17212B) else Color.White.copy(alpha = 0.03f),
                    focusedTextColor = MuseColors.TextPrimary,
                    unfocusedTextColor = MuseColors.TextPrimary,
                    cursorColor = MuseColors.Teal
                )
            )
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
            Surface(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty() || hasPendingAttachment) {
                        onSendText(text)
                        draft = ""
                    }
                },
                shape = CircleShape,
                // v1.9.155: tombol kirim lingkaran biru Telegram.
                // Mused v0.1.1: tombol kirim emas 44dp gaya simulasi.
                color = if (telegram) Color(0xFF2AABEE) else MuseColors.Pill,
                border = null,
                shadowElevation = 0.dp
            ) {
                Box(
                    modifier = Modifier.size(if (telegram) 48.dp else 44.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Kirim",
                        tint = if (telegram) Color.White else MuseColors.OnPill,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            }
        }
    }
}
