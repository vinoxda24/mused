package com.mused.multi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object ProxyManager {
    private const val PREFS = "muse_multi_settings"
    private val executor = Executors.newSingleThreadExecutor()

    fun savedHost(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("proxy_host", "") ?: ""

    fun savedPort(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("proxy_port", "") ?: ""

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("proxy_enabled", false)

    fun applySaved(context: Context) {
        if (isEnabled(context)) apply(context, savedHost(context), savedPort(context))
    }

    private fun applyRule(host: String, port: String): Boolean {
        if (host.isBlank() || port.toIntOrNull() == null) return false
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return false
        val config = ProxyConfig.Builder()
            .addProxyRule("$host:$port")
            .addDirect()
            .build()
        ProxyController.getInstance().setProxyOverride(config, executor) {}
        return true
    }

    fun apply(context: Context, host: String, port: String): Boolean {
        if (!applyRule(host, port)) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("proxy_host", host)
            .putString("proxy_port", port)
            .putBoolean("proxy_enabled", true)
            .apply()
        return true
    }

    // v1.9.126: proxy per akun. ProxyController itu global, jadi proxy
    // akun diterapkan saat akun dibuka; akun tanpa proxy sendiri ikut
    // proxy global, kalau global mati override dibersihkan.
    fun accountHost(context: Context, accountId: String): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("proxy_host_$accountId", "") ?: ""

    fun accountPort(context: Context, accountId: String): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("proxy_port_$accountId", "") ?: ""

    fun saveForAccount(context: Context, accountId: String, host: String, port: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("proxy_host_$accountId", host.trim())
            .putString("proxy_port_$accountId", port.trim())
            .apply()
    }

    fun applyForAccount(context: Context, accountId: String) {
        val host = accountHost(context, accountId)
        val port = accountPort(context, accountId)
        if (host.isNotBlank() && port.isNotBlank()) {
            applyRule(host, port)
        } else if (isEnabled(context)) {
            applyRule(savedHost(context), savedPort(context))
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(executor) {}
        }
    }

    fun clear(context: Context) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            ProxyController.getInstance().clearProxyOverride(executor) {}
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("proxy_enabled", false)
            .apply()
    }

    fun isVpnActive(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }.getOrDefault(false)

    fun checkIp(onResult: (String) -> Unit) {
        executor.execute {
            val result = runCatching {
                val conn = URL("https://api.ipify.org").openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.inputStream.bufferedReader().readText().trim()
            }.getOrDefault("gagal cek IP")
            android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(result) }
        }
    }
}
