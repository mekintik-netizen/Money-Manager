package com.example.domain

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryBreakdown
import com.example.data.model.SalaryMode
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

data class SalarySlipLineItem(
    val label: String,
    val amount: Double
)

data class OfficialSalarySlipData(
    val slipNumber: String,
    val yearMonth: String,
    val monthLabel: String,
    val issueDate: String,
    val companyName: String,
    val companyAddress: String,
    val companyPhone: String,
    val employeeName: String,
    val employeeId: String,
    val designation: String,
    val department: String,
    val bankAccountNo: String,
    val panNumber: String,
    val uanNumber: String,
    val paymentModeLabel: String,
    val isPaidCredited: Boolean,
    val statusStamp: String,
    val calendarDays: Int,
    val workingDays: Int,
    val presentDays: Int,
    val halfDays: Int,
    val paidLeaveDays: Int,
    val unpaidAbsentDays: Double,
    val paidDays: Double,
    val overtimeHours: Double,
    val earnings: List<SalarySlipLineItem>,
    val deductions: List<SalarySlipLineItem>,
    val grossEarnings: Double,
    val totalDeductions: Double,
    val netPayableSalary: Double,
    val amountInEnglishWords: String,
    val amountInGujaratiWords: String,
    val advancesInMonth: List<SalaryAdvance>,
    val remainingAdvanceBalanceAfterMonth: Double = 0.0,
    val uncoveredAdvanceAmount: Double = 0.0,
    val advanceRemainingByGroupId: Map<String, Double> = emptyMap(),
    val notes: String
)

object SalarySlipPdfGenerator {

    fun buildSalarySlipData(
        yearMonth: String,
        summary: AttendanceMonthlySummary,
        salary: SalaryBreakdown,
        config: SalaryAttendanceConfig,
        advancesInMonth: List<SalaryAdvance>,
        isApprovedToBank: Boolean,
        fallbackEmployeeName: String = "",
        allAdvances: List<SalaryAdvance> = advancesInMonth
    ): OfficialSalarySlipData {
        val monthLabel = AttendanceCalculator.formatMonthLabel(yearMonth)
        val slipNo = "SLIP-${yearMonth.replace("-", "")}"
        val basicEarnedBase = if (salary.salaryMode == SalaryMode.DAILY) {
            salary.effectiveDailyRate * salary.totalPaidDays
        } else {
            salary.monthlyBasicSalary
        }

        val earnings = buildList {
            add(
                SalarySlipLineItem(
                    label = if (salary.salaryMode == SalaryMode.DAILY) {
                        "Daily Wages (${String.format(Locale.US, "%.1f", salary.totalPaidDays)} Paid Days)"
                    } else {
                        "Basic Salary (મૂળ પગાર)"
                    },
                    amount = basicEarnedBase
                )
            )
            if (salary.overtimeAmount > 0.0) {
                add(
                    SalarySlipLineItem(
                        label = "Overtime (${String.format(Locale.US, "%.1f", salary.overtimeHours)} hrs)",
                        amount = salary.overtimeAmount
                    )
                )
            }
        }

        val deductions = buildList {
            if (salary.salaryMode == SalaryMode.MONTHLY && salary.absentDeduction > 0.0) {
                add(SalarySlipLineItem("Absent Deduction (ગેરહાજરી)", salary.absentDeduction))
            }
            if (salary.salaryMode == SalaryMode.MONTHLY && salary.halfDayDeduction > 0.0) {
                add(SalarySlipLineItem("Half-Day Deduction (અડધો દિવસ)", salary.halfDayDeduction))
            }
            if (salary.salaryMode == SalaryMode.MONTHLY && salary.unpaidLeaveDeduction > 0.0) {
                add(SalarySlipLineItem("Unpaid Leave Deduction", salary.unpaidLeaveDeduction))
            }
            if (salary.manualOtherDeductions > 0.0) {
                add(SalarySlipLineItem("Other Deductions (અન્ય કપાત)", salary.manualOtherDeductions))
            }
            if (salary.totalSalaryAdvance > 0.0) {
                val emiItems = advancesInMonth.filter { it.isEmiInstallment }
                val oneTimeItems = advancesInMonth.filter { !it.isEmiInstallment }
                if (emiItems.isEmpty()) {
                    add(
                        SalarySlipLineItem(
                            label = "Salary Advance / ઉપાડ (${salary.advanceCount})",
                            amount = salary.totalSalaryAdvance
                        )
                    )
                } else {
                    emiItems.sortedBy { it.emiIndex }.forEach { adv ->
                        val rem = AdvanceEmiCalculator.remainingBalanceForGroupAfterMonth(
                            allAdvances = allAdvances,
                            groupId = adv.emiGroupId,
                            yearMonth = yearMonth
                        )
                        val balSuffix = if (rem > 0.0) " • Bal: ${InrFormatter.format(rem)}" else " • Final"
                        add(
                            SalarySlipLineItem(
                                label = "Advance EMI ${adv.emiIndex}/${adv.emiTotalCount}$balSuffix",
                                amount = adv.amount
                            )
                        )
                    }
                    if (oneTimeItems.isNotEmpty()) {
                        add(
                            SalarySlipLineItem(
                                label = "Other Advance / ઉપાડ (${oneTimeItems.size})",
                                amount = oneTimeItems.sumOf { it.amount }
                            )
                        )
                    }
                }
            }
        }

        val grossEarnings = earnings.sumOf { it.amount }
        val totalDeductions = deductions.sumOf { it.amount }
        val netPayable = salary.finalPayableSalary.coerceAtLeast(0.0)
        val employeeName = config.employeeName.trim()
            .ifBlank { fallbackEmployeeName.trim() }
            .ifBlank { "Employee" }
        val companyName = config.jobCompanyName.trim().ifBlank { "Employer / Company" }
        val notes = config.slipNotes.trim().ifBlank {
            "This is a computer-generated official salary slip for $monthLabel."
        }

        return OfficialSalarySlipData(
            slipNumber = slipNo,
            yearMonth = yearMonth,
            monthLabel = monthLabel,
            issueDate = InrFormatter.todayIso(),
            companyName = companyName,
            companyAddress = config.companyAddress.trim(),
            companyPhone = config.companyPhone.trim(),
            employeeName = employeeName,
            employeeId = config.employeeId.trim(),
            designation = config.designation.trim(),
            department = config.department.trim(),
            bankAccountNo = config.bankAccountNo.trim(),
            panNumber = config.panNumber.trim().uppercase(),
            uanNumber = config.uanNumber.trim(),
            paymentModeLabel = config.paymentModeLabel.trim().ifBlank { "Bank Transfer" },
            isPaidCredited = isApprovedToBank,
            statusStamp = if (isApprovedToBank) "PAID / CREDITED" else "PAYABLE SLIP",
            calendarDays = summary.calendarDaysInMonth,
            workingDays = summary.totalWorkingDays,
            presentDays = summary.presentDays,
            halfDays = summary.halfDays,
            paidLeaveDays = summary.paidLeaveDays,
            unpaidAbsentDays = salary.totalUnpaidDays,
            paidDays = salary.totalPaidDays,
            overtimeHours = salary.overtimeHours,
            earnings = earnings,
            deductions = deductions,
            grossEarnings = grossEarnings,
            totalDeductions = totalDeductions,
            netPayableSalary = netPayable,
            amountInEnglishWords = SoundOrderBillPdfGenerator.amountToIndianWords(netPayable),
            amountInGujaratiWords = SoundOrderBillPdfGenerator.amountToGujaratiWords(netPayable),
            advancesInMonth = advancesInMonth.sortedBy { it.advanceDate },
            remainingAdvanceBalanceAfterMonth = salary.remainingAdvanceBalanceAfterMonth,
            uncoveredAdvanceAmount = salary.uncoveredAdvanceAmount,
            advanceRemainingByGroupId = advancesInMonth
                .filter { it.isEmiInstallment }
                .map { it.emiGroupId }
                .distinct()
                .associateWith { gid ->
                    AdvanceEmiCalculator.remainingBalanceForGroupAfterMonth(
                        allAdvances = allAdvances,
                        groupId = gid,
                        yearMonth = yearMonth
                    )
                },
            notes = notes
        )
    }

    fun generateSalarySlipPdf(context: Context, slip: OfficialSalarySlipData): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeYm = slip.yearMonth.replace(Regex("[^0-9\\-]"), "_")
        val outFile = File(dir, "official_salary_slip_${safeYm}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 Portrait
        val pageHeight = 842
        val margin = 30f
        val contentWidth = pageWidth - 2f * margin

        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
        val canvas: Canvas = page.canvas

        val navyDeep = Color.parseColor("#00132A")
        val navyMid = Color.parseColor("#0A2458")
        val gold = Color.parseColor("#C8A24A")
        val goldBright = Color.parseColor("#FDE68A")
        val iceBlue = Color.parseColor("#EEF5FC")
        val ivoryTint = Color.parseColor("#F8FAFC")
        val green = Color.parseColor("#15803D")
        val red = Color.parseColor("#B91C1C")
        val textDark = Color.parseColor("#0F172A")
        val textMuted = Color.parseColor("#475569")

        val framePaint = Paint().apply {
            color = navyMid
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textMuted
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textDark
            textSize = 9.5f
        }
        val bodyBold = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightBold = Paint(bodyBold).apply { textAlign = Paint.Align.RIGHT }

        // Outer Frame
        val outerRect = RectF(margin - 8f, margin - 8f, pageWidth - margin + 8f, pageHeight - margin + 8f)
        canvas.drawRect(outerRect, framePaint)

        // 1. Official Company Letterhead Header
        val headerTop = margin - 8f
        val headerH = 104f
        canvas.drawRect(outerRect.left, headerTop, outerRect.right, headerTop + headerH, Paint().apply { color = navyDeep })
        canvas.drawRect(outerRect.left, headerTop + headerH, outerRect.right, headerTop + headerH + 4f, Paint().apply { color = gold })

        canvas.drawText(
            truncate(slip.companyName.uppercase(), 34),
            margin + 4f,
            headerTop + 32f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        )
        var hLeftY = headerTop + 50f
        if (slip.companyAddress.isNotBlank()) {
            wrapText(slip.companyAddress, Paint(bodyPaint).apply { textSize = 8.8f }, contentWidth * 0.58f, 2).forEach { line ->
                canvas.drawText(line, margin + 4f, hLeftY, Paint(bodyPaint).apply {
                    color = Color.parseColor("#E2E8F0")
                    textSize = 8.8f
                })
                hLeftY += 13f
            }
        }
        if (slip.companyPhone.isNotBlank()) {
            canvas.drawText(
                "Ph: ${slip.companyPhone}",
                margin + 4f,
                hLeftY + 2f,
                Paint(bodyBold).apply { color = goldBright; textSize = 9.2f }
            )
        }

        val rEdge = pageWidth - margin - 4f
        canvas.drawText(
            "OFFICIAL SALARY SLIP",
            rEdge,
            headerTop + 30f,
            Paint(bodyBold).apply { color = goldBright; textSize = 11f; textAlign = Paint.Align.RIGHT }
        )
        canvas.drawText(
            "સેલરી સ્લીપ • ${slip.monthLabel}",
            rEdge,
            headerTop + 47f,
            Paint(bodyBold).apply { color = Color.WHITE; textSize = 9.5f; textAlign = Paint.Align.RIGHT }
        )
        canvas.drawText(
            "Slip No: ${slip.slipNumber}",
            rEdge,
            headerTop + 67f,
            Paint(bodyPaint).apply { color = Color.parseColor("#CBD5E1"); textSize = 8.6f; textAlign = Paint.Align.RIGHT }
        )
        canvas.drawText(
            "Issued: ${SoundOrderBillPdfGenerator.formatDisplayDate(slip.issueDate)}",
            rEdge,
            headerTop + 82f,
            Paint(bodyPaint).apply { color = Color.parseColor("#CBD5E1"); textSize = 8.6f; textAlign = Paint.Align.RIGHT }
        )

        var y = headerTop + headerH + 20f

        // 2. Employee & Payment Details Grid
        val empBoxH = 92f
        val empRect = RectF(margin, y, pageWidth - margin, y + empBoxH)
        canvas.drawRoundRect(empRect, 6f, 6f, Paint().apply { color = iceBlue })
        canvas.drawRoundRect(empRect, 6f, 6f, borderPaint)

        val midX = margin + contentWidth * 0.50f
        canvas.drawLine(midX, y + 8f, midX, y + empBoxH - 8f, borderPaint)

        fun drawKv(x: Float, rowY: Float, key: String, value: String) {
            canvas.drawText(key, x, rowY, labelPaint)
            canvas.drawText(truncate(value.ifBlank { "—" }, 28), x + 84f, rowY, bodyBold)
        }

        var lY = y + 20f
        drawKv(margin + 12f, lY, "EMPLOYEE NAME:", slip.employeeName); lY += 19f
        drawKv(margin + 12f, lY, "EMPLOYEE ID:", slip.employeeId); lY += 19f
        drawKv(margin + 12f, lY, "DESIGNATION:", slip.designation); lY += 19f
        drawKv(margin + 12f, lY, "DEPARTMENT:", slip.department)

        var rY = y + 20f
        drawKv(midX + 12f, rY, "PAY MODE:", slip.paymentModeLabel); rY += 19f
        drawKv(midX + 12f, rY, "BANK A/C NO:", slip.bankAccountNo); rY += 19f
        drawKv(midX + 12f, rY, "PAN NUMBER:", slip.panNumber); rY += 19f
        drawKv(midX + 12f, rY, "UAN / PF NO:", slip.uanNumber)

        y += empBoxH + 14f

        // 3. Attendance Summary Strip
        val attH = 44f
        val attTiles = listOf(
            "MONTH DAYS" to "${slip.calendarDays}",
            "WORKING" to "${slip.workingDays}",
            "PRESENT" to "${slip.presentDays}",
            "HALF DAY" to "${slip.halfDays}",
            "PAID LEAVE" to "${slip.paidLeaveDays}",
            "UNPAID/ABS" to String.format(Locale.US, "%.1f", slip.unpaidAbsentDays),
            "PAID DAYS" to String.format(Locale.US, "%.1f", slip.paidDays),
            "OT HRS" to String.format(Locale.US, "%.1f", slip.overtimeHours)
        )
        val attW = contentWidth / attTiles.size
        canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + attH), 5f, 5f, Paint().apply { color = ivoryTint })
        canvas.drawRoundRect(RectF(margin, y, pageWidth - margin, y + attH), 5f, 5f, borderPaint)
        attTiles.forEachIndexed { idx, (lbl, valStr) ->
            val tx = margin + idx * attW
            if (idx > 0) canvas.drawLine(tx, y, tx, y + attH, borderPaint)
            canvas.drawText(
                lbl,
                tx + attW / 2f,
                y + 16f,
                Paint(labelPaint).apply { textSize = 6.6f; textAlign = Paint.Align.CENTER }
            )
            canvas.drawText(
                valStr,
                tx + attW / 2f,
                y + 33f,
                Paint(bodyBold).apply {
                    textSize = 10.5f
                    textAlign = Paint.Align.CENTER
                    color = when (lbl) {
                        "PAID DAYS", "PRESENT" -> green
                        "UNPAID/ABS" -> red
                        else -> navyDeep
                    }
                }
            )
        }

        y += attH + 18f

        // 4. Side-by-Side Earnings & Deductions Table
        val tableHeaderH = 26f
        canvas.drawRect(margin, y, pageWidth - margin, y + tableHeaderH, Paint().apply { color = navyMid })
        canvas.drawLine(midX, y, midX, y + tableHeaderH, Paint().apply { color = Color.WHITE; strokeWidth = 1f })
        val thText = Paint(bodyBold).apply { color = Color.WHITE; textSize = 9.2f }
        canvas.drawText("EARNINGS (આવક)", margin + 10f, y + 17f, thText)
        canvas.drawText("AMOUNT (₹)", midX - 10f, y + 17f, Paint(thText).apply { textAlign = Paint.Align.RIGHT })
        canvas.drawText("DEDUCTIONS (કપાત)", midX + 10f, y + 17f, thText)
        canvas.drawText("AMOUNT (₹)", pageWidth - margin - 10f, y + 17f, Paint(thText).apply { textAlign = Paint.Align.RIGHT })

        y += tableHeaderH
        val maxRows = maxOf(slip.earnings.size, slip.deductions.size, 3)
        val lineH = 24f
        val bodyH = maxRows * lineH + 6f
        canvas.drawRect(margin, y, pageWidth - margin, y + bodyH, borderPaint)
        canvas.drawLine(midX, y, midX, y + bodyH, borderPaint)

        for (i in 0 until maxRows) {
            val rowY = y + 18f + i * lineH
            slip.earnings.getOrNull(i)?.let { item ->
                canvas.drawText(truncate(item.label, 30), margin + 10f, rowY, bodyPaint)
                canvas.drawText(InrFormatter.format(item.amount, true), midX - 10f, rowY, rightBold)
            }
            slip.deductions.getOrNull(i)?.let { item ->
                canvas.drawText(truncate(item.label, 30), midX + 10f, rowY, bodyPaint)
                canvas.drawText(
                    InrFormatter.format(item.amount, true),
                    pageWidth - margin - 10f,
                    rowY,
                    Paint(rightBold).apply { color = red }
                )
            }
        }
        y += bodyH

        // Totals Row
        val totH = 28f
        canvas.drawRect(margin, y, pageWidth - margin, y + totH, Paint().apply { color = iceBlue })
        canvas.drawRect(margin, y, pageWidth - margin, y + totH, borderPaint)
        canvas.drawLine(midX, y, midX, y + totH, borderPaint)
        canvas.drawText("GROSS EARNINGS", margin + 10f, y + 18f, bodyBold)
        canvas.drawText(
            InrFormatter.format(slip.grossEarnings, true),
            midX - 10f,
            y + 18f,
            Paint(rightBold).apply { color = green }
        )
        canvas.drawText("TOTAL DEDUCTIONS", midX + 10f, y + 18f, bodyBold)
        canvas.drawText(
            InrFormatter.format(slip.totalDeductions, true),
            pageWidth - margin - 10f,
            y + 18f,
            Paint(rightBold).apply { color = red }
        )

        y += totH + 18f

        // 5. Net Payable Salary Highlight Band + Amount in Words
        val netBandH = 68f
        val netRect = RectF(margin, y, pageWidth - margin, y + netBandH)
        canvas.drawRoundRect(netRect, 8f, 8f, Paint().apply { color = navyDeep })
        canvas.drawRoundRect(netRect, 8f, 8f, Paint().apply { color = gold; style = Paint.Style.STROKE; strokeWidth = 1.6f })

        canvas.drawText(
            "NET PAYABLE SALARY (ચોખ્ખો મળવાપાત્ર પગાર)",
            margin + 14f,
            y + 22f,
            Paint(bodyBold).apply { color = goldBright; textSize = 9.5f }
        )
        canvas.drawText(
            truncate(slip.amountInGujaratiWords, 52),
            margin + 14f,
            y + 40f,
            Paint(bodyBold).apply { color = Color.WHITE; textSize = 9.5f }
        )
        canvas.drawText(
            truncate("(${slip.amountInEnglishWords})", 62),
            margin + 14f,
            y + 55f,
            Paint(bodyPaint).apply { color = Color.parseColor("#CBD5E1"); textSize = 8.2f }
        )
        canvas.drawText(
            InrFormatter.format(slip.netPayableSalary, true),
            pageWidth - margin - 14f,
            y + 42f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldBright
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
        )

        y += netBandH + 18f

        // 6. Optional Itemized Salary Advances Breakdown
        if (slip.advancesInMonth.isNotEmpty()) {
            canvas.drawText("SALARY ADVANCES / ઉપાડની વિગત (${slip.monthLabel})", margin, y + 10f, labelPaint)
            y += 16f
            val advHeaderH = 20f
            canvas.drawRect(margin, y, pageWidth - margin, y + advHeaderH, Paint().apply { color = Color.parseColor("#E2E8F0") })
            canvas.drawRect(margin, y, pageWidth - margin, y + advHeaderH, borderPaint)
            canvas.drawText("Date", margin + 8f, y + 13.5f, labelPaint)
            canvas.drawText("Mode", margin + 100f, y + 13.5f, labelPaint)
            canvas.drawText("Notes", margin + 190f, y + 13.5f, labelPaint)
            canvas.drawText("Amount (₹)", pageWidth - margin - 8f, y + 13.5f, Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT })
            y += advHeaderH

            slip.advancesInMonth.take(6).forEach { adv ->
                canvas.drawRect(margin, y, pageWidth - margin, y + 19f, borderPaint)
                canvas.drawText(SoundOrderBillPdfGenerator.formatDisplayDate(adv.advanceDate), margin + 8f, y + 13f, bodyPaint)
                canvas.drawText(adv.paymentModeEnum.displayName, margin + 100f, y + 13f, bodyPaint)
                val noteDisplay = if (adv.isEmiInstallment) {
                    val rem = slip.advanceRemainingByGroupId[adv.emiGroupId] ?: 0.0
                    "EMI ${adv.emiIndex}/${adv.emiTotalCount} (Bal ${InrFormatter.format(rem)})"
                } else {
                    adv.notes.ifBlank { "Advance / ઉપાડ" }
                }
                canvas.drawText(truncate(noteDisplay, 34), margin + 190f, y + 13f, bodyPaint)
                canvas.drawText(
                    "-${InrFormatter.format(adv.amount, true)}",
                    pageWidth - margin - 8f,
                    y + 13f,
                    Paint(rightBold).apply { color = red }
                )
                y += 19f
            }
            if (slip.remainingAdvanceBalanceAfterMonth > 0.0) {
                canvas.drawText(
                    "Remaining Advance / EMI Balance after ${slip.monthLabel}: ${InrFormatter.format(slip.remainingAdvanceBalanceAfterMonth, true)}",
                    margin,
                    y + 14f,
                    Paint(labelPaint).apply { color = navyMid; textSize = 8.4f }
                )
                y += 18f
            }
            y += 10f
        }

        // 7. Official Status Stamp & Signatures
        val sigSectionTop = maxOf(y + 16f, pageHeight - 168f)
        val stampColor = if (slip.isPaidCredited) green else Color.parseColor("#B45309")
        val stampRect = RectF(margin, sigSectionTop, margin + 168f, sigSectionTop + 40f)
        canvas.save()
        canvas.rotate(-2.2f, stampRect.centerX(), stampRect.centerY())
        canvas.drawRoundRect(
            stampRect, 8f, 8f,
            Paint().apply {
                color = Color.argb(18, Color.red(stampColor), Color.green(stampColor), Color.blue(stampColor))
            }
        )
        canvas.drawRoundRect(
            stampRect, 8f, 8f,
            Paint().apply { color = stampColor; style = Paint.Style.STROKE; strokeWidth = 2f }
        )
        canvas.drawText(
            slip.statusStamp,
            stampRect.centerX(),
            stampRect.centerY() + 4.5f,
            Paint(bodyBold).apply {
                color = stampColor
                textSize = 11.5f
                textAlign = Paint.Align.CENTER
            }
        )
        canvas.restore()

        val empSigLeft = margin + 215f
        val empSigRight = margin + 355f
        val authSigLeft = margin + 380f
        val authSigRight = pageWidth - margin
        val sigLineY = sigSectionTop + 56f

        canvas.drawLine(empSigLeft, sigLineY, empSigRight, sigLineY, borderPaint)
        canvas.drawText(
            "Employee Signature",
            (empSigLeft + empSigRight) / 2f,
            sigLineY + 14f,
            Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
        )

        canvas.drawLine(authSigLeft, sigLineY, authSigRight, sigLineY, borderPaint)
        canvas.drawText(
            "Authorized Signatory / Stamp",
            (authSigLeft + authSigRight) / 2f,
            sigLineY + 14f,
            Paint(labelPaint).apply { textAlign = Paint.Align.CENTER }
        )

        // Footer Note
        val noteY = pageHeight - margin - 26f
        canvas.drawLine(margin, noteY - 12f, pageWidth - margin, noteY - 12f, borderPaint)
        wrapText(slip.notes, Paint(bodyPaint).apply { textSize = 8f; color = textMuted }, contentWidth, 2).forEachIndexed { idx, line ->
            canvas.drawText(
                line,
                pageWidth / 2f,
                noteY + idx * 12f,
                Paint(bodyPaint).apply {
                    textSize = 8f
                    color = textMuted
                    textAlign = Paint.Align.CENTER
                }
            )
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
        return outFile
    }

    fun printSalarySlipPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("Android Print Service is unavailable on this device.")
        val adapter = SalarySlipPrintAdapter(pdfFile = pdfFile, documentName = pdfFile.name)
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(jobName, adapter, attributes)
    }

    fun shareSalarySlipPdf(context: Context, pdfFile: File, chooserTitle: String) {
        ReportExporter.shareFile(context, pdfFile, "application/pdf", chooserTitle)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    if (lines.size >= maxLines) break
                }
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty() && lines.size < maxLines) {
            lines.add(current.toString())
        }
        return lines
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"
}

private class SalarySlipPrintAdapter(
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
            .setPageCount(1)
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
            callback.onWriteFailed(e.localizedMessage ?: "Unable to print salary slip PDF.")
        }
    }
}
