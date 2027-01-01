package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.AdvancePaymentMode
import com.example.data.model.BankAccount
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.BusinessPeriodMode
import com.example.data.model.BusinessProfile
import com.example.data.model.BusinessProfileType
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryMode
import com.example.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SalaryAdvanceSipAndBusinessTest {

    @Test
    fun salaryAdvance_deductsFromMonthlyPayableSalaryAndApproval() {
        val currentYm = InrFormatter.currentYearMonth()
        val prevYm = AttendanceCalculator.shiftYearMonth(currentYm, -1)

        val config = SalaryAttendanceConfig(
            salaryMode = SalaryMode.MONTHLY.name,
            monthlyBasicSalary = 50_000.0
        )

        val advances = listOf(
            SalaryAdvance(
                id = "adv_1",
                salaryYearMonth = currentYm,
                advanceDate = "$currentYm-05",
                amount = 3_000.0,
                paymentMode = AdvancePaymentMode.CASH.name,
                notes = "Home expense"
            ),
            SalaryAdvance(
                id = "adv_2",
                salaryYearMonth = currentYm,
                advanceDate = "$currentYm-15",
                amount = 2_000.0,
                paymentMode = AdvancePaymentMode.UPI.name,
                notes = "Fuel advance"
            ),
            // Different month advance must NOT affect currentYm
            SalaryAdvance(
                id = "adv_prev",
                salaryYearMonth = prevYm,
                advanceDate = "$prevYm-10",
                amount = 4_000.0,
                paymentMode = AdvancePaymentMode.CASH.name
            )
        )

        val attSummary = AttendanceCalculator.computeMonthlySummary(currentYm, emptyList(), config)
        val breakdown = AttendanceCalculator.computeSalaryBreakdown(attSummary, config, advances)

        assertEquals(50_000.0, breakdown.grossPayableBeforeAdvance, 0.01)
        assertEquals(5_000.0, breakdown.totalSalaryAdvance, 0.01)
        assertEquals(2, breakdown.advanceCount)
        assertEquals(45_000.0, breakdown.finalPayableSalary, 0.01)

        val pending = SavingsReportCalculator.computePendingSalaryApproval(
            allIncomes = emptyList(),
            allAttendanceRecords = emptyList(),
            salaryConfig = config,
            allSalaryAdvances = advances
        )
        assertNotNull(pending)
        assertEquals(50_000.0, pending!!.grossPayableSalary, 0.01)
        assertEquals(5_000.0, pending.totalSalaryAdvance, 0.01)
        assertEquals(2, pending.advanceCount)
        assertEquals(45_000.0, pending.payableSalary, 0.01)
    }

    @Test
    fun salaryAdvance_exceedingGrossSalary_clampsNetPayableToZero() {
        val currentYm = InrFormatter.currentYearMonth()
        val config = SalaryAttendanceConfig(
            salaryMode = SalaryMode.MONTHLY.name,
            monthlyBasicSalary = 15_000.0
        )
        val hugeAdvance = listOf(
            SalaryAdvance(
                id = "adv_big",
                salaryYearMonth = currentYm,
                advanceDate = "$currentYm-02",
                amount = 20_000.0
            )
        )
        val attSummary = AttendanceCalculator.computeMonthlySummary(currentYm, emptyList(), config)
        val breakdown = AttendanceCalculator.computeSalaryBreakdown(attSummary, config, hugeAdvance)

        assertEquals(15_000.0, breakdown.grossPayableBeforeAdvance, 0.01)
        assertEquals(20_000.0, breakdown.totalSalaryAdvance, 0.01)
        assertEquals(0.0, breakdown.finalPayableSalary, 0.01)
    }

    @Test
    fun withdrawnSip_excludedFromHeldHoldingsAndYearlyInvestmentTotals() {
        val year = InrFormatter.currentYear()
        val activeSip = Investment(
            id = "sip_active",
            name = "Nifty 50 Index SIP",
            category = InvestmentCategory.MUTUAL_FUND.name,
            investedPrincipal = 12_000.0,
            currentValue = 13_500.0,
            monthlySipAmount = 4_000.0,
            status = InvestmentStatus.ACTIVE.name
        )
        val withdrawnSip = Investment(
            id = "sip_withdrawn",
            name = "Old Smallcap SIP",
            category = InvestmentCategory.MUTUAL_FUND.name,
            investedPrincipal = 25_000.0,
            currentValue = 30_000.0,
            monthlySipAmount = 5_000.0,
            status = InvestmentStatus.SOLD.name
        )

        assertTrue(activeSip.isCurrentlyHeld)
        assertFalse(withdrawnSip.isCurrentlyHeld)

        val txs = listOf(
            InvestmentTransaction(
                id = "tx_1",
                investmentId = "sip_active",
                investmentName = activeSip.name,
                category = InvestmentCategory.MUTUAL_FUND.name,
                txType = TransactionType.SIP_INSTALLMENT.name,
                amount = 4_000.0,
                txDate = "$year-01-10"
            ),
            InvestmentTransaction(
                id = "tx_2",
                investmentId = "sip_active",
                investmentName = activeSip.name,
                category = InvestmentCategory.MUTUAL_FUND.name,
                txType = TransactionType.SIP_INSTALLMENT.name,
                amount = 4_000.0,
                txDate = "$year-02-10"
            ),
            // Old withdrawn SIP installment in the same year must NOT appear in yearly investment!
            InvestmentTransaction(
                id = "tx_old_1",
                investmentId = "sip_withdrawn",
                investmentName = withdrawnSip.name,
                category = InvestmentCategory.MUTUAL_FUND.name,
                txType = TransactionType.SIP_INSTALLMENT.name,
                amount = 5_000.0,
                txDate = "$year-01-05"
            ),
            InvestmentTransaction(
                id = "tx_old_sell",
                investmentId = "sip_withdrawn",
                investmentName = withdrawnSip.name,
                category = InvestmentCategory.MUTUAL_FUND.name,
                txType = TransactionType.SELL.name,
                amount = 30_000.0,
                txDate = "$year-02-01"
            )
        )

        val summary = FinancialCalculators.computePortfolioSummary(
            investments = listOf(activeSip, withdrawnSip),
            transactions = txs,
            accounts = emptyList(),
            reminders = emptyList(),
            goals = emptyList()
        )

        assertEquals(4_000.0, summary.activeMonthlySipTotal, 0.01)
        assertEquals(12_000.0, summary.totalInvestedPrincipal, 0.01)
        assertEquals(13_500.0, summary.totalCurrentValue, 0.01)
        assertEquals(8_000.0, summary.yearlyInvestmentCurrentYear, 0.01)
        val currentYearPerf = summary.yearPerformance.firstOrNull { it.year == year }
        assertNotNull(currentYearPerf)
        assertEquals(8_000.0, currentYearPerf!!.totalInvested, 0.01)
    }

    @Test
    fun businessPnlCalculator_tracksSoundBusinessIncomeExpenseProfitLossAndReports() {
        val soundBiz = BusinessProfile(
            id = "biz_sound",
            name = "Sound Business (સાઉન્ડ નો ધંધો)",
            profileType = BusinessProfileType.BUSINESS.name,
            category = "Sound & Events",
            defaultAccountId = "bank_1"
        )
        val bank = BankAccount(
            id = "bank_1",
            name = "HDFC Main Bank",
            accountType = AccountType.BANK.name,
            balance = 100_000.0
        )

        val entries = listOf(
            BusinessEntry(
                id = "e1",
                businessId = "biz_sound",
                businessName = soundBiz.name,
                entryType = BusinessEntryType.INCOME.name,
                title = "Navratri DJ Sound Booking",
                category = "Event / DJ Booking",
                amount = 45_000.0,
                entryDate = "2026-10-15",
                linkedAccountId = "bank_1",
                syncedToBank = true
            ),
            BusinessEntry(
                id = "e2",
                businessId = "biz_sound",
                businessName = soundBiz.name,
                entryType = BusinessEntryType.INCOME.name,
                title = "Wedding Sound Setup",
                category = "Wedding / Function",
                amount = 35_000.0,
                entryDate = "2027-02-12",
                linkedAccountId = "bank_1",
                syncedToBank = true
            ),
            BusinessEntry(
                id = "e3",
                businessId = "biz_sound",
                businessName = soundBiz.name,
                entryType = BusinessEntryType.EXPENSE.name,
                title = "Speaker Amplifier Repair",
                category = "Equipment & Repair",
                amount = 12_000.0,
                entryDate = "2026-10-18",
                linkedAccountId = "bank_1",
                syncedToBank = true
            ),
            BusinessEntry(
                id = "e4",
                businessId = "biz_sound",
                businessName = soundBiz.name,
                entryType = BusinessEntryType.EXPENSE.name,
                title = "Helper Wages & Tempo Transport",
                category = "Staff / Helper Wages",
                amount = 8_000.0,
                entryDate = "2027-02-13",
                linkedAccountId = "bank_1",
                syncedToBank = false
            )
        )

        // Calendar Year 2026: only Oct entries (45,000 income - 12,000 expense = 33,000 profit)
        val cy2026Entries = BusinessPnlCalculator.filterEntries(
            allEntries = entries,
            selectedBusinessId = "biz_sound",
            periodMode = BusinessPeriodMode.CALENDAR_YEAR,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )
        val cy2026Pnl = BusinessPnlCalculator.computePnlSummary(
            filteredEntries = cy2026Entries,
            selectedBusiness = soundBiz,
            periodMode = BusinessPeriodMode.CALENDAR_YEAR,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )
        assertEquals(45_000.0, cy2026Pnl.totalIncome, 0.01)
        assertEquals(12_000.0, cy2026Pnl.totalExpense, 0.01)
        assertEquals(33_000.0, cy2026Pnl.netProfitLoss, 0.01)

        // Indian FY 2026-27 (Apr 2026 – Mar 2027): includes BOTH Oct 2026 & Feb 2027!
        val fy2627Entries = BusinessPnlCalculator.filterEntries(
            allEntries = entries,
            selectedBusinessId = "biz_sound",
            periodMode = BusinessPeriodMode.FINANCIAL_YEAR,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )
        val fy2627Pnl = BusinessPnlCalculator.computePnlSummary(
            filteredEntries = fy2627Entries,
            selectedBusiness = soundBiz,
            periodMode = BusinessPeriodMode.FINANCIAL_YEAR,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )
        assertEquals(80_000.0, fy2627Pnl.totalIncome, 0.01)
        assertEquals(20_000.0, fy2627Pnl.totalExpense, 0.01)
        assertEquals(60_000.0, fy2627Pnl.netProfitLoss, 0.01)
        assertEquals(75.0, fy2627Pnl.profitMarginPercent, 0.01)
        assertEquals(80_000.0, fy2627Pnl.bankCreditedIncome, 0.01)
        assertEquals(12_000.0, fy2627Pnl.bankDebitedExpense, 0.01)
        assertEquals(2, fy2627Pnl.monthlyBreakdown.size)

        // Report table contains all 4 rows and Profit summary metric
        val report = BusinessPnlCalculator.buildBusinessReportTable(
            summary = fy2627Pnl,
            filteredEntries = fy2627Entries,
            accounts = listOf(bank)
        )
        assertEquals(4, report.rows.size)
        assertTrue(report.title.contains("Sound Business"))
        assertTrue(report.summaryMetrics.any { it.first == "Net Profit" })
    }
}
