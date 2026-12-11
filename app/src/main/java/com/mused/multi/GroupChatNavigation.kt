package com.mused.multi

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Status navigasi chat grup yang dibagikan antara MainActivity (loop rotasi,
 * intent notifikasi) dan GroupsPage (grup yang sedang dibuka).
 *
 * v1.9.0: dipakai untuk (a) melewati notifikasi giliran saat pengguna sedang
 * melihat grup itu, dan (b) membuka grup dari ketukan notifikasi.
 */
object GroupChatNavigation {
    /** Grup yang sedang dibuka di layar chat (null = daftar grup / tab lain). */
    var openGroupId: String? = null

    /** True saat MainActivity sedang di foreground (onResume sudah, onPause belum). */
    var appInForeground: Boolean = false

    /** Grup yang harus dibuka saat GroupsPage tampil (dari ketukan notifikasi). */
    var pendingOpenGroupId by mutableStateOf<String?>(null)

    /**
     * v1.9.154: naik tiap ketukan notifikasi grup. Dipakai sebagai key
     * GroupsPage (dialog internal grup ikut tertutup) dan pemicu menutup
     * dialog di AccountSwitcherScreen, supaya ketukan notifikasi selalu
     * mendarat di ruangan grup walau app sedang terbuka.
     */
    var openRequestTick by mutableIntStateOf(0)

    /** v1.9.166: pesan mention (@bos/@all) tujuan ketukan notifikasi. */
    var pendingMentionMessageId by mutableStateOf<String?>(null)
}
