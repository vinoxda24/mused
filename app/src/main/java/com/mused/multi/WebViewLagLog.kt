package com.mused.multi

import android.content.Context
import java.io.File

/** Log durasi lag WebView saja: tanpa isi pesan, token, atau data akun. */
object WebViewLagLog {
    private const val MAX_LINES = 100
    private const val FILE_NAME = "webview-lag-log.txt"
    private val lines = ArrayDeque<String>()
    private var appContext: Context? = null

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        runCatching {
            val file = File(appContext!!.filesDir, FILE_NAME)
            if (file.exists()) file.readLines().takeLast(MAX_LINES).forEach { lines.addLast(it) }
        }
    }

    @Synchronized
    fun record(notificationMs: Long, mergeMs: Long, uiRefreshMs: Long) {
        val line = "notifikasi=${notificationMs.coerceAtLeast(0)}ms " +
            "merge=${mergeMs.coerceAtLeast(0)}ms ui=${uiRefreshMs.coerceAtLeast(0)}ms"
        lines.addLast(line)
        while (lines.size > MAX_LINES) lines.removeFirst()
        runCatching {
            appContext?.openFileOutput(FILE_NAME, Context.MODE_PRIVATE)?.use { out ->
                out.write(lines.joinToString("\n").toByteArray())
            }
        }
    }

    @Synchronized
    fun fullText(): String =
        if (lines.isEmpty()) "Log lag WebView\n(belum ada kejadian)"
        else "Log lag WebView\n" + lines.joinToString("\n")
}
