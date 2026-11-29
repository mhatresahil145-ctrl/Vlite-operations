package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProductionReport
import com.example.data.ProductionReportDraft
import com.example.data.ProductionRepository
import com.example.data.ProductionValidation
import com.example.data.ShiftType
import com.example.export.ExportedFileResult
import com.example.export.ReportExportManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ReportsUiState {
    data object Loading : ReportsUiState
    data class Success(val reports: List<ProductionReport>) : ReportsUiState
    data class Error(val message: String) : ReportsUiState
}

enum class DateRangeFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days")
}

data class ProductionSummary(
    val reportCount: Int = 0,
    val totalTarget: Long = 0L,
    val totalProduced: Long = 0L,
    val totalRejected: Long = 0L,
    val totalGood: Long = 0L,
    val totalRuntimeMinutes: Long = 0L,
    val totalDowntimeMinutes: Long = 0L
) {
    val efficiencyPercent: Double
        get() = if (totalTarget > 0L) (totalProduced.toDouble() / totalTarget.toDouble()) * 100.0 else 0.0

    val qualityYieldPercent: Double
        get() = if (totalProduced > 0L) (totalGood.toDouble() / totalProduced.toDouble()) * 100.0 else 100.0
}

data class FilterCriteria(
    val dateRange: DateRangeFilter = DateRangeFilter.ALL,
    val shift: ShiftType? = null,
    val machine: String? = null,
    val query: String = ""
)

data class ExportUiState(
    val isExporting: Boolean = false,
    val lastExportedFile: ExportedFileResult? = null,
    val exportError: String? = null
)

class ProductionViewModel(
    private val repository: ProductionRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _filters = MutableStateFlow(FilterCriteria())
    val filters: StateFlow<FilterCriteria> = _filters.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _exportState = MutableStateFlow(ExportUiState())
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val reportsState: StateFlow<ReportsUiState> = repository.observeReports(currentUserId)
        .map<List<ProductionReport>, ReportsUiState> { ReportsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing production reports", rootError)
            emit(ReportsUiState.Error(rootError.localizedMessage ?: "Failed to load production reports."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ReportsUiState.Loading
        )

    val filteredReports: StateFlow<List<ProductionReport>> = combine(reportsState, _filters) { state, criteria ->
        val all = (state as? ReportsUiState.Success)?.reports.orEmpty()
        applyFilters(all, criteria)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    fun setDateRange(range: DateRangeFilter) {
        _filters.value = _filters.value.copy(dateRange = range)
    }

    fun setShiftFilter(shift: ShiftType?) {
        _filters.value = _filters.value.copy(shift = shift)
    }

    fun setMachineFilter(machine: String?) {
        _filters.value = _filters.value.copy(machine = machine)
    }

    fun setSearchQuery(query: String) {
        _filters.value = _filters.value.copy(query = query)
    }

    fun clearFilters() {
        _filters.value = FilterCriteria()
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearExportError() {
        _exportState.value = _exportState.value.copy(exportError = null)
    }

    fun saveReport(
        editingReportId: String?,
        draft: ProductionReportDraft,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val validationError = ProductionValidation.validate(draft)
        if (validationError != null) {
            onError(validationError)
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val result = if (editingReportId.isNullOrBlank()) {
                repository.createReport(draft).map { Unit }
            } else {
                repository.updateReport(editingReportId, draft)
            }
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _statusMessage.value = if (editingReportId.isNullOrBlank()) {
                        "Shift report logged & synced"
                    } else {
                        "Shift report updated"
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    onError(err.localizedMessage ?: "Failed to save report. Please try again.")
                }
            )
        }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteReport(reportId).fold(
                onSuccess = { _statusMessage.value = "Production report deleted" },
                onFailure = { err ->
                    _statusMessage.value = err.localizedMessage ?: "Unable to delete report"
                }
            )
        }
    }

    fun exportPdf(
        context: Context,
        reports: List<ProductionReport>,
        subtitle: String,
        preparedBy: String
    ) {
        if (reports.isEmpty()) {
            _statusMessage.value = "Add at least one production report before exporting."
            return
        }
        viewModelScope.launch {
            _exportState.value = _exportState.value.copy(isExporting = true, exportError = null)
            val result = ReportExportManager.exportToPdf(context, reports, subtitle, preparedBy)
            result.fold(
                onSuccess = { file ->
                    _exportState.value = ExportUiState(
                        isExporting = false,
                        lastExportedFile = file,
                        exportError = null
                    )
                    _statusMessage.value = "PDF saved to ${file.savedLocationLabel}"
                },
                onFailure = { err ->
                    _exportState.value = _exportState.value.copy(
                        isExporting = false,
                        exportError = err.localizedMessage ?: "PDF export failed"
                    )
                }
            )
        }
    }

    fun exportExcel(
        context: Context,
        reports: List<ProductionReport>,
        subtitle: String,
        preparedBy: String
    ) {
        if (reports.isEmpty()) {
            _statusMessage.value = "Add at least one production report before exporting."
            return
        }
        viewModelScope.launch {
            _exportState.value = _exportState.value.copy(isExporting = true, exportError = null)
            val result = ReportExportManager.exportToExcelXlsx(context, reports, subtitle, preparedBy)
            result.fold(
                onSuccess = { file ->
                    _exportState.value = ExportUiState(
                        isExporting = false,
                        lastExportedFile = file,
                        exportError = null
                    )
                    _statusMessage.value = "Excel saved to ${file.savedLocationLabel}"
                },
                onFailure = { err ->
                    _exportState.value = _exportState.value.copy(
                        isExporting = false,
                        exportError = err.localizedMessage ?: "Excel export failed"
                    )
                }
            )
        }
    }

    companion object {
        private const val TAG = "ProductionVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun applyFilters(
            reports: List<ProductionReport>,
            criteria: FilterCriteria
        ): List<ProductionReport> {
            val cutoffDate = when (criteria.dateRange) {
                DateRangeFilter.ALL -> null
                DateRangeFilter.TODAY -> ProductionValidation.todayIsoDate()
                DateRangeFilter.LAST_7_DAYS -> ProductionValidation.formatOffsetIsoDate(-6)
                DateRangeFilter.LAST_30_DAYS -> ProductionValidation.formatOffsetIsoDate(-29)
            }
            val needle = criteria.query.trim().lowercase()

            return reports.filter { r ->
                val dateOk = when (criteria.dateRange) {
                    DateRangeFilter.ALL -> true
                    DateRangeFilter.TODAY -> r.reportDate == cutoffDate
                    DateRangeFilter.LAST_7_DAYS, DateRangeFilter.LAST_30_DAYS ->
                        cutoffDate == null || r.reportDate >= cutoffDate
                }
                val shiftOk = criteria.shift == null || r.shiftType == criteria.shift
                val machineOk = criteria.machine.isNullOrBlank() ||
                    r.lineOrMachine.equals(criteria.machine, ignoreCase = true)
                val queryOk = needle.isEmpty() ||
                    r.lineOrMachine.lowercase().contains(needle) ||
                    r.productName.lowercase().contains(needle) ||
                    r.batchNumber.lowercase().contains(needle) ||
                    r.operatorName.lowercase().contains(needle) ||
                    r.downtimeReason.lowercase().contains(needle) ||
                    r.reportDate.contains(needle)
                dateOk && shiftOk && machineOk && queryOk
            }
        }

        fun summarize(reports: List<ProductionReport>): ProductionSummary = ProductionSummary(
            reportCount = reports.size,
            totalTarget = reports.sumOf { it.targetQty },
            totalProduced = reports.sumOf { it.producedQty },
            totalRejected = reports.sumOf { it.rejectedQty },
            totalGood = reports.sumOf { it.goodQty },
            totalRuntimeMinutes = reports.sumOf { it.runtimeMinutes },
            totalDowntimeMinutes = reports.sumOf { it.downtimeMinutes }
        )
    }
}
