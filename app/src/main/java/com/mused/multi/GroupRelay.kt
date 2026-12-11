package com.mused.multi

import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Driver rotasi grup: mengoperasikan halaman chat muse.ai di dalam WebView
 * milik satu akun (mengisi composer, mengirim, lalu menunggu & mengambil
 * balasan) supaya akun-akun Muse bisa saling menanggapi di dalam grup.
 *
 * Selector pesan assistant memakai pola yang sama dengan observer kuota di
 * MuseWebViewManager yang sudah terbukti jalan di muse.ai.
 */
object GroupRelay {

    fun buildPrompt(
        groupName: String,
        memberLabel: String,
        memberNames: List<String>,
        entries: List<Pair<String, String>>
    ): String {
        val others = memberNames.filter { it != memberLabel }
        val transcript = entries.joinToString("\n\n") { (label, text) ->
            val shown = if (label == "Kamu") "Pengguna (pemilik grup)" else label
            "[$shown]: $text"
        }
        return buildString {
            append("Kamu adalah \"$memberLabel\", salah satu anggota diskusi grup \"$groupName\" ")
            append("bersama akun Muse lain")
            if (others.isNotEmpty()) {
                append(": ")
                append(others.joinToString(", "))
            }
            append(". Berikut pesan-pesan terbaru di grup:\n\n")
            append(transcript)
            append("\n\nSekarang giliranmu menanggapi. Tulis balasanmu sebagai satu pesan grup: ")
            append("tanggapi isi percakapan (setuju, bantah, atau tambahkan hal baru), ")
            append("singkat dan padat (maksimal sekitar 150 kata), tanpa sapaan pembuka yang berulang. ")
            append("Bila balasanmu menanggapi satu pesan tertentu, sebut nama pengirimnya di awal ")
            append("(misalnya \"Menanggapi ferrdo: ...\"), supaya topiknya tidak berantakan.")
        }
    }

    /**
     * Prompt Mode Tanya Jawab (v1.8.0): tiap anggota menjawab pertanyaan
     * pemilik grup secara langsung, dari sudut pandangnya sendiri — tanpa
     * menanggapi jawaban anggota lain. Dipakai saat qaMode aktif: satu
     * putaran, tiap anggota dapat pertanyaan yang sama.
     */
    fun buildQaPrompt(memberLabel: String, groupName: String, question: String): String {
        return buildString {
            append("Kamu adalah \"$memberLabel\", salah satu anggota grup \"$groupName\". ")
            append("Jawab pertanyaan berikut secara langsung dan lengkap, dari sudut pandangmu sendiri:\n\n")
            append(question)
            append("\n\nTulis jawabanmu sebagai satu pesan: langsung ke jawaban, jelas dan padat ")
            append("(maksimal sekitar 150 kata), tanpa sapaan pembuka yang berulang. ")
            append("Jangan menanggapi jawaban anggota lain — jawab pertanyaannya saja.")
        }
    }

    /** Menjalankan JS di WebView (thread utama) dan mengembalikan string hasilnya. */
    suspend fun evalJs(webView: WebView, script: String): String? =
        withContext(Dispatchers.Main) {
            // v1.9.45: batas 15 detik — tanpa ini, WebView yang membeku
            // (mis. ter-pause di latar) menggantung lari selamanya tanpa
            // log dan tanpa timeout. Null berarti "tidak ada jawaban".
            withTimeoutOrNull(15_000L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        webView.evaluateJavascript(script) { raw ->
                            if (cont.isActive) cont.resume(decodeJsString(raw))
                        }
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

    private fun decodeJsString(raw: String?): String? {
        if (raw == null || raw == "null") return null
        return runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull() ?: raw
    }

    /** "ready" bila kolom chat ditemukan, "login" bila terdeteksi halaman login, selain itu "no-composer". */
    suspend fun checkComposer(webView: WebView): String =
        evalJs(webView, CHECK_JS) ?: "no-composer"

    /** Kotak composer di viewport (CSS px) — untuk ketukan bangunkan yang tepat
     *  sasaran. Null bila composer tidak ada. */
    data class ComposerRect(val x: Float, val y: Float, val w: Float, val h: Float)

    suspend fun composerRect(webView: WebView): ComposerRect? {
        val raw = evalJs(webView, COMPOSER_RECT_JS) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            ComposerRect(
                obj.optDouble("x", -1.0).toFloat(),
                obj.optDouble("y", -1.0).toFloat(),
                obj.optDouble("w", 0.0).toFloat(),
                obj.optDouble("h", 0.0).toFloat()
            ).takeIf { it.x >= 0 && it.w > 0 && it.h > 0 }
        }.getOrNull()
    }

    /** Memfokuskan composer lewat JS (tanpa ketukan — keyboard tidak muncul).
     *  Hasil: "focused" / "no-composer". */
    suspend fun focusComposer(webView: WebView): String =
        evalJs(webView, FOCUS_JS) ?: "no-composer"

    /** Mengisi composer dengan teks prompt. Hasil: "filled-textarea" / "filled-editable" / "no-composer". */
    suspend fun fillComposer(webView: WebView, text: String): String =
        evalJs(webView, FILL_JS.replace("__RELAY_TEXT__", JSONObject.quote(text))) ?: "no-composer"

    /** Menekan tombol kirim di dekat composer, atau Enter sebagai cadangan. Hasil: "clicked" / "enter" / "no-send". */
    suspend fun clickSend(webView: WebView): String =
        evalJs(webView, SEND_JS) ?: "no-send"

    data class PollResult(
        val assistantCount: Int,
        val lastText: String,
        val generating: Boolean
    )

    suspend fun pollAssistant(webView: WebView): PollResult? {
        val raw = evalJs(webView, POLL_JS) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            PollResult(
                assistantCount = obj.optInt("count", 0),
                lastText = obj.optString("lastText", ""),
                generating = obj.optBoolean("generating", false)
            )
        }.getOrNull()
    }

    /** Teks seluruh halaman (innerText) — sinyal awam-selector untuk verifikasi kirim & tangkap balasan. */
    suspend fun pageText(webView: WebView): String =
        evalJs(webView, PAGE_TEXT_JS).orEmpty()

    /** Sensus struktur DOM (testid, aria-label, iframe, shadow root) — bahan diagnosis selector. */
    suspend fun domCensus(webView: WebView): String =
        evalJs(webView, CENSUS_JS) ?: "?"

    /** Potret lengkap keadaan halaman chat untuk diagnostik & verifikasi rotasi. */
    data class ProbeState(
        val url: String,
        val title: String,
        val composerFound: Boolean,
        val composerLen: Int,
        val composerSnippet: String,
        val userCount: Int,
        val assistantCount: Int,
        val generating: Boolean,
        val lastAssistantText: String
    )

    suspend fun probeState(webView: WebView): ProbeState? {
        val raw = evalJs(webView, PROBE_JS) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            ProbeState(
                url = obj.optString("url", ""),
                title = obj.optString("title", ""),
                composerFound = obj.optBoolean("composerFound", false),
                composerLen = obj.optInt("composerLen", 0),
                composerSnippet = obj.optString("composerSnippet", ""),
                userCount = obj.optInt("userCount", 0),
                assistantCount = obj.optInt("assistantCount", 0),
                generating = obj.optBoolean("generating", false),
                lastAssistantText = obj.optString("lastText", "")
            )
        }.getOrNull()
    }

    /** Menekan Enter di composer (cadangan bila tombol kirim tidak merespons). */
    suspend fun pressEnter(webView: WebView): String =
        evalJs(webView, ENTER_JS) ?: "no-composer"

    /** Menekan tombol lampirkan file di composer. Hasil: "clicked" / "no-attach". */
    suspend fun clickAttach(webView: WebView): String =
        evalJs(webView, ATTACH_JS) ?: "no-attach"

    /** Mengklik langsung input file tersembunyi di composer (paling andal:
     *  selalu memicu pemilih file WebView). Hasil: "clicked-input" / "no-input". */
    suspend fun clickAttachInput(webView: WebView): String =
        evalJs(webView, ATTACH_INPUT_JS) ?: "no-input"

    /** Mengklik butir menu lampiran (bila tombol lampiran membuka menu dulu).
     *  Hasil: "clicked-menu" / "no-menu". */
    suspend fun clickAttachMenu(webView: WebView): String =
        evalJs(webView, ATTACH_MENU_JS) ?: "no-menu"

    /** Menyuntikkan berkas langsung ke input file composer (tanpa pemilih file):
     *  File dibangun dari base64, dimasukkan via DataTransfer, lalu event
     *  'change' dipicu agar klien chat mengunggahnya seperti biasa.
     *  Hasil: "injected" / "no-input" / "error: ...". */
    suspend fun attachFileData(webView: WebView, base64: String, fileName: String, mimeType: String): String {
        val js = ATTACH_DATA_JS
            .replace("__B64__", base64)
            .replace("__NAME__", fileName.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " "))
            .replace("__MIME__", mimeType.replace("'", "\\'"))
        return evalJs(webView, js) ?: "error: no-result"
    }

    private val ATTACH_DATA_JS = """
        (function() {
        $FIND_COMPOSER_FN
          var comp = relayFindComposer();
          var inp = null;
          if (comp) {
            var node = comp;
            for (var d = 0; d < 6 && node; d++) {
              if (node.querySelector) {
                inp = node.querySelector('input[type="file"]:not([disabled])');
                if (inp) break;
              }
              node = node.parentElement;
            }
          }
          if (!inp) {
            var inputs = document.querySelectorAll('input[type="file"]:not([disabled])');
            if (inputs.length) inp = inputs[inputs.length - 1];
          }
          if (!inp) return 'no-input';
          try {
            var bin = atob('__B64__');
            var bytes = new Uint8Array(bin.length);
            for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
            var file = new File([bytes], '__NAME__', { type: '__MIME__' });
            var dt = new DataTransfer();
            dt.items.add(file);
            inp.files = dt.files;
            inp.dispatchEvent(new Event('change', { bubbles: true }));
            return 'injected';
          } catch (e) { return 'error: ' + (e && e.message ? e.message : e); }
        })()
    """.trimIndent()

    private val ATTACH_INPUT_JS = """
        (function() {
          var inputs = document.querySelectorAll('input[type="file"]');
          for (var i = 0; i < inputs.length; i++) {
            var inp = inputs[i];
            if (inp.disabled) continue;
            inp.click();
            return 'clicked-input';
          }
          return 'no-input';
        })()
    """.trimIndent()

    private val ATTACH_MENU_JS = """
        (function() {
          var cands = document.querySelectorAll(
            '[role="menuitem"], [role="option"], button, [role="button"]'
          );
          for (var i = 0; i < cands.length; i++) {
            var el = cands[i];
            var r = el.getBoundingClientRect();
            if (r.width === 0 || r.height === 0) continue;
            var t = ((el.getAttribute('aria-label') || '') + ' ' +
              (el.textContent || '')).toLowerCase();
            if (t.indexOf('lampirkan') !== -1) continue;
            if (/unggah|pilih file|pilih foto|dari galeri|dokumen|\bfile\b|\bfoto\b/.test(t)) {
              el.click();
              return 'clicked-menu';
            }
          }
          return 'no-menu';
        })()
    """.trimIndent()

    data class AttachmentLink(val href: String, val name: String)

    /** Tautan berkas di halaman (kandidat lampiran pada balasan akun). */
    suspend fun attachmentLinks(webView: WebView): List<AttachmentLink> {
        val raw = evalJs(webView, ATTACHMENT_LINKS_JS) ?: return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                AttachmentLink(obj.optString("href"), obj.optString("name"))
            }
        }.getOrDefault(emptyList())
    }

    private val ATTACHMENT_LINKS_JS = """
        (function() {
          var out = [];
          var links = document.querySelectorAll('a[href]');
          for (var i = 0; i < links.length; i++) {
            var a = links[i];
            var href = a.getAttribute('href') || '';
            if (!href) continue;
            var text = (a.textContent || '').trim();
            var dl = a.hasAttribute('download');
            var looksFile = dl
              || /\.(pdf|docx?|xlsx?|pptx?|zip|png|jpe?g|webp|gif|mp4|mp3|txt|md|csv|json)$/i.test(href)
              || href.indexOf('/files/') !== -1
              || href.indexOf('download') !== -1;
            if (!looksFile) continue;
            var name = a.getAttribute('download') || text || href.split('/').pop() || 'lampiran';
            out.push({ href: href, name: name });
          }
          return JSON.stringify(out);
        })()
    """.trimIndent()

    private val ATTACH_JS = """
        (function() {
          var el = document.querySelector(
            '[aria-label="Lampirkan file"], [aria-label*="Lampirkan" i], [title*="Lampirkan" i]'
          );
          if (!el) return 'no-attach';
          el.click();
          return 'clicked';
        })()
    """.trimIndent()

    private const val FIND_COMPOSER_FN = """
        function relayVis(el) {
          if (!el) return false;
          var r = el.getBoundingClientRect();
          var s = window.getComputedStyle(el);
          return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden';
        }
        function relayFindComposer() {
          var tas = Array.prototype.slice.call(document.querySelectorAll('textarea'));
          var tv = tas.filter(relayVis);
          if (tv.length) return tv[tv.length - 1];
          var ces = Array.prototype.slice.call(
            document.querySelectorAll('[contenteditable="true"], [contenteditable=""]')
          );
          var cv = ces.filter(relayVis);
          if (cv.length) return cv[cv.length - 1];
          return null;
        }
    """

    private val CHECK_JS = """
        (function() {
        $FIND_COMPOSER_FN
          if (relayFindComposer()) return 'ready';
          if (document.querySelector('input[type="password"]')) return 'login';
          var p = (location.pathname || '').toLowerCase();
          if (p.indexOf('login') !== -1 || p.indexOf('auth') !== -1) return 'login';
          return 'no-composer';
        })()
    """.trimIndent()

    private val COMPOSER_RECT_JS = """
        (function() {
        $FIND_COMPOSER_FN
          try {
            var c = relayFindComposer();
            if (!c) return '';
            var r = c.getBoundingClientRect();
            return JSON.stringify({x: r.x, y: r.y, w: r.width, h: r.height});
          } catch (e) { return ''; }
        })()
    """.trimIndent()

    private val FOCUS_JS = """
        (function() {
        $FIND_COMPOSER_FN
          try {
            var c = relayFindComposer();
            if (!c) return 'no-composer';
            c.focus();
            return 'focused';
          } catch (e) { return 'no-composer'; }
        })()
    """.trimIndent()

    private val FILL_JS = """
        (function() {
          var TEXT = __RELAY_TEXT__;
        $FIND_COMPOSER_FN
          var c = relayFindComposer();
          if (!c) return 'no-composer';
          // v1.9.13: JANGAN panggil c.focus() — fokus (apalagi dalam jendela
          // aktivasi gestur) memunculkan keyboard. Setter + event di bawah
          // tidak butuh fokus untuk mengisi composer.
          if (c.tagName === 'TEXTAREA') {
            var setter = Object.getOwnPropertyDescriptor(
              window.HTMLTextAreaElement.prototype, 'value'
            ).set;
            setter.call(c, TEXT);
            c.dispatchEvent(new Event('input', { bubbles: true }));
            c.dispatchEvent(new Event('change', { bubbles: true }));
            return 'filled-textarea';
          }
          var sel = window.getSelection();
          try {
            var range = document.createRange();
            range.selectNodeContents(c);
            sel.removeAllRanges();
            sel.addRange(range);
          } catch (e) {}
          var ok = false;
          try { ok = document.execCommand('insertText', false, TEXT); } catch (e) {}
          if (!ok) {
            c.textContent = TEXT;
          }
          c.dispatchEvent(new InputEvent('input', {
            bubbles: true, inputType: 'insertText', data: TEXT
          }));
          return 'filled-editable';
        })()
    """.trimIndent()

    private val SEND_JS = """
        (function() {
        $FIND_COMPOSER_FN
          function isSendButton(b) {
            var t = (
              (b.getAttribute('aria-label') || '') + ' ' +
              (b.getAttribute('data-testid') || '') + ' ' +
              (b.getAttribute('title') || '')
            ).toLowerCase();
            if (t.indexOf('stop') !== -1) return false;
            return t.indexOf('send') !== -1 || t.indexOf('kirim') !== -1;
          }
          function findSendNear(root) {
            if (!root) return null;
            var btns = Array.prototype.slice.call(
              root.querySelectorAll('button, [role="button"]')
            ).filter(relayVis);
            for (var i = 0; i < btns.length; i++) {
              if (isSendButton(btns[i]) && !btns[i].disabled) return btns[i];
            }
            return null;
          }
          var c = relayFindComposer();
          var send = null;
          var node = c;
          for (var depth = 0; depth < 7 && node && !send; depth++) {
            send = findSendNear(node);
            node = node.parentElement;
          }
          if (!send) {
            send = findSendNear(document.body);
          }
          if (send) { send.click(); return 'clicked'; }
          if (c) {
            try { c.focus(); } catch (e) {}
            ['keydown', 'keypress', 'keyup'].forEach(function(type) {
              c.dispatchEvent(new KeyboardEvent(type, {
                key: 'Enter', code: 'Enter', keyCode: 13, which: 13,
                bubbles: true, cancelable: true
              }));
            });
            return 'enter';
          }
          return 'no-send';
        })()
    """.trimIndent()

    private val POLL_JS = """
        (function() {
          function relayVis(el) {
            if (!el) return false;
            var r = el.getBoundingClientRect();
            var s = window.getComputedStyle(el);
            return r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden';
          }
          var SEL = '[aria-label*="Assistant message" i], [data-testid*="assistant-message" i]';
          var msgs = document.querySelectorAll(SEL);
          var last = msgs.length ? (msgs[msgs.length - 1].innerText || '') : '';
          var generating = false;
          var all = document.querySelectorAll('button, [role="button"]');
          for (var i = 0; i < all.length; i++) {
            var b = all[i];
            var t = (
              (b.getAttribute('aria-label') || '') + ' ' +
              (b.getAttribute('data-testid') || '')
            ).toLowerCase();
            if (t.indexOf('stop') !== -1 && relayVis(b)) { generating = true; break; }
          }
          return JSON.stringify({
            count: msgs.length,
            lastText: last.slice(0, 9000),
            generating: generating
          });
        })()
    """.trimIndent()

    private val ENTER_JS = """
        (function() {
        $FIND_COMPOSER_FN
          var c = relayFindComposer();
          if (!c) return 'no-composer';
          try { c.focus(); } catch (e) {}
          ['keydown', 'keypress', 'keyup'].forEach(function(type) {
            c.dispatchEvent(new KeyboardEvent(type, {
              key: 'Enter', code: 'Enter', keyCode: 13, which: 13,
              bubbles: true, cancelable: true
            }));
          });
          return 'enter';
        })()
    """.trimIndent()

    private val PROBE_JS = """
        (function() {
        $FIND_COMPOSER_FN
          var c = relayFindComposer();
          var ctext = '';
          if (c) {
            ctext = (c.tagName === 'TEXTAREA' ? (c.value || '') : (c.innerText || c.textContent || '')) || '';
          }
          var ASEL = '[aria-label*="Assistant message" i], [data-testid*="assistant-message" i]';
          var USEL = '[aria-label*="Your message" i], [aria-label*="User message" i], [data-testid*="user-message" i]';
          var amsgs = document.querySelectorAll(ASEL);
          var last = amsgs.length ? (amsgs[amsgs.length - 1].innerText || '') : '';
          var generating = false;
          var scope = c;
          for (var d = 0; d < 6 && scope; d++) { scope = scope.parentElement; }
          var root = scope || document.body;
          var btns = root.querySelectorAll('button, [role="button"]');
          for (var i = 0; i < btns.length; i++) {
            var t = (
              (btns[i].getAttribute('aria-label') || '') + ' ' +
              (btns[i].getAttribute('data-testid') || '')
            ).toLowerCase();
            if (t.indexOf('stop') !== -1 && relayVis(btns[i])) { generating = true; break; }
          }
          return JSON.stringify({
            url: location.href,
            title: document.title || '',
            composerFound: !!c,
            composerLen: ctext.length,
            composerSnippet: ctext.slice(0, 60),
            userCount: document.querySelectorAll(USEL).length,
            assistantCount: amsgs.length,
            generating: generating,
            lastText: last.slice(0, 9000)
          });
        })()
    """.trimIndent()

    private val PAGE_TEXT_JS = "(function(){try{return (document.body?document.body.innerText:'')||''}catch(e){return ''}})()"

    private val CENSUS_JS = """
        (function () {
          try {
            var tids = {}, labels = {}, shadow = 0;
            var all = document.querySelectorAll('*');
            for (var i = 0; i < all.length; i++) {
              var e = all[i];
              if (e.shadowRoot) shadow++;
              var t = e.getAttribute && e.getAttribute('data-testid');
              if (t) tids[t] = 1;
              var a = e.getAttribute && e.getAttribute('aria-label');
              if (a && a.length < 70) labels[a] = 1;
            }
            return JSON.stringify({
              testids: Object.keys(tids).slice(0, 50),
              labels: Object.keys(labels).slice(0, 50),
              iframes: document.querySelectorAll('iframe').length,
              shadow: shadow,
              textLen: (document.body ? document.body.innerText.length : 0)
            });
          } catch (e) { return JSON.stringify({ error: String(e) }); }
        })()
    """.trimIndent()
}
