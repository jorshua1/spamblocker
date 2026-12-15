package com.example.spamblocker.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.telecom.AnswerHangupController

/**
 * Evaluates system permissions, call-screening role, and battery optimization state.
 */
object PermissionHelper {

    data class HealthState(
        val roleHeld: Boolean,
        val contactsGranted: Boolean,
        val notificationsGranted: Boolean,
        val batteryExempt: Boolean,
        val phoneGranted: Boolean,
        val needsPhonePerms: Boolean,
    ) {
        val nextMissingStep: MissingStep?
            get() = when {
                !roleHeld -> MissingStep.CALL_SCREENING_ROLE
                !contactsGranted -> MissingStep.CONTACTS_PERMISSION
                needsPhonePerms && !phoneGranted -> MissingStep.PHONE_PERMISSIONS
                !batteryExempt -> MissingStep.BATTERY_EXEMPTION
                else -> null
            }
    }

    enum class MissingStep {
        CALL_SCREENING_ROLE,
        CONTACTS_PERMISSION,
        PHONE_PERMISSIONS,
        BATTERY_EXEMPTION,
    }

    fun inspect(context: Context): HealthState {
        val roleManager = context.getSystemService(RoleManager::class.java)
        val roleHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        val contactsGranted =
            context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        val notifGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val pm = context.getSystemService(PowerManager::class.java)
        val batteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        val mode = SpamConfig.getBlockMode(SpamConfig.prefs(context))
        return HealthState(
            roleHeld = roleHeld,
            contactsGranted = contactsGranted,
            notificationsGranted = notifGranted,
            batteryExempt = batteryExempt,
            phoneGranted = AnswerHangupController.hasRequiredPermissions(context),
            needsPhonePerms = mode == SpamConfig.MODE_ANSWER_HANGUP,
        )
    }

    fun createCallScreeningRoleIntent(context: Context): Intent? =
        context.getSystemService(RoleManager::class.java)
            ?.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)

    fun missingRuntimePermissions(context: Context, includePhonePerms: Boolean): Array<String> {
        val needed = mutableListOf<String>()
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            needed += Manifest.permission.READ_CONTACTS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        if (includePhonePerms) {
            if (context.checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
                needed += Manifest.permission.ANSWER_PHONE_CALLS
            }
            if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                needed += Manifest.permission.READ_PHONE_STATE
            }
        }
        return needed.toTypedArray()
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java)
        if (pm?.isIgnoringBatteryOptimizations(context.packageName) == true) {
            return false
        }
        return try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
