package com.example.spamblocker.data

import android.content.Context
import android.content.SharedPreferences
import com.example.spamblocker.domain.PhoneNormalizer
import com.example.spamblocker.domain.ScheduleWindow
import com.example.spamblocker.domain.SpamDecisionEngine

/**
 * Single source of truth for preference keys, defaults, typed reads, and rule mutations.
 */
object SpamConfig {
    const val PREFS_NAME = "spamblocker_config"
    const val LOG_FILE = "blocked.txt"
    const val ALLOWED_LOG_FILE = "allowed.txt"

    // Covers all Colombian mobile prefixes assigned by CRC (including 325-329, 330-333, 350-351).
    const val DEFAULT_PREFIXES =
        "300,301,302,303,304,305," +
            "310,311,312,313,314,315,316,317,318,319," +
            "320,321,322,323,324,325,326,327,328,329," +
            "330,331,332,333,350,351"

    const val COLOMBIA_LANDLINE_PREFIXES = "601,602,604,605,606,607,608"

    const val KEY_BLACKLIST = "blacklist"
    const val KEY_WHITELIST = "whitelist"
    const val KEY_BLOCKED_TRUNKS = "blocked_trunks"
    const val KEY_PREFIXES = "spam_prefixes"
    const val KEY_PREFIX_BLOCKING = "prefix_blocking_enabled"
    const val KEY_BLOCK_LANDLINES = "block_colombia_landlines"
    const val KEY_BLOCK_NON_CONTACTS = "block_non_contacts"
    const val KEY_BLOCK_PRIVATE = "block_private_numbers"
    const val KEY_NOTIFY = "show_notification"
    const val KEY_BLOCK_MODE = "block_mode"
    const val KEY_HANGUP_DELAY_MS = "hangup_delay_ms"
    const val KEY_PAUSE_UNTIL_MS = "pause_until_ms"
    const val KEY_ALLOW_REPEAT_CALLER = "allow_repeat_caller"
    const val KEY_REPEAT_WINDOW_SEC = "repeat_window_sec"
    const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
    const val KEY_SCHEDULE_START_HOUR = "schedule_start_hour"
    const val KEY_SCHEDULE_END_HOUR = "schedule_end_hour"
    const val KEY_BLOCK_STIR_FAILED = "block_stir_failed"
    const val KEY_BLOCK_ANOMALOUS = "block_anomalous_numbers"

    const val MODE_REJECT = "reject"
    const val MODE_ANSWER_HANGUP = "answer_hangup"
    const val MODE_SILENCE = "silence"

    const val DEFAULT_BLOCK_PRIVATE = true
    const val DEFAULT_PREFIX_BLOCKING = true
    const val DEFAULT_BLOCK_LANDLINES = false
    const val DEFAULT_BLOCK_NON_CONTACTS = false
    const val DEFAULT_NOTIFY = true
    const val DEFAULT_ALLOW_REPEAT_CALLER = false
    const val DEFAULT_BLOCK_STIR_FAILED = true
    const val DEFAULT_BLOCK_ANOMALOUS = false
    const val DEFAULT_SCHEDULE_ENABLED = false
    const val DEFAULT_HANGUP_DELAY_MS = 250
    const val DEFAULT_REPEAT_WINDOW_SEC = 180

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun sanitizeMode(mode: String?): String = when (mode) {
        MODE_ANSWER_HANGUP -> MODE_ANSWER_HANGUP
        MODE_SILENCE -> MODE_SILENCE
        else -> MODE_REJECT
    }

    fun clampHangupDelay(delayMs: Int): Int = delayMs.coerceIn(0, 2000)

    fun clampRepeatWindow(windowSec: Int): Int = windowSec.coerceIn(30, 1800)

    fun ensureDefaults(prefs: SharedPreferences) {
        val editor = prefs.edit()
        if (!prefs.contains(KEY_BLOCK_PRIVATE)) editor.putBoolean(KEY_BLOCK_PRIVATE, DEFAULT_BLOCK_PRIVATE)
        if (!prefs.contains(KEY_PREFIX_BLOCKING)) editor.putBoolean(KEY_PREFIX_BLOCKING, DEFAULT_PREFIX_BLOCKING)
        if (!prefs.contains(KEY_BLOCK_LANDLINES)) editor.putBoolean(KEY_BLOCK_LANDLINES, DEFAULT_BLOCK_LANDLINES)
        if (!prefs.contains(KEY_BLOCK_NON_CONTACTS)) editor.putBoolean(KEY_BLOCK_NON_CONTACTS, DEFAULT_BLOCK_NON_CONTACTS)
        if (!prefs.contains(KEY_NOTIFY)) editor.putBoolean(KEY_NOTIFY, DEFAULT_NOTIFY)
        if (!prefs.contains(KEY_BLOCK_MODE)) editor.putString(KEY_BLOCK_MODE, MODE_REJECT)
        if (!prefs.contains(KEY_PREFIXES)) editor.putString(KEY_PREFIXES, DEFAULT_PREFIXES)
        if (!prefs.contains(KEY_ALLOW_REPEAT_CALLER)) editor.putBoolean(KEY_ALLOW_REPEAT_CALLER, DEFAULT_ALLOW_REPEAT_CALLER)
        if (!prefs.contains(KEY_REPEAT_WINDOW_SEC)) editor.putInt(KEY_REPEAT_WINDOW_SEC, DEFAULT_REPEAT_WINDOW_SEC)
        if (!prefs.contains(KEY_SCHEDULE_ENABLED)) editor.putBoolean(KEY_SCHEDULE_ENABLED, DEFAULT_SCHEDULE_ENABLED)
        if (!prefs.contains(KEY_SCHEDULE_START_HOUR)) editor.putInt(KEY_SCHEDULE_START_HOUR, ScheduleWindow.DEFAULT_START_HOUR)
        if (!prefs.contains(KEY_SCHEDULE_END_HOUR)) editor.putInt(KEY_SCHEDULE_END_HOUR, ScheduleWindow.DEFAULT_END_HOUR)
        if (!prefs.contains(KEY_BLOCK_STIR_FAILED)) editor.putBoolean(KEY_BLOCK_STIR_FAILED, DEFAULT_BLOCK_STIR_FAILED)
        if (!prefs.contains(KEY_BLOCK_ANOMALOUS)) editor.putBoolean(KEY_BLOCK_ANOMALOUS, DEFAULT_BLOCK_ANOMALOUS)
        editor.apply()
    }

    /**
     * Reads all screening rules from [prefs] in a single authoritative place.
     */
    fun readRules(prefs: SharedPreferences): SpamDecisionEngine.Rules = SpamDecisionEngine.Rules(
        whitelist = getStringSetCopy(prefs, KEY_WHITELIST),
        blacklist = getStringSetCopy(prefs, KEY_BLACKLIST),
        blockedTrunks = getStringSetCopy(prefs, KEY_BLOCKED_TRUNKS),
        mobilePrefixesCsv = prefs.getString(KEY_PREFIXES, DEFAULT_PREFIXES) ?: DEFAULT_PREFIXES,
        landlinePrefixesCsv = COLOMBIA_LANDLINE_PREFIXES,
        blockPrivate = prefs.getBoolean(KEY_BLOCK_PRIVATE, DEFAULT_BLOCK_PRIVATE),
        blockNonContacts = prefs.getBoolean(KEY_BLOCK_NON_CONTACTS, DEFAULT_BLOCK_NON_CONTACTS),
        prefixBlockingEnabled = prefs.getBoolean(KEY_PREFIX_BLOCKING, DEFAULT_PREFIX_BLOCKING),
        blockLandlinesEnabled = prefs.getBoolean(KEY_BLOCK_LANDLINES, DEFAULT_BLOCK_LANDLINES),
        allowRepeatCaller = prefs.getBoolean(KEY_ALLOW_REPEAT_CALLER, DEFAULT_ALLOW_REPEAT_CALLER),
        blockStirFailed = prefs.getBoolean(KEY_BLOCK_STIR_FAILED, DEFAULT_BLOCK_STIR_FAILED),
        blockAnomalous = prefs.getBoolean(KEY_BLOCK_ANOMALOUS, DEFAULT_BLOCK_ANOMALOUS),
        schedule = readSchedule(prefs),
    )

    fun readSchedule(prefs: SharedPreferences): ScheduleWindow = ScheduleWindow(
        enabled = prefs.getBoolean(KEY_SCHEDULE_ENABLED, DEFAULT_SCHEDULE_ENABLED),
        startHour = prefs.getInt(KEY_SCHEDULE_START_HOUR, ScheduleWindow.DEFAULT_START_HOUR),
        endHour = prefs.getInt(KEY_SCHEDULE_END_HOUR, ScheduleWindow.DEFAULT_END_HOUR),
    )

    fun getBlockMode(prefs: SharedPreferences): String =
        sanitizeMode(prefs.getString(KEY_BLOCK_MODE, MODE_REJECT))

    fun getHangupDelayMs(prefs: SharedPreferences): Int =
        clampHangupDelay(prefs.getInt(KEY_HANGUP_DELAY_MS, DEFAULT_HANGUP_DELAY_MS))

    fun getRepeatWindowSec(prefs: SharedPreferences): Int =
        clampRepeatWindow(prefs.getInt(KEY_REPEAT_WINDOW_SEC, DEFAULT_REPEAT_WINDOW_SEC))

    fun isNotifyEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_NOTIFY, DEFAULT_NOTIFY)

    fun getStringSetCopy(prefs: SharedPreferences, key: String): MutableSet<String> {
        val existing = prefs.getStringSet(key, emptySet())
        return if (existing.isNullOrEmpty()) mutableSetOf() else existing.toMutableSet()
    }

    fun addBlacklist(prefs: SharedPreferences, rawNumber: String?): String? {
        val normalized = PhoneNormalizer.normalize(rawNumber)
        if (normalized.isEmpty()) return null
        val bl = getStringSetCopy(prefs, KEY_BLACKLIST)
        val wl = getStringSetCopy(prefs, KEY_WHITELIST)
        bl.add(normalized)
        wl.remove(normalized)
        prefs.edit()
            .putStringSet(KEY_BLACKLIST, bl)
            .putStringSet(KEY_WHITELIST, wl)
            .apply()
        return normalized
    }

    fun removeBlacklist(prefs: SharedPreferences, rawNumber: String?) {
        val normalized = PhoneNormalizer.normalize(rawNumber)
        if (normalized.isEmpty()) return
        val bl = getStringSetCopy(prefs, KEY_BLACKLIST)
        if (bl.remove(normalized)) {
            prefs.edit().putStringSet(KEY_BLACKLIST, bl).apply()
        }
    }

    fun addWhitelist(prefs: SharedPreferences, rawNumber: String?): String? {
        val normalized = PhoneNormalizer.normalize(rawNumber)
        if (normalized.isEmpty()) return null
        val wl = getStringSetCopy(prefs, KEY_WHITELIST)
        val bl = getStringSetCopy(prefs, KEY_BLACKLIST)
        wl.add(normalized)
        bl.remove(normalized)
        prefs.edit()
            .putStringSet(KEY_WHITELIST, wl)
            .putStringSet(KEY_BLACKLIST, bl)
            .apply()
        return normalized
    }

    fun removeWhitelist(prefs: SharedPreferences, rawNumber: String?) {
        val normalized = PhoneNormalizer.normalize(rawNumber)
        if (normalized.isEmpty()) return
        val wl = getStringSetCopy(prefs, KEY_WHITELIST)
        if (wl.remove(normalized)) {
            prefs.edit().putStringSet(KEY_WHITELIST, wl).apply()
        }
    }

    fun addBlockedTrunk(prefs: SharedPreferences, rawPrefix: String?): String? {
        val prefix = PhoneNormalizer.sanitizePrefixToken(rawPrefix)
        if (prefix.length < 3) return null
        val trunks = getStringSetCopy(prefs, KEY_BLOCKED_TRUNKS)
        trunks.add(prefix)
        prefs.edit().putStringSet(KEY_BLOCKED_TRUNKS, trunks).apply()
        return prefix
    }

    fun removeBlockedTrunk(prefs: SharedPreferences, rawPrefix: String?) {
        val prefix = PhoneNormalizer.sanitizePrefixToken(rawPrefix)
        if (prefix.isEmpty()) return
        val trunks = getStringSetCopy(prefs, KEY_BLOCKED_TRUNKS)
        if (trunks.remove(prefix)) {
            prefs.edit().putStringSet(KEY_BLOCKED_TRUNKS, trunks).apply()
        }
    }

    fun isPaused(prefs: SharedPreferences, nowMs: Long = System.currentTimeMillis()): Boolean =
        prefs.getLong(KEY_PAUSE_UNTIL_MS, 0L) > nowMs

    fun getRemainingPauseMs(prefs: SharedPreferences, nowMs: Long = System.currentTimeMillis()): Long =
        (prefs.getLong(KEY_PAUSE_UNTIL_MS, 0L) - nowMs).coerceAtLeast(0L)

    fun setPauseMinutes(prefs: SharedPreferences, minutes: Int, nowMs: Long = System.currentTimeMillis()) {
        val until = if (minutes <= 0) 0L else nowMs + (minutes * 60_000L)
        prefs.edit().putLong(KEY_PAUSE_UNTIL_MS, until).apply()
    }
}
