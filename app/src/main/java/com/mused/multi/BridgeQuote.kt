package com.mused.multi

/**
 * v1.9.166: balas kutip dua arah lewat Bridge.
 * Format marker baris pertama: [kutip: Nama|isi pesan dikutip]
 * lalu baris berikutnya isi balasan. App merender marker sebagai
 * kotak kutipan di atas bubble, bukan teks mentah. Anggota Bridge
 * memakai format yang sama untuk mengutip Bos/anggota lain.
 *
 * v1.9.168: parse manual tanpa Regex. Regex lama (DOTALL + matchEntire)
 * di-parse saat render tiap bubble; pesan kutip panjang bisa bikin
 * stack overflow / FC pas app dibuka ke grup. Parse sekarang dibatasi
 * panjangnya dan dibungkus runCatching: bentuk marker apa pun yang
 * tidak valid cukup dirender mentah, tidak pernah crash.
 */
object BridgeQuote {
    private const val PREFIX = "[kutip:"
    private const val MAX_LABEL = 80
    private const val MAX_QUOTED = 600

    fun encode(label: String, quotedText: String, replyText: String): String {
        val safeLabel = label.replace("|", "/").replace("\n", " ").trim().take(MAX_LABEL)
        val safeQuote = quotedText.replace("|", "/").replace("]", ")")
            .replace(Regex("\\s+"), " ").trim().take(200)
        return "[kutip: $safeLabel|$safeQuote]\n$replyText"
    }

    data class Parsed(val label: String, val quotedText: String, val text: String)

    /** Isi pesan tanpa marker kutip (untuk pratinjau/salin/kutip ulang). */
    fun displayText(text: String): String {
        val parsed = parse(text) ?: return text
        return parsed.text.takeIf { it.isNotBlank() } ?: parsed.quotedText
    }

    fun parse(text: String): Parsed? = runCatching {
        val trimmed = text.trim()
        if (trimmed.length < PREFIX.length + 3) return null
        if (!trimmed.regionMatches(0, PREFIX, 0, PREFIX.length, ignoreCase = true)) return null
        val pipe = trimmed.indexOf('|', PREFIX.length)
        if (pipe < 0 || pipe - PREFIX.length > MAX_LABEL + 2) return null
        val close = trimmed.indexOf(']', pipe + 1)
        if (close < 0 || close - pipe - 1 > MAX_QUOTED) return null
        val label = trimmed.substring(PREFIX.length, pipe).trim()
        if (label.isEmpty() || label.contains(']') || label.contains('\n')) return null
        val quoted = trimmed.substring(pipe + 1, close).trim()
        val rest = trimmed.substring(close + 1).trim()
        Parsed(label = label, quotedText = quoted, text = rest)
    }.getOrNull()
}
