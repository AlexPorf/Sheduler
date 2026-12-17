package com.alexp.sheduler

import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.alexp.sheduler.data.AppDatabase
import com.alexp.sheduler.data.AttendanceRecordDbModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AttendanceImportTest {
    @Test
    fun mergeKeepsExistingRowsAndUpdatesMonthlyQueries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.schedulerDao()
            val original = AttendanceRecordDbModel(1, "09:00", "12:00", "2026-03-01")
            val april = original.copy(date = "2026-04-02")
            dao.addAttendanceRecord(original)
            val backup = listOf(original, april)
            assertEquals(1, dao.merge(backup))
            assertEquals(0, dao.merge(backup))
            assertEquals(original, dao.getAttendanceRecord(1))
            val added = dao.getAttendanceRecordListByMonth("04", "2026").first().single()
            assertTrue(added.id != original.id)
            assertEquals(april.copy(id = added.id), added)
            assertEquals(2, dao.getAttendanceRecordList().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun failedInsertRollsBackTheWholeFile() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.schedulerDao()
            val original = AttendanceRecordDbModel(1, "09:00", "12:00", "2026-03-01")
            dao.addAttendanceRecord(original)
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_row BEFORE INSERT ON attendance_records " +
                    "WHEN NEW.date = '2026-03-03' BEGIN SELECT RAISE(ABORT, 'rejected'); END"
            )
            val backup = listOf(original.copy(date = "2026-03-02"), original.copy(date = "2026-03-03"))
            try {
                dao.merge(backup)
                fail("The second insert must fail")
            } catch (_: SQLiteException) {
                assertEquals(listOf(original), dao.getAttendanceRecordList().first())
            }
        } finally {
            db.close()
        }
    }
}
