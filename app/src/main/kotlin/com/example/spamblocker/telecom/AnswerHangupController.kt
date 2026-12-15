package com.example.spamblocker.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import com.example.spamblocker.data.SpamConfig

/**
 * Handles the optional "answer and immediately hang up" anti-voicemail strategy.
 * Only activates when ANSWER_PHONE_CALLS + READ_PHONE_STATE are granted AND no other call is active.
 */
object AnswerHangupController {
    private const val TAG = "SpamBlocker.AnswerHangup"
    private const val HARD_TIMEOUT_MS = 6_000L

    private var currentSession: ActiveSession? = null

    fun hasRequiredPermissions(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED &&
            context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    /**
     * Arms a short-lived listener to accept and hang up the incoming screened call.
     * Returns false if permissions are missing or the user is already in a call (caller falls back to reject).
     */
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    @Synchronized
    fun tryArm(context: Context, hangupDelayMs: Int): Boolean {
        val appContext = context.applicationContext
        if (!hasRequiredPermissions(appContext)) {
            Log.w(TAG, "Fallback to reject: missing ANSWER_PHONE_CALLS or READ_PHONE_STATE")
            return false
        }
        val tm = appContext.getSystemService(TelephonyManager::class.java)
        val telecom = appContext.getSystemService(TelecomManager::class.java)
        if (tm == null || telecom == null) {
            Log.w(TAG, "Fallback to reject: telephony/telecom service unavailable")
            return false
        }

        val currentState = try {
            tm.callState
        } catch (e: SecurityException) {
            Log.w(TAG, "Fallback to reject: security exception checking call state", e)
            return false
        }
        if (currentState != TelephonyManager.CALL_STATE_IDLE) {
            Log.w(TAG, "Fallback to reject: device not idle (state=$currentState)")
            return false
        }

        currentSession?.cleanup("superseded")
        currentSession = null

        val session = ActiveSession(appContext, tm, telecom, SpamConfig.clampHangupDelay(hangupDelayMs))
        if (!session.start()) return false
        currentSession = session
        return true
    }

    private class ActiveSession(
        private val context: Context,
        private val telephonyManager: TelephonyManager,
        private val telecomManager: TelecomManager,
        private val hangupDelayMs: Int,
    ) {
        private val handler = Handler(Looper.getMainLooper())
        private var callback: CallStateWatcher? = null
        private var finished = false
        private var acceptAttempted = false
        private var hangupScheduled = false

        fun start(): Boolean {
            val watcher = CallStateWatcher()
            callback = watcher
            try {
                telephonyManager.registerTelephonyCallback(context.mainExecutor, watcher)
            } catch (e: Exception) {
                Log.w(TAG, "Fallback to reject: failed to register TelephonyCallback", e)
                return false
            }

            handler.postDelayed({ cleanup("timeout") }, HARD_TIMEOUT_MS)
            handler.postDelayed(::probeRingingState, 200L)
            handler.postDelayed(::probeRingingState, 500L)

            Log.i(TAG, "Armed answer_hangup (delayMs=$hangupDelayMs)")
            return true
        }

        @Suppress("DEPRECATION")
        @SuppressLint("MissingPermission")
        private fun probeRingingState() {
            if (finished || acceptAttempted) return
            try {
                if (telephonyManager.callState == TelephonyManager.CALL_STATE_RINGING) {
                    attemptAccept()
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Security error while probing call state", e)
                cleanup("probe_security_error")
            }
        }

        @Suppress("DEPRECATION")
        @SuppressLint("MissingPermission")
        private fun attemptAccept() {
            if (finished || acceptAttempted) return
            acceptAttempted = true
            try {
                Log.i(TAG, "Accepting ringing call")
                telecomManager.acceptRingingCall()
            } catch (e: Exception) {
                Log.w(TAG, "acceptRingingCall failed", e)
                cleanup("accept_failed")
            }
        }

        private fun scheduleHangup() {
            if (finished || hangupScheduled) return
            hangupScheduled = true
            handler.postDelayed({
                if (finished) return@postDelayed
                if (attemptEndCall("primary")) {
                    handler.postDelayed({ cleanup("ended") }, 300L)
                } else {
                    handler.postDelayed({
                        if (!finished) {
                            attemptEndCall("retry")
                            cleanup("retry_done")
                        }
                    }, 250L)
                }
            }, hangupDelayMs.toLong())
        }

        @Suppress("DEPRECATION")
        @SuppressLint("MissingPermission")
        private fun attemptEndCall(phase: String): Boolean = try {
            val result = telecomManager.endCall()
            Log.i(TAG, "endCall($phase) -> $result")
            result
        } catch (e: Exception) {
            Log.w(TAG, "endCall($phase) failed", e)
            false
        }

        @Synchronized
        fun cleanup(reason: String) {
            if (finished) return
            finished = true
            handler.removeCallbacksAndMessages(null)
            callback?.let {
                try {
                    telephonyManager.unregisterTelephonyCallback(it)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to unregister TelephonyCallback", e)
                }
                callback = null
            }
            Log.i(TAG, "Cleaned up session ($reason)")
            synchronized(AnswerHangupController) {
                if (currentSession === this) {
                    currentSession = null
                }
            }
        }

        private inner class CallStateWatcher : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                if (finished) return
                Log.i(TAG, "Call state -> $state")
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> attemptAccept()
                    TelephonyManager.CALL_STATE_OFFHOOK -> if (acceptAttempted) scheduleHangup()
                    TelephonyManager.CALL_STATE_IDLE -> if (acceptAttempted) cleanup("idle_after_accept")
                }
            }
        }
    }
}
