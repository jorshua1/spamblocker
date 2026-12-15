package com.example.spamblocker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.spamblocker.data.CallLogStore
import com.example.spamblocker.data.ConfigBackup
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.domain.PhoneNormalizer
import com.example.spamblocker.domain.ScheduleWindow
import com.example.spamblocker.telecom.BlockNotifier
import java.io.File

/**
 * ADB/shell-protected configuration broadcast receiver (guarded by android.permission.DUMP).
 */
class ConfigReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val prefs = SpamConfig.prefs(context)

        when (action) {
            ACTION_UPDATE_PREFIXES -> {
                val prefixes = intent.getStringExtra("prefixes")?.trim().orEmpty()
                if (prefixes.isNotEmpty()) {
                    prefs.edit().putString(SpamConfig.KEY_PREFIXES, prefixes).apply()
                }
            }
            ACTION_ADD_TRUNK -> SpamConfig.addBlockedTrunk(prefs, intent.getStringExtra("prefix"))
            ACTION_REMOVE_TRUNK -> SpamConfig.removeBlockedTrunk(prefs, intent.getStringExtra("prefix"))
            ACTION_SET_BLOCK_LANDLINES -> prefs.edit()
                .putBoolean(SpamConfig.KEY_BLOCK_LANDLINES, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_BLOCK_LANDLINES))
                .apply()
            ACTION_SET_BLOCK_MODE -> prefs.edit()
                .putString(SpamConfig.KEY_BLOCK_MODE, SpamConfig.sanitizeMode(intent.getStringExtra("mode")))
                .apply()
            ACTION_SET_HANGUP_DELAY -> prefs.edit()
                .putInt(
                    SpamConfig.KEY_HANGUP_DELAY_MS,
                    SpamConfig.clampHangupDelay(intent.getIntExtra("delay_ms", SpamConfig.DEFAULT_HANGUP_DELAY_MS)),
                )
                .apply()
            ACTION_ADD_BLACKLIST -> SpamConfig.addBlacklist(prefs, intent.getStringExtra("number"))
            ACTION_REMOVE_BLACKLIST -> SpamConfig.removeBlacklist(prefs, intent.getStringExtra("number"))
            ACTION_UPDATE_BLACKLIST -> {
                val numbers = intent.getStringExtra("numbers") ?: return
                val bl = parseNumberSet(numbers)
                val wl = SpamConfig.getStringSetCopy(prefs, SpamConfig.KEY_WHITELIST).apply { removeAll(bl) }
                prefs.edit()
                    .putStringSet(SpamConfig.KEY_BLACKLIST, bl)
                    .putStringSet(SpamConfig.KEY_WHITELIST, wl)
                    .apply()
            }
            ACTION_ADD_WHITELIST -> SpamConfig.addWhitelist(prefs, intent.getStringExtra("number"))
            ACTION_REMOVE_WHITELIST -> SpamConfig.removeWhitelist(prefs, intent.getStringExtra("number"))
            ACTION_UPDATE_WHITELIST -> {
                val numbers = intent.getStringExtra("numbers") ?: return
                val wl = parseNumberSet(numbers)
                val bl = SpamConfig.getStringSetCopy(prefs, SpamConfig.KEY_BLACKLIST).apply { removeAll(wl) }
                prefs.edit()
                    .putStringSet(SpamConfig.KEY_WHITELIST, wl)
                    .putStringSet(SpamConfig.KEY_BLACKLIST, bl)
                    .apply()
            }
            ACTION_SET_NOTIFY -> prefs.edit()
                .putBoolean(SpamConfig.KEY_NOTIFY, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_NOTIFY))
                .apply()
            ACTION_SET_BLOCK_NON_CONTACTS -> prefs.edit()
                .putBoolean(SpamConfig.KEY_BLOCK_NON_CONTACTS, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_BLOCK_NON_CONTACTS))
                .apply()
            ACTION_SET_PREFIX_BLOCKING -> prefs.edit()
                .putBoolean(SpamConfig.KEY_PREFIX_BLOCKING, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_PREFIX_BLOCKING))
                .apply()
            ACTION_SET_BLOCK_PRIVATE -> prefs.edit()
                .putBoolean(SpamConfig.KEY_BLOCK_PRIVATE, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_BLOCK_PRIVATE))
                .apply()
            ACTION_SET_PAUSE -> SpamConfig.setPauseMinutes(prefs, intent.getIntExtra("minutes", 0))
            ACTION_SET_REPEAT_CALLER -> {
                val enable = intent.getBooleanExtra("enable", SpamConfig.DEFAULT_ALLOW_REPEAT_CALLER)
                val windowSec = SpamConfig.clampRepeatWindow(intent.getIntExtra("window_sec", SpamConfig.DEFAULT_REPEAT_WINDOW_SEC))
                prefs.edit()
                    .putBoolean(SpamConfig.KEY_ALLOW_REPEAT_CALLER, enable)
                    .putInt(SpamConfig.KEY_REPEAT_WINDOW_SEC, windowSec)
                    .apply()
            }
            ACTION_SET_SCHEDULE -> {
                val enable = intent.getBooleanExtra("enable", SpamConfig.DEFAULT_SCHEDULE_ENABLED)
                val start = ScheduleWindow.clampHour(intent.getIntExtra("start_hour", ScheduleWindow.DEFAULT_START_HOUR))
                val end = ScheduleWindow.clampHour(intent.getIntExtra("end_hour", ScheduleWindow.DEFAULT_END_HOUR))
                prefs.edit()
                    .putBoolean(SpamConfig.KEY_SCHEDULE_ENABLED, enable)
                    .putInt(SpamConfig.KEY_SCHEDULE_START_HOUR, start)
                    .putInt(SpamConfig.KEY_SCHEDULE_END_HOUR, end)
                    .apply()
            }
            ACTION_SET_BLOCK_STIR -> prefs.edit()
                .putBoolean(SpamConfig.KEY_BLOCK_STIR_FAILED, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_BLOCK_STIR_FAILED))
                .apply()
            ACTION_SET_BLOCK_ANOMALOUS -> prefs.edit()
                .putBoolean(SpamConfig.KEY_BLOCK_ANOMALOUS, intent.getBooleanExtra("enable", SpamConfig.DEFAULT_BLOCK_ANOMALOUS))
                .apply()
            ACTION_DELETE_HISTORY -> CallLogStore.clearAll(context)
            ACTION_EXPORT_CONFIG -> {
                try {
                    val json = ConfigBackup.exportJson(prefs)
                    File(context.filesDir, "config_backup.json").writeText(json)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to export config backup via broadcast", e)
                }
            }
            ACTION_TEST_NOTIFY -> {
                val sampleNumber = intent.getStringExtra("number")?.trim().orEmpty()
                if (sampleNumber.isNotEmpty()) {
                    BlockNotifier.notifyBlocked(context, sampleNumber, "prefix:310", PhoneNormalizer.normalize(sampleNumber))
                } else {
                    BlockNotifier.notifyTest(context)
                }
            }
        }
    }

    private fun parseNumberSet(csv: String): MutableSet<String> =
        csv.split(',')
            .map(PhoneNormalizer::normalize)
            .filter(String::isNotEmpty)
            .toMutableSet()

    companion object {
        private const val TAG = "SpamBlocker.ConfigRx"
        private const val ACTION_ADD_BLACKLIST = "com.example.spamblocker.ADD_BLACKLIST"
        private const val ACTION_REMOVE_BLACKLIST = "com.example.spamblocker.REMOVE_BLACKLIST"
        private const val ACTION_UPDATE_BLACKLIST = "com.example.spamblocker.UPDATE_BLACKLIST"
        private const val ACTION_ADD_WHITELIST = "com.example.spamblocker.ADD_WHITELIST"
        private const val ACTION_REMOVE_WHITELIST = "com.example.spamblocker.REMOVE_WHITELIST"
        private const val ACTION_UPDATE_WHITELIST = "com.example.spamblocker.UPDATE_WHITELIST"
        private const val ACTION_ADD_TRUNK = "com.example.spamblocker.ADD_TRUNK"
        private const val ACTION_REMOVE_TRUNK = "com.example.spamblocker.REMOVE_TRUNK"
        private const val ACTION_UPDATE_PREFIXES = "com.example.spamblocker.UPDATE_PREFIXES"
        private const val ACTION_SET_BLOCK_LANDLINES = "com.example.spamblocker.SET_BLOCK_LANDLINES"
        private const val ACTION_SET_BLOCK_MODE = "com.example.spamblocker.SET_BLOCK_MODE"
        private const val ACTION_SET_HANGUP_DELAY = "com.example.spamblocker.SET_HANGUP_DELAY"
        private const val ACTION_SET_BLOCK_NON_CONTACTS = "com.example.spamblocker.SET_BLOCK_NON_CONTACTS"
        private const val ACTION_SET_BLOCK_PRIVATE = "com.example.spamblocker.SET_BLOCK_PRIVATE"
        private const val ACTION_SET_PREFIX_BLOCKING = "com.example.spamblocker.SET_PREFIX_BLOCKING"
        private const val ACTION_SET_NOTIFY = "com.example.spamblocker.SET_NOTIFY"
        private const val ACTION_SET_PAUSE = "com.example.spamblocker.SET_PAUSE"
        private const val ACTION_SET_REPEAT_CALLER = "com.example.spamblocker.SET_REPEAT_CALLER"
        private const val ACTION_SET_SCHEDULE = "com.example.spamblocker.SET_SCHEDULE"
        private const val ACTION_SET_BLOCK_STIR = "com.example.spamblocker.SET_BLOCK_STIR"
        private const val ACTION_SET_BLOCK_ANOMALOUS = "com.example.spamblocker.SET_BLOCK_ANOMALOUS"
        private const val ACTION_DELETE_HISTORY = "com.example.spamblocker.DELETE_HISTORY"
        private const val ACTION_EXPORT_CONFIG = "com.example.spamblocker.EXPORT_CONFIG"
        private const val ACTION_TEST_NOTIFY = "com.example.spamblocker.TEST_NOTIFY"
    }
}
