package com.mused.multi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mused.multi.ui.GroupAttachment
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.LocalGroupMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Layanan latar untuk rotasi & Mode Otomatis (v1.9.82: PEMILIK LOOP).
 *
 * Dulu service ini hanya penjaga hidup + penanda status; loop rotasinya
 * berjalan di coroutine MainActivity, jadi begitu pengguna menggeser
 * aplikasi dari recent-apps, proses mati dan rotasi ikut berhenti. Sejak
 * v1.9.82, loop berjalan di sini (foreground service, START_STICKY):
 * MainActivity hanya menyerahkan lari lewat startRun(), dan service
 * memutar RelayEngine dengan HeadlessStage. Keadaan lari disimpan ke
 * RelayRunStore setiap giliran selesai — bila proses mati, sistem
 * me-restart service (intent null) dan lari dilanjutkan dari posisi
 * tersimpan.
 *
 * Notifikasi tetap menampilkan status + tombol "Berhenti"; wake lock
 * parsial tetap dipegang selama lari supaya CPU tidak tidur saat layar mati.
 */
class AutoRelayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loopJob: Job? = null

    @Volatile
    private var stopRequested = false
    private var stopWatchdogLaunched = false

    private var currentRun: RelayRun? = null
    private var currentGroupName = "Grup"
    private var currentMode = RelayRun.MODE_RELAY
    private var currentTurnsUsed = 0
    private var currentMaxTurns = 50
    private var currentStatusText = ""
    private var currentStageAccountId: String? = null

    /** Wake lock parsial (v1.9.0): CPU tetap menyala saat layar mati di tengah
     *  lari, supaya giliran tidak tertahan Doze. Dilepas di onDestroy; ikut
     *  mati bila proses dibunuh sistem. */
    private var wakeLock: PowerManager.WakeLock? = null

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_STOP_AUTO, ACTION_STOP_RELAY, ACTION_STOP_ALL -> requestStop()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        ContextCompat.registerReceiver(
            this,
            stopReceiver,
            IntentFilter().apply {
                addAction(ACTION_STOP_AUTO)
                addAction(ACTION_STOP_RELAY)
                addAction(ACTION_STOP_ALL)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(stopReceiver) }
        loopJob?.cancel()
        serviceScope.cancel()
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val run = runFromIntent(intent) ?: return START_STICKY
                if (loopJob?.isActive == true) {
                    RelayLog.add("ROTASI", "lari baru ditolak — masih ada lari berjalan")
                    return START_STICKY
                }
                startForegroundForRun(run)
                startRun(run, resumed = false)
            }
            ACTION_STOP_AUTO, ACTION_STOP_RELAY, ACTION_STOP_ALL -> {
                requestStop()
            }
            ACTION_UPDATE -> {
                val groupName = intent.getStringExtra(EXTRA_GROUP_NAME) ?: currentGroupName
                val turns = intent.getIntExtra(EXTRA_TURNS, currentTurnsUsed)
                val maxTurns = intent.getIntExtra(EXTRA_MAX_TURNS, currentMaxTurns)
                val mode = intent.getStringExtra(EXTRA_MODE) ?: currentMode
                val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
                manager?.notify(NOTIF_ID, buildNotification(groupName, turns, maxTurns, mode))
            }
            // Restart sistem setelah proses mati (START_STICKY): lanjutkan
            // lari tersimpan, atau berhenti bila tidak ada lari aktif.
            null -> {
                val saved = RelayRunStore.load(this)
                if (saved != null) {
                    RelayLog.add("ROTASI", "service restart — lanjutkan lari grup \"${saved.groupName}\" dari putaran ${saved.currentRound}")
                    startForegroundForRun(saved)
                    startRun(saved.copy(resumed = true), resumed = true)
                } else {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    /** startForeground DULU sebelum pekerjaan WebView apa pun — Android 14+
     *  memberi waktu singkat setelah service restart; notifikasi memakai
     *  nama grup dari lari tersimpan. */
    private fun startForegroundForRun(run: RelayRun) {
        if (wakeLock == null) {
            val pm = getSystemService(POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mused:relay")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }
        }
        currentRun = run
        currentGroupName = run.groupName
        currentMode = run.mode
        currentTurnsUsed = run.turnsUsed
        currentMaxTurns = if (run.isAuto) run.maxTurns else run.rounds
        currentStatusText = ""
        currentStageAccountId = null
        val notification = buildNotification(
            run.groupName,
            run.turnsUsed,
            currentMaxTurns,
            run.mode
        )
        startForeground(NOTIF_ID, notification)
    }

    private fun startRun(run: RelayRun, resumed: Boolean) {
        if (loopJob?.isActive == true) {
            RelayLog.add("ROTASI", "lari baru ditolak — masih ada lari berjalan")
            return
        }
        stopRequested = false
        stopWatchdogLaunched = false
        val groupRepository = GroupRepository(this)
        val accountRepository = AccountRepository(this)
        RelayRunStore.save(this, run)
        val engine = RelayEngine(
            appContext = applicationContext,
            webViewManager = MuseWebViewManager.shared,
            stage = HeadlessStage(applicationContext),
            accountsProvider = { accountRepository.loadAccounts() },
            groupLoader = { groupId -> groupRepository.loadGroups().firstOrNull { it.id == groupId } },
            callbacks = RelayEngine.Callbacks(
                onMessage = { group, senderLabel, text, senderId, attachment ->
                    appendServiceMessage(group, senderLabel, text, senderId, attachment)
                },
                onStatus = { status ->
                    currentStatusText = status
                    broadcastProgress()
                },
                onStageAccount = { accountId ->
                    currentStageAccountId = accountId
                    broadcastProgress()
                },
                onProgress = { turnsUsed, maxTurns ->
                    currentTurnsUsed = turnsUsed
                    currentMaxTurns = maxTurns
                    val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
                    manager?.notify(
                        NOTIF_ID,
                        buildNotification(currentGroupName, turnsUsed, maxTurns, currentMode)
                    )
                    broadcastProgress()
                },
                isStopRequested = { stopRequested },
                onTurnNotification = { group, senderLabel, reply ->
                    if (!(GroupChatNavigation.appInForeground && GroupChatNavigation.openGroupId == group.id)) {
                        MuseNotificationHelper.showRelayTurn(
                            applicationContext, group.id, group.name, senderLabel, reply
                        )
                    }
                }
            )
        )
        broadcastProgress()
        loopJob = serviceScope.launch {
            val outcome = try {
                engine.execute(run)
            } catch (e: Exception) {
                RelayLog.add("ROTASI", "engine berhenti (error): ${e.message}")
                RelayOutcome.Failed(e.message ?: "gangguan tak terduga")
            }
            finishRun(outcome)
        }
    }

    /** Tulis satu pesan grup ke penyimpanan (sama seperti appendGroupMessage
     *  di Activity) lalu siarkan progres supaya Activity memuat ulang. */
    private fun appendServiceMessage(
        group: LocalGroup,
        senderLabel: String,
        text: String,
        senderId: String,
        attachment: GroupAttachment?
    ) {
        if (text.isBlank() && attachment == null) return
        val groupRepository = GroupRepository(this)
        val accountRepository = AccountRepository(this)
        val messages = groupRepository.loadMessages().toMutableList()
        messages.add(
            LocalGroupMessage(
                id = groupRepository.newMessageId(),
                groupId = group.id,
                senderLabel = senderLabel,
                text = text,
                epochMs = System.currentTimeMillis(),
                senderId = senderId,
                attachmentUri = attachment?.uri?.toString(),
                attachmentName = attachment?.name,
                attachmentMime = attachment?.mime,
                attachmentSize = attachment?.size ?: 0L
            )
        )
        runCatching { TeamStore.importEmbeddedSkillCounts(this, text) }
        groupRepository.saveMessages(messages)
        GroupTranscript.saveTranscriptFile(
            this, group, messages, accountRepository.loadAccounts()
        )
        broadcastProgress()
    }

    private fun broadcastProgress(runningOverride: Boolean? = null) {
        val run = currentRun ?: return
        val intent = Intent(ACTION_RELAY_PROGRESS).apply {
            setPackage(packageName)
            putExtra(EXTRA_PROGRESS_GROUP_ID, run.groupId)
            putExtra(EXTRA_PROGRESS_STATUS, currentStatusText)
            // Selalu kirim akun giliran terakhir. Broadcast status/pesan
            // berikutnya tidak boleh menghapus indikator "sedang mengetik".
            putExtra(EXTRA_PROGRESS_STAGE_ACCOUNT, currentStageAccountId)
            putExtra(EXTRA_PROGRESS_RUNNING, runningOverride ?: (loopJob?.isActive == true))
            putExtra(EXTRA_PROGRESS_MODE, run.mode)
            putExtra(EXTRA_PROGRESS_TURNS, currentTurnsUsed)
            putExtra(EXTRA_PROGRESS_MAX_TURNS, currentMaxTurns)
        }
        sendBroadcast(intent)
    }

    /** Minta berhenti dengan sopan: loop memeriksa flag tiap giliran/detik
     *  dan keluar sendiri. Bila 5 detik kemudian loop masih jalan, batalkan
     *  paksa sebagai pengaman. */
    private fun requestStop() {
        if (loopJob?.isActive != true && currentRun == null) {
            RelayRunStore.clear(this)
            stopSelf()
            return
        }
        if (stopRequested) return
        stopRequested = true
        currentStatusText = "Menghentikan…"
        currentStageAccountId = null
        broadcastProgress(runningOverride = false)
        loopJob?.cancel()
    }

    private fun finishRun(outcome: RelayOutcome) {
        val run = currentRun
        RelayRunStore.clear(this)
        if (run != null) {
            // Siarkan "selesai" dulu selagi run masih ada, supaya Activity
            // membersihkan indikatornya.
            currentStageAccountId = null
            broadcastProgress(runningOverride = false)
            MuseNotificationHelper.cancelRelayNotification(this, run.groupId)
        }
        currentRun = null
        currentStatusText = ""
        currentStageAccountId = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun runFromIntent(intent: Intent): RelayRun? {
        val groupId = intent.getStringExtra(EXTRA_GROUP_ID) ?: return null
        val mode = intent.getStringExtra(EXTRA_MODE) ?: RelayRun.MODE_RELAY
        return RelayRun(
            groupId = groupId,
            groupName = intent.getStringExtra(EXTRA_GROUP_NAME) ?: "Grup",
            mode = mode,
            qaMode = intent.getBooleanExtra(EXTRA_QA_MODE, false),
            triggerText = intent.getStringExtra(EXTRA_TRIGGER_TEXT) ?: "",
            triggerAttachmentUris = intent.getStringArrayListExtra(EXTRA_TRIGGER_ATTACHMENT) ?: emptyList(),
            rounds = intent.getIntExtra(EXTRA_ROUNDS, 1).coerceIn(1, 100),
            maxTurns = intent.getIntExtra(EXTRA_MAX_TURNS, 50).coerceIn(1, 100),
            delaySec = intent.getIntExtra(EXTRA_DELAY_SEC, 15).coerceIn(0, 120),
            currentRound = 1,
            memberIndex = 0,
            transcript = emptyList(),
            seenCount = emptyMap(),
            turnsUsed = 0,
            startMessageSent = false,
            startedAt = System.currentTimeMillis()
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Mode Otomatis",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Status Mode Otomatis: akun anggota grup saling membalas di latar belakang"
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(groupName: String, turns: Int, maxTurns: Int, mode: String): Notification {
        val openGroupId = currentRun?.groupId
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openGroupId != null) {
                data = Uri.parse("musemulti://group/$openGroupId")
                putExtra(MuseNotificationHelper.EXTRA_GROUP_ID, openGroupId)
            }
        }
        val openPending = PendingIntent.getActivity(
            this, ("fg_" + (openGroupId ?: groupName)).hashCode(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val isRelay = mode == RelayRun.MODE_RELAY
        val stopPending = PendingIntent.getBroadcast(
            this, 0,
            Intent(if (isRelay) ACTION_STOP_RELAY else ACTION_STOP_AUTO).apply {
                setPackage(packageName)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isRelay) "Rotasi • $groupName" else "Mode Otomatis • $groupName")
            .setContentText(
                if (isRelay) "Rotasi berjalan • $maxTurns putaran • akun anggota saling membalas"
                else "Giliran $turns dari maks $maxTurns • akun anggota saling membalas"
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, "Berhenti", stopPending)
            .build()
    }

    companion object {
        /** Broadcast yang dikirim tombol "Berhenti" di notifikasi; ditangkap
         *  service ini sendiri (dan MainActivity sebagai jalur kedua). */
        const val ACTION_STOP_AUTO = "com.mused.multi.ACTION_STOP_AUTO"
        const val ACTION_STOP_RELAY = "com.mused.multi.ACTION_STOP_RELAY"
        /** v1.9.0: hentikan apa pun yang sedang berjalan (rotasi atau otomatis). */
        const val ACTION_STOP_ALL = "com.mused.multi.ACTION_STOP_ALL"

        /** Progres lari dari service ke Activity (status, akun giliran,
         *  pesan baru). Activity mendaftarkan receiver dinamis. */
        const val ACTION_RELAY_PROGRESS = "com.mused.multi.ACTION_RELAY_PROGRESS"
        const val EXTRA_PROGRESS_GROUP_ID = "progress_group_id"
        const val EXTRA_PROGRESS_STATUS = "progress_status"
        const val EXTRA_PROGRESS_STAGE_ACCOUNT = "progress_stage_account"
        const val EXTRA_PROGRESS_RUNNING = "progress_running"
        const val EXTRA_PROGRESS_MODE = "progress_mode"
        const val EXTRA_PROGRESS_TURNS = "progress_turns"
        const val EXTRA_PROGRESS_MAX_TURNS = "progress_max_turns"

        private const val ACTION_START = "com.mused.multi.AUTO_START"
        private const val ACTION_UPDATE = "com.mused.multi.AUTO_UPDATE"
        private const val CHANNEL_ID = "auto_relay"
        private const val NOTIF_ID = 9101
        private const val EXTRA_GROUP_ID = "group_id"
        private const val EXTRA_GROUP_NAME = "group_name"
        private const val EXTRA_TURNS = "turns"
        private const val EXTRA_MAX_TURNS = "max_turns"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_QA_MODE = "qa_mode"
        private const val EXTRA_TRIGGER_TEXT = "trigger_text"
        private const val EXTRA_TRIGGER_ATTACHMENT = "trigger_attachment"
        private const val EXTRA_ROUNDS = "rounds"
        private const val EXTRA_DELAY_SEC = "delay_sec"

        /** Serahkan satu lari ke service (v1.9.82): service yang memutar
         *  loop-nya, Activity tidak lagi menjalankan coroutine rotasi. */
        fun startRun(
            context: Context,
            group: LocalGroup,
            mode: String,
            triggerText: String,
            triggerAttachmentUris: List<Uri> = emptyList()
        ) {
            val intent = Intent(context, AutoRelayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GROUP_ID, group.id)
                putExtra(EXTRA_GROUP_NAME, group.name)
                putExtra(EXTRA_MODE, mode)
                putExtra(EXTRA_QA_MODE, group.qaMode)
                putExtra(EXTRA_TRIGGER_TEXT, triggerText)
                putStringArrayListExtra(EXTRA_TRIGGER_ATTACHMENT, ArrayList(triggerAttachmentUris.map { it.toString() }))
                putExtra(EXTRA_ROUNDS, group.relayRounds.coerceIn(1, 100))
                putExtra(EXTRA_MAX_TURNS, group.autoMaxTurns.coerceIn(1, 100))
                putExtra(EXTRA_DELAY_SEC, group.autoDelaySec.coerceIn(0, 120))
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun updateProgress(context: Context, groupName: String, turns: Int, maxTurns: Int) {
            val intent = Intent(context, AutoRelayService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_GROUP_NAME, groupName)
                putExtra(EXTRA_TURNS, turns)
                putExtra(EXTRA_MAX_TURNS, maxTurns)
            }
            runCatching { context.startService(intent) }
        }

        /** Minta service berhenti dengan sopan (tombol Berhenti / hapus grup). */
        fun requestStop(context: Context) {
            val intent = Intent(context, AutoRelayService::class.java).apply {
                action = ACTION_STOP_ALL
            }
            runCatching { context.startService(intent) }.onFailure {
                runCatching {
                    context.sendBroadcast(
                        Intent(ACTION_STOP_ALL).apply {
                            setPackage(context.packageName)
                        }
                    )
                }
            }
        }
    }
}
