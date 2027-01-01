package com.example.domain

import com.example.data.model.BankAccount
import com.example.data.model.BusinessCategoryTotal
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.BusinessMonthlyPnl
import com.example.data.model.BusinessPeriodMode
import com.example.data.model.BusinessPnlSummary
import com.example.data.model.BusinessProfile

object BusinessPnlCalculator {

    fun currentFinancialYearStartYear(todayIso: String = InrFormatter.todayIso()): Int {
        val parts = todayIso.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 4
        return if (month >= 4) year else year - 1
    }

    fun formatFinancialYearLabel(fyStartYear: Int): String {
        val endShort = ((fyStartYear + 1) % 100).toString().padStart(2, '0')
        return "FY $fyStartYear-$endShort (Apr–Mar)"
    }

    fun formatPeriodLabel(
        periodMode: BusinessPeriodMode,
        selectedYearMonth: String,
        selectedYear: Int,
        selectedFyStartYear: Int
    ): String = when (periodMode) {
        BusinessPeriodMode.MONTH -> AttendanceCalculator.formatMonthLabel(selectedYearMonth)
        BusinessPeriodMode.CALENDAR_YEAR -> "Year $selectedYear"
        BusinessPeriodMode.FINANCIAL_YEAR -> formatFinancialYearLabel(selectedFyStartYear)
        BusinessPeriodMode.ALL_TIME -> "All Time"
    }

    fun isDateInPeriod(
        entryDate: String,
        periodMode: BusinessPeriodMode,
        selectedYearMonth: String,
        selectedYear: Int,
        selectedFyStartYear: Int
    ): Boolean {
        if (entryDate.length < 10) return false
        return when (periodMode) {
            BusinessPeriodMode.MONTH -> entryDate.startsWith(selectedYearMonth)
            BusinessPeriodMode.CALENDAR_YEAR -> entryDate.startsWith("$selectedYear-")
            BusinessPeriodMode.FINANCIAL_YEAR -> {
                val fyStart = "$selectedFyStartYear-04-01"
                val fyEnd = "${selectedFyStartYear + 1}-03-31"
                entryDate in fyStart..fyEnd
            }
            BusinessPeriodMode.ALL_TIME -> true
        }
    }

    fun filterEntries(
        allEntries: List<BusinessEntry>,
        selectedBusinessId: String?,
        periodMode: BusinessPeriodMode,
        selectedYearMonth: String,
        selectedYear: Int,
        selectedFyStartYear: Int
    ): List<BusinessEntry> = allEntries
        .filter { entry ->
            (selectedBusinessId == null || entry.businessId == selectedBusinessId) &&
                isDateInPeriod(
                    entryDate = entry.entryDate,
                    periodMode = periodMode,
                    selectedYearMonth = selectedYearMonth,
                    selectedYear = selectedYear,
                    selectedFyStartYear = selectedFyStartYear
                )
        }
        .sortedWith(
            compareByDescending<BusinessEntry> { it.entryDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )

    fun computePnlSummary(
        filteredEntries: List<BusinessEntry>,
        selectedBusiness: BusinessProfile?,
        periodMode: BusinessPeriodMode,
        selectedYearMonth: String,
        selectedYear: Int,
        selectedFyStartYear: Int
    ): BusinessPnlSummary {
        val incomeEntries = filteredEntries.filter { it.entryTypeEnum == BusinessEntryType.INCOME }
        val expenseEntries = filteredEntries.filter { it.entryTypeEnum == BusinessEntryType.EXPENSE }

        val totalIncome = incomeEntries.sumOf { it.amount }
        val totalExpense = expenseEntries.sumOf { it.amount }
        val netProfitLoss = totalIncome - totalExpense
        val profitMargin = if (totalIncome > 0.0) (netProfitLoss / totalIncome) * 100.0 else 0.0

        val bankCreditedIncome = incomeEntries.filter { it.syncedToBank }.sumOf { it.amount }
        val bankDebitedExpense = expenseEntries.filter { it.syncedToBank }.sumOf { it.amount }

        val monthlyBreakdown = filteredEntries
            .filter { it.entryDate.length >= 7 }
            .groupBy { it.entryDate.take(7) }
            .toSortedMap(compareByDescending { it })
            .map { (ym, items) ->
                val inc = items.filter { it.entryTypeEnum == BusinessEntryType.INCOME }.sumOf { it.amount }
                val exp = items.filter { it.entryTypeEnum == BusinessEntryType.EXPENSE }.sumOf { it.amount }
                BusinessMonthlyPnl(
                    yearMonth = ym,
                    monthLabel = AttendanceCalculator.formatMonthLabel(ym),
                    totalIncome = inc,
                    totalExpense = exp,
                    netProfitLoss = inc - exp,
                    entryCount = items.size
                )
            }

        val expenseCategories = expenseEntries
            .groupBy { it.category.ifBlank { "General Expense" } }
            .map { (cat, items) ->
                val amt = items.sumOf { it.amount }
                val share = if (totalExpense > 0.0) (amt / totalExpense) * 100.0 else 0.0
                BusinessCategoryTotal(cat, amt, items.size, share)
            }
            .sortedByDescending { it.totalAmount }

        val incomeCategories = incomeEntries
            .groupBy { it.category.ifBlank { "General Income" } }
            .map { (cat, items) ->
                val amt = items.sumOf { it.amount }
                val share = if (totalIncome > 0.0) (amt / totalIncome) * 100.0 else 0.0
                BusinessCategoryTotal(cat, amt, items.size, share)
            }
            .sortedByDescending { it.totalAmount }

        return BusinessPnlSummary(
            businessLabel = selectedBusiness?.name ?: "All Businesses & Jobs",
            periodLabel = formatPeriodLabel(periodMode, selectedYearMonth, selectedYear, selectedFyStartYear),
            totalIncome = totalIncome,
            totalExpense = totalExpense,
            netProfitLoss = netProfitLoss,
            profitMarginPercent = profitMargin,
            incomeCount = incomeEntries.size,
            expenseCount = expenseEntries.size,
            bankCreditedIncome = bankCreditedIncome,
            bankDebitedExpense = bankDebitedExpense,
            monthlyBreakdown = monthlyBreakdown,
            expenseCategoryBreakdown = expenseCategories,
            incomeCategoryBreakdown = incomeCategories
        )
    }

    fun buildBusinessReportTable(
        summary: BusinessPnlSummary,
        filteredEntries: List<BusinessEntry>,
        accounts: List<BankAccount>
    ): ReportTableData {
        val accountsById = accounts.associateBy { it.id }
        val pnlLabel = if (summary.netProfitLoss >= 0.0) "Net Profit" else "Net Loss"
        val rows = filteredEntries.map { entry ->
            val acctLabel = if (entry.syncedToBank && entry.linkedAccountId.isNotBlank()) {
                accountsById[entry.linkedAccountId]?.name ?: "Linked Bank"
            } else {
                "Record Only"
            }
            val signedAmount = if (entry.entryTypeEnum == BusinessEntryType.INCOME) {
                "+${InrFormatter.format(entry.amount, true)}"
            } else {
                "-${InrFormatter.format(entry.amount, true)}"
            }
            listOf(
                entry.entryDate,
                entry.businessName,
                entry.entryTypeEnum.displayName,
                entry.title,
                entry.category,
                acctLabel,
                signedAmount
            )
        }

        return ReportTableData(
            title = "Business Profit & Loss Report — ${summary.businessLabel}",
            subtitle = "Period: ${summary.periodLabel} • MY MONEY MANAGER (INR)",
            generatedDate = InrFormatter.todayIso(),
            summaryMetrics = listOf(
                "Business / Job" to summary.businessLabel,
                "Period" to summary.periodLabel,
                "Total Business Income" to "+${InrFormatter.format(summary.totalIncome, true)} (${summary.incomeCount} entries)",
                "Total Business Expense" to "-${InrFormatter.format(summary.totalExpense, true)} (${summary.expenseCount} entries)",
                pnlLabel to InrFormatter.formatSigned(summary.netProfitLoss, true),
                "Profit Margin" to InrFormatter.formatPercent(summary.profitMarginPercent, true),
                "Credited to Bank" to InrFormatter.format(summary.bankCreditedIncome, true),
                "Deducted from Bank" to InrFormatter.format(summary.bankDebitedExpense, true)
            ),
            headers = listOf("Date", "Business", "Type", "Title / Event", "Category", "Bank Account", "Amount (₹)"),
            rows = rows
        )
    }
}
