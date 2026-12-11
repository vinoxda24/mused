package com.mused.multi

import android.content.Context
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.LocalGroupMessage
import com.mused.multi.ui.MuseAccount
import java.io.File

/**
 * Transkrip percakapan grup (log.txt per grup) — diekstrak dari MainActivity
 * (v1.9.82) supaya mesin rotasi di service bisa menulis transkrip yang sama
 * tanpa Activity.
 */
object GroupTranscript {

    fun buildTranscript(
        group: LocalGroup,
        messages: List<LocalGroupMessage>,
        accounts: List<MuseAccount>
    ): String {
        val msgs = messages.filter { it.groupId == group.id }
        val memberNames = accounts.filter { it.id in group.memberIds }
            .joinToString(", ") { it.label }
            .ifBlank { "-" }
        val timeFmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale("id", "ID"))
        val dateFmt = java.text.SimpleDateFormat(
            "dd MMM yyyy, HH:mm", java.util.Locale("id", "ID")
        )
        return buildString {
            appendLine("Log Percakapan Grup \"${group.name}\"")
            appendLine("Mused • diperbarui ${dateFmt.format(java.util.Date())}")
            appendLine("Anggota: $memberNames")
            appendLine("============================================================")
            appendLine()
            msgs.forEach { msg ->
                appendLine("[${timeFmt.format(java.util.Date(msg.epochMs))}] ${msg.senderLabel}:")
                if (msg.replyToLabel != null && msg.replyToText != null) {
                    appendLine("(membalas ${msg.replyToLabel}: ${msg.replyToText.take(200)})")
                }
                appendLine(msg.text)
                if (msg.attachmentName != null) {
                    appendLine("[lampiran: ${msg.attachmentName}]")
                }
                appendLine()
            }
            appendLine("============================================================")
            appendLine("Akhir log • ${msgs.size} pesan")
        }
    }

    fun saveTranscriptFile(
        context: Context,
        group: LocalGroup,
        messages: List<LocalGroupMessage>,
        accounts: List<MuseAccount>
    ) {
        runCatching {
            val dir = File(context.filesDir, "transcripts").apply { mkdirs() }
            File(dir, "${group.id}.txt").writeText(buildTranscript(group, messages, accounts))
        }
    }
}
