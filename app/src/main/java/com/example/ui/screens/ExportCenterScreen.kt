package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ProductionReport
import com.example.data.ShiftType
import com.example.export.ExportedFileResult
import com.example.ui.components.ExportResultBanner
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Slate900
import com.example.ui.viewmodel.DateRangeFilter
import com.example.ui.viewmodel.ExportUiState
import com.example.ui.viewmodel.FilterCriteria
import com.example.ui.viewmodel.ProductionViewModel
import java.util.Locale

@Composable
fun ExportCenterScreen(
    allReports: List<ProductionReport>,
    exportState: ExportUiState,
    onExportPdf: (List<ProductionReport>, String) -> Unit,
    onExportExcel: (List<ProductionReport>, String) -> Unit,
    onOpenExportedFile: (ExportedFileResult) -> Unit,
    onShareExportedFile: (ExportedFileResult) -> Unit
) {
    var selectedRange by remember { mutableStateOf(DateRangeFilter.ALL) }
    var selectedShift by remember { mutableStateOf<ShiftType?>(null) }
    var selectedMachine by remember { mutableStateOf<String?>(null) }

    val availableMachines = remember(allReports) {
        allReports.map { it.lineOrMachine }.filter { it.isNotBlank() }.distinct().sorted()
    }

    val scopedReports = remember(allReports, selectedRange, selectedShift, selectedMachine) {
        ProductionViewModel.applyFilters(
            allReports,
            FilterCriteria(
                dateRange = selectedRange,
                shift = selectedShift,
                machine = selectedMachine
            )
        )
    }
    val summary = remember(scopedReports) { ProductionViewModel.summarize(scopedReports) }

    val scopeSubtitle = buildString {
        append(selectedRange.label)
        if (selectedShift != null) append(" · ${selectedShift!!.label} Shift")
        if (!selectedMachine.isNullOrBlank()) append(" · $selectedMachine")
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "export_header") {
                Column {
                    Text(
                        text = stringResource(R.string.export_center_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = stringResource(R.string.export_center_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (exportState.lastExportedFile != null) {
                item(key = "last_export_banner") {
                    ExportResultBanner(
                        exportedFile = exportState.lastExportedFile,
                        onOpen = { onOpenExportedFile(exportState.lastExportedFile) },
                        onShare = { onShareExportedFile(exportState.lastExportedFile) }
                    )
                }
            }

            if (exportState.exportError != null) {
                item(key = "export_error") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = exportState.exportError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            // Scope Filter Card
            item(key = "scope_card") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "1. SELECT REPORT SCOPE",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DateRangeFilter.entries.forEach { range ->
                                FilterChip(
                                    selected = selectedRange == range,
                                    onClick = { selectedRange = range },
                                    label = { Text(range.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedShift == null,
                                onClick = { selectedShift = null },
                                label = { Text("All Shifts") }
                            )
                            ShiftType.entries.forEach { shift ->
                                FilterChip(
                                    selected = selectedShift == shift,
                                    onClick = { selectedShift = shift },
                                    label = { Text("${shift.code} · ${shift.label}") }
                                )
                            }
                        }

                        if (availableMachines.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedMachine == null,
                                    onClick = { selectedMachine = null },
                                    label = { Text("All Machines") }
                                )
                                availableMachines.forEach { machine ->
                                    FilterChip(
                                        selected = selectedMachine == machine,
                                        onClick = { selectedMachine = machine },
                                        label = { Text(machine) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Live Export Payload Summary
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            PreviewMetric("ROWS", "${summary.reportCount}")
                            PreviewMetric("PRODUCED", String.format(Locale.US, "%,d", summary.totalProduced))
                            PreviewMetric("EFFICIENCY", String.format(Locale.US, "%.1f%%", summary.efficiencyPercent))
                            PreviewMetric("DOWNTIME", "${summary.totalDowntimeMinutes}m")
                        }
                    }
                }
            }

            // Export Format Cards
            item(key = "pdf_card") {
                ExportActionCard(
                    icon = Icons.Default.PictureAsPdf,
                    title = "Download PDF Report (Excel Grid Layout)",
                    description = "Landscape A4 formatted daily production sheet with KPI summary strip, bordered Excel-style table, totals row, remarks, and supervisor sign-off footer.",
                    buttonLabel = "Download PDF (${scopedReports.size} rows)",
                    buttonColor = Amber500,
                    buttonContentColor = Slate900,
                    enabled = scopedReports.isNotEmpty() && !exportState.isExporting,
                    isExporting = exportState.isExporting,
                    testTag = "export_center_pdf_button",
                    onClick = { onExportPdf(scopedReports, scopeSubtitle) }
                )
            }

            item(key = "excel_card") {
                ExportActionCard(
                    icon = Icons.Default.TableChart,
                    title = "Download Native Excel Workbook (.xlsx)",
                    description = "Opens directly in Microsoft Excel and Google Sheets with frozen navy headers, formatted numbers, percentage columns, and live =SUM() / =IF() formulas.",
                    buttonLabel = "Download Excel .xlsx (${scopedReports.size} rows)",
                    buttonColor = Emerald600,
                    buttonContentColor = Color.White,
                    enabled = scopedReports.isNotEmpty() && !exportState.isExporting,
                    isExporting = exportState.isExporting,
                    testTag = "export_center_excel_button",
                    onClick = { onExportExcel(scopedReports, scopeSubtitle) }
                )
            }
        }
    }
}

@Composable
private fun PreviewMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun ExportActionCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String,
    buttonColor: Color,
    buttonContentColor: Color,
    enabled: Boolean,
    isExporting: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = buttonColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag(testTag),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = buttonColor,
                    contentColor = buttonContentColor
                )
            ) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = buttonContentColor,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generating file…", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(buttonLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
