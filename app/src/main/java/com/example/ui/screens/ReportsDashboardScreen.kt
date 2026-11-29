package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ProductionReport
import com.example.data.ShiftType
import com.example.export.ExportedFileResult
import com.example.ui.components.BlueprintGridBackground
import com.example.ui.components.EfficiencyBadge
import com.example.ui.components.EmptyProductionIllustration
import com.example.ui.components.ExportResultBanner
import com.example.ui.components.HeroMetricItem
import com.example.ui.components.ShiftPill
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.LocalProdLogColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900
import com.example.ui.viewmodel.DateRangeFilter
import com.example.ui.viewmodel.ExportUiState
import com.example.ui.viewmodel.FilterCriteria
import com.example.ui.viewmodel.ProductionSummary
import com.example.ui.viewmodel.ProductionViewModel
import com.example.ui.viewmodel.ReportsUiState
import java.util.Locale

@Composable
fun ReportsDashboardScreen(
    reportsState: ReportsUiState,
    filteredReports: List<ProductionReport>,
    filters: FilterCriteria,
    exportState: ExportUiState,
    onDateRangeChange: (DateRangeFilter) -> Unit,
    onShiftFilterChange: (ShiftType?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearFilters: () -> Unit,
    onQuickLogClick: () -> Unit,
    onEditReport: (ProductionReport) -> Unit,
    onDeleteReport: (ProductionReport) -> Unit,
    onExportFilteredPdf: (List<ProductionReport>, String) -> Unit,
    onExportFilteredExcel: (List<ProductionReport>, String) -> Unit,
    onExportSinglePdf: (ProductionReport) -> Unit,
    onExportSingleExcel: (ProductionReport) -> Unit,
    onOpenExportedFile: (ExportedFileResult) -> Unit,
    onShareExportedFile: (ExportedFileResult) -> Unit
) {
    var reportToDelete by remember { mutableStateOf<ProductionReport?>(null) }

    if (reportToDelete != null) {
        val target = reportToDelete!!
        AlertDialog(
            onDismissRequest = { reportToDelete = null },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = {
                Text("${target.reportDate} · ${target.lineOrMachine} (${target.productName})\n\n${stringResource(R.string.confirm_delete_message)}")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteReport(target)
                        reportToDelete = null
                    }
                ) {
                    Text(
                        stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { reportToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    val summary = remember(filteredReports) { ProductionViewModel.summarize(filteredReports) }
    val allCount = (reportsState as? ReportsUiState.Success)?.reports?.size ?: 0
    val filterTitle = buildString {
        append(filters.dateRange.label)
        if (filters.shift != null) append(" · ${filters.shift.label} Shift")
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Industrial Telemetry Hero Card
            item(key = "hero_summary") {
                ProductionHeroSummaryCard(
                    scopeLabel = filterTitle,
                    summary = summary,
                    isExporting = exportState.isExporting,
                    canExport = filteredReports.isNotEmpty(),
                    onExportPdf = { onExportFilteredPdf(filteredReports, filterTitle) },
                    onExportExcel = { onExportFilteredExcel(filteredReports, filterTitle) }
                )
            }

            // 2. Last Exported File Banner (Open / Share immediately)
            if (exportState.lastExportedFile != null) {
                item(key = "export_banner") {
                    ExportResultBanner(
                        exportedFile = exportState.lastExportedFile,
                        onOpen = { onOpenExportedFile(exportState.lastExportedFile) },
                        onShare = { onShareExportedFile(exportState.lastExportedFile) }
                    )
                }
            }

            // 3. Search & Quick Filter Controls
            item(key = "search_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filters.query,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(stringResource(R.string.search_placeholder)) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search reports")
                        },
                        trailingIcon = {
                            if (filters.query.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reports_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DateRangeFilter.entries.forEach { range ->
                            FilterChip(
                                selected = filters.dateRange == range,
                                onClick = { onDateRangeChange(range) },
                                label = { Text(range.label) },
                                modifier = Modifier.testTag("filter_date_${range.name.lowercase()}")
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        ShiftType.entries.forEach { shift ->
                            FilterChip(
                                selected = filters.shift == shift,
                                onClick = {
                                    onShiftFilterChange(if (filters.shift == shift) null else shift)
                                },
                                label = { Text("${shift.code}·${shift.label}") },
                                modifier = Modifier.testTag("filter_shift_${shift.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 4. Reports State Rendering
            when (reportsState) {
                is ReportsUiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    "Syncing production logs…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is ReportsUiState.Error -> {
                    item(key = "error") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "Sync Error",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = reportsState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                is ReportsUiState.Success -> {
                    if (allCount == 0) {
                        item(key = "empty_all") {
                            EmptyProductionIllustration(
                                title = stringResource(R.string.empty_reports_title),
                                subtitle = stringResource(R.string.empty_reports_subtitle),
                                actionLabel = "+ ${stringResource(R.string.action_log_shift)}",
                                onAction = onQuickLogClick
                            )
                        }
                    } else if (filteredReports.isEmpty()) {
                        item(key = "empty_filtered") {
                            EmptyProductionIllustration(
                                title = stringResource(R.string.empty_filtered_title),
                                subtitle = stringResource(R.string.empty_filtered_subtitle),
                                actionLabel = "Reset Filters",
                                onAction = onClearFilters
                            )
                        }
                    } else {
                        item(key = "section_count") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${filteredReports.size} SHIFT ${if (filteredReports.size == 1) "ENTRY" else "ENTRIES"}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (filters.dateRange != DateRangeFilter.ALL || filters.shift != null || filters.query.isNotBlank()) {
                                    TextButton(onClick = onClearFilters) {
                                        Text("Show All")
                                    }
                                }
                            }
                        }

                        items(
                            items = filteredReports,
                            key = { it.id.ifBlank { "${it.reportDate}_${it.lineOrMachine}_${it.hashCode()}" } }
                        ) { report ->
                            ProductionReportCard(
                                report = report,
                                onEdit = { onEditReport(report) },
                                onDelete = { reportToDelete = report },
                                onExportPdf = { onExportSinglePdf(report) },
                                onExportExcel = { onExportSingleExcel(report) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductionHeroSummaryCard(
    scopeLabel: String,
    summary: ProductionSummary,
    isExporting: Boolean,
    canExport: Boolean,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Slate900,
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Slate900, Slate800)))
        ) {
            BlueprintGridBackground(
                modifier = Modifier.matchParentSize(),
                gridColor = Color(0x14FFFFFF)
            )

            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PRODUCTION SUMMARY · ${scopeLabel.uppercase(Locale.US)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = Amber400
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${summary.reportCount} Shift ${if (summary.reportCount == 1) "Report" else "Reports"}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Slate50
                        )
                    }
                    EfficiencyBadge(efficiencyPercent = summary.efficiencyPercent)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HeroMetricItem(
                        label = "Produced",
                        value = String.format(Locale.US, "%,d", summary.totalProduced),
                        accentColor = Slate50,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricItem(
                        label = "Target",
                        value = String.format(Locale.US, "%,d", summary.totalTarget),
                        accentColor = Color(0xFFCBD5E1),
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricItem(
                        label = "Yield",
                        value = String.format(Locale.US, "%.1f%%", summary.qualityYieldPercent),
                        accentColor = Emerald500,
                        modifier = Modifier.weight(0.9f)
                    )
                    HeroMetricItem(
                        label = "Downtime",
                        value = "${summary.totalDowntimeMinutes}m",
                        accentColor = if (summary.totalDowntimeMinutes > 0L) Amber400 else Emerald500,
                        modifier = Modifier.weight(0.85f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                LinearProgressIndicator(
                    progress = { (summary.efficiencyPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = when {
                        summary.efficiencyPercent >= 90.0 -> Emerald500
                        summary.efficiencyPercent >= 75.0 -> Amber500
                        else -> Color(0xFFF87171)
                    },
                    trackColor = Color(0xFF334155)
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Quick Download Action Buttons (PDF & Excel)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onExportPdf,
                        enabled = canExport && !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("dashboard_export_pdf_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Amber500,
                            contentColor = Slate900,
                            disabledContainerColor = Color(0xFF334155),
                            disabledContentColor = Color(0xFF94A3B8)
                        )
                    ) {
                        Icon(
                            Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download PDF", fontWeight = FontWeight.Bold)
                    }

                    FilledTonalButton(
                        onClick = onExportExcel,
                        enabled = canExport && !isExporting,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("dashboard_export_excel_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Emerald500,
                            contentColor = Slate900,
                            disabledContainerColor = Color(0xFF334155),
                            disabledContentColor = Color(0xFF94A3B8)
                        )
                    ) {
                        Icon(
                            Icons.Default.TableChart,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Excel (.xlsx)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductionReportCard(
    report: ProductionReport,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit
) {
    val ext = LocalProdLogColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("report_item_card_${report.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Top Row: Date + Shift + Efficiency
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = report.reportDate,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ShiftPill(shift = report.shiftType)
                    if (report.batchNumber.isNotBlank()) {
                        Text(
                            text = "#${report.batchNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                EfficiencyBadge(efficiencyPercent = report.efficiencyPercent)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Machine & Product Title
            Text(
                text = report.productName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${report.lineOrMachine}  •  Operator: ${report.operatorName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Monospace Metric Grid
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CardStatCol("PRODUCED", "${String.format(Locale.US, "%,d", report.producedQty)} ${report.unit}")
                    CardStatCol("TARGET", String.format(Locale.US, "%,d", report.targetQty))
                    CardStatCol(
                        "REJECTS",
                        String.format(Locale.US, "%,d", report.rejectedQty),
                        valueColor = if (report.rejectedQty > 0L) ext.danger else MaterialTheme.colorScheme.onSurface
                    )
                    CardStatCol(
                        "YIELD",
                        String.format(Locale.US, "%.1f%%", report.qualityYieldPercent),
                        valueColor = if (report.qualityYieldPercent >= 95.0) ext.success else ext.warning
                    )
                }
            }

            if (report.downtimeMinutes > 0L || report.remarks.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (report.downtimeMinutes > 0L) {
                        Icon(
                            imageVector = Icons.Default.TimerOff,
                            contentDescription = "Downtime",
                            tint = ext.warning,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = buildString {
                                append("${report.downtimeMinutes}m down")
                                if (report.downtimeReason.isNotBlank()) append(" (${report.downtimeReason})")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.warning,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (report.remarks.isNotBlank()) {
                        Text(
                            text = if (report.downtimeMinutes > 0L) "· ${report.remarks}" else report.remarks,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Quick Row Actions: PDF, Excel, Edit, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = onExportPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDF", style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(
                        onClick = onExportExcel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Excel", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit report",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete report",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CardStatCol(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor
        )
    }
}
