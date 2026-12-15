package com.example.spamblocker.domain

/**
 * Pure, Android-free decision engine for incoming call screening.
 * Centralizes rule precedence so it is deterministic and thoroughly unit-tested on the JVM.
 */
object SpamDecisionEngine {

    data class Rules(
        val whitelist: Set<String> = emptySet(),
        val blacklist: Set<String> = emptySet(),
        val blockedTrunks: Set<String> = emptySet(),
        val mobilePrefixesCsv: String = "",
        val landlinePrefixesCsv: String = "",
        val blockPrivate: Boolean = true,
        val blockNonContacts: Boolean = false,
        val prefixBlockingEnabled: Boolean = true,
        val blockLandlinesEnabled: Boolean = false,
        val allowRepeatCaller: Boolean = false,
        val blockStirFailed: Boolean = true,
        val blockAnomalous: Boolean = false,
        val schedule: ScheduleWindow = ScheduleWindow(),
    )

    data class CallContext(
        val isPrivate: Boolean = false,
        val rawNumber: String? = null,
        val normalizedNumber: String = "",
        val hasContactsPerm: Boolean = true,
        val isContact: Boolean = false,
        val isPaused: Boolean = false,
        val isRepeatCaller: Boolean = false,
        val stirFailed: Boolean = false,
        val currentHour24: Int = 12,
    )

    data class Decision(
        val shouldBlock: Boolean,
        val reason: String,
    ) {
        companion object {
            fun allow(reason: String) = Decision(shouldBlock = false, reason = reason)
            fun block(reason: String) = Decision(shouldBlock = true, reason = reason)
        }
    }

    fun evaluate(call: CallContext, rules: Rules): Decision {
        if (call.isPrivate) {
            if (call.isPaused) return Decision.allow("paused")
            return if (rules.blockPrivate) {
                Decision.block("private_number")
            } else {
                Decision.allow("private_allowed")
            }
        }

        if (call.normalizedNumber.length < 3) {
            return Decision.allow("invalid_number")
        }

        // 1. Explicit whitelist always wins.
        if (call.normalizedNumber in rules.whitelist) {
            return Decision.allow("whitelist")
        }

        // 2. Saved contacts are always allowed (when READ_CONTACTS is granted).
        if (call.hasContactsPerm && call.isContact) {
            return Decision.allow("contact")
        }

        // 3. Explicit blacklist always blocks (even during pause, repeat caller, or missing contacts perm).
        if (call.normalizedNumber in rules.blacklist) {
            return Decision.block("blacklist")
        }

        // 4. Fail-safe: never apply blanket/prefix/trunk/network rules without READ_CONTACTS.
        if (!call.hasContactsPerm) {
            return Decision.allow("contacts_perm_missing")
        }

        // 5. Temporary pause ("Esperando llamada") bypasses non-blacklist rules.
        if (call.isPaused) {
            return Decision.allow("paused")
        }

        // 6. STIR/SHAKEN failed verification (spoofed caller ID flagged by carrier) — active 24/7.
        if (rules.blockStirFailed && call.stirFailed) {
            return Decision.block("stir_failed")
        }

        // 7. Optional repeat-caller bypass (2nd call within configured short window).
        if (rules.allowRepeatCaller && call.isRepeatCaller) {
            return Decision.allow("repeat_caller")
        }

        // 8. Specific blocked trunks / sub-prefixes (e.g. 310569) — active 24/7.
        val matchedTrunk = PhoneNormalizer.matchLongestPrefix(call.normalizedNumber, rules.blockedTrunks)
        if (matchedTrunk != null) {
            return Decision.block("trunk:$matchedTrunk")
        }

        // 9. Optional automatic schedule gate for broad rules (e.g. 07:00-19:00).
        if (rules.schedule.enabled && !rules.schedule.isActiveAt(call.currentHour24)) {
            return Decision.allow("outside_schedule")
        }

        // 10. Block all non-contacts.
        if (rules.blockNonContacts) {
            return Decision.block("no_contact")
        }

        // 11. Anomalous length (>10 digits) or foreign international numbers.
        if (rules.blockAnomalous) {
            val anomaly = PhoneNormalizer.anomalyReason(call.rawNumber, call.normalizedNumber)
            if (anomaly != null) {
                return Decision.block("anomaly:$anomaly")
            }
        }

        // 12. Broad Colombian mobile prefix blocking.
        if (rules.prefixBlockingEnabled) {
            val matchedMobile = PhoneNormalizer.matchPrefix(call.normalizedNumber, rules.mobilePrefixesCsv)
            if (matchedMobile != null) {
                return Decision.block("prefix:$matchedMobile")
            }
        }

        // 13. Optional Colombian landline prefix blocking (601-608).
        if (rules.blockLandlinesEnabled) {
            val matchedLandline = PhoneNormalizer.matchPrefix(call.normalizedNumber, rules.landlinePrefixesCsv)
            if (matchedLandline != null) {
                return Decision.block("landline:$matchedLandline")
            }
        }

        return Decision.allow("no_match")
    }
}
