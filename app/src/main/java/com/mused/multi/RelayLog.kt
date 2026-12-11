package com.mused.multi

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Log diagnostik rotasi grup. Setiap tahap penting (buka sesi, cek composer,
 * isi, kirim, verifikasi, menunggu balasan, selesai/gagal) dicatat dengan
 * cap waktu, disimpan menetap di penyimpanan internal aplikasi, dan bisa
 * diunduh / dibagikan dari halaman grup supaya mudah dibaca saat ada masalah.
 */
object RelayLog {
    private const val MAX_LINES = 600
    private const val FILE_NAME = "relay-log.txt"

    private val lines = ArrayDeque<String>()
    private var appContext: Context? = null
    private val formatter = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        runCatching {
            val file = File(appContext!!.filesDir, FILE_NAME)
            if (file.exists()) {
                file.readLines().takeLast(MAX_LINES).forEach { lines.addLast(it) }
            }
        }
    }

    @Synchronized
    fun add(tag: String, message: String) {
        val line = "${formatter.format(Date())} [$tag] $message"
        lines.addLast(line)
        while (lines.size > MAX_LINES) lines.removeFirst()
        runCatching {
            appContext?.openFileOutput(FILE_NAME, Context.MODE_APPEND)?.use { out ->
                out.write((line + "\n").toByteArray())
            }
        }
    }

    @Synchronized
    fun fullText(): String =
        if (lines.isEmpty()) "" else lines.joinToString("\n")

    @Synchronized
    fun clear() {
        lines.clear()
        runCatching {
            appContext?.let { File(it.filesDir, FILE_NAME).delete() }
        }
    }
}
