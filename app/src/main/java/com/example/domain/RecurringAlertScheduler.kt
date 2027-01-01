package com.example.domain

import com.example.data.model.CompoundingFrequency
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentReminder
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.ReminderType
import com.example.data.model.TransactionType
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class AlertSourceType {
    AUTO_SIP,
    AUTO_FD_INTEREST_PAYOUT,
    AUTO_FD_MATURITY,
    SAVED_REMINDER
}

enum class AlertUrgency {
    OVERDUE,
    DUE_TODAY,
    WITHIN_LEAD_WINDOW,
    UPCOMING
}

/**
 * Unified upcoming due alert across auto-detected SIPs, recurring FD interest payouts,
 * FD maturities, and saved recurring/one-time reminders (including EMI Due).
 */
data class UpcomingDueAlert(
    val alertId: String,
    val sourceType: AlertSourceType,
    val reminderType: ReminderType,
    val title: String,
    val subtitle: String,
    val dueDate: String, // YYYY-MM-DD
    val daysUntilDue: Long,
    val amount: Double,
    val linkedInvestmentId: String = "",
    val linkedAccountId: String = "",
    val reminderDocId: String = "",
    val recurring: Boolean = false,
    val urgency: AlertUrgency,
    val shouldNotifyNow: Boolean
) {
    val notificationDedupeKey: String get() = "${alertId}_${dueDate}"

    val countdownLabel: String
        get() = when {
            daysUntilDue < 0L -> "Overdue ${abs(daysUntilDue)}d"
            daysUntilDue == 0L -> "Due Today"
            daysUntilDue == 1L -> "Tomorrow"
            else -> "In ${daysUntilDue} days"
        }

    val isBankOutflow: Boolean
        get() = reminderType == ReminderType.SIP_DUE ||
            reminderType == ReminderType.SIP_MISSED ||
            reminderType == ReminderType.EMI_DUE ||
            reminderType == ReminderType.RD_DEPOSIT

    val isInterestInflow: Boolean
        get() = reminderType == ReminderType.FD_INTEREST_PAYOUT ||
            reminderType == ReminderType.BOND_INTEREST
}

/**
 * Pure domain scheduler that detects upcoming SIP installments, recurring FD interest payouts,
 * FD maturities, and EMI / custom reminders within a configurable advance window (default 3 days).
 */
object RecurringAlertScheduler {

    const val DEFAULT_LEAD_DAYS = 3
    const val DEFAULT_HORIZON_DAYS = 30
    const val DEFAULT_REMINDER_HOUR = 9

    fun computeUpcomingAlerts(
        todayIso: String,
        investments: List<Investment>,
        transactions: List<InvestmentTransaction>,
        reminders: List<InvestmentReminder>,
        leadDays: Int = DEFAULT_LEAD_DAYS,
        horizonDays: Int = DEFAULT_HORIZON_DAYS
    ): List<UpcomingDueAlert> {
        val safeLead = leadDays.coerceIn(1, 14)
        val safeHorizon = horizonDays.coerceAtLeast(safeLead)
        val results = mutableListOf<UpcomingDueAlert>()

        // 1. Auto-detect Active SIP Installments (supports month-end rollover into next month)
        investments.filter {
            it.categoryEnum == InvestmentCategory.MUTUAL_FUND &&
                it.statusEnum == InvestmentStatus.ACTIVE &&
                it.monthlySipAmount > 0.0
        }.forEach { sip ->
            val sipDay = sip.sipDayOfMonth.toInt().coerceIn(1, 28)
            val thisYm = todayIso.take(7)
            val thisMonthDue = buildDateForYearMonth(thisYm, sipDay)
            val nextYm = InrFormatter.addMonthsIso("$thisYm-01", 1).take(7)
            val nextMonthDue = buildDateForYearMonth(nextYm, sipDay)

            val paidThisMonth = transactions.any {
                it.investmentId == sip.id &&
                    it.txTypeEnum == TransactionType.SIP_INSTALLMENT &&
                    it.txDate.startsWith(thisYm)
            }
            val paidNextMonth = transactions.any {
                it.investmentId == sip.id &&
                    it.txTypeEnum == TransactionType.SIP_INSTALLMENT &&
                    it.txDate.startsWith(nextYm)
            }

            if (!paidThisMonth) {
                val daysLeft = InrFormatter.daysBetween(todayIso, thisMonthDue)
                if (daysLeft <= safeHorizon) {
                    val isMissed = daysLeft < 0L
                    results.add(
                        UpcomingDueAlert(
                            alertId = "auto_sip_${sip.id}",
                            sourceType = AlertSourceType.AUTO_SIP,
                            reminderType = if (isMissed) ReminderType.SIP_MISSED else ReminderType.SIP_DUE,
                            title = if (isMissed) "Missed SIP: ${sip.name}" else "SIP Due: ${sip.name}",
                            subtitle = if (isMissed) {
                                "Monthly SIP (${InrFormatter.format(sip.monthlySipAmount)}) was due on $thisMonthDue • Deducts from Bank"
                            } else {
                                "Monthly SIP due $thisMonthDue • Keep ${InrFormatter.format(sip.monthlySipAmount)} ready in Bank"
                            },
                            dueDate = thisMonthDue,
                            daysUntilDue = daysLeft,
                            amount = sip.monthlySipAmount,
                            linkedInvestmentId = sip.id,
                            linkedAccountId = sip.linkedAccountId,
                            recurring = true,
                            urgency = classifyUrgency(daysLeft, safeLead),
                            shouldNotifyNow = daysLeft <= safeLead
                        )
                    )
                }
            }

            // If this month's SIP is already paid (or if next month's SIP is within the 3-day window), check next month
            if (paidThisMonth && !paidNextMonth) {
                val daysUntilNext = InrFormatter.daysBetween(todayIso, nextMonthDue)
                if (daysUntilNext in 0L..safeHorizon.toLong()) {
                    results.add(
                        UpcomingDueAlert(
                            alertId = "auto_sip_${sip.id}",
                            sourceType = AlertSourceType.AUTO_SIP,
                            reminderType = ReminderType.SIP_DUE,
                            title = "Upcoming SIP: ${sip.name}",
                            subtitle = "Next monthly SIP due $nextMonthDue • Keep ${InrFormatter.format(sip.monthlySipAmount)} ready in Bank",
                            dueDate = nextMonthDue,
                            daysUntilDue = daysUntilNext,
                            amount = sip.monthlySipAmount,
                            linkedInvestmentId = sip.id,
                            linkedAccountId = sip.linkedAccountId,
                            recurring = true,
                            urgency = classifyUrgency(daysUntilNext, safeLead),
                            shouldNotifyNow = daysUntilNext <= safeLead
                        )
                    )
                }
            }
        }

        // 2. Auto-detect Recurring Fixed Deposit Interest Payouts & Maturity Dates
        investments.filter {
            it.categoryEnum == InvestmentCategory.FD_RD &&
                it.statusEnum == InvestmentStatus.ACTIVE
        }.forEach { fd ->
            // 2a. Recurring FD Interest Payout
            val payoutInfo = computeNextFdInterestPayout(fd, todayIso, transactions)
            if (payoutInfo != null) {
                val (payoutDate, estimatedInterest, intervalLabel) = payoutInfo
                val daysLeft = InrFormatter.daysBetween(todayIso, payoutDate)
                if (daysLeft in -7L..safeHorizon.toLong()) {
                    results.add(
                        UpcomingDueAlert(
                            alertId = "auto_fd_int_${fd.id}",
                            sourceType = AlertSourceType.AUTO_FD_INTEREST_PAYOUT,
                            reminderType = ReminderType.FD_INTEREST_PAYOUT,
                            title = "FD Interest Payout: ${fd.name}",
                            subtitle = "$intervalLabel payout due $payoutDate • Est. ${InrFormatter.format(estimatedInterest)}",
                            dueDate = payoutDate,
                            daysUntilDue = daysLeft,
                            amount = estimatedInterest,
                            linkedInvestmentId = fd.id,
                            linkedAccountId = fd.linkedAccountId,
                            recurring = true,
                            urgency = classifyUrgency(daysLeft, safeLead),
                            shouldNotifyNow = daysLeft <= safeLead
                        )
                    )
                }
            }

            // 2b. FD Maturity Date
            if (fd.maturityDate.length >= 10) {
                val matDate = fd.maturityDate.take(10)
                val daysLeft = InrFormatter.daysBetween(todayIso, matDate)
                if (daysLeft in -15L..safeHorizon.toLong()) {
                    results.add(
                        UpcomingDueAlert(
                            alertId = "auto_fd_mat_${fd.id}",
                            sourceType = AlertSourceType.AUTO_FD_MATURITY,
                            reminderType = ReminderType.FD_MATURITY,
                            title = "FD Maturity: ${fd.name}",
                            subtitle = "Matures on $matDate • Review renewal or credit to Bank",
                            dueDate = matDate,
                            daysUntilDue = daysLeft,
                            amount = fd.currentValue.takeIf { it > 0.0 } ?: fd.investedPrincipal,
                            linkedInvestmentId = fd.id,
                            linkedAccountId = fd.linkedAccountId,
                            recurring = false,
                            urgency = classifyUrgency(daysLeft, safeLead),
                            shouldNotifyNow = daysLeft <= safeLead
                        )
                    )
                }
            }
        }

        // 3. Saved Recurring & One-Time Reminders (EMI_DUE, FD_INTEREST_PAYOUT, SIP_DUE, etc.)
        reminders.filter { !it.completed && it.dueDate.length >= 10 }.forEach { rem ->
            val due = rem.dueDate.take(10)
            val daysLeft = InrFormatter.daysBetween(todayIso, due)
            if (daysLeft <= safeHorizon) {
                val baseSubtitle = when {
                    rem.notes.isNotBlank() -> rem.notes
                    rem.reminderTypeEnum == ReminderType.EMI_DUE ->
                        "EMI due on $due • Deducts from Bank Balance"
                    rem.reminderTypeEnum == ReminderType.FD_INTEREST_PAYOUT ->
                        "Fixed Deposit interest payout on $due"
                    else -> "${rem.reminderTypeEnum.displayName} • Due $due"
                }
                results.add(
                    UpcomingDueAlert(
                        alertId = "rem_${rem.id}",
                        sourceType = AlertSourceType.SAVED_REMINDER,
                        reminderType = rem.reminderTypeEnum,
                        title = rem.title,
                        subtitle = baseSubtitle,
                        dueDate = due,
                        daysUntilDue = daysLeft,
                        amount = rem.amount,
                        linkedInvestmentId = rem.investmentId,
                        reminderDocId = rem.id,
                        recurring = rem.recurringMonthly,
                        urgency = classifyUrgency(daysLeft, safeLead),
                        shouldNotifyNow = daysLeft <= safeLead
                    )
                )
            }
        }

        return results.sortedWith(
            compareBy<UpcomingDueAlert> { it.urgency.ordinal }
                .thenBy { it.daysUntilDue }
                .thenByDescending { it.amount }
        )
    }

    /**
     * Filters alerts to only those that should trigger a system notification right now:
     * - Inside the 3-day advance window (or due today / overdue)
     * - Not snoozed past `todayIso`
     * - Not already dispatched on `todayIso` for the same `(alertId, dueDate)` key
     */
    fun filterDueForNotification(
        alerts: List<UpcomingDueAlert>,
        todayIso: String,
        snoozedUntilMap: Map<String, String>,
        lastNotifiedDateMap: Map<String, String>
    ): List<UpcomingDueAlert> {
        return alerts.filter { alert ->
            if (!alert.shouldNotifyNow) return@filter false

            val snoozedUntil = snoozedUntilMap[alert.notificationDedupeKey]
            if (!snoozedUntil.isNullOrBlank() && InrFormatter.daysBetween(todayIso, snoozedUntil) > 0L) {
                return@filter false
            }

            val lastNotified = lastNotifiedDateMap[alert.notificationDedupeKey]
            lastNotified != todayIso
        }
    }

    /**
     * Computes the next recurring FD interest payout date & estimated INR interest based on
     * the FD's `startDate` and `compoundingEnum` interval (Monthly, Quarterly, Half-Yearly, Yearly).
     */
    fun computeNextFdInterestPayout(
        fd: Investment,
        todayIso: String,
        transactions: List<InvestmentTransaction>
    ): Triple<String, Double, String>? {
        if (fd.startDate.length < 10) return null
        val startIso = fd.startDate.take(10)
        val principal = fd.investedPrincipal.takeIf { it > 0.0 } ?: fd.currentValue
        val annualRate = fd.expectedReturnRate
        if (principal <= 0.0 || annualRate <= 0.0) return null

        val (intervalMonths, intervalLabel) = when (fd.compoundingEnum) {
            CompoundingFrequency.MONTHLY -> 1 to "Monthly FD interest"
            CompoundingFrequency.QUARTERLY -> 3 to "Quarterly FD interest"
            CompoundingFrequency.HALF_YEARLY -> 6 to "Half-yearly FD interest"
            CompoundingFrequency.YEARLY,
            CompoundingFrequency.SIMPLE -> 12 to "Annual FD interest"
        }

        val maturityIso = fd.maturityDate.takeIf { it.length >= 10 }?.take(10)
        val estimatedPayout = principal * (annualRate / 100.0) * (intervalMonths.toDouble() / 12.0)

        var candidate = InrFormatter.addMonthsIso(startIso, intervalMonths)
        var guard = 0
        // Advance until candidate is at most 7 days in the past (catching recent unlogged payout) or upcoming
        while (InrFormatter.daysBetween(todayIso, candidate) < -7L && guard < 240) {
            candidate = InrFormatter.addMonthsIso(candidate, intervalMonths)
            guard++
        }

        // If already logged as INTEREST transaction within ±5 days of candidate, move to next cycle
        while (guard < 240 && hasInterestLoggedNear(fd.id, candidate, transactions)) {
            candidate = InrFormatter.addMonthsIso(candidate, intervalMonths)
            guard++
        }

        // Stop if candidate is past maturity date
        if (maturityIso != null && InrFormatter.daysBetween(maturityIso, candidate) > 0L) {
            return null
        }

        return Triple(candidate, estimatedPayout, intervalLabel)
    }

    private fun hasInterestLoggedNear(
        investmentId: String,
        targetIso: String,
        transactions: List<InvestmentTransaction>
    ): Boolean {
        return transactions.any { tx ->
            tx.investmentId == investmentId &&
                tx.txTypeEnum == TransactionType.INTEREST &&
                tx.txDate.length >= 10 &&
                abs(InrFormatter.daysBetween(tx.txDate.take(10), targetIso)) <= 5L
        }
    }

    fun nextRecurringDueDate(currentDueDate: String): String =
        InrFormatter.addMonthsIso(currentDueDate, 1)

    fun classifyUrgency(daysUntilDue: Long, leadDays: Int): AlertUrgency = when {
        daysUntilDue < 0L -> AlertUrgency.OVERDUE
        daysUntilDue == 0L -> AlertUrgency.DUE_TODAY
        daysUntilDue <= leadDays.toLong() -> AlertUrgency.WITHIN_LEAD_WINDOW
        else -> AlertUrgency.UPCOMING
    }

    private fun buildDateForYearMonth(yearMonth: String, dayOfMonth: Int): String {
        val parts = yearMonth.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, 1, 0, 0, 0)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val safeDay = dayOfMonth.coerceIn(1, maxDay)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, safeDay)
    }
}
