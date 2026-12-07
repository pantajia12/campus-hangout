package com.campushangout.android.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.campushangout.android.MainActivity
import com.campushangout.android.R

/**
 * Builds notifications from the server's data-only pushes (docs/api/social.md section 9), in the phone's
 * language. Tapping one opens the chat or the Friends tab through [DeepLinks].
 */
object PushNotifications {
    private const val CHANNEL_MESSAGES = "messages"
    private const val CHANNEL_FRIENDS = "friends"

    const val TYPE_MESSAGE = "MESSAGE"
    const val TYPE_KNOCK_RECEIVED = "KNOCK_RECEIVED"
    const val TYPE_KNOCK_ACCEPTED = "KNOCK_ACCEPTED"

    /** Called once at app start; creating an existing channel again changes nothing. */
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_MESSAGES, context.getString(R.string.push_channel_messages), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_FRIENDS, context.getString(R.string.push_channel_friends), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    // The permission is checked first (canNotify); lint cannot see through the helper.
    @SuppressLint("MissingPermission")
    fun show(context: Context, data: Map<String, String>) {
        if (!canNotify(context)) return
        val notification = when (data["type"]) {
            TYPE_MESSAGE -> {
                val roomId = data["roomId"]?.toLongOrNull() ?: return
                val text = data["text"].orEmpty()
                val sender = data["sender"]
                Built(
                    id = roomId.hashCode(),
                    channel = CHANNEL_MESSAGES,
                    title = data["title"].orEmpty(),
                    text = if (sender.isNullOrBlank()) text else context.getString(R.string.push_message_line, sender, text),
                    link = DeepLink.OpenChat(roomId),
                )
            }
            TYPE_KNOCK_RECEIVED -> Built(
                id = KNOCK_ID_BASE + (data["knockId"]?.toLongOrNull() ?: 0L).hashCode(),
                channel = CHANNEL_FRIENDS,
                title = context.getString(R.string.push_knock_received, data["name"].orEmpty()),
                text = data["text"].orEmpty(),
                link = DeepLink.OpenKnocks,
            )
            TYPE_KNOCK_ACCEPTED -> {
                val roomId = data["roomId"]?.toLongOrNull() ?: return
                Built(
                    id = roomId.hashCode(),
                    channel = CHANNEL_FRIENDS,
                    title = context.getString(R.string.push_knock_accepted, data["name"].orEmpty()),
                    text = context.getString(R.string.push_knock_accepted_body),
                    link = DeepLink.OpenChat(roomId),
                )
            }
            else -> return
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            DeepLinks.writeTo(this, notification.link)
        }
        val pending = PendingIntent.getActivity(
            context,
            notification.id,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val built = NotificationCompat.Builder(context, notification.channel)
            .setSmallIcon(R.drawable.ic_ch_chat_filled)
            .setContentTitle(notification.title)
            .setContentText(notification.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(if (notification.channel == CHANNEL_MESSAGES) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notification.id, built)
        } catch (_: SecurityException) {
            // The permission was taken away between the check and here: nothing to show.
        }
    }

    /** Removes a chat's notification once that chat is opened. */
    fun clearChat(context: Context, roomId: Long) {
        NotificationManagerCompat.from(context).cancel(roomId.hashCode())
    }

    private data class Built(val id: Int, val channel: String, val title: String, val text: String, val link: DeepLink)

    private const val KNOCK_ID_BASE = 1_000_000_000
}
