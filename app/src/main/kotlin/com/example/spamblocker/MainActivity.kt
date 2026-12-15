package com.example.spamblocker

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.databinding.ActivityMainBinding
import com.example.spamblocker.ui.HistoryFragment
import com.example.spamblocker.ui.HomeFragment
import com.example.spamblocker.ui.SettingsFragment
import com.google.android.material.snackbar.Snackbar
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Thin Material 3 navigation host coordinating the three top-level tabs:
 * Home (protection status + pause), History, and Settings.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var activeTabId: Int = R.id.nav_home

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SpamConfig.ensureDefaults(SpamConfig.prefs(this))

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        activeTabId = savedInstanceState?.getInt(KEY_ACTIVE_TAB, R.id.nav_home) ?: R.id.nav_home

        if (savedInstanceState == null) {
            showTab(R.id.nav_home)
        }

        binding.bottomNav.selectedItemId = activeTabId
        binding.bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_ACTIVE_TAB, activeTabId)
    }

    override fun onDestroy() {
        super.onDestroy()
        ioExecutor.shutdownNow()
    }

    private fun showTab(itemId: Int) {
        activeTabId = itemId
        val tag = tagFor(itemId)
        val existing = supportFragmentManager.findFragmentByTag(tag)
        val target = existing ?: createFragment(itemId)

        supportFragmentManager.beginTransaction().apply {
            supportFragmentManager.fragments.forEach { fragment ->
                if (fragment !== target && fragment.isVisible) {
                    hide(fragment)
                }
            }
            if (existing == null) {
                add(R.id.fragmentContainer, target, tag)
            } else {
                show(target)
            }
        }.commit()

        (target as? RefreshableTab)?.refreshData()
    }

    fun showSnackbar(message: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        val bar = Snackbar.make(binding.mainRoot, message, Snackbar.LENGTH_LONG)
            .setAnchorView(binding.bottomNav)
        if (actionLabel != null && action != null) {
            bar.setAction(actionLabel) { action() }
        }
        bar.show()
    }

    fun notifyAllTabsChanged() {
        supportFragmentManager.fragments.forEach { fragment ->
            (fragment as? RefreshableTab)?.refreshData()
        }
    }

    private fun tagFor(itemId: Int): String = when (itemId) {
        R.id.nav_history -> "tab_history"
        R.id.nav_settings -> "tab_settings"
        else -> "tab_home"
    }

    private fun createFragment(itemId: Int): Fragment = when (itemId) {
        R.id.nav_history -> HistoryFragment()
        R.id.nav_settings -> SettingsFragment()
        else -> HomeFragment()
    }

    interface RefreshableTab {
        fun refreshData()
    }

    companion object {
        private const val KEY_ACTIVE_TAB = "active_tab"
    }
}
