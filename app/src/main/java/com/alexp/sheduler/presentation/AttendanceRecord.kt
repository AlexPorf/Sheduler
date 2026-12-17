package com.alexp.sheduler.presentation

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class AttendanceRecord(
    val timeIn: LocalTime,
    val timeOut: LocalTime,
    val date: LocalDate,
    val id: Int = 0
) {
    val endsNextDay: Boolean get() = timeOut < timeIn

    val minutes: Long
        get() = ChronoUnit.MINUTES.between(timeIn, timeOut) + if (endsNextDay) 1440 else 0
}
