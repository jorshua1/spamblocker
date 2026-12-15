package com.example.spamblocker.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import com.example.spamblocker.MainActivity
import com.example.spamblocker.NotificationActionReceiver
import com.example.spamblocker.R
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.domain.ReasonFormatter

/**
 * Grouped notifications for blocked calls with a quick "Permitir siempre" inline action.
 */
object BlockNotifier {
    const val CHANNEL_ID = "spam_blocked"
    private const val GROUP_KEY = "com.example.spamblocker.SPAM_GROUP"
    private const val SUMMARY_ID = 1000
    private const val TEST_ID = 1002
    private const val BASE_ITEM_ID = 2000
    private const val ID_RANGE = 100
    private const val KEY_NOTIFY_SEQ = "notify_seq"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_desc)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyBlocked(
        context: Context,
        callerName: String?,
        reason: String,
        normalizedNumber: String?,
    ) {
        val prefs = SpamConfig.prefs(context)
        if (!SpamConfig.isNotifyEnabled(prefs)) return
        if (!canPostNotifications(context)) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context)

        val seq = (prefs.getInt(KEY_NOTIFY_SEQ, 0) + 1) % ID_RANGE
        prefs.edit().putInt(KEY_NOTIFY_SEQ, seq).apply()
        val notifyId = BASE_ITEM_ID + seq

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifyId,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val displayName = callerName.takeUnless { it.isNullOrBlank() }
            ?: context.getString(R.string.caller_private)

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.notif_blocked_title))
            .setContentText("$displayName · ${ReasonFormatter.format(reason)}")
            .setContentIntent(contentPi)
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)

        if (!normalizedNumber.isNullOrEmpty()) {
            val allowIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_ALLOW_NUMBER
                putExtra(NotificationActionReceiver.EXTRA_NUMBER, normalizedNumber)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFY_ID, notifyId)
            }
            val allowPi = PendingIntent.getBroadcast(
                context,
                notifyId + 500,
                allowIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val allowAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_add),
                context.getString(R.string.action_allow_always),
                allowPi,
            ).build()
            builder.addAction(allowAction)
        }

        manager.notify(notifyId, builder.build())

        val summary = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notif_summary_text))
            .setContentIntent(contentPi)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()
        manager.notify(SUMMARY_ID, summary)
    }

    fun notifyTest(context: Context) {
        if (!canPostNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(context)
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notif_test_text))
            .setAutoCancel(true)
            .build()
        manager.notify(TEST_ID, notification)
    }

    private fun canPostNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
