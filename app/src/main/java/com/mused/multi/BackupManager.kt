package com.mused.multi

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {
    private val PREF_FILES = listOf(
        "muse_multi_accounts",
        "muse_multi_groups",
        "muse_multi_settings",
        "muse_floating_bar_prefs",
        "muse_multi_team"
    )

    fun exportTo(context: Context, uri: Uri): Boolean = runCatching {
        val root = JSONObject()
        root.put("app", "mused")
        root.put("backupVersion", 1)
        val prefsJson = JSONObject()
        PREF_FILES.forEach { name ->
            val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val entries = JSONObject()
            prefs.all.forEach { (key, value) ->
                val entry = JSONObject()
                when (value) {
                    is String -> { entry.put("type", "string"); entry.put("value", value) }
                    is Boolean -> { entry.put("type", "boolean"); entry.put("value", value) }
                    is Int -> { entry.put("type", "int"); entry.put("value", value) }
                    is Long -> { entry.put("type", "long"); entry.put("value", value) }
                    is Float -> { entry.put("type", "float"); entry.put("value", value.toDouble()) }
                    is Set<*> -> {
                        entry.put("type", "stringSet")
                        entry.put("value", JSONArray(value.map { it.toString() }))
                    }
                    else -> return@forEach
                }
                entries.put(key, entry)
            }
            prefsJson.put(name, entries)
        }
        root.put("prefs", prefsJson)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(root.toString(2).toByteArray(Charsets.UTF_8))
        } ?: return false
        true
    }.getOrDefault(false)

    fun importFrom(context: Context, uri: Uri): Boolean = runCatching {
        val text = context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: return false
        val root = JSONObject(text)
        if (root.optString("app") != "mused") return false
        val prefsJson = root.getJSONObject("prefs")
        PREF_FILES.forEach { name ->
            if (!prefsJson.has(name)) return@forEach
            val entries = prefsJson.getJSONObject(name)
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            editor.clear()
            entries.keys().forEach { key ->
                val entry = entries.getJSONObject(key)
                when (entry.optString("type")) {
                    "string" -> editor.putString(key, entry.optString("value"))
                    "boolean" -> editor.putBoolean(key, entry.optBoolean("value"))
                    "int" -> editor.putInt(key, entry.optInt("value"))
                    "long" -> editor.putLong(key, entry.optLong("value"))
                    "float" -> editor.putFloat(key, entry.optDouble("value").toFloat())
                    "stringSet" -> {
                        val arr = entry.optJSONArray("value") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        editor.putStringSet(key, set)
                    }
                }
            }
            editor.apply()
        }
        true
    }.getOrDefault(false)
}
