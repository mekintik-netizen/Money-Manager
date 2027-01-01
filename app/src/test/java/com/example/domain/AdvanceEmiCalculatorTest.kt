package com.example.domain

import com.example.data.model.AdvancePaymentMode
import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvanceEmiCalculatorTest {

    private fun baseSummary(yearMonth: String) = AttendanceMonthlySummary(
        yearMonth = yearMonth,
        calendarDaysInMonth = 30,
        totalWorkingDays = 26,
        presentDays = 26,
        absentDays = 0,
        halfDays = 0,
        paidLeaveDays = 0,
        unpaidLeaveDays = 0,
        weeklyOffDays = 4,
        publicHolidayDays = 0,
        lateArrivalCount = 0,
        earlyDepartureCount = 0,
        gpsVerifiedCount = 26,
        totalWorkingHours = 208.0,
        totalOvertimeHours = 0.0,
        attendancePercent = 100.0
    )

    @Test
    fun buildScheduleByMonths_splits15000IntoThree5000EmisStartingSelectedMonth() {
        val schedule = AdvanceEmiCalculator.buildScheduleByMonths(
            totalAmount = 15000.0,
            startYearMonth = "2026-12",
            months = 3
        )

        assertEquals(3, schedule.size)
        assertEquals("2026-12", schedule[0].salaryYearMonth)
        assertEquals(5000.0, schedule[0].amount, 0.01)
        assertEquals(10000.0, schedule[0].remainingAfter, 0.01)

        assertEquals("2027-01", schedule[1].salaryYearMonth)
        assertEquals(5000.0, schedule[1].amount, 0.01)
        assertEquals(5000.0, schedule[1].remainingAfter, 0.01)

        assertEquals("2027-02", schedule[2].salaryYearMonth)
        assertEquals(5000.0, schedule[2].amount, 0.01)
        assertEquals(0.0, schedule[2].remainingAfter, 0.01)
    }

    @Test
    fun buildScheduleByMonths_placesExactRemainderOnFinalInstallment() {
        val schedule = AdvanceEmiCalculator.buildScheduleByMonths(
            totalAmount = 10000.0,
            startYearMonth = "2026-12",
            months = 3
        )

        assertEquals(3, schedule.size)
        assertEquals(3333.0, schedule[0].amount, 0.01)
        assertEquals(3333.0, schedule[1].amount, 0.01)
        assertEquals(3334.0, schedule[2].amount, 0.01)
        assertEquals(10000.0, schedule.sumOf { it.amount }, 0.01)
        assertEquals(0.0, schedule.last().remainingAfter, 0.01)
    }

    @Test
    fun buildScheduleByMonthlyAmount_generatesCustomInstallmentsWithFinalRemainder() {
        val schedule = AdvanceEmiCalculator.buildScheduleByMonthlyAmount(
            totalAmount = 15000.0,
            startYearMonth = "2026-12",
            monthlyEmiAmount = 4000.0
        )

        assertEquals(4, schedule.size)
        assertEquals(4000.0, schedule[0].amount, 0.01)
        assertEquals(4000.0, schedule[1].amount, 0.01)
        assertEquals(4000.0, schedule[2].amount, 0.01)
        assertEquals(3000.0, schedule[3].amount, 0.01)
        assertEquals(15000.0, schedule.sumOf { it.amount }, 0.01)
    }

    @Test
    fun salaryBreakdownAndSlip_deductOnlyCurrentMonthEmiShowRemainingBalanceAndHandleShortfall() {
        val schedule = AdvanceEmiCalculator.buildScheduleByMonths(15000.0, "2026-12", 3)
        val docs = AdvanceEmiCalculator.buildInstallmentDocuments(
            totalAmount = 15000.0,
            startYearMonth = "2026-12",
            advanceDate = "2026-12-05",
            paymentMode = AdvancePaymentMode.UPI,
            notes = "Medical need",
            schedule = schedule,
            groupId = "emi_grp_test"
        ).mapIndexed { i, d -> d.copy(id = "adv_$i") }

        val cfg = SalaryAttendanceConfig(
            userId = "u1",
            jobCompanyName = "Meldi Corp",
            employeeName = "Rajesh",
            salaryMode = SalaryMode.MONTHLY.name,
            monthlyBasicSalary = 20000.0
        )

        // Month 1 (2026-12): salary 20,000 - EMI 1/3 (5,000) = 15,000 net; 10,000 future remaining
        val decSummary = baseSummary("2026-12")
        val decBreakdown = AttendanceCalculator.computeSalaryBreakdown(decSummary, cfg, docs)
        assertEquals(5000.0, decBreakdown.totalSalaryAdvance, 0.01)
        assertEquals(15000.0, decBreakdown.finalPayableSalary, 0.01)
        assertEquals(10000.0, decBreakdown.remainingAdvanceBalanceAfterMonth, 0.01)
        assertEquals(0.0, decBreakdown.uncoveredAdvanceAmount, 0.01)
        assertTrue(decBreakdown.hasEmiAdvanceInMonth)

        val decSlip = SalarySlipPdfGenerator.buildSalarySlipData(
            yearMonth = "2026-12",
            summary = decSummary,
            salary = decBreakdown,
            config = cfg,
            advancesInMonth = docs.filter { it.salaryYearMonth == "2026-12" },
            isApprovedToBank = false,
            allAdvances = docs
        )
        assertTrue(decSlip.deductions.any { it.label.contains("EMI 1/3") && it.label.contains("10,000") })
        assertEquals(10000.0, decSlip.remainingAdvanceBalanceAfterMonth, 0.01)

        // Simulate Month 1 settled; Month 2 pending; Month 3 pending
        val afterDecSettled = docs.map {
            if (it.salaryYearMonth == "2026-12") it.copy(settledInSalaryDocId = "salary_2026-12") else it
        }
        val plans = AdvanceEmiCalculator.summarizeEmiPlans(afterDecSettled)
        assertEquals(1, plans.size)
        assertEquals(1, plans[0].settledCount)
        assertEquals(3, plans[0].totalCount)
        assertEquals(5000.0, plans[0].paidAmount, 0.01)
        assertEquals(10000.0, plans[0].remainingAmount, 0.01)
        assertEquals("2027-01", plans[0].nextUnpaidMonth)
        assertFalse(plans[0].isCompleted)

        // Shortfall scenario: Monthly salary ₹3,000 < ₹5,000 EMI -> Net ₹0, uncovered ₹2,000
        val lowSalaryCfg = cfg.copy(monthlyBasicSalary = 3000.0)
        val janBreakdown = AttendanceCalculator.computeSalaryBreakdown(baseSummary("2027-01"), lowSalaryCfg, afterDecSettled)
        assertEquals(0.0, janBreakdown.finalPayableSalary, 0.01)
        assertEquals(2000.0, janBreakdown.uncoveredAdvanceAmount, 0.01)
        assertEquals(5000.0, janBreakdown.remainingAdvanceBalanceAfterMonth, 0.01)
    }
}
