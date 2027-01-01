package com.example.domain

import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceReminderAlert
import com.example.data.model.AttendanceReportType
import com.example.data.model.AttendanceStatus
import com.example.data.model.DailyCalcMethod
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryBreakdown
import com.example.data.model.SalaryMode
import com.example.data.model.WorkplaceLocation
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

object AttendanceCalculator {

    fun currentTimeHHmm(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    fun parseMinutesFromMidnight(hhMm: String): Int? {
        val parts = hhMm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun calculateWorkingHours(checkInHHmm: String, checkOutHHmm: String): Double {
        val inMin = parseMinutesFromMidnight(checkInHHmm) ?: return 0.0
        val outMin = parseMinutesFromMidnight(checkOutHHmm) ?: return 0.0
        val diff = if (outMin >= inMin) outMin - inMin else (24 * 60 - inMin) + outMin
        return (diff / 60.0).coerceIn(0.0, 24.0)
    }

    fun calculateOvertimeHours(workingHours: Double, standardDailyHours: Double): Double {
        if (workingHours <= standardDailyHours) return 0.0
        return (workingHours - standardDailyHours).coerceIn(0.0, 16.0)
    }

    fun isLateArrival(checkInHHmm: String, workplace: WorkplaceLocation?): Boolean {
        val inMin = parseMinutesFromMidnight(checkInHHmm) ?: return false
        val startMin = parseMinutesFromMidnight(workplace?.checkInStartTime ?: "09:00") ?: return false
        val grace = (workplace?.graceMinutes ?: 15L).toInt()
        return inMin > (startMin + grace)
    }

    fun isEarlyDeparture(checkOutHHmm: String, workplace: WorkplaceLocation?): Boolean {
        val outMin = parseMinutesFromMidnight(checkOutHHmm) ?: return false
        val endMin = parseMinutesFromMidnight(workplace?.checkOutEndTime ?: "18:00") ?: return false
        return outMin < endMin
    }

    fun isPastAbsentCutoff(nowHHmm: String, cutoffHHmm: String): Boolean {
        val nowMin = parseMinutesFromMidnight(nowHHmm) ?: return false
        val cutMin = parseMinutesFromMidnight(cutoffHHmm) ?: return false
        return nowMin >= cutMin
    }

    fun daysInYearMonth(yearMonth: String): Int {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstDayOfWeekOffsetMondayZero(yearMonth: String): Int {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, 1)
        val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
        return if (dow == Calendar.SUNDAY) 6 else dow - 2
    }

    fun countWeeklyOffsInMonth(yearMonth: String, weeklyOffIsoDay: Int): Int {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val targetCalDow = if (weeklyOffIsoDay == 7) Calendar.SUNDAY else weeklyOffIsoDay + 1
        var count = 0
        for (d in 1..days) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            if (cal.get(Calendar.DAY_OF_WEEK) == targetCalDow) count++
        }
        return count
    }

    fun shiftYearMonth(yearMonth: String, deltaMonths: Int): String {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, deltaMonths)
        return SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
    }

    fun formatMonthLabel(yearMonth: String): String {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    }

    fun computeMonthlySummary(
        yearMonth: String,
        allRecords: List<AttendanceRecord>,
        config: SalaryAttendanceConfig
    ): AttendanceMonthlySummary {
        val monthRecords = allRecords.filter { it.date.startsWith(yearMonth) }
        val calDays = daysInYearMonth(yearMonth)

        val present = monthRecords.count { it.statusEnum == AttendanceStatus.PRESENT }
        val absent = monthRecords.count { it.statusEnum == AttendanceStatus.ABSENT }
        val half = monthRecords.count { it.statusEnum == AttendanceStatus.HALF_DAY }
        val paidLeave = monthRecords.count { it.statusEnum == AttendanceStatus.PAID_LEAVE }
        val unpaidLeave = monthRecords.count { it.statusEnum == AttendanceStatus.UNPAID_LEAVE }
        val markedOff = monthRecords.count { it.statusEnum == AttendanceStatus.WEEKLY_OFF }
        val holidays = monthRecords.count { it.statusEnum == AttendanceStatus.PUBLIC_HOLIDAY }

        val scheduledWeeklyOffs = max(markedOff, countWeeklyOffsInMonth(yearMonth, config.weeklyOffDay.toInt()))
        val workingDays = (calDays - scheduledWeeklyOffs - holidays).coerceAtLeast(1)

        val attendedEquivalent = present + (half * config.halfDayWeight)
        val denominator = (present + absent + half + paidLeave + unpaidLeave).takeIf { it > 0 } ?: workingDays
        val pct = ((attendedEquivalent / denominator.toDouble()) * 100.0).coerceIn(0.0, 100.0)

        return AttendanceMonthlySummary(
            yearMonth = yearMonth,
            calendarDaysInMonth = calDays,
            totalWorkingDays = workingDays,
            presentDays = present,
            absentDays = absent,
            halfDays = half,
            paidLeaveDays = paidLeave,
            unpaidLeaveDays = unpaidLeave,
            weeklyOffDays = markedOff,
            publicHolidayDays = holidays,
            lateArrivalCount = monthRecords.count { it.lateArrival },
            earlyDepartureCount = monthRecords.count { it.earlyDeparture },
            gpsVerifiedCount = monthRecords.count { it.gpsVerified },
            totalWorkingHours = monthRecords.sumOf { it.workingHours },
            totalOvertimeHours = monthRecords.sumOf { it.overtimeHours },
            attendancePercent = pct
        )
    }

    fun computeSalaryBreakdown(
        summary: AttendanceMonthlySummary,
        config: SalaryAttendanceConfig,
        advances: List<SalaryAdvance> = emptyList()
    ): SalaryBreakdown {
        val divisorDays = when (config.dailyCalcMethodEnum) {
            DailyCalcMethod.FIXED_WORKING_DAYS -> config.workingDaysPerMonth.toDouble().coerceAtLeast(1.0)
            DailyCalcMethod.CALENDAR_DAYS -> summary.calendarDaysInMonth.toDouble().coerceAtLeast(1.0)
            DailyCalcMethod.ACTUAL_WORKING_DAYS -> summary.totalWorkingDays.toDouble().coerceAtLeast(1.0)
        }

        val dailyRate = when (config.salaryModeEnum) {
            SalaryMode.MONTHLY -> config.monthlyBasicSalary / divisorDays
            SalaryMode.DAILY -> config.dailySalaryRate
        }

        val halfUnpaidFraction = (1.0 - config.halfDayWeight).coerceIn(0.0, 1.0)
        val paidLeavePaidDays = if (config.paidLeavePaid) summary.paidLeaveDays.toDouble() else 0.0
        val paidLeaveUnpaidDays = if (config.paidLeavePaid) 0.0 else summary.paidLeaveDays.toDouble()
        val weeklyOffPaidDays = if (config.weeklyOffPaid) summary.weeklyOffDays.toDouble() else 0.0
        val holidayPaidDays = if (config.publicHolidayPaid) summary.publicHolidayDays.toDouble() else 0.0

        val totalPaidDays = summary.presentDays +
            (summary.halfDays * config.halfDayWeight) +
            paidLeavePaidDays +
            weeklyOffPaidDays +
            holidayPaidDays

        val totalUnpaidDays = summary.absentDays +
            (summary.halfDays * halfUnpaidFraction) +
            summary.unpaidLeaveDays +
            paidLeaveUnpaidDays

        val absentDeduction = summary.absentDays * dailyRate
        val halfDayDeduction = summary.halfDays * halfUnpaidFraction * dailyRate
        val unpaidLeaveDeduction = (summary.unpaidLeaveDays + paidLeaveUnpaidDays) * dailyRate
        val rawAttendanceDeduction = absentDeduction + halfDayDeduction + unpaidLeaveDeduction

        // Duplicate Deduction Prevention Guard
        val attendanceDeductionApplied = if (config.manualDeductionsIncludeAttendance) 0.0 else rawAttendanceDeduction
        val overtimeAmount = summary.totalOvertimeHours * config.overtimeHourlyRate

        val basePayable = when (config.salaryModeEnum) {
            SalaryMode.MONTHLY -> config.monthlyBasicSalary - attendanceDeductionApplied
            SalaryMode.DAILY -> totalPaidDays * dailyRate
        }
        val grossBeforeAdvance = (basePayable + overtimeAmount - config.manualOtherDeductions).coerceAtLeast(0.0)
        val monthAdvances = advances.filter { it.salaryYearMonth == summary.yearMonth }
        val totalAdvance = monthAdvances.sumOf { it.amount.coerceAtLeast(0.0) }
        val uncoveredAdvance = (totalAdvance - grossBeforeAdvance).coerceAtLeast(0.0)
        val remainingFutureBalance = AdvanceEmiCalculator.remainingFutureAdvanceBalanceAfterMonth(
            allAdvances = advances,
            yearMonth = summary.yearMonth
        )
        val hasEmiInMonth = monthAdvances.any { it.isEmiInstallment }
        val finalPayable = (grossBeforeAdvance - totalAdvance).coerceAtLeast(0.0)

        return SalaryBreakdown(
            yearMonth = summary.yearMonth,
            salaryMode = config.salaryModeEnum,
            monthlyBasicSalary = if (config.salaryModeEnum == SalaryMode.MONTHLY) config.monthlyBasicSalary else totalPaidDays * dailyRate,
            effectiveDailyRate = dailyRate,
            totalPaidDays = totalPaidDays,
            totalUnpaidDays = totalUnpaidDays,
            absentDeduction = absentDeduction,
            halfDayDeduction = halfDayDeduction,
            unpaidLeaveDeduction = unpaidLeaveDeduction,
            attendanceDeductionApplied = attendanceDeductionApplied,
            manualOtherDeductions = config.manualOtherDeductions,
            duplicateDeductionPrevented = config.manualDeductionsIncludeAttendance && rawAttendanceDeduction > 0.0,
            overtimeHours = summary.totalOvertimeHours,
            overtimeAmount = overtimeAmount,
            grossPayableBeforeAdvance = grossBeforeAdvance,
            totalSalaryAdvance = totalAdvance,
            advanceCount = monthAdvances.size,
            uncoveredAdvanceAmount = uncoveredAdvance,
            remainingAdvanceBalanceAfterMonth = remainingFutureBalance,
            hasEmiAdvanceInMonth = hasEmiInMonth,
            finalPayableSalary = finalPayable
        )
    }

    fun computeAttendanceReminders(
        records: List<AttendanceRecord>,
        config: SalaryAttendanceConfig,
        workplaces: List<WorkplaceLocation>
    ): List<AttendanceReminderAlert> {
        val alerts = mutableListOf<AttendanceReminderAlert>()
        val today = InrFormatter.todayIso()
        val nowTime = currentTimeHHmm()
        val todayRecord = records.firstOrNull { it.date == today }

        if (todayRecord == null) {
            val pastCheckIn = isPastAbsentCutoff(nowTime, config.checkInReminderTime)
            alerts.add(
                AttendanceReminderAlert(
                    id = "checkin_today",
                    title = if (pastCheckIn) "Missing Check-In for Today ($today)" else "Daily Check-In Reminder (${config.checkInReminderTime})",
                    subtitle = if (workplaces.any { it.geofenceEnabled }) {
                        "Verify workplace GPS or mark today's attendance manually."
                    } else {
                        "Mark today's attendance status to keep salary calculations accurate."
                    },
                    urgent = pastCheckIn
                )
            )
        } else if (todayRecord.statusEnum == AttendanceStatus.PRESENT && todayRecord.checkOutTime.isBlank()) {
            val pastCheckOut = isPastAbsentCutoff(nowTime, config.checkOutReminderTime)
            alerts.add(
                AttendanceReminderAlert(
                    id = "checkout_today",
                    title = "Daily Check-Out Reminder (${config.checkOutReminderTime})",
                    subtitle = "Checked in at ${todayRecord.checkInTime.ifBlank { "—" }}. Record check-out to calculate working & overtime hours.",
                    urgent = pastCheckOut
                )
            )
        }

        // Check for missing past weekdays in current month
        val ym = InrFormatter.currentYearMonth()
        val todayDay = today.takeLast(2).toIntOrNull() ?: 1
        val recordedDates = records.map { it.date }.toSet()
        var missingDays = 0
        val cal = Calendar.getInstance()
        val targetOffDow = if (config.weeklyOffDay.toInt() == 7) Calendar.SUNDAY else config.weeklyOffDay.toInt() + 1
        for (d in 1 until todayDay) {
            val dateStr = "$ym-${d.toString().padStart(2, '0')}"
            val ms = InrFormatter.parseIsoDateMillis(dateStr) ?: continue
            cal.timeInMillis = ms
            if (cal.get(Calendar.DAY_OF_WEEK) != targetOffDow && dateStr !in recordedDates) {
                missingDays++
            }
        }
        if (missingDays > 0) {
            alerts.add(
                AttendanceReminderAlert(
                    id = "missing_days_$ym",
                    title = "$missingDays Missing Attendance Day${if (missingDays > 1) "s" else ""} in ${formatMonthLabel(ym)}",
                    subtitle = "Tap unmarked dates on the calendar to review or complete your attendance register.",
                    urgent = true
                )
            )
        }

        val summary = computeMonthlySummary(ym, records, config)
        alerts.add(
            AttendanceReminderAlert(
                id = "monthly_summary_$ym",
                title = "Monthly Summary (${formatMonthLabel(ym)})",
                subtitle = "${summary.presentDays} Present • ${summary.absentDays} Absent • ${summary.halfDays} Half • ${InrFormatter.formatPercent(summary.attendancePercent)} Attendance",
                urgent = false
            )
        )

        return alerts
    }

    fun buildAttendanceReport(
        reportType: AttendanceReportType,
        yearMonth: String,
        allRecords: List<AttendanceRecord>,
        config: SalaryAttendanceConfig,
        advances: List<SalaryAdvance> = emptyList()
    ): ReportTableData {
        val today = InrFormatter.todayIso()
        val monthRecords = allRecords.filter { it.date.startsWith(yearMonth) }.sortedBy { it.date }
        val summary = computeMonthlySummary(yearMonth, allRecords, config)
        val salary = computeSalaryBreakdown(summary, config, advances)

        return when (reportType) {
            AttendanceReportType.DAILY -> ReportTableData(
                title = reportType.title,
                subtitle = "Personal Daily Attendance Log (${formatMonthLabel(yearMonth)})",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Month" to formatMonthLabel(yearMonth),
                    "Present / Absent" to "${summary.presentDays} / ${summary.absentDays}",
                    "Total Hours" to "${String.format(Locale.US, "%.1f", summary.totalWorkingHours)} hrs",
                    "GPS Verified Days" to summary.gpsVerifiedCount.toString()
                ),
                headers = listOf("Date", "Status", "Check-In", "Check-Out", "Hours", "GPS / Source", "Notes"),
                rows = monthRecords.map { r ->
                    listOf(
                        r.date,
                        r.statusEnum.displayName,
                        r.checkInTime.ifBlank { "—" },
                        r.checkOutTime.ifBlank { "—" },
                        String.format(Locale.US, "%.2f", r.workingHours),
                        if (r.gpsVerified) "GPS Verified (±${r.gpsAccuracyMeters.toInt()}m)" else "Manual",
                        r.notes.ifBlank { r.locationLabel.ifBlank { "—" } }
                    )
                }
            )

            AttendanceReportType.MONTHLY -> ReportTableData(
                title = reportType.title,
                subtitle = "${formatMonthLabel(yearMonth)} • Job: ${config.jobCompanyName.ifBlank { "Personal Job" }}",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Working Days" to summary.totalWorkingDays.toString(),
                    "Attendance %" to InrFormatter.formatPercent(summary.attendancePercent),
                    "Late / Early" to "${summary.lateArrivalCount} / ${summary.earlyDepartureCount}",
                    "Payable Salary" to InrFormatter.format(salary.finalPayableSalary, true)
                ),
                headers = listOf("Date", "Status", "In / Out", "Hours", "OT Hrs", "Flags", "Location"),
                rows = monthRecords.map { r ->
                    val flags = buildList {
                        if (r.lateArrival) add("Late")
                        if (r.earlyDeparture) add("Early")
                        if (r.gpsVerified) add("GPS")
                    }.joinToString(", ").ifBlank { "On Time" }
                    listOf(
                        r.date,
                        r.statusEnum.displayName,
                        "${r.checkInTime.ifBlank { "--" }} - ${r.checkOutTime.ifBlank { "--" }}",
                        String.format(Locale.US, "%.2f", r.workingHours),
                        String.format(Locale.US, "%.2f", r.overtimeHours),
                        flags,
                        r.locationLabel.ifBlank { r.jobName.ifBlank { "—" } }
                    )
                }
            )

            AttendanceReportType.YEARLY -> {
                val yr = yearMonth.take(4)
                val byMonth = allRecords
                    .filter { it.date.startsWith(yr) && it.date.length >= 7 }
                    .groupBy { it.date.take(7) }
                    .toSortedMap()
                val yearRecords = allRecords.filter { it.date.startsWith(yr) }
                ReportTableData(
                    title = "$yr ${reportType.title}",
                    subtitle = "Month-wise Annual Attendance & Overtime Register",
                    generatedDate = today,
                    summaryMetrics = listOf(
                        "Year" to yr,
                        "Total Present" to yearRecords.count { it.statusEnum == AttendanceStatus.PRESENT }.toString(),
                        "Total Absent" to yearRecords.count { it.statusEnum == AttendanceStatus.ABSENT }.toString(),
                        "Total Hours" to "${String.format(Locale.US, "%.1f", yearRecords.sumOf { it.workingHours })} hrs"
                    ),
                    headers = listOf("Month", "Present", "Absent", "Half Day", "Leaves", "Total Hrs", "Attendance %"),
                    rows = byMonth.map { (ym, _) ->
                        val ms = computeMonthlySummary(ym, allRecords, config)
                        listOf(
                            formatMonthLabel(ym),
                            ms.presentDays.toString(),
                            ms.absentDays.toString(),
                            ms.halfDays.toString(),
                            "${ms.paidLeaveDays}P / ${ms.unpaidLeaveDays}U",
                            String.format(Locale.US, "%.1f", ms.totalWorkingHours),
                            InrFormatter.formatPercent(ms.attendancePercent)
                        )
                    }
                )
            }

            AttendanceReportType.PRESENT_ABSENT -> ReportTableData(
                title = reportType.title,
                subtitle = "Category Breakdown for ${formatMonthLabel(yearMonth)}",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Attendance %" to InrFormatter.formatPercent(summary.attendancePercent),
                    "Present + Half" to "${summary.presentDays} + ${summary.halfDays}",
                    "Absent + Unpaid" to "${summary.absentDays} + ${summary.unpaidLeaveDays}",
                    "Weekly Off + Holidays" to "${summary.weeklyOffDays} + ${summary.publicHolidayDays}"
                ),
                headers = listOf("Status Category", "Days Count", "Paid Policy", "Salary Impact"),
                rows = listOf(
                    listOf("Present", summary.presentDays.toString(), "100% Paid", "Full Daily Rate"),
                    listOf("Absent", summary.absentDays.toString(), "Unpaid", "-${InrFormatter.format(salary.absentDeduction)}"),
                    listOf("Half Day", summary.halfDays.toString(), "${(config.halfDayWeight * 100).toInt()}% Paid", "-${InrFormatter.format(salary.halfDayDeduction)}"),
                    listOf("Paid Leave", summary.paidLeaveDays.toString(), if (config.paidLeavePaid) "Paid" else "Unpaid", if (config.paidLeavePaid) "No Deduction" else "Deducted"),
                    listOf("Unpaid Leave", summary.unpaidLeaveDays.toString(), "Unpaid", "-${InrFormatter.format(salary.unpaidLeaveDeduction)}"),
                    listOf("Weekly Off", summary.weeklyOffDays.toString(), if (config.weeklyOffPaid) "Paid" else "Unpaid", "Configured Rule"),
                    listOf("Public Holiday", summary.publicHolidayDays.toString(), if (config.publicHolidayPaid) "Paid" else "Unpaid", "Configured Rule")
                )
            )

            AttendanceReportType.SALARY_DEDUCTION -> ReportTableData(
                title = reportType.title,
                subtitle = "Attendance-Linked Personal Salary Statement (${formatMonthLabel(yearMonth)})",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Basic Salary" to InrFormatter.format(salary.monthlyBasicSalary, true),
                    "Effective Daily Rate" to InrFormatter.format(salary.effectiveDailyRate, true),
                    "Attendance Deduction" to InrFormatter.format(salary.attendanceDeductionApplied, true),
                    "Final Payable Salary" to InrFormatter.format(salary.finalPayableSalary, true)
                ),
                headers = listOf("Component", "Calculation Basis", "Amount (₹ INR)"),
                rows = listOf(
                    listOf("Basic Salary (${config.salaryModeEnum.displayName})", config.dailyCalcMethodEnum.displayName, InrFormatter.format(salary.monthlyBasicSalary, true)),
                    listOf("Total Paid Days", "${String.format(Locale.US, "%.1f", salary.totalPaidDays)} days @ ${InrFormatter.format(salary.effectiveDailyRate, true)}/day", "—"),
                    listOf("Absent Deduction", "${summary.absentDays} absent day(s)", "-${InrFormatter.format(salary.absentDeduction, true)}"),
                    listOf("Half-Day Deduction", "${summary.halfDays} half day(s) (${(config.halfDayWeight * 100).toInt()}% weight)", "-${InrFormatter.format(salary.halfDayDeduction, true)}"),
                    listOf("Unpaid Leave Deduction", "${summary.unpaidLeaveDays} unpaid leave day(s)", "-${InrFormatter.format(salary.unpaidLeaveDeduction, true)}"),
                    listOf("Duplicate Deduction Guard", if (salary.duplicateDeductionPrevented) "Active (attendance deductions skipped; included in manual)" else "Standard attendance deduction applied", InrFormatter.format(salary.attendanceDeductionApplied, true)),
                    listOf("Overtime Earnings", "${String.format(Locale.US, "%.2f", salary.overtimeHours)} hrs @ ${InrFormatter.format(config.overtimeHourlyRate)}/hr", "+${InrFormatter.format(salary.overtimeAmount, true)}"),
                    listOf("Manual Other Deductions (PF/PT/TDS)", "User-entered monthly deductions", "-${InrFormatter.format(salary.manualOtherDeductions, true)}"),
                    listOf("Salary Advance / Upad Deducted", "${salary.advanceCount} advance withdrawal(s) in ${formatMonthLabel(yearMonth)}", "-${InrFormatter.format(salary.totalSalaryAdvance, true)}"),
                    listOf("FINAL PAYABLE SALARY", "Net Remaining to Credit to Bank", InrFormatter.format(salary.finalPayableSalary, true))
                )
            )
        }
    }
}
