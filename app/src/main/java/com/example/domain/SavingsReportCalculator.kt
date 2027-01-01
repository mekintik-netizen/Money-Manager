package com.example.domain

import com.example.data.model.AttendanceRecord
import com.example.data.model.BankAccount
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.IncomeSource
import com.example.data.model.InvestmentTransaction
import com.example.data.model.MonthlyCashflowTrendPoint
import com.example.data.model.MonthlyIncome
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PendingSalaryApproval
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryMode
import com.example.data.model.TransactionType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object SavingsReportCalculator {

    private val incomeTxTypes = setOf(
        TransactionType.DIVIDEND,
        TransactionType.INTEREST,
        TransactionType.COUPON,
        TransactionType.RENTAL
    )

    private val investOutflowTxTypes = setOf(
        TransactionType.BUY,
        TransactionType.SIP_INSTALLMENT
    )

    fun computeReport(
        yearMonth: String,
        allIncomes: List<MonthlyIncome>,
        allExpenses: List<DailyExpense>,
        allBudgets: List<ExpenseBudget>,
        allTransactions: List<InvestmentTransaction>,
        allAttendanceRecords: List<AttendanceRecord>,
        salaryConfig: SalaryAttendanceConfig?,
        accounts: List<BankAccount>,
        allSalaryAdvances: List<SalaryAdvance> = emptyList()
    ): MonthlySavingsReport {
        val snapshot = computeMonthCore(
            yearMonth = yearMonth,
            allIncomes = allIncomes,
            allExpenses = allExpenses,
            allTransactions = allTransactions,
            allAttendanceRecords = allAttendanceRecords,
            salaryConfig = salaryConfig,
            allSalaryAdvances = allSalaryAdvances
        )

        val expenseSummary = ExpenseAnalytics.computeMonthlySummary(yearMonth, allExpenses, allBudgets)
        val salaryDocId = MonthlyIncome.salaryApprovalDocId(yearMonth)
        val monthIncomes = allIncomes
            .filter { it.incomeDate.startsWith(yearMonth) || it.id == salaryDocId }
            .sortedByDescending { it.incomeDate }

        // Build 6-month rolling bank cash-flow trend ending at selected yearMonth
        val trend = (-5..0).map { offset ->
            val ym = AttendanceCalculator.shiftYearMonth(yearMonth, offset)
            val core = if (offset == 0) {
                snapshot
            } else {
                computeMonthCore(
                    yearMonth = ym,
                    allIncomes = allIncomes,
                    allExpenses = allExpenses,
                    allTransactions = allTransactions,
                    allAttendanceRecords = allAttendanceRecords,
                    salaryConfig = salaryConfig,
                    allSalaryAdvances = allSalaryAdvances
                )
            }
            MonthlyCashflowTrendPoint(
                yearMonth = ym,
                shortLabel = shortMonthLabel(ym),
                totalIncome = core.totalBankDeposits,
                totalExpenses = core.totalExpenses,
                investmentsOutflow = core.investmentsOutflow,
                netSavings = core.netSavings,
                cashInHand = core.netBankFlow
            )
        }

        val savingsRate = if (snapshot.totalBankDeposits > 0.0) {
            (snapshot.netSavings / snapshot.totalBankDeposits) * 100.0
        } else 0.0

        val cashInHandRate = if (snapshot.totalBankDeposits > 0.0) {
            (snapshot.netBankFlow / snapshot.totalBankDeposits) * 100.0
        } else 0.0

        val totalLiquid = accounts.sumOf { it.balance }

        return MonthlySavingsReport(
            yearMonth = yearMonth,
            monthLabel = AttendanceCalculator.formatMonthLabel(yearMonth),
            attendancePayableSalary = snapshot.attendanceSalary,
            attendanceSalaryConfigured = snapshot.salaryConfigured,
            salaryApprovedForMonth = snapshot.salaryApprovedForMonth,
            salaryApprovalIncomeId = snapshot.salaryApprovalIncomeId,
            approvedSalaryCreditedToBank = snapshot.approvedSalaryCreditedToBank,
            otherBankDepositsTotal = snapshot.otherBankDepositsTotal,
            portfolioCashIncome = snapshot.portfolioIncome,
            customIncomeTotal = snapshot.customIncomeTotal,
            customIncomesInMonth = monthIncomes,
            totalIncome = snapshot.totalBankDeposits,
            totalExpenses = snapshot.totalExpenses,
            expenseCount = expenseSummary.transactionCount,
            topExpenseCategories = expenseSummary.categoryBreakdown,
            netSavingsBeforeInvestments = snapshot.netSavings,
            savingsRatePercent = savingsRate,
            monthlyInvestmentsOutflow = snapshot.investmentsOutflow,
            cashInHandAfterInvestments = snapshot.netBankFlow,
            cashInHandRatePercent = cashInHandRate,
            totalLiquidAccountBalance = totalLiquid,
            sixMonthTrend = trend,
            attendanceGrossSalary = snapshot.attendanceGrossSalary,
            salaryAdvanceTotal = snapshot.salaryAdvanceTotal,
            salaryAdvanceCount = snapshot.salaryAdvanceCount
        )
    }

    /**
     * Determines whether a 1st-of-month (or pending monthly) salary approval prompt should be shown.
     * Once approved via deterministic doc `salary_YYYY-MM`, returns null until the next month.
     */
    fun computePendingSalaryApproval(
        allIncomes: List<MonthlyIncome>,
        allAttendanceRecords: List<AttendanceRecord>,
        salaryConfig: SalaryAttendanceConfig?,
        allSalaryAdvances: List<SalaryAdvance> = emptyList()
    ): PendingSalaryApproval? {
        if (salaryConfig == null) return null
        val configured = (salaryConfig.salaryModeEnum == SalaryMode.MONTHLY && salaryConfig.monthlyBasicSalary > 0.0) ||
            (salaryConfig.salaryModeEnum == SalaryMode.DAILY && salaryConfig.dailySalaryRate > 0.0)
        if (!configured) return null

        val cal = Calendar.getInstance()
        val isFirstOfMonth = cal.get(Calendar.DAY_OF_MONTH) == 1
        val currentYm = InrFormatter.currentYearMonth()
        val currentDocId = MonthlyIncome.salaryApprovalDocId(currentYm)
        val currentAlreadyApproved = allIncomes.any { it.id == currentDocId }

        if (!currentAlreadyApproved) {
            val currSummary = AttendanceCalculator.computeMonthlySummary(currentYm, allAttendanceRecords, salaryConfig)
            val currBreakdown = AttendanceCalculator.computeSalaryBreakdown(currSummary, salaryConfig, allSalaryAdvances)
            if (currBreakdown.grossPayableBeforeAdvance > 0.0) {
                return PendingSalaryApproval(
                    yearMonth = currentYm,
                    monthLabel = AttendanceCalculator.formatMonthLabel(currentYm),
                    payableSalary = currBreakdown.finalPayableSalary,
                    isFirstOfMonth = isFirstOfMonth,
                    grossPayableSalary = currBreakdown.grossPayableBeforeAdvance,
                    totalSalaryAdvance = currBreakdown.totalSalaryAdvance,
                    advanceCount = currBreakdown.advanceCount
                )
            }
            // Fallback for daily-rate users on the 1st before marking current month's attendance
            val prevYm = AttendanceCalculator.shiftYearMonth(currentYm, -1)
            val prevDocId = MonthlyIncome.salaryApprovalDocId(prevYm)
            if (allIncomes.none { it.id == prevDocId }) {
                val prevSummary = AttendanceCalculator.computeMonthlySummary(prevYm, allAttendanceRecords, salaryConfig)
                val prevBreakdown = AttendanceCalculator.computeSalaryBreakdown(prevSummary, salaryConfig, allSalaryAdvances)
                if (prevBreakdown.grossPayableBeforeAdvance > 0.0) {
                    return PendingSalaryApproval(
                        yearMonth = prevYm,
                        monthLabel = AttendanceCalculator.formatMonthLabel(prevYm),
                        payableSalary = prevBreakdown.finalPayableSalary,
                        isFirstOfMonth = isFirstOfMonth,
                        grossPayableSalary = prevBreakdown.grossPayableBeforeAdvance,
                        totalSalaryAdvance = prevBreakdown.totalSalaryAdvance,
                        advanceCount = prevBreakdown.advanceCount
                    )
                }
            }
        }
        return null
    }

    private data class MonthCore(
        val attendanceSalary: Double,
        val attendanceGrossSalary: Double,
        val salaryAdvanceTotal: Double,
        val salaryAdvanceCount: Int,
        val salaryConfigured: Boolean,
        val salaryApprovedForMonth: Boolean,
        val salaryApprovalIncomeId: String?,
        val approvedSalaryCreditedToBank: Double,
        val otherBankDepositsTotal: Double,
        val portfolioIncome: Double,
        val customIncomeTotal: Double,
        val totalBankDeposits: Double,
        val totalExpenses: Double,
        val investmentsOutflow: Double,
        val netSavings: Double,
        val netBankFlow: Double
    )

    private fun computeMonthCore(
        yearMonth: String,
        allIncomes: List<MonthlyIncome>,
        allExpenses: List<DailyExpense>,
        allTransactions: List<InvestmentTransaction>,
        allAttendanceRecords: List<AttendanceRecord>,
        salaryConfig: SalaryAttendanceConfig?,
        allSalaryAdvances: List<SalaryAdvance> = emptyList()
    ): MonthCore {
        val salaryConfigured = salaryConfig != null && (
            (salaryConfig.salaryModeEnum == SalaryMode.MONTHLY && salaryConfig.monthlyBasicSalary > 0.0) ||
                (salaryConfig.salaryModeEnum == SalaryMode.DAILY && salaryConfig.dailySalaryRate > 0.0)
            )
        // Attendance payable salary (net after salary advances) is reference-only — NEVER subtracted from by expenses or SIP!
        val salaryBreakdown = if (salaryConfigured && salaryConfig != null) {
            val attSummary = AttendanceCalculator.computeMonthlySummary(yearMonth, allAttendanceRecords, salaryConfig)
            AttendanceCalculator.computeSalaryBreakdown(attSummary, salaryConfig, allSalaryAdvances)
        } else {
            null
        }
        val attendanceSalary = salaryBreakdown?.finalPayableSalary ?: 0.0
        val attendanceGrossSalary = salaryBreakdown?.grossPayableBeforeAdvance ?: 0.0
        val salaryAdvanceTotal = salaryBreakdown?.totalSalaryAdvance ?: 0.0
        val salaryAdvanceCount = salaryBreakdown?.advanceCount ?: 0

        val salaryDocId = MonthlyIncome.salaryApprovalDocId(yearMonth)
        val approvedSalaryDoc = allIncomes.firstOrNull { it.id == salaryDocId }
        val salaryApprovedForMonth = approvedSalaryDoc != null

        val monthTxs = allTransactions.filter { it.txDate.startsWith(yearMonth) }
        val portfolioIncome = monthTxs
            .filter { it.txTypeEnum in incomeTxTypes }
            .sumOf { it.amount }

        val monthIncomes = allIncomes.filter { it.incomeDate.startsWith(yearMonth) || it.id == salaryDocId }
        val customIncomeTotal = monthIncomes.sumOf { it.amount }

        val approvedSalaryCredited = monthIncomes
            .filter { it.id == salaryDocId || it.sourceEnum == IncomeSource.SALARY_MANUAL }
            .sumOf { it.amount }

        val otherDeposits = monthIncomes
            .filter { it.id != salaryDocId && it.sourceEnum != IncomeSource.SALARY_MANUAL }
            .sumOf { it.amount } + portfolioIncome

        // STRICT BANK-BALANCE-FIRST RULE:
        // Only approved salary credited to bank + bank-deposit other income + portfolio payouts
        // count as monthly bank inflows. Expenses & SIP are deducted from Bank Balance, NEVER from unapproved salary.
        val totalBankDeposits = approvedSalaryCredited + otherDeposits

        val totalExpenses = allExpenses
            .filter { it.expenseDate.startsWith(yearMonth) }
            .sumOf { it.amount }

        val investmentsOutflow = monthTxs
            .filter { it.txTypeEnum in investOutflowTxTypes }
            .sumOf { it.amount }

        val netSavings = totalBankDeposits - totalExpenses
        val netBankFlow = netSavings - investmentsOutflow

        return MonthCore(
            attendanceSalary = attendanceSalary,
            attendanceGrossSalary = attendanceGrossSalary,
            salaryAdvanceTotal = salaryAdvanceTotal,
            salaryAdvanceCount = salaryAdvanceCount,
            salaryConfigured = salaryConfigured,
            salaryApprovedForMonth = salaryApprovedForMonth,
            salaryApprovalIncomeId = approvedSalaryDoc?.id,
            approvedSalaryCreditedToBank = approvedSalaryCredited,
            otherBankDepositsTotal = otherDeposits,
            portfolioIncome = portfolioIncome,
            customIncomeTotal = customIncomeTotal,
            totalBankDeposits = totalBankDeposits,
            totalExpenses = totalExpenses,
            investmentsOutflow = investmentsOutflow,
            netSavings = netSavings,
            netBankFlow = netBankFlow
        )
    }

    fun shortMonthLabel(yearMonth: String): String {
        val parts = yearMonth.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 11
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, year)
        cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return SimpleDateFormat("MMM", Locale.US).format(cal.time)
    }

    fun buildSavingsStatementReport(
        report: MonthlySavingsReport,
        deductInvestmentsFromCashInHand: Boolean
    ): ReportTableData {
        val primaryBankFlow = if (deductInvestmentsFromCashInHand) {
            report.cashInHandAfterInvestments
        } else {
            report.netSavingsBeforeInvestments
        }
        val rows = mutableListOf<List<String>>()

        // 1. Bank Deposits & Credits Section
        if (report.portfolioCashIncome > 0.0) {
            rows.add(
                listOf(
                    "BANK CREDIT",
                    "Investment Cash Income",
                    "Div / Int / Rent",
                    "+${InrFormatter.format(report.portfolioCashIncome, true)}",
                    "Recorded portfolio payouts in ${report.monthLabel}"
                )
            )
        }
        report.customIncomesInMonth.forEach { inc ->
            val tag = if (inc.isApprovedSalaryDoc()) "SALARY CREDIT" else if (inc.creditedToAccount) "BANK DEPOSIT" else "INCOME"
            rows.add(
                listOf(
                    tag,
                    inc.title,
                    inc.sourceDisplayLabel,
                    "+${InrFormatter.format(inc.amount, true)}",
                    "${inc.incomeDate}${if (inc.creditedToAccount) " • Credited to Bank" else ""}${if (inc.notes.isNotBlank()) " • ${inc.notes}" else ""}"
                )
            )
        }
        rows.add(
            listOf(
                "TOTAL CREDITS",
                "Total Bank Deposits & Credits",
                "Approved Salary + Deposits",
                InrFormatter.format(report.totalIncome, true),
                ""
            )
        )

        // 2. Expense Breakdown Section (Deducted from Bank Balance)
        report.topExpenseCategories.forEach { cat ->
            rows.add(
                listOf(
                    "BANK EXPENSE",
                    "${cat.category.displayName} (${cat.category.gujaratiLabel})",
                    "${cat.count} txns",
                    "-${InrFormatter.format(cat.spentAmount, true)}",
                    "${InrFormatter.formatPercent(cat.sharePercent)} • Deducted from Bank/Cash"
                )
            )
        }
        rows.add(
            listOf(
                "TOTAL EXPENSE",
                "Total Daily Expenses (From Bank)",
                "${report.expenseCount} entries",
                "-${InrFormatter.format(report.totalExpenses, true)}",
                "Never deducted from Attendance Salary"
            )
        )

        // 3. Bank Cash-Flow & Live Balance Reconciliation
        rows.add(
            listOf(
                "NET BANK SAVING",
                "Net Bank Savings (Credits - Expenses)",
                InrFormatter.formatPercent(report.savingsRatePercent),
                InrFormatter.formatSigned(report.netSavingsBeforeInvestments, true),
                "Before SIP / investment debits"
            )
        )
        rows.add(
            listOf(
                "BANK SIP/BUY",
                "Monthly SIP & New Investments (From Bank)",
                "Capital Transfer",
                "-${InrFormatter.format(report.monthlyInvestmentsOutflow, true)}",
                if (deductInvestmentsFromCashInHand) "Deducted from Bank Balance" else "Shown separately"
            )
        )
        rows.add(
            listOf(
                "NET BANK FLOW",
                "Monthly Net Bank Surplus / Flow",
                if (deductInvestmentsFromCashInHand) "After SIP" else "Before SIP",
                InrFormatter.formatSigned(primaryBankFlow, true),
                "Credits - Expenses - SIP"
            )
        )
        rows.add(
            listOf(
                "LIVE BALANCE",
                "Current Bank & Cash Balance on Hand",
                "Live Accounts Total",
                InrFormatter.format(report.totalLiquidAccountBalance, true),
                "Actual remaining Bank & Cash balance"
            )
        )

        // 4. Reference-only Attendance Salary
        if (report.attendanceSalaryConfigured) {
            rows.add(
                listOf(
                    "SALARY REF",
                    "Job Attendance Payable Salary (Reference Only)",
                    if (report.salaryApprovedForMonth) "Approved to Bank" else "Pending Approval",
                    InrFormatter.format(report.attendancePayableSalary, true),
                    "Expenses & SIP are never deducted from Attendance Salary"
                )
            )
        }

        return ReportTableData(
            title = "Bank Balance & Monthly Savings Statement — ${report.monthLabel}",
            subtitle = "MY MONEY MANAGER • Bank Deposits, Bank Expenses & SIP Cash-Flow (INR)",
            generatedDate = InrFormatter.todayIso(),
            summaryMetrics = listOf(
                "Month" to report.monthLabel,
                "Live Bank & Cash Balance" to InrFormatter.format(report.totalLiquidAccountBalance, true),
                "Bank Deposits & Approved Salary" to InrFormatter.format(report.totalIncome, true),
                "Daily Expenses (From Bank)" to InrFormatter.format(report.totalExpenses, true),
                "SIP & Investments (From Bank)" to InrFormatter.format(report.monthlyInvestmentsOutflow, true),
                "Monthly Net Bank Flow" to InrFormatter.formatSigned(primaryBankFlow, true)
            ),
            headers = listOf("Section", "Item / Description", "Category / Mode", "Amount (₹)", "Remarks"),
            rows = rows
        )
    }
}
