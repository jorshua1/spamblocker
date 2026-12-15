package com.example.spamblocker.domain

/**
 * Pure phone number normalization, prefix matching, and anomaly detection.
 */
object PhoneNormalizer {
    private val NON_DIGITS = Regex("[^0-9]")

    /**
     * Normalizes an incoming or user-entered phone number to digits-only format,
     * iteratively stripping international/carrier prefixes (00, 57, 1, 0) while length > 10.
     */
    fun normalize(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        var digits = NON_DIGITS.replace(raw, "")
        repeat(4) {
            if (digits.length <= 10) return digits
            digits = when {
                digits.startsWith("00") -> digits.substring(2)
                digits.startsWith("57") -> digits.substring(2)
                digits.startsWith("1") -> digits.substring(1)
                digits.startsWith("0") -> digits.substring(1)
                else -> return digits
            }
        }
        return digits
    }

    /**
     * Sanitizes a prefix token (digits only, without stripping leading carrier digits).
     */
    fun sanitizePrefixToken(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        return NON_DIGITS.replace(raw, "")
    }

    /**
     * Returns true if the raw handle explicitly carries an international prefix (+ or 00)
     * that is NOT Colombia (+57 / 0057 / +157 / 00157).
     */
    fun isForeignInternational(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val trimmed = raw.trim()
        val digits = NON_DIGITS.replace(trimmed, "")
        if (trimmed.startsWith("+")) {
            return !(digits.startsWith("57") || digits.startsWith("157"))
        }
        if (digits.startsWith("00") && digits.length > 10) {
            val after00 = digits.substring(2)
            return !(after00.startsWith("57") || after00.startsWith("157"))
        }
        return false
    }

    /**
     * Detects international numbers or anomalous post-normalization lengths (e.g. 11-digit mobile spoofing).
     * Returns a short tag or null if normal.
     */
    fun anomalyReason(raw: String?, normalized: String?): String? {
        if (isForeignInternational(raw)) return "international"
        if (normalized != null && normalized.length > 10) return "len_${normalized.length}"
        return null
    }

    /**
     * Returns the longest matching prefix from a CSV string, or null if none match.
     */
    fun matchPrefix(normalized: String?, csvPrefixes: String?): String? {
        if (normalized.isNullOrEmpty() || csvPrefixes.isNullOrEmpty()) return null
        return matchLongestPrefix(normalized, csvPrefixes.split(','))
    }

    /**
     * Returns the longest matching prefix from a collection of prefix tokens, or null if none match.
     */
    fun matchLongestPrefix(normalized: String?, prefixes: Collection<String>?): String? {
        if (normalized.isNullOrEmpty() || prefixes.isNullOrEmpty()) return null
        var best: String? = null
        for (raw in prefixes) {
            val prefix = raw.trim()
            if (prefix.isNotEmpty() && normalized.startsWith(prefix)) {
                if (best == null || prefix.length > best.length) {
                    best = prefix
                }
            }
        }
        return best
    }
}
