package com.example.domain

import com.example.data.model.BusinessPeriodMode
import com.example.data.model.BusinessProfile
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundOrderCalculatorTest {

    private val soundBusiness = BusinessProfile(
        id = "biz_sound",
        name = "Sound Business"
    )

    @Test
    fun navchandiOrder_calculatesExactNetSavingAndProfitMargin() {
        val navchandi = SoundOrder(
            id = "ord_nav",
            businessId = "biz_sound",
            businessName = "Sound Business",
            orderTitle = "નવચંડી",
            eventDate = "2026-10-23",
            status = SoundOrderStatus.COMPLETED.name,
            totalAmount = 1500.0,
            receivedAmount = 1500.0,
            totalExpense = 300.0
        )
        val tempoExpense = SoundOrderExpense(
            id = "exp_tempo",
            orderId = "ord_nav",
            businessId = "biz_sound",
            title = "ટેમ્પો ભાડું",
            category = "Transport / Tempo",
            amount = 300.0,
            expenseDate = "2026-10-23"
        )

        val filtered = SoundOrderCalculator.filterOrders(
            allOrders = listOf(navchandi),
            selectedBusinessId = "biz_sound",
            periodMode = BusinessPeriodMode.MONTH,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )
        val summary = SoundOrderCalculator.computeSummary(
            filteredOrders = filtered,
            allOrderExpenses = listOf(tempoExpense),
            selectedBusiness = soundBusiness,
            periodMode = BusinessPeriodMode.MONTH,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )

        assertEquals(1, summary.completedOrderCount)
        assertEquals(0, summary.upcomingOrderCount)
        assertEquals(1500.0, summary.totalOrderIncome, 0.01)
        assertEquals(300.0, summary.totalOrderExpense, 0.01)
        assertEquals(1200.0, summary.totalNetSaving, 0.01)
        assertEquals(80.0, summary.profitMarginPercent, 0.01)
        assertEquals(0.0, summary.totalPendingAmount, 0.01)
    }

    @Test
    fun yearlyMonitoring_excludesCancelledOrdersTracksPendingAndBuildsPdfTable() {
        val octOrder = SoundOrder(
            id = "ord_1",
            businessId = "biz_sound",
            businessName = "Sound Business",
            orderTitle = "નવચંડી",
            clientName = "Rameshbhai",
            venue = "Mandir",
            eventDate = "2026-10-23",
            status = SoundOrderStatus.COMPLETED.name,
            totalAmount = 1500.0,
            receivedAmount = 1500.0,
            totalExpense = 300.0
        )
        val novBookedOrder = SoundOrder(
            id = "ord_2",
            businessId = "biz_sound",
            businessName = "Sound Business",
            orderTitle = "લગ્ન / વરઘોડો",
            eventDate = "2026-11-12",
            status = SoundOrderStatus.BOOKED.name,
            totalAmount = 12000.0,
            receivedAmount = 4000.0,
            totalExpense = 2500.0
        )
        val cancelledOrder = SoundOrder(
            id = "ord_3",
            businessId = "biz_sound",
            businessName = "Sound Business",
            orderTitle = "Cancelled Event",
            eventDate = "2026-11-15",
            status = SoundOrderStatus.CANCELLED.name,
            totalAmount = 5000.0,
            receivedAmount = 0.0,
            totalExpense = 0.0
        )

        val expenses = listOf(
            SoundOrderExpense(
                id = "e1",
                orderId = "ord_1",
                businessId = "biz_sound",
                title = "ટેમ્પો ભાડું",
                category = "Transport / Tempo",
                amount = 300.0,
                expenseDate = "2026-10-23"
            ),
            SoundOrderExpense(
                id = "e2",
                orderId = "ord_2",
                businessId = "biz_sound",
                title = "ટેમ્પો ભાડું",
                category = "Transport / Tempo",
                amount = 1500.0,
                expenseDate = "2026-11-12"
            ),
            SoundOrderExpense(
                id = "e3",
                orderId = "ord_2",
                businessId = "biz_sound",
                title = "હેલ્પર",
                category = "Staff / Helper",
                amount = 1000.0,
                expenseDate = "2026-11-12"
            )
        )

        val filteredYear = SoundOrderCalculator.filterOrders(
            allOrders = listOf(octOrder, novBookedOrder, cancelledOrder),
            selectedBusinessId = "biz_sound",
            periodMode = BusinessPeriodMode.CALENDAR_YEAR,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )
        val summary = SoundOrderCalculator.computeSummary(
            filteredOrders = filteredYear,
            allOrderExpenses = expenses,
            selectedBusiness = soundBusiness,
            periodMode = BusinessPeriodMode.CALENDAR_YEAR,
            selectedYearMonth = "2026-10",
            selectedYear = 2026,
            selectedFyStartYear = 2026
        )

        assertEquals(2, summary.totalOrderCount)
        assertEquals(1, summary.completedOrderCount)
        assertEquals(1, summary.upcomingOrderCount)
        assertEquals(1, summary.cancelledOrderCount)
        assertEquals(13500.0, summary.totalOrderIncome, 0.01)
        assertEquals(2800.0, summary.totalOrderExpense, 0.01)
        assertEquals(10700.0, summary.totalNetSaving, 0.01)
        assertEquals(8000.0, summary.totalPendingAmount, 0.01)
        assertEquals(2, summary.monthlyBreakdown.size)
        assertEquals("Transport / Tempo", summary.expenseCategoryBreakdown.first().category)
        assertEquals(1800.0, summary.expenseCategoryBreakdown.first().totalAmount, 0.01)

        val report = SoundOrderCalculator.buildOrderReportTable(summary)
        assertEquals(4, report.rows.size) // 3 orders + 1 GRAND TOTAL row
        assertEquals("TOTAL", report.rows.last().first())
        assertTrue(report.rows.first()[5].contains("ટેમ્પો ભાડું"))
    }
}
