package com.mused.multi

import android.content.Context
import com.mused.multi.ui.LocalGroup
import com.mused.multi.ui.LocalGroupMessage
import com.mused.multi.ui.MessageAttachment
import com.mused.multi.ui.effectiveAttachments
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class GroupRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadGroups(): List<LocalGroup> {
        val raw = prefs.getString(KEY_GROUPS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val membersArray = obj.optJSONArray("memberIds") ?: JSONArray()
                    val members = buildList(membersArray.length()) {
                        for (j in 0 until membersArray.length()) {
                            add(membersArray.getString(j))
                        }
                    }
                    add(
                        LocalGroup(
                            id = obj.getString("id"),
                            name = obj.optString("name", "Grup"),
                            memberIds = members,
                            createdAtEpochMs = obj.optLong("createdAtEpochMs", 0L),
                            relayEnabled = obj.optBoolean("relayEnabled", false),
                            relayRounds = obj.optInt("relayRounds", 1).coerceIn(1, 100),
                            qaMode = obj.optBoolean("qaMode", false),
                            autoMaxTurns = obj.optInt("autoMaxTurns", 50).coerceIn(1, 100),
                            autoDelaySec = obj.optInt("autoDelaySec", 15).coerceIn(0, 120),
                            pinned = obj.optBoolean("pinned", false),
                            transportMode = obj.optString("transportMode", "webview"),
                            privateAccountId = obj.optString("privateAccountId").takeIf { it.isNotEmpty() }
                        )
                    )
                }
            }.sortedWith(
                compareByDescending<LocalGroup> { it.pinned }.thenBy { it.createdAtEpochMs }
            )
        }.getOrDefault(emptyList())
    }

    fun saveGroups(groups: List<LocalGroup>) {
        val array = JSONArray()
        groups.forEach { group ->
            val members = JSONArray()
            group.memberIds.forEach { members.put(it) }
            array.put(
                JSONObject()
                    .put("id", group.id)
                    .put("name", group.name)
                    .put("memberIds", members)
                    .put("createdAtEpochMs", group.createdAtEpochMs)
                    .put("relayEnabled", group.relayEnabled)
                    .put("relayRounds", group.relayRounds)
                    .put("qaMode", group.qaMode)
                    .put("autoMaxTurns", group.autoMaxTurns)
                    .put("autoDelaySec", group.autoDelaySec)
                    .put("pinned", group.pinned)
                    .put("transportMode", group.transportMode)
                    .put("privateAccountId", group.privateAccountId)
            )
        }
        prefs.edit().putString(KEY_GROUPS, array.toString()).apply()
    }

    fun loadMessages(): List<LocalGroupMessage> {
        val raw = prefs.getString(KEY_MESSAGES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        LocalGroupMessage(
                            id = obj.getString("id"),
                            groupId = obj.getString("groupId"),
                            senderLabel = obj.optString("senderLabel", "Kamu"),
                            text = obj.optString("text", ""),
                            epochMs = obj.optLong("epochMs", 0L),
                            senderId = obj.optString(
                                "senderId",
                                if (obj.optString("senderLabel") == "Sistem") "system" else "user"
                            ),
                            attachmentUri = obj.optString("attachmentUri").takeIf { it.isNotEmpty() },
                            attachmentName = obj.optString("attachmentName").takeIf { it.isNotEmpty() },
                            attachmentMime = obj.optString("attachmentMime").takeIf { it.isNotEmpty() },
                            attachmentSize = obj.optLong("attachmentSize", 0L),
                            attachments = run {
                                val arr = obj.optJSONArray("attachments") ?: JSONArray()
                                buildList(arr.length()) {
                                    for (j in 0 until arr.length()) {
                                        val a = arr.optJSONObject(j) ?: continue
                                        val uri = a.optString("uri")
                                        if (uri.isNotEmpty()) add(
                                            MessageAttachment(
                                                uri = uri,
                                                name = a.optString("name").takeIf { it.isNotEmpty() },
                                                mime = a.optString("mime").takeIf { it.isNotEmpty() },
                                                size = a.optLong("size", 0L)
                                            )
                                        )
                                    }
                                }
                            },
                            replyToLabel = obj.optString("replyToLabel").takeIf { it.isNotEmpty() },
                            replyToText = obj.optString("replyToText").takeIf { it.isNotEmpty() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveMessages(messages: List<LocalGroupMessage>) {
        val array = JSONArray()
        messages.forEach { message ->
            val atts = message.effectiveAttachments()
            val attArray = JSONArray()
            atts.forEach { a ->
                attArray.put(
                    JSONObject()
                        .put("uri", a.uri)
                        .put("name", a.name)
                        .put("mime", a.mime)
                        .put("size", a.size)
                )
            }
            array.put(
                JSONObject()
                    .put("id", message.id)
                    .put("groupId", message.groupId)
                    .put("senderLabel", message.senderLabel)
                    .put("text", message.text)
                    .put("epochMs", message.epochMs)
                    .put("senderId", message.senderId)
                    .put("attachmentUri", atts.firstOrNull()?.uri)
                    .put("attachmentName", atts.firstOrNull()?.name)
                    .put("attachmentMime", atts.firstOrNull()?.mime)
                    .put("attachmentSize", atts.firstOrNull()?.size ?: 0L)
                    .put("attachments", attArray)
                    .put("replyToLabel", message.replyToLabel)
                    .put("replyToText", message.replyToText)
            )
        }
        prefs.edit().putString(KEY_MESSAGES, array.toString()).apply()
    }

    fun newGroupId(): String =
        "group_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    fun newMessageId(): String =
        "msg_${UUID.randomUUID().toString().replace("-", "").take(12)}"

    companion object {
        private const val PREFS_NAME = "muse_multi_groups"
        private const val KEY_GROUPS = "groups_json"
        private const val KEY_MESSAGES = "group_messages_json"
    }
}
