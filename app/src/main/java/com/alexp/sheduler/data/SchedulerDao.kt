package com.alexp.sheduler.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SchedulerDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun addAttendanceRecord(attendanceRecordDbModel: AttendanceRecordDbModel)

    @Query("DELETE FROM attendance_records WHERE id = :attendanceRecordId")
    abstract suspend fun deleteAttendanceRecord(attendanceRecordId: Int)

    @Query("SELECT * FROM attendance_records ORDER BY date, timeIn, id")
    abstract fun getAttendanceRecordList(): Flow<List<AttendanceRecordDbModel>>

    @Query("SELECT * FROM attendance_records WHERE id = :attendanceRecordId LIMIT 1")
    abstract suspend fun getAttendanceRecord(attendanceRecordId: Int): AttendanceRecordDbModel

    @Query("SELECT * FROM attendance_records " +
            "WHERE strftime('%Y-%m', date) = :year || '-' || :month " +
            "ORDER BY date DESC, timeIn DESC, id DESC")
    abstract fun getAttendanceRecordListByMonth(month: String, year: String): Flow<List<AttendanceRecordDbModel>>

    @Query("SELECT * FROM attendance_records")
    protected abstract suspend fun snapshot(): List<AttendanceRecordDbModel>

    @Insert
    protected abstract suspend fun insertAll(records: List<AttendanceRecordDbModel>)

    @Transaction
    open suspend fun merge(records: List<AttendanceRecordDbModel>): Int {
        val additions = recordsToAdd(snapshot(), records)
        if (additions.isNotEmpty()) insertAll(additions)
        return additions.size
    }
}

// Match each saved interval once. This keeps intentional repeats in a backup
// while allowing the same file to be imported again without growing the table.
internal fun recordsToAdd(
    saved: List<AttendanceRecordDbModel>,
    incoming: List<AttendanceRecordDbModel>
): List<AttendanceRecordDbModel> {
    val counts = saved.groupingBy { it.copy(id = 0) }.eachCount().toMutableMap()
    return incoming.mapNotNull { row ->
        val record = row.copy(id = 0)
        val count = counts[record] ?: 0
        if (count == 0) return@mapNotNull record
        counts[record] = count - 1
        null
    }
}
