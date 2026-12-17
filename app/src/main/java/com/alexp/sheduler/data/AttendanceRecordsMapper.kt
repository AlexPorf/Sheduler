package com.alexp.sheduler.data

import com.alexp.sheduler.presentation.AttendanceRecord
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

class AttendanceRecordsMapper @Inject constructor() {

    fun mapEntityToDbModel(record: AttendanceRecord) = AttendanceRecordDbModel(
        id = record.id,
        timeIn = record.timeIn.toString(),
        timeOut = record.timeOut.toString(),
        date = record.date.toString()
    )

    fun mapDbModelToEntity(row: AttendanceRecordDbModel) = AttendanceRecord(
        id = row.id,
        timeIn = LocalTime.parse(row.timeIn),
        timeOut = LocalTime.parse(row.timeOut),
        date = LocalDate.parse(row.date)
    )

    fun mapRecords(list: List<AttendanceRecordDbModel>) = list.map(::mapDbModelToEntity)
}
