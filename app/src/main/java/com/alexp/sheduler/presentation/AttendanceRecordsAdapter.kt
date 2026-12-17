package com.alexp.sheduler.presentation

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.ListAdapter
import com.alexp.sheduler.R
import com.alexp.sheduler.databinding.ListItemBinding
import java.time.format.DateTimeFormatter
import java.util.Locale

class AttendanceRecordsAdapter(private val onClick: (AttendanceRecord) -> Unit) :
    ListAdapter<AttendanceRecord, AttendanceRecordsAdapterViewHolder>(AttendanceRecordDiffCallback()) {

    private val shortMonth = DateTimeFormatter.ofPattern("MMM", Locale("ru"))
    private val dayName = DateTimeFormatter.ofPattern("EEEE", Locale("ru"))

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AttendanceRecordsAdapterViewHolder {
        val binding = ListItemBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AttendanceRecordsAdapterViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AttendanceRecordsAdapterViewHolder, position: Int) {
        val record = getItem(position)
        with(holder.binding) {
            day.text = record.date.dayOfMonth.toString()
            month.text = record.date.format(shortMonth).trimEnd('.')
            weekday.text = record.date.format(dayName).replaceFirstChar { it.uppercase() }
            val range = if (record.endsNextDay) R.string.time_range_overnight else R.string.time_range
            interval.text = root.context.getString(range, record.timeIn, record.timeOut)
            duration.text = root.context.formatDuration(record.minutes)
            root.setOnClickListener { onClick(record) }
        }
    }
}
