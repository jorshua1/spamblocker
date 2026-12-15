package com.example.spamblocker.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.spamblocker.MainActivity
import com.example.spamblocker.R
import com.example.spamblocker.data.CallLogStore
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.databinding.FragmentHomeBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Primary senior-friendly Home tab: single clear status hero card, guided missing-permission action,
 * one-tap temporary pause, and three simple blocked-call metrics.
 */
class HomeFragment : Fragment(), MainActivity.RefreshableTab {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var lastTodayBlocked: Int = 0

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (!isAdded) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            hostActivity?.showSnackbar(getString(R.string.toast_role_ok))
        } else {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_role_title)
                .setMessage(R.string.dialog_role_msg)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        renderHeroAndPause()
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (isAdded) renderHeroAndPause()
    }

    private val hostActivity: MainActivity?
        get() = activity as? MainActivity

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnPause15.setOnClickListener { applyPause(15) }
        binding.btnPause30.setOnClickListener { applyPause(30) }
        binding.btnPause60.setOnClickListener { applyPause(60) }
        binding.btnResumeFilter.setOnClickListener { applyPause(0) }
        refreshData()
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun refreshData() {
        if (_binding == null || !isAdded) return
        renderHeroAndPause()
        val appContext = requireContext().applicationContext
        hostActivity?.ioExecutor?.execute {
            val snapshot = CallLogStore.loadSnapshot(appContext)
            activity?.runOnUiThread {
                if (_binding == null || !isAdded) return@runOnUiThread
                lastTodayBlocked = snapshot.blockedToday
                binding.txtMetricToday.text = snapshot.blockedToday.toString()
                binding.txtMetricWeek.text = snapshot.blockedWeek.toString()
                binding.txtMetricMonth.text = snapshot.blockedMonth.toString()
                renderHeroAndPause()
            }
        }
    }

    private fun applyPause(minutes: Int) {
        val prefs = SpamConfig.prefs(requireContext())
        SpamConfig.setPauseMinutes(prefs, minutes)
        renderHeroAndPause()
        val msg = if (minutes > 0) {
            getString(R.string.toast_pause_on, minutes)
        } else {
            getString(R.string.toast_pause_off)
        }
        hostActivity?.showSnackbar(msg)
    }

    private fun renderHeroAndPause() {
        val ctx = context ?: return
        val prefs = SpamConfig.prefs(ctx)
        val health = PermissionHelper.inspect(ctx)
        val missingStep = health.nextMissingStep
        val remPauseMs = SpamConfig.getRemainingPauseMs(prefs)
        val isPaused = remPauseMs > 0L

        binding.rowPauseButtons.isVisible = !isPaused
        binding.btnResumeFilter.isVisible = isPaused

        when {
            missingStep != null -> renderAlertHero(missingStep)
            isPaused -> renderPausedHero(remPauseMs)
            else -> renderActiveHero()
        }
    }

    private fun renderActiveHero() {
        applyHeroColors(R.color.status_ok_container, R.color.status_ok_on_container)
        binding.imgHeroIcon.setImageResource(R.drawable.ic_shield)
        binding.txtHeroTitle.setText(R.string.hero_active_title)
        binding.txtHeroSubtitle.text = getString(R.string.hero_active_subtitle, lastTodayBlocked)
        binding.btnHeroAction.isVisible = false
    }

    private fun renderPausedHero(remPauseMs: Long) {
        val mins = ((remPauseMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        applyHeroColors(R.color.status_pause_container, R.color.status_pause_on_container)
        binding.imgHeroIcon.setImageResource(R.drawable.ic_shield_pause)
        binding.txtHeroTitle.setText(R.string.hero_paused_title)
        binding.txtHeroSubtitle.text = getString(R.string.hero_paused_subtitle, mins)
        binding.btnHeroAction.isVisible = true
        binding.btnHeroAction.setText(R.string.pause_resume)
        binding.btnHeroAction.setOnClickListener { applyPause(0) }
    }

    private fun renderAlertHero(step: PermissionHelper.MissingStep) {
        applyHeroColors(R.color.status_alert_container, R.color.status_alert_on_container)
        binding.imgHeroIcon.setImageResource(R.drawable.ic_shield_alert)
        binding.btnHeroAction.isVisible = true

        when (step) {
            PermissionHelper.MissingStep.CALL_SCREENING_ROLE -> {
                binding.txtHeroTitle.setText(R.string.hero_alert_role_title)
                binding.txtHeroSubtitle.setText(R.string.hero_alert_role_subtitle)
                binding.btnHeroAction.setText(R.string.hero_alert_role_cta)
                binding.btnHeroAction.setOnClickListener {
                    PermissionHelper.createCallScreeningRoleIntent(requireContext())?.let(roleLauncher::launch)
                }
            }
            PermissionHelper.MissingStep.CONTACTS_PERMISSION -> {
                binding.txtHeroTitle.setText(R.string.hero_alert_contacts_title)
                binding.txtHeroSubtitle.setText(R.string.hero_alert_contacts_subtitle)
                binding.btnHeroAction.setText(R.string.hero_alert_contacts_cta)
                binding.btnHeroAction.setOnClickListener {
                    val perms = PermissionHelper.missingRuntimePermissions(requireContext(), includePhonePerms = false)
                    if (perms.isNotEmpty()) permissionLauncher.launch(perms)
                }
            }
            PermissionHelper.MissingStep.PHONE_PERMISSIONS -> {
                binding.txtHeroTitle.setText(R.string.hero_alert_phone_title)
                binding.txtHeroSubtitle.setText(R.string.hero_alert_phone_subtitle)
                binding.btnHeroAction.setText(R.string.hero_alert_phone_cta)
                binding.btnHeroAction.setOnClickListener {
                    val perms = PermissionHelper.missingRuntimePermissions(requireContext(), includePhonePerms = true)
                    if (perms.isNotEmpty()) permissionLauncher.launch(perms)
                }
            }
            PermissionHelper.MissingStep.BATTERY_EXEMPTION -> {
                binding.txtHeroTitle.setText(R.string.hero_alert_battery_title)
                binding.txtHeroSubtitle.setText(R.string.hero_alert_battery_subtitle)
                binding.btnHeroAction.setText(R.string.hero_alert_battery_cta)
                binding.btnHeroAction.setOnClickListener {
                    if (!PermissionHelper.openBatteryOptimizationSettings(requireContext())) {
                        hostActivity?.showSnackbar(getString(R.string.toast_battery_manual))
                    }
                }
            }
        }
    }

    private fun applyHeroColors(bgRes: Int, fgRes: Int) {
        val ctx = requireContext()
        val bg = ContextCompat.getColor(ctx, bgRes)
        val fg = ContextCompat.getColor(ctx, fgRes)
        binding.cardHeroStatus.setCardBackgroundColor(bg)
        binding.imgHeroIcon.imageTintList = ColorStateList.valueOf(fg)
        binding.txtHeroTitle.setTextColor(fg)
        binding.txtHeroSubtitle.setTextColor(fg)
    }
}
