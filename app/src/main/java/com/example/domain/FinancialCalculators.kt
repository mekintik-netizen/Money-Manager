package com.example.domain

import com.example.data.model.BankAccount
import com.example.data.model.CashFlowEntry
import com.example.data.model.CategoryPerformance
import com.example.data.model.CompoundingFrequency
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentGoal
import com.example.data.model.InvestmentReminder
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.MonthlyGrowthPoint
import com.example.data.model.PortfolioSummary
import com.example.data.model.ProjectionHorizon
import com.example.data.model.ReminderType
import com.example.data.model.SmartAlert
import com.example.data.model.TransactionType
import com.example.data.model.YearPerformance
import kotlin.math.abs
import kotlin.math.pow

data class SipCalcResult(
    val totalInvested: Double,
    val estimatedReturns: Double,
    val maturityValue: Double
)

data class SwpCalcResult(
    val totalWithdrawn: Double,
    val finalBalance: Double,
    val monthsSustained: Int
)

data class GoalCalcResult(
    val inflationAdjustedGoal: Double,
    val currentCorpusFutureValue: Double,
    val shortfall: Double,
    val requiredMonthlySip: Double,
    val requiredLumpSumToday: Double
)

data class InflationCalcResult(
    val nominalFutureValue: Double,
    val realPurchasingPower: Double,
    val realAnnualReturnPercent: Double
)

object FinancialCalculators {

    // 1. SIP Calculator (Monthly compounding, start-of-month investment convention)
    fun calculateSip(monthlyAmount: Double, annualReturnPercent: Double, years: Double): SipCalcResult {
        if (monthlyAmount <= 0 || years <= 0) return SipCalcResult(0.0, 0.0, 0.0)
        val months = (years * 12.0).toInt().coerceAtLeast(1)
        val invested = monthlyAmount * months
        val monthlyRate = (annualReturnPercent / 100.0) / 12.0
        val fv = if (abs(monthlyRate) < 1e-9) {
            invested
        } else {
            monthlyAmount * (((1.0 + monthlyRate).pow(months) - 1.0) / monthlyRate) * (1.0 + monthlyRate)
        }
        return SipCalcResult(invested, fv - invested, fv)
    }

    // 2. Lump Sum Calculator
    fun calculateLumpSum(principal: Double, annualReturnPercent: Double, years: Double): SipCalcResult {
        if (principal <= 0 || years <= 0) return SipCalcResult(principal.coerceAtLeast(0.0), 0.0, principal.coerceAtLeast(0.0))
        val fv = principal * (1.0 + annualReturnPercent / 100.0).pow(years)
        return SipCalcResult(principal, fv - principal, fv)
    }

    // 3. FD Calculator (Quarterly/Monthly/Half-Yearly/Yearly/Simple)
    fun calculateFd(
        principal: Double,
        annualRatePercent: Double,
        years: Double,
        compounding: CompoundingFrequency
    ): SipCalcResult {
        if (principal <= 0 || years <= 0) return SipCalcResult(principal.coerceAtLeast(0.0), 0.0, principal.coerceAtLeast(0.0))
        val r = annualRatePercent / 100.0
        val maturity = if (compounding == CompoundingFrequency.SIMPLE || compounding.periodsPerYear == 0) {
            principal * (1.0 + r * years)
        } else {
            val n = compounding.periodsPerYear.toDouble()
            principal * (1.0 + r / n).pow(n * years)
        }
        return SipCalcResult(principal, maturity - principal, maturity)
    }

    // 4. RD Calculator (Indian Bank standard quarterly compounding per monthly installment)
    fun calculateRd(monthlyDeposit: Double, annualRatePercent: Double, years: Double): SipCalcResult {
        if (monthlyDeposit <= 0 || years <= 0) return SipCalcResult(0.0, 0.0, 0.0)
        val months = (years * 12.0).toInt().coerceAtLeast(1)
        val invested = monthlyDeposit * months
        val r = annualRatePercent / 100.0
        var maturity = 0.0
        for (m in 1..months) {
            val remainingQuarters = (months - m + 1) / 3.0
            maturity += monthlyDeposit * (1.0 + r / 4.0).pow(remainingQuarters)
        }
        return SipCalcResult(invested, maturity - invested, maturity)
    }

    // 5. Compound Interest Calculator
    fun calculateCompoundInterest(
        principal: Double,
        annualRatePercent: Double,
        years: Double,
        compoundingPerYear: Int
    ): SipCalcResult {
        val freq = when (compoundingPerYear) {
            12 -> CompoundingFrequency.MONTHLY
            4 -> CompoundingFrequency.QUARTERLY
            2 -> CompoundingFrequency.HALF_YEARLY
            1 -> CompoundingFrequency.YEARLY
            else -> CompoundingFrequency.SIMPLE
        }
        return calculateFd(principal, annualRatePercent, years, freq)
    }

    // 6. CAGR Calculator
    fun calculateCagr(initialValue: Double, finalValue: Double, years: Double): Double {
        if (initialValue <= 0.0 || finalValue <= 0.0 || years <= 0.0) return 0.0
        return ((finalValue / initialValue).pow(1.0 / years) - 1.0) * 100.0
    }

    // 7. XIRR Calculator (Newton-Raphson with bounded fallback for irregular cash flows)
    fun calculateXirr(cashFlows: List<CashFlowEntry>): Double? {
        if (cashFlows.size < 2) return null
        val parsed = cashFlows.mapNotNull { cf ->
            val ms = InrFormatter.parseIsoDateMillis(cf.dateIso) ?: return@mapNotNull null
            ms to cf.amount
        }.sortedBy { it.first }

        if (parsed.size < 2) return null
        val hasNeg = parsed.any { it.second < 0.0 }
        val hasPos = parsed.any { it.second > 0.0 }
        if (!hasNeg || !hasPos) return null

        val startMs = parsed.first().first
        val endMs = parsed.last().first
        if (endMs <= startMs) return null

        val yearFractions = parsed.map { (ms, amt) ->
            ((ms - startMs).toDouble() / (1000.0 * 60.0 * 60.0 * 24.0 * 365.0)) to amt
        }

        fun npv(rate: Double): Double {
            if (rate <= -0.9999) return Double.NaN
            var sum = 0.0
            for ((t, amt) in yearFractions) {
                sum += amt / (1.0 + rate).pow(t)
            }
            return sum
        }

        fun dNpv(rate: Double): Double {
            if (rate <= -0.9999) return Double.NaN
            var sum = 0.0
            for ((t, amt) in yearFractions) {
                if (t != 0.0) {
                    sum -= (t * amt) / (1.0 + rate).pow(t + 1.0)
                }
            }
            return sum
        }

        // Newton-Raphson from multiple seeds
        for (seed in listOf(0.12, 0.05, 0.25, -0.1, 0.5)) {
            var rate = seed
            for (iter in 0 until 100) {
                val f = npv(rate)
                val df = dNpv(rate)
                if (f.isNaN() || df.isNaN() || abs(df) < 1e-12) break
                val next = rate - f / df
                if (next <= -0.99 || next > 50.0) break
                if (abs(next - rate) < 1e-7) {
                    return next * 100.0
                }
                rate = next
            }
        }

        // Bisection fallback in [-0.95, 10.0]
        var low = -0.95
        var high = 10.0
        var fLow = npv(low)
        val fHigh = npv(high)
        if (fLow.isNaN() || fHigh.isNaN() || fLow * fHigh > 0) return null
        for (i in 0 until 100) {
            val mid = (low + high) / 2.0
            val fMid = npv(mid)
            if (abs(fMid) < 1e-6 || abs(high - low) < 1e-7) return mid * 100.0
            if (fLow * fMid < 0) {
                high = mid
            } else {
                low = mid
                fLow = fMid
            }
        }
        return ((low + high) / 2.0) * 100.0
    }

    // 8. SWP Calculator
    fun calculateSwp(
        initialCorpus: Double,
        monthlyWithdrawal: Double,
        annualReturnPercent: Double,
        years: Double
    ): SwpCalcResult {
        if (initialCorpus <= 0 || years <= 0) return SwpCalcResult(0.0, 0.0, 0)
        val totalMonths = (years * 12.0).toInt().coerceAtLeast(1)
        val monthlyRate = (annualReturnPercent / 100.0) / 12.0
        var balance = initialCorpus
        var withdrawn = 0.0
        var sustained = 0

        for (m in 1..totalMonths) {
            balance *= (1.0 + monthlyRate)
            if (balance >= monthlyWithdrawal) {
                balance -= monthlyWithdrawal
                withdrawn += monthlyWithdrawal
                sustained++
            } else {
                withdrawn += balance.coerceAtLeast(0.0)
                balance = 0.0
                break
            }
        }
        return SwpCalcResult(withdrawn, balance, sustained)
    }

    // 9. Goal-Based Investment Calculator
    fun calculateGoalPlan(
        goalAmountToday: Double,
        currentSavings: Double,
        years: Double,
        expectedReturnPercent: Double,
        inflationPercent: Double
    ): GoalCalcResult {
        if (goalAmountToday <= 0 || years <= 0) {
            return GoalCalcResult(goalAmountToday, currentSavings, 0.0, 0.0, 0.0)
        }
        val inflatedGoal = goalAmountToday * (1.0 + inflationPercent / 100.0).pow(years)
        val currentFuture = currentSavings * (1.0 + expectedReturnPercent / 100.0).pow(years)
        val shortfall = (inflatedGoal - currentFuture).coerceAtLeast(0.0)

        val months = (years * 12.0).toInt().coerceAtLeast(1)
        val r = (expectedReturnPercent / 100.0) / 12.0
        val reqSip = if (shortfall <= 0.0) {
            0.0
        } else if (abs(r) < 1e-9) {
            shortfall / months
        } else {
            val factor = (((1.0 + r).pow(months) - 1.0) / r) * (1.0 + r)
            shortfall / factor
        }
        val reqLumpSum = if (shortfall <= 0.0) {
            0.0
        } else {
            shortfall / (1.0 + expectedReturnPercent / 100.0).pow(years)
        }
        return GoalCalcResult(inflatedGoal, currentFuture, shortfall, reqSip, reqLumpSum)
    }

    // 10. Inflation-Adjusted Return Calculator
    fun calculateInflationAdjusted(
        principal: Double,
        nominalReturnPercent: Double,
        inflationPercent: Double,
        years: Double
    ): InflationCalcResult {
        if (principal <= 0 || years <= 0) return InflationCalcResult(principal, principal, 0.0)
        val nominalFv = principal * (1.0 + nominalReturnPercent / 100.0).pow(years)
        val realPower = nominalFv / (1.0 + inflationPercent / 100.0).pow(years)
        val realRate = (((1.0 + nominalReturnPercent / 100.0) / (1.0 + inflationPercent / 100.0)) - 1.0) * 100.0
        return InflationCalcResult(nominalFv, realPower, realRate)
    }

    // Multi-Horizon Projections (1Y, 3Y, 5Y, 10Y, 15Y, 20Y) — Conservative / Moderate / Optimistic
    fun calculateProjections(
        currentPortfolioValue: Double,
        monthlyAddition: Double,
        conservativeRate: Double = 8.0,
        moderateRate: Double = 12.0,
        optimisticRate: Double = 15.0
    ): List<ProjectionHorizon> {
        val horizons = listOf(1, 3, 5, 10, 15, 20)
        return horizons.map { yrs ->
            val invested = currentPortfolioValue + (monthlyAddition * 12.0 * yrs)
            val cons = calculateLumpSum(currentPortfolioValue, conservativeRate, yrs.toDouble()).maturityValue +
                calculateSip(monthlyAddition, conservativeRate, yrs.toDouble()).maturityValue
            val mod = calculateLumpSum(currentPortfolioValue, moderateRate, yrs.toDouble()).maturityValue +
                calculateSip(monthlyAddition, moderateRate, yrs.toDouble()).maturityValue
            val opt = calculateLumpSum(currentPortfolioValue, optimisticRate, yrs.toDouble()).maturityValue +
                calculateSip(monthlyAddition, optimisticRate, yrs.toDouble()).maturityValue
            ProjectionHorizon(yrs, invested, cons, mod, opt)
        }
    }

    // Complete Portfolio Analytics Engine (Adheres strictly to Section N Financial Accuracy Rules)
    fun computePortfolioSummary(
        investments: List<Investment>,
        transactions: List<InvestmentTransaction>,
        accounts: List<BankAccount>,
        reminders: List<InvestmentReminder>,
        goals: List<InvestmentGoal>
    ): PortfolioSummary {
        val activeHoldings = investments.filter { it.isCurrentlyHeld }
        val withdrawnInvestmentIds = investments.filter { !it.isCurrentlyHeld }.map { it.id }.toSet()
        val totalPrincipal = activeHoldings.sumOf { it.investedPrincipal }
        val totalCurrentValue = activeHoldings.sumOf { it.currentValue }
        val unrealizedProfit = totalCurrentValue - totalPrincipal
        val unrealizedPct = if (totalPrincipal > 0.0) (unrealizedProfit / totalPrincipal) * 100.0 else 0.0

        val realizedProfit = investments.sumOf { it.realizedProfit }
        val totalIncome = investments.sumOf { it.incomeReceived }
        val totalFees = investments.sumOf { it.feesAndTaxes }

        val netProfitLoss = unrealizedProfit + realizedProfit + totalIncome - totalFees
        val totalCapitalBase = totalPrincipal.takeIf { it > 0.0 }
            ?: transactions.filter {
                (it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT) &&
                    it.investmentId !in withdrawnInvestmentIds
            }.sumOf { it.amount }
        val netPct = if (totalCapitalBase > 0.0) (netProfitLoss / totalCapitalBase) * 100.0 else 0.0

        val activeMonthlySip = activeHoldings
            .filter { it.statusEnum == InvestmentStatus.ACTIVE && it.monthlySipAmount > 0.0 }
            .sumOf { it.monthlySipAmount }

        val thisMonth = InrFormatter.currentYearMonth()
        val thisYear = InrFormatter.currentYear()

        val monthlyInv = transactions
            .filter {
                (it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT) &&
                    it.txDate.startsWith(thisMonth) &&
                    it.investmentId !in withdrawnInvestmentIds
            }
            .sumOf { it.amount }

        // Exclude withdrawn/sold SIPs from Yearly Investment totals (only currently held SIPs & assets count)
        val yearlyInv = transactions
            .filter {
                (it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT) &&
                    it.txDate.startsWith(thisYear) &&
                    it.investmentId !in withdrawnInvestmentIds
            }
            .sumOf { it.amount }

        val totalBankBalance = accounts.sumOf { it.balance }

        // Real XIRR from dated irregular cashflows + terminal portfolio value today
        val xirrFlows = mutableListOf<CashFlowEntry>()
        transactions.forEach { tx ->
            when (tx.txTypeEnum) {
                TransactionType.BUY, TransactionType.SIP_INSTALLMENT -> {
                    if (tx.amount > 0.0) xirrFlows.add(CashFlowEntry(tx.txDate, -(tx.amount + tx.fees)))
                }
                TransactionType.SELL, TransactionType.DIVIDEND, TransactionType.INTEREST,
                TransactionType.COUPON, TransactionType.RENTAL -> {
                    if (tx.amount > 0.0) xirrFlows.add(CashFlowEntry(tx.txDate, tx.amount - tx.fees))
                }
                TransactionType.FEE_TAX -> {
                    if (tx.amount > 0.0) xirrFlows.add(CashFlowEntry(tx.txDate, -tx.amount))
                }
                else -> {}
            }
        }
        // Fallback if investments exist without recorded buy transactions
        if (xirrFlows.isEmpty() && activeHoldings.isNotEmpty()) {
            activeHoldings.forEach { inv ->
                if (inv.investedPrincipal > 0.0 && inv.startDate.length >= 10) {
                    xirrFlows.add(CashFlowEntry(inv.startDate, -inv.investedPrincipal))
                }
            }
        }
        if (totalCurrentValue > 0.0 && xirrFlows.isNotEmpty()) {
            xirrFlows.add(CashFlowEntry(InrFormatter.todayIso(), totalCurrentValue))
        }
        val portfolioXirr = calculateXirr(xirrFlows)

        // Category-wise breakdown (currently held counts & values)
        val categoryBreakdown = InvestmentCategory.entries.mapNotNull { cat ->
            val items = investments.filter { it.categoryEnum == cat }
            if (items.isEmpty()) return@mapNotNull null
            val activeCat = items.filter { it.isCurrentlyHeld }
            val prin = activeCat.sumOf { it.investedPrincipal }
            val curr = activeCat.sumOf { it.currentValue }
            val alloc = if (totalCurrentValue > 0.0) (curr / totalCurrentValue) * 100.0 else 0.0
            CategoryPerformance(
                category = cat,
                label = cat.displayName,
                count = activeCat.size,
                investedPrincipal = prin,
                currentValue = curr,
                unrealizedProfit = curr - prin,
                realizedProfit = items.sumOf { it.realizedProfit },
                incomeReceived = items.sumOf { it.incomeReceived },
                feesAndTaxes = items.sumOf { it.feesAndTaxes },
                allocationPercent = alloc
            )
        }.sortedByDescending { it.currentValue }

        // Year-wise performance from transactions (excludes withdrawn/sold SIP inflows from yearly invested)
        val yearGroups = transactions
            .filter { it.txDate.length >= 4 }
            .groupBy { it.txDate.take(4) }
            .toSortedMap(compareByDescending { it })

        val yearPerformance = yearGroups.map { (yr, txs) ->
            YearPerformance(
                year = yr,
                totalInvested = txs.filter {
                    (it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT) &&
                        it.investmentId !in withdrawnInvestmentIds
                }.sumOf { it.amount },
                totalRedeemed = txs.filter { it.txTypeEnum == TransactionType.SELL }.sumOf { it.amount },
                realizedProfit = txs.sumOf { it.realizedGain },
                incomeReceived = txs.filter {
                    it.txTypeEnum in listOf(
                        TransactionType.DIVIDEND,
                        TransactionType.INTEREST,
                        TransactionType.COUPON,
                        TransactionType.RENTAL
                    )
                }.sumOf { it.amount },
                feesAndTaxes = txs.sumOf {
                    if (it.txTypeEnum == TransactionType.FEE_TAX) it.amount + it.fees else it.fees
                }
            )
        }

        // Growth Chart Series (cumulative invested & trajectory over transaction months)
        val monthGroups = transactions
            .filter { it.txDate.length >= 7 }
            .groupBy { it.txDate.take(7) }
            .toSortedMap()

        val growthSeries = mutableListOf<MonthlyGrowthPoint>()
        var runningInvested = 0.0
        val monthsList = monthGroups.entries.toList().takeLast(12)
        val totalGainRatio = if (totalPrincipal > 0.0) totalCurrentValue / totalPrincipal else 1.0
        monthsList.forEachIndexed { idx, (ym, txs) ->
            val buys = txs.filter {
                it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT
            }.sumOf { it.amount }
            val sells = txs.filter { it.txTypeEnum == TransactionType.SELL }.sumOf { it.amount }
            runningInvested = (runningInvested + buys - sells).coerceAtLeast(0.0)
            val progress = if (monthsList.size <= 1) 1.0 else (idx + 1).toDouble() / monthsList.size
            val interpFactor = 1.0 + (totalGainRatio - 1.0) * progress
            val estVal = if (idx == monthsList.lastIndex && totalCurrentValue > 0.0) {
                totalCurrentValue
            } else {
                runningInvested * interpFactor
            }
            growthSeries.add(MonthlyGrowthPoint(ym.takeLast(5), runningInvested, estVal))
        }
        if (growthSeries.isEmpty() && totalPrincipal > 0.0) {
            growthSeries.add(MonthlyGrowthPoint("Start", totalPrincipal, totalPrincipal))
            growthSeries.add(MonthlyGrowthPoint("Now", totalPrincipal, totalCurrentValue))
        }

        // Smart Auto-Detected Investment Reminders & Alerts
        val today = InrFormatter.todayIso()
        val alerts = mutableListOf<SmartAlert>()

        // 1. Check active SIPs for missed installment this month or upcoming due date
        val todayDay = today.takeLast(2).toIntOrNull() ?: 15
        investments.filter {
            it.categoryEnum == InvestmentCategory.MUTUAL_FUND &&
                it.statusEnum == InvestmentStatus.ACTIVE &&
                it.monthlySipAmount > 0.0
        }.forEach { sip ->
            val paidThisMonth = transactions.any {
                it.investmentId == sip.id &&
                    it.txTypeEnum == TransactionType.SIP_INSTALLMENT &&
                    it.txDate.startsWith(thisMonth)
            }
            val sipDay = sip.sipDayOfMonth.toInt().coerceIn(1, 28)
            if (!paidThisMonth && todayDay > sipDay) {
                alerts.add(
                    SmartAlert(
                        id = "missed_sip_${sip.id}",
                        title = "Missed SIP: ${sip.name}",
                        subtitle = "Monthly SIP due on day $sipDay not logged for $thisMonth",
                        type = ReminderType.SIP_MISSED,
                        dueDate = "$thisMonth-${sipDay.toString().padStart(2, '0')}",
                        amount = sip.monthlySipAmount,
                        urgent = true
                    )
                )
            } else if (!paidThisMonth) {
                alerts.add(
                    SmartAlert(
                        id = "due_sip_${sip.id}",
                        title = "Upcoming SIP: ${sip.name}",
                        subtitle = "Scheduled for day $sipDay of $thisMonth",
                        type = ReminderType.SIP_DUE,
                        dueDate = "$thisMonth-${sipDay.toString().padStart(2, '0')}",
                        amount = sip.monthlySipAmount,
                        urgent = (sipDay - todayDay) <= 3
                    )
                )
            }
        }

        // 2. Check FD / RD / Bond maturities within 45 days
        investments.filter {
            it.statusEnum == InvestmentStatus.ACTIVE && it.maturityDate.length >= 10
        }.forEach { inv ->
            val daysLeft = InrFormatter.daysBetween(today, inv.maturityDate)
            if (daysLeft in -30..45) {
                val type = when (inv.categoryEnum) {
                    InvestmentCategory.FD_RD -> ReminderType.FD_MATURITY
                    InvestmentCategory.BONDS_GOVT -> ReminderType.BOND_INTEREST
                    else -> ReminderType.CUSTOM
                }
                val statusMsg = if (daysLeft < 0) "Matured ${abs(daysLeft)} days ago" else "Matures in $daysLeft days"
                alerts.add(
                    SmartAlert(
                        id = "mat_${inv.id}",
                        title = "${inv.name} Maturity",
                        subtitle = "$statusMsg (${inv.maturityDate}) — Review renewal",
                        type = type,
                        dueDate = inv.maturityDate,
                        amount = inv.currentValue,
                        urgent = daysLeft <= 10
                    )
                )
            }
        }

        // 3. Check PPF annual contribution reminder
        investments.filter {
            it.categoryEnum == InvestmentCategory.RETIREMENT &&
                it.subType.contains("PPF", ignoreCase = true) &&
                it.statusEnum == InvestmentStatus.ACTIVE
        }.forEach { ppf ->
            val paidThisYear = transactions.any {
                it.investmentId == ppf.id &&
                    (it.txTypeEnum == TransactionType.BUY || it.txTypeEnum == TransactionType.SIP_INSTALLMENT) &&
                    it.txDate.startsWith(thisYear)
            }
            if (!paidThisYear) {
                alerts.add(
                    SmartAlert(
                        id = "ppf_${ppf.id}",
                        title = "PPF Contribution Due: ${ppf.name}",
                        subtitle = "No deposit logged in $thisYear (min ₹500/FY required to keep PPF active)",
                        type = ReminderType.PPF_CONTRIBUTION,
                        dueDate = "$thisYear-03-31",
                        amount = ppf.monthlySipAmount.takeIf { it > 0 } ?: 500.0,
                        urgent = false
                    )
                )
            }
        }

        // 4. Include pending user-created reminders
        reminders.filter { !it.completed }.forEach { rem ->
            val daysLeft = InrFormatter.daysBetween(today, rem.dueDate)
            alerts.add(
                SmartAlert(
                    id = "rem_${rem.id}",
                    title = rem.title,
                    subtitle = if (rem.notes.isNotBlank()) rem.notes else "${rem.reminderTypeEnum.displayName} • Due ${rem.dueDate}",
                    type = rem.reminderTypeEnum,
                    dueDate = rem.dueDate,
                    amount = rem.amount,
                    urgent = daysLeft <= 3
                )
            )
        }

        // 5. Goal progress alerts
        goals.forEach { goal ->
            val pct = if (goal.targetAmount > 0.0) (goal.currentAllocated / goal.targetAmount) * 100.0 else 0.0
            if (pct < 100.0) {
                alerts.add(
                    SmartAlert(
                        id = "goal_${goal.id}",
                        title = "Goal: ${goal.name}",
                        subtitle = "${InrFormatter.formatPercent(pct)} achieved • Target ${InrFormatter.formatCompact(goal.targetAmount)} by ${goal.targetYear}",
                        type = ReminderType.GOAL_TARGET,
                        dueDate = "${goal.targetYear}-12-31",
                        amount = (goal.targetAmount - goal.currentAllocated).coerceAtLeast(0.0),
                        urgent = false
                    )
                )
            }
        }

        return PortfolioSummary(
            totalInvestedPrincipal = totalPrincipal,
            totalCurrentValue = totalCurrentValue,
            unrealizedProfit = unrealizedProfit,
            unrealizedProfitPercent = unrealizedPct,
            realizedProfit = realizedProfit,
            totalIncomeReceived = totalIncome,
            totalFeesAndTaxes = totalFees,
            netProfitLoss = netProfitLoss,
            netProfitLossPercent = netPct,
            portfolioXirrPercent = portfolioXirr,
            activeMonthlySipTotal = activeMonthlySip,
            monthlyInvestmentCurrentMonth = monthlyInv,
            yearlyInvestmentCurrentYear = yearlyInv,
            totalBankCashBalance = totalBankBalance,
            categoryBreakdown = categoryBreakdown,
            yearPerformance = yearPerformance,
            growthSeries = growthSeries,
            smartAlerts = alerts.sortedWith(compareByDescending<SmartAlert> { it.urgent }.thenBy { it.dueDate })
        )
    }
}
