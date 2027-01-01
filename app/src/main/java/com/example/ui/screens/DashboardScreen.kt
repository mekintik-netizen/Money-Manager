package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.EventAvailable
import com.example.R
import com.example.data.model.AccountType
import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.AttendanceRecord
import com.example.data.model.BankAccount
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentTransaction
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PendingSalaryApproval
import com.example.data.model.PortfolioSummary
import com.example.data.model.SalaryBreakdown
import com.example.domain.AlertUrgency
import com.example.domain.AttendanceCalculator
import com.example.domain.InrFormatter
import com.example.domain.UpcomingDueAlert
import com.example.ui.components.AssetAllocationDonutChart
import com.example.ui.components.EmptyPortfolioBanner
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.PortfolioGrowthChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.GoldBrushed
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle

@Composable
fun DashboardScreen(
    userDisplayName: String,
    summary: PortfolioSummary,
    investments: List<Investment>,
    transactions: List<InvestmentTransaction>,
    accounts: List<BankAccount>,
    attendanceSummary: AttendanceMonthlySummary? = null,
    salaryBreakdown: SalaryBreakdown? = null,
    todayAttendance: AttendanceRecord? = null,
    expenseSummary: ExpenseMonthlySummary? = null,
    savingsReport: MonthlySavingsReport? = null,
    pendingSalaryApproval: PendingSalaryApproval? = null,
    upcomingDueAlerts: List<UpcomingDueAlert> = emptyList(),
    onAddAccount: (String, AccountType, String, Double) -> Unit,
    onUpdateAccountBalance: (String, Double) -> Unit,
    onOpenPortfolioCategory: (InvestmentCategory) -> Unit,
    onOpenAddInvestment: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenAttendance: () -> Unit = {},
    onOpenExpenses: () -> Unit = {},
    onOpenSavingsReport: () -> Unit = {},
    onOpenApproveSalary: () -> Unit = {},
    onOpenAddIncome: () -> Unit = {},
    onOpenTools: () -> Unit = {},
    onOpenAiAdvisor: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var showAddAccountDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<BankAccount?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Brand Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MY MONEY MANAGER",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = wealthColors.gold
                    )
                    Text(
                        text = "Namaste, ${userDisplayName.substringBefore(" ").ifBlank { "Investor" }}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val hasUrgentDue = upcomingDueAlerts.any { it.shouldNotifyNow }
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    IconButton(
                        onClick = onOpenTools,
                        modifier = Modifier.testTag("dashboard_tools_btn")
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = Icons.Outlined.Calculate,
                                contentDescription = "Tools, Calculators & Alerts",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            if (hasUrgentDue) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(wealthColors.loss, CircleShape)
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenAiAdvisor,
                        modifier = Modifier.testTag("dashboard_ai_advisor_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "AI Wealth Advisor",
                            tint = wealthColors.gold
                        )
                    }
                    IconButton(
                        onClick = onOpenAddInvestment,
                        modifier = Modifier.testTag("dashboard_add_investment_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Add Investment",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Logout,
                            contentDescription = "Sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Hero Net Worth Card
        item {
            HeroPortfolioCard(summary = summary)
        }

        // 1st-of-Month Salary Approval Banner (Approve -> Auto-Credit to Bank Balance)
        if (pendingSalaryApproval != null) {
            item {
                SalaryApprovalBannerCard(
                    pending = pendingSalaryApproval,
                    onApproveClick = onOpenApproveSalary
                )
            }
        }

        // 3-Day Advance Upcoming SIP, FD Interest Payout & EMI Alert Banner
        val urgentUpcoming = upcomingDueAlerts.filter { it.shouldNotifyNow }
        if (urgentUpcoming.isNotEmpty()) {
            item {
                val firstAlert = urgentUpcoming.first()
                val urgentColor = if (firstAlert.urgency == AlertUrgency.OVERDUE || firstAlert.urgency == AlertUrgency.DUE_TODAY) {
                    wealthColors.loss
                } else {
                    wealthColors.gold
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = urgentColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, urgentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenReminders)
                        .testTag("dashboard_3day_due_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = "Upcoming SIP, FD or EMI due alert",
                            tint = urgentColor,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (urgentUpcoming.size == 1) {
                                    "${firstAlert.countdownLabel}: ${firstAlert.title}"
                                } else {
                                    "${urgentUpcoming.size} Upcoming SIP, FD & EMI Alerts (≤ 3 Days)"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${firstAlert.reminderType.displayName} • Due ${firstAlert.dueDate}" +
                                    if (firstAlert.amount > 0.0) " • ${InrFormatter.format(firstAlert.amount)}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = onOpenReminders) {
                            Text("Review")
                        }
                    }
                }
            }
        }

        // Monthly Savings & Bank Balance Report Card (બેંક બેલેન્સ અને માસિક બચત)
        if (savingsReport != null) {
            item {
                val netFlow = savingsReport.cashInHandAfterInvestments
                val isSurplus = netFlow >= 0.0
                val statusColor = when {
                    savingsReport.totalIncome <= 0.0 && savingsReport.totalExpenses <= 0.0 && savingsReport.monthlyInvestmentsOutflow <= 0.0 -> MaterialTheme.colorScheme.primary
                    !isSurplus -> wealthColors.loss
                    else -> wealthColors.profit
                }
                val badgeText = when {
                    savingsReport.totalIncome <= 0.0 && savingsReport.totalExpenses <= 0.0 && savingsReport.monthlyInvestmentsOutflow <= 0.0 -> "Open Report"
                    else -> "Flow ${InrFormatter.formatSigned(netFlow)}"
                }

                WealthCard(
                    modifier = Modifier
                        .clickable(onClick = onOpenSavingsReport)
                        .testTag("dashboard_savings_report_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Savings,
                                    contentDescription = "Monthly Savings Report",
                                    tint = wealthColors.gold,
                                    modifier = Modifier.size(21.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "માસિક બચત • Bank Cash-Flow",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${savingsReport.monthLabel} • Expenses & SIP from Bank Balance",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                label = "બેંક બેલેન્સ",
                                value = InrFormatter.formatCompact(savingsReport.totalLiquidAccountBalance),
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "બેંક ખર્ચ",
                                value = InrFormatter.formatCompact(savingsReport.totalExpenses),
                                valueColor = wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "બેંક SIP",
                                value = InrFormatter.formatCompact(savingsReport.monthlyInvestmentsOutflow),
                                valueColor = wealthColors.gold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Daily Expenses & Budget Snapshot (રોજિંદા ખર્ચ)
        if (expenseSummary != null) {
            item {
                val budgetLimit = expenseSummary.overallBudgetLimit
                val usedPct = expenseSummary.overallBudgetUsedPercent ?: 0.0
                val remaining = expenseSummary.remainingBudget
                val hasBudget = budgetLimit != null && budgetLimit > 0.0
                val isOverBudget = hasBudget && (remaining != null && remaining < 0.0)
                val budgetStatusColor = when {
                    isOverBudget -> wealthColors.loss
                    hasBudget && usedPct >= 75.0 -> wealthColors.warning
                    hasBudget -> wealthColors.profit
                    else -> MaterialTheme.colorScheme.primary
                }
                val badgeText = when {
                    isOverBudget -> "Overspent"
                    hasBudget -> "${usedPct.toInt()}% used"
                    expenseSummary.transactionCount > 0 -> "${expenseSummary.transactionCount} entries"
                    else -> "Log Expense"
                }

                WealthCard(
                    modifier = Modifier
                        .clickable(onClick = onOpenExpenses)
                        .testTag("dashboard_expenses_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.ReceiptLong,
                                    contentDescription = "Daily Expenses",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Daily Expenses • રોજિંદા ખર્ચ",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = AttendanceCalculator.formatMonthLabel(expenseSummary.yearMonth),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = budgetStatusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = budgetStatusColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (hasBudget) {
                            LinearProgressIndicator(
                                progress = { (usedPct / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = budgetStatusColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                label = "Today",
                                value = InrFormatter.format(expenseSummary.todayTotal),
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "This Month",
                                value = InrFormatter.format(expenseSummary.monthTotal),
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = if (hasBudget && remaining != null) {
                                    if (remaining >= 0.0) "Remaining" else "Over By"
                                } else {
                                    "Daily Avg"
                                },
                                value = if (hasBudget && remaining != null) {
                                    InrFormatter.format(kotlin.math.abs(remaining))
                                } else {
                                    InrFormatter.format(expenseSummary.dailyAverage)
                                },
                                valueColor = if (hasBudget) budgetStatusColor else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Personal Job Attendance & Payable Salary Snapshot (Module 22 Integration)
        if (attendanceSummary != null && salaryBreakdown != null) {
            item {
                WealthCard(
                    modifier = Modifier
                        .clickable(onClick = onOpenAttendance)
                        .testTag("dashboard_attendance_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.EventAvailable,
                                    contentDescription = "Job Attendance",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Job Attendance & Salary",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = AttendanceCalculator.formatMonthLabel(attendanceSummary.yearMonth),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            val statusColor = todayAttendance?.let { attendanceStatusColor(it.statusEnum) }
                                ?: MaterialTheme.colorScheme.onSurfaceVariant
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = todayAttendance?.statusEnum?.displayName ?: "Mark Today",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                label = "Payable Salary",
                                value = InrFormatter.format(salaryBreakdown.finalPayableSalary),
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "Attendance",
                                value = InrFormatter.formatPercent(attendanceSummary.attendancePercent),
                                valueColor = wealthColors.profit,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "P / A / HD",
                                value = "${attendanceSummary.presentDays}/${attendanceSummary.absentDays}/${attendanceSummary.halfDays}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Realized vs Unrealized, Income, Monthly & Yearly Strip
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricMiniTile(
                            label = "Unrealized P&L",
                            value = InrFormatter.formatSigned(summary.unrealizedProfit),
                            valueColor = if (summary.unrealizedProfit >= 0) wealthColors.profit else wealthColors.loss,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = "Realized Profit",
                            value = InrFormatter.formatSigned(summary.realizedProfit),
                            valueColor = if (summary.realizedProfit >= 0) wealthColors.profit else wealthColors.loss,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricMiniTile(
                            label = "Div / Int / Rent",
                            value = InrFormatter.format(summary.totalIncomeReceived),
                            valueColor = wealthColors.gold,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = "Fees & Taxes",
                            value = InrFormatter.format(summary.totalFeesAndTaxes),
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricMiniTile(
                            label = "Monthly Invested",
                            value = InrFormatter.format(summary.monthlyInvestmentCurrentMonth),
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = "Yearly Invested",
                            value = InrFormatter.format(summary.yearlyInvestmentCurrentYear),
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = "Active SIP/mo",
                            value = InrFormatter.formatCompact(summary.activeMonthlySipTotal),
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Linked Bank / Cash Accounts (Rule N.2, N.3, N.4)
        item {
            SectionHeader(
                title = "Bank & Cash Accounts",
                subtitle = "Total Liquidity: ${InrFormatter.format(summary.totalBankCashBalance)} • Expenses & SIP deduct here",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(
                            onClick = onOpenAddIncome,
                            modifier = Modifier.testTag("dashboard_add_deposit_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Deposit")
                        }
                        TextButton(
                            onClick = { showAddAccountDialog = true },
                            modifier = Modifier.testTag("add_account_button")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("Account")
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            if (accounts.isEmpty()) {
                WealthCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddAccountDialog = true }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.AccountBalance,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Link a Bank or Cash Account", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Deduct investment buys & credit sale/dividend proceeds accurately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(accounts, key = { it.id }) { acct ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .width(176.dp)
                                .clickable { editingAccount = acct }
                                .testTag("account_card_${acct.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = acct.typeEnum.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = wealthColors.gold
                                )
                                Text(
                                    text = acct.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = InrFormatter.format(acct.balance),
                                    style = MoneyMetricStyle,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smart Reminders & Upcoming SIP / FD Payout / EMI Alerts Strip
        if (upcomingDueAlerts.isNotEmpty() || summary.smartAlerts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Upcoming SIP, FD & EMI Alerts",
                    subtitle = if (upcomingDueAlerts.isNotEmpty()) {
                        "${upcomingDueAlerts.size} scheduled reminders • 3-day advance alerts active"
                    } else {
                        "${summary.smartAlerts.size} SIP, maturity & goal reminders"
                    },
                    trailing = {
                        TextButton(onClick = onOpenReminders) {
                            Text("Manage")
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (upcomingDueAlerts.isNotEmpty()) {
                        upcomingDueAlerts.take(3).forEach { alert ->
                            val isUrgent = alert.shouldNotifyNow
                            val badgeColor = when {
                                alert.urgency == AlertUrgency.OVERDUE || alert.urgency == AlertUrgency.DUE_TODAY -> wealthColors.loss
                                alert.isInterestInflow -> wealthColors.profit
                                isUrgent -> wealthColors.gold
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isUrgent) badgeColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isUrgent) badgeColor.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenReminders)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NotificationsActive,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${alert.title} • ${alert.countdownLabel}",
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = alert.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (alert.amount > 0.0) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = InrFormatter.formatCompact(alert.amount),
                                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        summary.smartAlerts.take(3).forEach { alert ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (alert.urgent) {
                                    wealthColors.loss.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (alert.urgent) wealthColors.loss.copy(alpha = 0.35f)
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenReminders)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (alert.urgent) wealthColors.loss else wealthColors.warning,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alert.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = alert.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (alert.amount > 0.0) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = InrFormatter.formatCompact(alert.amount),
                                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Asset Allocation Donut
        item {
            SectionHeader(
                title = "Asset Allocation",
                subtitle = "Distribution across investment categories"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Box(modifier = Modifier.padding(16.dp)) {
                    AssetAllocationDonutChart(
                        categories = summary.categoryBreakdown,
                        totalValue = summary.totalCurrentValue
                    )
                }
            }
        }

        // Investment Growth Chart
        item {
            SectionHeader(
                title = "Investment Growth",
                subtitle = "Invested principal vs estimated portfolio trajectory"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Box(modifier = Modifier.padding(16.dp)) {
                    PortfolioGrowthChart(points = summary.growthSeries)
                }
            }
        }

        // Category-wise Breakdown Cards
        item {
            SectionHeader(
                title = "Category-Wise Investment",
                subtitle = "Tap any category to filter holdings"
            )
        }
        if (summary.categoryBreakdown.isEmpty()) {
            item {
                EmptyPortfolioBanner(
                    title = "Start Your INR Portfolio",
                    description = "Track Mutual Funds & SIP, NSE/BSE Stocks, Gold & Silver, FD/RD, PPF/EPF/NPS, Bonds, and Real Estate in one secure dashboard.",
                    action = {
                        Button(
                            onClick = onOpenAddInvestment,
                            modifier = Modifier.testTag("empty_add_investment_btn")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add First Investment")
                        }
                    }
                )
            }
        } else {
            items(summary.categoryBreakdown, key = { it.category.name }) { cat ->
                WealthCard(
                    modifier = Modifier.clickable { onOpenPortfolioCategory(cat.category) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(categoryColor(cat.category).copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIcon(cat.category),
                                contentDescription = null,
                                tint = categoryColor(cat.category),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${cat.count} holding${if (cat.count > 1) "s" else ""} • ${InrFormatter.formatPercent(cat.allocationPercent)} weight",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = InrFormatter.format(cat.currentValue),
                                style = MoneyMetricStyle
                            )
                            Text(
                                text = "${InrFormatter.formatSigned(cat.unrealizedProfit)} (${InrFormatter.formatPercent(cat.unrealizedPercent, true)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (cat.unrealizedProfit >= 0) wealthColors.profit else wealthColors.loss
                            )
                        }
                    }
                }
            }
        }

        // Recent Investment & Audit History
        item {
            SectionHeader(
                title = "Recent Investment History",
                subtitle = "Immutable audit trail of purchases, SIPs, sales & valuations"
            )
        }
        if (transactions.isEmpty()) {
            item {
                WealthCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "No investment transactions logged yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(transactions.take(6), key = { it.id }) { tx ->
                WealthCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx.investmentName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${tx.txTypeEnum.displayName} • ${tx.txDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (tx.notes.isNotBlank()) {
                                Text(
                                    text = tx.notes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = InrFormatter.format(tx.amount),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAddAccountDialog) {
        AddAccountDialog(
            onDismiss = { showAddAccountDialog = false },
            onSave = { name, type, bank, bal ->
                onAddAccount(name, type, bank, bal)
                showAddAccountDialog = false
            }
        )
    }

    editingAccount?.let { acct ->
        EditAccountBalanceDialog(
            account = acct,
            onDismiss = { editingAccount = null },
            onSave = { newBal ->
                onUpdateAccountBalance(acct.id, newBal)
                editingAccount = null
            }
        )
    }
}

@Composable
private fun HeroPortfolioCard(summary: PortfolioSummary) {
    val wealthColors = LocalWealthColors.current
    val gainColor = if (summary.unrealizedProfit >= 0) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(EmeraldDeep)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_wealth_hero_1795796631825),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.35f,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            EmeraldDeep.copy(alpha = 0.92f),
                            EmeraldDeep.copy(alpha = 0.72f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CURRENT PORTFOLIO VALUE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = GoldHighlight
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GoldBrushed.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = summary.portfolioXirrPercent?.let { "XIRR ${InrFormatter.formatPercent(it, true)}" } ?: "XIRR —",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = GoldHighlight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = InrFormatter.format(summary.totalCurrentValue, showDecimals = false),
                style = MoneyDisplayStyle,
                color = Color.White
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Invested Principal",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = InrFormatter.format(summary.totalInvestedPrincipal),
                        style = MoneyMetricStyle,
                        color = Color.White
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Total P&L (Net)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "${InrFormatter.formatSigned(summary.netProfitLoss)} (${InrFormatter.formatPercent(summary.netProfitLossPercent, true)})",
                        style = MoneyMetricStyle,
                        color = gainColor
                    )
                }
            }
        }
    }
}

@Composable
fun AddAccountDialog(
    onDismiss: () -> Unit,
    onSave: (String, AccountType, String, Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var bankName by remember { mutableStateOf("") }
    var balanceText by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(AccountType.BANK) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Bank / Cash Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Name (e.g. HDFC Savings)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("Bank / Institution") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it },
                    label = { Text("Current Balance (₹ INR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AccountType.entries) { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = balanceText.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank()) onSave(name, selectedType, bankName, bal)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_account_btn")
            ) { Text("Save Account") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditAccountBalanceDialog(
    account: BankAccount,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    var balanceText by remember { mutableStateOf(account.balance.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update ${account.name}") },
        text = {
            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = it },
                label = { Text("Balance (₹ INR)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val bal = balanceText.toDoubleOrNull() ?: account.balance
                    onSave(bal)
                }
            ) { Text("Update") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
