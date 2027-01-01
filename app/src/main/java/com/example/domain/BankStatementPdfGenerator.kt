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

object BankStatementPdfGenerator {

    fun generateStatementPdf(
        context: Context,
        statement: MonthlyBankStatement,
        accountHolderName: String
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeYm = statement.yearMonth.replace(Regex("[^0-9\\-]"), "_")
        val outFile = File(dir, "bank_statement_${safeYm}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 Portrait
        val pageHeight = 842
        val margin = 26f
        val contentWidth = pageWidth - 2f * margin
        val bottomLimit = pageHeight - 46f

        val navy = Color.parseColor("#0A2458")
        val navyDeep = Color.parseColor("#00132A")
        val gold = Color.parseColor("#C8A24A")
        val iceBlue = Color.parseColor("#EEF5FC")
        val zebraTint = Color.parseColor("#F7F9FC")
        val green = Color.parseColor("#15803D")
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
        val rightGoldBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val rightWhiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
        }
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val thRight = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 7.7f
        }
        val cellBold = Paint(cellPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellMuted = Paint(cellPaint).apply {
            color = textMuted
            textSize = 7.2f
        }
        val cellCredit = Paint(cellBold).apply {
            color = green
            textAlign = Paint.Align.RIGHT
        }
        val cellDebit = Paint(cellBold).apply {
            color = red
            textAlign = Paint.Align.RIGHT
        }
        val cellBalance = Paint(cellBold).apply {
            color = navyDeep
            textAlign = Paint.Align.RIGHT
        }

        // Column X positions
        val colDateX = margin + 4f
        val colPartX = margin + 56f
        val colCatX = margin + 226f
        val colCreditEnd = margin + 362f
        val colDebitEnd = margin + 448f
        val colBalEnd = pageWidth - margin - 6f

        fun drawTableHeader(canvas: Canvas, topY: Float): Float {
            canvas.drawRect(margin, topY, pageWidth - margin, topY + 22f, Paint().apply { color = navy })
            val ty = topY + 14.5f
            canvas.drawText("DATE", colDateX, ty, thPaint)
            canvas.drawText("PARTICULARS (વિગત)", colPartX, ty, thPaint)
            canvas.drawText("CATEGORY", colCatX, ty, thPaint)
            canvas.drawText("CREDIT (+)", colCreditEnd, ty, thRight)
            canvas.drawText("DEBIT (−)", colDebitEnd, ty, thRight)
            canvas.drawText("BALANCE (₹)", colBalEnd, ty, thRight)
            return topY + 22f
        }

        fun drawFooter(canvas: Canvas, pageNum: Int) {
            canvas.drawLine(margin, pageHeight - 30f, pageWidth - margin, pageHeight - 30f, borderPaint)
            canvas.drawText(
                "Month-End Passbook Statement • ${statement.monthLabel} • Generated ${SoundOrderBillPdfGenerator.formatDisplayDate(InrFormatter.todayIso())}",
                margin,
                pageHeight - 16f,
                cellMuted
            )
            canvas.drawText(
                "Page $pageNum",
                pageWidth - margin,
                pageHeight - 16f,
                Paint(cellMuted).apply { textAlign = Paint.Align.RIGHT }
            )
        }

        fun drawSummaryTiles(canvas: Canvas, topY: Float): Float {
            val tileGap = 8f
            val tileW = (contentWidth - tileGap * 3f) / 4f
            val tileH = 44f
            val tiles = listOf(
                Triple("OPENING BALANCE", InrFormatter.format(statement.openingBalance, true), navy),
                Triple("TOTAL CREDIT (+)", "+${InrFormatter.format(statement.totalCredits, true)}", green),
                Triple("TOTAL DEBIT (−)", "-${InrFormatter.format(statement.totalDebits, true)}", red),
                Triple("CLOSING BALANCE", InrFormatter.format(statement.closingBalance, true), navyDeep)
            )
            tiles.forEachIndexed { idx, (label, value, accentColor) ->
                val left = margin + idx * (tileW + tileGap)
                val rect = RectF(left, topY, left + tileW, topY + tileH)
                canvas.drawRoundRect(rect, 5f, 5f, Paint().apply { color = iceBlue })
                canvas.drawRoundRect(rect, 5f, 5f, borderPaint)
                canvas.drawText(
                    label,
                    left + 8f,
                    topY + 15f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = textMuted
                        textSize = 6.8f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                )
                canvas.drawText(
                    value,
                    left + 8f,
                    topY + 32f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = accentColor
                        textSize = 10.5f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                )
            }
            return topY + tileH + 12f
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        // Page 1 Official Bank Statement Header
        val headerH = 68f
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), headerH, Paint().apply { color = navyDeep })
        canvas.drawRect(0f, headerH, pageWidth.toFloat(), headerH + 3.5f, Paint().apply { color = gold })

        canvas.drawText("MONTHLY BANK STATEMENT • બેંક સ્ટેટમેન્ટ", margin, 29f, titlePaint)
        canvas.drawText(
            "Account Holder: ${accountHolderName.ifBlank { "Personal Ledger" }}  •  Income vs Expense Passbook",
            margin,
            47f,
            subPaint
        )
        canvas.drawText(statement.monthLabel.uppercase(), pageWidth - margin, 28f, rightGoldBold)
        canvas.drawText(
            "Entries: ${statement.entries.size} (${statement.creditCount} Cr / ${statement.debitCount} Dr)",
            pageWidth - margin,
            46f,
            rightWhiteSub
        )

        var y = drawSummaryTiles(canvas, headerH + 16f)
        y = drawTableHeader(canvas, y)

        // Opening Balance Row
        canvas.drawRect(margin, y, pageWidth - margin, y + 20f, Paint().apply { color = Color.parseColor("#EEF2FF") })
        canvas.drawRect(margin, y, pageWidth - margin, y + 20f, borderPaint)
        canvas.drawText("01/${statement.yearMonth.takeLast(2)}/${statement.yearMonth.take(4)}", colDateX, y + 13f, cellBold)
        canvas.drawText("OPENING BALANCE (શરૂઆતનું બેલેન્સ)", colPartX, y + 13f, cellBold)
        canvas.drawText("Carry Fwd", colCatX, y + 13f, cellMuted)
        canvas.drawText(InrFormatter.format(statement.openingBalance, true), colBalEnd, y + 13f, cellBalance)
        y += 20f

        val rowH = 22f
        if (statement.entries.isEmpty()) {
            canvas.drawRect(margin, y, pageWidth - margin, y + 34f, borderPaint)
            canvas.drawText(
                "No bank-synced income, expense, or SIP transactions recorded in ${statement.monthLabel}.",
                pageWidth / 2f,
                y + 21f,
                Paint(cellMuted).apply { textAlign = Paint.Align.CENTER; textSize = 9f }
            )
            y += 34f
        } else {
            statement.entries.forEachIndexed { idx, entry ->
                if (y + rowH > bottomLimit) {
                    drawFooter(canvas, pageNum)
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas

                    // Continuation Header
                    canvas.drawRect(0f, 0f, pageWidth.toFloat(), 36f, Paint().apply { color = navyDeep })
                    canvas.drawRect(0f, 36f, pageWidth.toFloat(), 38.5f, Paint().apply { color = gold })
                    canvas.drawText(
                        "BANK STATEMENT (CONTD.) — ${statement.monthLabel}",
                        margin,
                        23f,
                        Paint(titlePaint).apply { textSize = 11.5f }
                    )
                    y = drawTableHeader(canvas, 48f)
                }

                if (idx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowH, Paint().apply { color = zebraTint })
                }
                canvas.drawRect(margin, y, pageWidth - margin, y + rowH, borderPaint)

                val textY = y + 10.5f
                canvas.drawText(SoundOrderBillPdfGenerator.formatDisplayDate(entry.date), colDateX, textY + 2f, cellPaint)
                canvas.drawText(truncate(entry.particulars, 36), colPartX, textY, cellBold)
                canvas.drawText(truncate(entry.accountName, 26), colPartX, textY + 8.5f, cellMuted)
                canvas.drawText(truncate(entry.categoryLabel, 18), colCatX, textY + 2f, cellMuted)
                if (entry.creditAmount > 0.0) {
                    canvas.drawText("+${InrFormatter.format(entry.creditAmount, true)}", colCreditEnd, textY + 2f, cellCredit)
                }
                if (entry.debitAmount > 0.0) {
                    canvas.drawText("-${InrFormatter.format(entry.debitAmount, true)}", colDebitEnd, textY + 2f, cellDebit)
                }
                canvas.drawText(InrFormatter.format(entry.runningBalance, true), colBalEnd, textY + 2f, cellBalance)
                y += rowH
            }
        }

        // Closing Balance Row
        if (y + 26f > bottomLimit) {
            drawFooter(canvas, pageNum)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = drawTableHeader(canvas, 32f)
        }
        canvas.drawRect(margin, y, pageWidth - margin, y + 24f, Paint().apply { color = Color.parseColor("#E2E8F0") })
        canvas.drawRect(margin, y, pageWidth - margin, y + 24f, borderPaint)
        canvas.drawText("CLOSING BALANCE (અંતનું બેલેન્સ)", colPartX, y + 15f, cellBold)
        canvas.drawText("+${InrFormatter.format(statement.totalCredits, true)}", colCreditEnd, y + 15f, cellCredit)
        canvas.drawText("-${InrFormatter.format(statement.totalDebits, true)}", colDebitEnd, y + 15f, cellDebit)
        canvas.drawText(InrFormatter.format(statement.closingBalance, true), colBalEnd, y + 15f, cellBalance)

        y += 38f
        if (y + 26f <= bottomLimit) {
            val netSign = if (statement.netChange >= 0.0) "+" else ""
            val netColor = if (statement.netChange >= 0.0) green else red
            canvas.drawRoundRect(
                RectF(margin, y, pageWidth - margin, y + 24f),
                5f,
                5f,
                Paint().apply { color = iceBlue }
            )
            canvas.drawText(
                "Net Monthly Change (આવક − ખર્ચ):  $netSign${InrFormatter.format(statement.netChange, true)}",
                pageWidth / 2f,
                y + 15.5f,
                Paint(cellBold).apply {
                    textAlign = Paint.Align.CENTER
                    textSize = 9.5f
                    color = netColor
                }
            )
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)

        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
        return outFile
    }

    fun printStatementPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Android Print Service is unavailable on this device.")
        val adapter = StatementPrintAdapter(pdfFile = pdfFile, documentName = pdfFile.name)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun shareStatementPdf(context: Context, pdfFile: File, chooserTitle: String) {
        ReportExporter.shareFile(context, pdfFile, "application/pdf", chooserTitle)
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}

private class StatementPrintAdapter(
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
            callback.onWriteFailed(e.localizedMessage ?: "Unable to print statement PDF.")
        }
    }
}
