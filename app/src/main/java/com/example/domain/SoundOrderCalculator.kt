package com.example.domain

import com.example.data.model.BusinessCategoryTotal
import com.example.data.model.BusinessPeriodMode
import com.example.data.model.BusinessProfile
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderMonthlySummary
import com.example.data.model.SoundOrderStatus
import com.example.data.model.SoundOrderWithExpenses
import com.example.data.model.SoundOrdersSummary

object SoundOrderCalculator {

    fun filterOrders(
        allOrders: List<SoundOrder>,
        selectedBusinessId: String?,
        periodMode: BusinessPeriodMode,
        selectedYearMonth: String,
        selectedYear: Int,
        selectedFyStartYear: Int
    ): List<SoundOrder> = allOrders
        .filter { order ->
            (selectedBusinessId == null || order.businessId == selectedBusinessId) &&
                BusinessPnlCalculator.isDateInPeriod(
                    entryDate = order.eventDate,
                    periodMode = periodMode,
                    selectedYearMonth = selectedYearMonth,
                    selectedYear = selectedYear,
                    selectedFyStartYear = selectedFyStartYear
                )
        }
        .sortedWith(
            compareByDescending<SoundOrder> { it.eventDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )

    fun computeSummary(
        filteredOrders: List<SoundOrder>,
        allOrderExpenses: List<SoundOrderExpense>,
        selectedBusiness: BusinessProfile?,
        periodMode: BusinessPeriodMode,
        selectedYearMonth: String,
        selectedYear: Int,
        selectedFyStartYear: Int
    ): SoundOrdersSummary {
        val expensesByOrderId = allOrderExpenses.groupBy { it.orderId }
        val ordersWithExpenses = filteredOrders.map { order ->
            val linked = expensesByOrderId[order.id].orEmpty()
                .sortedBy { it.createdAt?.seconds ?: 0L }
            SoundOrderWithExpenses(order = order, expenses = linked)
        }

        val activeOrders = ordersWithExpenses.filter { it.order.statusEnum != SoundOrderStatus.CANCELLED }
        val completedOrders = ordersWithExpenses.filter { it.order.statusEnum == SoundOrderStatus.COMPLETED }
        val upcomingOrders = ordersWithExpenses.filter { it.order.statusEnum == SoundOrderStatus.BOOKED }
        val cancelledOrders = ordersWithExpenses.filter { it.order.statusEnum == SoundOrderStatus.CANCELLED }

        val totalIncome = activeOrders.sumOf { it.order.totalAmount }
        val totalExpense = activeOrders.sumOf { it.effectiveTotalExpense }
        val totalNetSaving = totalIncome - totalExpense
        val totalReceived = activeOrders.sumOf { it.order.receivedAmount }
        val totalPending = activeOrders.sumOf { it.pendingAmount }
        val profitMargin = if (totalIncome > 0.0) (totalNetSaving / totalIncome) * 100.0 else 0.0

        val monthlyBreakdown = activeOrders
            .filter { it.order.eventDate.length >= 7 }
            .groupBy { it.order.eventDate.take(7) }
            .toSortedMap(compareByDescending { it })
            .map { (ym, monthOrders) ->
                val moIncome = monthOrders.sumOf { it.order.totalAmount }
                val moExpense = monthOrders.sumOf { it.effectiveTotalExpense }
                SoundOrderMonthlySummary(
                    yearMonth = ym,
                    monthLabel = AttendanceCalculator.formatMonthLabel(ym),
                    totalOrders = monthOrders.size,
                    completedOrders = monthOrders.count { it.order.statusEnum == SoundOrderStatus.COMPLETED },
                    upcomingOrders = monthOrders.count { it.order.statusEnum == SoundOrderStatus.BOOKED },
                    totalIncome = moIncome,
                    totalExpense = moExpense,
                    totalNetSaving = moIncome - moExpense
                )
            }

        val activeOrderIds = activeOrders.map { it.order.id }.toSet()
        val activeExpenses = allOrderExpenses.filter { it.orderId in activeOrderIds }
        val expenseCategoryBreakdown = activeExpenses
            .groupBy { it.category.ifBlank { "Other Expense" } }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amount }
                val share = if (totalExpense > 0.0) (sum / totalExpense) * 100.0 else 0.0
                BusinessCategoryTotal(
                    category = cat,
                    totalAmount = sum,
                    entryCount = list.size,
                    sharePercent = share
                )
            }
            .sortedByDescending { it.totalAmount }

        return SoundOrdersSummary(
            businessLabel = selectedBusiness?.name ?: "Sound Business • ઓર્ડર બુક",
            periodLabel = BusinessPnlCalculator.formatPeriodLabel(
                periodMode = periodMode,
                selectedYearMonth = selectedYearMonth,
                selectedYear = selectedYear,
                selectedFyStartYear = selectedFyStartYear
            ),
            totalOrderCount = activeOrders.size,
            completedOrderCount = completedOrders.size,
            upcomingOrderCount = upcomingOrders.size,
            cancelledOrderCount = cancelledOrders.size,
            totalOrderIncome = totalIncome,
            totalOrderExpense = totalExpense,
            totalNetSaving = totalNetSaving,
            totalReceivedAmount = totalReceived,
            totalPendingAmount = totalPending,
            profitMarginPercent = profitMargin,
            ordersWithExpenses = ordersWithExpenses,
            monthlyBreakdown = monthlyBreakdown,
            expenseCategoryBreakdown = expenseCategoryBreakdown
        )
    }

    fun buildOrderReportTable(summary: SoundOrdersSummary): ReportTableData {
        val sortedAsc = summary.ordersWithExpenses.sortedBy { it.order.eventDate }
        val orderRows = sortedAsc.map { item ->
            val o = item.order
            val clientVenue = listOf(o.clientName.trim(), o.venue.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" • ")
                .ifBlank { "—" }

            val expenseDetailText = if (item.expenses.isNotEmpty()) {
                val breakdown = item.expenses.joinToString(", ") { e ->
                    "${e.title} ${InrFormatter.format(e.amount)}"
                }
                "${InrFormatter.format(item.effectiveTotalExpense)} ($breakdown)"
            } else if (item.effectiveTotalExpense > 0.0) {
                InrFormatter.format(item.effectiveTotalExpense)
            } else {
                "₹0"
            }

            val statusText = when (o.statusEnum) {
                SoundOrderStatus.COMPLETED -> "Completed"
                SoundOrderStatus.BOOKED -> if (o.pendingAmount > 0.0) {
                    "Booked (Due ${InrFormatter.format(o.pendingAmount)})"
                } else "Booked"
                SoundOrderStatus.CANCELLED -> "Cancelled"
            }

            val savingText = if (o.statusEnum == SoundOrderStatus.CANCELLED) {
                "—"
            } else {
                InrFormatter.formatSigned(item.netSaving, showDecimals = false)
            }

            listOf(
                o.eventDate,
                o.orderTitle,
                clientVenue,
                statusText,
                InrFormatter.format(o.totalAmount, showDecimals = false),
                expenseDetailText,
                savingText
            )
        }

        val rowsWithGrandTotal = if (orderRows.isNotEmpty()) {
            orderRows + listOf(
                listOf(
                    "TOTAL",
                    "${summary.completedOrderCount} Completed / ${summary.totalOrderCount} Orders",
                    if (summary.totalPendingAmount > 0.0) "Due: ${InrFormatter.format(summary.totalPendingAmount)}" else "All Settled",
                    "${InrFormatter.formatPercent(summary.profitMarginPercent)} Margin",
                    InrFormatter.format(summary.totalOrderIncome, showDecimals = false),
                    InrFormatter.format(summary.totalOrderExpense, showDecimals = false),
                    InrFormatter.formatSigned(summary.totalNetSaving, showDecimals = false)
                )
            )
        } else {
            emptyList()
        }

        return ReportTableData(
            title = "Sound Business Orders Report — ${summary.businessLabel}",
            subtitle = "Period: ${summary.periodLabel} • Order-Wise Income, Expenses & Net Saving",
            generatedDate = InrFormatter.todayIso(),
            summaryMetrics = listOf(
                "Business" to summary.businessLabel,
                "Report Period" to summary.periodLabel,
                "Completed Orders" to "${summary.completedOrderCount} Done / ${summary.upcomingOrderCount} Booked",
                "Total Order Income" to "+${InrFormatter.format(summary.totalOrderIncome, true)}",
                "Total Order Expense" to "-${InrFormatter.format(summary.totalOrderExpense, true)}",
                "Total Net Saving" to InrFormatter.formatSigned(summary.totalNetSaving, true),
                "Profit Margin" to InrFormatter.formatPercent(summary.profitMarginPercent, true),
                "Pending Collection" to InrFormatter.format(summary.totalPendingAmount, true)
            ),
            headers = listOf(
                "Date",
                "Order / Event",
                "Client / Venue",
                "Status",
                "Income (₹)",
                "Order Expenses",
                "Net Saving (₹)"
            ),
            rows = rowsWithGrandTotal
        )
    }
}
