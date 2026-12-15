package com.example.spamblocker

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.example.spamblocker.data.SpamConfig

/**
 * Internal non-exported receiver for inline notification quick actions.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_ALLOW_NUMBER) return

        val added = SpamConfig.addWhitelist(SpamConfig.prefs(context), intent.getStringExtra(EXTRA_NUMBER))
        if (added != null) {
            Toast.makeText(
                context,
                context.getString(R.string.toast_allowed_always, added),
                Toast.LENGTH_SHORT,
            ).show()
        }

        val notifyId = intent.getIntExtra(EXTRA_NOTIFY_ID, -1)
        if (notifyId != -1) {
            context.getSystemService(NotificationManager::class.java)?.cancel(notifyId)
        }
    }

    companion object {
        const val ACTION_ALLOW_NUMBER = "com.example.spamblocker.ACTION_ALLOW_NUMBER"
        const val EXTRA_NUMBER = "number"
        const val EXTRA_NOTIFY_ID = "notify_id"
    }
}
