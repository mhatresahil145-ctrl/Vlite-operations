package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ProductionReport
import com.example.ui.components.EfficiencyBadge
import com.example.ui.components.EmptyProductionIllustration
import com.example.ui.theme.Amber500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.LocalProdLogColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Slate400
import com.example.ui.viewmodel.ProductionViewModel
import java.util.Locale

private data class DailyBarPoint(
    val dateShort: String,
    val target: Long,
    val produced: Long
)

private data class MachineMetric(
    val machine: String,
    val shifts: Int,
    val produced: Long,
    val target: Long,
    val rejected: Long,
    val downtime: Long
) {
    val efficiency: Double
        get() = if (target > 0L) (produced * 100.0) / target else 0.0
    val scrapRate: Double
        get() = if (produced > 0L) (rejected * 100.0) / produced else 0.0
}

@Composable
fun AnalyticsScreen(
    reports: List<ProductionReport>,
    onQuickLogClick: () -> Unit
) {
    val ext = LocalProdLogColors.current
    val overall = remember(reports) { ProductionViewModel.summarize(reports) }

    val dailySeries = remember(reports) {
        reports.groupBy { it.reportDate }
            .entries
            .sortedBy { it.key }
            .takeLast(7)
            .map { (date, list) ->
                DailyBarPoint(
                    dateShort = if (date.length >= 10) date.substring(5) else date,
                    target = list.sumOf { it.targetQty },
                    produced = list.sumOf { it.producedQty }
                )
            }
    }

    val machineMetrics = remember(reports) {
        reports.groupBy { it.lineOrMachine.ifBlank { "Unspecified" } }
            .entries
            .map { (machine, list) ->
                MachineMetric(
                    machine = machine,
                    shifts = list.size,
                    produced = list.sumOf { it.producedQty },
                    target = list.sumOf { it.targetQty },
                    rejected = list.sumOf { it.rejectedQty },
                    downtime = list.sumOf { it.downtimeMinutes }
                )
            }
            .sortedByDescending { it.efficiency }
    }

    val downtimeByReason = remember(reports) {
        reports.filter { it.downtimeMinutes > 0L }
            .groupBy { it.downtimeReason.ifBlank { "Unclassified" } }
            .mapValues { (_, list) -> list.sumOf { it.downtimeMinutes } }
            .entries
            .sortedByDescending { it.value }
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
            item(key = "header") {
                Column {
                    Text(
                        text = stringResource(R.string.analytics_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.analytics_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (reports.isEmpty()) {
                item(key = "empty_analytics") {
                    EmptyProductionIllustration(
                        title = "No floor metrics yet",
                        subtitle = "Log your daily shift reports to unlock output trends, machine efficiency rankings, and downtime analysis.",
                        actionLabel = "+ Log Shift",
                        onAction = onQuickLogClick
                    )
                }
            } else {
                // KPI Strip
                item(key = "kpi_grid") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnalyticsStatTile(
                            label = "AVG EFFICIENCY",
                            value = String.format(Locale.US, "%.1f%%", overall.efficiencyPercent),
                            sub = "${String.format(Locale.US, "%,d", overall.totalProduced)} / ${String.format(Locale.US, "%,d", overall.totalTarget)}",
                            accent = if (overall.efficiencyPercent >= 90.0) ext.success else ext.warning,
                            modifier = Modifier.weight(1f)
                        )
                        AnalyticsStatTile(
                            label = "QUALITY YIELD",
                            value = String.format(Locale.US, "%.1f%%", overall.qualityYieldPercent),
                            sub = "Scrap: ${String.format(Locale.US, "%,d", overall.totalRejected)}",
                            accent = if (overall.qualityYieldPercent >= 95.0) ext.success else ext.danger,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Daily Output vs Target Bar Chart (Compose Canvas)
                item(key = "daily_chart") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "DAILY OUTPUT VS TARGET",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ChartLegendDot(color = Slate400, label = "Target")
                                    ChartLegendDot(color = Emerald500, label = "Produced")
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))

                            val maxVal = dailySeries.maxOfOrNull { maxOf(it.target, it.produced) }
                                ?.coerceAtLeast(1L) ?: 1L
                            val gridColor = MaterialTheme.colorScheme.outlineVariant

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(168.dp)
                            ) {
                                val chartH = size.height - 12.dp.toPx()
                                // Horizontal grid lines
                                for (i in 0..3) {
                                    val y = chartH * (i / 3f)
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 1f
                                    )
                                }

                                val groupCount = dailySeries.size.coerceAtLeast(1)
                                val slotW = size.width / groupCount
                                val barW = (slotW * 0.28f).coerceAtMost(24.dp.toPx())
                                val gap = 4.dp.toPx()

                                dailySeries.forEachIndexed { idx, pt ->
                                    val centerX = slotW * idx + slotW / 2f
                                    val targetH = (pt.target.toFloat() / maxVal.toFloat()) * chartH
                                    val prodH = (pt.produced.toFloat() / maxVal.toFloat()) * chartH
                                    val prodColor = if (pt.produced >= pt.target) Emerald500 else Amber500

                                    drawRoundRect(
                                        color = Slate400.copy(alpha = 0.55f),
                                        topLeft = Offset(centerX - barW - gap / 2f, chartH - targetH),
                                        size = Size(barW, targetH.coerceAtLeast(2f)),
                                        cornerRadius = CornerRadius(6f, 6f)
                                    )
                                    drawRoundRect(
                                        color = prodColor,
                                        topLeft = Offset(centerX + gap / 2f, chartH - prodH),
                                        size = Size(barW, prodH.coerceAtLeast(2f)),
                                        cornerRadius = CornerRadius(6f, 6f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceAround
                            ) {
                                dailySeries.forEach { pt ->
                                    Text(
                                        text = pt.dateShort,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Machine / Line Performance Breakdown
                item(key = "machine_breakdown") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "LINE & MACHINE PERFORMANCE",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.secondary
                            )
                            machineMetrics.forEach { m ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = m.machine,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${m.shifts} shifts · Output ${String.format(Locale.US, "%,d", m.produced)} · Scrap ${String.format(Locale.US, "%.1f%%", m.scrapRate)} · Down ${m.downtime}m",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        EfficiencyBadge(efficiencyPercent = m.efficiency)
                                    }
                                    LinearProgressIndicator(
                                        progress = { (m.efficiency / 100.0).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(99.dp)),
                                        color = when {
                                            m.efficiency >= 90.0 -> ext.success
                                            m.efficiency >= 75.0 -> ext.warning
                                            else -> ext.danger
                                        },
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Downtime Drivers
                if (downtimeByReason.isNotEmpty()) {
                    item(key = "downtime_drivers") {
                        val totalDown = downtimeByReason.sumOf { it.value }.coerceAtLeast(1L)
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
                                    text = "DOWNTIME ROOT CAUSES (${totalDown} MIN TOTAL)",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ext.warning
                                )
                                downtimeByReason.forEach { (reason, mins) ->
                                    val share = mins.toFloat() / totalDown.toFloat()
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(reason, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(
                                                text = "$mins min (${(share * 100).toInt()}%)",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { share.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(99.dp)),
                                            color = Amber500,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsStatTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
                color = accent
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.height(8.dp).width(8.dp)) {
            drawCircle(color = color)
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
