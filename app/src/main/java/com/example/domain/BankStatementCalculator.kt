package com.example.domain

import com.example.data.model.BankAccount
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.DailyExpense
import com.example.data.model.InvestmentTransaction
import com.example.data.model.MonthlyIncome
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderStatus
import com.example.data.model.TransactionType

enum class StatementFilterMode(val label: String, val gujaratiLabel: String) {
    ALL("All", "બધા"),
    CREDITS("Credits", "જમા (+)"),
    DEBITS("Debits", "ઉધાર (−)")
}

enum class StatementSourceType(val label: String, val gujaratiLabel: String, val sortRank: Int) {
    SALARY("Salary", "પગાર", 0),
    INCOME("Income", "આવક", 1),
    BUSINESS_INCOME("Business In", "ધંધા આવક", 2),
    SOUND_ORDER("Sound Order", "સાઉન્ડ ઓર્ડર", 3),
    INVESTMENT_PAYOUT("Payout", "ડિવિડન્ડ/વેચાણ", 4),
    EXPENSE("Expense", "ખર્ચ", 5),
    BUSINESS_EXPENSE("Business Exp", "ધંધા ખર્ચ", 6),
    SIP("SIP", "SIP", 7),
    INVESTMENT_BUY("Invest Buy", "રોકાણ ખરીદી", 8),
    INVESTMENT_FEE("Fee / Tax", "ફી/ટેક્સ", 9)
}

data class BankStatementEntry(
    val id: String,
    val date: String, // YYYY-MM-DD
    val particulars: String,
    val categoryLabel: String,
    val accountName: String,
    val sourceType: StatementSourceType,
    val creditAmount: Double,
    val debitAmount: Double,
    val runningBalance: Double
) {
    val isCredit: Boolean get() = creditAmount > 0.0
}

data class MonthlyBankStatement(
    val yearMonth: String,
    val monthLabel: String,
    val openingBalance: Double,
    val totalCredits: Double,
    val totalDebits: Double,
    val netChange: Double,
    val closingBalance: Double,
    val creditCount: Int,
    val debitCount: Int,
    val entries: List<BankStatementEntry>
)

object BankStatementCalculator {

    private val payoutTxTypes = setOf(
        TransactionType.SELL,
        TransactionType.DIVIDEND,
        TransactionType.INTEREST,
        TransactionType.COUPON,
        TransactionType.RENTAL
    )

    private val debitTxTypes = setOf(
        TransactionType.SIP_INSTALLMENT,
        TransactionType.BUY,
        TransactionType.FEE_TAX
    )

    private data class RawFlow(
        val id: String,
        val date: String,
        val particulars: String,
        val categoryLabel: String,
        val accountId: String,
        val sourceType: StatementSourceType,
        val credit: Double,
        val debit: Double
    )

    fun buildMonthlyStatement(
        yearMonth: String,
        accounts: List<BankAccount>,
        allIncomes: List<MonthlyIncome>,
        allExpenses: List<DailyExpense>,
        allTransactions: List<InvestmentTransaction>,
        allBusinessEntries: List<BusinessEntry> = emptyList(),
        allSoundOrders: List<SoundOrder> = emptyList()
    ): MonthlyBankStatement {
        val accountsById = accounts.associateBy { it.id }
        val flows = mutableListOf<RawFlow>()

        // 1. Monthly Incomes & Approved Salaries credited to Bank/Cash
        allIncomes.forEach { inc ->
            if (inc.creditedToAccount && inc.amount > 0.0 && inc.incomeDate.length >= 10) {
                val isSalary = inc.isApprovedSalaryDoc()
                flows.add(
                    RawFlow(
                        id = "inc_${inc.id}",
                        date = inc.incomeDate.take(10),
                        particulars = inc.title.ifBlank { inc.sourceDisplayLabel },
                        categoryLabel = if (isSalary) "Salary Credit" else inc.sourceDisplayLabel,
                        accountId = inc.linkedAccountId,
                        sourceType = if (isSalary) StatementSourceType.SALARY else StatementSourceType.INCOME,
                        credit = inc.amount,
                        debit = 0.0
                    )
                )
            }
        }

        // 2. Daily Expenses deducted from Bank/Cash
        allExpenses.forEach { exp ->
            if (exp.deductedFromAccount && exp.amount > 0.0 && exp.expenseDate.length >= 10) {
                flows.add(
                    RawFlow(
                        id = "exp_${exp.id}",
                        date = exp.expenseDate.take(10),
                        particulars = exp.title.ifBlank { exp.categoryDisplayLabel },
                        categoryLabel = exp.categoryDisplayLabel,
                        accountId = exp.linkedAccountId,
                        sourceType = StatementSourceType.EXPENSE,
                        credit = 0.0,
                        debit = exp.amount
                    )
                )
            }
        }

        // 3. Investment Cash Flows (SIP, Buy, Fee/Tax, Payouts)
        allTransactions.forEach { tx ->
            if (tx.txDate.length < 10) return@forEach
            val type = tx.txTypeEnum
            when {
                type in debitTxTypes -> {
                    val debitAmt = if (type == TransactionType.FEE_TAX) {
                        tx.amount.coerceAtLeast(0.0)
                    } else {
                        (tx.amount + tx.fees).coerceAtLeast(0.0)
                    }
                    if (debitAmt > 0.0 && tx.accountId.isNotBlank()) {
                        val src = when (type) {
                            TransactionType.SIP_INSTALLMENT -> StatementSourceType.SIP
                            TransactionType.FEE_TAX -> StatementSourceType.INVESTMENT_FEE
                            else -> StatementSourceType.INVESTMENT_BUY
                        }
                        flows.add(
                            RawFlow(
                                id = "tx_${tx.id}",
                                date = tx.txDate.take(10),
                                particulars = "${tx.investmentName} (${type.displayName})",
                                categoryLabel = tx.categoryEnum.displayName,
                                accountId = tx.accountId,
                                sourceType = src,
                                credit = 0.0,
                                debit = debitAmt
                            )
                        )
                    }
                }
                type in payoutTxTypes -> {
                    val creditAmt = (tx.amount - tx.fees).coerceAtLeast(0.0)
                    if (creditAmt > 0.0 && tx.accountId.isNotBlank()) {
                        flows.add(
                            RawFlow(
                                id = "tx_${tx.id}",
                                date = tx.txDate.take(10),
                                particulars = "${tx.investmentName} (${type.displayName})",
                                categoryLabel = tx.categoryEnum.displayName,
                                accountId = tx.accountId,
                                sourceType = StatementSourceType.INVESTMENT_PAYOUT,
                                credit = creditAmt,
                                debit = 0.0
                            )
                        )
                    }
                }
            }
        }

        // 4. Bank-Synced General Business Entries
        allBusinessEntries.forEach { entry ->
            if (entry.syncedToBank && entry.linkedAccountId.isNotBlank() && entry.amount > 0.0 && entry.entryDate.length >= 10) {
                val isIncome = entry.entryTypeEnum == BusinessEntryType.INCOME
                flows.add(
                    RawFlow(
                        id = "biz_${entry.id}",
                        date = entry.entryDate.take(10),
                        particulars = "${entry.businessName}: ${entry.title}".trim(' ', ':'),
                        categoryLabel = entry.category.ifBlank { if (isIncome) "Business Income" else "Business Expense" },
                        accountId = entry.linkedAccountId,
                        sourceType = if (isIncome) StatementSourceType.BUSINESS_INCOME else StatementSourceType.BUSINESS_EXPENSE,
                        credit = if (isIncome) entry.amount else 0.0,
                        debit = if (isIncome) 0.0 else entry.amount
                    )
                )
            }
        }

        // 5. Bank-Synced Sound Business Orders (net saving credited/debited to Bank)
        allSoundOrders.forEach { order ->
            if (order.syncedToBank &&
                order.linkedAccountId.isNotBlank() &&
                order.statusEnum != SoundOrderStatus.CANCELLED &&
                order.eventDate.length >= 10
            ) {
                val net = order.syncedNetAmount
                if (net > 0.01) {
                    flows.add(
                        RawFlow(
                            id = "ord_${order.id}",
                            date = order.eventDate.take(10),
                            particulars = "Sound Order: ${order.orderTitle}",
                            categoryLabel = order.businessName.ifBlank { "Sound Order" },
                            accountId = order.linkedAccountId,
                            sourceType = StatementSourceType.SOUND_ORDER,
                            credit = net,
                            debit = 0.0
                        )
                    )
                } else if (net < -0.01) {
                    flows.add(
                        RawFlow(
                            id = "ord_${order.id}",
                            date = order.eventDate.take(10),
                            particulars = "Sound Order Loss: ${order.orderTitle}",
                            categoryLabel = order.businessName.ifBlank { "Sound Order" },
                            accountId = order.linkedAccountId,
                            sourceType = StatementSourceType.SOUND_ORDER,
                            credit = 0.0,
                            debit = -net
                        )
                    )
                }
            }
        }

        val liveTotalBalance = accounts.sumOf { it.balance }
        val monthFlows = flows
            .filter { it.date.startsWith(yearMonth) }
            .sortedWith(
                compareBy<RawFlow> { it.date }
                    .thenBy { it.sourceType.sortRank }
                    .thenBy { it.id }
            )

        // Subtract flows AFTER this month from live balance so closing balance reconciles accurately
        val postMonthNet = flows
            .filter { it.date.take(7) > yearMonth }
            .sumOf { it.credit - it.debit }

        val totalCredits = monthFlows.sumOf { it.credit }
        val totalDebits = monthFlows.sumOf { it.debit }
        val netChange = totalCredits - totalDebits

        val closingBalance = liveTotalBalance - postMonthNet
        val openingBalance = closingBalance - netChange

        var running = openingBalance
        val entries = monthFlows.map { raw ->
            running += (raw.credit - raw.debit)
            val acctLabel = accountsById[raw.accountId]?.name?.ifBlank { "Bank/Cash" } ?: "Bank/Cash"
            BankStatementEntry(
                id = raw.id,
                date = raw.date,
                particulars = raw.particulars,
                categoryLabel = raw.categoryLabel,
                accountName = acctLabel,
                sourceType = raw.sourceType,
                creditAmount = raw.credit,
                debitAmount = raw.debit,
                runningBalance = running
            )
        }

        return MonthlyBankStatement(
            yearMonth = yearMonth,
            monthLabel = AttendanceCalculator.formatMonthLabel(yearMonth),
            openingBalance = openingBalance,
            totalCredits = totalCredits,
            totalDebits = totalDebits,
            netChange = netChange,
            closingBalance = closingBalance,
            creditCount = entries.count { it.creditAmount > 0.0 },
            debitCount = entries.count { it.debitAmount > 0.0 },
            entries = entries
        )
    }

    fun buildReportTable(statement: MonthlyBankStatement): ReportTableData {
        val headers = listOf(
            "Date",
            "Particulars",
            "Category",
            "Account",
            "Credit (INR)",
            "Debit (INR)",
            "Running Balance (INR)"
        )
        val rows = buildList {
            add(
                listOf(
                    "${statement.yearMonth}-01",
                    "OPENING BALANCE (શરૂઆતનું બેલેન્સ)",
                    "Carry Forward",
                    "All Accounts",
                    "",
                    "",
                    InrFormatter.format(statement.openingBalance, true)
                )
            )
            statement.entries.forEach { entry ->
                add(
                    listOf(
                        SoundOrderBillPdfGenerator.formatDisplayDate(entry.date),
                        entry.particulars,
                        entry.categoryLabel,
                        entry.accountName,
                        if (entry.creditAmount > 0.0) InrFormatter.format(entry.creditAmount, true) else "",
                        if (entry.debitAmount > 0.0) InrFormatter.format(entry.debitAmount, true) else "",
                        InrFormatter.format(entry.runningBalance, true)
                    )
                )
            }
            add(
                listOf(
                    statement.yearMonth,
                    "CLOSING BALANCE (અંતનું બેલેન્સ)",
                    "Summary",
                    "All Accounts",
                    InrFormatter.format(statement.totalCredits, true),
                    InrFormatter.format(statement.totalDebits, true),
                    InrFormatter.format(statement.closingBalance, true)
                )
            )
        }
        return ReportTableData(
            title = "Monthly Bank Statement - ${statement.monthLabel}",
            subtitle = "Opening: ${InrFormatter.format(statement.openingBalance, true)}  •  Credit: +${InrFormatter.format(statement.totalCredits, true)}  •  Debit: -${InrFormatter.format(statement.totalDebits, true)}  •  Closing: ${InrFormatter.format(statement.closingBalance, true)}",
            generatedDate = SoundOrderBillPdfGenerator.formatDisplayDate(InrFormatter.todayIso()),
            summaryMetrics = listOf(
                "Opening Balance" to InrFormatter.format(statement.openingBalance, true),
                "Total Credit (+)" to "+${InrFormatter.format(statement.totalCredits, true)}",
                "Total Debit (−)" to "-${InrFormatter.format(statement.totalDebits, true)}",
                "Closing Balance" to InrFormatter.format(statement.closingBalance, true)
            ),
            headers = headers,
            rows = rows
        )
    }
}
