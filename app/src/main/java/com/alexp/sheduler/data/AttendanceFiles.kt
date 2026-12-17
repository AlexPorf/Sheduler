package com.alexp.sheduler.data

import android.app.Application
import android.net.Uri
import com.alexp.sheduler.domain.SchedulerRepository
import com.alexp.sheduler.presentation.AttendanceRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

class AttendanceFiles @Inject constructor(
    application: Application,
    private val repository: SchedulerRepository
) {
    private val resolver = application.contentResolver

    suspend fun export(uri: Uri): Int = withContext(Dispatchers.IO) {
        val records = repository.getAttendanceRecordList().first()
        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException()
        stream.bufferedWriter(Charsets.UTF_8).use { AttendanceCsv.write(records, it) }
        records.size
    }

    suspend fun read(uri: Uri): List<AttendanceRecord> = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri) ?: throw IOException()
        stream.bufferedReader(Charsets.UTF_8).use { AttendanceCsv.read(it) }
    }

    suspend fun merge(records: List<AttendanceRecord>): Int = withContext(Dispatchers.IO) {
        repository.mergeRecords(records)
    }
}
