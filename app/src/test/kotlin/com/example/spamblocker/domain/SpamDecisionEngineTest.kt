package com.example.spamblocker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamDecisionEngineTest {

    private val defaultMobilePrefixes = "300,310,316,319,326,350"
    private val defaultLandlinePrefixes = "601,602,604"

    private fun baseRules() = SpamDecisionEngine.Rules(
        mobilePrefixesCsv = defaultMobilePrefixes,
        landlinePrefixesCsv = defaultLandlinePrefixes,
        blockPrivate = true,
        blockNonContacts = false,
        prefixBlockingEnabled = true,
        blockLandlinesEnabled = false,
        allowRepeatCaller = false,
        blockStirFailed = true,
        blockAnomalous = false,
        schedule = ScheduleWindow(enabled = false, startHour = 7, endHour = 19),
    )

    @Test
    fun privateNumbers_respectPauseAndSetting() {
        val rules = baseRules()
        val blocked = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(isPrivate = true),
            rules,
        )
        assertTrue(blocked.shouldBlock)
        assertEquals("private_number", blocked.reason)

        val paused = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(isPrivate = true, isPaused = true),
            rules,
        )
        assertFalse(paused.shouldBlock)
        assertEquals("paused", paused.reason)

        val allowed = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(isPrivate = true),
            rules.copy(blockPrivate = false),
        )
        assertFalse(allowed.shouldBlock)
        assertEquals("private_allowed", allowed.reason)
    }

    @Test
    fun invalidShortNumber_isAllowed() {
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(normalizedNumber = "91"),
            baseRules(),
        )
        assertFalse(res.shouldBlock)
        assertEquals("invalid_number", res.reason)
    }

    @Test
    fun whitelist_beatsBlacklistAndStirFailed() {
        val rules = baseRules().copy(
            whitelist = setOf("3101234567"),
            blacklist = setOf("3101234567"),
        )
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3101234567",
                stirFailed = true,
                hasContactsPerm = false,
            ),
            rules,
        )
        assertFalse(res.shouldBlock)
        assertEquals("whitelist", res.reason)
    }

    @Test
    fun savedContact_beatsBlacklistAndAllBlockRules() {
        val rules = baseRules().copy(
            blacklist = setOf("3101234567"),
            blockNonContacts = true,
        )
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3101234567",
                hasContactsPerm = true,
                isContact = true,
                stirFailed = true,
            ),
            rules,
        )
        assertFalse(res.shouldBlock)
        assertEquals("contact", res.reason)
    }

    @Test
    fun blacklist_blocksEvenWhenPausedRepeatCallerOrMissingContactsPerm() {
        val rules = baseRules().copy(
            blacklist = setOf("3195550199"),
            allowRepeatCaller = true,
        )
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3195550199",
                hasContactsPerm = false,
                isPaused = true,
                isRepeatCaller = true,
            ),
            rules,
        )
        assertTrue(res.shouldBlock)
        assertEquals("blacklist", res.reason)
    }

    @Test
    fun missingContactsPerm_failsSafeForNonBlacklistedCalls() {
        val rules = baseRules().copy(blockNonContacts = true, blockedTrunks = setOf("310569"))
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3105691234",
                hasContactsPerm = false,
                stirFailed = true,
            ),
            rules,
        )
        assertFalse(res.shouldBlock)
        assertEquals("contacts_perm_missing", res.reason)
    }

    @Test
    fun pause_bypassesPrefixTrunkAndStirRules() {
        val rules = baseRules().copy(blockedTrunks = setOf("310569"))
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3105691234",
                isPaused = true,
                stirFailed = true,
            ),
            rules,
        )
        assertFalse(res.shouldBlock)
        assertEquals("paused", res.reason)
    }

    @Test
    fun stirFailed_blocks24x7EvenOutsideScheduleAndRepeatCaller() {
        val rules = baseRules().copy(
            allowRepeatCaller = true,
            schedule = ScheduleWindow(enabled = true, startHour = 7, endHour = 19),
        )
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "6059991111",
                stirFailed = true,
                isRepeatCaller = true,
                currentHour24 = 22,
            ),
            rules,
        )
        assertTrue(res.shouldBlock)
        assertEquals("stir_failed", res.reason)
    }

    @Test
    fun repeatCaller_bypassesTrunkAndPrefixWhenEnabled() {
        val rules = baseRules().copy(
            allowRepeatCaller = true,
            blockedTrunks = setOf("310569"),
        )
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3105691234",
                isRepeatCaller = true,
            ),
            rules,
        )
        assertFalse(res.shouldBlock)
        assertEquals("repeat_caller", res.reason)
    }

    @Test
    fun blockedTrunk_works24x7EvenOutsideScheduleAndWhenBroadPrefixesOff() {
        val rules = baseRules().copy(
            prefixBlockingEnabled = false,
            blockedTrunks = setOf("310569"),
            schedule = ScheduleWindow(enabled = true, startHour = 7, endHour = 19),
        )
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(
                normalizedNumber = "3105698888",
                currentHour24 = 23,
            ),
            rules,
        )
        assertTrue(res.shouldBlock)
        assertEquals("trunk:310569", res.reason)
    }

    @Test
    fun scheduleGate_relaxesBroadRulesOutsideWindowAndBlocksInside() {
        val rules = baseRules().copy(
            schedule = ScheduleWindow(enabled = true, startHour = 7, endHour = 19),
        )
        val outside = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(normalizedNumber = "3101112222", currentHour24 = 21),
            rules,
        )
        assertFalse(outside.shouldBlock)
        assertEquals("outside_schedule", outside.reason)

        val inside = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(normalizedNumber = "3101112222", currentHour24 = 10),
            rules,
        )
        assertTrue(inside.shouldBlock)
        assertEquals("prefix:310", inside.reason)
    }

    @Test
    fun blockNonContacts_blocksAnyUnknownInsideSchedule() {
        val rules = baseRules().copy(blockNonContacts = true, prefixBlockingEnabled = false)
        val res = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(normalizedNumber = "6051234567"),
            rules,
        )
        assertTrue(res.shouldBlock)
        assertEquals("no_contact", res.reason)
    }

    @Test
    fun anomalousAndInternational_blockedWhenEnabled() {
        val rules = baseRules().copy(prefixBlockingEnabled = false, blockAnomalous = true)

        val foreign = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(rawNumber = "+14155550199", normalizedNumber = "4155550199"),
            rules,
        )
        assertTrue(foreign.shouldBlock)
        assertEquals("anomaly:international", foreign.reason)

        val longNum = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(rawNumber = "31655501234", normalizedNumber = "31655501234"),
            rules,
        )
        assertTrue(longNum.shouldBlock)
        assertEquals("anomaly:len_11", longNum.reason)
    }

    @Test
    fun landlinePrefixes_blockedOnlyWhenEnabled() {
        val disabled = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(normalizedNumber = "6015551234"),
            baseRules().copy(blockLandlinesEnabled = false),
        )
        assertFalse(disabled.shouldBlock)
        assertEquals("no_match", disabled.reason)

        val enabled = SpamDecisionEngine.evaluate(
            SpamDecisionEngine.CallContext(normalizedNumber = "6015551234"),
            baseRules().copy(blockLandlinesEnabled = true),
        )
        assertTrue(enabled.shouldBlock)
        assertEquals("landline:601", enabled.reason)
    }
}
