package com.alexp.sheduler

import com.alexp.sheduler.data.AttendanceCsv
import com.alexp.sheduler.data.AttendanceRecordDbModel
import com.alexp.sheduler.data.AttendanceRecordsMapper
import com.alexp.sheduler.data.recordsToAdd
import com.alexp.sheduler.presentation.AttendanceRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.StringWriter
import java.time.LocalDate
import java.time.LocalTime

class AttendanceCsvTest {
    private val morning = AttendanceRecord(LocalTime.of(9, 5), LocalTime.of(17, 30), LocalDate.of(2024, 2, 29))
    private val night = AttendanceRecord(LocalTime.of(22, 30), LocalTime.of(6, 15), LocalDate.of(2025, 1, 31))

    @Test
    fun roundTripAcrossMonthsOmitsLocalIds() {
        val records = listOf(morning.copy(id = 7), night.copy(id = 29))
        val output = StringWriter()
        AttendanceCsv.write(records, output)
        assertEquals(
            "date,timeIn,timeOut\r\n2024-02-29,09:05,17:30\r\n2025-01-31,22:30,06:15\r\n",
            output.toString()
        )
        assertEquals(listOf(morning, night), AttendanceCsv.read(output.toString().reader()))
    }

    @Test
    fun acceptsSpreadsheetQuotesBomAndSemicolons() {
        val csv = "\uFEFF\"date\";timeIn;timeOut\n\n2024-02-29;\"09:05\";17:30"
        assertEquals(listOf(morning), AttendanceCsv.read(csv.reader()))
    }

    @Test
    fun rejectsInvalidHeaderOrAnyMalformedRow() {
        val error = assertThrows(AttendanceCsv.InvalidRow::class.java) {
            AttendanceCsv.read("timeIn,date,timeOut".reader())
        }
        assertEquals(1, error.line)
        for (invalid in listOf(
            "2025-02-29,09:05,17:30",
            "2025-01-31,24:00,17:30",
            "2025-01-31,08:60,17:30",
            "2025-01-31,8:15,17:30",
            "2025-01-31,08:15",
            "2025-01-31,08:15,17:30,123"
        )) {
            val csv = "date,timeIn,timeOut\n2024-02-29,09:05,17:30\n$invalid"
            val rowError = assertThrows(AttendanceCsv.InvalidRow::class.java) {
                AttendanceCsv.read(csv.reader())
            }
            assertEquals(3, rowError.line)
        }
    }

    @Test
    fun headerOnlyIsAnEmptyExport() {
        val output = StringWriter()
        AttendanceCsv.write(emptyList(), output)
        assertEquals(emptyList<AttendanceRecord>(), AttendanceCsv.read(output.toString().reader()))
    }

    @Test
    fun existingRoomRowsKeepTheirFormatAndId() {
        val row = AttendanceRecordDbModel(37, "09:05", "17:30", "2024-02-29")
        val mapper = AttendanceRecordsMapper()
        assertEquals(morning.copy(id = 37), mapper.mapDbModelToEntity(row))
        assertEquals(row, mapper.mapEntityToDbModel(morning.copy(id = 37)))
    }

    @Test
    fun repeatedImportsPreserveTheNumberOfIdenticalIntervals() {
        val row = AttendanceRecordDbModel(5, "09:05", "17:30", "2024-02-29")
        val second = row.copy(timeIn = "18:00", timeOut = "20:00")
        val incoming = listOf(row, row, second)
        val missing = recordsToAdd(listOf(row), incoming)
        assertEquals(listOf(row.copy(id = 0), second.copy(id = 0)), missing)
        assertEquals(emptyList<AttendanceRecordDbModel>(), recordsToAdd(listOf(row) + missing, incoming))
    }

    @Test
    fun durationHandlesMinutesMidnightAndIdenticalTimes() {
        assertEquals(505L, morning.minutes)
        assertEquals(465L, night.minutes)
        assertEquals(0L, morning.copy(timeOut = morning.timeIn).minutes)
    }
}
