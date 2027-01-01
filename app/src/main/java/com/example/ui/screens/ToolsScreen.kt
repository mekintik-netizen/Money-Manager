package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.CashFlowEntry
import com.example.data.model.CompoundingFrequency
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.InvestmentReminder
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PortfolioSummary
import com.example.data.model.ReminderType
import com.example.data.model.ReportType
import com.example.domain.FinancialCalculators
import com.example.domain.InrFormatter
import com.example.domain.ReportExporter
import com.example.domain.UpcomingDueAlert
import com.example.ui.components.ComplianceDisclaimerBanner
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.ProjectionComparisonChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle

private enum class CalculatorKind(val label: String) {
    SIP("SIP"),
    LUMP_SUM("Lump Sum"),
    FD("FD"),
    RD("RD"),
    COMPOUND("Compound Int"),
    CAGR("CAGR"),
    XIRR("XIRR"),
    SWP("SWP"),
    GOAL("Goal Plan"),
    INFLATION("Inflation Adj")
}

@Composable
fun ToolsAndReportsScreen(
    initialTab: Int = 0,
    summary: PortfolioSummary,
    investments: List<Investment>,
    transactions: List<com.example.data.model.InvestmentTransaction>,
    accounts: List<BankAccount>,
    reminders: List<InvestmentReminder>,
    goals: List<InvestmentGoal>,
    upcomingAlerts: List<UpcomingDueAlert> = emptyList(),
    savingsReport: MonthlySavingsReport? = null,
    onAddReminder: (InvestmentReminder) -> Unit,
    onToggleReminder: (InvestmentReminder) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onAddGoal: (InvestmentGoal) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onSettleAlertWithBank: (UpcomingDueAlert, BankAccount) -> Unit = { _, _ -> },
    onQuickAddAccount: () -> Unit = {},
    onNotificationScheduleChanged: () -> Unit = {},
    onOpenSavingsReport: () -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Tools, Projections & Reports", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Calculators", "Projections", "Alerts", "Reports").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 4),
                        modifier = Modifier.testTag("tools_tab_$idx")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }

        when (activeTab) {
            0 -> CalculatorsPane(onAddGoal = onAddGoal)
            1 -> ProjectionsPane(summary = summary)
            2 -> RecurringRemindersPane(
                upcomingAlerts = upcomingAlerts,
                investments = investments,
                accounts = accounts,
                reminders = reminders,
                goals = goals,
                onAddReminder = onAddReminder,
                onToggleReminder = onToggleReminder,
                onDeleteReminder = onDeleteReminder,
                onAddGoal = onAddGoal,
                onDeleteGoal = onDeleteGoal,
                onSettleAlertWithBank = onSettleAlertWithBank,
                onQuickAddAccount = onQuickAddAccount,
                onShowMessage = onShowMessage,
                onNotificationScheduleChanged = onNotificationScheduleChanged
            )
            else -> InvestmentReportsPane(
                summary = summary,
                investments = investments,
                transactions = transactions,
                accounts = accounts,
                savingsReport = savingsReport,
                onOpenSavingsReport = onOpenSavingsReport,
                onShowMessage = onShowMessage
            )
        }
    }
}

@Composable
private fun CalculatorsPane(onAddGoal: (InvestmentGoal) -> Unit) {
    val wealthColors = LocalWealthColors.current
    var selectedCalc by remember { mutableStateOf(CalculatorKind.SIP) }

    var amountA by remember { mutableStateOf("10000") }
    var amountB by remember { mutableStateOf("100000") }
    var rateText by remember { mutableStateOf("12") }
    var inflationText by remember { mutableStateOf("6") }
    var yearsText by remember { mutableStateOf("10") }
    var compounding by remember { mutableStateOf(CompoundingFrequency.QUARTERLY) }
    var goalName by remember { mutableStateOf("₹10 Lakh Wealth Goal") }

    // Dynamic cashflows for XIRR calculator
    val xirrFlows = remember {
        mutableStateListOf(
            CashFlowEntry("2025-01-01", -100000.0),
            CashFlowEntry("2025-07-01", -50000.0),
            CashFlowEntry("2026-11-27", 178000.0)
        )
    }
    var newCfDate by remember { mutableStateOf(InrFormatter.todayIso()) }
    var newCfAmount by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(CalculatorKind.entries) { kind ->
                    FilterChip(
                        selected = selectedCalc == kind,
                        onClick = {
                            selectedCalc = kind
                            when (kind) {
                                CalculatorKind.SIP -> { amountA = "10000"; rateText = "12"; yearsText = "10" }
                                CalculatorKind.LUMP_SUM -> { amountA = "200000"; rateText = "12"; yearsText = "10" }
                                CalculatorKind.FD -> { amountA = "500000"; rateText = "7.25"; yearsText = "5" }
                                CalculatorKind.RD -> { amountA = "5000"; rateText = "7.0"; yearsText = "5" }
                                CalculatorKind.COMPOUND -> { amountA = "100000"; rateText = "10"; yearsText = "5" }
                                CalculatorKind.CAGR -> { amountA = "100000"; amountB = "220000"; yearsText = "5" }
                                CalculatorKind.SWP -> { amountA = "2000000"; amountB = "15000"; rateText = "9"; yearsText = "15" }
                                CalculatorKind.GOAL -> { amountA = "1000000"; amountB = "100000"; rateText = "12"; inflationText = "6"; yearsText = "5" }
                                CalculatorKind.INFLATION -> { amountA = "500000"; rateText = "12"; inflationText = "6"; yearsText = "10" }
                                CalculatorKind.XIRR -> {}
                            }
                        },
                        label = { Text(kind.label) },
                        modifier = Modifier.testTag("calc_chip_${kind.name}")
                    )
                }
            }
        }

        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("${selectedCalc.label} Calculator (₹ INR)", style = MaterialTheme.typography.titleMedium)

                    if (selectedCalc == CalculatorKind.XIRR) {
                        Text(
                            "Enter negative amounts for investments (outflows) and positive amounts for redemptions/current value (inflows).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        xirrFlows.forEachIndexed { idx, cf ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${cf.dateIso}  •  ${InrFormatter.formatSigned(cf.amount)}", style = MoneySmallStyle)
                                IconButton(onClick = { if (xirrFlows.size > 2) xirrFlows.removeAt(idx) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove cashflow")
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newCfDate,
                                onValueChange = { newCfDate = it },
                                label = { Text("Date") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newCfAmount,
                                onValueChange = { newCfAmount = it },
                                label = { Text("Amount (+/- ₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val v = newCfAmount.toDoubleOrNull()
                                if (v != null && newCfDate.length == 10) {
                                    xirrFlows.add(CashFlowEntry(newCfDate, v))
                                    newCfAmount = ""
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Add Cash Flow")
                        }
                        val xirr = FinancialCalculators.calculateXirr(xirrFlows.toList())
                        HorizontalDivider()
                        MetricMiniTile(
                            label = "Annualized XIRR Return",
                            value = xirr?.let { InrFormatter.formatPercent(it, true) } ?: "Add valid +/- dated flows",
                            valueColor = if ((xirr ?: 0.0) >= 0) wealthColors.profit else wealthColors.loss
                        )
                    } else {
                        val aLabel = when (selectedCalc) {
                            CalculatorKind.SIP -> "Monthly SIP Amount (₹)"
                            CalculatorKind.RD -> "Monthly RD Deposit (₹)"
                            CalculatorKind.CAGR -> "Initial Investment (₹)"
                            CalculatorKind.SWP -> "Initial Corpus (₹)"
                            CalculatorKind.GOAL -> "Target Goal in Today's ₹"
                            else -> "Principal / Investment (₹)"
                        }
                        OutlinedTextField(
                            value = amountA,
                            onValueChange = { amountA = it },
                            label = { Text(aLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (selectedCalc in listOf(CalculatorKind.CAGR, CalculatorKind.SWP, CalculatorKind.GOAL)) {
                            val bLabel = when (selectedCalc) {
                                CalculatorKind.CAGR -> "Final Value (₹)"
                                CalculatorKind.SWP -> "Monthly Withdrawal (₹)"
                                else -> "Existing Savings Allocated (₹)"
                            }
                            OutlinedTextField(
                                value = amountB,
                                onValueChange = { amountB = it },
                                label = { Text(bLabel) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (selectedCalc != CalculatorKind.CAGR) {
                                OutlinedTextField(
                                    value = rateText,
                                    onValueChange = { rateText = it },
                                    label = { Text("Annual Rate %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = yearsText,
                                onValueChange = { yearsText = it },
                                label = { Text("Duration (Years)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (selectedCalc in listOf(CalculatorKind.GOAL, CalculatorKind.INFLATION)) {
                            OutlinedTextField(
                                value = inflationText,
                                onValueChange = { inflationText = it },
                                label = { Text("Expected Inflation %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (selectedCalc in listOf(CalculatorKind.FD, CalculatorKind.COMPOUND)) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(CompoundingFrequency.entries) { c ->
                                    FilterChip(
                                        selected = compounding == c,
                                        onClick = { compounding = c },
                                        label = { Text(c.displayName) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        val a = amountA.toDoubleOrNull() ?: 0.0
                        val b = amountB.toDoubleOrNull() ?: 0.0
                        val r = rateText.toDoubleOrNull() ?: 0.0
                        val inf = inflationText.toDoubleOrNull() ?: 6.0
                        val y = yearsText.toDoubleOrNull() ?: 1.0

                        when (selectedCalc) {
                            CalculatorKind.SIP -> {
                                val res = FinancialCalculators.calculateSip(a, r, y)
                                CalcSummaryGrid("Total Invested" to InrFormatter.format(res.totalInvested), "Est. Returns" to InrFormatter.format(res.estimatedReturns), "Est. Future Value" to InrFormatter.format(res.maturityValue))
                            }
                            CalculatorKind.LUMP_SUM -> {
                                val res = FinancialCalculators.calculateLumpSum(a, r, y)
                                CalcSummaryGrid("Principal" to InrFormatter.format(res.totalInvested), "Est. Wealth Gain" to InrFormatter.format(res.estimatedReturns), "Est. Future Value" to InrFormatter.format(res.maturityValue))
                            }
                            CalculatorKind.FD -> {
                                val res = FinancialCalculators.calculateFd(a, r, y, compounding)
                                CalcSummaryGrid("FD Principal" to InrFormatter.format(res.totalInvested), "Interest Earned" to InrFormatter.format(res.estimatedReturns), "Maturity Amount" to InrFormatter.format(res.maturityValue))
                            }
                            CalculatorKind.RD -> {
                                val res = FinancialCalculators.calculateRd(a, r, y)
                                CalcSummaryGrid("Total Deposited" to InrFormatter.format(res.totalInvested), "Interest Earned" to InrFormatter.format(res.estimatedReturns), "Maturity Value" to InrFormatter.format(res.maturityValue))
                            }
                            CalculatorKind.COMPOUND -> {
                                val res = FinancialCalculators.calculateCompoundInterest(a, r, y, compounding.periodsPerYear)
                                CalcSummaryGrid("Principal" to InrFormatter.format(res.totalInvested), "Compound Interest" to InrFormatter.format(res.estimatedReturns), "Total Amount" to InrFormatter.format(res.maturityValue))
                            }
                            CalculatorKind.CAGR -> {
                                val cagr = FinancialCalculators.calculateCagr(a, b, y)
                                MetricMiniTile(
                                    label = "Compounded Annual Growth Rate (CAGR)",
                                    value = InrFormatter.formatPercent(cagr, true),
                                    valueColor = if (cagr >= 0) wealthColors.profit else wealthColors.loss
                                )
                            }
                            CalculatorKind.SWP -> {
                                val res = FinancialCalculators.calculateSwp(a, b, r, y)
                                CalcSummaryGrid("Total Withdrawn" to InrFormatter.format(res.totalWithdrawn), "Remaining Balance" to InrFormatter.format(res.finalBalance), "Sustained" to "${res.monthsSustained} months")
                            }
                            CalculatorKind.GOAL -> {
                                val res = FinancialCalculators.calculateGoalPlan(a, b, y, r, inf)
                                CalcSummaryGrid(
                                    "Inflation-Adjusted Goal" to InrFormatter.format(res.inflationAdjustedGoal),
                                    "Required Monthly SIP" to InrFormatter.format(res.requiredMonthlySip),
                                    "Or Lump Sum Today" to InrFormatter.format(res.requiredLumpSumToday)
                                )
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = goalName,
                                    onValueChange = { goalName = it },
                                    label = { Text("Goal Title to Save") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val yr = (InrFormatter.currentYear().toLongOrNull() ?: 2026L) + y.toLong().coerceAtLeast(1L)
                                        onAddGoal(
                                            InvestmentGoal(
                                                name = goalName.ifBlank { "Wealth Goal" },
                                                targetAmount = a.coerceAtLeast(1000.0),
                                                currentAllocated = b.coerceAtLeast(0.0),
                                                targetYear = yr.coerceIn(2025L, 2100L),
                                                expectedReturn = r,
                                                inflationRate = inf
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Save to My Goals") }
                            }
                            CalculatorKind.INFLATION -> {
                                val res = FinancialCalculators.calculateInflationAdjusted(a, r, inf, y)
                                CalcSummaryGrid(
                                    "Nominal Future Value" to InrFormatter.format(res.nominalFutureValue),
                                    "Real Purchasing Power" to InrFormatter.format(res.realPurchasingPower),
                                    "Real Annual Return" to InrFormatter.formatPercent(res.realAnnualReturnPercent, true)
                                )
                            }
                            CalculatorKind.XIRR -> {}
                        }
                    }
                }
            }
        }

        item {
            ComplianceDisclaimerBanner("Calculator outputs are mathematical estimates for financial planning and education, not guaranteed returns.")
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun CalcSummaryGrid(
    first: Pair<String, String>,
    second: Pair<String, String>,
    third: Pair<String, String>
) {
    val wealthColors = LocalWealthColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricMiniTile(first.first, first.second, modifier = Modifier.weight(1f))
            MetricMiniTile(second.first, second.second, valueColor = wealthColors.profit, modifier = Modifier.weight(1f))
        }
        MetricMiniTile(third.first, third.second, valueColor = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ProjectionsPane(summary: PortfolioSummary) {
    val wealthColors = LocalWealthColors.current
    var startCorpusText by remember(summary.totalCurrentValue) {
        mutableStateOf(if (summary.totalCurrentValue > 0.0) summary.totalCurrentValue.toLong().toString() else "500000")
    }
    var monthlyAddText by remember(summary.activeMonthlySipTotal) {
        mutableStateOf(if (summary.activeMonthlySipTotal > 0.0) summary.activeMonthlySipTotal.toLong().toString() else "15000")
    }
    var consRate by remember { mutableStateOf("8") }
    var modRate by remember { mutableStateOf("12") }
    var optRate by remember { mutableStateOf("15") }

    val horizons = FinancialCalculators.calculateProjections(
        currentPortfolioValue = startCorpusText.toDoubleOrNull() ?: 0.0,
        monthlyAddition = monthlyAddText.toDoubleOrNull() ?: 0.0,
        conservativeRate = consRate.toDoubleOrNull() ?: 8.0,
        moderateRate = modRate.toDoubleOrNull() ?: 12.0,
        optimisticRate = optRate.toDoubleOrNull() ?: 15.0
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ComplianceDisclaimerBanner(
                "HYPOTHETICAL ESTIMATES ONLY — NOT GUARANTEED RETURNS. Projections illustrate compounding under assumed constant annual return scenarios."
            )
        }
        item {
            WealthCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Projection Inputs (₹ INR)", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startCorpusText,
                            onValueChange = { startCorpusText = it },
                            label = { Text("Current Corpus (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = monthlyAddText,
                            onValueChange = { monthlyAddText = it },
                            label = { Text("Monthly SIP (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = consRate,
                            onValueChange = { consRate = it },
                            label = { Text("Cons. %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = modRate,
                            onValueChange = { modRate = it },
                            label = { Text("Mod. %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = optRate,
                            onValueChange = { optRate = it },
                            label = { Text("Opt. %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        item {
            WealthCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("1Y to 20Y Scenario Comparison (Estimate)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    ProjectionComparisonChart(horizons = horizons)
                }
            }
        }
        items(horizons, key = { it.years }) { h ->
            WealthCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${h.years} Year${if (h.years > 1) "s" else ""} Horizon (Estimate)", style = MaterialTheme.typography.titleSmall)
                        Text("Capital: ${InrFormatter.formatCompact(h.totalInvested)}", style = MoneySmallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricMiniTile("Conservative (${consRate}%)", InrFormatter.formatCompact(h.conservativeValue), modifier = Modifier.weight(1f))
                        MetricMiniTile("Moderate (${modRate}%)", InrFormatter.formatCompact(h.moderateValue), valueColor = wealthColors.gold, modifier = Modifier.weight(1f))
                        MetricMiniTile("Optimistic (${optRate}%)", InrFormatter.formatCompact(h.optimisticValue), valueColor = wealthColors.profit, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun InvestmentReportsPane(
    summary: PortfolioSummary,
    investments: List<Investment>,
    transactions: List<com.example.data.model.InvestmentTransaction>,
    accounts: List<BankAccount>,
    savingsReport: MonthlySavingsReport?,
    onOpenSavingsReport: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current
    var selectedReport by remember { mutableStateOf(ReportType.COMPLETE) }
    val reportData = remember(selectedReport, summary, investments, transactions, accounts) {
        ReportExporter.buildReportData(selectedReport, summary, investments, transactions, accounts)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (savingsReport != null) {
            item {
                WealthCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Savings,
                                    contentDescription = null,
                                    tint = wealthColors.gold
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "માસિક બચત રિપોર્ટ (Monthly Savings)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${savingsReport.monthLabel} • હાથ પર વધેલા પૈસા: ${InrFormatter.formatSigned(savingsReport.cashInHandAfterInvestments)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Button(
                                onClick = onOpenSavingsReport,
                                modifier = Modifier.testTag("tools_open_savings_report_btn")
                            ) {
                                Text("Open")
                            }
                        }
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ReportType.entries) { rt ->
                    FilterChip(
                        selected = selectedReport == rt,
                        onClick = { selectedReport = rt },
                        label = { Text(rt.title.removeSuffix(" Report")) }
                    )
                }
            }
        }
        item {
            WealthCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(reportData.title, style = MaterialTheme.typography.titleMedium)
                    Text(reportData.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                try {
                                    val file = ReportExporter.exportToPdf(context, reportData)
                                    ReportExporter.shareFile(context, file, "application/pdf", "Export ${reportData.title} (PDF)")
                                    onShowMessage("PDF generated: ${file.name}")
                                } catch (e: Exception) {
                                    onShowMessage("PDF export failed: ${e.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_inv_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                try {
                                    val file = ReportExporter.exportToExcelXlsx(context, reportData)
                                    ReportExporter.shareFile(
                                        context,
                                        file,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "Export ${reportData.title} (Excel)"
                                    )
                                    onShowMessage("Excel generated: ${file.name}")
                                } catch (e: Exception) {
                                    onShowMessage("Excel export failed: ${e.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_inv_excel_btn")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Excel")
                        }
                    }
                    HorizontalDivider()
                    reportData.summaryMetrics.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { (k, v) ->
                                MetricMiniTile(k, v, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        item { SectionHeader(title = "Report Preview (${reportData.rows.size} rows)") }
        if (reportData.rows.isEmpty()) {
            item {
                WealthCard {
                    Text(
                        "No entries available yet for this report.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(reportData.rows.take(20)) { row ->
                WealthCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(row.firstOrNull().orEmpty(), style = MaterialTheme.typography.titleSmall)
                        val detailLine = reportData.headers.drop(1).zip(row.drop(1)).joinToString(" • ") { (h, v) -> "$h: $v" }
                        Text(detailLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
internal fun AddGoalDialog(
    onDismiss: () -> Unit,
    onSave: (InvestmentGoal) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("1000000") }
    var allocated by remember { mutableStateOf("0") }
    var year by remember { mutableStateOf("2030") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Wealth Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name (e.g. ₹10 Lakh Fund)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = allocated, onValueChange = { allocated = it }, label = { Text("Saved So Far (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = year, onValueChange = { year = it }, label = { Text("Target Year") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val t = target.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && t > 0.0) {
                        onSave(
                            InvestmentGoal(
                                name = name.trim(),
                                targetAmount = t,
                                currentAllocated = allocated.toDoubleOrNull() ?: 0.0,
                                targetYear = year.toLongOrNull()?.coerceIn(2025L, 2100L) ?: 2030L
                            )
                        )
                    }
                },
                enabled = name.isNotBlank()
            ) { Text("Save Goal") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
