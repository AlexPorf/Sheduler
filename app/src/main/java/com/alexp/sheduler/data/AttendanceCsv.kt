package com.alexp.sheduler.data

import com.alexp.sheduler.presentation.AttendanceRecord
import java.io.Reader
import java.io.Writer
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

object AttendanceCsv {
    class InvalidRow(val line: Int) : IllegalArgumentException("Invalid CSV line $line")

    private val columns = listOf("date", "timeIn", "timeOut")
    private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    private val timePattern = Regex("[0-9]{2}:[0-9]{2}")

    fun write(records: List<AttendanceRecord>, writer: Writer) {
        writer.write(columns.joinToString(",") + "\r\n")
        for (record in records) {
            writer.write("${record.date},${record.timeIn},${record.timeOut}\r\n")
        }
    }

    fun read(reader: Reader): List<AttendanceRecord> {
        val lines = reader.buffered().lineSequence().iterator()
        if (!lines.hasNext()) throw InvalidRow(1)
        val header = lines.next().removePrefix("\uFEFF")
        val separator = if (';' in header) ';' else ','
        if (fields(header, separator) != columns) throw InvalidRow(1)

        val records = mutableListOf<AttendanceRecord>()
        var number = 1
        for (line in lines) {
            number++
            if (line.isBlank()) continue
            val row = fields(line, separator)
            if (row.size != 3 || !datePattern.matches(row[0]) ||
                !timePattern.matches(row[1]) || !timePattern.matches(row[2])
            ) throw InvalidRow(number)

            try {
                val date = LocalDate.parse(row[0])
                if (date.year == 0) throw InvalidRow(number)
                records += AttendanceRecord(LocalTime.parse(row[1]), LocalTime.parse(row[2]), date)
            } catch (_: DateTimeParseException) {
                throw InvalidRow(number)
            }
        }
        return records
    }

    // These three fields cannot contain embedded quotes, delimiters or newlines.
    private fun fields(line: String, separator: Char) =
        line.split(separator, limit = 4).map { it.trim().removeSurrounding("\"") }
}
