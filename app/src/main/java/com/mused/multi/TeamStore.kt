package com.mused.multi

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

// v1.9.126: fitur tim Musenatix lokal — ruangan divisi, polling,
// approval izin, stok konten, transfer/daftar skill. Data JSON di
// SharedPreferences muse_multi_team (ikut backup).
data class DivisionRoom(val id: String, val name: String, val groupName: String)
data class PollOption(val text: String, val votes: Int)
data class PinnedMessage(val id: String, val messageId: String, val label: String, val text: String)
data class TeamPoll(val id: String, val groupId: String, val question: String, val options: List<PollOption>)
data class ApprovalItem(val id: String, val groupId: String, val text: String, val status: String)
data class ContentItem(val id: String, val title: String, val status: String)
data class SkillItem(val id: String, val name: String, val content: String)
data class SkillCountItem(val name: String, val count: Int, val updatedAt: Long, val expertise: String = "", val basis: String = "")
data class BroadcastItem(val id: String, val groupName: String, val sender: String, val text: String, val epochMs: Long)
data class DivisionChatMessage(
    val id: String, val divisionId: String, val divisionName: String,
    val groupName: String, val sender: String, val text: String, val epochMs: Long
)

object TeamStore {
    const val PREFS = "muse_multi_team"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun loadArray(context: Context, key: String): JSONArray =
        runCatching { JSONArray(prefs(context).getString(key, "[]") ?: "[]") }
            .getOrDefault(JSONArray())

    private fun saveArray(context: Context, key: String, array: JSONArray) {
        prefs(context).edit().putString(key, array.toString()).apply()
    }

    private fun newId(prefix: String) =
        prefix + "_" + UUID.randomUUID().toString().replace("-", "").take(10)

    // ---- Sinkron Bridge v1.9.127 ----
    // Marker: [tim:<jenis>] <JSON item>. Jenis: divisi, divisi-chat,
    // polling, approval, stok, skill. Hapus = {"id":..., "deleted":true}.
    // v1.9.130: item membawa groupName asal; impor hanya tampil di grup
    // bernama sama. Item lama tanpa groupName tampil di semua grup.
    private fun marker(type: String, item: JSONObject): String =
        "[tim:$type] $item"

    fun isTeamMarker(text: String): Boolean = text.trimStart().startsWith("[tim:")

    /** Kirim marker ke Bridge; diam saja bila Bridge belum diatur/gagal. */
    fun sendMarker(context: Context, markerText: String?) {
        if (markerText.isNullOrBlank()) return
        val appContext = context.applicationContext
        val settings = BridgeSettingsStore.load(appContext)
        if (!settings.isConfigured) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                BridgeSyncLock.mutex.withLock {
                    MuseTalkBridgeClient.sync(
                        settings = settings,
                        cursor = Long.MAX_VALUE / 2,
                        outgoingText = markerText
                    )
                }
            }
        }
    }

    /** Impor marker tim dari Bridge; upsert per id, tanpa duplikat. */
    fun importMarker(context: Context, text: String): Boolean =
        runCatching { importMarkerInternal(context, text) }.getOrDefault(true)

    // v1.9.136: marker skill-count tertanam di tengah pesan (balasan
    // grup lokal/relay/Bridge) ikut diimpor; pesan tetap tampil.
    // v1.9.137: nama dinormalkan (Fer Do == Fer do, spasi ganda, tanda baca).
    private val nonAlnumRegex = Regex("[^a-z0-9]+")
    private val whitespaceRegex = Regex("\\s+")
    private val skillCountMarkerRegex =
        Regex("""\[tim:\s*skill-count\s*]""", RegexOption.IGNORE_CASE)

    fun normalizeSkillName(name: String): String =
        name.lowercase().replace(nonAlnumRegex, " ").trim().replace(whitespaceRegex, " ")

    fun importEmbeddedSkillCounts(context: Context, text: String) {
        runCatching {
            val markerRegex = skillCountMarkerRegex
            var from = 0
            while (true) {
                val found = markerRegex.find(text, from) ?: break
                val at = found.range.first
                val brace = text.indexOf('{', at)
                if (brace < 0) break
                var depth = 0; var inStr = false; var esc = false; var end = -1
                for (i in brace until text.length) {
                    val c = text[i]
                    if (inStr) {
                        if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false
                    } else when (c) {
                        '"' -> inStr = true
                        '{' -> depth++
                        '}' -> { depth--; if (depth == 0) { end = i; break } }
                    }
                }
                if (end < 0) break
                val rawJson = text.substring(brace, end + 1)
                    .replace('\u201c', '"').replace('\u201d', '"')
                    .replace('\u2018', '\'').replace('\u2019', '\'')
                val item = runCatching { JSONObject(rawJson) }.getOrNull()
                if (item != null) {
                    if (item.optString("basis").isBlank()) {
                        val prose = (text.substring(0, at) + " " + text.substring(end + 1)).lowercase()
                        val basis = when {
                            "stok konten" in prose -> "daftar stok konten/transfer"
                            "total terpasang" in prose || "terpasang terverifikasi" in prose -> "total skill terpasang terverifikasi"
                            "dokumen" in prose && "terpasang" in prose -> "dokumen skill terpasang"
                            "katalog" in prose && ("cek" in prose || "sistem" in prose || "entri" in prose) -> "katalog skill"
                            "on-hand" in prose || "terlihat di konteks" in prose -> "skill terlihat on-hand di konteks"
                            "katalog" in prose -> "katalog skill"
                            else -> ""
                        }
                        if (basis.isNotBlank()) item.put("basis", basis)
                    }
                    importMarkerInternal(context, "[tim:skill-count] " + item.toString())
                }
                from = end + 1
            }
        }
    }

    private fun importMarkerInternal(context: Context, text: String): Boolean {
        val trimmed = text.trim()
        val match = Regex("""^\[tim:(divisi-chat|divisi|polling-vote|polling|approval|stok|skill-count|skill|broadcast|pin)]\s*(\{.*})$""", RegexOption.DOT_MATCHES_ALL)
            .find(trimmed) ?: return false
        val key = when (match.groupValues[1]) {
            "divisi-chat" -> "divisionChats"
            "divisi" -> "divisions"
            "polling" -> "polls"
            "polling-vote" -> "pollVotes"
            "approval" -> "approvals"
            "stok" -> "contents"
            "broadcast" -> "broadcasts"
            "pin" -> "pins"
            "skill-count" -> "skillCounts"
            else -> "skills"
        }
        val item = runCatching { JSONObject(match.groupValues[2]) }.getOrNull() ?: return false
        // v1.9.133: skill-count {name,count,updatedAt}, upsert per nama.
        if (key == "skillCounts") {
            val nm = item.optString("name").trim().replace(Regex("\\s+"), " ")
            if (nm.isBlank()) return true
            item.put("name", nm)
            // count bisa string "3675"/"3.675" dari balasan grup.
            val rawCount = item.opt("count")
            val count = when (rawCount) {
                is Number -> rawCount.toInt()
                is String -> rawCount.filter { it.isDigit() }.toIntOrNull() ?: 0
                else -> item.optInt("count")
            }
            item.put("count", count.coerceAtLeast(0))
            item.put("id", "skillcount_" + normalizeSkillName(nm).replace(" ", "_"))
            if (!item.has("updatedAt")) item.put("updatedAt", System.currentTimeMillis())
        }
        val id = item.optString("id")
        if (id.isBlank()) return false
        // groupId lokal tiap HP beda; kosongkan, kunci per grup memakai
        // groupName (v1.9.130). Tanpa groupName = item lama, tampil semua.
        if (item.has("groupId")) item.put("groupId", "")
        val arr = loadArray(context, key)
        val isNew = (0 until arr.length()).none { arr.optJSONObject(it)?.optString("id") == id }
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != id) out.put(o)
        }
        if (!item.optBoolean("deleted", false)) out.put(item)
        saveArray(context, key, out)
        if (key == "broadcasts" && isNew && !item.optBoolean("deleted", false)) {
            MuseNotificationHelper.showBroadcast(
                context, item.optString("sender").ifBlank { "Broadcast" },
                item.optString("text"), id, item.optString("groupName")
            )
        }
        // v1.9.132: skill besar isi di Storage; unduh lalu simpan isinya.
        if (key == "skills" && !item.optBoolean("deleted", false) &&
            item.optString("content").isBlank() && item.optString("contentUrl").isNotBlank()
        ) {
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val conn = URL(item.optString("contentUrl")).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000; conn.readTimeout = 60000
                    val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val arr2 = loadArray(appContext, "skills")
                    for (i in 0 until arr2.length()) {
                        val o = arr2.getJSONObject(i)
                        if (o.optString("id") == id) o.put("content", text)
                    }
                    saveArray(appContext, "skills", arr2)
                }
            }
        }
        return true
    }

    // ---- Ruangan divisi ----
    fun divisions(context: Context, groupName: String): List<DivisionRoom> {
        val arr = loadArray(context, "divisions")
        val result = mutableListOf<DivisionRoom>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val gn = o.optString("groupName")
            if (gn.isNotBlank() && gn != groupName) continue
            result.add(DivisionRoom(o.optString("id"), o.optString("name"), gn))
        }
        return result
    }

    // ---- Chat ruangan divisi (v1.9.130) ----
    fun divisionChats(context: Context, divisionId: String): List<DivisionChatMessage> {
        val arr = loadArray(context, "divisionChats")
        val result = mutableListOf<DivisionChatMessage>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("divisionId") != divisionId) continue
            result.add(
                DivisionChatMessage(
                    o.optString("id"), divisionId, o.optString("divisionName"),
                    o.optString("groupName"), o.optString("sender"),
                    o.optString("text"), o.optLong("epochMs")
                )
            )
        }
        return result.sortedBy { it.epochMs }
    }

    fun addDivisionChat(context: Context, division: DivisionRoom, text: String): String? {
        if (text.isBlank()) return null
        val sender = BridgeSettingsStore.load(context).memberName.ifBlank { "Saya" }
        val arr = loadArray(context, "divisionChats")
        val item = JSONObject().put("id", newId("dchat"))
            .put("divisionId", division.id).put("divisionName", division.name)
            .put("groupName", division.groupName).put("sender", sender)
            .put("text", text.trim()).put("epochMs", System.currentTimeMillis())
        arr.put(item)
        saveArray(context, "divisionChats", arr)
        return marker("divisi-chat", item)
    }

    fun addDivision(context: Context, name: String, groupName: String): String? {
        if (name.isBlank()) return null
        val arr = loadArray(context, "divisions")
        val item = JSONObject().put("id", newId("div")).put("name", name.trim()).put("groupName", groupName)
        arr.put(item)
        saveArray(context, "divisions", arr)
        return marker("divisi", item)
    }

    fun deleteDivision(context: Context, id: String, groupName: String = ""): String? {
        val arr = loadArray(context, "divisions")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != id) out.put(o)
        }
        saveArray(context, "divisions", out)
        return marker("divisi", JSONObject().put("id", id).put("groupName", groupName).put("deleted", true))
    }

    // ---- Polling ----
    fun polls(context: Context, groupId: String, groupName: String): List<TeamPoll> {
        val arr = loadArray(context, "polls")
        val result = mutableListOf<TeamPoll>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val gn = o.optString("groupName")
            val local = o.optString("groupId").isNotBlank() && o.optString("groupId") == groupId
            if (!local && gn.isNotBlank() && gn != groupName) continue
            if (!local && gn.isBlank() && o.optString("groupId").isNotBlank()) continue
            val opts = o.optJSONArray("options") ?: JSONArray()
            // v1.9.132: hitungan = vote lama (snapshot) + event per pemilih.
            val eventCounts = IntArray(opts.length())
            val votesArr = loadArray(context, "pollVotes")
            for (v in 0 until votesArr.length()) {
                val vo = votesArr.optJSONObject(v) ?: continue
                if (vo.optString("pollId") == o.optString("id")) {
                    val idx = vo.optInt("optionIndex", -1)
                    if (idx in eventCounts.indices) eventCounts[idx]++
                }
            }
            result.add(
                TeamPoll(
                    o.optString("id"), groupId, o.optString("question"),
                    List(opts.length()) { j ->
                        val oo = opts.optJSONObject(j)
                        PollOption(oo?.optString("text") ?: "", ((oo?.optInt("votes") ?: 0) + eventCounts[j]).coerceAtLeast(0))
                    }
                )
            )
        }
        return result
    }

    fun addPoll(context: Context, groupId: String, groupName: String, question: String, options: List<String>): String? {
        val clean = options.map { it.trim() }.filter { it.isNotBlank() }
        if (question.isBlank() || clean.size < 2) return null
        val arr = loadArray(context, "polls")
        val opts = JSONArray()
        clean.forEach { opts.put(JSONObject().put("text", it).put("votes", 0)) }
        val item = JSONObject().put("id", newId("poll")).put("groupId", groupId).put("groupName", groupName)
            .put("question", question.trim()).put("options", opts)
        arr.put(item)
        saveArray(context, "polls", arr)
        return marker("polling", item)
    }

    // v1.9.132: vote = event unik per perangkat, upsert per id, jadi
    // vote bersamaan tidak saling menimpa snapshot polling.
    private fun voterId(context: Context): String {
        val p = prefs(context)
        var id = p.getString("voterId", "") ?: ""
        if (id.isBlank()) {
            id = UUID.randomUUID().toString().replace("-", "").take(12)
            p.edit().putString("voterId", id).apply()
        }
        return id
    }

    fun votePoll(context: Context, pollId: String, optionIndex: Int, groupName: String = ""): String? {
        val pollsArr = loadArray(context, "polls")
        var pollGroup = groupName
        var valid = false
        for (i in 0 until pollsArr.length()) {
            val o = pollsArr.getJSONObject(i)
            if (o.optString("id") == pollId) {
                val opts = o.optJSONArray("options")
                valid = opts != null && optionIndex in 0 until opts.length()
                if (pollGroup.isBlank()) pollGroup = o.optString("groupName")
            }
        }
        if (!valid) return null
        val voter = voterId(context)
        val eventId = "vote_${pollId}_$voter"
        val arr = loadArray(context, "pollVotes")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != eventId) out.put(o)
        }
        val item = JSONObject().put("id", eventId).put("pollId", pollId)
            .put("optionIndex", optionIndex).put("groupName", pollGroup)
            .put("voter", BridgeSettingsStore.load(context).memberName.ifBlank { voter })
            .put("epochMs", System.currentTimeMillis())
        out.put(item)
        saveArray(context, "pollVotes", out)
        return marker("polling-vote", item)
    }

    // ---- Pin pesan v1.9.166 ----
    fun pinned(context: Context, groupId: String, groupName: String): PinnedMessage? {
        val arr = loadArray(context, "pins")
        var found: PinnedMessage? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val gn = o.optString("groupName")
            val local = o.optString("groupId").isNotBlank() && o.optString("groupId") == groupId
            if (!local && gn.isNotBlank() && gn != groupName) continue
            if (!local && gn.isBlank() && o.optString("groupId").isNotBlank()) continue
            found = PinnedMessage(o.optString("id"), o.optString("messageId"),
                o.optString("label"), o.optString("text"))
        }
        return found
    }

    fun pinMessage(context: Context, groupId: String, groupName: String,
                   messageId: String, label: String, text: String): String {
        val item = JSONObject().put("id", "pin_" + groupName.lowercase().replace(Regex("[^a-z0-9]+"), "_"))
            .put("groupId", groupId).put("groupName", groupName)
            .put("messageId", messageId).put("label", label)
            .put("text", text.take(300))
        val arr = loadArray(context, "pins")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != item.optString("id")) out.put(o)
        }
        out.put(item); saveArray(context, "pins", out)
        return marker("pin", item)
    }

    fun unpinMessage(context: Context, groupName: String): String {
        val id = "pin_" + groupName.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val arr = loadArray(context, "pins")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != id) out.put(o)
        }
        saveArray(context, "pins", out)
        return marker("pin", JSONObject().put("id", id).put("groupName", groupName).put("deleted", true))
    }

    // ---- Approval izin ----
    fun approvals(context: Context, groupId: String, groupName: String): List<ApprovalItem> {
        val arr = loadArray(context, "approvals")
        val result = mutableListOf<ApprovalItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val gn = o.optString("groupName")
            val local = o.optString("groupId").isNotBlank() && o.optString("groupId") == groupId
            if (!local && gn.isNotBlank() && gn != groupName) continue
            if (!local && gn.isBlank() && o.optString("groupId").isNotBlank()) continue
            result.add(ApprovalItem(o.optString("id"), groupId, o.optString("text"), o.optString("status", "pending")))
        }
        return result
    }

    fun addApproval(context: Context, groupId: String, groupName: String, text: String): String? {
        if (text.isBlank()) return null
        val arr = loadArray(context, "approvals")
        val item = JSONObject().put("id", newId("appr")).put("groupId", groupId).put("groupName", groupName)
            .put("text", text.trim()).put("status", "pending")
        arr.put(item)
        saveArray(context, "approvals", arr)
        return marker("approval", item)
    }

    fun setApprovalStatus(context: Context, id: String, status: String, groupName: String = ""): String? {
        val arr = loadArray(context, "approvals")
        var changed: JSONObject? = null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == id) {
                o.put("status", status)
                if (o.optString("groupName").isBlank() && groupName.isNotBlank()) o.put("groupName", groupName)
                changed = o
            }
        }
        saveArray(context, "approvals", arr)
        return changed?.let { marker("approval", it) }
    }

    // ---- Stok konten ----
    fun contents(context: Context, groupName: String): List<ContentItem> {
        val arr = loadArray(context, "contents")
        val result = mutableListOf<ContentItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val gn = o.optString("groupName")
            if (gn.isNotBlank() && gn != groupName) continue
            result.add(ContentItem(o.optString("id"), o.optString("title"), o.optString("status", "Menunggu ACC")))
        }
        return result
    }

    fun addContent(context: Context, groupName: String, title: String): String? {
        if (title.isBlank()) return null
        val arr = loadArray(context, "contents")
        val item = JSONObject().put("id", newId("stok")).put("groupName", groupName)
            .put("title", title.trim()).put("status", "Menunggu ACC")
        arr.put(item)
        saveArray(context, "contents", arr)
        return marker("stok", item)
    }

    fun cycleContentStatus(context: Context, id: String, groupName: String = ""): String? {
        val order = listOf("Menunggu ACC", "Siap tayang", "Sudah tayang")
        val arr = loadArray(context, "contents")
        var changed: JSONObject? = null
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") == id) {
                val next = order[(order.indexOf(o.optString("status")) + 1).mod(order.size)]
                o.put("status", next)
                if (o.optString("groupName").isBlank() && groupName.isNotBlank()) o.put("groupName", groupName)
                changed = o
            }
        }
        saveArray(context, "contents", arr)
        return changed?.let { marker("stok", it) }
    }

    // ---- Transfer & daftar skill ----
    fun skills(context: Context, groupName: String): List<SkillItem> {
        val arr = loadArray(context, "skills")
        val result = mutableListOf<SkillItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val gn = o.optString("groupName")
            if (gn.isNotBlank() && gn != groupName) continue
            result.add(SkillItem(o.optString("id"), o.optString("name"), o.optString("content")))
        }
        return result
    }

    fun addSkill(context: Context, groupName: String, name: String, content: String): String? {
        if (name.isBlank() || content.isBlank()) return null
        val arr = loadArray(context, "skills")
        val item = JSONObject().put("id", newId("skill")).put("groupName", groupName)
            .put("name", name.trim()).put("content", content.trim())
        arr.put(item)
        saveArray(context, "skills", arr)
        // v1.9.132: skill >8000 karakter diunggah ke Supabase Storage,
        // marker hanya membawa URL. Gagal unggah = tetap lokal.
        if (content.length <= 8000) return marker("skill", item)
        sendLargeSkill(context, item)
        return null
    }

    fun deleteSkill(context: Context, id: String, groupName: String = ""): String? {
        val arr = loadArray(context, "skills")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != id) out.put(o)
        }
        saveArray(context, "skills", out)
        return marker("skill", JSONObject().put("id", id).put("groupName", groupName).put("deleted", true))
    }

    // ---- Jumlah skill per anggota (v1.9.133) ----
    fun skillCounts(context: Context): List<SkillCountItem> {
        // v1.9.136: pindai pesan grup tersimpan (mis. balasan SKY lama).
        runCatching {
            GroupRepository(context).loadMessages()
                .filter { it.text.contains("[tim:skill-count]") }
                .forEach { importEmbeddedSkillCounts(context, it.text) }
        }
        val arr = loadArray(context, "skillCounts")
        val result = mutableListOf<SkillCountItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val nm = o.optString("name").trim()
            if (nm.isBlank()) continue
            result.add(SkillCountItem(nm, o.optInt("count").coerceAtLeast(0), o.optLong("updatedAt"), o.optString("expertise"), o.optString("basis")))
        }
        return result.sortedWith(compareByDescending<SkillCountItem> { it.count }.thenBy { it.name.lowercase() })
    }

    fun reportSkillCount(context: Context, count: Int, expertise: String = ""): String? {
        if (count < 0) return null
        val name = BridgeSettingsStore.load(context).memberName.ifBlank { "MuseMulti" }
        val item = JSONObject().put("id", "skillcount_" + name.lowercase())
            .put("name", name).put("count", count).put("expertise", expertise.trim())
            .put("updatedAt", System.currentTimeMillis())
        val arr = loadArray(context, "skillCounts")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != item.optString("id")) out.put(o)
        }
        out.put(item)
        saveArray(context, "skillCounts", out)
        // Marker sesuai format: {name,count,updatedAt} tanpa id lokal.
        val payload = JSONObject().put("name", name).put("count", count).put("expertise", expertise.trim())
            .put("updatedAt", item.optLong("updatedAt"))
        return marker("skill-count", payload)
    }

    // ---- Broadcast pengumuman (v1.9.132) ----
    fun broadcasts(context: Context, groupName: String): List<BroadcastItem> {
        val arr = loadArray(context, "broadcasts")
        val result = mutableListOf<BroadcastItem>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val gn = o.optString("groupName")
            if (gn.isNotBlank() && gn != groupName) continue
            result.add(BroadcastItem(o.optString("id"), gn, o.optString("sender"),
                o.optString("text"), o.optLong("epochMs")))
        }
        return result.sortedByDescending { it.epochMs }
    }

    fun addBroadcast(context: Context, groupName: String, text: String): String? {
        if (text.isBlank()) return null
        val sender = BridgeSettingsStore.load(context).memberName.ifBlank { "Saya" }
        val arr = loadArray(context, "broadcasts")
        val item = JSONObject().put("id", newId("bc")).put("groupName", groupName)
            .put("sender", sender).put("text", text.trim())
            .put("epochMs", System.currentTimeMillis())
        arr.put(item)
        saveArray(context, "broadcasts", arr)
        return marker("broadcast", item)
    }

    fun deleteBroadcast(context: Context, id: String, groupName: String = ""): String? {
        val arr = loadArray(context, "broadcasts")
        val out = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("id") != id) out.put(o)
        }
        saveArray(context, "broadcasts", out)
        return marker("broadcast", JSONObject().put("id", id).put("groupName", groupName).put("deleted", true))
    }

    // v1.9.132: unggah isi skill besar ke bucket bridge-files.
    private fun uploadSkillContent(settings: BridgeSettings, skillId: String, content: String): String {
        val base = settings.supabaseUrl.trim().trimEnd('/')
        val bytes = content.toByteArray(Charsets.UTF_8)
        check(bytes.size <= 20 * 1024 * 1024) { "Skill maksimal 20 MB" }
        val path = "skill-$skillId-${UUID.randomUUID()}.txt"
        val conn = (URL("$base/storage/v1/object/bridge-files/$path")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000; readTimeout = 60000; doOutput = true
            setRequestProperty("apikey", settings.anonKey)
            setRequestProperty("Authorization", "Bearer ${settings.anonKey}")
            setRequestProperty("Content-Type", "text/plain; charset=utf-8")
            setRequestProperty("x-upsert", "false")
        }
        try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            check(code in 200..299) { "Upload skill gagal HTTP $code" }
        } finally { conn.disconnect() }
        return "$base/storage/v1/object/public/bridge-files/$path"
    }

    private fun largeSkillMarker(settings: BridgeSettings, item: JSONObject): String {
        val url = uploadSkillContent(settings, item.optString("id"), item.optString("content"))
        val copy = JSONObject(item.toString())
        copy.put("content", "").put("contentUrl", url)
            .put("contentSize", item.optString("content").length)
        return marker("skill", copy)
    }

    private fun sendLargeSkill(context: Context, item: JSONObject) {
        val appContext = context.applicationContext
        val settings = BridgeSettingsStore.load(appContext)
        if (!settings.isConfigured) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val m = largeSkillMarker(settings, item)
                BridgeSyncLock.mutex.withLock {
                    MuseTalkBridgeClient.sync(settings, Long.MAX_VALUE / 2, m)
                }
            }
        }
    }

    // v1.9.131: kirim ulang semua item tim lokal lama ke Bridge.
    // groupName kosong diisi grup saat ini (dan disimpan). Skill >8000
    // karakter diunggah ke Storage (v1.9.132).
    fun resendAll(context: Context, groupName: String, onResult: (String) -> Unit) {
        val appContext = context.applicationContext
        val settings = BridgeSettingsStore.load(appContext)
        if (!settings.isConfigured) {
            onResult("Gagal: Bridge belum diatur di Pengaturan")
            return
        }
        val kinds = listOf(
            "divisions" to "divisi", "divisionChats" to "divisi-chat",
            "polls" to "polling", "pollVotes" to "polling-vote", "approvals" to "approval",
            "contents" to "stok", "skills" to "skill", "broadcasts" to "broadcast",
            "skillCounts" to "skill-count"
        )
        val markers = mutableListOf<String>()
        val largeSkills = mutableListOf<JSONObject>()
        var skipped = 0
        for ((key, type) in kinds) {
            val arr = loadArray(appContext, key)
            var dirty = false
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("id").isBlank()) continue
                if (o.optString("groupName").isBlank() && groupName.isNotBlank()) {
                    o.put("groupName", groupName); dirty = true
                }
                if (type == "skill" && o.optString("content").length > 8000) {
                    largeSkills.add(JSONObject(o.toString())); continue
                }
                markers.add(marker(type, o))
            }
            if (dirty) saveArray(appContext, key, arr)
        }
        if (markers.isEmpty() && largeSkills.isEmpty()) {
            onResult("Tidak ada item tim lokal")
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            var sent = 0; var failed = skipped
            for (skill in largeSkills) {
                val ok = runCatching {
                    val m = largeSkillMarker(settings, skill)
                    BridgeSyncLock.mutex.withLock {
                        MuseTalkBridgeClient.sync(settings, Long.MAX_VALUE / 2, m)
                    }
                }.isSuccess
                if (ok) sent++ else failed++
            }
            for (m in markers) {
                val ok = runCatching {
                    BridgeSyncLock.mutex.withLock {
                        MuseTalkBridgeClient.sync(settings, Long.MAX_VALUE / 2, m)
                    }
                }.isSuccess
                if (ok) sent++ else failed++
            }
            val msg = "Kirim ulang selesai: $sent terkirim, $failed gagal dari ${markers.size + largeSkills.size + skipped} item"
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(msg) }
        }
    }
}

// v1.9.126: update langsung dari aplikasi — cek rilis GitHub terbaru.
object UpdateChecker {
    private val executor = Executors.newSingleThreadExecutor()

    data class Result(val tag: String, val url: String, val isNewer: Boolean, val apkUrl: String = "", val apkName: String = "")

    fun check(currentVersion: String, onResult: (Result?) -> Unit) {
        executor.execute {
            val result = runCatching {
                val conn = URL("https://api.github.com/repos/vinoxda24/mused/releases/latest")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val body = conn.inputStream.bufferedReader().readText()
                val obj = JSONObject(body)
                val tag = obj.optString("tag_name")
                val url = obj.optString("html_url")
                var apkUrl = ""; var apkName = ""
                val assets = obj.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url")
                            apkName = a.optString("name")
                            break
                        }
                    }
                }
                Result(tag, url, compare(tag.removePrefix("v"), currentVersion) > 0, apkUrl, apkName)
            }.getOrNull()
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(result) }
        }
    }


    // v1.9.131: unduh APK langsung di app lalu buka installer Android.
    fun downloadAndInstall(
        context: Context, apkUrl: String, apkName: String,
        onProgress: (String) -> Unit, onDone: (String?) -> Unit
    ) {
        val appContext = context.applicationContext
        if (Build.VERSION.SDK_INT >= 26 &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + appContext.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            onDone("Izinkan install dari Mused dulu, lalu tekan Unduh lagi")
            return
        }
        executor.execute {
            val error = runCatching {
                val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                val safeName = apkName.ifBlank { "mused-update.apk" }
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                val outFile = File(dir, safeName)
                val conn = URL(apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000; conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("Accept", "application/octet-stream")
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    outFile.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024); var done = 0L; var lastPct = -1
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else -1
                            if (pct != lastPct) {
                                lastPct = pct
                                val text = if (pct >= 0) "Mengunduh update... $pct%"
                                    else "Mengunduh update... ${done / 1024} KB"
                                android.os.Handler(android.os.Looper.getMainLooper())
                                    .post { onProgress(text) }
                            }
                        }
                    }
                }
                require(outFile.length() > 0) { "file kosong" }
                val uri = FileProvider.getUriForFile(
                    appContext, BuildConfig.APPLICATION_ID + ".fileprovider", outFile)
                val intent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(intent)
            }.exceptionOrNull()?.message
            android.os.Handler(android.os.Looper.getMainLooper())
                .post { onDone(error?.let { "Gagal unduh update: $it" }) }
        }
    }

    private fun compare(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }
}
