package com.alexp.sheduler.presentation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.alexp.sheduler.R
import com.alexp.sheduler.databinding.FragmentAttendanceRecordBinding
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

class AttendanceRecordFragment : Fragment(R.layout.fragment_attendance_record) {
    @Inject lateinit var viewModelFactory: ViewModelFactory
    private lateinit var viewModel: AttendanceRecordViewModel
    private val dateFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru"))

    override fun onAttach(context: Context) {
        super.onAttach(context)
        (requireActivity().application as AttendanceApplication).component.inject(this)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAttendanceRecordBinding.bind(view)
        viewModel = ViewModelProvider(this, viewModelFactory)[AttendanceRecordViewModel::class.java]
        val id = requireArguments().getInt(AttendanceRecordActivity.RECORD_ID)
        val initialDate = requireArguments().getString(AttendanceRecordActivity.INITIAL_DATE)
        viewModel.initialize(id, initialDate?.let { LocalDate.parse(it) } ?: LocalDate.now())

        binding.title.setText(if (id == 0) R.string.new_record else R.string.edit_record)
        binding.backButton.setOnClickListener { requireActivity().finish() }
        binding.btnSave.setOnClickListener { viewModel.save() }

        viewModel.record.observe(viewLifecycleOwner) { record ->
            binding.date.text = record.date.format(dateFormat)
            binding.timeIn.text = record.timeIn.toString()
            binding.timeOut.text = record.timeOut.toString()
            binding.duration.text = requireContext().formatDuration(record.minutes)
            binding.nextDay.isVisible = record.endsNextDay
            binding.dateField.setOnClickListener { pickDate(record.date) }
            binding.timeInField.setOnClickListener { pickTime(record.timeIn, true) }
            binding.timeOutField.setOnClickListener { pickTime(record.timeOut, false) }
            binding.btnSave.isEnabled = true
        }
        viewModel.savedDate.observe(viewLifecycleOwner) { date ->
            val result = Intent().putExtra(AttendanceRecordActivity.SAVED_DATE, date.toString())
            requireActivity().setResult(Activity.RESULT_OK, result)
            requireActivity().finish()
        }

        // Reconnect callbacks if Android restored an open picker after rotation.
        childFragmentManager.fragments.forEach { picker ->
            when (picker) {
                is MaterialTimePicker -> observeTime(picker, picker.tag == START)
                is MaterialDatePicker<*> -> observeDate(picker)
                else -> Unit
            }
        }
    }

    private fun pickDate(date: LocalDate) {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.date)
            .setSelection(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .build()
        observeDate(picker)
        picker.show(childFragmentManager, "date")
    }

    private fun <T> observeDate(picker: MaterialDatePicker<T>) {
        picker.addOnPositiveButtonClickListener { value ->
            if (value is Long) {
                viewModel.setDate(Instant.ofEpochMilli(value).atZone(ZoneOffset.UTC).toLocalDate())
            }
        }
    }

    private fun pickTime(time: LocalTime, start: Boolean) {
        val picker = MaterialTimePicker.Builder()
            .setTitleText(if (start) R.string.time_in else R.string.time_out)
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(time.hour)
            .setMinute(time.minute)
            .build()
        observeTime(picker, start)
        picker.show(childFragmentManager, if (start) START else "end")
    }

    private fun observeTime(picker: MaterialTimePicker, start: Boolean) {
        picker.addOnPositiveButtonClickListener {
            viewModel.setTime(LocalTime.of(picker.hour, picker.minute), start)
        }
    }

    private companion object {
        const val START = "start"
    }
}
