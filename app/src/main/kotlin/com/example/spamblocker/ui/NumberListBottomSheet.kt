package com.example.spamblocker.ui

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.spamblocker.MainActivity
import com.example.spamblocker.R
import com.example.spamblocker.data.SpamConfig
import com.example.spamblocker.databinding.ItemManagedNumberBinding
import com.example.spamblocker.databinding.SheetNumberListBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

/**
 * Reusable Material 3 BottomSheet for adding/removing numbers in Whitelist, Blacklist, or Blocked Trunks,
 * with instant Snackbar Undo on accidental deletion.
 */
class NumberListBottomSheet : BottomSheetDialogFragment() {

    private var _binding: SheetNumberListBinding? = null
    private val binding get() = _binding!!

    private lateinit var prefKey: String
    private var onListChanged: (() -> Unit)? = null

    private val isTrunkList: Boolean
        get() = prefKey == SpamConfig.KEY_BLOCKED_TRUNKS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefKey = requireArguments().getString(ARG_PREF_KEY, SpamConfig.KEY_BLACKLIST)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = SheetNumberListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.txtListSheetTitle.setText(
            when (prefKey) {
                SpamConfig.KEY_WHITELIST -> R.string.list_whitelist_title
                SpamConfig.KEY_BLOCKED_TRUNKS -> R.string.list_trunks_title
                else -> R.string.list_blacklist_title
            },
        )
        binding.inputLayoutEntry.hint = getString(
            if (isTrunkList) R.string.list_hint_trunk else R.string.list_hint_number,
        )
        binding.editListEntry.inputType =
            if (isTrunkList) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_PHONE

        binding.recyclerManagedNumbers.layoutManager = LinearLayoutManager(requireContext())
        binding.btnAddEntry.setOnClickListener { addCurrentInput() }

        reloadList()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun addCurrentInput() {
        val raw = binding.editListEntry.text?.toString()?.trim().orEmpty()
        val prefs = SpamConfig.prefs(requireContext())
        val added = when (prefKey) {
            SpamConfig.KEY_WHITELIST -> SpamConfig.addWhitelist(prefs, raw)
            SpamConfig.KEY_BLOCKED_TRUNKS -> SpamConfig.addBlockedTrunk(prefs, raw)
            else -> SpamConfig.addBlacklist(prefs, raw)
        }

        if (added == null) {
            binding.inputLayoutEntry.error = getString(
                if (isTrunkList) R.string.toast_invalid_trunk else R.string.toast_invalid_number,
            )
            return
        }

        binding.inputLayoutEntry.error = null
        binding.editListEntry.setText("")
        reloadList()
        onListChanged?.invoke()
    }

    private fun removeEntry(value: String) {
        val prefs = SpamConfig.prefs(requireContext())
        when (prefKey) {
            SpamConfig.KEY_WHITELIST -> SpamConfig.removeWhitelist(prefs, value)
            SpamConfig.KEY_BLOCKED_TRUNKS -> SpamConfig.removeBlockedTrunk(prefs, value)
            else -> SpamConfig.removeBlacklist(prefs, value)
        }
        reloadList()
        onListChanged?.invoke()

        val label = if (isTrunkList) "$value*" else value
        (activity as? MainActivity)?.showSnackbar(
            message = getString(R.string.toast_removed, label),
            actionLabel = getString(R.string.action_undo),
        ) {
            when (prefKey) {
                SpamConfig.KEY_WHITELIST -> SpamConfig.addWhitelist(prefs, value)
                SpamConfig.KEY_BLOCKED_TRUNKS -> SpamConfig.addBlockedTrunk(prefs, value)
                else -> SpamConfig.addBlacklist(prefs, value)
            }
            if (_binding != null && isAdded) reloadList()
            onListChanged?.invoke()
        }
    }

    private fun reloadList() {
        val items = SpamConfig.getStringSetCopy(SpamConfig.prefs(requireContext()), prefKey).sorted()
        binding.txtListEmpty.isVisible = items.isEmpty()
        binding.recyclerManagedNumbers.isVisible = items.isNotEmpty()
        binding.recyclerManagedNumbers.adapter = ManagedNumberAdapter(items, isTrunkList, ::removeEntry)
    }

    private class ManagedNumberAdapter(
        private val items: List<String>,
        private val isTrunk: Boolean,
        private val onDelete: (String) -> Unit,
    ) : RecyclerView.Adapter<ManagedNumberAdapter.VH>() {

        class VH(val binding: ItemManagedNumberBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemManagedNumberBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val value = items[position]
            holder.binding.txtManagedValue.text = if (isTrunk) "$value*" else value
            holder.binding.btnRemoveEntry.setOnClickListener { onDelete(value) }
        }

        override fun getItemCount(): Int = items.size
    }

    companion object {
        private const val ARG_PREF_KEY = "pref_key"

        fun newInstance(prefKey: String, onChanged: () -> Unit): NumberListBottomSheet =
            NumberListBottomSheet().apply {
                arguments = bundleOf(ARG_PREF_KEY to prefKey)
                onListChanged = onChanged
            }
    }
}
