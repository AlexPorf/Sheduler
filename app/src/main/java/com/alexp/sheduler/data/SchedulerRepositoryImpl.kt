package com.alexp.sheduler.data

import com.alexp.sheduler.domain.SchedulerRepository
import com.alexp.sheduler.presentation.AttendanceRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SchedulerRepositoryImpl @Inject constructor(
    private val mapper: AttendanceRecordsMapper,
    private val dao: SchedulerDao
) : SchedulerRepository {
    override suspend fun addAttendanceRecord(attendanceRecord: AttendanceRecord) =
        dao.addAttendanceRecord(mapper.mapEntityToDbModel(attendanceRecord))

    override suspend fun mergeRecords(records: List<AttendanceRecord>): Int =
        dao.merge(records.map(mapper::mapEntityToDbModel))

    override suspend fun deleteAttendanceRecord(attendanceRecord: AttendanceRecord) =
        dao.deleteAttendanceRecord(attendanceRecord.id)

    override fun getAttendanceRecordList(): Flow<List<AttendanceRecord>> =
        dao.getAttendanceRecordList().map { mapper.mapRecords(it) }

    override suspend fun editAttendanceRecord(attendanceRecord: AttendanceRecord) =
        dao.addAttendanceRecord(mapper.mapEntityToDbModel(attendanceRecord))

    override suspend fun getAttendanceRecord(attendanceRecordId: Int): AttendanceRecord =
        mapper.mapDbModelToEntity(dao.getAttendanceRecord(attendanceRecordId))

    override fun getAttendanceRecordListByMonth(month: String, year: String): Flow<List<AttendanceRecord>> =
        dao.getAttendanceRecordListByMonth(month, year).map { mapper.mapRecords(it) }
}
