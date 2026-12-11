package com.mused.multi

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.view.inputmethod.InputMethodManager
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID
import com.mused.multi.ui.GroupAttachment
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.MuseAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Mesin rotasi / Mode Otomatis yang tidak terikat Activity (v1.9.82).
 *
 * Dipindahkan dari MainActivity supaya lari tetap jalan saat aplikasi
 * digeser dari recents: mesin ini dijalankan AutoRelayService (foreground
 * service, START_STICKY) dengan applicationContext, dan keadaannya
 * disimpan ke RelayRunStore setiap giliran selesai supaya bisa dilanjutkan
 * bila proses mati lalu service restart.
 *
 * Logika giliran (runRelayTurn) dipindah apa adanya dari MainActivity —
 * prompt, filter label status, fail-fast, ghost wake, dan tangkap balasan
 * tidak berubah perilakunya.
 */
class RelayEngine(
    private val appContext: Context,
    private val webViewManager: MuseWebViewManager,
    private val stage: RelayStage,
    private val accountsProvider: () -> List<MuseAccount>,
    private val groupLoader: (String) -> LocalGroup?,
    private val callbacks: Callbacks
) {
    /** Cara WebView giliran dipasang/dibangunkan. Service memakai
     *  HeadlessStage (diukur + layout tanpa ditempel ke jendela); Activity
     *  tetap memakai panggung FrameLayout-nya sendiri (attachToRelayStage). */
    interface RelayStage {
        suspend fun attach(webView: WebView)
    }

    data class Callbacks(
        /** Satu pesan (sistem / anggota) untuk ditulis ke grup. */
        val onMessage: (group: LocalGroup, senderLabel: String, text: String, senderId: String, attachment: GroupAttachment?) -> Unit,
        /** Teks status giliran (untuk indikator / notifikasi). */
        val onStatus: (String) -> Unit,
        /** Akun yang sedang digilirkan (untuk panggung Activity). */
        val onStageAccount: (String?) -> Unit,
        /** Progres Mode Otomatis (giliran terpakai / maks). */
        val onProgress: (turnsUsed: Int, maxTurns: Int) -> Unit,
        val isStopRequested: () -> Boolean,
        /** Notifikasi obrolan per giliran (service mengecek foreground dulu). */
        val onTurnNotification: (group: LocalGroup, senderLabel: String, reply: String) -> Unit
    )

    private val groupRepository = GroupRepository(appContext)

    /** Lampiran pemicu yang sedang diproses (untuk jalur pemilih file). */
    private val pendingAttachmentUris: ArrayDeque<Uri> = ArrayDeque()
    private var attachmentDelivered = false

    /** Potret lari yang sedang berjalan (ditulis ke RelayRunStore). */
    private var snapshot: RelayRun? = null

    private fun persist() {
        snapshot?.let { RelayRunStore.save(appContext, it) }
    }

    /** Jalankan satu lari (relay atau auto) sampai selesai / berhenti / gagal. */
    suspend fun execute(initialRun: RelayRun): RelayOutcome {
        return if (initialRun.isAuto) runAuto(initialRun) else runRelay(initialRun, null, null)
    }

    /**
     * Satu lari rotasi (relayRounds putaran): tiap anggota membalas
     * bergiliran lewat sesi muse.ai-nya. Dipakai rotasi manual maupun
     * tiap lari Mode Otomatis.
     */
    suspend fun runRelay(
        initialRun: RelayRun,
        onMemberTurn: ((MuseAccount) -> Unit)?,
        statusTextFor: ((MuseAccount, Int, Int) -> String)?
    ): RelayOutcome {
        val group = groupLoader(initialRun.groupId)
            ?: return RelayOutcome.Failed("grup tidak ditemukan.")
        val members = group.memberIds.mapNotNull { id -> accountsProvider().firstOrNull { it.id == id } }
        if (members.isEmpty() || (group.privateAccountId == null && members.size < 2)) return RelayOutcome.Failed("butuh minimal 2 akun anggota di grup ini.")
        val qaMode = initialRun.qaMode
        val rounds = if (qaMode) 1 else initialRun.rounds.coerceIn(1, 100)
        val transcript = initialRun.transcript.toMutableList()
        if (transcript.isEmpty()) transcript.add("Kamu" to initialRun.triggerText)
        val seenCount = initialRun.seenCount.toMutableMap()
        val startRound = initialRun.currentRound.coerceIn(1, rounds)
        val startMemberIndex = initialRun.memberIndex.coerceIn(0, members.size)
        snapshot = initialRun.copy(
            transcript = transcript,
            seenCount = seenCount,
            currentRound = startRound,
            memberIndex = startMemberIndex
        )
        persist()
        try {
            if (!initialRun.startMessageSent && !initialRun.isAuto && group.privateAccountId == null) {
                callbacks.onMessage(
                    group, "Sistem",
                    "Rotasi dimulai • $rounds putaran • ${members.size} akun" +
                        if (qaMode) " • Tanya Jawab" else "",
                    "system", null
                )
                snapshot = snapshot?.copy(startMessageSent = true)
                persist()
            }
            RelayLog.add(
                "ROTASI",
                (if (initialRun.resumed) "LANJUTKAN" else "MULAI") +
                    " grup \"${group.name}\" • $rounds putaran" +
                    (if (qaMode) " • Tanya Jawab" else "") +
                    " • anggota: " +
                    members.joinToString(", ") { it.label } +
                    " • pemicu: \"${initialRun.triggerText}\""
            )
            var stopped = false
            for (round in startRound..rounds) {
                if (stopped) break
                for ((index, member) in members.withIndex()) {
                    if (round == startRound && index < startMemberIndex) continue
                    if (callbacks.isStopRequested()) {
                        stopped = true
                        break
                    }
                    val fromIndex = seenCount[member.id] ?: 0
                    val newEntries = transcript
                        .subList(fromIndex, transcript.size)
                        .filter { it.first != member.label }
                    if (!qaMode && newEntries.isEmpty()) continue
                    callbacks.onStageAccount(member.id)
                    callbacks.onStatus(
                        statusTextFor?.invoke(member, round, rounds)
                            ?: if (group.privateAccountId != null) "Menunggu balasan ${member.label}…"
                            else "Giliran ${member.label} • putaran $round/$rounds…"
                    )
                    // v1.9.173: chat pribadi = pesan langsung apa adanya,
                    // tanpa bingkai grup/batas kata.
                    val prompt = if (group.privateAccountId != null) {
                        initialRun.triggerText
                    } else if (qaMode) {
                        GroupRelay.buildQaPrompt(member.label, group.name, initialRun.triggerText)
                    } else {
                        GroupRelay.buildPrompt(
                            groupName = group.name,
                            memberLabel = member.label,
                            memberNames = members.map { it.label },
                            entries = newEntries
                        )
                    }
                    val attachmentsForTurn =
                        if (round == 1 && member == members.first()) {
                            initialRun.triggerAttachmentUris.mapNotNull {
                                runCatching { Uri.parse(it) }.getOrNull()
                            }
                        } else {
                            emptyList()
                        }
                    // v1.9.3: anggota yang akunnya tidak konek dilewati saja,
                    // lari lanjut ke anggota berikutnya (bukan berhenti total).
                    val result = try {
                        runRelayTurn(member, prompt, attachmentsForTurn, fastPrivate = group.privateAccountId != null)
                    } catch (e: MemberOfflineException) {
                        RelayLog.add("ROTASI", "LEWATI ${member.label}: ${e.message}")
                        callbacks.onMessage(
                            group, "Sistem",
                            "⚠ ${member.label} dilewati — akunnya tidak konek (Tidak ada aktivitas di muse.ai). Buka akun itu di tab Akun, pastikan hijaunya nyala.",
                            "system", null
                        )
                        snapshot = snapshot?.copy(currentRound = round, memberIndex = index + 1)
                        persist()
                        continue
                    }
                    callbacks.onMessage(
                        group, member.label, result.reply, member.id, result.attachment
                    )
                    transcript.add(member.label to result.reply)
                    seenCount[member.id] = transcript.size
                    onMemberTurn?.invoke(member)
                    snapshot = snapshot?.copy(
                        transcript = transcript.toList(),
                        seenCount = seenCount.toMap(),
                        currentRound = round,
                        memberIndex = index + 1
                    )
                    persist()
                    callbacks.onTurnNotification(group, member.label, result.reply)
                }
            }
            RelayLog.add("ROTASI", "SELESAI grup \"${group.name}\"${if (stopped) " (dihentikan pengguna)" else ""}")
            return if (stopped) RelayOutcome.Stopped else RelayOutcome.Completed
        } catch (e: RelayException) {
            RelayLog.add("ROTASI", "BERHENTI: ${e.message}")
            return RelayOutcome.Failed(e.message ?: "gangguan tak terduga")
        } catch (e: CancellationException) {
            RelayLog.add("ROTASI", "TERPUTUS: proses rotasi dibatalkan sistem (aplikasi menyegarkan tampilannya)")
            // v1.9.174: chat pribadi tidak diganggu gelembung sistem rotasi
            // (Bos sendiri yang mematikan/menghentikan — bukan error).
            if (group.privateAccountId == null) {
                callbacks.onMessage(
                    group, "Sistem",
                    "Rotasi terputus di tengah jalan (aplikasi menyegarkan tampilannya). Kirim pesan lagi untuk mengulang.",
                    "system", null
                )
            }
            throw e
        } catch (e: Exception) {
            RelayLog.add("ROTASI", "BERHENTI (error): ${e.message}")
            return RelayOutcome.Failed(e.message ?: "gangguan tak terduga")
        } finally {
            callbacks.onStageAccount(null)
            callbacks.onStatus("")
            pendingAttachmentUris.clear()
            webViewManager.pauseAllWebViews()
        }
    }

    /**
     * Mode Otomatis: akun anggota terus saling membalas sendiri di latar
     * belakang (untuk riset). Satu lari = satu rotasi penuh; antar lari
     * ada jeda; tiap giliran anggota yang selesai dihitung ke cap.
     * Berhenti bila: cap tercapai, tombol Berhenti, atau error.
     */
    private suspend fun runAuto(initialRun: RelayRun): RelayOutcome {
        val group = groupLoader(initialRun.groupId)
            ?: return RelayOutcome.Failed("grup tidak ditemukan.")
        val members = group.memberIds.mapNotNull { id -> accountsProvider().firstOrNull { it.id == id } }
        if (members.size < 2) return RelayOutcome.Failed("butuh minimal 2 akun anggota di grup ini.")
        val maxTurns = initialRun.maxTurns.coerceIn(1, 100)
        val delaySec = initialRun.delaySec.coerceIn(0, 120)
        var turnsUsed = initialRun.turnsUsed
        snapshot = initialRun.copy(turnsUsed = turnsUsed)
        persist()
        if (!initialRun.startMessageSent) {
            callbacks.onMessage(
                group, "Sistem",
                "Otomatis rotasi $maxTurns jeda ${delaySec}detik anggota saling membalas",
                "system", null
            )
            RelayLog.add(
                "OTOMATIS",
                "MULAI grup \"${group.name}\" • maks $maxTurns giliran • jeda ${delaySec}dtk • anggota: " +
                    members.joinToString(", ") { it.label }
            )
            snapshot = snapshot?.copy(startMessageSent = true)
            persist()
        } else {
            RelayLog.add(
                "OTOMATIS",
                "LANJUTKAN grup \"${group.name}\" • giliran $turnsUsed/$maxTurns • jeda ${delaySec}dtk"
            )
        }
        var runNo = 0
        var pendingResume: RelayRun? = initialRun
        while (turnsUsed < maxTurns) {
            if (callbacks.isStopRequested()) {
                callbacks.onMessage(group, "Sistem", "Mode Otomatis dihentikan.", "system", null)
                RelayLog.add("OTOMATIS", "BERHENTI grup \"${group.name}\" • $turnsUsed giliran")
                return RelayOutcome.Stopped
            }
            if (latestTranscriptEntries(group).isEmpty()) {
                callbacks.onMessage(group, "Sistem", "Mode Otomatis berhenti: tidak ada pesan untuk dilanjutkan.", "system", null)
                return RelayOutcome.Completed
            }
            runNo++
            RelayLog.add("OTOMATIS", "lari ke-$runNo grup \"${group.name}\" • giliran $turnsUsed/$maxTurns")
            val turnsBeforeRun = turnsUsed
            // Lari pertama memakai posisi tersimpan (bila resume); lari
            // berikut mulai baru dengan pemicu "Lanjutkan diskusi."
            val passRun = pendingResume?.takeIf { it.resumed } ?: initialRun.copy(
                triggerText = "Lanjutkan diskusi.",
                triggerAttachmentUris = emptyList(),
                transcript = emptyList(),
                seenCount = emptyMap(),
                currentRound = 1,
                memberIndex = 0,
                turnsUsed = turnsUsed,
                startMessageSent = true
            )
            pendingResume = null
            val outcome = runRelay(
                passRun,
                onMemberTurn = {
                    turnsUsed++
                    snapshot = snapshot?.copy(turnsUsed = turnsUsed)
                    persist()
                    callbacks.onProgress(turnsUsed, maxTurns)
                },
                statusTextFor = { member, _, _ ->
                    "Giliran ke-${turnsUsed + 1} dari maks $maxTurns • ${member.label}…"
                }
            )
            when (outcome) {
                is RelayOutcome.Failed -> {
                    callbacks.onMessage(group, "Sistem", "Mode Otomatis berhenti: ${outcome.reason}", "system", null)
                    RelayLog.add("OTOMATIS", "BERHENTI (error) grup \"${group.name}\": ${outcome.reason}")
                    return outcome
                }
                RelayOutcome.Stopped -> {
                    callbacks.onMessage(group, "Sistem", "Mode Otomatis dihentikan.", "system", null)
                    RelayLog.add("OTOMATIS", "BERHENTI grup \"${group.name}\" • $turnsUsed giliran")
                    return outcome
                }
                RelayOutcome.Completed -> {
                    // Pengaman: bila satu lari tidak menghasilkan giliran
                    // sama sekali, berhenti daripada berputar tanpa henti.
                    if (turnsUsed == turnsBeforeRun) {
                        callbacks.onMessage(
                            group, "Sistem",
                            "Mode Otomatis berhenti: tidak ada giliran baru yang terjadi.",
                            "system", null
                        )
                        RelayLog.add("OTOMATIS", "BERHENTI grup \"${group.name}\": lari tanpa giliran")
                        return RelayOutcome.Completed
                    }
                }
            }
            if (turnsUsed >= maxTurns) {
                callbacks.onMessage(group, "Sistem", "Mode Otomatis selesai • $turnsUsed giliran.", "system", null)
                RelayLog.add("OTOMATIS", "SELESAI grup \"${group.name}\" • $turnsUsed giliran")
                return RelayOutcome.Completed
            }
            // Simpan posisi lari berikut (transkrip baru) supaya bila proses
            // mati saat jeda, lanjutan mulai dari lari baru, bukan mengulang
            // posisi akhir lari yang baru selesai.
            snapshot = snapshot?.copy(
                triggerText = "Lanjutkan diskusi.",
                triggerAttachmentUris = emptyList(),
                transcript = emptyList(),
                seenCount = emptyMap(),
                currentRound = 1,
                memberIndex = 0,
                turnsUsed = turnsUsed
            )
            persist()
            // Jeda antar lari — bisa dipotong tombol Berhenti.
            var waited = 0
            while (waited < delaySec) {
                if (callbacks.isStopRequested()) break
                callbacks.onStatus("Mode Otomatis • jeda ${delaySec - waited} detik sebelum lari berikutnya…")
                delay(1_000L)
                waited++
            }
            if (callbacks.isStopRequested()) {
                callbacks.onMessage(group, "Sistem", "Mode Otomatis dihentikan.", "system", null)
                RelayLog.add("OTOMATIS", "BERHENTI grup \"${group.name}\" • $turnsUsed giliran")
                return RelayOutcome.Stopped
            }
        }
        return RelayOutcome.Completed
    }

    /** Entri transkrip terbaru (tanpa pesan sistem) sebagai benih lari berikutnya. */
    private fun latestTranscriptEntries(group: LocalGroup, maxEntries: Int = 8): List<Pair<String, String>> {
        return groupRepository.loadMessages()
            .filter { it.groupId == group.id && it.senderId != "system" && it.text.isNotBlank() }
            .takeLast(maxEntries)
            .map { it.senderLabel to it.text }
    }

    private fun handleFileChooser(
        filePathCallback: ValueCallback<Array<Uri>>,
        @Suppress("UNUSED_PARAMETER") fileChooserParams: WebChromeClient.FileChooserParams
    ): Boolean {
        // Cabang programatik (rotasi): lampiran yang sedang dikirim langsung
        // diserahkan ke chooser tanpa membuka pemilih file. Service tidak
        // punya Activity untuk membuka pemilih, jadi selain itu kembalikan
        // false (injeksi data tetap jalur utama).
        val uri = pendingAttachmentUris.firstOrNull()
        if (uri != null) {
            pendingAttachmentUris.removeFirst()
            attachmentDelivered = true
            filePathCallback.onReceiveValue(arrayOf(uri))
            return true
        }
        return false
    }

    private suspend fun obtainRelayWebView(account: MuseAccount): WebView {
        webViewManager.peekWebView(account.id)?.let { return it }
        return withContext(Dispatchers.Main) {
            webViewManager.getOrCreateWebView(
                context = appContext,
                account = account,
                onProgressChanged = {},
                // Service tidak memperbarui state UI akun (kuota dsb.) —
                // pemakaian ditangkap tapi tidak dipakai.
                onUsageCaptured = { _, _ -> },
                onUsageSyncFailed = {},
                onRendererGone = {
                    RelayLog.add("ROTASI", "renderer ${account.label} hilang — sesi dibuat ulang saat giliran berikutnya")
                },
                onShowFileChooser = ::handleFileChooser
            )
        }
    }

    private suspend fun runRelayTurn(
        account: MuseAccount,
        prompt: String,
        attachmentUris: List<Uri> = emptyList(),
        fastPrivate: Boolean = false
    ): RelayTurnResult {
        // v1.9.174: chat pribadi jalur cepat — poll 400ms (bukan 1 dtk
        // berlapis) dan jeda tetap dipotong; grup tidak berubah.
        val pollMs = if (fastPrivate) 400L else 1_000L
        val tag = "ROTASI"
        val webView = obtainRelayWebView(account)
        stage.attach(webView)
        webViewManager.resumeActiveWebView(account.id)
        RelayLog.add(tag, "--- giliran ${account.label} ---")
        RelayLog.add(tag, "prompt (${prompt.length} char): " + prompt.replace("\n", " ⏎ ").take(500))

        val currentUrl = withContext(Dispatchers.Main) { webView.url }
        if (currentUrl.isNullOrBlank() || currentUrl == "about:blank") {
            withContext(Dispatchers.Main) { webView.loadUrl(account.targetUrl) }
            RelayLog.add(tag, "memuat ${account.targetUrl}")
        }

        // Tunggu kolom chat muncul (halaman selesai dimuat & akun sudah login).
        callbacks.onStatus("Membuka sesi ${account.label}…")
        var composerState = "no-composer"
        val waitStart = System.currentTimeMillis()
        var lastLoggedState = ""
        while (System.currentTimeMillis() - waitStart < 45_000L) {
            if (callbacks.isStopRequested()) throw RelayException("dihentikan pengguna.")
            composerState = GroupRelay.checkComposer(webView)
            if (composerState != lastLoggedState) {
                RelayLog.add(tag, "cek composer ${account.label}: $composerState")
                lastLoggedState = composerState
            }
            if (composerState == "ready") break
            if (composerState == "login") {
                throw RelayException(
                    "akun ${account.label} belum login di muse.ai. Buka akunnya di tab Akun, login dulu, lalu coba lagi."
                )
            }
            delay(pollMs)
        }
        if (composerState != "ready") {
            RelayLog.add(tag, "composer tidak siap: ${describeProbe(GroupRelay.probeState(webView))}")
            throw RelayException(
                "kolom chat muse.ai untuk akun ${account.label} tidak ditemukan (halaman belum siap / tampilan berubah)."
            )
        }
        if (!fastPrivate) delay(800L)
        // v1.9.45: halaman harus mengira dirinya terlihat — kalau aplikasi
        // diminimize, Chromium menandai halaman tersembunyi dan muse.ai
        // bisa menahan balasan. Dipanggil tiap giliran setelah halaman
        // termuat (dan setelah muat ulang) supaya lari jalan di latar.
        keepPageVisible(webView)

        // v1.9.12: bangunkan sesi cara hantu — tanpa keyboard.
        val wakeHow = wakeRelayWebView(webView, settleMs = if (fastPrivate) 250L else 700L)
        RelayLog.add(tag, "bangunkan sesi ${account.label} (ghost: $wakeHow)")

        // v1.9.7: pastikan masih di halaman chat setelah ketukan — bila halaman
        // berpindah (mis. ke daftar chat), muat ulang sesi dan tunggu composer.
        var composerState2 = GroupRelay.checkComposer(webView)
        if (composerState2 != "ready") {
            RelayLog.add(tag, "composer ${account.label} hilang setelah ketukan ($composerState2) — muat ulang halaman")
            withContext(Dispatchers.Main) { webView.loadUrl(account.targetUrl) }
            val recoverStart = System.currentTimeMillis()
            var recovered = false
            while (System.currentTimeMillis() - recoverStart < 30_000L) {
                if (callbacks.isStopRequested()) throw RelayException("dihentikan pengguna.")
                composerState2 = GroupRelay.checkComposer(webView)
                if (composerState2 == "ready") { recovered = true; break }
                if (composerState2 == "login") {
                    throw RelayException(
                        "akun ${account.label} belum login di muse.ai. Buka akunnya di tab Akun, login dulu, lalu coba lagi."
                    )
                }
                delay(1_000L)
            }
            if (!recovered) {
                throw RelayException(
                    "kolom chat muse.ai untuk akun ${account.label} tidak ditemukan setelah muat ulang (halaman berpindah saat membangunkan sesi)."
                )
            }
            delay(800L)
            keepPageVisible(webView)
        }

        val baseline = GroupRelay.probeState(webView)
        RelayLog.add(tag, "baseline ${account.label}: ${describeProbe(baseline)}")
        val baseAssistant = baseline?.assistantCount ?: 0
        val baseUser = baseline?.userCount ?: 0

        // v1.9.38: jeda penyelesaian 1 detik DIHAPUS (Yagi: "potong jeda") —
        // pengaman kirim yang ketat (prompt harus tampak di halaman, sampai
        // 3 percobaan + kirim ulang) sudah cukup; hemat ~1 dtk/giliran.
        if (!fastPrivate) RelayLog.add(tag, "sensus DOM ${account.label}: " + GroupRelay.domCensus(webView).take(900))

        // Lampiran balasan yang sudah ada di halaman (acuan untuk mendeteksi
        // lampiran baru yang dibagikan akun ini di balasannya).
        val baseLinks = GroupRelay.attachmentLinks(webView)

        for (attachmentUri in attachmentUris) {
            pendingAttachmentUris.clear()
            pendingAttachmentUris.addLast(attachmentUri)
            attachmentDelivered = false
            callbacks.onStatus("Melampirkan file ke ${account.label}…")
            // Langkah 0 (v1.5.8): injeksi data. Pemilih file WebView TIDAK PERNAH
            // terbuka dari klik JS (log 07:30 & 07:33: input & tombol terklik,
            // chooser tetap diam — klik tanpa gestur pengguna tidak memicu
            // chooser di WebView ini), jadi berkas disuntikkan langsung ke
            // input file composer lewat DataTransfer + event 'change', memakai
            // jalur unggah halaman itu sendiri. Batas 8 MB (base64 via JS).
            val attachName = attachmentDisplayName(appContext, attachmentUri)
            val attachMime = appContext.contentResolver.getType(attachmentUri) ?: "application/octet-stream"
            val attachBytes = withContext(Dispatchers.IO) {
                readAttachmentBytes(appContext, attachmentUri, 8 * 1024 * 1024)
            }
            if (attachBytes != null && attachName != null) {
                val b64 = android.util.Base64.encodeToString(attachBytes, android.util.Base64.NO_WRAP)
                val dataResult = GroupRelay.attachFileData(webView, b64, attachName, attachMime)
                RelayLog.add(tag, "lampirkan ke ${account.label} [data]: $dataResult")
                if (dataResult == "injected") {
                    // Unggahan butuh waktu: tunggu nama file muncul sebagai
                    // chip lampiran di composer (maks 10 detik).
                    val probeStart = System.currentTimeMillis()
                    while (System.currentTimeMillis() - probeStart < 10_000L) {
                        if (GroupRelay.pageText(webView).contains(attachName)) {
                            attachmentDelivered = true
                            break
                        }
                        delay(1_000L)
                    }
                    RelayLog.add(
                        tag,
                        if (attachmentDelivered) "chip lampiran '$attachName' terlihat di composer ${account.label}"
                        else "chip lampiran '$attachName' tidak muncul di composer ${account.label} setelah injeksi"
                    )
                }
            } else {
                RelayLog.add(tag, "lampiran ${account.label}: lewati injeksi data (nama/file tidak terbaca atau >8 MB)")
            }
            if (!attachmentDelivered) {
                // Cadangan: pemilih file (input, tombol, menu) — sejauh ini
                // tidak pernah membuka chooser, tapi tetap dicoba.
                val attachSteps = listOf(
                    "input" to suspend { GroupRelay.clickAttachInput(webView) },
                    "tombol" to suspend { GroupRelay.clickAttach(webView) },
                    "menu" to suspend { GroupRelay.clickAttachMenu(webView) }
                )
                for ((stepName, step) in attachSteps) {
                    if (attachmentDelivered) break
                    val result = step()
                    RelayLog.add(tag, "lampirkan ke ${account.label} [$stepName]: $result")
                    if (result.startsWith("clicked")) {
                        val attachStart = System.currentTimeMillis()
                        while (System.currentTimeMillis() - attachStart < 2_500L) {
                            if (attachmentDelivered) break
                            delay(500L)
                        }
                    }
                }
            }
            if (attachmentDelivered) {
                RelayLog.add(tag, "lampiran TERPASANG di sesi ${account.label}")
            } else {
                RelayLog.add(tag, "lampiran tidak terpasang di sesi ${account.label} (chooser tidak terbuka) — lanjut teks saja")
            }
            pendingAttachmentUris.clear()
        }
        // Jangkar teks: selector pesan halaman ini tidak stabil (hitungan pesan
        // selalu 0 di log), jadi verifikasi kirim & tangkap balasan memakai teks
        // halaman (innerText) dengan jangkar kepala & ekor prompt. Kemunculan
        // kepala prompt harus BERTAMBAH dari baseline — sesi yang sama bisa
        // berisi prompt lama yang identik dari lari sebelumnya.
        val promptHead = prompt.take(80)
        val promptTail = prompt.substringAfterLast("\n").takeLast(60)
        fun occOf(text: String): Int =
            if (promptHead.isEmpty()) 0 else text.split(promptHead).size - 1
        // v1.9.2 (log #8): saat model belum mulai menulis, area balasan berisi
        // label status "Masih mengirim" — teks statis yang lolos uji stabilitas
        // (3-6 poll tak berubah) lalu tercatat sebagai balasan palsu 14 char dan
        // meracuni transkrip (9 dari 28 giliran di log #8). Baris-baris status
        // ini dibuang; bila tak tersisa teks, anggap belum ada balasan.
        val generatingStatusLines = setOf(
            "masih mengirim",
            "mengirim",
            "mengetik",
            "masih mengetik",
            "memuat",
            "memuat obrolan",
            "memuat pesan yang diformat",
            "memuat navigasi seluler"
        )
        fun isGeneratingStatusLine(line: String): Boolean {
            val normalized = line.trim().trimEnd('…', '.').trim().lowercase()
            return normalized in generatingStatusLines
        }
        fun extractReply(text: String, minOcc: Int): String {
            if (occOf(text) <= minOcc) return ""
            val headIdx = text.lastIndexOf(promptHead)
            if (headIdx < 0) return ""
            val tailIdx = text.indexOf(promptTail, headIdx)
            if (tailIdx < 0) return ""
            var rest = text.substring(tailIdx + promptTail.length)
            val cut = rest.indexOf("Kirim pesan")
            if (cut >= 0) rest = rest.substring(0, cut)
            var cleaned = rest.lines()
                .map { it.trim() }
                .filter { line -> line.isNotEmpty() && !isGeneratingStatusLine(line) }
                .joinToString("\n")
                .trim()
            if (cleaned.lowercase().startsWith("masih mengirim")) {
                cleaned = cleaned.substring("masih mengirim".length)
                    .trim().trimStart('…', '.', ':', '—').trim()
            }
            return cleaned.take(2_500).trim()
        }
        val baseOcc = occOf(GroupRelay.pageText(webView))
        RelayLog.add(tag, "jangkar teks ${account.label}: kemunculan prompt di baseline=$baseOcc")

        suspend fun finishTurn(reply: String): RelayTurnResult {
            val replyAttachment = captureReplyAttachment(webView, baseLinks)
            return RelayTurnResult(reply.take(6_000), replyAttachment)
        }

        // Kirim dengan percobaan berulang. Pesan dianggap terkirim HANYA bila pesan
        // pengguna/balasan benar-benar muncul di halaman, atau halaman sedang
        // memproses (generating) dengan kolom kosong pada dua probe berurutan.
        // (Pelajaran dari log 2026-12-07: kolom kosong saja BUKAN bukti terkirim —
        // pesan bisa hilang diam-diam bila klien chat belum siap.)
        callbacks.onStatus("Mengirim pesan ke ${account.label}…")
        var sent = false
        var attempt = 0
        while (!sent && attempt < 3) {
            attempt++
            val before = GroupRelay.probeState(webView)
            if ((before?.composerLen ?: 0) < prompt.length / 2) {
                val fillResult = GroupRelay.fillComposer(webView, prompt)
                RelayLog.add(tag, "percobaan #$attempt isi composer ${account.label}: $fillResult")
                if (fillResult == "no-composer") {
                    delay(1_000L)
                    continue
                }
                delay(if (fastPrivate) 250L else 700L)
                val afterFill = GroupRelay.probeState(webView)
                RelayLog.add(tag, "percobaan #$attempt setelah isi: ${describeProbe(afterFill)}")
                val snippet = afterFill?.composerSnippet?.trim().orEmpty()
                val fillOk = (afterFill?.composerLen ?: 0) >= prompt.length / 2 ||
                    (snippet.length >= 12 && prompt.contains(snippet.take(24)))
                if (!fillOk) {
                    RelayLog.add(tag, "percobaan #$attempt teks tidak masuk kolom — ulangi")
                    delay(1_000L)
                    continue
                }
            }
            val sendResult = GroupRelay.clickSend(webView)
            RelayLog.add(tag, "percobaan #$attempt klik kirim ${account.label}: $sendResult")
            if (sendResult == "no-send") {
                GroupRelay.pressEnter(webView)
                RelayLog.add(tag, "percobaan #$attempt tombol kirim tidak ada — pakai Enter")
            }
            val watchStart = System.currentTimeMillis()
            var genEmptyStreak = 0
            while (System.currentTimeMillis() - watchStart < 12_000L) {
                if (callbacks.isStopRequested()) throw RelayException("dihentikan pengguna.")
                delay(pollMs)
                val p = GroupRelay.probeState(webView)
                RelayLog.add(tag, "percobaan #$attempt verifikasi: ${describeProbe(p)}")
                val occNow = occOf(GroupRelay.pageText(webView))
                if (occNow > baseOcc) {
                    RelayLog.add(tag, "percobaan #$attempt prompt TAMPAK di halaman (kemunculan $occNow > baseline $baseOcc)")
                    sent = true
                    break
                }
                if (p != null && p.generating && p.composerLen == 0) {
                    genEmptyStreak++
                    if (genEmptyStreak >= 2) {
                        sent = true
                        break
                    }
                } else {
                    genEmptyStreak = 0
                }
            }
            if (!sent) {
                RelayLog.add(tag, "percobaan #$attempt TIDAK terbukti terkirim")
                delay(1_000L)
            }
        }
        if (!sent) {
            throw RelayException(
                "pesan tidak benar-benar terkirim dari sesi ${account.label} setelah 3 percobaan " +
                    "(pesan tidak muncul di halaman chat-nya). Keadaan halamannya tercatat di log teknis."
            )
        }
        RelayLog.add(tag, "pesan TERKIRIM ke ${account.label} (percobaan #$attempt), menunggu balasan…")

        // Tunggu balasan baru selesai ditulis. Stabilitas teks adalah sinyal utama;
        // status generating hanya memperketat syarat (tombol stop bisa berasal dari elemen lain).
        callbacks.onStatus("Menunggu balasan ${account.label}…")
        val deadline = System.currentTimeMillis() + 240_000L
        var stableText: String? = null
        var stablePolls = 0
        var pollNo = 0
        var lastSummary = ""
        var sentAt = System.currentTimeMillis()
        var resent = false
        // v1.9.3: hitung poll berturut-turut saat akun tampak tidak konek.
        var idleStreak = 0
        while (System.currentTimeMillis() < deadline) {
            if (callbacks.isStopRequested()) throw RelayException("dihentikan pengguna.")
            delay(pollMs)
            pollNo++
            val poll = GroupRelay.probeState(webView)
            val pageTxt = GroupRelay.pageText(webView)
            val occNow = occOf(pageTxt)
            val replyNow = extractReply(pageTxt, baseOcc)
            val summary = "kemunculan=$occNow gen=${poll?.generating} balasan=${replyNow.length}char"
            if (summary != lastSummary || pollNo % 10 == 0) {
                RelayLog.add(tag, "tunggu balasan #$pollNo: $summary")
                lastSummary = summary
            }
            // Pesan terdeteksi jatuh: prompt tidak tampak di halaman sama sekali
            // setelah 25 detik dan halaman tidak sedang memproses.
            if (!resent && occNow <= baseOcc && poll?.generating != true &&
                System.currentTimeMillis() - sentAt > 25_000L
            ) {
                resent = true
                RelayLog.add(tag, "pesan terdeteksi JATUH (prompt tak tampak di halaman) — kirim ulang sekali")
                callbacks.onStatus("Mengirim ulang ke ${account.label}…")
                GroupRelay.fillComposer(webView, prompt)
                delay(700L)
                GroupRelay.clickSend(webView)
                sentAt = System.currentTimeMillis()
                idleStreak = 0
                callbacks.onStatus("Menunggu balasan ${account.label}…")
                continue
            }
            if (replyNow.isEmpty()) {
                stableText = null
                stablePolls = 0
                // v1.9.3: akun tidak konek di muse.ai ("Tidak ada aktivitas")
                // tidak akan menjawab — jangan bakar waktu sampai timeout
                // 4 menit. Bila balasan masih kosong DAN label itu tampak
                // terus-menerus, lewati anggota ini. Batas 30 detik bila
                // tidak sedang memproses; 120 detik bila generating==true
                // tapi teks tak kunjung muncul (giliran paling lambat yang
                // pernah tercatat baru keluar teks di detik ke-65, log #9).
                if (pageTxt.contains("tidak ada aktivitas", ignoreCase = true)) {
                    idleStreak++
                    val limit = ((if (poll?.generating == true) 120 else 30) * 1_000L / pollMs).toInt()
                    if (idleStreak >= limit) {
                        RelayLog.add(tag, "akun ${account.label} TIDAK KONEK (Tidak ada aktivitas, $idleStreak detik tanpa teks, generating=${poll?.generating}) — giliran dilewati")
                        throw MemberOfflineException(
                            "akun ${account.label} tidak konek (Tidak ada aktivitas di muse.ai)"
                        )
                    }
                } else {
                    idleStreak = 0
                }
                continue
            }
            idleStreak = 0
            if (replyNow == stableText) {
                stablePolls++
                // v1.9.38: syarat stabil dipotong 3→2 poll saat tidak
                // generating (Yagi: "potong jeda") — model sudah berhenti,
                // teks sama 2 dtk berturut-turut = selesai. Saat generating
                // tetap 6 poll; filter label status tetap jalan.
                val needed = if (poll?.generating == true) 6 else 2
                if (stablePolls >= needed) {
                    RelayLog.add(tag, "balasan DITERIMA dari ${account.label} (${replyNow.length} char)")
                    return finishTurn(replyNow)
                }
            } else {
                stableText = replyNow
                stablePolls = 0
            }
        }
        // Timeout: pakai balasan yang sudah stabil bila ada, daripada gagal total.
        val finalReply = extractReply(GroupRelay.pageText(webView), baseOcc)
        RelayLog.add(tag, "timeout — balasan akhir terdeteksi: ${finalReply.length} char")
        if (finalReply.length >= 2 && finalReply == stableText) {
            RelayLog.add(tag, "balasan stabil dipakai meski timeout (${finalReply.length} char)")
            return finishTurn(finalReply)
        }
        // Pesan di grup dibuat SINGKAT — penjelasan lengkapnya hanya di log teknis.
        RelayLog.add(tag, "kemungkinan menunggu persetujuan di sesi ${account.label} — buka akun itu di tab Akun untuk menyetujui, lalu kirim pesan lagi")
        throw RelayException("akun ${account.label} tidak jawab dalam 4 menit")
    }

    /** Lampiran baru yang dibagikan akun di balasannya (bila ada) — diunduh
     *  dari sesinya supaya masuk ke grup sebagai lampiran balasan itu. */
    private suspend fun captureReplyAttachment(
        webView: WebView,
        baseLinks: List<GroupRelay.AttachmentLink>
    ): GroupAttachment? {
        val now = GroupRelay.attachmentLinks(webView)
        val baseHrefs = baseLinks.map { it.href }.toSet()
        val fresh = now.firstOrNull { it.href !in baseHrefs } ?: return null
        RelayLog.add("ROTASI", "lampiran balasan terdeteksi: ${fresh.name} (${fresh.href.take(120)})")
        return downloadSessionFile(fresh)
    }

    private suspend fun downloadSessionFile(link: GroupRelay.AttachmentLink): GroupAttachment? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val url = if (link.href.startsWith("http")) link.href else "https://muse.ai" + link.href
                val safeName = link.name.replace(Regex("[^a-zA-Z0-9._-]+"), "_").take(100)
                    .ifBlank { "lampiran" }
                val tempDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: return@runCatching null
                val tempName = UUID.randomUUID().toString().take(8) + "_$safeName"
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                    setTitle("Lampiran rotasi: $safeName")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN)
                    setDestinationInExternalFilesDir(
                        appContext, Environment.DIRECTORY_DOWNLOADS, tempName
                    )
                }
                val downloadId = dm.enqueue(request)
                val deadline = System.currentTimeMillis() + 60_000L
                var done = false
                while (System.currentTimeMillis() < deadline) {
                    val status = dm.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
                        if (cursor.moveToFirst()) {
                            cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        } else -1
                    }
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        done = true
                        break
                    }
                    if (status == DownloadManager.STATUS_FAILED) break
                    delay(1_000L)
                }
                if (!done) return@runCatching null
                val tempFile = File(tempDir, tempName)
                if (!tempFile.exists() || tempFile.length() == 0L) return@runCatching null
                val dir = File(appContext.filesDir, "group_attachments").apply { mkdirs() }
                val dest = File(dir, tempName)
                if (!tempFile.renameTo(dest)) {
                    tempFile.copyTo(dest, overwrite = true)
                    tempFile.delete()
                }
                val ext = safeName.substringAfterLast('.', "").lowercase()
                GroupAttachment(
                    uri = FileProvider.getUriForFile(appContext, RELAY_FILE_PROVIDER_AUTHORITY, dest),
                    name = link.name,
                    mime = android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(ext),
                    size = dest.length()
                )
            }.getOrNull()
        }
    }
}

/** Panggung headless untuk service (v1.9.82): WebView diukur + layout ke
 *  ukuran layar penuh TANPA ditempel ke jendela, supaya width/height > 0
 *  dan dispatchTouchEvent (ghost wake) tetap bekerja. Dipanggil di thread
 *  utama; resumeTimers/onResume menjaga halaman tetap hidup. */
class HeadlessStage(private val context: Context) : RelayEngine.RelayStage {
    override suspend fun attach(webView: WebView) {
        withContext(Dispatchers.Main) {
            val metrics = context.resources.displayMetrics
            val w = metrics.widthPixels.coerceAtLeast(720)
            val h = metrics.heightPixels.coerceAtLeast(1280)
            webView.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            webView.layout(0, 0, w, h)
            webView.resumeTimers()
            webView.onResume()
        }
    }
}

/** Otoritas FileProvider untuk lampiran balasan yang diunduh service.
 *  (MainActivity.kt punya konstanta file-private bernama sama — nama ini
 *  dibedakan supaya tidak bentrok di paket yang sama.) */
internal val RELAY_FILE_PROVIDER_AUTHORITY = BuildConfig.APPLICATION_ID + ".fileprovider"

internal open class RelayException(message: String) : Exception(message)

/** v1.9.3: giliran dilewati karena akun tidak konek di muse.ai
 *  ("Tidak ada aktivitas"). Berbeda dari RelayException biasa — lari
 *  rotasi LANJUT ke anggota berikutnya, bukan berhenti total. */
internal class MemberOfflineException(message: String) : RelayException(message)

internal data class RelayTurnResult(val reply: String, val attachment: GroupAttachment? = null)

/** Hasil satu lari engine. Public (bukan internal) karena dipakai sebagai
 *  tipe kembalian fungsi public RelayEngine.execute/runRelay/runAuto. */
sealed interface RelayOutcome {
    data object Completed : RelayOutcome
    data object Stopped : RelayOutcome
    data class Failed(val reason: String) : RelayOutcome
}

/** v1.9.45: buat halaman mengira dirinya terlihat — saat aplikasi
 *  diminimize, Chromium menandai halaman tersembunyi
 *  (document.hidden) dan muse.ai bisa menahan balasan. */
internal suspend fun keepPageVisible(webView: WebView) {
    GroupRelay.evalJs(
        webView,
        "(function(){try{" +
            "Object.defineProperty(Document.prototype,'visibilityState',{get:function(){return 'visible';},configurable:true});" +
            "Object.defineProperty(Document.prototype,'hidden',{get:function(){return false;},configurable:true});" +
            "}catch(e){} return 'ok';})()"
    )
}

/** v1.9.19: "bangunkan hantu" v3 — ketuk di AREA PESAN (di atas composer),
 *  bukan di tengah WebView. Membaca kotak composer lewat JS lalu mengetuk
 *  40dp di ATAS tepi atas composer (area pesan, tidak pernah composer);
 *  bila kotak tidak terbaca, jatuh ke seperempat atas layar. Tetap tanpa
 *  focus() dan dengan jaring pengaman sembunyikan keyboard 700ms setelah
 *  ketuk. Mengembalikan cara bangunkan, untuk log teknis. */
internal suspend fun wakeRelayWebView(webView: WebView, settleMs: Long = 700L): String {
    val rect = GroupRelay.composerRect(webView)
    val tapped = withContext(Dispatchers.Main) {
        val w = webView.width
        val h = webView.height
        if (w <= 0 || h <= 0) return@withContext "no-view"
        val density = webView.resources.displayMetrics.density
        val (x, y) = if (rect != null) {
            val aboveComposer = rect.y * webView.scale - 40f * density
            val clampedY = aboveComposer.coerceIn(
                16f * density,
                (h - 16f * density).coerceAtLeast(16f * density)
            )
            (w / 2f) to clampedY
        } else {
            (w / 2f) to (h * 0.25f)
        }
        webView.requestFocus()
        val downTime = SystemClock.uptimeMillis()
        webView.dispatchTouchEvent(
            MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
        )
        webView.dispatchTouchEvent(
            MotionEvent.obtain(downTime, downTime + 80, MotionEvent.ACTION_UP, x, y, 0)
        )
        if (rect != null) "atas-composer" else "fallback-atas"
    }
    delay(settleMs)
    withContext(Dispatchers.Main) {
        val imm = webView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(webView.windowToken, 0)
    }
    return "ghost v3 $tapped"
}

internal fun describeProbe(p: GroupRelay.ProbeState?): String {
    if (p == null) return "probe=null"
    return "url=${p.url} judul=\"${p.title}\" composer=${p.composerFound} " +
        "isiKolom=${p.composerLen}char cuplikan=\"${p.composerSnippet}\" " +
        "pesanUser=${p.userCount} pesanAssistant=${p.assistantCount} " +
        "generating=${p.generating} teksBalasan=${p.lastAssistantText.length}char"
}

/** Nama tampilan sebuah URI lampiran (kolom OpenableColumns, atau nama file). */
internal fun attachmentDisplayName(context: Context, uri: Uri): String? {
    if (uri.scheme == "content") {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
}

/** Membaca isi URI lampiran, maksimal [maxBytes]; null bila gagal / terlalu besar. */
internal fun readAttachmentBytes(context: Context, uri: Uri, maxBytes: Int): ByteArray? {
    return runCatching {
        val stream = if (uri.scheme == "file") {
            java.io.FileInputStream(java.io.File(uri.path ?: return null))
        } else {
            context.contentResolver.openInputStream(uri) ?: return null
        }
        stream.use {
            val buf = ByteArray(32 * 1024)
            val out = java.io.ByteArrayOutputStream()
            var total = 0
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) return null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull()
}
