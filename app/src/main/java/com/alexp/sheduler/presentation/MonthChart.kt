package com.alexp.sheduler.presentation

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.alexp.sheduler.R
import java.time.YearMonth

class MonthChart(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val dp = resources.displayMetrics.density
    private val mint = context.getColor(R.color.mint)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 11 * dp
    }
    private var dailyMinutes = LongArray(31)

    fun show(month: YearMonth, records: List<AttendanceRecord>) {
        dailyMinutes = LongArray(month.lengthOfMonth())
        for (record in records) dailyMinutes[record.date.dayOfMonth - 1] += record.minutes
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val step = (width - 10 * dp) / dailyMinutes.size
        val radius = minOf(4 * dp, step * 0.32f)
        val bottom = height - 23 * dp
        val max = maxOf(480L, dailyMinutes.maxOrNull() ?: 0L)
        for ((index, minutes) in dailyMinutes.withIndex()) {
            val x = 5 * dp + step * (index + 0.5f)
            paint.color = 0x24FFFFFF
            canvas.drawRoundRect(x - radius, 0f, x + radius, bottom, radius, radius, paint)
            if (minutes > 0) {
                val bar = maxOf(radius * 2, bottom * minutes / max)
                paint.color = mint
                canvas.drawRoundRect(x - radius, bottom - bar, x + radius, bottom, radius, radius, paint)
            }
            if (index == 0 || index == 7 || index == 14 || index == 21 || index == dailyMinutes.lastIndex) {
                paint.color = Color.WHITE
                canvas.drawText((index + 1).toString(), x, height - 2 * dp, paint)
            }
        }
    }
}
