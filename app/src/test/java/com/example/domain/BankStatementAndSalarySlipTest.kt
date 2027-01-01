package com.example.domain

import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.BankAccount
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.DailyExpense
import com.example.data.model.MonthlyIncome
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryBreakdown
import com.example.data.model.SalaryMode
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankStatementAndSalarySlipTest {

    @Test
    fun bankStatement_tracks15thIncomeAndSubsequentExpensesWithRunningBalanceAndPostMonthReconciliation() {
        // Scenario:
        // Opening balance before 2026-12 = ₹2,000
        // 2026-12-15: ₹1,000 Income credit -> Running Balance = ₹3,000
        // 2026-12-15: ₹300 Expense debit (same day, sorted AFTER credit) -> Running Balance = ₹2,700
        // 2026-12-16: ₹200 Expense debit -> Running Balance = ₹2,500
        // Post-month (2027-01-05): ₹500 Income credit -> Live balance = ₹3,000
        // Statement for 2026-12 MUST subtract post-month +₹500 so Closing = ₹2,500 and Opening = ₹2,000
        val accounts = listOf(
            BankAccount(id = "acc_hdfc", name = "HDFC Bank", balance = 3000.0)
        )
        val incomes = listOf(
            MonthlyIncome(
                id = "inc_15",
                title = "15th Client Income",
                amount = 1000.0,
                incomeDate = "2026-12-15",
                creditedToAccount = true,
                linkedAccountId = "acc_hdfc"
            ),
            MonthlyIncome(
                id = "inc_jan",
                title = "Jan Next Month Income",
                amount = 500.0,
                incomeDate = "2027-01-05",
                creditedToAccount = true,
                linkedAccountId = "acc_hdfc"
            )
        )
        val expenses = listOf(
            DailyExpense(
                id = "exp_16",
                title = "Tea & Snacks",
                amount = 200.0,
                expenseDate = "2026-12-16",
                deductedFromAccount = true,
                linkedAccountId = "acc_hdfc"
            ),
            DailyExpense(
                id = "exp_15",
                title = "Petrol",
                amount = 300.0,
                expenseDate = "2026-12-15",
                deductedFromAccount = true,
                linkedAccountId = "acc_hdfc"
            ),
            DailyExpense(
                id = "exp_ignored",
                title = "Unlinked Cash Note",
                amount = 999.0,
                expenseDate = "2026-12-17",
                deductedFromAccount = false,
                linkedAccountId = ""
            )
        )

        val statement = BankStatementCalculator.buildMonthlyStatement(
            yearMonth = "2026-12",
            accounts = accounts,
            allIncomes = incomes,
            allExpenses = expenses,
            allTransactions = emptyList()
        )

        assertEquals(2000.0, statement.openingBalance, 0.01)
        assertEquals(1000.0, statement.totalCredits, 0.01)
        assertEquals(500.0, statement.totalDebits, 0.01)
        assertEquals(500.0, statement.netChange, 0.01)
        assertEquals(2500.0, statement.closingBalance, 0.01)
        assertEquals(1, statement.creditCount)
        assertEquals(2, statement.debitCount)
        assertEquals(3, statement.entries.size)

        // Credits precede debits on same date (2026-12-15)
        assertEquals("inc_inc_15", statement.entries[0].id)
        assertEquals(3000.0, statement.entries[0].runningBalance, 0.01)

        assertEquals("exp_exp_15", statement.entries[1].id)
        assertEquals(2700.0, statement.entries[1].runningBalance, 0.01)

        assertEquals("exp_exp_16", statement.entries[2].id)
        assertEquals(2500.0, statement.entries[2].runningBalance, 0.01)

        // Report table includes opening, 3 rows, closing = 5 rows
        val table = BankStatementCalculator.buildReportTable(statement)
        assertEquals(5, table.rows.size)
        assertTrue(table.rows.first()[1].contains("OPENING BALANCE"))
        assertTrue(table.rows.last()[1].contains("CLOSING BALANCE"))
    }

    @Test
    fun bankStatement_includesBankSyncedBusinessAndSoundOrderNetOnlyWhenActive() {
        val accounts = listOf(BankAccount(id = "acc_1", name = "SBI", balance = 10000.0))
        val bizEntries = listOf(
            BusinessEntry(
                id = "b1",
                businessName = "Meldi Sound",
                title = "DJ Booking",
                entryType = BusinessEntryType.INCOME.name,
                amount = 4000.0,
                entryDate = "2026-12-10",
                syncedToBank = true,
                linkedAccountId = "acc_1"
            ),
            BusinessEntry(
                id = "b2",
                businessName = "Meldi Sound",
                title = "Cable Repair (Cash)",
                entryType = BusinessEntryType.EXPENSE.name,
                amount = 500.0,
                entryDate = "2026-12-11",
                syncedToBank = false,
                linkedAccountId = "acc_1"
            )
        )
        val orders = listOf(
            SoundOrder(
                id = "o1",
                businessName = "Meldi Sound",
                orderTitle = "Wedding Barat",
                eventDate = "2026-12-12",
                status = SoundOrderStatus.COMPLETED.name,
                syncedToBank = true,
                linkedAccountId = "acc_1",
                syncedNetAmount = 3500.0
            ),
            SoundOrder(
                id = "o2",
                businessName = "Meldi Sound",
                orderTitle = "Cancelled Show",
                eventDate = "2026-12-13",
                status = SoundOrderStatus.CANCELLED.name,
                syncedToBank = true,
                linkedAccountId = "acc_1",
                syncedNetAmount = 2000.0
            )
        )

        val st = BankStatementCalculator.buildMonthlyStatement(
            yearMonth = "2026-12",
            accounts = accounts,
            allIncomes = emptyList(),
            allExpenses = emptyList(),
            allTransactions = emptyList(),
            allBusinessEntries = bizEntries,
            allSoundOrders = orders
        )

        assertEquals(2, st.entries.size)
        assertEquals(7500.0, st.totalCredits, 0.01)
        assertEquals(0.0, st.totalDebits, 0.01)
        assertEquals(2500.0, st.openingBalance, 0.01)
        assertEquals(10000.0, st.closingBalance, 0.01)
    }

    @Test
    fun salarySlip_buildsEarningsDeductionsWordsAndStatusStampCorrectly() {
        val summary = AttendanceMonthlySummary(
            yearMonth = "2026-12",
            calendarDaysInMonth = 31,
            totalWorkingDays = 26,
            presentDays = 24,
            absentDays = 1,
            halfDays = 2,
            paidLeaveDays = 0,
            unpaidLeaveDays = 0,
            weeklyOffDays = 5,
            publicHolidayDays = 0,
            lateArrivalCount = 0,
            earlyDepartureCount = 0,
            gpsVerifiedCount = 20,
            totalWorkingHours = 200.0,
            totalOvertimeHours = 4.0,
            attendancePercent = 92.3
        )
        val salary = SalaryBreakdown(
            yearMonth = "2026-12",
            salaryMode = SalaryMode.MONTHLY,
            monthlyBasicSalary = 26000.0,
            effectiveDailyRate = 1000.0,
            totalPaidDays = 24.0,
            totalUnpaidDays = 2.0,
            absentDeduction = 1000.0,
            halfDayDeduction = 1000.0,
            unpaidLeaveDeduction = 0.0,
            attendanceDeductionApplied = 2000.0,
            manualOtherDeductions = 500.0,
            duplicateDeductionPrevented = false,
            overtimeHours = 4.0,
            overtimeAmount = 1000.0,
            grossPayableBeforeAdvance = 24500.0,
            totalSalaryAdvance = 3000.0,
            advanceCount = 1,
            finalPayableSalary = 21500.0
        )
        val config = SalaryAttendanceConfig(
            userId = "u1",
            jobCompanyName = "Meldi Enterprises",
            employeeName = "Rajesh Patel",
            employeeId = "EMP-042",
            designation = "Sound Engineer",
            department = "Live Audio",
            companyAddress = "Surat, Gujarat",
            companyPhone = "9876543210",
            bankAccountNo = "XXXX1234",
            panNumber = "abcde1234f",
            uanNumber = "100200300400",
            paymentModeLabel = "NEFT"
        )
        val advances = listOf(
            SalaryAdvance(
                id = "adv_1",
                amount = 3000.0,
                advanceDate = "2026-12-10",
                salaryYearMonth = "2026-12",
                notes = "Mid-month upaad"
            )
        )

        val payableSlip = SalarySlipPdfGenerator.buildSalarySlipData(
            yearMonth = "2026-12",
            summary = summary,
            salary = salary,
            config = config,
            advancesInMonth = advances,
            isApprovedToBank = false
        )

        assertFalse(payableSlip.isPaidCredited)
        assertEquals("PAYABLE SLIP", payableSlip.statusStamp)
        assertEquals("ABCDE1234F", payableSlip.panNumber)
        assertEquals(27000.0, payableSlip.grossEarnings, 0.01) // 26000 basic + 1000 OT
        assertEquals(5500.0, payableSlip.totalDeductions, 0.01) // 1000 + 1000 + 500 + 3000
        assertEquals(21500.0, payableSlip.netPayableSalary, 0.01)
        assertTrue(payableSlip.amountInEnglishWords.contains("Twenty One Thousand Five Hundred", ignoreCase = true))
        assertTrue(payableSlip.amountInGujaratiWords.isNotBlank())
        assertTrue(config.hasSlipProfileInfo)

        val paidSlip = SalarySlipPdfGenerator.buildSalarySlipData(
            yearMonth = "2026-12",
            summary = summary,
            salary = salary,
            config = config,
            advancesInMonth = advances,
            isApprovedToBank = true
        )
        assertTrue(paidSlip.isPaidCredited)
        assertEquals("PAID / CREDITED", paidSlip.statusStamp)
    }
}
