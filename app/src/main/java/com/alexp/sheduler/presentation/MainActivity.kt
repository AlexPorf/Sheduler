package com.alexp.sheduler.presentation

import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.alexp.sheduler.R
import com.alexp.sheduler.databinding.ActivityMainBinding
import com.alexp.sheduler.databinding.MonthHeaderBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

internal fun Context.formatDuration(minutes: Long) =
    getString(R.string.duration, minutes / 60, minutes % 60)

class MainActivity : AppCompatActivity() {
    @Inject lateinit var viewModelFactory: ViewModelFactory

    private lateinit var viewModel: MainViewModel
    private lateinit var binding: ActivityMainBinding
    private lateinit var header: MonthHeaderBinding
    private val monthFormat = DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))
    private var previewDialog: AlertDialog? = null
    private val records = AttendanceRecordsAdapter { record ->
        editor.launch(AttendanceRecordActivity.newIntentEdit(this, record.id))
    }

    private val editor = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            val date = it.data?.getStringExtra(AttendanceRecordActivity.SAVED_DATE) ?: return@registerForActivityResult
            viewModel.selectMonth(YearMonth.from(LocalDate.parse(date)))
            binding.recyclerView.scrollToPosition(0)
            showMessage(getString(R.string.saved))
        }
    }

    private val createDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(viewModel::export) }

    private val openDocument = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::previewImport) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as AttendanceApplication).component.inject(this)
        viewModel = ViewModelProvider(this, viewModelFactory)[MainViewModel::class.java]
        binding = ActivityMainBinding.inflate(layoutInflater)
        header = MonthHeaderBinding.inflate(layoutInflater, binding.recyclerView, false)
        setContentView(binding.root)

        binding.recyclerView.adapter = ConcatAdapter(HeaderAdapter(header.root), records)
        setupSwipe()
        binding.addAttendanceRecordButton.setOnClickListener {
            val today = LocalDate.now()
            val month = viewModel.monthRecords.value?.month ?: YearMonth.from(today)
            val date = if (month == YearMonth.from(today)) today else month.atDay(1)
            editor.launch(AttendanceRecordActivity.newIntentAdd(this, date))
        }
        binding.todayButton.setOnClickListener {
            viewModel.selectMonth(YearMonth.now())
            binding.recyclerView.scrollToPosition(0)
        }
        header.buttonNextMonth.setOnClickListener { viewModel.changeMonth(1) }
        header.buttonPreviousMonth.setOnClickListener { viewModel.changeMonth(-1) }
        header.exportButton.setOnClickListener {
            launchPicker { createDocument.launch("Sheduler-${LocalDate.now()}.csv") }
        }
        header.importButton.setOnClickListener {
            launchPicker {
                openDocument.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.monthRecords.collect { it?.let(::showMonth) } }
                launch { viewModel.transfer.collect { showTransfer(it) } }
            }
        }
    }

    private fun showMonth(data: MonthRecords) {
        header.textCurrentMonth.text = data.month.format(monthFormat).replaceFirstChar { it.uppercase() }
        val total = formatDuration(data.records.sumOf { it.minutes })
        header.totalDuration.text = total
        header.totalDuration.contentDescription = getString(R.string.month_total, total)
        header.workdayCount.text = getString(R.string.workday_count, data.workdayCount)
        header.monthChart.show(data.month, data.records)
        header.recordsHeading.isVisible = data.records.isNotEmpty()
        header.recordCount.text = data.records.size.toString()
        header.emptyState.isVisible = data.records.isEmpty()
        records.submitList(data.records)
    }

    private fun launchPicker(launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            showMessage(getString(R.string.no_picker))
        }
    }

    private fun showTransfer(state: TransferState) {
        header.transferProgress.isInvisible = state != TransferState.Working
        header.exportButton.isEnabled = state == TransferState.Idle
        header.importButton.isEnabled = state == TransferState.Idle
        when (state) {
            is TransferState.Preview -> {
                if (previewDialog?.isShowing == true) return
                val dates = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale("ru"))
                val first = state.firstDate.format(dates)
                val period = if (state.firstDate == state.lastDate) {
                    first
                } else {
                    getString(R.string.date_range, first, state.lastDate.format(dates))
                }
                previewDialog = MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.import_title)
                    .setMessage(getString(R.string.import_preview, state.records.size, period))
                    .setPositiveButton(R.string.import_confirm) { _, _ -> viewModel.confirmImport() }
                    .setNegativeButton(R.string.cancel) { _, _ -> viewModel.dismissTransfer() }
                    .setOnCancelListener { viewModel.dismissTransfer() }
                    .show()
            }
            is TransferState.Message -> {
                showMessage(getString(state.text, *state.args), state.targetMonth)
                viewModel.dismissTransfer()
            }
            else -> Unit
        }
    }

    private fun showMessage(message: String, targetMonth: YearMonth? = null) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
            .setAnchorView(binding.addAttendanceRecordButton)
            .setTextMaxLines(4)
        if (targetMonth != null) {
            snackbar.setAction(R.string.show_month) {
                viewModel.selectMonth(targetMonth)
                binding.recyclerView.scrollToPosition(0)
            }
        }
        snackbar.show()
    }

    private fun setupSwipe() {
        val callback = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun getSwipeDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
                if (viewHolder.bindingAdapter === records) super.getSwipeDirs(recyclerView, viewHolder) else 0

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ) = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                val record = records.currentList.getOrNull(position) ?: return
                records.notifyItemChanged(position)
                val date = record.date.format(DateTimeFormatter.ofPattern("d MMMM", Locale("ru")))
                MaterialAlertDialogBuilder(this@MainActivity)
                    .setTitle(getString(R.string.delete_record, date))
                    .setMessage(getString(R.string.time_range, record.timeIn, record.timeOut))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.delete) { _, _ -> viewModel.deleteAttendanceRecord(record) }
                    .show()
            }
        }
        ItemTouchHelper(callback).attachToRecyclerView(binding.recyclerView)
    }

    override fun onDestroy() {
        previewDialog?.dismiss()
        super.onDestroy()
    }

    // The summary and actions scroll with the list, even on a short landscape screen.
    private class HeaderAdapter(private val header: View) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = 1
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            object : RecyclerView.ViewHolder(header) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
    }
}
