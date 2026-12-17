package com.alexp.sheduler

import com.alexp.sheduler.presentation.AttendanceRecord
import com.alexp.sheduler.presentation.MonthRecords
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime
import java.time.YearMonth

class MonthRecordsTest {
    private val month = YearMonth.of(2026, 12)
    private val morning = AttendanceRecord(LocalTime.of(9, 0), LocalTime.NOON, month.atDay(4))

    @Test
    fun emptyMonthHasNoWorkdays() {
        assertEquals(0, MonthRecords(month, emptyList()).workdayCount)
    }

    @Test
    fun countsEachMarkedDateOnceIncludingWeekends() {
        val afternoon = morning.copy(timeIn = LocalTime.of(13, 0), timeOut = LocalTime.of(18, 0))
        val saturday = morning.copy(date = month.atDay(5))
        val data = MonthRecords(month, listOf(morning, saturday, afternoon))
        assertEquals(2, data.workdayCount)
        assertEquals(3, data.records.size)
    }

    @Test
    fun overnightShiftCountsOnlyItsStartDate() {
        val night = AttendanceRecord(LocalTime.of(22, 0), LocalTime.of(6, 0), month.atEndOfMonth())
        assertEquals(1, MonthRecords(month, listOf(night)).workdayCount)
    }
}
