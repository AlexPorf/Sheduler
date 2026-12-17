package com.alexp.sheduler.presentation

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.alexp.sheduler.R
import java.time.LocalDate

class AttendanceRecordActivity : AppCompatActivity(R.layout.activity_atten_dance_record) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            val fragment = AttendanceRecordFragment().apply { arguments = intent.extras }
            supportFragmentManager.beginTransaction()
                .replace(R.id.attendance_record_container, fragment)
                .commit()
        }
    }

    companion object {
        const val RECORD_ID = "record_id"
        const val INITIAL_DATE = "initial_date"
        const val SAVED_DATE = "saved_date"

        fun newIntentAdd(context: Context, date: LocalDate): Intent =
            Intent(context, AttendanceRecordActivity::class.java).putExtra(INITIAL_DATE, date.toString())

        fun newIntentEdit(context: Context, recordId: Int): Intent =
            Intent(context, AttendanceRecordActivity::class.java).putExtra(RECORD_ID, recordId)
    }
}
