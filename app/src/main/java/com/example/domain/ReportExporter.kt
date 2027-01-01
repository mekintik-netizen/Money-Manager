package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.model.BankAccount
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentTransaction
import com.example.data.model.PortfolioSummary
import com.example.data.model.ReportType
import com.example.data.model.TransactionType
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ReportTableData(
    val title: String,
    val subtitle: String,
    val generatedDate: String,
    val summaryMetrics: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<List<String>>
)

object ReportExporter {

    fun buildReportData(
        reportType: ReportType,
        summary: PortfolioSummary,
        investments: List<Investment>,
        transactions: List<InvestmentTransaction>,
        accounts: List<BankAccount>
    ): ReportTableData {
        val today = InrFormatter.todayIso()
        val baseSummary = listOf(
            "Total Invested Principal" to InrFormatter.format(summary.totalInvestedPrincipal, true),
            "Current Portfolio Value" to InrFormatter.format(summary.totalCurrentValue, true),
            "Unrealized P&L" to "${InrFormatter.formatSigned(summary.unrealizedProfit, true)} (${InrFormatter.formatPercent(summary.unrealizedProfitPercent, true)})",
            "Realized Profit" to InrFormatter.formatSigned(summary.realizedProfit, true),
            "Income (Div/Int/Rent)" to InrFormatter.format(summary.totalIncomeReceived, true),
            "Fees & Taxes" to InrFormatter.format(summary.totalFeesAndTaxes, true),
            "Portfolio XIRR" to (summary.portfolioXirrPercent?.let { InrFormatter.formatPercent(it, true) } ?: "N/A")
        )

        return when (reportType) {
            ReportType.COMPLETE -> ReportTableData(
                title = reportType.title,
                subtitle = "MY MONEY MANAGER • Complete INR Investment Portfolio",
                generatedDate = today,
                summaryMetrics = baseSummary + ("Bank / Cash Balance" to InrFormatter.format(summary.totalBankCashBalance, true)),
                headers = listOf("Asset Name", "Category", "Status", "Principal (₹)", "Current Value (₹)", "Unrealized P&L (₹)", "Price Source"),
                rows = investments.map { inv ->
                    listOf(
                        inv.name,
                        inv.categoryDisplayLabel,
                        inv.statusEnum.displayName,
                        InrFormatter.format(inv.investedPrincipal),
                        InrFormatter.format(inv.currentValue),
                        InrFormatter.formatSigned(inv.unrealizedProfit),
                        "${inv.priceSourceEnum.displayName} (${inv.priceUpdatedDate})"
                    )
                }
            )

            ReportType.MONTHLY -> {
                val byMonth = transactions
                    .filter { it.txDate.length >= 7 }
                    .groupBy { it.txDate.take(7) }
                    .toSortedMap(compareByDescending { it })
                ReportTableData(
                    title = reportType.title,
                    subtitle = "Month-wise Investment Inflows, Redemptions & Income",
                    generatedDate = today,
                    summaryMetrics = listOf(
                        "Current Month Invested" to InrFormatter.format(summary.monthlyInvestmentCurrentMonth, true),
                        "Active Monthly SIP Total" to InrFormatter.format(summary.activeMonthlySipTotal, true),
                        "Months Recorded" to byMonth.size.toString()
                    ),
                    headers = listOf("Month", "Invested (₹)", "Redeemed (₹)", "Income (₹)", "Fees/Tax (₹)", "Tx Count"),
                    rows = byMonth.map { (ym, txs) ->
                        val inv = txs.filter { it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT }.sumOf { it.amount }
                        val red = txs.filter { it.txTypeEnum == TransactionType.SELL }.sumOf { it.amount }
                        val inc = txs.filter { it.txTypeEnum in listOf(TransactionType.DIVIDEND, TransactionType.INTEREST, TransactionType.COUPON, TransactionType.RENTAL) }.sumOf { it.amount }
                        val fees = txs.sumOf { if (it.txTypeEnum == TransactionType.FEE_TAX) it.amount + it.fees else it.fees }
                        listOf(ym, InrFormatter.format(inv), InrFormatter.format(red), InrFormatter.format(inc), InrFormatter.format(fees), txs.size.toString())
                    }
                )
            }

            ReportType.YEARLY -> ReportTableData(
                title = reportType.title,
                subtitle = "Year-wise Capital Deployed, Redemptions & Realized Gains",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Current Year Invested" to InrFormatter.format(summary.yearlyInvestmentCurrentYear, true),
                    "Total Realized Profit" to InrFormatter.formatSigned(summary.realizedProfit, true),
                    "Total Income Received" to InrFormatter.format(summary.totalIncomeReceived, true)
                ),
                headers = listOf("Year", "Invested (₹)", "Redeemed (₹)", "Realized P&L (₹)", "Income (₹)", "Fees/Tax (₹)"),
                rows = summary.yearPerformance.map { yp ->
                    listOf(
                        yp.year,
                        InrFormatter.format(yp.totalInvested),
                        InrFormatter.format(yp.totalRedeemed),
                        InrFormatter.formatSigned(yp.realizedProfit),
                        InrFormatter.format(yp.incomeReceived),
                        InrFormatter.format(yp.feesAndTaxes)
                    )
                }
            )

            ReportType.SIP_PERFORMANCE -> {
                val mfs = investments.filter { it.categoryEnum == InvestmentCategory.MUTUAL_FUND && it.isCurrentlyHeld }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "Currently Held Mutual Funds & SIP Performance Summary",
                    generatedDate = today,
                    summaryMetrics = listOf(
                        "Active Monthly SIP" to InrFormatter.format(summary.activeMonthlySipTotal, true),
                        "MF Invested" to InrFormatter.format(mfs.sumOf { it.investedPrincipal }, true),
                        "MF Current Value" to InrFormatter.format(mfs.sumOf { it.currentValue }, true)
                    ),
                    headers = listOf("Fund Name", "Status", "Monthly SIP (₹)", "Units", "NAV (₹)", "Invested (₹)", "Current Value (₹)"),
                    rows = mfs.map { mf ->
                        listOf(
                            mf.name,
                            mf.statusEnum.displayName,
                            InrFormatter.format(mf.monthlySipAmount),
                            InrFormatter.formatUnits(mf.unitsOrQuantity),
                            InrFormatter.format(mf.currentUnitPrice, true),
                            InrFormatter.format(mf.investedPrincipal),
                            InrFormatter.format(mf.currentValue)
                        )
                    }
                )
            }

            ReportType.STOCK_PORTFOLIO -> {
                val stocks = investments.filter { it.categoryEnum == InvestmentCategory.STOCK }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "NSE / BSE Equity Holdings & Realized/Unrealized Gains",
                    generatedDate = today,
                    summaryMetrics = listOf(
                        "Equity Principal" to InrFormatter.format(stocks.sumOf { it.investedPrincipal }, true),
                        "Equity Value" to InrFormatter.format(stocks.sumOf { it.currentValue }, true),
                        "Realized Equity P&L" to InrFormatter.formatSigned(stocks.sumOf { it.realizedProfit }, true)
                    ),
                    headers = listOf("Stock", "Exchange", "Qty", "Avg Buy (₹)", "Current (₹)", "Unrealized (₹)", "Realized (₹)"),
                    rows = stocks.map { st ->
                        listOf(
                            "${st.name} (${st.symbol})",
                            st.exchange.ifBlank { "NSE" },
                            InrFormatter.formatUnits(st.unitsOrQuantity),
                            InrFormatter.format(st.avgBuyPrice, true),
                            InrFormatter.format(st.currentUnitPrice, true),
                            InrFormatter.formatSigned(st.unrealizedProfit),
                            InrFormatter.formatSigned(st.realizedProfit)
                        )
                    }
                )
            }

            ReportType.GOLD_SILVER -> {
                val metals = investments.filter { it.categoryEnum == InvestmentCategory.GOLD_SILVER }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "Physical Gold, Digital Gold, Gold ETFs & Silver Holdings",
                    generatedDate = today,
                    summaryMetrics = listOf(
                        "Total Grams" to "${InrFormatter.formatUnits(metals.sumOf { it.unitsOrQuantity })} g",
                        "Invested Value" to InrFormatter.format(metals.sumOf { it.investedPrincipal }, true),
                        "Estimated Value" to InrFormatter.format(metals.sumOf { it.currentValue }, true)
                    ),
                    headers = listOf("Asset", "Type", "Grams", "Buy/g (₹)", "Est/g (₹)", "Invested (₹)", "Est. Value (₹)"),
                    rows = metals.map { m ->
                        listOf(
                            m.name,
                            m.subType.ifBlank { "Gold" },
                            "${InrFormatter.formatUnits(m.unitsOrQuantity)} g",
                            InrFormatter.format(m.avgBuyPrice),
                            InrFormatter.format(m.currentUnitPrice),
                            InrFormatter.format(m.investedPrincipal),
                            InrFormatter.format(m.currentValue)
                        )
                    }
                )
            }

            ReportType.FD_RD -> {
                val deposits = investments.filter { it.categoryEnum == InvestmentCategory.FD_RD }
                ReportTableData(
                    title = reportType.title,
                    subtitle = "Fixed Deposits & Recurring Deposits Schedule",
                    generatedDate = today,
                    summaryMetrics = listOf(
                        "Total Principal" to InrFormatter.format(deposits.sumOf { it.investedPrincipal }, true),
                        "Maturity / Current Val" to InrFormatter.format(deposits.sumOf { it.currentValue }, true),
                        "Interest Earned" to InrFormatter.format(deposits.sumOf { it.incomeReceived + it.unrealizedProfit }, true)
                    ),
                    headers = listOf("Bank / Deposit", "Type", "Rate %", "Compounding", "Principal (₹)", "Current/Mat (₹)", "Maturity Date"),
                    rows = deposits.map { d ->
                        listOf(
                            "${d.institution.ifBlank { d.name }} (${d.name})",
                            d.subType.ifBlank { "FD" },
                            InrFormatter.formatPercent(d.expectedReturnRate),
                            d.compoundingEnum.displayName,
                            InrFormatter.format(d.investedPrincipal),
                            InrFormatter.format(d.currentValue),
                            d.maturityDate.ifBlank { "—" }
                        )
                    }
                )
            }

            ReportType.PROFIT_LOSS -> ReportTableData(
                title = reportType.title,
                subtitle = "Strict Separation of Principal, Appreciation, Realized Gains, Income & Fees",
                generatedDate = today,
                summaryMetrics = baseSummary,
                headers = listOf("Investment", "Principal (₹)", "Market Val (₹)", "Unrealized (₹)", "Realized (₹)", "Div/Int/Rent (₹)", "Fees/Tax (₹)"),
                rows = investments.map { inv ->
                    listOf(
                        inv.name,
                        InrFormatter.format(inv.investedPrincipal),
                        InrFormatter.format(inv.currentValue),
                        InrFormatter.formatSigned(inv.unrealizedProfit),
                        InrFormatter.formatSigned(inv.realizedProfit),
                        InrFormatter.format(inv.incomeReceived),
                        InrFormatter.format(inv.feesAndTaxes)
                    )
                }
            )

            ReportType.ASSET_ALLOCATION -> ReportTableData(
                title = reportType.title,
                subtitle = "Category-wise Allocation & Performance Concentration",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Total Portfolio Value" to InrFormatter.format(summary.totalCurrentValue, true),
                    "Categories Held" to summary.categoryBreakdown.size.toString(),
                    "Accounts Linked" to accounts.size.toString()
                ),
                headers = listOf("Category", "Holdings", "Invested (₹)", "Current Value (₹)", "Allocation %", "Unrealized P&L (₹)"),
                rows = summary.categoryBreakdown.map { c ->
                    listOf(
                        c.label,
                        c.count.toString(),
                        InrFormatter.format(c.investedPrincipal),
                        InrFormatter.format(c.currentValue),
                        InrFormatter.formatPercent(c.allocationPercent),
                        InrFormatter.formatSigned(c.unrealizedProfit)
                    )
                }
            )
        }
    }

    fun exportToPdf(context: Context, report: ReportTableData): File {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = report.title.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val outFile = File(reportsDir, "${safeName}_${report.generatedDate}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 842 // A4 landscape for crisp financial tables
        val pageHeight = 595
        val margin = 36f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B2E26")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4D5E57")
            textSize = 10f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#0B2E26")
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111D19")
            textSize = 9f
        }
        val altRowPaint = Paint().apply {
            color = Color.parseColor("#F5F3EC")
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#D8D3C5")
            strokeWidth = 0.8f
        }
        val metricLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4D5E57")
            textSize = 8.5f
        }
        val metricValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B2E26")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = margin + 16f

        fun drawHeaderBlock() {
            canvas.drawText("MY MONEY MANAGER — ${report.title}", margin, y, titlePaint)
            y += 15f
            canvas.drawText("${report.subtitle}   |   Generated: ${report.generatedDate}   |   Currency: INR (₹)", margin, y, subtitlePaint)
            y += 12f
            canvas.drawLine(margin, y, pageWidth - margin, y, borderPaint)
            y += 16f
        }

        drawHeaderBlock()

        // Summary metrics grid (4 per row)
        val colWidthMetric = (pageWidth - 2 * margin) / 4f
        report.summaryMetrics.chunked(4).forEach { chunk ->
            chunk.forEachIndexed { idx, (label, value) ->
                val x = margin + idx * colWidthMetric
                canvas.drawText(label, x, y, metricLabelPaint)
                canvas.drawText(value, x, y + 13f, metricValuePaint)
            }
            y += 30f
        }
        y += 6f

        // Table Header
        val usableWidth = pageWidth - 2 * margin
        val colCount = report.headers.size.coerceAtLeast(1)
        val colWidth = usableWidth / colCount

        fun drawTableHeader() {
            canvas.drawRect(margin, y, pageWidth - margin, y + 22f, headerBgPaint)
            report.headers.forEachIndexed { idx, h ->
                val x = margin + idx * colWidth + 4f
                canvas.drawText(truncate(h, 20), x, y + 14f, headerTextPaint)
            }
            y += 22f
        }

        drawTableHeader()

        if (report.rows.isEmpty()) {
            canvas.drawText("No records available for this report period.", margin + 6f, y + 18f, subtitlePaint)
        } else {
            report.rows.forEachIndexed { rowIdx, row ->
                if (y > pageHeight - margin - 32f) {
                    canvas.drawText("Page $pageNum • Financial data reflects manual/estimated/recorded entries. Future projections are estimates.", margin, pageHeight - 16f, subtitlePaint)
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin + 16f
                    drawHeaderBlock()
                    drawTableHeader()
                }
                val isTotalRow = row.firstOrNull()?.equals("TOTAL", ignoreCase = true) == true
                if (isTotalRow) {
                    val totalBgPaint = Paint().apply { color = Color.parseColor("#E6EFEA") }
                    canvas.drawRect(margin, y, pageWidth - margin, y + 22f, totalBgPaint)
                } else if (rowIdx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + 20f, altRowPaint)
                }
                val rowPaint = if (isTotalRow) {
                    Paint(cellPaint).apply {
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        color = Color.parseColor("#0B2E26")
                    }
                } else {
                    cellPaint
                }
                val maxCharsByCol = ((colWidth - 8f) / 4.8f).toInt().coerceIn(16, 32)
                row.forEachIndexed { cIdx, cell ->
                    val x = margin + cIdx * colWidth + 4f
                    canvas.drawText(truncate(cell, maxCharsByCol), x, y + 14f, rowPaint)
                }
                val rowH = if (isTotalRow) 22f else 20f
                canvas.drawLine(margin, y + rowH, pageWidth - margin, y + rowH, borderPaint)
                y += rowH
            }
        }

        canvas.drawText("Page $pageNum • Generated by MY MONEY MANAGER • INR (₹) • Manual/Estimated valuations clearly marked.", margin, pageHeight - 16f, subtitlePaint)
        pdf.finishPage(page)

        FileOutputStream(outFile).use { fos ->
            pdf.writeTo(fos)
        }
        pdf.close()
        return outFile
    }

    // Generates a genuine OOXML Excel (.xlsx) workbook with Summary + Report Details sheets
    fun exportToExcelXlsx(context: Context, report: ReportTableData): File {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = report.title.lowercase().replace(Regex("[^a-z0-9]+"), "_")
        val outFile = File(reportsDir, "${safeName}_${report.generatedDate}.xlsx")

        val sheet1Rows = mutableListOf<List<String>>()
        sheet1Rows.add(listOf("MY MONEY MANAGER", report.title))
        sheet1Rows.add(listOf("Subtitle", report.subtitle))
        sheet1Rows.add(listOf("Generated Date", report.generatedDate))
        sheet1Rows.add(listOf("Currency", "INR (₹)"))
        sheet1Rows.add(emptyList())
        sheet1Rows.add(listOf("Summary Metric", "Value"))
        report.summaryMetrics.forEach { (k, v) -> sheet1Rows.add(listOf(k, v)) }

        val sheet2Rows = mutableListOf<List<String>>()
        sheet2Rows.add(report.headers)
        sheet2Rows.addAll(report.rows)

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            writeZipEntry(
                zip, "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
            )
            writeZipEntry(
                zip, "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip, "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Summary" sheetId="1" r:id="rId1"/>
    <sheet name="Details" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""
            )
            writeZipEntry(
                zip, "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zip, "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1"><border/></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
            )
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildWorksheetXml(sheet1Rows))
            writeZipEntry(zip, "xl/worksheets/sheet2.xml", buildWorksheetXml(sheet2Rows))
        }
        return outFile
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun buildWorksheetXml(rows: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            sb.append("""<row r="$rowNum">""")
            row.forEachIndexed { cIdx, cell ->
                val colRef = columnLetter(cIdx) + rowNum
                val style = if (rIdx == 0) """ s="1"""" else ""
                sb.append("""<c r="$colRef" t="inlineStr"$style><is><t>${escapeXml(cell)}</t></is></c>""")
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun columnLetter(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = n / 26 - 1
        }
        return sb.toString()
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun truncate(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max - 1) + "…"
}
