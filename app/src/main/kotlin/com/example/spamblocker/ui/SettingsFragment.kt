package com.example.spamblocker.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.spamblocker.MainActivity
import com.example.spamblocker.R
import com.example.spamblocker.data.ConfigBackup
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.databinding.FragmentSettingsBinding
import com.example.spamblocker.telecom.AnswerHangupController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.nio.charset.StandardCharsets

/**
 * Progressive-disclosure Settings tab:
 * - Level 1 (always visible): plain-Spanish daily switches and managed lists.
 * - Level 2 (collapsed by default): blocking mode, prefixes, STIR/SHAKEN, anomalous,
 *   schedule (with MaterialTimePicker), JSON backup, and manual permissions.
 */
class SettingsFragment : Fragment(), MainActivity.RefreshableTab {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private var bindingUi = false
    private var advancedExpanded = false

    private val hostActivity: MainActivity?
        get() = activity as? MainActivity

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
        hostActivity?.notifyAllTabsChanged()
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (isAdded) hostActivity?.notifyAllTabsChanged()
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) exportConfigToUri(uri)
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importConfigFromUri(uri)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupListeners()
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
        val prefs = SpamConfig.prefs(requireContext())
        val rules = SpamConfig.readRules(prefs)

        bindingUi = true
        binding.switchBlockPrivate.isChecked = rules.blockPrivate
        binding.switchBlockNonContacts.isChecked = rules.blockNonContacts
        binding.switchRepeatCaller.isChecked = rules.allowRepeatCaller
        binding.switchNotifications.isChecked = SpamConfig.isNotifyEnabled(prefs)
        binding.switchPrefixBlocking.isChecked = rules.prefixBlockingEnabled
        binding.switchBlockLandlines.isChecked = rules.blockLandlinesEnabled
        binding.switchBlockStirFailed.isChecked = rules.blockStirFailed
        binding.switchBlockAnomalous.isChecked = rules.blockAnomalous
        binding.switchScheduleEnabled.isChecked = rules.schedule.enabled

        when (SpamConfig.getBlockMode(prefs)) {
            SpamConfig.MODE_ANSWER_HANGUP -> binding.radioGroupBlockMode.check(R.id.radioModeAnswerHangup)
            SpamConfig.MODE_SILENCE -> binding.radioGroupBlockMode.check(R.id.radioModeSilence)
            else -> binding.radioGroupBlockMode.check(R.id.radioModeReject)
        }
        bindingUi = false

        updateListCounts()
        updateScheduleViews()
    }

    private fun setupListeners() {
        bindBooleanSwitch(binding.switchBlockPrivate, SpamConfig.KEY_BLOCK_PRIVATE)
        bindBooleanSwitch(binding.switchBlockNonContacts, SpamConfig.KEY_BLOCK_NON_CONTACTS)
        bindBooleanSwitch(binding.switchRepeatCaller, SpamConfig.KEY_ALLOW_REPEAT_CALLER)
        bindBooleanSwitch(binding.switchPrefixBlocking, SpamConfig.KEY_PREFIX_BLOCKING)
        bindBooleanSwitch(binding.switchBlockLandlines, SpamConfig.KEY_BLOCK_LANDLINES)
        bindBooleanSwitch(binding.switchBlockStirFailed, SpamConfig.KEY_BLOCK_STIR_FAILED)
        bindBooleanSwitch(binding.switchBlockAnomalous, SpamConfig.KEY_BLOCK_ANOMALOUS)

        binding.switchNotifications.setOnCheckedChangeListener { _, checked ->
            if (bindingUi) return@setOnCheckedChangeListener
            SpamConfig.prefs(requireContext()).edit().putBoolean(SpamConfig.KEY_NOTIFY, checked).apply()
            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                requireContext().checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
        }

        binding.switchScheduleEnabled.setOnCheckedChangeListener { _, checked ->
            if (bindingUi) return@setOnCheckedChangeListener
            SpamConfig.prefs(requireContext()).edit().putBoolean(SpamConfig.KEY_SCHEDULE_ENABLED, checked).apply()
            updateScheduleViews()
        }

        binding.rowWhitelist.setOnClickListener { openListSheet(SpamConfig.KEY_WHITELIST) }
        binding.rowBlacklist.setOnClickListener { openListSheet(SpamConfig.KEY_BLACKLIST) }
        binding.rowTrunks.setOnClickListener { openListSheet(SpamConfig.KEY_BLOCKED_TRUNKS) }

        binding.headerAdvanced.setOnClickListener {
            advancedExpanded = !advancedExpanded
            binding.containerAdvanced.isVisible = advancedExpanded
            binding.imgAdvancedChevron.animate()
                .rotation(if (advancedExpanded) 180f else 0f)
                .setDuration(180L)
                .start()
        }

        binding.radioGroupBlockMode.setOnCheckedChangeListener { _, checkedId ->
            if (bindingUi) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.radioModeAnswerHangup -> {
                    if (!AnswerHangupController.hasRequiredPermissions(requireContext())) {
                        requestAllPermissions(includePhonePerms = true)
                    }
                    SpamConfig.MODE_ANSWER_HANGUP
                }
                R.id.radioModeSilence -> SpamConfig.MODE_SILENCE
                else -> SpamConfig.MODE_REJECT
            }
            SpamConfig.prefs(requireContext()).edit().putString(SpamConfig.KEY_BLOCK_MODE, mode).apply()
            hostActivity?.notifyAllTabsChanged()
        }

        binding.btnEditMobilePrefixes.setOnClickListener { showEditMobilePrefixesDialog() }
        binding.btnScheduleStart.setOnClickListener { openHourPicker(isStart = true) }
        binding.btnScheduleEnd.setOnClickListener { openHourPicker(isStart = false) }
        binding.btnExportConfig.setOnClickListener { exportLauncher.launch("spamblocker-config.json") }
        binding.btnImportConfig.setOnClickListener { importLauncher.launch(arrayOf("application/json", "*/*")) }

        binding.btnRequestRole.setOnClickListener {
            PermissionHelper.createCallScreeningRoleIntent(requireContext())?.let(roleLauncher::launch)
        }
        binding.btnRequestPermissions.setOnClickListener { requestAllPermissions(includePhonePerms = true) }
        binding.btnBatteryOptimization.setOnClickListener {
            val opened = PermissionHelper.openBatteryOptimizationSettings(requireContext())
            if (!opened) {
                val pm = requireContext().getSystemService(android.os.PowerManager::class.java)
                val msg = if (pm?.isIgnoringBatteryOptimizations(requireContext().packageName) == true) {
                    getString(R.string.toast_battery_ok)
                } else {
                    getString(R.string.toast_battery_manual)
                }
                hostActivity?.showSnackbar(msg)
            }
        }
    }

    private fun bindBooleanSwitch(
        switchView: com.google.android.material.materialswitch.MaterialSwitch,
        key: String,
    ) {
        switchView.setOnCheckedChangeListener { _, checked ->
            if (bindingUi) return@setOnCheckedChangeListener
            SpamConfig.prefs(requireContext()).edit().putBoolean(key, checked).apply()
        }
    }

    private fun openListSheet(prefKey: String) {
        NumberListBottomSheet.newInstance(prefKey) {
            if (_binding != null && isAdded) {
                updateListCounts()
            }
            hostActivity?.notifyAllTabsChanged()
        }.show(childFragmentManager, "list_$prefKey")
    }

    private fun updateListCounts() {
        val prefs = SpamConfig.prefs(requireContext())
        val wl = SpamConfig.getStringSetCopy(prefs, SpamConfig.KEY_WHITELIST).size
        val bl = SpamConfig.getStringSetCopy(prefs, SpamConfig.KEY_BLACKLIST).size
        val tr = SpamConfig.getStringSetCopy(prefs, SpamConfig.KEY_BLOCKED_TRUNKS).size
        binding.txtWhitelistCount.text = getString(R.string.list_whitelist_subtitle, wl)
        binding.txtBlacklistCount.text = getString(R.string.list_blacklist_subtitle, bl)
        binding.txtTrunksCount.text = getString(R.string.list_trunks_subtitle, tr)
    }

    private fun updateScheduleViews() {
        val schedule = SpamConfig.readSchedule(SpamConfig.prefs(requireContext()))
        binding.txtScheduleSummary.text = if (schedule.enabled) {
            getString(R.string.schedule_range_active, schedule.safeStartHour, schedule.safeEndHour)
        } else {
            getString(R.string.schedule_range_inactive, schedule.safeStartHour, schedule.safeEndHour)
        }
        binding.btnScheduleStart.text = getString(R.string.btn_schedule_start, schedule.safeStartHour)
        binding.btnScheduleEnd.text = getString(R.string.btn_schedule_end, schedule.safeEndHour)
    }

    private fun openHourPicker(isStart: Boolean) {
        val schedule = SpamConfig.readSchedule(SpamConfig.prefs(requireContext()))
        val initialHour = if (isStart) schedule.safeStartHour else schedule.safeEndHour
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(initialHour)
            .setMinute(0)
            .setTitleText(if (isStart) R.string.picker_start_title else R.string.picker_end_title)
            .build()

        picker.addOnPositiveButtonClickListener {
            val key = if (isStart) SpamConfig.KEY_SCHEDULE_START_HOUR else SpamConfig.KEY_SCHEDULE_END_HOUR
            SpamConfig.prefs(requireContext()).edit().putInt(key, picker.hour).apply()
            updateScheduleViews()
        }
        picker.show(childFragmentManager, if (isStart) "picker_start" else "picker_end")
    }

    private fun showEditMobilePrefixesDialog() {
        val prefs = SpamConfig.prefs(requireContext())
        val input = EditText(requireContext()).apply {
            setText(prefs.getString(SpamConfig.KEY_PREFIXES, SpamConfig.DEFAULT_PREFIXES))
            setPadding(48, 32, 48, 24)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_mobile_prefixes_title)
            .setView(input)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) {
                    prefs.edit().putString(SpamConfig.KEY_PREFIXES, value).apply()
                    hostActivity?.showSnackbar(getString(R.string.toast_prefixes_saved))
                }
            }
            .setNeutralButton(R.string.action_restore_default) { _, _ ->
                prefs.edit().putString(SpamConfig.KEY_PREFIXES, SpamConfig.DEFAULT_PREFIXES).apply()
                hostActivity?.showSnackbar(getString(R.string.toast_prefixes_restored))
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

    private fun requestAllPermissions(includePhonePerms: Boolean) {
        val needed = PermissionHelper.missingRuntimePermissions(requireContext(), includePhonePerms)
        if (needed.isEmpty()) {
            hostActivity?.showSnackbar(getString(R.string.toast_perms_ok))
            hostActivity?.notifyAllTabsChanged()
            return
        }
        permissionLauncher.launch(needed)
    }

    private fun exportConfigToUri(uri: Uri) {
        val appContext = requireContext().applicationContext
        hostActivity?.ioExecutor?.execute {
            try {
                val json = ConfigBackup.exportJson(SpamConfig.prefs(appContext))
                appContext.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(json.toByteArray(StandardCharsets.UTF_8))
                }
                activity?.runOnUiThread {
                    hostActivity?.showSnackbar(getString(R.string.toast_export_ok))
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    hostActivity?.showSnackbar(getString(R.string.toast_export_err, e.message ?: "error"))
                }
            }
        }
    }

    private fun importConfigFromUri(uri: Uri) {
        val appContext = requireContext().applicationContext
        hostActivity?.ioExecutor?.execute {
            try {
                val json = appContext.contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)
                    ?.use { it.readText() }
                    ?: error("Empty input stream")
                ConfigBackup.importJson(SpamConfig.prefs(appContext), json)
                activity?.runOnUiThread {
                    refreshData()
                    hostActivity?.notifyAllTabsChanged()
                    hostActivity?.showSnackbar(getString(R.string.toast_import_ok))
                }
            } catch (e: Exception) {
                activity?.runOnUiThread {
                    hostActivity?.showSnackbar(getString(R.string.toast_import_err, e.message ?: "error"))
                }
            }
        }
    }
}
