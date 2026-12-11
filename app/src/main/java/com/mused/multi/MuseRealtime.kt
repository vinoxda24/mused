package com.mused.multi

import com.mused.multi.ui.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Backend realtime punya Bos sendiri (v1.9.182), pengganti Muse Talk
 * Bridge. Pesan disimpan per baris di tabel public.messages Supabase
 * muse-talk; app menerima lewat WebSocket Supabase Realtime
 * (postgres_changes INSERT, filter room=eq.semua) dan mengirim lewat
 * POST /rest/v1/messages. Pengaturan memakai BridgeSettings yang sama
 * (Supabase URL, anon key, nama anggota) — Bos tidak isi ulang.
 */
data class RealtimeRow(
    val id: Long,
    val room: String = MuseRealtimeClient.ROOM,
    val sender: String,
    val text: String,
    val attachments: List<MessageAttachment> = emptyList()
)

object MuseRealtimeClient {
    const val ROOM = "semua"

    /** v1.9.196: room SKY per grup dari nama grup (slug). Grup SKY
     *  lama tetap room "semua"; grup "Bertiga" -> room "bertiga". */
    fun roomForGroup(groupName: String): String {
        val slug = groupName.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return if (slug.isBlank() || slug == "sky" || slug == ROOM) ROOM else slug
    }

    private val attachmentMarkerRegex = Regex(
        """\[lampiran-storage: ([^|\]]+)\|([^|\]]+)\|(\d+)\|(https?://[^\]]+)\]"""
    )

    suspend fun post(
        settings: BridgeSettings,
        text: String,
        attachment: JSONObject? = null,
        room: String = ROOM
    ): Long = withContext(Dispatchers.IO) {
        require(settings.isConfigured) { "Pengaturan Supabase belum lengkap" }
        val base = settings.supabaseUrl.trim().trimEnd('/')
        val payload = JSONObject()
            .put("room", room)
            .put("sender", settings.memberName)
            .put("text", text)
        if (attachment != null) payload.put("attachment", attachment)
        val body = request(
            url = "$base/rest/v1/messages",
            method = "POST",
            anonKey = settings.anonKey,
            payload = payload.toString(),
            prefer = "return=representation"
        )
        JSONArray(body).optJSONObject(0)?.optLong("id", 0L) ?: 0L
    }

    /** Baris baru sejak cursor (fallback poll ringan / catch-up). */
    suspend fun fetchAfter(settings: BridgeSettings, cursor: Long, room: String = ROOM): List<RealtimeRow> =
        withContext(Dispatchers.IO) {
            val base = settings.supabaseUrl.trim().trimEnd('/')
            val body = request(
                url = "$base/rest/v1/messages?room=eq.$room&id=gt.$cursor" +
                    "&order=id.asc&limit=200&select=id,room,sender,text,attachment",
                method = "GET",
                anonKey = settings.anonKey,
                payload = null
            )
            parseRows(JSONArray(body))
        }

    /** Riwayat terakhir untuk impor pertama grup realtime (cursor 0). */
    suspend fun fetchLatest(settings: BridgeSettings, limit: Int = 100, room: String = ROOM): List<RealtimeRow> =
        withContext(Dispatchers.IO) {
            val base = settings.supabaseUrl.trim().trimEnd('/')
            val body = request(
                url = "$base/rest/v1/messages?room=eq.$room" +
                    "&order=id.desc&limit=$limit&select=id,room,sender,text,attachment",
                method = "GET",
                anonKey = settings.anonKey,
                payload = null
            )
            parseRows(JSONArray(body)).sortedBy { it.id }
        }

    fun parseRow(obj: JSONObject): RealtimeRow? {
        val id = obj.optLong("id", 0L)
        if (id <= 0L) return null
        val rawText = obj.optString("text")
        val attachments = mutableListOf<MessageAttachment>()
        // Kolom attachment jsonb: {attachments:[{name,mime,size,url}]}
        // atau satu objek lampiran, atau array langsung.
        val attachmentValue = obj.opt("attachment")
        val items: List<JSONObject> = when (attachmentValue) {
            is JSONObject -> {
                val array = attachmentValue.optJSONArray("attachments")
                if (array != null) {
                    (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                } else {
                    listOf(attachmentValue)
                }
            }
            is JSONArray ->
                (0 until attachmentValue.length()).mapNotNull { attachmentValue.optJSONObject(it) }
            else -> emptyList()
        }
        items.forEach { item ->
            val uri = item.optString("url").ifBlank { item.optString("uri") }
            if (uri.isNotBlank()) {
                attachments.add(
                    MessageAttachment(
                        uri = uri,
                        name = item.optString("name").takeIf { it.isNotBlank() },
                        mime = item.optString("mime").takeIf { it.isNotBlank() },
                        size = item.optLong("size", 0L)
                    )
                )
            }
        }
        // Marker lama [lampiran-storage: ...] di text tetap terbaca
        // selama masa transisi (script anggota bisa mengirimnya).
        attachmentMarkerRegex.findAll(rawText).forEach { marker ->
            attachments.add(
                MessageAttachment(
                    uri = marker.groupValues[4],
                    name = marker.groupValues[1],
                    mime = marker.groupValues[2],
                    size = marker.groupValues[3].toLongOrNull() ?: 0L
                )
            )
        }
        return RealtimeRow(
            id = id,
            room = obj.optString("room").ifBlank { ROOM },
            sender = obj.optString("sender").ifBlank { "Realtime" },
            text = attachmentMarkerRegex.replace(rawText, "").trim(),
            attachments = attachments
        )
    }

    private fun parseRows(array: JSONArray): List<RealtimeRow> =
        (0 until array.length())
            .mapNotNull { array.optJSONObject(it)?.let { row -> parseRow(row) } }
            .sortedBy { it.id }

    private fun request(
        url: String,
        method: String,
        anonKey: String,
        payload: String?,
        prefer: String? = null
    ): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("apikey", anonKey)
            setRequestProperty("Authorization", "Bearer $anonKey")
            if (prefer != null) setRequestProperty("Prefer", prefer)
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (payload != null) {
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            check(code in 200..299) { "Supabase HTTP $code ${body.take(160)}" }
            return body
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * Satu koneksi WebSocket Supabase Realtime (protokol Phoenix vsn=1.0.0).
 * onRow dipanggil dari thread OkHttp untuk tiap INSERT public.messages
 * room semua. onDisconnected dipanggil sekali saat koneksi putus/gagal
 * supaya service bisa fallback poll + reconnect.
 */
class MuseRealtimeSocket(
    private val settings: BridgeSettings,
    private val onRow: (RealtimeRow) -> Unit,
    private val onDisconnected: (String) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(30, TimeUnit.SECONDS)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private val refCounter = AtomicLong(0L)
    private val closed = AtomicBoolean(false)
    private val disconnectNotified = AtomicBoolean(false)
    @Volatile
    private var webSocket: WebSocket? = null

    fun connect() {
        val base = settings.supabaseUrl.trim().trimEnd('/')
        val wsBase = base
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val apikey = URLEncoder.encode(settings.anonKey, "UTF-8")
        val request = Request.Builder()
            .url("$wsBase/realtime/v1/websocket?apikey=$apikey&vsn=1.0.0")
            .header("apikey", settings.anonKey)
            .header("Authorization", "Bearer ${settings.anonKey}")
            .build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                sendJoin(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                notifyDisconnected(t.message ?: t.javaClass.simpleName)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                notifyDisconnected("tertutup $code $reason".trim())
            }
        })
    }

    fun heartbeat(): Boolean {
        val socket = webSocket ?: return false
        val payload = JSONObject()
            .put("topic", "phoenix")
            .put("event", "heartbeat")
            .put("payload", JSONObject())
            .put("ref", nextRef())
        return socket.send(payload.toString())
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { webSocket?.close(1000, "berhenti") }
        webSocket = null
        client.dispatcher.executorService.shutdown()
    }

    private fun nextRef(): String = refCounter.incrementAndGet().toString()

    private fun sendJoin(socket: WebSocket) {
        val postgresChanges = JSONArray().put(
            JSONObject()
                .put("event", "INSERT")
                .put("schema", "public")
                .put("table", "messages")
        )
        val config = JSONObject()
            .put(
                "broadcast",
                JSONObject().put("ack", false).put("self", false)
            )
            .put("presence", JSONObject().put("key", ""))
            .put("postgres_changes", postgresChanges)
            .put("private", false)
        val payload = JSONObject()
            .put("topic", "realtime:public:messages")
            .put("event", "phx_join")
            .put(
                "payload",
                JSONObject()
                    .put("config", config)
                    .put("access_token", settings.anonKey)
            )
            .put("ref", nextRef())
        socket.send(payload.toString())
    }

    private fun handleMessage(text: String) {
        val message = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (message.optString("event")) {
            "postgres_changes" -> {
                val data = message.optJSONObject("payload")?.optJSONObject("data") ?: return
                if (data.optString("type") != "INSERT") return
                val record = data.optJSONObject("record") ?: return
                MuseRealtimeClient.parseRow(record)?.let(onRow)
            }
            "phx_reply" -> {
                val status = message.optJSONObject("payload")?.optString("status")
                if (status == "error") {
                    RelayLog.add("REALTIME", "join channel ditolak server")
                    notifyDisconnected("join ditolak")
                    close()
                }
            }
            "phx_error", "phx_close" -> {
                notifyDisconnected(message.optString("event"))
                close()
            }
        }
    }

    private fun notifyDisconnected(reason: String) {
        if (closed.get()) return
        if (disconnectNotified.compareAndSet(false, true)) {
            onDisconnected(reason)
        }
    }
}
