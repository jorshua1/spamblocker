package com.example.spamblocker.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.spamblocker.R
import com.example.spamblocker.data.CallLogStore
import com.example.spamblocker.databinding.ItemCallRecordBinding
import com.example.spamblocker.domain.ReasonFormatter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

class HistoryAdapter(
    private val onItemClick: (CallRowItem) -> Unit,
) : ListAdapter<HistoryAdapter.CallRowItem, HistoryAdapter.ViewHolder>(DIFF) {

    data class CallRowItem(
        val record: CallLogStore.CallRecord,
        val repeatCount: Int,
        val isBlocked: Boolean,
    )

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemCallRecordBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding, onItemClick)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class ViewHolder(
        private val binding: ItemCallRecordBinding,
        private val onItemClick: (CallRowItem) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: CallRowItem) {
            val ctx = binding.root.context
            val rec = item.record
            val displayNumber = rec.number.ifEmpty { ctx.getString(R.string.caller_private) }
            binding.txtCallNumber.text = displayNumber

            val niceDate = formatFriendlyDate(rec.date)
            binding.txtCallMeta.text = if (rec.name.isNotEmpty() && rec.name != displayNumber) {
                "${rec.name} · $niceDate"
            } else {
                niceDate
            }

            binding.txtReasonBadge.text = ReasonFormatter.format(rec.reason)
            val bgColor = ContextCompat.getColor(
                ctx,
                if (item.isBlocked) R.color.chip_blocked_bg else R.color.chip_allowed_bg,
            )
            val textColor = ContextCompat.getColor(
                ctx,
                if (item.isBlocked) R.color.chip_blocked_text else R.color.chip_allowed_text,
            )
            binding.txtReasonBadge.setBackgroundColor(bgColor)
            binding.txtReasonBadge.setTextColor(textColor)

            binding.txtRepeatBadge.isVisible = item.repeatCount >= 2
            if (item.repeatCount >= 2) {
                binding.txtRepeatBadge.text = ctx.getString(R.string.history_repeated, item.repeatCount)
            }

            binding.root.setOnClickListener { onItemClick(item) }
        }
    }

    companion object {
        private val RAW_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        private val DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM · HH:mm", Locale.getDefault())

        private fun formatFriendlyDate(raw: String): String {
            val dt = try {
                LocalDateTime.parse(raw, RAW_FMT)
            } catch (_: DateTimeParseException) {
                return raw
            }
            val today = LocalDate.now()
            return when (dt.toLocalDate()) {
                today -> "Hoy, ${dt.format(TIME_FMT)}"
                today.minusDays(1) -> "Ayer, ${dt.format(TIME_FMT)}"
                else -> dt.format(DATE_TIME_FMT)
            }
        }

        private val DIFF = object : DiffUtil.ItemCallback<CallRowItem>() {
            override fun areItemsTheSame(oldItem: CallRowItem, newItem: CallRowItem): Boolean =
                oldItem.record == newItem.record && oldItem.isBlocked == newItem.isBlocked

            override fun areContentsTheSame(oldItem: CallRowItem, newItem: CallRowItem): Boolean =
                oldItem == newItem
        }
    }
}
