package com.alexp.sheduler.presentation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexp.sheduler.R
import com.alexp.sheduler.data.AttendanceCsv
import com.alexp.sheduler.data.AttendanceFiles
import com.alexp.sheduler.domain.DeleteRecordUseCase
import com.alexp.sheduler.domain.GetRecordsByMonthUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

data class MonthRecords(val month: YearMonth, val records: List<AttendanceRecord>) {
    val workdayCount = records.distinctBy { it.date }.size
}

sealed interface TransferState {
    data object Idle : TransferState
    data object Working : TransferState
    class Preview(val records: List<AttendanceRecord>) : TransferState {
        val firstDate = records.minOf { it.date }
        val lastDate = records.maxOf { it.date }
    }
    class Message(
        @StringRes val text: Int,
        vararg val args: Any,
        val targetMonth: YearMonth? = null
    ) : TransferState
}

class MainViewModel @Inject constructor(
    private val getRecordsByMonthUseCase: GetRecordsByMonthUseCase,
    private val deleteRecordUseCase: DeleteRecordUseCase,
    private val files: AttendanceFiles
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val _monthRecords = MutableStateFlow<MonthRecords?>(null)
    val monthRecords = _monthRecords.asStateFlow()

    private val _transfer = MutableStateFlow<TransferState>(TransferState.Idle)
    val transfer = _transfer.asStateFlow()

    init {
        viewModelScope.launch {
            selectedMonth.collectLatest { month ->
                getRecordsByMonthUseCase.getAttendanceRecordListByMonth(
                    month.monthValue.toString().padStart(2, '0'),
                    month.year.toString().padStart(4, '0')
                ).collect { records ->
                    _monthRecords.value = MonthRecords(month, records)
                }
            }
        }
    }

    fun selectMonth(month: YearMonth) {
        if (month.year in 1..9999) selectedMonth.value = month
    }

    fun changeMonth(delta: Long) = selectMonth(selectedMonth.value.plusMonths(delta))

    fun deleteAttendanceRecord(record: AttendanceRecord) {
        viewModelScope.launch { deleteRecordUseCase.deleteAttendanceRecord(record) }
    }

    fun export(uri: Uri) = transferFile(R.string.export_error) {
        TransferState.Message(R.string.export_success, files.export(uri))
    }

    fun previewImport(uri: Uri) = transferFile(R.string.import_error) {
        val records = files.read(uri)
        if (records.isEmpty()) TransferState.Message(R.string.csv_empty)
        else TransferState.Preview(records)
    }

    fun confirmImport() {
        val preview = _transfer.value as? TransferState.Preview ?: return
        transferFile(R.string.import_error) {
            val added = files.merge(preview.records)
            TransferState.Message(
                R.string.import_success, added, preview.records.size - added,
                targetMonth = YearMonth.from(preview.lastDate)
            )
        }
    }

    fun dismissTransfer() {
        if (_transfer.value != TransferState.Working) _transfer.value = TransferState.Idle
    }

    private fun transferFile(@StringRes error: Int, operation: suspend () -> TransferState) {
        if (_transfer.value == TransferState.Working) return
        _transfer.value = TransferState.Working
        viewModelScope.launch {
            _transfer.value = try {
                operation()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AttendanceCsv.InvalidRow) {
                if (e.line == 1) TransferState.Message(R.string.csv_header_error)
                else TransferState.Message(R.string.csv_row_error, e.line)
            } catch (_: Exception) {
                TransferState.Message(error)
            }
        }
    }
}
