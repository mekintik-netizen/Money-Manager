package com.example.domain

import com.example.data.model.AdvancePaymentMode
import com.example.data.model.SalaryAdvance
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

enum class AdvanceEmiInputMode(val label: String, val gujaratiLabel: String) {
    BY_MONTHS("By Months", "મહિના મુજબ"),
    BY_MONTHLY_AMOUNT("By EMI ₹", "હપ્તા રકમ મુજબ")
}

data class AdvanceEmiPlanPreviewItem(
    val index: Int,
    val totalCount: Int,
    val salaryYearMonth: String,
    val monthLabel: String,
    val amount: Double,
    val remainingAfter: Double
)

data class AdvanceEmiPlanSummary(
    val groupId: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val remainingAmount: Double,
    val settledCount: Int,
    val totalCount: Int,
    val startMonth: String,
    val nextUnpaidMonth: String?,
    val notes: String,
    val paymentMode: AdvancePaymentMode,
    val installments: List<SalaryAdvance>
) {
    val isCompleted: Boolean get() = remainingAmount <= 0.01 && settledCount >= totalCount
    val progressFraction: Float
        get() = if (totalAmount <= 0.0) 0f else (paidAmount / totalAmount).toFloat().coerceIn(0f, 1f)
}

object AdvanceEmiCalculator {
    const val MIN_EMI_MONTHS = 2
    const val MAX_EMI_MONTHS = 36

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun isWithinMaxTenure(totalAmount: Double, monthlyEmiAmount: Double): Boolean {
        if (totalAmount <= 0.0 || monthlyEmiAmount <= 0.0) return false
        val neededMonths = kotlin.math.ceil(totalAmount / monthlyEmiAmount).toInt()
        return neededMonths in MIN_EMI_MONTHS..MAX_EMI_MONTHS
    }

    /**
     * Splits [totalAmount] evenly across [months] consecutive salary months starting at [startYearMonth].
     * Uses exact integer-rupee floor for whole-rupee totals (e.g., ₹10,000 / 3 -> ₹3,333, ₹3,333, ₹3,334),
     * and paise floor otherwise, always placing the rounding remainder on the final installment.
     */
    fun buildScheduleByMonths(
        totalAmount: Double,
        startYearMonth: String,
        months: Int
    ): List<AdvanceEmiPlanPreviewItem> {
        val cleanTotal = round2(totalAmount.coerceAtLeast(0.0))
        if (cleanTotal <= 0.0 || !Regex("^[0-9]{4}-[0-9]{2}$").matches(startYearMonth.trim())) {
            return emptyList()
        }
        val count = months.coerceIn(1, MAX_EMI_MONTHS)
        val isWholeRupee = abs(cleanTotal - floor(cleanTotal)) < 0.001
        val baseInstallment = if (isWholeRupee) {
            floor(cleanTotal / count)
        } else {
            floor((cleanTotal / count) * 100.0) / 100.0
        }

        var remaining = cleanTotal
        val startYm = startYearMonth.trim()
        return (1..count).map { idx ->
            val ym = AttendanceCalculator.shiftYearMonth(startYm, idx - 1)
            val amt = if (idx == count) round2(remaining) else baseInstallment
            remaining = round2((remaining - amt).coerceAtLeast(0.0))
            AdvanceEmiPlanPreviewItem(
                index = idx,
                totalCount = count,
                salaryYearMonth = ym,
                monthLabel = AttendanceCalculator.formatMonthLabel(ym),
                amount = amt,
                remainingAfter = remaining
            )
        }
    }

    /**
     * Builds monthly installments of [monthlyEmiAmount] until [totalAmount] is fully repaid
     * (e.g., ₹15,000 with ₹4,000/mo -> ₹4,000, ₹4,000, ₹4,000, ₹3,000).
     * Caps safely at [MAX_EMI_MONTHS] installments.
     */
    fun buildScheduleByMonthlyAmount(
        totalAmount: Double,
        startYearMonth: String,
        monthlyEmiAmount: Double
    ): List<AdvanceEmiPlanPreviewItem> {
        val cleanTotal = round2(totalAmount.coerceAtLeast(0.0))
        val cleanEmi = round2(monthlyEmiAmount.coerceAtLeast(0.0))
        if (cleanTotal <= 0.0 || cleanEmi <= 0.0 || !Regex("^[0-9]{4}-[0-9]{2}$").matches(startYearMonth.trim())) {
            return emptyList()
        }

        val amounts = mutableListOf<Double>()
        var remaining = cleanTotal
        while (remaining > 0.009 && amounts.size < MAX_EMI_MONTHS) {
            if (amounts.size == MAX_EMI_MONTHS - 1 || remaining <= cleanEmi + 0.009) {
                amounts.add(round2(remaining))
                remaining = 0.0
            } else {
                amounts.add(cleanEmi)
                remaining = round2(remaining - cleanEmi)
            }
        }

        val totalCount = amounts.size
        val startYm = startYearMonth.trim()
        var runningRemaining = cleanTotal
        return amounts.mapIndexed { i, amt ->
            val ym = AttendanceCalculator.shiftYearMonth(startYm, i)
            runningRemaining = round2((runningRemaining - amt).coerceAtLeast(0.0))
            AdvanceEmiPlanPreviewItem(
                index = i + 1,
                totalCount = totalCount,
                salaryYearMonth = ym,
                monthLabel = AttendanceCalculator.formatMonthLabel(ym),
                amount = amt,
                remainingAfter = runningRemaining
            )
        }
    }

    /**
     * Materializes preview items into linked [SalaryAdvance] documents sharing [groupId].
     */
    fun buildInstallmentDocuments(
        totalAmount: Double,
        startYearMonth: String,
        advanceDate: String,
        paymentMode: AdvancePaymentMode,
        notes: String,
        schedule: List<AdvanceEmiPlanPreviewItem>,
        groupId: String = "emi_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    ): List<SalaryAdvance> {
        if (schedule.isEmpty()) return emptyList()
        val cleanTotal = round2(totalAmount)
        val cleanNote = notes.trim()
        val cleanStart = startYearMonth.trim()
        return schedule.map { item ->
            val suffix = "EMI ${item.index}/${item.totalCount}"
            val fullNote = if (cleanNote.isBlank()) suffix else "$cleanNote • $suffix"
            SalaryAdvance(
                id = "",
                salaryYearMonth = item.salaryYearMonth,
                advanceDate = advanceDate.trim(),
                amount = item.amount,
                paymentMode = paymentMode.name,
                notes = fullNote.take(300),
                settledInSalaryDocId = "",
                emiEnabled = item.totalCount > 1,
                emiGroupId = if (item.totalCount > 1) groupId else "",
                emiIndex = item.index.toLong(),
                emiTotalCount = item.totalCount.toLong(),
                emiTotalAmount = cleanTotal,
                emiStartMonth = if (item.totalCount > 1) cleanStart else ""
            )
        }
    }

    /**
     * Aggregates all multi-month EMI plans across the user's advance history.
     */
    fun summarizeEmiPlans(allAdvances: List<SalaryAdvance>): List<AdvanceEmiPlanSummary> {
        return allAdvances
            .filter { it.isEmiInstallment }
            .groupBy { it.emiGroupId }
            .map { (groupId, rawList) ->
                val sorted = rawList.sortedWith(compareBy<SalaryAdvance> { it.salaryYearMonth }.thenBy { it.emiIndex })
                val totalAmount = sorted.firstOrNull()?.emiTotalAmount?.takeIf { it > 0.0 }
                    ?: sorted.sumOf { it.amount }
                val paidAmount = round2(sorted.filter { it.isSettled }.sumOf { it.amount })
                val remainingAmount = round2(sorted.filter { !it.isSettled }.sumOf { it.amount })
                val settledCount = sorted.count { it.isSettled }
                val totalCount = maxOf(sorted.firstOrNull()?.emiTotalCount?.toInt() ?: sorted.size, sorted.size)
                val first = sorted.first()
                val nextUnpaid = sorted.firstOrNull { !it.isSettled }?.salaryYearMonth
                val baseNote = first.notes
                    .replace(Regex("\\s*•\\s*EMI\\s+\\d+/\\d+"), "")
                    .replace(Regex("^EMI\\s+\\d+/\\d+$"), "")
                    .trim()
                AdvanceEmiPlanSummary(
                    groupId = groupId,
                    totalAmount = round2(totalAmount),
                    paidAmount = paidAmount,
                    remainingAmount = remainingAmount,
                    settledCount = settledCount,
                    totalCount = totalCount,
                    startMonth = first.emiStartMonth.ifBlank { first.salaryYearMonth },
                    nextUnpaidMonth = nextUnpaid,
                    notes = baseNote.ifBlank { "Advance EMI Plan" },
                    paymentMode = first.paymentModeEnum,
                    installments = sorted
                )
            }
            .sortedWith(compareBy<AdvanceEmiPlanSummary> { it.isCompleted }.thenBy { it.nextUnpaidMonth ?: "9999-99" })
    }

    /**
     * Remaining unpaid balance for a specific EMI plan after the given [yearMonth] is accounted for.
     */
    fun remainingBalanceForGroupAfterMonth(
        allAdvances: List<SalaryAdvance>,
        groupId: String,
        yearMonth: String
    ): Double {
        if (groupId.isBlank()) return 0.0
        return round2(
            allAdvances
                .filter { it.emiGroupId == groupId && !it.isSettled && it.salaryYearMonth > yearMonth }
                .sumOf { it.amount.coerceAtLeast(0.0) }
        )
    }

    /**
     * Total remaining unpaid EMI advance balance scheduled strictly AFTER [yearMonth].
     */
    fun remainingFutureAdvanceBalanceAfterMonth(
        allAdvances: List<SalaryAdvance>,
        yearMonth: String
    ): Double = round2(
        allAdvances
            .filter { it.isEmiInstallment && !it.isSettled && it.salaryYearMonth > yearMonth }
            .sumOf { it.amount.coerceAtLeast(0.0) }
    )
}
