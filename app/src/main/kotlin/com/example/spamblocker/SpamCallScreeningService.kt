package com.example.spamblocker

import android.Manifest
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telecom.TelecomManager
import com.example.spamblocker.data.CallLogStore
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.domain.PhoneNormalizer
import com.example.spamblocker.domain.SpamDecisionEngine
import com.example.spamblocker.telecom.AnswerHangupController
import com.example.spamblocker.telecom.BlockNotifier
import java.time.LocalTime

/**
 * Android CallScreeningService entry point delegating rule evaluation to [SpamDecisionEngine].
 */
class SpamCallScreeningService : CallScreeningService() {

    override fun onCreate() {
        super.onCreate()
        BlockNotifier.ensureChannel(this)
    }

    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection == Call.Details.DIRECTION_OUTGOING) {
            allowCall(details)
            return
        }

        val prefs = SpamConfig.prefs(this)
        val handle = details.handle
        val rawNumber = handle?.schemeSpecificPart
        val presentation = details.handlePresentation

        val isPrivate = handle == null ||
            rawNumber.isNullOrBlank() ||
            presentation == TelecomManager.PRESENTATION_RESTRICTED ||
            presentation == TelecomManager.PRESENTATION_UNKNOWN ||
            presentation == TelecomManager.PRESENTATION_PAYPHONE

        val normalized = if (isPrivate) "" else PhoneNormalizer.normalize(rawNumber)
        val callerId = if (isPrivate) getString(R.string.caller_private) else getCallerId(rawNumber.orEmpty(), details)

        val hasContactsPerm = checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val isContact = !isPrivate && hasContactsPerm && isContact(rawNumber, normalized)

        val nowMs = System.currentTimeMillis()
        val rules = SpamConfig.readRules(prefs)
        val repeatWindowSec = SpamConfig.getRepeatWindowSec(prefs)
        val isRepeatCaller = !isPrivate &&
            rules.allowRepeatCaller &&
            CallLogStore.wasBlockedRecently(this, normalized, repeatWindowSec, nowMs)

        val callContext = SpamDecisionEngine.CallContext(
            isPrivate = isPrivate,
            rawNumber = rawNumber,
            normalizedNumber = normalized,
            hasContactsPerm = hasContactsPerm,
            isContact = isContact,
            isPaused = SpamConfig.isPaused(prefs, nowMs),
            isRepeatCaller = isRepeatCaller,
            stirFailed = details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED,
            currentHour24 = LocalTime.now().hour,
        )

        val decision = SpamDecisionEngine.evaluate(callContext, rules)
        if (decision.shouldBlock) {
            blockCall(details, decision.reason, callerId, normalized, prefs)
        } else {
            if (decision.reason == "repeat_caller") {
                CallLogStore.clearRecentBlock(this, normalized)
            }
            CallLogStore.appendAllow(this, decision.reason, normalized, callerId)
            allowCall(details)
        }
    }

    private fun allowCall(details: Call.Details) {
        respondToCall(
            details,
            CallResponse.Builder()
                .setDisallowCall(false)
                .build(),
        )
    }

    private fun blockCall(
        details: Call.Details,
        reason: String,
        callerName: String?,
        normalizedNumber: String,
        prefs: SharedPreferences,
    ) {
        val displayName = callerName.takeUnless { it.isNullOrBlank() } ?: getString(R.string.caller_private)
        val mode = SpamConfig.getBlockMode(prefs)
        val hangupDelayMs = SpamConfig.getHangupDelayMs(prefs)

        if (mode == SpamConfig.MODE_ANSWER_HANGUP &&
            AnswerHangupController.tryArm(applicationContext, hangupDelayMs)
        ) {
            val taggedReason = "$reason:ah"
            CallLogStore.appendBlock(this, taggedReason, normalizedNumber, displayName)
            BlockNotifier.notifyBlocked(this, displayName, taggedReason, normalizedNumber)
            respondToCall(
                details,
                CallResponse.Builder()
                    .setDisallowCall(false)
                    .setSilenceCall(true)
                    .build(),
            )
            return
        }

        if (mode == SpamConfig.MODE_SILENCE) {
            val taggedReason = "$reason:sil"
            CallLogStore.appendBlock(this, taggedReason, normalizedNumber, displayName)
            BlockNotifier.notifyBlocked(this, displayName, taggedReason, normalizedNumber)
            respondToCall(
                details,
                CallResponse.Builder()
                    .setDisallowCall(false)
                    .setSilenceCall(true)
                    .build(),
            )
            return
        }

        CallLogStore.appendBlock(this, reason, normalizedNumber, displayName)
        BlockNotifier.notifyBlocked(this, displayName, reason, normalizedNumber)
        respondToCall(
            details,
            CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipNotification(true)
                .setSkipCallLog(true)
                .build(),
        )
    }

    private fun isContact(rawNumber: String?, normalizedNumber: String): Boolean {
        if (lookupContact(rawNumber)) return true
        if (normalizedNumber.isNotEmpty() && normalizedNumber != rawNumber) {
            return lookupContact(normalizedNumber)
        }
        return false
    }

    private fun lookupContact(phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrEmpty()) return false
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun getCallerId(rawNumber: String, details: Call.Details): String {
        val display = details.callerDisplayName
        return if (display.isNullOrBlank()) rawNumber else display
    }
}
