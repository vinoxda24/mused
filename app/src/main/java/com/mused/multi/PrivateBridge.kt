package com.mused.multi

import android.content.Context
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.LocalGroupMessage

/**
 * Chat pribadi dua arah lewat Muse Talk Bridge (v1.9.173).
 *
 * Anggota mengirim pesan pribadi ke Bos dengan format:
 *   [pribadi:bos] isi pesan
 * App menyembunyikan marker itu dari chat grup dan memasukkannya ke
 * ruang Chat pribadi pengirim (daftar + bubble). Balasan Bos ke
 * anggota yang tidak punya akun lokal dikirim balik dengan format
 *   [pribadi:NamaAnggota] isi pesan
 * Catatan jujur: ruangan Bridge tetap satu ruangan bersama, jadi
 * marker mentah masih terlihat di web room; yang pribadi adalah
 * tampilannya di app Muse Multi.
 */
object PrivateBridge {
    private val toBosRegex = Regex(
        """^\[(?:pribadi|dm)\s*:\s*@?bos\]\s*""",
        RegexOption.IGNORE_CASE
    )

    /** Isi pesan bila teks adalah pesan pribadi untuk Bos, selain itu null. */
    fun parseToBos(text: String): String? {
        val match = toBosRegex.find(text.trimStart()) ?: return null
        return text.trimStart().substring(match.range.last + 1).trim()
            .ifBlank { null }
    }

    fun encode(targetName: String, text: String): String =
        "[pribadi:$targetName] $text"

    fun normalize(name: String): String =
        name.lowercase().filter { it.isLetterOrDigit() }

    /**
     * Ruang chat pribadi untuk pengirim Bridge: cocokkan ke akun lokal
     * (label/detectedName) bila ada, selain itu ruang khusus Bridge.
     * Ruang dibuat + disimpan bila belum ada.
     */
    fun ensurePrivateGroup(context: Context, senderName: String): LocalGroup {
        val groupRepository = GroupRepository(context)
        val accounts = runCatching {
            AccountRepository(context).loadAccounts()
        }.getOrDefault(emptyList())
        val senderKey = normalize(senderName)
        val account = accounts.firstOrNull {
            normalize(it.label) == senderKey ||
                normalize(it.detectedName.orEmpty()) == senderKey
        }
        val privateId = if (account != null) {
            "private_${account.id}"
        } else {
            "private_bridge_$senderKey"
        }
        val groups = groupRepository.loadGroups()
        groups.firstOrNull { it.id == privateId }?.let { return it }
        val group = LocalGroup(
            id = privateId,
            name = account?.label ?: senderName,
            memberIds = listOfNotNull(account?.id),
            createdAtEpochMs = System.currentTimeMillis(),
            relayEnabled = account != null,
            relayRounds = 1,
            qaMode = true,
            transportMode = "webview",
            privateAccountId = account?.id ?: "bridge:$senderName"
        )
        groupRepository.saveGroups(groups + group)
        return group
    }

    /**
     * Ubah pesan Bridge bermarker pribadi jadi pesan lokal ruang
     * pribadi pengirim. Id deterministik per pesan ruangan supaya
     * impor dari beberapa grup Bridge tidak menggandakan. Null bila
     * bukan marker pribadi / pengirim adalah Bos sendiri.
     */
    fun toLocalMessage(
        context: Context,
        message: BridgeIncomingMessage,
        ownMemberName: String
    ): Pair<LocalGroup, LocalGroupMessage>? {
        if (normalize(message.from) == normalize(ownMemberName)) return null
        val body = parseToBos(message.text) ?: return null
        val group = ensurePrivateGroup(context, message.from)
        val local = LocalGroupMessage(
            id = "private_bridge_msg_${message.id}",
            groupId = group.id,
            senderLabel = message.from,
            text = body,
            epochMs = System.currentTimeMillis(),
            senderId = "bridge:${message.from}",
            attachmentUri = message.attachmentUri,
            attachmentName = message.attachmentName,
            attachmentMime = message.attachmentMime,
            attachmentSize = message.attachmentSize,
            attachments = message.attachments
        )
        return group to local
    }
}
