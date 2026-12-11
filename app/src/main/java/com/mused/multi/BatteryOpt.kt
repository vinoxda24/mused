package com.mused.multi

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Pengecualian optimasi baterai (v1.9.82): supaya service rotasi bisa
 * restart (START_STICKY) setelah aplikasi digeser dari recents. Tanpa
 * pengecualian ini, optimasi baterai agresif (khususnya TECNO/Infinix)
 * bisa menunda atau memblokir restart service.
 *
 * Izin REQUEST_IGNORE_BATTERY_OPTIMIZATIONS di manifest; aplikasi ini
 * dibagikan sebagai APK langsung, bukan lewat Play Store.
 */
object BatteryOpt {

    fun isExempt(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** Membuka layar sistem "Abaikan optimasi baterai" untuk aplikasi ini. */
    fun requestExemption(activity: Activity) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:" + activity.packageName)
        }
        runCatching { activity.startActivity(intent) }
    }
}
