package com.mused.multi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.LocalGroupMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Penjaga chat Bridge di latar belakang (v1.9.94).
 *
 * Polling Bridge sebelumnya hidup di coroutine MainActivity, jadi chat
 * grup baru hanya masuk saat aplikasi terbuka dan tidak pernah memunculkan
 * notifikasi. Service foreground ini memeriksa ruangan tiap 12 detik,
 * menyimpan pesan ke grup Bridge, lalu memberi notifikasi chat bila grup
 * itu tidak sedang dibuka.
 */
class BridgePollingService : Service() {
    @Volatile private var lastNotificationMs = 0L
    // v1.9.139: polling di IO, BUKAN main thread. Sebelumnya scope
    // Main.immediate membuat parse JSON semua pesan, simpan ulang
    // semua pesan, dan impor marker tim jalan di main thread tiap
    // balasan grup masuk -> lag terasa di UI.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null
    // v1.9.182: loop backend realtime (WebSocket + fallback poll)
    // untuk grup mode "realtime"; grup Bridge tetap polling lama.
    private var realtimeJob: Job? = null
    @Volatile
    private var realtimeSocket: MuseRealtimeSocket? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // v1.9.166: notifikasi foreground service SELALU tampil di
        // shade/lock screen HP Bos (bagian Senyap) walau channel
        // IMPORTANCE_MIN + VISIBILITY_SECRET (v1.9.164/165). Jadi
        // penuhi kewajiban startForeground lalu LANGSUNG lepas
        // notifikasinya; service + polling 12 detik tetap jalan
        // sebagai started service START_STICKY tanpa notifikasi
        // menunggu. Notifikasi pesan grup asli channel terpisah.
        runCatching { ensureChannel() }
        runCatching { startForeground(NOTIF_ID, buildNotification()) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching {
            (getSystemService(NOTIFICATION_SERVICE) as? NotificationManager)
                ?.cancel(NOTIF_ID)
        }
        if (pollingJob?.isActive != true) {
            pollingJob = serviceScope.launch {
                while (isActive) {
                    // v1.9.169: exception polling tidak boleh crash app.
                    val active = runCatching { pollOnce() }.getOrDefault(true)
                    if (!active) {
                        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
                        stopSelf()
                        break
                    }
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
        if (realtimeJob?.isActive != true) {
            realtimeJob = serviceScope.launch {
                while (isActive) {
                    runCatching { realtimeCycle() }
                        .onFailure { error ->
                            RelayLog.add(
                                "REALTIME",
                                "loop gagal: ${error.message ?: error.javaClass.simpleName}"
                            )
                        }
                    delay(REALTIME_RETRY_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pollingJob?.cancel()
        realtimeJob?.cancel()
        realtimeSocket?.close()
        realtimeSocket = null
        serviceScope.cancel()
        super.onDestroy()
    }

    /** True bila Bridge masih perlu dijaga; false bila service boleh berhenti. */
    private suspend fun pollOnce(): Boolean {
        val settings = BridgeSettingsStore.load(this)
        val groupRepository = GroupRepository(this)
        val realBridgeGroups = groupRepository.loadGroups().filter { it.transportMode == "bridge" }
        if (!settings.isConfigured) return false
        // v1.9.173: tanpa grup Bridge pun polling tetap jalan untuk
        // pesan pribadi [pribadi:bos] dari anggota.
        val bridgeGroups = realBridgeGroups.ifEmpty {
            listOf(
                com.mused.multi.ui.LocalGroup(
                    id = "__private__", name = "Chat pribadi",
                    transportMode = "bridge"
                )
            )
        }

        // v1.9.139: satu kunci + satu fetch dokumen ruangan untuk
        // semua grup Bridge, satu load + satu save semua pesan, satu
        // broadcast. Sebelumnya per grup: fetch+parse dokumen besar,
        // load+save semua pesan, broadcast (Activity parse ulang
        // semua pesan) — berlipat sebanyak grup Bridge.
        BridgeSyncLock.mutex.withLock {
            val cursors = bridgeGroups.associate { it.id to BridgeSettingsStore.cursor(this, it.id) }
            val results = runCatching {
                MuseTalkBridgeClient.syncCursors(settings = settings, cursors = cursors)
            }.onFailure { error ->
                RelayLog.add(
                    "BRIDGE",
                    "cek latar gagal: ${error.message ?: error.javaClass.simpleName}"
                )
            }.getOrNull() ?: return@withLock

            val notifiedMessageIds = mutableSetOf<Long>()
            var allMessages: MutableList<LocalGroupMessage>? = null
            var anyVisible = false
            bridgeGroups.forEach { group ->
                val result = results[group.id] ?: return@forEach
                val cursor = cursors[group.id] ?: 0L
                // v1.9.127: marker fitur tim diimpor ke data lokal,
                // tidak ditampilkan sebagai chat.
                val nonTeamMessages = result.messages.filter { message ->
                    !(TeamStore.isTeamMarker(message.text) &&
                        runCatching { TeamStore.importMarker(this, message.text) }.getOrDefault(true))
                }
                // v1.9.173: marker [pribadi:bos] masuk ruang Chat pribadi
                // pengirim, disembunyikan dari chat grup.
                val privateIncoming = nonTeamMessages.mapNotNull { message ->
                    PrivateBridge.toLocalMessage(this, message, settings.memberName)
                }
                if (privateIncoming.isNotEmpty()) {
                    val messages = allMessages
                        ?: groupRepository.loadMessages().toMutableList().also { allMessages = it }
                    val created = privateIncoming.filter { (_, local) ->
                        messages.none { it.id == local.id }
                    }
                    if (created.isNotEmpty()) {
                        anyVisible = true
                        created.forEach { (_, local) -> messages.add(local) }
                        if (cursor != 0L) {
                            created.forEach { (privateGroup, local) ->
                                if (!(GroupChatNavigation.appInForeground &&
                                        GroupChatNavigation.openGroupId == privateGroup.id)
                                ) {
                                    runCatching {
                                        MuseNotificationHelper.showBridgeMessages(
                                            context = applicationContext,
                                            groupId = privateGroup.id,
                                            groupName = privateGroup.name,
                                            messages = listOf(local.senderLabel to local.text)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // v1.9.177: marker [foto-profil: URL] terakhir per
                // pengirim (termasuk yang sudah terlewat cursor);
                // id marker menjaga agar tidak diterapkan berulang.
                result.profileMarkers.forEach { message ->
                    if (ProfilePhotoStore.applyMarker(
                            this, message.from, message.text, message.id
                        )
                    ) {
                        anyVisible = true
                    }
                }
                val visibleMessages = if (group.id == "__private__") {
                    emptyList()
                } else {
                    nonTeamMessages.filter {
                        PrivateBridge.parseToBos(it.text) == null &&
                            ProfilePhotoStore.parseMarkerUrl(it.text) == null
                    }
                }
                if (visibleMessages.isNotEmpty()) {
                    anyVisible = true
                    val messages = allMessages
                        ?: groupRepository.loadMessages().toMutableList().also { allMessages = it }
                    val localCreated = mutableListOf<LocalGroupMessage>()
                    visibleMessages.forEach { message ->
                        val quote = BridgeQuote.parse(message.text)
                        val local = LocalGroupMessage(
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
                        localCreated.add(local)
                        messages.add(local)
                        if (message.text.contains("skill-count", ignoreCase = true)) {
                            runCatching { TeamStore.importEmbeddedSkillCounts(this, message.text) }
                        }
                    }
                    // Cursor 0 = impor riwayat pertama; jangan banjiri
                    // notifikasi dengan chat lama. Satu pesan ruangan
                    // juga hanya dinotifikasikan sekali walau beberapa
                    // grup lokal memakai mode Bridge.
                    val fresh = if (cursor == 0L) {
                        emptyList()
                    } else {
                        visibleMessages.filter { notifiedMessageIds.add(it.id) }
                    }
                    if (cursor != 0L) {
                        localCreated.filter {
                            MuseNotificationHelper.mentionsBos(it.text)
                        }.forEach { local ->
                            runCatching { MuseNotificationHelper.showMention(
                                context = applicationContext,
                                groupId = group.id,
                                groupName = group.name,
                                sender = local.senderLabel,
                                text = local.text,
                                localMessageId = local.id
                            ) }
                        }
                    }
                    if (
                        fresh.isNotEmpty() &&
                        !(GroupChatNavigation.appInForeground &&
                            GroupChatNavigation.openGroupId == group.id)
                    ) {
                        val notificationStart = SystemClock.elapsedRealtime()
                        MuseNotificationHelper.showBridgeMessages(
                            context = applicationContext,
                            groupId = group.id,
                            groupName = group.name,
                            messages = fresh.map { it.from to it.text }
                        )
                        lastNotificationMs = SystemClock.elapsedRealtime() - notificationStart
                    }
                }
                if (result.cursor != cursor) {
                    BridgeSettingsStore.saveCursor(this, group.id, result.cursor)
                }
            }
            if (anyVisible) {
                allMessages?.let { groupRepository.saveMessages(it) }
                sendBroadcast(
                    Intent(ACTION_BRIDGE_MESSAGES).apply {
                        setPackage(packageName)
                        putExtra(EXTRA_NOTIFICATION_MS, lastNotificationMs)
                    }
                )
            }
        }
        return true
    }

    /**
     * v1.9.182: satu siklus backend realtime. Tanpa grup mode
     * "realtime" siklus langsung selesai dan loop memeriksa lagi
     * berkala, jadi mengganti mode grup tidak perlu restart app.
     * Urutan: impor pertama/catch-up REST, lalu WebSocket; bila
     * WebSocket putus, fallback poll ringan REST id>cursor sebelum
     * reconnect. Pesan sendiri dilewati (sudah tampil lokal).
     */
    private suspend fun realtimeCycle() {
        val settings = BridgeSettingsStore.load(this)
        if (!settings.isConfigured) return
        val groupRepository = GroupRepository(this)
        val realtimeGroups = groupRepository.loadGroups()
            .filter { it.transportMode == "realtime" && it.privateAccountId == null }
        if (realtimeGroups.isEmpty()) return

        // Impor pertama per grup (cursor 0): riwayat terakhir tanpa
        // notifikasi, seperti impor pertama Bridge.
        val initialGroups = realtimeGroups.filter {
            BridgeSettingsStore.realtimeCursor(this, it.id) == 0L
        }
        initialGroups.forEach { group ->
            val latest = runCatching {
                MuseRealtimeClient.fetchLatest(
                    settings, room = MuseRealtimeClient.roomForGroup(group.name)
                )
            }.onFailure { error ->
                RelayLog.add(
                    "REALTIME",
                    "impor pertama gagal: ${error.message ?: error.javaClass.simpleName}"
                )
            }.getOrNull()
            if (!latest.isNullOrEmpty()) {
                processRealtimeRows(
                    rows = latest,
                    groups = listOf(group),
                    settings = settings,
                    initialGroupIds = setOf(group.id)
                )
            }
        }
        // Catch-up grup yang sudah punya cursor.
        val existingGroups = realtimeGroups - initialGroups.toSet()
        existingGroups.forEach { group ->
            val rows = runCatching {
                MuseRealtimeClient.fetchAfter(
                    settings,
                    BridgeSettingsStore.realtimeCursor(this, group.id),
                    MuseRealtimeClient.roomForGroup(group.name)
                )
            }.getOrNull()
            if (!rows.isNullOrEmpty()) {
                processRealtimeRows(rows, listOf(group), settings, emptySet())
            }
        }

        val disconnected = CompletableDeferred<String>()
        val socket = MuseRealtimeSocket(
            settings = settings,
            onRow = { row ->
                serviceScope.launch {
                    runCatching {
                        val groupsNow = GroupRepository(this@BridgePollingService)
                            .loadGroups()
                            .filter {
                                it.transportMode == "realtime" &&
                                    it.privateAccountId == null
                            }
                        if (groupsNow.isNotEmpty()) {
                            processRealtimeRows(
                                listOf(row), groupsNow, settings, emptySet()
                            )
                        }
                    }.onFailure { error ->
                        RelayLog.add(
                            "REALTIME",
                            "proses pesan gagal: ${error.message ?: error.javaClass.simpleName}"
                        )
                    }
                }
            },
            onDisconnected = { reason ->
                if (!disconnected.isCompleted) disconnected.complete(reason)
            }
        )
        realtimeSocket = socket
        RelayLog.add("REALTIME", "menyambung WebSocket Supabase Realtime")
        socket.connect()
        try {
            // Heartbeat Phoenix tiap 25 detik selama tersambung.
            while (!disconnected.isCompleted) {
                val reason = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
                    disconnected.await()
                }
                if (reason != null) {
                    RelayLog.add("REALTIME", "WebSocket putus: $reason")
                    break
                }
                if (!socket.heartbeat()) {
                    RelayLog.add("REALTIME", "heartbeat gagal, reconnect")
                    break
                }
            }
        } finally {
            socket.close()
            if (realtimeSocket === socket) realtimeSocket = null
        }

        // Fallback poll ringan sekali sebelum reconnect (loop luar
        // memberi jeda REALTIME_RETRY_MS).
        val groupsNow = groupRepository.loadGroups()
            .filter { it.transportMode == "realtime" && it.privateAccountId == null }
        val cursored = groupsNow.filter {
            BridgeSettingsStore.realtimeCursor(this, it.id) > 0L
        }
        cursored.forEach { group ->
            val rows = runCatching {
                MuseRealtimeClient.fetchAfter(
                    settings,
                    BridgeSettingsStore.realtimeCursor(this, group.id),
                    MuseRealtimeClient.roomForGroup(group.name)
                )
            }.getOrNull()
            if (!rows.isNullOrEmpty()) {
                processRealtimeRows(rows, listOf(group), settings, emptySet())
            }
        }
    }

    /**
     * Simpan baris realtime ke grup mode realtime + notifikasi sama
     * seperti Bridge. Marker teks lama tetap jalan: [tim:] diimpor,
     * [pribadi:bos] ke Chat pribadi pengirim, [foto-profil:] ganti
     * foto, quote/mention di text. Id lokal deterministik per grup
     * supaya WebSocket + fallback poll tidak menggandakan.
     */
    private suspend fun processRealtimeRows(
        rows: List<RealtimeRow>,
        groups: List<LocalGroup>,
        settings: BridgeSettings,
        initialGroupIds: Set<String>
    ) {
        if (rows.isEmpty() || groups.isEmpty()) return
        val groupRepository = GroupRepository(this)
        // Kunci sama dengan polling Bridge: keduanya load-modify-save
        // daftar pesan yang sama, tidak boleh balapan.
        BridgeSyncLock.mutex.withLock {
            val cursors = groups.associate {
                it.id to BridgeSettingsStore.realtimeCursor(this, it.id)
            }
            var allMessages: MutableList<LocalGroupMessage>? = null
            fun messages(): MutableList<LocalGroupMessage> =
                allMessages ?: groupRepository.loadMessages().toMutableList()
                    .also { allMessages = it }
            var anyVisible = false
            val notifiedRowIds = mutableSetOf<Long>()

            rows.sortedBy { it.id }.forEach { row ->
                val matchingGroups = groups.filter {
                    MuseRealtimeClient.roomForGroup(it.name) == row.room
                }
                if (matchingGroups.isEmpty()) return@forEach
                val ownMessage =
                    PrivateBridge.normalize(row.sender) ==
                        PrivateBridge.normalize(settings.memberName)
                if (ownMessage) return@forEach
                // Marker fitur tim: impor, tidak tampil sebagai chat.
                if (TeamStore.isTeamMarker(row.text) &&
                    runCatching { TeamStore.importMarker(this, row.text) }
                        .getOrDefault(true)
                ) {
                    return@forEach
                }
                // Foto profil: markerId 0 karena ruang id realtime beda
                // dari Bridge; baris hanya diproses sekali berkat cursor.
                if (ProfilePhotoStore.parseMarkerUrl(row.text) != null) {
                    if (ProfilePhotoStore.applyMarker(this, row.sender, row.text, 0L)) {
                        anyVisible = true
                    }
                    return@forEach
                }
                // Pesan pribadi untuk Bos: ke ruang Chat pribadi pengirim.
                // Id digeser supaya tidak bentrok id pesan Bridge lama.
                val privatePair = PrivateBridge.toLocalMessage(
                    this,
                    BridgeIncomingMessage(
                        id = row.id + PRIVATE_ID_OFFSET,
                        from = row.sender,
                        text = row.text,
                        attachmentUri = row.attachments.firstOrNull()?.uri,
                        attachmentName = row.attachments.firstOrNull()?.name,
                        attachmentMime = row.attachments.firstOrNull()?.mime,
                        attachmentSize = row.attachments.firstOrNull()?.size ?: 0L,
                        attachments = row.attachments
                    ),
                    settings.memberName
                )
                if (privatePair != null) {
                    val (privateGroup, local) = privatePair
                    val list = messages()
                    if (list.none { it.id == local.id }) {
                        list.add(local)
                        anyVisible = true
                        val isInitial = matchingGroups.all { it.id in initialGroupIds }
                        if (!isInitial &&
                            !(GroupChatNavigation.appInForeground &&
                                GroupChatNavigation.openGroupId == privateGroup.id)
                        ) {
                            runCatching {
                                MuseNotificationHelper.showBridgeMessages(
                                    context = applicationContext,
                                    groupId = privateGroup.id,
                                    groupName = privateGroup.name,
                                    messages = listOf(local.senderLabel to local.text)
                                )
                            }
                        }
                    }
                    return@forEach
                }
                if (row.text.isBlank() && row.attachments.isEmpty()) return@forEach

                matchingGroups.forEach { group ->
                    if (row.id <= (cursors[group.id] ?: 0L)) return@forEach
                    val localId = "rt_msg_${group.id}_${row.id}"
                    val list = messages()
                    if (list.any { it.id == localId }) return@forEach
                    val quote = BridgeQuote.parse(row.text)
                    val local = LocalGroupMessage(
                        id = localId,
                        groupId = group.id,
                        senderLabel = row.sender,
                        text = quote?.text ?: row.text,
                        epochMs = System.currentTimeMillis(),
                        senderId = "bridge:${row.sender}",
                        attachmentUri = row.attachments.firstOrNull()?.uri,
                        attachmentName = row.attachments.firstOrNull()?.name,
                        attachmentMime = row.attachments.firstOrNull()?.mime,
                        attachmentSize = row.attachments.firstOrNull()?.size ?: 0L,
                        attachments = row.attachments,
                        replyToLabel = quote?.label,
                        replyToText = quote?.quotedText
                    )
                    list.add(local)
                    anyVisible = true
                    if (row.text.contains("skill-count", ignoreCase = true)) {
                        runCatching {
                            TeamStore.importEmbeddedSkillCounts(this, row.text)
                        }
                    }
                    if (group.id !in initialGroupIds) {
                        if (MuseNotificationHelper.mentionsBos(local.text)) {
                            runCatching {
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
                        if (notifiedRowIds.add(row.id) &&
                            !(GroupChatNavigation.appInForeground &&
                                GroupChatNavigation.openGroupId == group.id)
                        ) {
                            runCatching {
                                val notificationStart = SystemClock.elapsedRealtime()
                                MuseNotificationHelper.showBridgeMessages(
                                    context = applicationContext,
                                    groupId = group.id,
                                    groupName = group.name,
                                    messages = listOf(row.sender to row.text)
                                )
                                lastNotificationMs = SystemClock.elapsedRealtime() - notificationStart
                            }
                        }
                    }
                }
            }

            groups.forEach { group ->
                val room = MuseRealtimeClient.roomForGroup(group.name)
                val maxRowId = rows.filter { it.room == room }.maxOfOrNull { it.id }
                    ?: return@forEach
                val cursor = cursors[group.id] ?: 0L
                if (maxRowId > cursor) {
                    BridgeSettingsStore.saveRealtimeCursor(this, group.id, maxRowId)
                }
            }
            if (anyVisible) {
                allMessages?.let { groupRepository.saveMessages(it) }
                sendBroadcast(
                    Intent(ACTION_BRIDGE_MESSAGES).apply {
                        setPackage(packageName)
                        putExtra(EXTRA_NOTIFICATION_MS, lastNotificationMs)
                    }
                )
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        // v1.9.164: notifikasi foreground "Menunggu chat Bridge baru"
        // masih tampil di lock screen Bos. Kepentingan channel yang
        // sudah dibuat tidak bisa diturunkan, jadi hapus channel lama
        // dan pakai ID baru IMPORTANCE_MIN + VISIBILITY_SECRET.
        // Notifikasi pesan grup asli memakai channel terpisah
        // (HIGH/PUBLIC di MuseNotificationHelper), tetap muncul.
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
        runCatching { manager.deleteNotificationChannel(PREV_CHANNEL_ID) }
        runCatching { manager.deleteNotificationChannel(OLD_CHANNEL_ID) }
        // v1.9.169: channel notifikasi startForeground WAJIB ada.
        // v1.9.166 menghapus CHANNEL_ID di sini lalu buildNotification
        // memakainya -> "Bad notification for startForeground"
        // RemoteServiceException dari sistem, FC pas app dibuka dan
        // tidak tertangkap runCatching. Buat channel MIN/SECRET baru,
        // notifikasi tetap dilepas di onStartCommand.
        runCatching {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Chat Bridge",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = "Menjaga chat grup Bridge di latar belakang"
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                }
            )
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Mused • Chat grup")
            .setContentText("Menunggu chat Bridge baru")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .setContentIntent(openPending)
            .build()
    }

    companion object {
        const val ACTION_BRIDGE_MESSAGES = "com.mused.multi.ACTION_BRIDGE_MESSAGES"
        const val EXTRA_NOTIFICATION_MS = "notification_ms"
        const val EXTRA_GROUP_ID = "bridge_group_id"

        private const val CHANNEL_ID = "bridge_polling_hidden_v3"
        private const val OLD_CHANNEL_ID = "bridge_polling_hidden_v2"
        private const val PREV_CHANNEL_ID = "bridge_polling_min"
        private const val LEGACY_CHANNEL_ID = "bridge_polling"
        private const val NOTIF_ID = 9102
        private const val POLL_INTERVAL_MS = 12_000L
        // Jeda antar siklus realtime (cek grup baru / reconnect +
        // fallback poll). WebSocket sehat = siklus tidak selesai.
        private const val REALTIME_RETRY_MS = 12_000L
        private const val PRIVATE_ID_OFFSET = 1_000_000_000_000L

        fun startIfNeeded(context: Context) {
            val settings = runCatching { BridgeSettingsStore.load(context) }.getOrNull() ?: return
            // v1.9.173: cukup Bridge terkonfigurasi — pesan pribadi
            // anggota harus tetap masuk walau tidak ada grup Bridge.
            if (!settings.isConfigured) return
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, BridgePollingService::class.java)
                )
            }.onFailure { error ->
                RelayLog.add(
                    "BRIDGE",
                    "service notifikasi gagal mulai: ${error.message ?: error.javaClass.simpleName}"
                )
            }
        }
    }
}
