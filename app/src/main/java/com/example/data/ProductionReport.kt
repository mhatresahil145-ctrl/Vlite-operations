package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import java.util.Locale

enum class ShiftType(
    val code: String,
    val label: String,
    val hoursLabel: String
) {
    MORNING("A", "Morning", "06:00 – 14:00"),
    AFTERNOON("B", "Afternoon", "14:00 – 22:00"),
    NIGHT("C", "Night", "22:00 – 06:00");

    companion object {
        fun fromRaw(raw: String): ShiftType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MORNING

        fun defaultForCurrentHour(): ShiftType {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return when (hour) {
                in 6..13 -> MORNING
                in 14..21 -> AFTERNOON
                else -> NIGHT
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ProductionReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reportDate: String = "",
    val shift: String = ShiftType.MORNING.name,
    val lineOrMachine: String = "",
    val productName: String = "",
    val batchNumber: String = "",
    val operatorName: String = "",
    val targetQty: Long = 0L,
    val producedQty: Long = 0L,
    val rejectedQty: Long = 0L,
    val unit: String = "pcs",
    val runtimeMinutes: Long = 480L,
    val downtimeMinutes: Long = 0L,
    val downtimeReason: String = "",
    val remarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val shiftType: ShiftType
        get() = ShiftType.fromRaw(shift)

    val goodQty: Long
        get() = (producedQty - rejectedQty).coerceAtLeast(0L)

    val efficiencyPercent: Double
        get() = if (targetQty > 0L) (producedQty.toDouble() / targetQty.toDouble()) * 100.0 else 0.0

    val qualityYieldPercent: Double
        get() = if (producedQty > 0L) (goodQty.toDouble() / producedQty.toDouble()) * 100.0 else 100.0

    val utilizationPercent: Double
        get() {
            val totalTime = runtimeMinutes + downtimeMinutes
            return if (totalTime > 0L) (runtimeMinutes.toDouble() / totalTime.toDouble()) * 100.0 else 100.0
        }
}

data class ProductionReportDraft(
    val reportDate: String,
    val shift: ShiftType,
    val lineOrMachine: String,
    val productName: String,
    val batchNumber: String = "",
    val operatorName: String,
    val targetQty: Long,
    val producedQty: Long,
    val rejectedQty: Long,
    val unit: String = "pcs",
    val runtimeMinutes: Long = 480L,
    val downtimeMinutes: Long = 0L,
    val downtimeReason: String = "",
    val remarks: String = ""
)

object ProductionValidation {
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    const val MAX_QTY = 10_000_000L
    const val MAX_MINUTES = 1_440L

    val STANDARD_UNITS = listOf("pcs", "kg", "boxes", "m", "liters", "tons")
    val DOWNTIME_REASONS = listOf(
        "None",
        "Tool Change",
        "Maintenance",
        "Material Wait",
        "Power Outage",
        "Quality Hold",
        "Setup / Calibration"
    )

    fun validate(draft: ProductionReportDraft): String? {
        if (!ISO_DATE_REGEX.matches(draft.reportDate.trim())) {
            return "Report date must be in YYYY-MM-DD format."
        }
        val machine = draft.lineOrMachine.trim()
        if (machine.isEmpty() || machine.length > 100) {
            return "Machine or Line is required (max 100 characters)."
        }
        val product = draft.productName.trim()
        if (product.isEmpty() || product.length > 120) {
            return "Product name is required (max 120 characters)."
        }
        if (draft.batchNumber.trim().length > 60) {
            return "Batch number must be 60 characters or fewer."
        }
        val operator = draft.operatorName.trim()
        if (operator.isEmpty() || operator.length > 100) {
            return "Operator / Supervisor name is required (max 100 characters)."
        }
        if (draft.targetQty !in 0L..MAX_QTY) {
            return "Target quantity must be between 0 and 10,000,000."
        }
        if (draft.producedQty !in 0L..MAX_QTY) {
            return "Produced quantity must be between 0 and 10,000,000."
        }
        if (draft.rejectedQty !in 0L..MAX_QTY) {
            return "Rejected quantity must be between 0 and 10,000,000."
        }
        val unit = draft.unit.trim()
        if (unit.isEmpty() || unit.length > 20) {
            return "Unit is required (max 20 characters)."
        }
        if (draft.runtimeMinutes !in 0L..MAX_MINUTES) {
            return "Runtime must be between 0 and 1,440 minutes."
        }
        if (draft.downtimeMinutes !in 0L..MAX_MINUTES) {
            return "Downtime must be between 0 and 1,440 minutes."
        }
        if (draft.downtimeReason.trim().length > 120) {
            return "Downtime reason must be 120 characters or fewer."
        }
        if (draft.remarks.trim().length > 500) {
            return "Remarks must be 500 characters or fewer."
        }
        return null
    }

    fun todayIsoDate(): String = formatOffsetIsoDate(0)

    fun yesterdayIsoDate(): String = formatOffsetIsoDate(-1)

    fun formatOffsetIsoDate(daysOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}
