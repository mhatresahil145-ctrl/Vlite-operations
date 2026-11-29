package com.example.ui.entry

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import com.example.data.ProductionReport
import com.example.data.ProductionReportDraft
import com.example.data.ProductionValidation
import com.example.data.ShiftType
import com.example.ui.components.EfficiencyBadge
import com.example.ui.theme.Amber500
import com.example.ui.theme.LocalProdLogColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Slate900
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickEntryScreen(
    editingReport: ProductionReport?,
    lastReport: ProductionReport?,
    defaultOperatorName: String,
    recentMachines: List<String>,
    recentProducts: List<String>,
    recentOperators: List<String>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (editingId: String?, draft: ProductionReportDraft, onError: (String) -> Unit) -> Unit
) {
    BackHandler(enabled = !isSaving, onBack = onDismiss)

    val isEditing = editingReport != null
    val today = remember { ProductionValidation.todayIsoDate() }
    val yesterday = remember { ProductionValidation.yesterdayIsoDate() }

    var reportDate by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.reportDate?.ifBlank { today } ?: today)
    }
    var shift by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.shiftType ?: ShiftType.defaultForCurrentHour())
    }
    var lineOrMachine by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.lineOrMachine ?: "")
    }
    var productName by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.productName ?: "")
    }
    var batchNumber by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.batchNumber ?: "")
    }
    var operatorName by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.operatorName ?: defaultOperatorName)
    }
    var targetQtyText by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.targetQty?.toString() ?: "")
    }
    var producedQtyText by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.producedQty?.toString() ?: "")
    }
    var rejectedQtyText by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.rejectedQty?.toString() ?: "0")
    }
    var unit by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.unit?.ifBlank { "pcs" } ?: "pcs")
    }
    var runtimeText by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.runtimeMinutes?.toString() ?: "480")
    }
    var downtimeText by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.downtimeMinutes?.toString() ?: "0")
    }
    var downtimeReason by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.downtimeReason?.ifBlank { "None" } ?: "None")
    }
    var remarks by rememberSaveable(editingReport?.id) {
        mutableStateOf(editingReport?.remarks ?: "")
    }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val targetVal = targetQtyText.toLongOrNull() ?: 0L
    val producedVal = producedQtyText.toLongOrNull() ?: 0L
    val rejectedVal = rejectedQtyText.toLongOrNull() ?: 0L
    val goodVal = (producedVal - rejectedVal).coerceAtLeast(0L)
    val liveEfficiency = if (targetVal > 0L) (producedVal * 100.0) / targetVal else 0.0
    val liveYield = if (producedVal > 0L) (goodVal * 100.0) / producedVal else 100.0

    val ext = LocalProdLogColors.current

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            reportDate = fmt.format(Date(millis))
                        }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isEditing) "Edit Shift Report" else "Quick Shift Entry",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Tap presets or type directly",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier.testTag("close_quick_entry_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close entry form")
                    }
                },
                actions = {
                    if (!isEditing && lastReport != null) {
                        TextButton(
                            onClick = {
                                lineOrMachine = lastReport.lineOrMachine
                                productName = lastReport.productName
                                operatorName = lastReport.operatorName
                                targetQtyText = lastReport.targetQty.toString()
                                unit = lastReport.unit
                                runtimeText = lastReport.runtimeMinutes.toString()
                                errorText = null
                            },
                            modifier = Modifier.testTag("repeat_last_shift_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Repeat Last", fontWeight = FontWeight.SemiBold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Live Telemetry Preview Strip
                    Row(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "GOOD OUTPUT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%,d", goodVal)} $unit",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column {
                                Text(
                                    "YIELD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.US, "%.1f%%", liveYield),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (liveYield >= 95.0) ext.success else ext.warning
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "EFFICIENCY ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            EfficiencyBadge(efficiencyPercent = liveEfficiency)
                        }
                    }

                    Button(
                        onClick = {
                            errorText = null
                            val draft = ProductionReportDraft(
                                reportDate = reportDate.trim(),
                                shift = shift,
                                lineOrMachine = lineOrMachine.trim(),
                                productName = productName.trim(),
                                batchNumber = batchNumber.trim(),
                                operatorName = operatorName.trim(),
                                targetQty = targetQtyText.toLongOrNull() ?: 0L,
                                producedQty = producedQtyText.toLongOrNull() ?: 0L,
                                rejectedQty = rejectedQtyText.toLongOrNull() ?: 0L,
                                unit = unit.trim().ifBlank { "pcs" },
                                runtimeMinutes = runtimeText.toLongOrNull() ?: 0L,
                                downtimeMinutes = downtimeText.toLongOrNull() ?: 0L,
                                downtimeReason = if (downtimeReason == "None") "" else downtimeReason.trim(),
                                remarks = remarks.trim()
                            )
                            onSave(editingReport?.id, draft) { err ->
                                errorText = err
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_report_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Amber500,
                            contentColor = Slate900
                        )
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Slate900,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving…", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isEditing) "Update Production Report" else "Save Production Report",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AnimatedVisibility(visible = errorText != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // SECTION 1: Date & Shift (1-Tap)
                FormSectionCard(title = "1. Date & Shift") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = reportDate == today,
                            onClick = { reportDate = today },
                            label = { Text("Today") },
                            modifier = Modifier.testTag("date_today_chip")
                        )
                        FilterChip(
                            selected = reportDate == yesterday,
                            onClick = { reportDate = yesterday },
                            label = { Text("Yesterday") },
                            modifier = Modifier.testTag("date_yesterday_chip")
                        )
                        AssistChip(
                            onClick = { showDatePicker = true },
                            label = {
                                Text(
                                    text = reportDate,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = "Pick date",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("pick_date_chip")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShiftType.entries.forEach { option ->
                            val selected = shift == option
                            FilterChip(
                                selected = selected,
                                onClick = { shift = option },
                                label = {
                                    Text(
                                        text = "${option.code} · ${option.label}",
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shift_${option.name.lowercase()}_chip"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }

                // SECTION 2: Line, Product & Operator (with 1-Tap Recent Chips)
                FormSectionCard(title = "2. Floor Line & Product") {
                    OutlinedTextField(
                        value = lineOrMachine,
                        onValueChange = { if (it.length <= 100) lineOrMachine = it },
                        label = { Text("Machine / Production Line *") },
                        placeholder = { Text("e.g. Line A - CNC 01") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("machine_input")
                    )
                    if (recentMachines.isNotEmpty()) {
                        QuickSuggestionRow(
                            items = recentMachines,
                            onSelect = { lineOrMachine = it }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = productName,
                        onValueChange = { if (it.length <= 120) productName = it },
                        label = { Text("Product / SKU Name *") },
                        placeholder = { Text("e.g. Steel Flange 40mm") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("product_input")
                    )
                    if (recentProducts.isNotEmpty()) {
                        QuickSuggestionRow(
                            items = recentProducts,
                            onSelect = { productName = it }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = operatorName,
                            onValueChange = { if (it.length <= 100) operatorName = it },
                            label = { Text("Operator / Lead *") },
                            placeholder = { Text("Name") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("operator_input")
                        )
                        OutlinedTextField(
                            value = batchNumber,
                            onValueChange = { if (it.length <= 60) batchNumber = it },
                            label = { Text("Batch / Lot") },
                            placeholder = { Text("Optional") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("batch_input")
                        )
                    }
                    if (recentOperators.isNotEmpty()) {
                        QuickSuggestionRow(
                            items = recentOperators,
                            onSelect = { operatorName = it }
                        )
                    }
                }

                // SECTION 3: Production Output (with Quick Increment Chips)
                FormSectionCard(title = "3. Output & Rejects") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = targetQtyText,
                            onValueChange = { targetQtyText = it.filter(Char::isDigit).take(8) },
                            label = { Text("Target *") },
                            placeholder = { Text("500") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("target_qty_input")
                        )
                        OutlinedTextField(
                            value = producedQtyText,
                            onValueChange = { producedQtyText = it.filter(Char::isDigit).take(8) },
                            label = { Text("Produced *") },
                            placeholder = { Text("485") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("produced_qty_input")
                        )
                        OutlinedTextField(
                            value = rejectedQtyText,
                            onValueChange = { rejectedQtyText = it.filter(Char::isDigit).take(8) },
                            label = { Text("Rejects") },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("rejected_qty_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Quick-Add Steppers for Produced Qty
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick +:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(10L, 50L, 100L, 500L).forEach { delta ->
                            AssistChip(
                                onClick = {
                                    val next = ((producedQtyText.toLongOrNull() ?: 0L) + delta)
                                        .coerceAtMost(ProductionValidation.MAX_QTY)
                                    producedQtyText = next.toString()
                                },
                                label = { Text("+$delta", fontFamily = MonoFontFamily) }
                            )
                        }
                        if (targetVal > 0L) {
                            AssistChip(
                                onClick = { producedQtyText = targetVal.toString() },
                                label = { Text("= Target") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    // Unit Selector Row
                    Text(
                        text = "Unit of Measure",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProductionValidation.STANDARD_UNITS.forEach { u ->
                            FilterChip(
                                selected = unit == u,
                                onClick = { unit = u },
                                label = { Text(u, fontFamily = MonoFontFamily) }
                            )
                        }
                    }
                }

                // SECTION 4: Runtime, Downtime & Remarks
                FormSectionCard(title = "4. Runtime, Downtime & Notes") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = runtimeText,
                            onValueChange = { runtimeText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Runtime (min)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("runtime_input")
                        )
                        OutlinedTextField(
                            value = downtimeText,
                            onValueChange = { downtimeText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Downtime (min)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("downtime_input")
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Shift:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AssistChip(onClick = { runtimeText = "480" }, label = { Text("8h (480m)") })
                        AssistChip(onClick = { runtimeText = "720" }, label = { Text("12h (720m)") })
                        Text(
                            text = "Down:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                        listOf("0", "15", "30", "60").forEach { mins ->
                            AssistChip(
                                onClick = { downtimeText = mins },
                                label = { Text("${mins}m", fontFamily = MonoFontFamily) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Downtime Reason",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProductionValidation.DOWNTIME_REASONS.forEach { reason ->
                            FilterChip(
                                selected = downtimeReason == reason,
                                onClick = { downtimeReason = reason },
                                label = { Text(reason) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { if (it.length <= 500) remarks = it },
                        label = { Text("Shift Remarks / Handover Notes") },
                        placeholder = { Text("Quality alerts, machine behavior, handover items…") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remarks_input")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun FormSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title.uppercase(Locale.US),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun QuickSuggestionRow(
    items: List<String>,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items.take(6).forEach { suggestion ->
            AssistChip(
                onClick = { onSelect(suggestion) },
                label = { Text(suggestion, maxLines = 1) }
            )
        }
    }
}
