package com.example.spamblocker.data

import android.content.SharedPreferences
import com.example.spamblocker.domain.PhoneNormalizer
import com.example.spamblocker.domain.ScheduleWindow
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON schema v1 export/import for SpamBlocker settings and rule lists.
 * Remains 100% backward-compatible with v2.x backup files.
 */
object ConfigBackup {
    private const val SCHEMA_VERSION = 1

    fun exportJson(prefs: SharedPreferences): String {
        val rules = SpamConfig.readRules(prefs)
        val root = JSONObject().apply {
            put("schema_version", SCHEMA_VERSION)
            put(SpamConfig.KEY_BLOCK_MODE, SpamConfig.getBlockMode(prefs))
            put(SpamConfig.KEY_HANGUP_DELAY_MS, SpamConfig.getHangupDelayMs(prefs))
            put(SpamConfig.KEY_PREFIX_BLOCKING, rules.prefixBlockingEnabled)
            put(SpamConfig.KEY_BLOCK_LANDLINES, rules.blockLandlinesEnabled)
            put(SpamConfig.KEY_BLOCK_NON_CONTACTS, rules.blockNonContacts)
            put(SpamConfig.KEY_BLOCK_PRIVATE, rules.blockPrivate)
            put(SpamConfig.KEY_NOTIFY, SpamConfig.isNotifyEnabled(prefs))
            put(SpamConfig.KEY_ALLOW_REPEAT_CALLER, rules.allowRepeatCaller)
            put(SpamConfig.KEY_REPEAT_WINDOW_SEC, SpamConfig.getRepeatWindowSec(prefs))
            put(SpamConfig.KEY_SCHEDULE_ENABLED, rules.schedule.enabled)
            put(SpamConfig.KEY_SCHEDULE_START_HOUR, rules.schedule.safeStartHour)
            put(SpamConfig.KEY_SCHEDULE_END_HOUR, rules.schedule.safeEndHour)
            put(SpamConfig.KEY_BLOCK_STIR_FAILED, rules.blockStirFailed)
            put(SpamConfig.KEY_BLOCK_ANOMALOUS, rules.blockAnomalous)
            put(SpamConfig.KEY_PREFIXES, rules.mobilePrefixesCsv)
            put(SpamConfig.KEY_BLACKLIST, toSortedJsonArray(rules.blacklist))
            put(SpamConfig.KEY_WHITELIST, toSortedJsonArray(rules.whitelist))
            put(SpamConfig.KEY_BLOCKED_TRUNKS, toSortedJsonArray(rules.blockedTrunks))
        }
        return root.toString(2)
    }

    fun importJson(prefs: SharedPreferences, jsonText: String) {
        val root = JSONObject(jsonText)
        val editor = prefs.edit()

        if (root.has(SpamConfig.KEY_BLOCK_MODE)) {
            editor.putString(SpamConfig.KEY_BLOCK_MODE, SpamConfig.sanitizeMode(root.optString(SpamConfig.KEY_BLOCK_MODE)))
        }
        if (root.has(SpamConfig.KEY_HANGUP_DELAY_MS)) {
            editor.putInt(
                SpamConfig.KEY_HANGUP_DELAY_MS,
                SpamConfig.clampHangupDelay(root.optInt(SpamConfig.KEY_HANGUP_DELAY_MS, SpamConfig.DEFAULT_HANGUP_DELAY_MS)),
            )
        }
        if (root.has(SpamConfig.KEY_PREFIX_BLOCKING)) {
            editor.putBoolean(SpamConfig.KEY_PREFIX_BLOCKING, root.optBoolean(SpamConfig.KEY_PREFIX_BLOCKING, SpamConfig.DEFAULT_PREFIX_BLOCKING))
        }
        if (root.has(SpamConfig.KEY_BLOCK_LANDLINES)) {
            editor.putBoolean(SpamConfig.KEY_BLOCK_LANDLINES, root.optBoolean(SpamConfig.KEY_BLOCK_LANDLINES, SpamConfig.DEFAULT_BLOCK_LANDLINES))
        }
        if (root.has(SpamConfig.KEY_BLOCK_NON_CONTACTS)) {
            editor.putBoolean(SpamConfig.KEY_BLOCK_NON_CONTACTS, root.optBoolean(SpamConfig.KEY_BLOCK_NON_CONTACTS, SpamConfig.DEFAULT_BLOCK_NON_CONTACTS))
        }
        if (root.has(SpamConfig.KEY_BLOCK_PRIVATE)) {
            editor.putBoolean(SpamConfig.KEY_BLOCK_PRIVATE, root.optBoolean(SpamConfig.KEY_BLOCK_PRIVATE, SpamConfig.DEFAULT_BLOCK_PRIVATE))
        }
        if (root.has(SpamConfig.KEY_NOTIFY)) {
            editor.putBoolean(SpamConfig.KEY_NOTIFY, root.optBoolean(SpamConfig.KEY_NOTIFY, SpamConfig.DEFAULT_NOTIFY))
        }
        if (root.has(SpamConfig.KEY_ALLOW_REPEAT_CALLER)) {
            editor.putBoolean(SpamConfig.KEY_ALLOW_REPEAT_CALLER, root.optBoolean(SpamConfig.KEY_ALLOW_REPEAT_CALLER, SpamConfig.DEFAULT_ALLOW_REPEAT_CALLER))
        }
        if (root.has(SpamConfig.KEY_REPEAT_WINDOW_SEC)) {
            editor.putInt(
                SpamConfig.KEY_REPEAT_WINDOW_SEC,
                SpamConfig.clampRepeatWindow(root.optInt(SpamConfig.KEY_REPEAT_WINDOW_SEC, SpamConfig.DEFAULT_REPEAT_WINDOW_SEC)),
            )
        }
        if (root.has(SpamConfig.KEY_SCHEDULE_ENABLED)) {
            editor.putBoolean(SpamConfig.KEY_SCHEDULE_ENABLED, root.optBoolean(SpamConfig.KEY_SCHEDULE_ENABLED, SpamConfig.DEFAULT_SCHEDULE_ENABLED))
        }
        if (root.has(SpamConfig.KEY_SCHEDULE_START_HOUR)) {
            editor.putInt(
                SpamConfig.KEY_SCHEDULE_START_HOUR,
                ScheduleWindow.clampHour(root.optInt(SpamConfig.KEY_SCHEDULE_START_HOUR, ScheduleWindow.DEFAULT_START_HOUR)),
            )
        }
        if (root.has(SpamConfig.KEY_SCHEDULE_END_HOUR)) {
            editor.putInt(
                SpamConfig.KEY_SCHEDULE_END_HOUR,
                ScheduleWindow.clampHour(root.optInt(SpamConfig.KEY_SCHEDULE_END_HOUR, ScheduleWindow.DEFAULT_END_HOUR)),
            )
        }
        if (root.has(SpamConfig.KEY_BLOCK_STIR_FAILED)) {
            editor.putBoolean(SpamConfig.KEY_BLOCK_STIR_FAILED, root.optBoolean(SpamConfig.KEY_BLOCK_STIR_FAILED, SpamConfig.DEFAULT_BLOCK_STIR_FAILED))
        }
        if (root.has(SpamConfig.KEY_BLOCK_ANOMALOUS)) {
            editor.putBoolean(SpamConfig.KEY_BLOCK_ANOMALOUS, root.optBoolean(SpamConfig.KEY_BLOCK_ANOMALOUS, SpamConfig.DEFAULT_BLOCK_ANOMALOUS))
        }
        if (root.has(SpamConfig.KEY_PREFIXES)) {
            val prefixes = root.optString(SpamConfig.KEY_PREFIXES, "").trim()
            if (prefixes.isNotEmpty()) {
                editor.putString(SpamConfig.KEY_PREFIXES, prefixes)
            }
        }
        if (root.has(SpamConfig.KEY_BLACKLIST)) {
            editor.putStringSet(SpamConfig.KEY_BLACKLIST, fromJsonNumberArray(root.optJSONArray(SpamConfig.KEY_BLACKLIST), prefixOnly = false))
        }
        if (root.has(SpamConfig.KEY_WHITELIST)) {
            editor.putStringSet(SpamConfig.KEY_WHITELIST, fromJsonNumberArray(root.optJSONArray(SpamConfig.KEY_WHITELIST), prefixOnly = false))
        }
        if (root.has(SpamConfig.KEY_BLOCKED_TRUNKS)) {
            editor.putStringSet(SpamConfig.KEY_BLOCKED_TRUNKS, fromJsonNumberArray(root.optJSONArray(SpamConfig.KEY_BLOCKED_TRUNKS), prefixOnly = true))
        }
        editor.apply()
    }

    private fun toSortedJsonArray(items: Set<String>): JSONArray =
        JSONArray().apply { items.sorted().forEach(::put) }

    private fun fromJsonNumberArray(arr: JSONArray?, prefixOnly: Boolean): Set<String> {
        if (arr == null) return emptySet()
        val set = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val raw = arr.optString(i, "")
            val value = if (prefixOnly) {
                PhoneNormalizer.sanitizePrefixToken(raw)
            } else {
                PhoneNormalizer.normalize(raw)
            }
            if (value.isNotEmpty() && (!prefixOnly || value.length >= 3)) {
                set.add(value)
            }
        }
        return set
    }
}
