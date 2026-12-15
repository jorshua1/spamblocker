package com.example.spamblocker.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Thread-safe log persistence with bounded rotation, dashboard aggregation,
 * and persistent recent-block tracking for the repeat-caller bypass rule.
 */
object CallLogStore {
    private const val TAG = "SpamBlocker.LogStore"
    private const val MAX_ENTRIES = 1000
    private const val ROTATE_THRESHOLD = 1100
    private const val KEY_RECENT_BLOCKS = "recent_block_timestamps"
    private const val PRUNE_WINDOW_MS = 86_400_000L

    private val LOCK = Any()
    private val TIMESTAMP_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    data class CallRecord(
        val date: String,
        val reason: String,
        val number: String,
        val name: String,
    )

    data class DashboardSnapshot(
        val blockedRecords: List<CallRecord>,
        val allowedRecords: List<CallRecord>,
        val totalBlocked: Int,
        val totalAllowed: Int,
        val blockedToday: Int,
        val blockedWeek: Int,
        val blockedMonth: Int,
        val topPrefix: String,
        val topNumber: String,
    )

    fun appendBlock(context: Context, reason: String, normalizedNumber: String?, callerName: String?) {
        appendLine(context, SpamConfig.LOG_FILE, reason, normalizedNumber, callerName)
        if (!normalizedNumber.isNullOrEmpty()) {
            recordRecentBlock(context, normalizedNumber, System.currentTimeMillis())
        }
    }

    fun appendAllow(context: Context, reason: String, normalizedNumber: String?, callerName: String?) {
        appendLine(context, SpamConfig.ALLOWED_LOG_FILE, reason, normalizedNumber, callerName)
    }

    fun clearAll(context: Context) {
        synchronized(LOCK) {
            truncateFile(File(context.filesDir, SpamConfig.LOG_FILE))
            truncateFile(File(context.filesDir, SpamConfig.ALLOWED_LOG_FILE))
            SpamConfig.prefs(context).edit().remove(KEY_RECENT_BLOCKS).apply()
        }
    }

    fun wasBlockedRecently(
        context: Context,
        normalizedNumber: String?,
        windowSec: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (normalizedNumber.isNullOrEmpty() || windowSec <= 0) return false
        synchronized(LOCK) {
            val lastTs = loadRecentBlocks(context)[normalizedNumber] ?: return false
            val deltaMs = nowMs - lastTs
            return deltaMs in 0L..(windowSec * 1000L)
        }
    }

    fun clearRecentBlock(context: Context, normalizedNumber: String?) {
        if (normalizedNumber.isNullOrEmpty()) return
        synchronized(LOCK) {
            val map = loadRecentBlocks(context)
            if (map.remove(normalizedNumber) != null) {
                saveRecentBlocks(context, map)
            }
        }
    }

    private fun recordRecentBlock(context: Context, normalizedNumber: String, nowMs: Long) {
        synchronized(LOCK) {
            val map = loadRecentBlocks(context)
            val cutoff = nowMs - PRUNE_WINDOW_MS
            map.entries.removeIf { it.value < cutoff }
            map[normalizedNumber] = nowMs
            saveRecentBlocks(context, map)
        }
    }

    private fun loadRecentBlocks(context: Context): MutableMap<String, Long> {
        val result = mutableMapOf<String, Long>()
        val raw = SpamConfig.prefs(context).getString(KEY_RECENT_BLOCKS, "").orEmpty()
        if (raw.isEmpty()) return result
        for (entry in raw.split(';')) {
            val eq = entry.indexOf('=')
            if (eq <= 0 || eq >= entry.length - 1) continue
            val ts = entry.substring(eq + 1).toLongOrNull() ?: continue
            result[entry.substring(0, eq)] = ts
        }
        return result
    }

    private fun saveRecentBlocks(context: Context, map: Map<String, Long>) {
        val serialized = map.entries.joinToString(";") { "${it.key}=${it.value}" }
        SpamConfig.prefs(context).edit().putString(KEY_RECENT_BLOCKS, serialized).apply()
    }

    private fun appendLine(
        context: Context,
        fileName: String,
        reason: String,
        normalizedNumber: String?,
        callerName: String?,
    ) {
        synchronized(LOCK) {
            val file = File(context.filesDir, fileName)
            val timestamp = LocalDateTime.now().format(TIMESTAMP_FMT)
            val num = normalizedNumber.orEmpty()
            val cleanName = callerName.orEmpty().replace('\n', ' ').replace('|', '/')
            val line = "$timestamp | $reason | $num | $cleanName\n"
            try {
                file.appendText(line)
            } catch (e: IOException) {
                Log.w(TAG, "Failed to append call log entry to $fileName", e)
                return
            }
            rotateIfNeeded(file)
        }
    }

    private fun rotateIfNeeded(file: File) {
        val lines = try {
            file.readLines().filter { it.isNotBlank() }
        } catch (e: IOException) {
            Log.w(TAG, "Failed to read ${file.name} during rotation", e)
            return
        }
        if (lines.size <= ROTATE_THRESHOLD) return
        val keep = lines.takeLast(MAX_ENTRIES)
        try {
            file.writeText(keep.joinToString(separator = "\n", postfix = "\n"))
        } catch (e: IOException) {
            Log.w(TAG, "Failed to rewrite ${file.name} during rotation", e)
        }
    }

    private fun truncateFile(file: File) {
        try {
            file.writeText("")
        } catch (e: IOException) {
            Log.w(TAG, "Failed to truncate ${file.name}", e)
        }
    }

    fun loadSnapshot(context: Context): DashboardSnapshot {
        val (blocked, allowed) = synchronized(LOCK) {
            readRecords(File(context.filesDir, SpamConfig.LOG_FILE)) to
                readRecords(File(context.filesDir, SpamConfig.ALLOWED_LOG_FILE))
        }

        val today = LocalDate.now()
        val weekCutoff = LocalDateTime.now().minusDays(7)
        val prefixCounts = mutableMapOf<String, Int>()
        val numberCounts = mutableMapOf<String, Int>()

        var countToday = 0
        var countWeek = 0
        var countMonth = 0

        for (rec in blocked) {
            val dt = parseDateTime(rec.date)
            if (dt != null) {
                val date = dt.toLocalDate()
                if (date == today) countToday++
                if (!dt.isBefore(weekCutoff)) countWeek++
                if (date.year == today.year && date.month == today.month) countMonth++
            }
            extractPrefixTag(rec.reason)?.let { tag ->
                prefixCounts[tag] = (prefixCounts[tag] ?: 0) + 1
            }
            if (rec.number.isNotEmpty()) {
                numberCounts[rec.number] = (numberCounts[rec.number] ?: 0) + 1
            }
        }

        return DashboardSnapshot(
            blockedRecords = blocked,
            allowedRecords = allowed,
            totalBlocked = blocked.size,
            totalAllowed = allowed.size,
            blockedToday = countToday,
            blockedWeek = countWeek,
            blockedMonth = countMonth,
            topPrefix = topOf(prefixCounts),
            topNumber = topOf(numberCounts),
        )
    }

    private fun extractPrefixTag(reason: String): String? = when {
        reason.startsWith("prefix:") -> reason.substring(7).substringBefore(':')
        reason.startsWith("trunk:") -> reason.substring(6).substringBefore(':')
        reason.startsWith("landline:") -> reason.substring(9).substringBefore(':')
        else -> null
    }

    private fun topOf(counts: Map<String, Int>): String {
        val top = counts.maxByOrNull { it.value } ?: return "—"
        return "${top.key} (×${top.value})"
    }

    private fun readRecords(file: File): List<CallRecord> {
        if (!file.exists()) return emptyList()
        return try {
            file.useLines { seq ->
                seq.mapNotNull(::parseLine).toList()
            }
        } catch (e: IOException) {
            Log.w(TAG, "Failed to read call records from ${file.name}", e)
            emptyList()
        }
    }

    internal fun parseLine(raw: String): CallRecord? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(" | ")
        return when {
            parts.size >= 4 -> CallRecord(parts[0], parts[1], parts[2], parts[3])
            parts.size == 3 -> CallRecord(parts[0], parts[1], parts[2], "")
            else -> CallRecord(trimmed, "", "", "")
        }
    }

    private fun parseDateTime(raw: String): LocalDateTime? = try {
        LocalDateTime.parse(raw, TIMESTAMP_FMT)
    } catch (_: DateTimeParseException) {
        null
    }
}
