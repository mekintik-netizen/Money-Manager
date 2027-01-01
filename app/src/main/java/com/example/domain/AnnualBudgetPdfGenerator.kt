package com.example.domain

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object AnnualBudgetPdfGenerator {

    fun generateAnnualBudgetPdf(
        context: Context,
        report: AnnualBudgetReport
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeKey = report.periodKey.replace(Regex("[^0-9A-Za-z\\-]"), "_")
        val outFile = File(dir, "annual_budget_report_${safeKey}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 Portrait
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - 2f * margin
        val bottomLimit = pageHeight - 44f

        val navyDeep = Color.parseColor("#00132A")
        val navyMid = Color.parseColor("#0A2458")
        val gold = Color.parseColor("#C8A24A")
        val goldBright = Color.parseColor("#FDE68A")
        val iceBlue = Color.parseColor("#EEF5FC")
        val zebra = Color.parseColor("#F7F9FC")
        val green = Color.parseColor("#15803D")
        val amber = Color.parseColor("#B45309")
        val red = Color.parseColor("#B91C1C")
        val textDark = Color.parseColor("#0F172A")
        val textMuted = Color.parseColor("#475569")

        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DBEAFE")
            textSize = 8.8f
        }
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 8.2f
        }
        val cellBold = Paint(cellPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val cellMuted = Paint(cellPaint).apply { color = textMuted; textSize = 7.4f }
        val cellRightBold = Paint(cellBold).apply { textAlign = Paint.Align.RIGHT }

        fun drawFooter(canvas: Canvas, pageNum: Int) {
            canvas.drawLine(margin, pageHeight - 28f, pageWidth - margin, pageHeight - 28f, borderPaint)
            canvas.drawText(
                "Annual Budget Report • ${report.periodLabel} • Generated ${SoundOrderBillPdfGenerator.formatDisplayDate(InrFormatter.todayIso())}",
                margin,
                pageHeight - 15f,
                cellMuted
            )
            canvas.drawText(
                "Page $pageNum",
                pageWidth - margin,
                pageHeight - 15f,
                Paint(cellMuted).apply { textAlign = Paint.Align.RIGHT }
            )
        }

        // --- PAGE 1: Header, KPI Cards, 12-Month Breakdown Table ---
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas

        val headerH = 68f
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), headerH, Paint().apply { color = navyDeep })
        canvas.drawRect(0f, headerH, pageWidth.toFloat(), headerH + 3.5f, Paint().apply { color = gold })

        canvas.drawText("ANNUAL BUDGET REPORT • વાર્ષિક બજેટ", margin, 29f, titlePaint)
        canvas.drawText(
            "${report.periodLabel}  •  ${if (report.isCustomOverallTarget) "Custom Yearly Target" else "Auto 12-Month Budget Sum"}",
            margin,
            48f,
            subPaint
        )
        canvas.drawText(
            report.shortPeriodTitle.uppercase(),
            pageWidth - margin,
            29f,
            Paint(titlePaint).apply { textSize = 13f; color = goldBright; textAlign = Paint.Align.RIGHT }
        )
        canvas.drawText(
            "Over-budget months: ${report.overBudgetMonthCount}  •  Txns: ${report.totalTransactions}",
            pageWidth - margin,
            47f,
            Paint(subPaint).apply { textAlign = Paint.Align.RIGHT }
        )

        var y = headerH + 18f

        // 4 Summary KPI Tiles
        val tileGap = 8f
        val tileW = (contentWidth - tileGap * 3f) / 4f
        val tileH = 46f
        val remText = report.remainingOrExceeded?.let {
            if (it >= 0.0) "+${InrFormatter.format(it, true)}" else InrFormatter.format(it, true)
        } ?: "—"
        val remColor = when {
            report.remainingOrExceeded == null -> navyMid
            report.remainingOrExceeded >= 0.0 -> green
            else -> red
        }
        val kpis = listOf(
            Triple("ANNUAL LIMIT", report.effectiveOverallLimit?.let { InrFormatter.format(it, true) } ?: "Not Set", navyMid),
            Triple("TOTAL SPENT", InrFormatter.format(report.totalSpent, true), red),
            Triple(if ((report.remainingOrExceeded ?: 0.0) >= 0.0) "SAVED / REMAINING" else "EXCEEDED BY", remText, remColor),
            Triple("MONTHLY AVG", InrFormatter.format(report.monthlyAverageSpent, true), navyDeep)
        )
        kpis.forEachIndexed { idx, (label, value, accentColor) ->
            val left = margin + idx * (tileW + tileGap)
            val rect = RectF(left, y, left + tileW, topYPlus(y, tileH))
            canvas.drawRoundRect(rect, 5f, 5f, Paint().apply { color = iceBlue })
            canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
            canvas.drawText(
                label,
                left + 8f,
                y + 15f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = textMuted
                    textSize = 6.7f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
            )
            canvas.drawText(
                value,
                left + 8f,
                y + 33f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    textSize = 10.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
            )
        }
        y += tileH + 16f

        // 12-Month Breakdown Table
        canvas.drawText(
            "12-MONTH SPEND VS BUDGET (માસિક સરખામણી)",
            margin,
            y + 8f,
            Paint(cellBold).apply { color = navyMid; textSize = 9.5f }
        )
        y += 14f

        val colMonth = margin + 8f
        val colLimitEnd = margin + 220f
        val colSpentEnd = margin + 312f
        val colVarEnd = margin + 406f
        val colPctEnd = margin + 462f
        val colStatusEnd = pageWidth - margin - 8f

        canvas.drawRect(margin, y, pageWidth - margin, y + 22f, Paint().apply { color = navyMid })
        canvas.drawText("MONTH", colMonth, y + 14.5f, thPaint)
        canvas.drawText("LIMIT (₹)", colLimitEnd, y + 14.5f, thRight)
        canvas.drawText("SPENT (₹)", colSpentEnd, y + 14.5f, thRight)
        canvas.drawText("VARIANCE (₹)", colVarEnd, y + 14.5f, thRight)
        canvas.drawText("USED", colPctEnd, y + 14.5f, thRight)
        canvas.drawText("STATUS", colStatusEnd, y + 14.5f, thRight)
        y += 22f

        val rowH = 21f
        report.months.forEachIndexed { idx, row ->
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, pageWidth - margin, y + rowH, Paint().apply { color = zebra })
            }
            canvas.drawRect(margin, y, pageWidth - margin, y + rowH, borderPaint)
            val ty = y + 14f
            canvas.drawText(row.fullMonthLabel, colMonth, ty, cellBold)
            canvas.drawText(row.budgetLimit?.let { InrFormatter.format(it, true) } ?: "—", colLimitEnd, ty, cellRightBold)
            canvas.drawText(InrFormatter.format(row.spentAmount, true), colSpentEnd, ty, cellRightBold)
            val vColor = when {
                row.variance == null -> textMuted
                row.variance >= 0.0 -> green
                else -> red
            }
            canvas.drawText(
                row.variance?.let { InrFormatter.formatSigned(it, true) } ?: "—",
                colVarEnd,
                ty,
                Paint(cellRightBold).apply { color = vColor }
            )
            canvas.drawText(
                row.usedPercent?.let { InrFormatter.formatPercent(it) } ?: "—",
                colPctEnd,
                ty,
                Paint(cellRightBold).apply { color = textMuted }
            )
            val sColor = when (row.status) {
                MonthlyBudgetStatus.ON_TRACK -> green
                MonthlyBudgetStatus.NEAR_LIMIT -> amber
                MonthlyBudgetStatus.OVER_BUDGET -> red
                MonthlyBudgetStatus.NO_LIMIT -> textMuted
            }
            canvas.drawText(
                row.status.label,
                colStatusEnd,
                ty,
                Paint(cellRightBold).apply { color = sColor; textSize = 7.4f }
            )
            y += rowH
        }

        // Annual Total Row
        canvas.drawRect(margin, y, pageWidth - margin, y + 24f, Paint().apply { color = Color.parseColor("#E2E8F0") })
        canvas.drawRect(margin, y, pageWidth - margin, y + 24f, borderPaint)
        canvas.drawText("TOTAL (${report.shortPeriodTitle})", colMonth, y + 15.5f, cellBold)
        canvas.drawText(report.effectiveOverallLimit?.let { InrFormatter.format(it, true) } ?: "—", colLimitEnd, y + 15.5f, cellRightBold)
        canvas.drawText(InrFormatter.format(report.totalSpent, true), colSpentEnd, y + 15.5f, cellRightBold)
        canvas.drawText(
            report.remainingOrExceeded?.let { InrFormatter.formatSigned(it, true) } ?: "—",
            colVarEnd,
            y + 15.5f,
            Paint(cellRightBold).apply { color = remColor }
        )
        canvas.drawText(
            report.usedPercent?.let { InrFormatter.formatPercent(it) } ?: "—",
            colPctEnd,
            y + 15.5f,
            cellRightBold
        )
        canvas.drawText(
            if (report.isCustomOverallTarget) "Custom Cap" else "12m Sum",
            colStatusEnd,
            y + 15.5f,
            Paint(cellRightBold).apply { color = navyMid; textSize = 7.4f }
        )
        y += 38f

        // Category-Wise Breakdown Table (paginates if needed)
        val visibleCats = report.categories.filter { it.spentAmount > 0.0 || it.effectiveLimit != null }
        fun drawCatHeader(c: Canvas, topY: Float): Float {
            c.drawRect(margin, topY, pageWidth - margin, topY + 22f, Paint().apply { color = navyDeep })
            c.drawText("CATEGORY (શ્રેણી)", colMonth, topY + 14.5f, thPaint)
            c.drawText("LIMIT (₹)", colLimitEnd, topY + 14.5f, thRight)
            c.drawText("SPENT (₹)", colSpentEnd, topY + 14.5f, thRight)
            c.drawText("VARIANCE (₹)", colVarEnd, topY + 14.5f, thRight)
            c.drawText("SHARE", colPctEnd, topY + 14.5f, thRight)
            c.drawText("TYPE", colStatusEnd, topY + 14.5f, thRight)
            return topY + 22f
        }

        if (y + 52f > bottomLimit) {
            drawFooter(canvas, pageNum)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = 36f
        }

        canvas.drawText(
            "CATEGORY-WISE ANNUAL BREAKDOWN (કેટેગરી મુજબ વાર્ષિક ખર્ચ)",
            margin,
            y + 8f,
            Paint(cellBold).apply { color = navyMid; textSize = 9.5f }
        )
        y += 14f
        y = drawCatHeader(canvas, y)

        if (visibleCats.isEmpty()) {
            canvas.drawRect(margin, y, pageWidth - margin, y + 28f, borderPaint)
            canvas.drawText(
                "No category expenses or budgets recorded for ${report.periodLabel}.",
                pageWidth / 2f,
                y + 18f,
                Paint(cellMuted).apply { textAlign = Paint.Align.CENTER }
            )
        } else {
            visibleCats.forEachIndexed { idx, cat ->
                if (y + rowH > bottomLimit) {
                    drawFooter(canvas, pageNum)
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = drawCatHeader(canvas, 34f)
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowH, Paint().apply { color = zebra })
                }
                canvas.drawRect(margin, y, pageWidth - margin, y + rowH, borderPaint)
                val ty = y + 14f
                canvas.drawText(truncate("${cat.category.displayName} (${cat.category.gujaratiLabel})", 26), colMonth, ty, cellBold)
                canvas.drawText(cat.effectiveLimit?.let { InrFormatter.format(it, true) } ?: "—", colLimitEnd, ty, cellRightBold)
                canvas.drawText(InrFormatter.format(cat.spentAmount, true), colSpentEnd, ty, cellRightBold)
                val cvColor = when {
                    cat.variance == null -> textMuted
                    cat.variance >= 0.0 -> green
                    else -> red
                }
                canvas.drawText(
                    cat.variance?.let { InrFormatter.formatSigned(it, true) } ?: "—",
                    colVarEnd,
                    ty,
                    Paint(cellRightBold).apply { color = cvColor }
                )
                canvas.drawText(InrFormatter.formatPercent(cat.sharePercent), colPctEnd, ty, Paint(cellRightBold).apply { color = textMuted })
                canvas.drawText(
                    if (cat.overBudget) "Over" else if (cat.isCustomTarget) "Custom" else "Auto",
                    colStatusEnd,
                    ty,
                    Paint(cellRightBold).apply {
                        color = if (cat.overBudget) red else navyMid
                        textSize = 7.4f
                    }
                )
                y += rowH
            }
        }

        // Projected Run-Rate Note
        if (y + 32f <= bottomLimit) {
            y += 14f
            canvas.drawRoundRect(
                RectF(margin, y, pageWidth - margin, y + 24f),
                5f,
                5f,
                Paint().apply { color = iceBlue }
            )
            canvas.drawText(
                "Projected Full-Year Run-Rate: ${InrFormatter.format(report.projectedYearEndSpent, true)}  •  Active Months: ${report.monthsWithExpenses}/12  •  Over-Budget Categories: ${report.overBudgetCategoryCount}",
                pageWidth / 2f,
                y + 15.5f,
                Paint(cellBold).apply { textAlign = Paint.Align.CENTER; textSize = 8.2f; color = navyDeep }
            )
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)

        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
        return outFile
    }

    fun printAnnualBudgetPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Android Print Service is unavailable on this device.")
        val adapter = AnnualBudgetPrintAdapter(pdfFile = pdfFile, documentName = pdfFile.name)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun shareAnnualBudgetPdf(context: Context, pdfFile: File, chooserTitle: String) {
        ReportExporter.shareFile(context, pdfFile, "application/pdf", chooserTitle)
    }

    private fun topYPlus(y: Float, h: Float): Float = y + h

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}

private class AnnualBudgetPrintAdapter(
    private val pdfFile: File,
    private val documentName: String
) : PrintDocumentAdapter() {

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        try {
            FileInputStream(pdfFile).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    input.copyTo(output)
                }
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.localizedMessage ?: "Unable to print annual budget PDF.")
        }
    }
}
