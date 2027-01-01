package com.example.domain

import com.example.data.model.CompoundingFrequency
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentReminder
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.ReminderType
import com.example.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurringAlertSchedulerTest {

    @Test
    fun sipThreeDayAdvanceAlert_firesAcrossMonthEndBoundary() {
        val sip = Investment(
            id = "inv_sip_1",
            userId = "u1",
            name = "Nifty 50 Direct SIP",
            category = InvestmentCategory.MUTUAL_FUND.name,
            status = InvestmentStatus.ACTIVE.name,
            monthlySipAmount = 5000.0,
            sipDayOfMonth = 1L,
            linkedAccountId = "acc_hdfc"
        )
        // November SIP already paid -> on Nov 28, Dec 1 is exactly 3 days away!
        val novPaid = InvestmentTransaction(
            id = "tx_nov",
            investmentId = "inv_sip_1",
            txType = TransactionType.SIP_INSTALLMENT.name,
            amount = 5000.0,
            txDate = "2026-11-01"
        )

        val alertsOnNov28 = RecurringAlertScheduler.computeUpcomingAlerts(
            todayIso = "2026-11-28",
            investments = listOf(sip),
            transactions = listOf(novPaid),
            reminders = emptyList(),
            leadDays = 3
        )
        assertEquals(1, alertsOnNov28.size)
        val decAlert = alertsOnNov28.first()
        assertEquals("2026-12-01", decAlert.dueDate)
        assertEquals(3L, decAlert.daysUntilDue)
        assertEquals(AlertUrgency.WITHIN_LEAD_WINDOW, decAlert.urgency)
        assertTrue(decAlert.shouldNotifyNow)

        // On Nov 27 (4 days away), it shows as UPCOMING but does NOT trigger 3-day notification yet
        val alertsOnNov27 = RecurringAlertScheduler.computeUpcomingAlerts(
            todayIso = "2026-11-27",
            investments = listOf(sip),
            transactions = listOf(novPaid),
            reminders = emptyList(),
            leadDays = 3
        )
        assertEquals(1, alertsOnNov27.size)
        assertEquals(4L, alertsOnNov27.first().daysUntilDue)
        assertFalse(alertsOnNov27.first().shouldNotifyNow)
    }

    @Test
    fun fdRecurringQuarterlyInterestPayout_triggersThreeDaysBeforeAndSkipsLoggedPayout() {
        val fd = Investment(
            id = "inv_fd_1",
            userId = "u1",
            name = "HDFC 7.5% FD",
            category = InvestmentCategory.FD_RD.name,
            status = InvestmentStatus.ACTIVE.name,
            investedPrincipal = 200000.0,
            currentValue = 200000.0,
            expectedReturnRate = 7.5,
            compounding = CompoundingFrequency.QUARTERLY.name,
            startDate = "2026-06-01",
            maturityDate = "2027-06-01",
            linkedAccountId = "acc_hdfc"
        )

        // Quarterly payouts from 2026-06-01 -> 2026-09-01, 2026-12-01, 2027-03-01, 2027-06-01
        // On 2026-11-28, the 2026-12-01 payout is exactly 3 days away (Est: 200000 * 7.5% / 4 = 3750)
        val alerts = RecurringAlertScheduler.computeUpcomingAlerts(
            todayIso = "2026-11-28",
            investments = listOf(fd),
            transactions = emptyList(),
            reminders = emptyList(),
            leadDays = 3
        )
        val payoutAlert = alerts.first { it.reminderType == ReminderType.FD_INTEREST_PAYOUT }
        assertEquals("2026-12-01", payoutAlert.dueDate)
        assertEquals(3L, payoutAlert.daysUntilDue)
        assertEquals(3750.0, payoutAlert.amount, 0.01)
        assertTrue(payoutAlert.shouldNotifyNow)
        assertTrue(payoutAlert.isInterestInflow)

        // Once INTEREST is logged for 2026-12-01, next payout advances to 2027-03-01 (outside 30d horizon)
        val loggedInterest = InvestmentTransaction(
            id = "tx_int_dec",
            investmentId = "inv_fd_1",
            txType = TransactionType.INTEREST.name,
            amount = 3750.0,
            txDate = "2026-12-01"
        )
        val alertsAfterLog = RecurringAlertScheduler.computeUpcomingAlerts(
            todayIso = "2026-11-28",
            investments = listOf(fd),
            transactions = listOf(loggedInterest),
            reminders = emptyList(),
            leadDays = 3
        )
        assertTrue(alertsAfterLog.none { it.reminderType == ReminderType.FD_INTEREST_PAYOUT })
    }

    @Test
    fun emiDueReminder_triggersThreeDaysBefore_deduplicates_snoozes_andAdvancesCalendarAccurately() {
        val emi = InvestmentReminder(
            id = "rem_emi_home",
            userId = "u1",
            title = "Home Loan EMI",
            reminderType = ReminderType.EMI_DUE.name,
            dueDate = "2026-12-01",
            amount = 24500.0,
            recurringMonthly = true,
            completed = false
        )

        val alerts = RecurringAlertScheduler.computeUpcomingAlerts(
            todayIso = "2026-11-28",
            investments = emptyList(),
            transactions = emptyList(),
            reminders = listOf(emi),
            leadDays = 3
        )
        assertEquals(1, alerts.size)
        val emiAlert = alerts.first()
        assertEquals(ReminderType.EMI_DUE, emiAlert.reminderType)
        assertEquals(3L, emiAlert.daysUntilDue)
        assertTrue(emiAlert.shouldNotifyNow)
        assertTrue(emiAlert.isBankOutflow)

        // Dispatch filter allows first notification on 2026-11-28
        val firstPass = RecurringAlertScheduler.filterDueForNotification(
            alerts = alerts,
            todayIso = "2026-11-28",
            snoozedUntilMap = emptyMap(),
            lastNotifiedDateMap = emptyMap()
        )
        assertEquals(1, firstPass.size)

        // Deduplicates same day
        val secondPassSameDay = RecurringAlertScheduler.filterDueForNotification(
            alerts = alerts,
            todayIso = "2026-11-28",
            snoozedUntilMap = emptyMap(),
            lastNotifiedDateMap = mapOf(emiAlert.notificationDedupeKey to "2026-11-28")
        )
        assertTrue(secondPassSameDay.isEmpty())

        // Snoozed until tomorrow suppresses today, allows tomorrow
        val snoozedToday = RecurringAlertScheduler.filterDueForNotification(
            alerts = alerts,
            todayIso = "2026-11-28",
            snoozedUntilMap = mapOf(emiAlert.notificationDedupeKey to "2026-11-29"),
            lastNotifiedDateMap = emptyMap()
        )
        assertTrue(snoozedToday.isEmpty())

        val unsnoozedTomorrow = RecurringAlertScheduler.filterDueForNotification(
            alerts = alerts,
            todayIso = "2026-11-29",
            snoozedUntilMap = mapOf(emiAlert.notificationDedupeKey to "2026-11-29"),
            lastNotifiedDateMap = emptyMap()
        )
        assertEquals(1, unsnoozedTomorrow.size)

        // Calendar-accurate monthly rollover (no 30-day drift!)
        assertEquals("2027-01-01", RecurringAlertScheduler.nextRecurringDueDate("2026-12-01"))
        assertEquals("2027-02-28", RecurringAlertScheduler.nextRecurringDueDate("2027-01-31"))
    }
}
