package com.example.spamblocker.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.spamblocker.MainActivity
import com.example.spamblocker.R
import com.example.spamblocker.data.CallLogStore
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.databinding.FragmentHistoryBinding
import com.example.spamblocker.databinding.SheetCallActionsBinding
import com.example.spamblocker.domain.ReasonFormatter
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * History tab with segmented Blocked/Allowed view, clean RecyclerView cards,
 * and a large-button BottomSheet for safe one-tap actions.
 */
class HistoryFragment : Fragment(), MainActivity.RefreshableTab {

    private var _binding: FragmentHistoryBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: HistoryAdapter
    private var latestSnapshot: CallLogStore.DashboardSnapshot? = null
    private var showingBlocked: Boolean = true

    private val hostActivity: MainActivity?
        get() = activity as? MainActivity

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHistoryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = HistoryAdapter(::showCallActionsSheet)
        binding.recyclerHistory.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerHistory.adapter = adapter

        binding.toolbarHistory.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_clear_history) {
                confirmClearHistory()
                true
            } else {
                false
            }
        }

        binding.toggleHistoryFilter.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            showingBlocked = checkedId == R.id.btnTabBlocked
            renderCurrentFilter()
        }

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
        val appContext = requireContext().applicationContext
        hostActivity?.ioExecutor?.execute {
            val snapshot = CallLogStore.loadSnapshot(appContext)
            activity?.runOnUiThread {
                if (_binding == null || !isAdded) return@runOnUiThread
                latestSnapshot = snapshot
                renderCurrentFilter()
            }
        }
    }

    private fun renderCurrentFilter() {
        val snap = latestSnapshot ?: return
        binding.cardHistoryStats.isVisible = showingBlocked && snap.totalBlocked > 0
        binding.txtTopPrefix.text = getString(R.string.history_top_prefix, snap.topPrefix)
        binding.txtTopNumber.text = getString(R.string.history_top_number, snap.topNumber)

        val records = if (showingBlocked) snap.blockedRecords else snap.allowedRecords
        if (records.isEmpty()) {
            adapter.submitList(emptyList())
            binding.txtEmptyHistory.isVisible = true
            binding.txtEmptyHistory.setText(
                if (showingBlocked) R.string.history_empty_blocked else R.string.history_empty_allowed,
            )
            return
        }

        binding.txtEmptyHistory.isVisible = false
        val counts = records
            .filter { it.number.isNotEmpty() }
            .groupingBy { it.number }
            .eachCount()

        val recentItems = records
            .takeLast(50)
            .asReversed()
            .map { rec ->
                HistoryAdapter.CallRowItem(
                    record = rec,
                    repeatCount = if (rec.number.isEmpty()) 1 else (counts[rec.number] ?: 1),
                    isBlocked = showingBlocked,
                )
            }
        adapter.submitList(recentItems)
    }

    private fun showCallActionsSheet(item: HistoryAdapter.CallRowItem) {
        val number = item.record.number
        if (number.isEmpty()) return

        val dialog = BottomSheetDialog(requireContext())
        val sheet = SheetCallActionsBinding.inflate(layoutInflater)
        sheet.txtSheetNumber.text = number
        sheet.txtSheetDetail.text = "${ReasonFormatter.format(item.record.reason)} · ${item.record.date}"

        val prefs = SpamConfig.prefs(requireContext())

        sheet.btnSheetAllow.setOnClickListener {
            SpamConfig.addWhitelist(prefs, number)
            dialog.dismiss()
            hostActivity?.notifyAllTabsChanged()
            hostActivity?.showSnackbar(getString(R.string.toast_allowed_always, number))
        }

        sheet.btnSheetBlock.setOnClickListener {
            SpamConfig.addBlacklist(prefs, number)
            dialog.dismiss()
            hostActivity?.notifyAllTabsChanged()
            hostActivity?.showSnackbar(getString(R.string.toast_blocked_always, number))
        }

        if (number.length >= 6) {
            val trunk6 = number.substring(0, 6)
            sheet.btnSheetBlockTrunk.isVisible = true
            sheet.btnSheetBlockTrunk.text = getString(R.string.sheet_block_trunk, trunk6)
            sheet.btnSheetBlockTrunk.setOnClickListener {
                SpamConfig.addBlockedTrunk(prefs, trunk6)
                dialog.dismiss()
                hostActivity?.notifyAllTabsChanged()
                hostActivity?.showSnackbar(getString(R.string.toast_trunk_blocked, trunk6))
            }
        }

        dialog.setContentView(sheet.root)
        dialog.show()
    }

    private fun confirmClearHistory() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.history_clear_confirm_title)
            .setMessage(R.string.history_clear_confirm_msg)
            .setPositiveButton(R.string.history_clear) { _, _ ->
                val appContext = requireContext().applicationContext
                hostActivity?.ioExecutor?.execute {
                    CallLogStore.clearAll(appContext)
                    val snap = CallLogStore.loadSnapshot(appContext)
                    activity?.runOnUiThread {
                        if (_binding == null || !isAdded) return@runOnUiThread
                        latestSnapshot = snap
                        renderCurrentFilter()
                        hostActivity?.notifyAllTabsChanged()
                        hostActivity?.showSnackbar(getString(R.string.toast_history_cleared))
                    }
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }
}
