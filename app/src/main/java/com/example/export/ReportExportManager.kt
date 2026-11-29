package com.example.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.ProductionReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String
) {
    PDF("pdf", "application/pdf", "PDF Report"),
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel Workbook (.xlsx)")
}

data class ExportedFileResult(
    val fileName: String,
    val format: ExportFormat,
    val savedLocationLabel: String,
    val shareUri: Uri,
    val reportCount: Int,
    val exportedAtMillis: Long = System.currentTimeMillis()
)

object ReportExportManager {

    suspend fun exportToPdf(
        context: Context,
        reports: List<ProductionReport>,
        titleSubtitle: String,
        preparedBy: String
    ): Result<ExportedFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(reports.isNotEmpty()) { "No production reports selected for PDF export." }
            val bytes = generatePdfBytes(reports, titleSubtitle, preparedBy)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val fileName = "ProdLog_DailyReport_$stamp.pdf"
            persistAndBuildResult(context, bytes, fileName, ExportFormat.PDF, reports.size)
        }
    }

    suspend fun exportToExcelXlsx(
        context: Context,
        reports: List<ProductionReport>,
        titleSubtitle: String,
        preparedBy: String
    ): Result<ExportedFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(reports.isNotEmpty()) { "No production reports selected for Excel export." }
            val bytes = generateXlsxBytes(reports, titleSubtitle, preparedBy)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val fileName = "ProdLog_DailyReport_$stamp.xlsx"
            persistAndBuildResult(context, bytes, fileName, ExportFormat.EXCEL, reports.size)
        }
    }

    fun openFileIntent(context: Context, result: ExportedFileResult): Intent {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(result.shareUri, result.format.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent.createChooser(viewIntent, "Open ${result.fileName}")
    }

    fun shareFileIntent(context: Context, result: ExportedFileResult): Intent {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.format.mimeType
            putExtra(Intent.EXTRA_STREAM, result.shareUri)
            putExtra(Intent.EXTRA_SUBJECT, "Daily Production Report - ${result.fileName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Share ${result.fileName}")
    }

    private fun persistAndBuildResult(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        format: ExportFormat,
        reportCount: Int
    ): ExportedFileResult {
        val cacheExportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val shareFile = File(cacheExportsDir, fileName)
        FileOutputStream(shareFile).use { it.write(bytes) }
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareFile
        )

        val savedLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/ProdLog")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (insertedUri != null) {
                resolver.openOutputStream(insertedUri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(insertedUri, values, null, null)
                "Downloads/ProdLog/$fileName"
            } else {
                "App Exports/$fileName"
            }
        } else {
            val downloadsDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "ProdLog"
            ).apply { mkdirs() }
            val outFile = File(downloadsDir, fileName)
            FileOutputStream(outFile).use { it.write(bytes) }
            "Downloads/ProdLog/$fileName"
        }

        return ExportedFileResult(
            fileName = fileName,
            format = format,
            savedLocationLabel = savedLocation,
            shareUri = shareUri,
            reportCount = reportCount
        )
    }

    // -------------------------------------------------------------------------
    // 1. NATIVE LANDSCAPE A4 PDF GENERATOR (EXCEL-GRID FORMATTED SHEET)
    // -------------------------------------------------------------------------
    private fun generatePdfBytes(
        reports: List<ProductionReport>,
        titleSubtitle: String,
        preparedBy: String
    ): ByteArray {
        val pageWidth = 842 // A4 Landscape in points
        val pageHeight = 595
        val margin = 28f
        val contentWidth = pageWidth - (margin * 2f)

        val totalTarget = reports.sumOf { it.targetQty }
        val totalProduced = reports.sumOf { it.producedQty }
        val totalRejected = reports.sumOf { it.rejectedQty }
        val totalGood = reports.sumOf { it.goodQty }
        val totalRuntime = reports.sumOf { it.runtimeMinutes }
        val totalDowntime = reports.sumOf { it.downtimeMinutes }
        val overallEff = if (totalTarget > 0L) (totalProduced * 100.0) / totalTarget else 0.0
        val overallYield = if (totalProduced > 0L) (totalGood * 100.0) / totalProduced else 100.0

        val colSpecs = listOf(
            PdfCol("Date", 0.078f, Paint.Align.LEFT),
            PdfCol("Shift", 0.056f, Paint.Align.CENTER),
            PdfCol("Machine / Line", 0.125f, Paint.Align.LEFT),
            PdfCol("Product", 0.135f, Paint.Align.LEFT),
            PdfCol("Batch", 0.068f, Paint.Align.LEFT),
            PdfCol("Operator", 0.088f, Paint.Align.LEFT),
            PdfCol("Target", 0.058f, Paint.Align.RIGHT),
            PdfCol("Prod.", 0.058f, Paint.Align.RIGHT),
            PdfCol("Rej.", 0.048f, Paint.Align.RIGHT),
            PdfCol("Good", 0.058f, Paint.Align.RIGHT),
            PdfCol("Eff %", 0.052f, Paint.Align.RIGHT),
            PdfCol("Yield%", 0.052f, Paint.Align.RIGHT),
            PdfCol("Down(m)", 0.052f, Paint.Align.RIGHT),
            PdfCol("Reason", 0.072f, Paint.Align.LEFT)
        )

        val generatedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
        val document = PdfDocument()

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        val amberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F59E0B") }
        val headerRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
        val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val totalRowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
        val kpiCardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val titleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val tableHeaderText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 7.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val cellBoldText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val rowHeight = 20f
        val tableHeaderHeight = 22f
        val bottomLimit = pageHeight - 48f

        var reportIdx = 0
        var pageNum = 1

        while (reportIdx < reports.size || pageNum == 1) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            // Top Banner
            val headerRect = RectF(margin, margin, pageWidth - margin, margin + 48f)
            canvas.drawRoundRect(headerRect, 6f, 6f, navyPaint)
            canvas.drawRect(margin, margin + 44f, pageWidth - margin, margin + 48f, amberPaint)
            canvas.drawText("DAILY PRODUCTION REPORT", margin + 14f, margin + 21f, titleTextPaint)
            canvas.drawText(
                "$titleSubtitle  •  ${reports.size} Shift Entries  •  Generated: $generatedAt",
                margin + 14f,
                margin + 36f,
                subtitleTextPaint
            )
            val rightHeader = Paint(subtitleTextPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(
                "Prepared by: ${preparedBy.ifBlank { "ProdLog Supervisor" }}",
                pageWidth - margin - 14f,
                margin + 21f,
                rightHeader
            )
            canvas.drawText("Page $pageNum", pageWidth - margin - 14f, margin + 36f, rightHeader)

            var y = margin + 58f

            // KPI Summary Strip on Page 1
            if (pageNum == 1) {
                val cardGap = 10f
                val cardW = (contentWidth - cardGap * 3f) / 4f
                val cardH = 44f
                val kpis = listOf(
                    Triple("TOTAL PRODUCED", String.format(Locale.US, "%,d", totalProduced), "Target: ${String.format(Locale.US, "%,d", totalTarget)}"),
                    Triple("TARGET EFFICIENCY", String.format(Locale.US, "%.1f%%", overallEff), "Good Output: ${String.format(Locale.US, "%,d", totalGood)}"),
                    Triple("QUALITY YIELD", String.format(Locale.US, "%.1f%%", overallYield), "Rejected: ${String.format(Locale.US, "%,d", totalRejected)}"),
                    Triple("DOWNTIME / RUNTIME", "${totalDowntime} min", "Runtime: ${totalRuntime} min")
                )
                kpis.forEachIndexed { idx, (label, value, sub) ->
                    val left = margin + idx * (cardW + cardGap)
                    val rect = RectF(left, y, left + cardW, y + cardH)
                    canvas.drawRoundRect(rect, 6f, 6f, kpiCardPaint)
                    canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
                    canvas.drawText(label, left + 10f, y + 13f, kpiLabelPaint)
                    canvas.drawText(value, left + 10f, y + 29f, kpiValuePaint)
                    canvas.drawText(sub, left + 10f, y + 39f, footerPaint)
                }
                y += cardH + 12f
            }

            // Table Header Row
            drawPdfTableRow(
                canvas = canvas,
                left = margin,
                top = y,
                totalWidth = contentWidth,
                height = tableHeaderHeight,
                cols = colSpecs,
                values = colSpecs.map { it.title },
                bgPaint = headerRowPaint,
                borderPaint = borderPaint,
                textPaint = tableHeaderText
            )
            y += tableHeaderHeight

            // Data Rows
            while (reportIdx < reports.size && (y + rowHeight) <= bottomLimit) {
                val r = reports[reportIdx]
                val rowValues = listOf(
                    r.reportDate,
                    r.shiftType.code + "·" + r.shiftType.label.take(3),
                    r.lineOrMachine,
                    r.productName,
                    r.batchNumber.ifBlank { "-" },
                    r.operatorName,
                    String.format(Locale.US, "%,d", r.targetQty),
                    String.format(Locale.US, "%,d", r.producedQty),
                    String.format(Locale.US, "%,d", r.rejectedQty),
                    String.format(Locale.US, "%,d", r.goodQty),
                    String.format(Locale.US, "%.1f%%", r.efficiencyPercent),
                    String.format(Locale.US, "%.1f%%", r.qualityYieldPercent),
                    r.downtimeMinutes.toString(),
                    r.downtimeReason.ifBlank { "-" }
                )
                drawPdfTableRow(
                    canvas = canvas,
                    left = margin,
                    top = y,
                    totalWidth = contentWidth,
                    height = rowHeight,
                    cols = colSpecs,
                    values = rowValues,
                    bgPaint = if (reportIdx % 2 == 1) zebraPaint else null,
                    borderPaint = borderPaint,
                    textPaint = cellText,
                    efficiencyHighlight = r.efficiencyPercent
                )
                y += rowHeight
                reportIdx++
            }

            // Totals Row & Remarks on last page if space permits
            if (reportIdx >= reports.size) {
                if (y + rowHeight <= bottomLimit) {
                    val totals = listOf(
                        "TOTAL",
                        "${reports.size}",
                        "All Lines",
                        "",
                        "",
                        "",
                        String.format(Locale.US, "%,d", totalTarget),
                        String.format(Locale.US, "%,d", totalProduced),
                        String.format(Locale.US, "%,d", totalRejected),
                        String.format(Locale.US, "%,d", totalGood),
                        String.format(Locale.US, "%.1f%%", overallEff),
                        String.format(Locale.US, "%.1f%%", overallYield),
                        totalDowntime.toString(),
                        ""
                    )
                    drawPdfTableRow(
                        canvas = canvas,
                        left = margin,
                        top = y,
                        totalWidth = contentWidth,
                        height = rowHeight + 2f,
                        cols = colSpecs,
                        values = totals,
                        bgPaint = totalRowPaint,
                        borderPaint = borderPaint,
                        textPaint = cellBoldText
                    )
                    y += rowHeight + 14f
                }

                val notedReports = reports.filter { it.remarks.isNotBlank() }.take(4)
                if (notedReports.isNotEmpty() && y + 36f < bottomLimit) {
                    canvas.drawText("SHIFT REMARKS & NOTES:", margin, y, kpiLabelPaint)
                    y += 12f
                    notedReports.forEach { nr ->
                        if (y < bottomLimit - 8f) {
                            val line = "${nr.reportDate} [${nr.shiftType.label} • ${nr.lineOrMachine}]: ${nr.remarks}"
                            canvas.drawText(truncateText(line, cellText, contentWidth), margin, y, cellText)
                            y += 11f
                        }
                    }
                }
            }

            // Footer
            canvas.drawLine(margin, pageHeight - 34f, pageWidth - margin, pageHeight - 34f, borderPaint)
            canvas.drawText("ProdLog • Daily Production Report System", margin, pageHeight - 20f, footerPaint)
            val signPaint = Paint(footerPaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText(
                "Supervisor Signature: ______________________    QA Sign-off: ______________________",
                pageWidth - margin,
                pageHeight - 20f,
                signPaint
            )

            document.finishPage(page)
            pageNum++
        }

        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }

    private data class PdfCol(val title: String, val weight: Float, val align: Paint.Align)

    private fun drawPdfTableRow(
        canvas: Canvas,
        left: Float,
        top: Float,
        totalWidth: Float,
        height: Float,
        cols: List<PdfCol>,
        values: List<String>,
        bgPaint: Paint?,
        borderPaint: Paint,
        textPaint: Paint,
        efficiencyHighlight: Double? = null
    ) {
        if (bgPaint != null) {
            canvas.drawRect(left, top, left + totalWidth, top + height, bgPaint)
        }
        var x = left
        val baseline = top + (height / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        cols.forEachIndexed { idx, col ->
            val colW = totalWidth * col.weight
            canvas.drawRect(x, top, x + colW, top + height, borderPaint)
            val rawVal = values.getOrElse(idx) { "" }
            val paintToUse = Paint(textPaint).apply {
                textAlign = col.align
                if (idx == 10 && efficiencyHighlight != null) {
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    color = when {
                        efficiencyHighlight >= 90.0 -> Color.parseColor("#047857")
                        efficiencyHighlight >= 75.0 -> Color.parseColor("#B45309")
                        else -> Color.parseColor("#B91C1C")
                    }
                }
            }
            val clipped = truncateText(rawVal, paintToUse, colW - 6f)
            val textX = when (col.align) {
                Paint.Align.LEFT -> x + 3.5f
                Paint.Align.CENTER -> x + (colW / 2f)
                Paint.Align.RIGHT -> x + colW - 3.5f
            }
            canvas.drawText(clipped, textX, baseline, paintToUse)
            x += colW
        }
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (maxWidth <= 4f || text.isEmpty()) return ""
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
            end--
        }
        return text.substring(0, end) + ellipsis
    }

    // -------------------------------------------------------------------------
    // 2. NATIVE OOXML EXCEL (.xlsx) WORKBOOK GENERATOR WITH FORMULAS & STYLING
    // -------------------------------------------------------------------------
    private fun generateXlsxBytes(
        reports: List<ProductionReport>,
        titleSubtitle: String,
        preparedBy: String
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", contentTypesXml())
            writeZipEntry(zip, "_rels/.rels", rootRelsXml())
            writeZipEntry(zip, "xl/workbook.xml", workbookXml())
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml())
            writeZipEntry(zip, "xl/styles.xml", stylesXml())
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildWorksheetXml(reports, titleSubtitle, preparedBy))
        }
        return baos.toByteArray()
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun xmlEscape(raw: String): String = buildString(raw.length + 16) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
            }
        }
    }

    private fun inlineStrCell(colLetter: String, rowIdx: Int, value: String, styleId: Int): String =
        """<c r="$colLetter$rowIdx" t="inlineStr" s="$styleId"><is><t>${xmlEscape(value)}</t></is></c>"""

    private fun numCell(colLetter: String, rowIdx: Int, value: String, styleId: Int): String =
        """<c r="$colLetter$rowIdx" t="n" s="$styleId"><v>$value</v></c>"""

    private fun formulaCell(colLetter: String, rowIdx: Int, formula: String, cachedValue: String, styleId: Int): String =
        """<c r="$colLetter$rowIdx" s="$styleId"><f>${xmlEscape(formula)}</f><v>$cachedValue</v></c>"""

    private fun buildWorksheetXml(
        reports: List<ProductionReport>,
        titleSubtitle: String,
        preparedBy: String
    ): String {
        val generatedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val sb = StringBuilder(8192)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"><pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        sb.append("""<cols>""")
        val widths = listOf(13, 12, 22, 24, 14, 18, 12, 13, 12, 12, 10, 13, 13, 13, 14, 20, 32)
        widths.forEachIndexed { idx, w ->
            val colNum = idx + 1
            sb.append("""<col min="$colNum" max="$colNum" width="$w" customWidth="1"/>""")
        }
        sb.append("""</cols><sheetData>""")

        // Row 1: Title
        sb.append("""<row r="1" ht="26" customHeight="1">""")
        sb.append(inlineStrCell("A", 1, "PRODLOG — DAILY PRODUCTION REPORT", 1))
        sb.append("""</row>""")

        // Row 2: Subtitle / Metadata
        sb.append("""<row r="2" ht="18" customHeight="1">""")
        sb.append(
            inlineStrCell(
                "A",
                2,
                "$titleSubtitle | Entries: ${reports.size} | Prepared By: ${preparedBy.ifBlank { "Supervisor" }} | Generated: $generatedAt",
                2
            )
        )
        sb.append("""</row>""")

        // Row 3: Blank spacer
        sb.append("""<row r="3"/>""")

        // Row 4: Table Headers
        val headers = listOf(
            "Date", "Shift", "Machine / Line", "Product Name", "Batch No.", "Operator",
            "Target Qty", "Produced Qty", "Rejected Qty", "Good Qty", "Unit",
            "Efficiency %", "Quality Yield %", "Runtime (min)", "Downtime (min)",
            "Downtime Reason", "Remarks"
        )
        val colLetters = listOf("A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q")
        sb.append("""<row r="4" ht="22" customHeight="1">""")
        headers.forEachIndexed { idx, h ->
            sb.append(inlineStrCell(colLetters[idx], 4, h, 3))
        }
        sb.append("""</row>""")

        // Data Rows starting at Row 5
        val startRow = 5
        reports.forEachIndexed { idx, r ->
            val rowNum = startRow + idx
            val effRatio = if (r.targetQty > 0L) r.producedQty.toDouble() / r.targetQty.toDouble() else 0.0
            val yieldRatio = if (r.producedQty > 0L) r.goodQty.toDouble() / r.producedQty.toDouble() else 1.0
            sb.append("""<row r="$rowNum">""")
            sb.append(inlineStrCell("A", rowNum, r.reportDate, 4))
            sb.append(inlineStrCell("B", rowNum, "${r.shiftType.label} (${r.shiftType.code})", 4))
            sb.append(inlineStrCell("C", rowNum, r.lineOrMachine, 4))
            sb.append(inlineStrCell("D", rowNum, r.productName, 4))
            sb.append(inlineStrCell("E", rowNum, r.batchNumber, 4))
            sb.append(inlineStrCell("F", rowNum, r.operatorName, 4))
            sb.append(numCell("G", rowNum, r.targetQty.toString(), 5))
            sb.append(numCell("H", rowNum, r.producedQty.toString(), 5))
            sb.append(numCell("I", rowNum, r.rejectedQty.toString(), 5))
            sb.append(formulaCell("J", rowNum, "MAX(0,H$rowNum-I$rowNum)", r.goodQty.toString(), 5))
            sb.append(inlineStrCell("K", rowNum, r.unit, 4))
            sb.append(formulaCell("L", rowNum, "IF(G$rowNum>0,H$rowNum/G$rowNum,0)", String.format(Locale.US, "%.4f", effRatio), 6))
            sb.append(formulaCell("M", rowNum, "IF(H$rowNum>0,J$rowNum/H$rowNum,1)", String.format(Locale.US, "%.4f", yieldRatio), 6))
            sb.append(numCell("N", rowNum, r.runtimeMinutes.toString(), 5))
            sb.append(numCell("O", rowNum, r.downtimeMinutes.toString(), 5))
            sb.append(inlineStrCell("P", rowNum, r.downtimeReason, 4))
            sb.append(inlineStrCell("Q", rowNum, r.remarks, 4))
            sb.append("""</row>""")
        }

        // Totals Row
        val endRow = startRow + reports.size - 1
        val totalRow = endRow + 1
        val totalTarget = reports.sumOf { it.targetQty }
        val totalProduced = reports.sumOf { it.producedQty }
        val totalRejected = reports.sumOf { it.rejectedQty }
        val totalGood = reports.sumOf { it.goodQty }
        val totalRuntime = reports.sumOf { it.runtimeMinutes }
        val totalDowntime = reports.sumOf { it.downtimeMinutes }
        val totalEff = if (totalTarget > 0L) totalProduced.toDouble() / totalTarget.toDouble() else 0.0
        val totalYield = if (totalProduced > 0L) totalGood.toDouble() / totalProduced.toDouble() else 1.0

        sb.append("""<row r="$totalRow" ht="22" customHeight="1">""")
        sb.append(inlineStrCell("A", totalRow, "TOTALS", 7))
        sb.append(inlineStrCell("B", totalRow, "${reports.size} Shifts", 7))
        sb.append(inlineStrCell("C", totalRow, "", 7))
        sb.append(inlineStrCell("D", totalRow, "", 7))
        sb.append(inlineStrCell("E", totalRow, "", 7))
        sb.append(inlineStrCell("F", totalRow, "", 7))
        sb.append(formulaCell("G", totalRow, "SUM(G$startRow:G$endRow)", totalTarget.toString(), 8))
        sb.append(formulaCell("H", totalRow, "SUM(H$startRow:H$endRow)", totalProduced.toString(), 8))
        sb.append(formulaCell("I", totalRow, "SUM(I$startRow:I$endRow)", totalRejected.toString(), 8))
        sb.append(formulaCell("J", totalRow, "SUM(J$startRow:J$endRow)", totalGood.toString(), 8))
        sb.append(inlineStrCell("K", totalRow, "", 7))
        sb.append(formulaCell("L", totalRow, "IF(G$totalRow>0,H$totalRow/G$totalRow,0)", String.format(Locale.US, "%.4f", totalEff), 9))
        sb.append(formulaCell("M", totalRow, "IF(H$totalRow>0,J$totalRow/H$totalRow,1)", String.format(Locale.US, "%.4f", totalYield), 9))
        sb.append(formulaCell("N", totalRow, "SUM(N$startRow:N$endRow)", totalRuntime.toString(), 8))
        sb.append(formulaCell("O", totalRow, "SUM(O$startRow:O$endRow)", totalDowntime.toString(), 8))
        sb.append(inlineStrCell("P", totalRow, "", 7))
        sb.append(inlineStrCell("Q", totalRow, "", 7))
        sb.append("""</row>""")

        sb.append("""</sheetData>""")
        sb.append("""<mergeCells count="2"><mergeCell ref="A1:Q1"/><mergeCell ref="A2:Q2"/></mergeCells>""")
        sb.append("""</worksheet>""")
        return sb.toString()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Daily Production Report" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F172A"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1E293B"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE2E8F0"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="10">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="0" xfId="0" applyFill="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="3" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
    <xf numFmtId="10" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="3" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyNumberFormat="1" applyBorder="1"/>
    <xf numFmtId="10" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyNumberFormat="1" applyBorder="1"/>
  </cellXfs>
</styleSheet>"""
}
