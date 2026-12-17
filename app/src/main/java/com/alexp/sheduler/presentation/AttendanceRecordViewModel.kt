package com.alexp.sheduler.presentation

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexp.sheduler.domain.AddRecordUseCase
import com.alexp.sheduler.domain.EditRecordUseCase
import com.alexp.sheduler.domain.GetRecordUseCase
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject

class AttendanceRecordViewModel @Inject constructor(
    private val addRecordUseCase: AddRecordUseCase,
    private val editRecordUseCase: EditRecordUseCase,
    private val getRecordUseCase: GetRecordUseCase
) : ViewModel() {
    private val _record = MutableLiveData<AttendanceRecord>()
    val record: LiveData<AttendanceRecord> = _record
    private val _savedDate = MutableLiveData<LocalDate>()
    val savedDate: LiveData<LocalDate> = _savedDate
    private var initialized = false
    private var saving = false

    fun initialize(recordId: Int, date: LocalDate) {
        if (initialized) return
        initialized = true
        if (recordId == 0) {
            val start = LocalTime.now().truncatedTo(ChronoUnit.MINUTES)
            val end = if (start.hour >= 14) LocalTime.of(23, 59) else start.plusHours(9)
            _record.value = AttendanceRecord(start, end, date)
        } else {
            viewModelScope.launch { _record.value = getRecordUseCase.getAttendanceRecord(recordId) }
        }
    }

    fun setDate(date: LocalDate) {
        _record.value = _record.value?.copy(date = date) ?: return
    }

    fun setTime(time: LocalTime, start: Boolean) {
        val current = _record.value ?: return
        _record.value = if (start) current.copy(timeIn = time) else current.copy(timeOut = time)
    }

    fun save() {
        val current = _record.value ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            if (current.id == 0) addRecordUseCase.addAttendanceRecord(current)
            else editRecordUseCase.editAttendanceRecord(current)
            _savedDate.value = current.date
        }
    }
}
