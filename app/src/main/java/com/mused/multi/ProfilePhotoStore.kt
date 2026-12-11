package com.mused.multi

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Foto profil per nama anggota Bridge (v1.9.173). Anggota mengganti
 * foto profilnya sendiri lewat format Bridge:
 *   [foto-profil: https://.../foto.jpg]
 * Bos juga bisa mengubah foto anggota dari app (ketuk avatar di
 * popup profil). Tersimpan lokal di HP Bos.
 *
 * v1.9.177: [revision] adalah state Compose — setiap foto berubah,
 * semua AccountAvatar (bubble grup/pribadi, daftar Chat pribadi,
 * kartu akun, popup profil) recompose dan membaca foto terbaru
 * tanpa restart app. Sebelumnya foto dibaca dari SharedPreferences
 * biasa saat komposisi, jadi marker yang diterapkan service latar
 * tidak pernah tampil di layar yang sedang terbuka.
 */
object ProfilePhotoStore {
    private const val PREFS = "muse_multi_profile_photos"
    private const val KEY = "photos_json"
    private const val KEY_APPLIED = "applied_marker_ids_json"

    var revision by mutableIntStateOf(0)
        private set

    private val markerRegex = Regex(
        """^\[(?:foto-profil|profil-foto)\s*:\s*(https?://[^\]\s]+)\]""",
        RegexOption.IGNORE_CASE
    )

    fun parseMarkerUrl(text: String): String? =
        markerRegex.find(text.trimStart())?.groupValues?.getOrNull(1)

    fun get(context: Context, name: String): String? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return null
        return runCatching {
            JSONObject(raw).optString(PrivateBridge.normalize(name))
                .takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun set(context: Context, name: String, uriString: String) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val obj = runCatching {
            JSONObject(prefs.getString(KEY, null) ?: "{}")
        }.getOrDefault(JSONObject())
        obj.put(PrivateBridge.normalize(name), uriString)
        prefs.edit().putString(KEY, obj.toString()).apply()
        revision++
    }

    private fun appliedMarkerId(context: Context, name: String): Long {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_APPLIED, null) ?: return 0L
        return runCatching {
            JSONObject(raw).optLong(PrivateBridge.normalize(name), 0L)
        }.getOrDefault(0L)
    }

    private fun saveAppliedMarkerId(context: Context, name: String, markerId: Long) {
        if (markerId <= 0L) return
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val obj = runCatching {
            JSONObject(prefs.getString(KEY_APPLIED, null) ?: "{}")
        }.getOrDefault(JSONObject())
        obj.put(PrivateBridge.normalize(name), markerId)
        prefs.edit().putString(KEY_APPLIED, obj.toString()).apply()
    }

    /**
     * Terapkan marker foto profil dari pesan Bridge: unduh gambar,
     * simpan lokal, pasang ke nama pengirim + akun lokal bila cocok.
     * Panggil dari thread IO. True bila foto berubah.
     *
     * v1.9.177: unduhan memakai HttpURLConnection + User-Agent +
     * timeout + validasi gambar (sebelumnya URL.openStream() tanpa
     * header/timeout dan kegagalan ditelan diam-diam — marker
     * Pikachu dari raw.githubusercontent tidak pernah tampil).
     * Marker yang sudah pernah diterapkan (id sama/lebih lama)
     * dilewati supaya pemindaian ulang tidak menimpa foto manual Bos.
     */
    fun applyMarker(
        context: Context,
        senderName: String,
        text: String,
        markerId: Long = 0L
    ): Boolean {
        val url = parseMarkerUrl(text) ?: return false
        if (markerId > 0L && markerId <= appliedMarkerId(context, senderName)) {
            return false
        }
        val result = runCatching {
            val dir = File(context.filesDir, "avatars").apply { mkdirs() }
            val out = File(
                dir,
                "bridge_${PrivateBridge.normalize(senderName)}_${System.currentTimeMillis()}.img"
            )
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android) MuseMulti"
                )
                setRequestProperty("Accept", "image/*")
            }
            try {
                val code = connection.responseCode
                check(code in 200..299) { "HTTP $code" }
                connection.inputStream.use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
            } finally {
                connection.disconnect()
            }
            check(out.length() > 0L) { "gambar kosong" }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(out.absolutePath, bounds)
            check(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "bukan gambar valid"
            }
            val uriString = Uri.fromFile(out).toString()
            set(context, senderName, uriString)
            saveAppliedMarkerId(context, senderName, markerId)
            val accountRepository = AccountRepository(context)
            val accounts = accountRepository.loadAccounts()
            val key = PrivateBridge.normalize(senderName)
            val matched = accounts.firstOrNull {
                PrivateBridge.normalize(it.label) == key ||
                    PrivateBridge.normalize(it.detectedName.orEmpty()) == key
            }
            if (matched != null) {
                accountRepository.saveAccounts(
                    accounts.map {
                        if (it.id == matched.id) it.copy(avatarUri = uriString) else it
                    }
                )
            }
            RelayLog.add("FOTO", "foto profil $senderName diganti dari marker Bridge")
        }
        result.onFailure { error ->
            RelayLog.add(
                "FOTO",
                "gagal unduh foto profil $senderName: " +
                    (error.message ?: error.javaClass.simpleName)
            )
        }
        return result.isSuccess
    }
}
