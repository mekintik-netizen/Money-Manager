package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.MonthlyCashflowTrendPoint
import com.example.data.model.MonthlyIncome
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PendingSalaryApproval
import com.example.domain.BankStatementCalculator
import com.example.domain.BankStatementPdfGenerator
import com.example.domain.InrFormatter
import com.example.domain.MonthlyBankStatement
import com.example.domain.ReportExporter
import com.example.domain.SavingsReportCalculator
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.GoldBrushed
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle
import kotlin.math.max

@Composable
fun SavingsReportScreen(
    report: MonthlySavingsReport,
    accounts: List<BankAccount>,
    onShiftMonth: (Int) -> Unit,
    onAddIncome: (MonthlyIncome, BankAccount?) -> Unit,
    onUpdateIncome: (MonthlyIncome, MonthlyIncome) -> Unit,
    onDeleteIncome: (MonthlyIncome) -> Unit,
    onApproveSalaryToBank: (String, String, Double, BankAccount, String) -> Unit = { _, _, _, _, _ -> },
    onQuickAddAccount: (() -> Unit)? = null,
    onOpenAttendance: () -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenAiAdvisor: () -> Unit,
    onNavigateBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    bankStatement: MonthlyBankStatement? = null,
    accountHolderName: String = "",
    onOpenSalarySlip: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current
    var deductInvestments by remember { mutableStateOf(true) }
    var showAddIncomeDialog by remember { mutableStateOf(false) }
    var showApproveSalaryDialog by remember { mutableStateOf(false) }
    var editingIncome by remember { mutableStateOf<MonthlyIncome?>(null) }

    val primaryNetBankFlow = if (deductInvestments) {
        report.cashInHandAfterInvestments
    } else {
        report.netSavingsBeforeInvestments
    }
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("savings_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    Column {
                        Text(
                            text = "માસિક બચત અને બેંક હિસાબ",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.gold
                        )
                        Text(
                            text = "Bank Balance & Savings Report",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onOpenAiAdvisor,
                    modifier = Modifier.testTag("savings_ai_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "Ask AI Advisor",
                        tint = wealthColors.gold
                    )
                }
            }
        }

        // Month Switcher Pill
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onShiftMonth(-1) },
                        modifier = Modifier.testTag("savings_prev_month_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous Month")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = report.monthLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Bank Deposits − Bank Expenses − Bank SIP",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onShiftMonth(1) },
                        modifier = Modifier.testTag("savings_next_month_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next Month")
                    }
                }
            }
        }

        // Hero Bank Balance & Monthly Flow Card
        item {
            HeroBankCashInHandCard(
                report = report,
                primaryNetBankFlow = primaryNetBankFlow
            )
        }

        // 1st-of-Month Salary Approval CTA (when Attendance salary is configured & not yet credited for this month)
        if (report.attendanceSalaryConfigured && !report.salaryApprovedForMonth && report.attendancePayableSalary > 0.0) {
            item {
                SalaryApprovalBannerCard(
                    pending = PendingSalaryApproval(
                        yearMonth = report.yearMonth,
                        monthLabel = report.monthLabel,
                        payableSalary = report.attendancePayableSalary,
                        isFirstOfMonth = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH) == 1
                    ),
                    onApproveClick = { showApproveSalaryDialog = true }
                )
            }
        }

        // Interactive Toggle: Include Monthly SIP / Investments in Net Bank Flow
        item {
            WealthCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Include SIP & Investments in Net Flow",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (deductInvestments) {
                                "Bank Deposits − Daily Expenses − Monthly SIP/Investments"
                            } else {
                                "Bank Deposits − Daily Expenses only (SIP shown separately)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = deductInvestments,
                        onCheckedChange = { deductInvestments = it },
                        modifier = Modifier.testTag("savings_deduct_sip_switch")
                    )
                }
            }
        }

        // Step-by-Step Bank Cash-Flow Waterfall Reconciliation
        item {
            SectionHeader(
                title = "Bank Cash-Flow Statement (બેંક હિસાબ)",
                subtitle = "Expenses & SIP deduct strictly from Bank Balance, never from Salary"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WaterfallRow(
                        label = "Approved Salary Credited to Bank",
                        amount = "+${InrFormatter.format(report.approvedSalaryCreditedToBank, true)}",
                        amountColor = wealthColors.profit
                    )
                    WaterfallRow(
                        label = "Other Bank Deposits & Payouts",
                        amount = "+${InrFormatter.format(report.otherBankDepositsTotal, true)}",
                        amountColor = wealthColors.profit
                    )
                    WaterfallRow(
                        label = "Total Bank Credits (${report.monthLabel})",
                        amount = "+${InrFormatter.format(report.totalIncome, true)}",
                        amountColor = wealthColors.profit,
                        bold = true
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    WaterfallRow(
                        label = "Less: Daily Expenses from Bank (${report.expenseCount} entries)",
                        amount = "-${InrFormatter.format(report.totalExpenses, true)}",
                        amountColor = wealthColors.loss
                    )
                    WaterfallRow(
                        label = if (deductInvestments) {
                            "Less: SIP & New Investments from Bank"
                        } else {
                            "SIP & Investments from Bank (Tracked Separately)"
                        },
                        amount = "-${InrFormatter.format(report.monthlyInvestmentsOutflow, true)}",
                        amountColor = MaterialTheme.colorScheme.primary
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Monthly Net Bank Flow Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                (if (primaryNetBankFlow >= 0) wealthColors.profit else wealthColors.loss).copy(alpha = 0.10f)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "માસિક નેટ બેંક બચત (Monthly Net Flow)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (primaryNetBankFlow >= 0) "Net surplus added to Bank this month" else "Net drawn from existing Bank balance",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = InrFormatter.formatSigned(primaryNetBankFlow, true),
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = if (primaryNetBankFlow >= 0) wealthColors.profit else wealthColors.loss
                        )
                    }

                    // Live Bank & Cash Balance Summary Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = wealthColors.gold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Live Bank & Cash Balance (હાથ પર વધેલા પૈસા)",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = InrFormatter.format(report.totalLiquidAccountBalance),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Chronological Month-End Bank Statement Passbook (Opening -> Credits/Debits -> Running Balance -> Closing)
        if (bankStatement != null) {
            item {
                SectionHeader(
                    title = "Month-End Bank Statement (પાસબુક)",
                    subtitle = "તારીખ મુજબ આવક સામે ખર્ચ અને ચાલુ બેલેન્સ (Running Balance)"
                )
                Spacer(Modifier.height(8.dp))
                BankStatementPassbookCard(
                    statement = bankStatement,
                    accountHolderName = accountHolderName,
                    onExportPdf = {
                        runCatching {
                            val pdf = BankStatementPdfGenerator.generateStatementPdf(
                                context = context,
                                statement = bankStatement,
                                accountHolderName = accountHolderName
                            )
                            BankStatementPdfGenerator.shareStatementPdf(
                                context = context,
                                pdfFile = pdf,
                                chooserTitle = "Share Bank Statement PDF"
                            )
                        }.onFailure {
                            onShowMessage("Statement PDF failed: ${it.localizedMessage}")
                        }
                    },
                    onPrint = {
                        runCatching {
                            val pdf = BankStatementPdfGenerator.generateStatementPdf(
                                context = context,
                                statement = bankStatement,
                                accountHolderName = accountHolderName
                            )
                            BankStatementPdfGenerator.printStatementPdf(
                                context = context,
                                pdfFile = pdf,
                                jobName = "Bank_Statement_${bankStatement.yearMonth}"
                            )
                        }.onFailure {
                            onShowMessage("Print failed: ${it.localizedMessage}")
                        }
                    },
                    onExportExcel = {
                        runCatching {
                            val table = BankStatementCalculator.buildReportTable(bankStatement)
                            val xlsx = ReportExporter.exportToExcelXlsx(context, table)
                            ReportExporter.shareFile(
                                context = context,
                                file = xlsx,
                                mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                chooserTitle = "Share Bank Statement Excel"
                            )
                        }.onFailure {
                            onShowMessage("Statement Excel failed: ${it.localizedMessage}")
                        }
                    }
                )
            }
        }

        // Separate Non-Deducted Attendance Salary Reference Card
        item {
            SectionHeader(
                title = "Job Attendance Salary (માત્ર હાજરી રેકોર્ડ)",
                subtitle = "ખર્ચ અને SIP પગારમાંથી કપાતા નથી — મંજૂર કરો ત્યારે જ બેંકમાં ઉમેરાય"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAttendance),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EventAvailable,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("Payable Salary (${report.monthLabel})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (report.attendanceSalaryConfigured) {
                                        "Reference only • Never reduced by expenses or SIP"
                                    } else {
                                        "Tap to configure monthly/daily salary in Attendance tab"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = InrFormatter.format(report.attendancePayableSalary),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (report.salaryApprovedForMonth) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = wealthColors.profit.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = wealthColors.profit,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${report.monthLabel} Salary Approved & Added to Bank Balance ✓",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = wealthColors.profit
                                )
                            }
                        }
                    } else if (report.attendanceSalaryConfigured && report.attendancePayableSalary > 0.0) {
                        OutlinedButton(
                            onClick = { showApproveSalaryDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_approve_salary_btn")
                        ) {
                            Icon(Icons.Outlined.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Approve ${report.monthLabel} Salary → Add to Bank")
                        }
                    }
                    if (onOpenSalarySlip != null) {
                        OutlinedButton(
                            onClick = onOpenSalarySlip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_open_salary_slip_btn")
                        ) {
                            Icon(Icons.Outlined.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ઓફિશિયલ સેલરી સ્લીપ (Salary Slip PDF)")
                        }
                    }
                }
            }
        }

        // Bank Deposits & Other Income Ledger
        item {
            SectionHeader(
                title = "Bank Deposits & Other Income (બેંક ડિપોઝિટ)",
                subtitle = "Approved Salary + Other Income credited directly to Bank Balance",
                trailing = {
                    TextButton(
                        onClick = { showAddIncomeDialog = true },
                        modifier = Modifier.testTag("add_income_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("બેંક ડિપોઝિટ")
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (report.portfolioCashIncome > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(wealthColors.gold.copy(alpha = 0.15f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.TrendingUp,
                                        contentDescription = null,
                                        tint = wealthColors.gold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Investment Payouts (વ્યાજ / ભાડું / ડિવિડન્ડ)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Dividends, FD/Bond interest & rental payouts",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "+${InrFormatter.format(report.portfolioCashIncome)}",
                                style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                color = wealthColors.profit
                            )
                        }
                        if (report.customIncomesInMonth.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    if (report.customIncomesInMonth.isEmpty() && report.portfolioCashIncome <= 0.0) {
                        Text(
                            text = "No bank deposits or approved salary recorded in ${report.monthLabel} yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showAddIncomeDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Bank Deposit / Other Income (અન્ય આવક)")
                        }
                    } else {
                        report.customIncomesInMonth.forEachIndexed { idx, inc ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                            val linkedAcctName = accountsById[inc.linkedAccountId]?.name
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { editingIncome = inc }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(wealthColors.profit.copy(alpha = 0.12f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (inc.isApprovedSalaryDoc()) Icons.Outlined.AccountBalance else Icons.Outlined.Payments,
                                            contentDescription = null,
                                            tint = wealthColors.profit,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = inc.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(inc.sourceDisplayLabel)
                                                append(" • ")
                                                append(inc.incomeDate)
                                                if (inc.creditedToAccount) {
                                                    append(" • ")
                                                    append(linkedAcctName ?: "Bank Deposit ✓")
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "+${InrFormatter.format(inc.amount)}",
                                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                    color = wealthColors.profit
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6-Month Bank Cash-Flow Trend Chart
        item {
            SectionHeader(
                title = "6-Month Bank Cash-Flow Trend",
                subtitle = "Bank Deposits vs. Bank Expenses & Net Bank Flow"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Box(modifier = Modifier.padding(16.dp)) {
                    SixMonthCashflowTrendChart(
                        points = report.sixMonthTrend,
                        deductInvestments = deductInvestments
                    )
                }
            }
        }

        // Top Expense Drains for Selected Month
        item {
            SectionHeader(
                title = "Top Expense Drains (બેંકમાંથી મુખ્ય ખર્ચ)",
                subtitle = "Where your Bank Balance went in ${report.monthLabel}",
                trailing = {
                    TextButton(onClick = onOpenExpenses) {
                        Text("Open Expenses")
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (report.topExpenseCategories.isEmpty()) {
                        Text(
                            text = "No daily expenses recorded in ${report.monthLabel} yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        report.topExpenseCategories.take(5).forEach { cat ->
                            val catColor = expenseCategoryColor(cat.category)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${cat.category.displayName} (${cat.category.gujaratiLabel})",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${InrFormatter.format(cat.spentAmount)} (${InrFormatter.formatPercent(cat.sharePercent)})",
                                        style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (cat.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = catColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Export PDF & Excel Statement Card
        item {
            SectionHeader(
                title = "Download Bank & Savings Statement",
                subtitle = "Export complete Bank Deposits, Bank Expenses & SIP report"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Savings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Month-End Bank Statement — ${report.monthLabel}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Includes approved salary, bank deposits, bank expenses, SIP debits & live bank balance",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val table = SavingsReportCalculator.buildSavingsStatementReport(report, deductInvestments)
                                    val pdf = ReportExporter.exportToPdf(context, table)
                                    ReportExporter.shareFile(context, pdf, "application/pdf", "Share Monthly Bank Savings PDF")
                                }.onFailure {
                                    onShowMessage("PDF export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_savings_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val table = SavingsReportCalculator.buildSavingsStatementReport(report, deductInvestments)
                                    val xlsx = ReportExporter.exportToExcelXlsx(context, table)
                                    ReportExporter.shareFile(
                                        context,
                                        xlsx,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "Share Monthly Bank Savings Excel"
                                    )
                                }.onFailure {
                                    onShowMessage("Excel export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_savings_xlsx_btn")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Excel")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(28.dp)) }
    }

    if (showApproveSalaryDialog) {
        ApproveSalaryToBankDialog(
            yearMonth = report.yearMonth,
            monthLabel = report.monthLabel,
            defaultAmount = report.attendancePayableSalary,
            accounts = accounts,
            grossSalaryAmount = report.attendanceGrossSalary,
            totalSalaryAdvance = report.salaryAdvanceTotal,
            advanceCount = report.salaryAdvanceCount,
            onDismiss = { showApproveSalaryDialog = false },
            onConfirmApprove = { amt, acct, notes ->
                onApproveSalaryToBank(report.yearMonth, report.monthLabel, amt, acct, notes)
                showApproveSalaryDialog = false
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    if (showAddIncomeDialog) {
        AddEditIncomeDialog(
            defaultYearMonth = report.yearMonth,
            accounts = accounts,
            onDismiss = { showAddIncomeDialog = false },
            onSave = { income, acct ->
                onAddIncome(income, acct)
                showAddIncomeDialog = false
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    editingIncome?.let { existing ->
        AddEditIncomeDialog(
            existing = existing,
            defaultYearMonth = report.yearMonth,
            accounts = accounts,
            onDismiss = { editingIncome = null },
            onSave = { updated, _ ->
                onUpdateIncome(existing, updated)
                editingIncome = null
            },
            onDelete = { toDelete ->
                onDeleteIncome(toDelete)
                editingIncome = null
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }
}

@Composable
private fun HeroBankCashInHandCard(
    report: MonthlySavingsReport,
    primaryNetBankFlow: Double
) {
    val isFlowPositive = primaryNetBankFlow >= 0.0
    val flowColor = if (isFlowPositive) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)
    val badgeText = "Flow ${InrFormatter.formatSigned(primaryNetBankFlow, showDecimals = false)}"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(EmeraldDeep, Color(0xFF0B3B2E))
                )
            )
    ) {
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
                    text = "બેંક અને હાથ પર બેલેન્સ • LIVE BANK BALANCE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = GoldHighlight
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GoldBrushed.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, flowColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = flowColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = InrFormatter.format(report.totalLiquidAccountBalance, showDecimals = false),
                style = MoneyDisplayStyle,
                color = Color.White
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "બેંકમાં જમા",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "+${InrFormatter.formatCompact(report.totalIncome)}",
                        style = MoneyMetricStyle,
                        color = Color(0xFF6EE7B7)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "બેંકમાંથી ખર્ચ",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "-${InrFormatter.formatCompact(report.totalExpenses)}",
                        style = MoneyMetricStyle,
                        color = Color(0xFFFCA5A5)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "બેંકમાંથી SIP",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "-${InrFormatter.formatCompact(report.monthlyInvestmentsOutflow)}",
                        style = MoneyMetricStyle,
                        color = GoldHighlight
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterfallRow(
    label: String,
    amount: String,
    amountColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = amount,
            style = MoneySmallStyle.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold),
            color = amountColor
        )
    }
}

@Composable
private fun SixMonthCashflowTrendChart(
    points: List<MonthlyCashflowTrendPoint>,
    deductInvestments: Boolean
) {
    val wealthColors = LocalWealthColors.current
    val maxVal = points.maxOfOrNull { max(it.totalIncome, it.totalExpenses + it.investmentsOutflow) }?.coerceAtLeast(1.0) ?: 1.0
    val hasData = points.any { it.totalIncome > 0.0 || it.totalExpenses > 0.0 || it.investmentsOutflow > 0.0 }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot(color = wealthColors.profit, label = "Bank In")
            LegendDot(color = wealthColors.loss, label = "Expenses")
            LegendDot(color = wealthColors.gold, label = if (deductInvestments) "Net Flow" else "Bank Saving")
        }

        if (!hasData) {
            Text(
                text = "Approve salary, add bank deposits, or record expenses to visualize your 6-month bank cash-flow trend.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val groupWidth = size.width / points.size.coerceAtLeast(1)
            val barWidth = (groupWidth * 0.24f).coerceAtMost(22.dp.toPx())
            val gap = 3.dp.toPx()
            val chartBottom = size.height - 6.dp.toPx()
            val usableHeight = chartBottom - 8.dp.toPx()

            points.forEachIndexed { idx, p ->
                val centerX = idx * groupWidth + groupWidth / 2f
                val incH = ((p.totalIncome / maxVal) * usableHeight).toFloat().coerceAtLeast(if (p.totalIncome > 0) 4f else 0f)
                val expH = ((p.totalExpenses / maxVal) * usableHeight).toFloat().coerceAtLeast(if (p.totalExpenses > 0) 4f else 0f)
                val surplus = (if (deductInvestments) p.cashInHand else p.netSavings).coerceAtLeast(0.0)
                val savH = ((surplus / maxVal) * usableHeight).toFloat().coerceAtLeast(if (surplus > 0) 4f else 0f)

                val totalGroupBarsW = barWidth * 3 + gap * 2
                val startX = centerX - totalGroupBarsW / 2f

                if (incH > 0f) {
                    drawRoundRect(
                        color = wealthColors.profit,
                        topLeft = Offset(startX, chartBottom - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (expH > 0f) {
                    drawRoundRect(
                        color = wealthColors.loss,
                        topLeft = Offset(startX + barWidth + gap, chartBottom - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
                if (savH > 0f) {
                    drawRoundRect(
                        color = wealthColors.gold,
                        topLeft = Offset(startX + (barWidth + gap) * 2, chartBottom - savH),
                        size = Size(barWidth, savH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { p ->
                val value = if (deductInvestments) p.cashInHand else p.netSavings
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = p.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = InrFormatter.formatCompact(value),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (value >= 0) wealthColors.profit else wealthColors.loss,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
