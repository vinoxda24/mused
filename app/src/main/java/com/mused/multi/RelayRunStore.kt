package com.mused.multi

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keadaan satu lari rotasi / Mode Otomatis yang sedang berjalan.
 * Disimpan ke SharedPreferences setiap giliran selesai (dan saat lari
 * dimulai) supaya lari bisa dilanjutkan bila proses mati — mis. aplikasi
 * digeser dari recents — dan service restart (START_STICKY).
 *
 * v1.9.82: mesin rotasi pindah dari MainActivity ke AutoRelayService.
 */
data class RelayRun(
    val groupId: String,
    val groupName: String,
    /** "relay" (rotasi manual) atau "auto" (Mode Otomatis). */
    val mode: String,
    val qaMode: Boolean,
    val triggerText: String,
    /** URI lampiran pemicu sebagai string (v1.9.178: bisa banyak);
     *  setelah proses mati izin baca URI ikut mati, jadi lari lanjutan
     *  jalan teks saja (dicatat di log). */
    val triggerAttachmentUris: List<String> = emptyList(),
    /** Jumlah putaran (mode relay; qaMode selalu 1). */
    val rounds: Int,
    /** Batas giliran (mode auto). */
    val maxTurns: Int,
    /** Jeda detik antar lari (mode auto). */
    val delaySec: Int,
    /** Posisi lanjut: putaran saat ini (1-based). */
    val currentRound: Int,
    /** Posisi lanjut: indeks anggota dalam putaran saat ini. */
    val memberIndex: Int,
    /** Transkrip lari berjalan ("Kamu"/label anggota -> teks). */
    val transcript: List<Pair<String, String>>,
    /** Jumlah entri transkrip yang sudah dilihat tiap akun (id akun -> jumlah). */
    val seenCount: Map<String, Int>,
    /** Giliran anggota yang sudah selesai (mode auto). */
    val turnsUsed: Int,
    /** Pesan sistem "Rotasi dimulai / Otomatis rotasi..." sudah dikirim. */
    val startMessageSent: Boolean,
    val startedAt: Long,
    /** Lari ini hasil lanjut dari penyimpanan (bukan mulai baru). */
    val resumed: Boolean = false
) {
    val isAuto: Boolean get() = mode == MODE_AUTO

    companion object {
        const val MODE_RELAY = "relay"
        const val MODE_AUTO = "auto"
    }
}

/** Penyimpanan satu lari aktif (SharedPreferences, JSON via org.json). */
object RelayRunStore {
    private const val PREFS_NAME = "muse_multi_relay_run"
    private const val KEY_RUN = "run_json"

    fun save(context: Context, run: RelayRun) {
        val obj = JSONObject()
            .put("groupId", run.groupId)
            .put("groupName", run.groupName)
            .put("mode", run.mode)
            .put("qaMode", run.qaMode)
            .put("triggerText", run.triggerText)
            .put("triggerAttachmentUris", JSONArray(run.triggerAttachmentUris))
            .put("rounds", run.rounds)
            .put("maxTurns", run.maxTurns)
            .put("delaySec", run.delaySec)
            .put("currentRound", run.currentRound)
            .put("memberIndex", run.memberIndex)
            .put("turnsUsed", run.turnsUsed)
            .put("startMessageSent", run.startMessageSent)
            .put("startedAt", run.startedAt)
        val transcript = JSONArray()
        run.transcript.forEach { (label, text) ->
            transcript.put(JSONObject().put("label", label).put("text", text))
        }
        obj.put("transcript", transcript)
        val seen = JSONObject()
        run.seenCount.forEach { (id, count) -> seen.put(id, count) }
        obj.put("seenCount", seen)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_RUN, obj.toString()).apply()
    }

    fun load(context: Context): RelayRun? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RUN, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val transcript = buildList {
                val arr = obj.optJSONArray("transcript") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val entry = arr.getJSONObject(i)
                    add(entry.optString("label", "Kamu") to entry.optString("text", ""))
                }
            }
            val seenCount = buildMap {
                val seen = obj.optJSONObject("seenCount") ?: JSONObject()
                val keys = seen.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, seen.optInt(key, 0))
                }
            }
            RelayRun(
                groupId = obj.getString("groupId"),
                groupName = obj.optString("groupName", "Grup"),
                mode = obj.optString("mode", RelayRun.MODE_RELAY),
                qaMode = obj.optBoolean("qaMode", false),
                triggerText = obj.optString("triggerText", ""),
                triggerAttachmentUris = run {
                    val arr = obj.optJSONArray("triggerAttachmentUris")
                    if (arr != null) {
                        buildList(arr.length()) {
                            for (i in 0 until arr.length()) {
                                arr.optString(i).takeIf { it.isNotEmpty() }?.let { add(it) }
                            }
                        }
                    } else {
                        listOfNotNull(
                            obj.optString("triggerAttachmentUri").takeIf { it.isNotEmpty() }
                        )
                    }
                },
                rounds = obj.optInt("rounds", 1),
                maxTurns = obj.optInt("maxTurns", 50),
                delaySec = obj.optInt("delaySec", 15),
                currentRound = obj.optInt("currentRound", 1),
                memberIndex = obj.optInt("memberIndex", 0),
                transcript = transcript,
                seenCount = seenCount,
                turnsUsed = obj.optInt("turnsUsed", 0),
                startMessageSent = obj.optBoolean("startMessageSent", false),
                startedAt = obj.optLong("startedAt", 0L)
            )
        }.getOrNull()
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_RUN).apply()
    }
}
