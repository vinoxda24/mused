package com.mused.multi

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.mused.multi.ui.MuseColors

object MuseNotificationHelper {
    const val EXTRA_ACCOUNT_ID = "extra_account_id"
    const val EXTRA_GROUP_ID = "extra_group_id"
    const val EXTRA_MESSAGE_ID = "extra_message_id"
    private const val CHANNEL_MESSAGES = "muse_incoming_messages"
    private const val CHANNEL_APPROVALS = "muse_approvals"
    private const val CHANNEL_MENTIONS = "muse_mentions"
    private const val MAX_RELAY_HISTORY = 7

    private data class RelayTurn(val sender: String, val text: String, val timeMs: Long)

    /** Riwayat giliran per grup (di memori) untuk gaya percakapan notifikasi. */
    private val relayHistories = mutableMapOf<String, MutableList<RelayTurn>>()

    /** Cache avatar notifikasi per warna ring (maks. preset aksen + default). */
    private val avatarCache = mutableMapOf<Int, Bitmap>()

    /**
     * Avatar pengirim seperti di chat (v1.9.161): logo M Muse dengan ring
     * warna aksen/border akun, bukan lingkaran putih inisial bawaan sistem.
     * Pengirim tak dikenal memakai ring warna default tema.
     */
    private fun senderPerson(context: Context, sender: String): Person {
        val account = runCatching {
            AccountRepository(context).loadAccounts().firstOrNull {
                it.label.equals(sender, ignoreCase = true) ||
                    it.detectedName?.equals(sender, ignoreCase = true) == true
            }
        }.getOrNull()
        val ringArgb = account?.accentColor?.toArgb() ?: MuseColors.Teal.toArgb()
        return Person.Builder()
            .setName(sender)
            .setIcon(IconCompat.createWithBitmap(avatarBitmap(context, ringArgb)))
            .build()
    }

    private fun avatarBitmap(context: Context, ringArgb: Int): Bitmap =
        avatarCache.getOrPut(ringArgb) {
            val size = 192
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            // Logo M memenuhi lingkaran (padding 2dp dari 30dp seperti chat).
            val inset = size * 2f / 30f
            val clip = Path().apply {
                addCircle(size / 2f, size / 2f, size / 2f - inset, Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clip)
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_muse_logo)?.let { logo ->
                canvas.drawBitmap(
                    logo, null,
                    RectF(inset, inset, size - inset, size - inset),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
            }
            canvas.restore()
            // Ring border 2dp dari 30dp seperti avatar chat.
            val stroke = size * 2f / 30f
            canvas.drawCircle(
                size / 2f, size / 2f, size / 2f - stroke / 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = stroke
                    color = ringArgb
                }
            )
            bitmap
        }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val msgChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Pesan Masuk Muse",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi balasan atau pesan baru dari akun Muse AI"
        }

        val approvalChannel = NotificationChannel(
            CHANNEL_APPROVALS,
            "Persetujuan Muse",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi permintaan persetujuan (Approvals) yang menunggu tindakan"
        }

        val mentionChannel = NotificationChannel(
            CHANNEL_MENTIONS,
            "Mention Bos",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi saat anggota men-tag @bos atau @all"
        }
        manager.createNotificationChannel(msgChannel)
        manager.createNotificationChannel(approvalChannel)
        manager.createNotificationChannel(mentionChannel)
    }


    fun showBroadcast(
        context: Context,
        sender: String,
        text: String,
        broadcastId: String,
        groupName: String = ""
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        // v1.9.154: broadcast dari grup tertentu membuka ruangan grup itu.
        val groupId = if (groupName.isBlank()) null else runCatching {
            GroupRepository(context).loadGroups()
                .firstOrNull { it.name.equals(groupName, ignoreCase = true) }?.id
        }.getOrNull()
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            .apply {
                if (groupId != null) {
                    data = Uri.parse("musemulti://group/$groupId")
                    putExtra(EXTRA_GROUP_ID, groupId)
                }
            }
        val pending = PendingIntent.getActivity(
            context, ("bc_$broadcastId").hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Broadcast • $sender")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(("bc_$broadcastId").hashCode(), notification)
        }
    }

    fun showIncomingMessage(
        context: Context,
        accountId: String,
        accountLabel: String,
        preview: String
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)

        val contentText = preview.trim().ifEmpty { "Ada pesan baru di akun $accountLabel" }
        val pendingIntent = buildAccountPendingIntent(context, accountId, requestCodeOffset = 100)

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$accountLabel • Pesan Baru")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(("msg_$accountId").hashCode(), notification)
        }
    }

    /**
     * Notifikasi satu giliran rotasi (v1.9.0): muncul seperti notifikasi chat
     * (MessagingStyle) — satu notifikasi per grup, diperbarui tiap giliran,
     * terlihat di lock screen (VISIBILITY_PUBLIC, channel HIGH). Ketuk untuk
     * membuka grup; tombol Berhenti menghentikan rotasi/otomatis.
     */
    fun showRelayTurn(
        context: Context,
        groupId: String,
        groupName: String,
        senderLabel: String,
        replyText: String
    ) = showGroupMessages(
        context = context,
        groupId = groupId,
        groupName = groupName,
        messages = listOf(senderLabel to replyText),
        showStopAction = true
    )

    /** Notifikasi chat Bridge baru di grup (v1.9.94), tanpa tombol Berhenti. */
    fun showBridgeMessages(
        context: Context,
        groupId: String,
        groupName: String,
        messages: List<Pair<String, String>>
    ) = showGroupMessages(
        context = context,
        groupId = groupId,
        groupName = groupName,
        messages = messages,
        showStopAction = false
    )

    private fun showGroupMessages(
        context: Context,
        groupId: String,
        groupName: String,
        messages: List<Pair<String, String>>,
        showStopAction: Boolean
    ) {
        if (messages.isEmpty() || !canPostNotifications(context)) return
        ensureChannels(context)

        val history = relayHistories.getOrPut(groupId) { mutableListOf() }
        messages.forEach { (senderLabel, replyText) ->
            val text = replyText.trim().take(800).ifEmpty { "mengirim chat di grup $groupName" }
            history.add(RelayTurn(senderLabel, text, System.currentTimeMillis()))
        }
        while (history.size > MAX_RELAY_HISTORY) history.removeAt(0)

        // JANGAN pakai .apply { } di sini: NotificationCompat.Style punya
        // metode Java apply(NotificationBuilderWithBuilderAccessor) yang
        // menabrak scope function apply() Kotlin (build 1.9.0 gagal karena ini).
        val style = NotificationCompat.MessagingStyle(
            Person.Builder().setName("Kamu").build()
        )
        style.setConversationTitle("$groupName")
        style.setGroupConversation(true)
        history.forEach { turn ->
            style.addMessage(
                NotificationCompat.MessagingStyle.Message(
                    turn.text,
                    turn.timeMs,
                    senderPerson(context, turn.sender)
                )
            )
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            // Data unik per grup: PendingIntent tidak tertukar antar grup
            // (extras tidak ikut membedakan identitas PendingIntent).
            data = Uri.parse("musemulti://group/$groupId")
            putExtra(EXTRA_GROUP_ID, groupId)
        }
        val openPending = PendingIntent.getActivity(
            context, groupId.hashCode(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getBroadcast(
            context, ("stop_all_$groupId").hashCode(),
            Intent(AutoRelayService.ACTION_STOP_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lastSender = history.lastOrNull()?.sender
        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .apply {
                if (lastSender != null) {
                    val account = runCatching {
                        AccountRepository(context).loadAccounts().firstOrNull {
                            it.label.equals(lastSender, ignoreCase = true) ||
                                it.detectedName?.equals(lastSender, ignoreCase = true) == true
                        }
                    }.getOrNull()
                    setLargeIcon(
                        avatarBitmap(
                            context,
                            account?.accentColor?.toArgb() ?: MuseColors.Teal.toArgb()
                        )
                    )
                }
            }
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .apply {
                if (showStopAction) addAction(0, "Berhenti", stopPending)
            }
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(("relay_$groupId").hashCode(), notification)
        }
    }

    /** v1.9.166: @bos/@all (case-insensitive) di teks pesan. */
    fun mentionsBos(text: String): Boolean = runCatching {
        Regex("(?i)(?<![A-Za-z0-9_.-])@(bos|all)(?![A-Za-z0-9_.-])")
            .containsMatchIn(text.take(4000))
    }.getOrDefault(false)

    /** Notifikasi mention khusus; ketuk membuka grup + pesan mention. */
    fun showMention(
        context: Context,
        groupId: String,
        groupName: String,
        sender: String,
        text: String,
        localMessageId: String
    ) {
        runCatching {
            showMentionInternal(context, groupId, groupName, sender, text, localMessageId)
        }
    }

    private fun showMentionInternal(
        context: Context,
        groupId: String,
        groupName: String,
        sender: String,
        text: String,
        localMessageId: String
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            data = Uri.parse("musemulti://group/$groupId/mention/$localMessageId")
            putExtra(EXTRA_GROUP_ID, groupId)
            putExtra(EXTRA_MESSAGE_ID, localMessageId)
        }
        val pending = PendingIntent.getActivity(
            context, ("mention_$localMessageId").hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MENTIONS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$sender men-tag kamu • $groupName")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(("mention_$localMessageId").hashCode(), notification)
        }
    }

    /** Hapus notifikasi obrolan grup saat rotasi/otomatis berakhir. */
    fun cancelRelayNotification(context: Context, groupId: String) {
        relayHistories.remove(groupId)
        runCatching {
            NotificationManagerCompat.from(context).cancel(("relay_$groupId").hashCode())
        }
    }

    fun showApprovalAlert(
        context: Context,
        accountId: String,
        accountLabel: String,
        count: Int
    ) {
        if (count <= 0 || !canPostNotifications(context)) return
        ensureChannels(context)

        val contentText = "$count permintaan persetujuan menunggu di $accountLabel"
        val pendingIntent = buildAccountPendingIntent(context, accountId, requestCodeOffset = 200)

        val notification = NotificationCompat.Builder(context, CHANNEL_APPROVALS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$accountLabel • Approval Dibutuhkan")
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(("appr_$accountId").hashCode(), notification)
        }
    }

    private fun buildAccountPendingIntent(
        context: Context,
        accountId: String,
        requestCodeOffset: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ACCOUNT_ID, accountId)
        }
        return PendingIntent.getActivity(
            context,
            accountId.hashCode() + requestCodeOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}
