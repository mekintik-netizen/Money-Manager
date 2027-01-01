package com.example.data.repository

import com.example.data.model.BankAccount
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PortfolioSummary
import com.example.domain.FinancialCalculators
import com.example.domain.InrFormatter
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class WealthAiRepository {

    // Lazily initialized Firebase AI Logic model (no API key needed; App Check handles attestation)
    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content {
                text(
                    """
                    You are the AI Investment & Wealth Assistant inside MY MONEY MANAGER for an Indian investor.
                    All monetary figures MUST use Indian Rupees (₹ INR) and Indian numbering (Lakhs / Crores when helpful).

                    LANGUAGE RULE:
                    - Respond in the exact language the user writes in. If the user asks in Gujarati (ગુજરાતી), reply fluently, clearly, and naturally in Gujarati while keeping ₹ INR figures crystal clear. If the user asks in English or Hinglish, reply in that language.

                    STRICT SECURITY & COMPLIANCE RULES:
                    1. Access ONLY the authenticated user's portfolio context provided in the prompt. Never mention or infer any other user's data.
                    2. NEVER guarantee investment returns. Clearly state that any future projections (1Y, 3Y, 5Y, 10Y+) are hypothetical estimates, not guaranteed returns.
                    3. NEVER execute or claim to execute buy, sell, redeem, or transfer orders. If asked to buy/sell, clarify you are a read-only educational advisor and cannot execute trades.
                    4. Clearly distinguish general financial education from SEBI-registered personalized investment advice.
                    5. Never fabricate live market prices or returns; cite the price source (Manual / Estimated / Verified) from the user's records.
                    6. Separate invested principal, unrealized market gain/loss, realized profit, dividends/interest/rental income, and fees/taxes accurately.
                    7. Provide actionable, concise, structured insights covering portfolio analysis, risk concentration alerts (e.g., >50% in a single category or stock), diversification insights, goal-based SIP math, daily expense & budget tracking insights, and monthly/yearly summaries.
                    """.trimIndent()
                )
            }
        )
    }

    fun buildUserPortfolioContext(
        summary: PortfolioSummary,
        investments: List<Investment>,
        accounts: List<BankAccount>,
        goals: List<InvestmentGoal>,
        expenseSummary: ExpenseMonthlySummary? = null,
        savingsReport: MonthlySavingsReport? = null
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== AUTHENTICATED USER PORTFOLIO SNAPSHOT (Date: ${InrFormatter.todayIso()}, Currency: INR) ===")
        sb.appendLine("Total Invested Principal: ${InrFormatter.format(summary.totalInvestedPrincipal, true)}")
        sb.appendLine("Current Portfolio Value: ${InrFormatter.format(summary.totalCurrentValue, true)}")
        sb.appendLine("Unrealized P&L: ${InrFormatter.formatSigned(summary.unrealizedProfit, true)} (${InrFormatter.formatPercent(summary.unrealizedProfitPercent, true)})")
        sb.appendLine("Realized Profit/Loss: ${InrFormatter.formatSigned(summary.realizedProfit, true)}")
        sb.appendLine("Income Received (Dividends/Interest/Coupons/Rent): ${InrFormatter.format(summary.totalIncomeReceived, true)}")
        sb.appendLine("Fees & Taxes Paid: ${InrFormatter.format(summary.totalFeesAndTaxes, true)}")
        sb.appendLine("Net Overall Gain/Loss: ${InrFormatter.formatSigned(summary.netProfitLoss, true)}")
        sb.appendLine("Portfolio XIRR: ${summary.portfolioXirrPercent?.let { InrFormatter.formatPercent(it, true) } ?: "Not enough dated cashflows yet"}")
        sb.appendLine("Active Monthly SIP Total: ${InrFormatter.format(summary.activeMonthlySipTotal, true)}/month")
        sb.appendLine("Invested This Month: ${InrFormatter.format(summary.monthlyInvestmentCurrentMonth, true)}")
        sb.appendLine("Invested This Year: ${InrFormatter.format(summary.yearlyInvestmentCurrentYear, true)}")
        sb.appendLine("Linked Bank/Cash Account Balance: ${InrFormatter.format(summary.totalBankCashBalance, true)} (${accounts.size} accounts)")

        sb.appendLine("\n--- CATEGORY ALLOCATION ---")
        if (summary.categoryBreakdown.isEmpty()) {
            sb.appendLine("No investments added yet.")
        } else {
            summary.categoryBreakdown.forEach { cat ->
                sb.appendLine(
                    "- ${cat.label}: ${cat.count} holdings | Invested ${InrFormatter.format(cat.investedPrincipal)} | " +
                        "Current ${InrFormatter.format(cat.currentValue)} (${InrFormatter.formatPercent(cat.allocationPercent)}) | " +
                        "Unrealized ${InrFormatter.formatSigned(cat.unrealizedProfit)} (${InrFormatter.formatPercent(cat.unrealizedPercent, true)})"
                )
            }
        }

        sb.appendLine("\n--- INDIVIDUAL HOLDINGS (Top 25) ---")
        investments.take(25).forEach { inv ->
            sb.appendLine(
                "- ${inv.name} [${inv.categoryDisplayLabel}/${inv.subType}] Status=${inv.statusEnum.displayName} | " +
                    "Principal=${InrFormatter.format(inv.investedPrincipal)}, Current=${InrFormatter.format(inv.currentValue)}, " +
                    "Unrealized=${InrFormatter.formatSigned(inv.unrealizedProfit)} (${InrFormatter.formatPercent(inv.unrealizedProfitPercent, true)}), " +
                    "Realized=${InrFormatter.formatSigned(inv.realizedProfit)}, Income=${InrFormatter.format(inv.incomeReceived)}, " +
                    "MonthlySIP=${InrFormatter.format(inv.monthlySipAmount)}, ExpReturn=${inv.expectedReturnRate}%, " +
                    "PriceSource=${inv.priceSourceEnum.displayName} (${inv.priceUpdatedDate})"
            )
        }

        sb.appendLine("\n--- HYPOTHETICAL PROJECTIONS (Estimates Only, Not Guaranteed) ---")
        val proj = FinancialCalculators.calculateProjections(
            currentPortfolioValue = summary.totalCurrentValue,
            monthlyAddition = summary.activeMonthlySipTotal
        )
        proj.filter { it.years in listOf(1, 3, 5, 10) }.forEach { p ->
            sb.appendLine(
                "- ${p.years}Y: Conservative(8%)=${InrFormatter.format(p.conservativeValue)}, " +
                    "Moderate(12%)=${InrFormatter.format(p.moderateValue)}, " +
                    "Optimistic(15%)=${InrFormatter.format(p.optimisticValue)}"
            )
        }

        sb.appendLine("\n--- SAVED WEALTH GOALS ---")
        if (goals.isEmpty()) {
            sb.appendLine("No saved goals yet.")
        } else {
            goals.forEach { g ->
                sb.appendLine(
                    "- ${g.name}: Target=${InrFormatter.format(g.targetAmount)} by ${g.targetYear}, " +
                        "Allocated=${InrFormatter.format(g.currentAllocated)}, ExpectedReturn=${g.expectedReturn}%, Inflation=${g.inflationRate}%"
                )
            }
        }

        if (expenseSummary != null) {
            sb.appendLine("\n--- DAILY EXPENSES & BUDGETS (${expenseSummary.yearMonth}) ---")
            sb.appendLine("Today's Spending: ${InrFormatter.format(expenseSummary.todayTotal, true)}")
            sb.appendLine("This Month Total Spending: ${InrFormatter.format(expenseSummary.monthTotal, true)} across ${expenseSummary.transactionCount} transactions")
            sb.appendLine("Daily Average Spending: ${InrFormatter.format(expenseSummary.dailyAverage, true)}/day")
            val overallLimit = expenseSummary.overallBudgetLimit
            val overallUsedPct = expenseSummary.overallBudgetUsedPercent
            val remaining = expenseSummary.remainingBudget
            if (overallLimit != null && overallLimit > 0.0) {
                val isOver = remaining != null && remaining < 0.0
                sb.appendLine(
                    "Monthly Overall Budget: ${InrFormatter.format(overallLimit, true)} | " +
                        "Used=${InrFormatter.formatPercent(overallUsedPct ?: 0.0)} | " +
                        "Remaining=${InrFormatter.formatSigned(remaining ?: 0.0, true)} | " +
                        "Overspent=$isOver"
                )
            } else {
                sb.appendLine("Monthly Overall Budget: Not configured yet.")
            }
            if (expenseSummary.categoryBreakdown.isNotEmpty()) {
                sb.appendLine("Top Spending Categories:")
                expenseSummary.categoryBreakdown.take(6).forEach { cat ->
                    val catLimit = cat.budgetLimit
                    val catPct = cat.budgetUsedPercent
                    val budgetInfo = if (catLimit != null && catLimit > 0.0) {
                        " | Budget=${InrFormatter.format(catLimit)} (${InrFormatter.formatPercent(catPct ?: 0.0)})"
                    } else {
                        ""
                    }
                    sb.appendLine(
                        "- ${cat.category.displayName} (${cat.category.gujaratiLabel}): ${InrFormatter.format(cat.spentAmount, true)} " +
                            "(${cat.count} txns, ${InrFormatter.formatPercent(cat.sharePercent)} of month)$budgetInfo"
                    )
                }
            }
            if (expenseSummary.paymentBreakdown.isNotEmpty()) {
                sb.appendLine(
                    "Payment Modes: " + expenseSummary.paymentBreakdown.joinToString(", ") {
                        "${it.method.displayName}=${InrFormatter.format(it.amount)} (${InrFormatter.formatPercent(it.sharePercent)})"
                    }
                )
            }
        }

        if (savingsReport != null) {
            sb.appendLine("\n--- BANK-BALANCE-FIRST MONTHLY SAVINGS REPORT (${savingsReport.monthLabel}) ---")
            sb.appendLine("Accounting Rule: All daily expenses & SIP/investments are strictly deducted from Bank/Cash Account Balance — NEVER from Attendance Salary. Attendance Salary only enters Bank Balance when the user approves it (e.g. on the 1st of the month).")
            sb.appendLine("Live Bank & Cash Account Balance (Remaining on Hand): ${InrFormatter.format(savingsReport.totalLiquidAccountBalance, true)}")
            sb.appendLine("Bank Deposits & Credits in ${savingsReport.monthLabel}: ${InrFormatter.format(savingsReport.totalIncome, true)} (Approved Salary Credited=${InrFormatter.format(savingsReport.approvedSalaryCreditedToBank)}, Other Bank Deposits & Payouts=${InrFormatter.format(savingsReport.otherBankDepositsTotal)})")
            sb.appendLine("Daily Expenses Deducted from Bank: ${InrFormatter.format(savingsReport.totalExpenses, true)} (${savingsReport.expenseCount} entries)")
            sb.appendLine("SIP & New Investments Deducted from Bank: ${InrFormatter.format(savingsReport.monthlyInvestmentsOutflow, true)}")
            sb.appendLine("Monthly Net Bank Flow (Credits - Expenses - SIP): ${InrFormatter.formatSigned(savingsReport.cashInHandAfterInvestments, true)}")
            if (savingsReport.attendanceSalaryConfigured) {
                sb.appendLine("Attendance Payable Salary (Reference Only — Separate from Expenses/SIP): ${InrFormatter.format(savingsReport.attendancePayableSalary, true)} | Approved to Bank=${savingsReport.salaryApprovedForMonth}")
            }
        }
        return sb.toString()
    }

    fun streamAdvice(
        userQuestion: String,
        portfolioContext: String,
        recentHistory: List<Pair<String, String>>
    ): Flow<String> {
        val historySummary = if (recentHistory.isEmpty()) {
            ""
        } else {
            "\n\n=== RECENT CONVERSATION ===\n" +
                recentHistory.takeLast(4).joinToString("\n") { (role, text) -> "$role: $text" }
        }
        val fullPrompt = "$portfolioContext$historySummary\n\n=== USER QUESTION ===\n$userQuestion"
        return model.generateContentStream(fullPrompt).map { chunk -> chunk.text.orEmpty() }
    }
}
