package com.example.spamblocker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNormalizerTest {

    @Test
    fun normalize_stripsFormattingAndColombianCarrierPrefixes() {
        assertEquals("3105691234", PhoneNormalizer.normalize("+57 310 569-1234"))
        assertEquals("3195550199", PhoneNormalizer.normalize("13195550199"))
        assertEquals("3195550199", PhoneNormalizer.normalize("00573195550199"))
        assertEquals("3195550199", PhoneNormalizer.normalize("03195550199"))
        assertEquals("6012345678", PhoneNormalizer.normalize("+57 (601) 234-5678"))
        assertEquals("", PhoneNormalizer.normalize(null))
        assertEquals("", PhoneNormalizer.normalize("   "))
    }

    @Test
    fun normalize_preserves11DigitAnomalousNumberWithoutLeadingCarrierCode() {
        assertEquals("31655501234", PhoneNormalizer.normalize("31655501234"))
    }

    @Test
    fun isForeignInternational_allowsColombianAndFlagsForeignPrefixes() {
        assertFalse(PhoneNormalizer.isForeignInternational("+573101234567"))
        assertFalse(PhoneNormalizer.isForeignInternational("00573101234567"))
        assertFalse(PhoneNormalizer.isForeignInternational("+1573101234567"))
        assertFalse(PhoneNormalizer.isForeignInternational("3101234567"))

        assertTrue(PhoneNormalizer.isForeignInternational("+14155550199"))
        assertTrue(PhoneNormalizer.isForeignInternational("+34612345678"))
        assertTrue(PhoneNormalizer.isForeignInternational("00447700900123"))
    }

    @Test
    fun anomalyReason_detectsInternationalAndLongNumbers() {
        assertEquals("international", PhoneNormalizer.anomalyReason("+447700900123", "447700900123"))
        assertEquals("len_11", PhoneNormalizer.anomalyReason("31655501234", "31655501234"))
        assertNull(PhoneNormalizer.anomalyReason("+573101234567", "3101234567"))
    }

    @Test
    fun matchLongestPrefix_picksMostSpecificRule() {
        assertEquals("310569", PhoneNormalizer.matchLongestPrefix("3105699999", setOf("310", "310569", "3105")))
        assertEquals("310", PhoneNormalizer.matchPrefix("3109998888", "300, 310, 311"))
        assertNull(PhoneNormalizer.matchPrefix("6019998888", "300,310,311"))
    }
}
