package com.example.spamblocker

import android.app.Application
import com.google.android.material.color.DynamicColors

/**
 * Application entry point applying Material 3 Dynamic Colors when supported (Android 12+).
 */
class SpamBlockerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
