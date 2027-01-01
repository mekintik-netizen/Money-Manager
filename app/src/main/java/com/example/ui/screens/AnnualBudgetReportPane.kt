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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseCategory
import com.example.domain.AnnualBudgetCalculator
import com.example.domain.AnnualBudgetPeriodMode
import com.example.domain.AnnualBudgetReport
import com.example.domain.AnnualMonthBudgetRow
import com.example.domain.InrFormatter
import com.example.domain.MonthlyBudgetStatus
import com.example.domain.ReportExporter
import com.example.domain.AnnualBudgetPdfGenerator
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneySmallStyle
import kotlin.math.abs
import kotlin.math.max

private val AnnualNavyDeep = Color(0xFF00132A)
private val AnnualNavyMid = Color(0xFF0A2458)
private val AnnualGold = Color(0xFFC8A24A)
private val AnnualGoldBright = Color(0xFFFDE68A)
private val AnnualGreen = Color(0xFF15803D)
private val AnnualAmber = Color(0xFFB45309)
private val AnnualRed = Color(0xFFB91C1C)

@Composable
internal fun AnnualBudgetReportPane(
    selectedYearMonth: String,
    allExpenses: List<DailyExpense>,
    allBudgets: List<ExpenseBudget>,
    onSaveBudget: (String, String, Double) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current

    var periodMode by remember { mutableStateOf(AnnualBudgetPeriodMode.CALENDAR_YEAR) }
    var startYear by remember(periodMode) {
        mutableIntStateOf(AnnualBudgetCalculator.defaultStartYear(periodMode, selectedYearMonth))
    }

    var editingCategoryKey by remember { mutableStateOf<String?>(null) }
    var editingAutoLimit by remember { mutableStateOf<Double?>(null) }
    var editingCustomLimit by remember { mutableStateOf<Double?>(null) }
    var editingCustomId by remember { mutableStateOf<String?>(null) }
    var editingTitle by remember { mutableStateOf("") }

    val report = remember(periodMode, startYear, allExpenses, allBudgets) {
        AnnualBudgetCalculator.computeReport(
            mode = periodMode,
            startYear = startYear,
            allExpenses = allExpenses,
            allBudgets = allBudgets
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("annual_budget_report_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Year Period Header & Mode Switcher
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = AnnualNavyDeep,
                border = BorderStroke(1.dp, AnnualGold.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { startYear -= 1 },
                            modifier = Modifier.testTag("annual_prev_year_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = "Previous year",
                                tint = AnnualGoldBright
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    tint = AnnualGoldBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "વાર્ષિક બજેટ • ${report.shortPeriodTitle}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            Text(
                                text = report.periodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFDBEAFE)
                            )
                        }
                        IconButton(
                            onClick = { startYear += 1 },
                            modifier = Modifier.testTag("annual_next_year_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = "Next year",
                                tint = AnnualGoldBright
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnnualBudgetPeriodMode.entries.forEach { mode ->
                            FilterChip(
                                selected = periodMode == mode,
                                onClick = { periodMode = mode },
                                label = {
                                    Text(
                                        text = mode.gujaratiLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("annual_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(AnnualGold)
                    )
                }
            }
        }

        // Overall Annual Budget Monitoring Card
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Overall Annual Budget (કુલ વાર્ષિક બજેટ)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (report.isCustomOverallTarget) {
                                    "Custom yearly cap • 12m sum: ${report.overallAutoSumLimit?.let { InrFormatter.format(it) } ?: "—"}"
                                } else if (report.overallAutoSumLimit != null) {
                                    "Auto-calculated sum of ${report.monthsWithBudget} budgeted month(s)"
                                } else {
                                    "Set monthly budgets or a custom yearly cap"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (report.isCustomOverallTarget) AnnualGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = if (report.isCustomOverallTarget) "Custom Cap" else "12m Sum",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (report.isCustomOverallTarget) AnnualAmber else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricMiniTile(
                            label = "Yearly Spent",
                            value = InrFormatter.format(report.totalSpent),
                            valueColor = wealthColors.loss,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = "Yearly Limit",
                            value = report.effectiveOverallLimit?.let { InrFormatter.format(it) } ?: "Not Set",
                            modifier = Modifier.weight(1f)
                        )
                        val rem = report.remainingOrExceeded
                        val remColor = when {
                            rem == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            rem >= 0.0 -> wealthColors.profit
                            else -> wealthColors.loss
                        }
                        MetricMiniTile(
                            label = if ((rem ?: 0.0) >= 0.0) "Saved / Left" else "Exceeded",
                            value = rem?.let { InrFormatter.format(abs(it)) } ?: "—",
                            valueColor = remColor,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (report.effectiveOverallLimit != null && report.usedPercent != null) {
                        val barColor = when {
                            report.usedPercent >= 100.0 -> wealthColors.loss
                            report.usedPercent >= 75.0 -> wealthColors.warning
                            else -> wealthColors.profit
                        }
                        LinearProgressIndicator(
                            progress = { (report.usedPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(9.dp)
                                .clip(RoundedCornerShape(50)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text(
                            text = "${InrFormatter.formatPercent(report.usedPercent)} of annual budget used • ${report.overBudgetMonthCount} over-budget month(s)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = barColor
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("Monthly Avg", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(InrFormatter.format(report.monthlyAverageSpent), style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                Text("Year-End Pace", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    InrFormatter.format(report.projectedYearEndSpent),
                                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (report.effectiveOverallLimit != null && report.projectedYearEndSpent > report.effectiveOverallLimit) {
                                        wealthColors.loss
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            editingCategoryKey = ExpenseBudget.BUDGET_OVERALL_KEY
                            editingAutoLimit = report.overallAutoSumLimit
                            editingCustomLimit = report.overallCustomOverride
                            editingCustomId = report.overallCustomOverrideId
                            editingTitle = "Overall Annual Budget (${report.shortPeriodTitle})"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("set_annual_overall_budget_btn")
                    ) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (report.isCustomOverallTarget) "Edit / Reset Yearly Target" else "Set Custom Yearly Target")
                    }
                }
            }
        }

        // 12-Month Spend vs Budget Grouped Bar Chart
        item {
            SectionHeader(
                title = "12-Month Spend vs Budget Chart",
                subtitle = "દરેક મહિનાના બજેટ સામે થયેલો ખર્ચ"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                AnnualGroupedBarChart(months = report.months)
            }
        }

        // 12-Month Table Breakdown
        item {
            SectionHeader(
                title = "Month-by-Month Summary (માસિક હિસાબ)",
                subtitle = "${report.monthsWithExpenses}/12 months with expenses • ${report.totalTransactions} entries"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AnnualNavyMid)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Month", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, modifier = Modifier.weight(0.95f))
                        Text("Limit", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                        Text("Spent", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                        Text("Status", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = AnnualGoldBright, textAlign = TextAlign.End, modifier = Modifier.weight(0.85f))
                    }
                    report.months.forEachIndexed { idx, row ->
                        val bg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f) else Color.Transparent
                        val statusColor = when (row.status) {
                            MonthlyBudgetStatus.ON_TRACK -> AnnualGreen
                            MonthlyBudgetStatus.NEAR_LIMIT -> AnnualAmber
                            MonthlyBudgetStatus.OVER_BUDGET -> AnnualRed
                            MonthlyBudgetStatus.NO_LIMIT -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(0.95f)) {
                                Text(row.shortMonthLabel, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                row.variance?.let { v ->
                                    Text(
                                        text = if (v >= 0.0) "+${InrFormatter.formatCompact(v)}" else InrFormatter.formatCompact(v),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (v >= 0.0) AnnualGreen else AnnualRed
                                    )
                                }
                            }
                            Text(
                                text = row.budgetLimit?.let { InrFormatter.formatCompact(it) } ?: "—",
                                style = MoneySmallStyle.copy(fontSize = 12.sp),
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.85f)
                            )
                            Text(
                                text = InrFormatter.formatCompact(row.spentAmount),
                                style = MoneySmallStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = if (row.status == MonthlyBudgetStatus.OVER_BUDGET) AnnualRed else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.85f)
                            )
                            Text(
                                text = row.status.gujaratiLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusColor,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier.weight(0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Category-Wise Annual Breakdown
        item {
            SectionHeader(
                title = "Annual Category Budgets (કેટેગરી મુજબ)",
                subtitle = "Tap any category to set or reset a custom yearly limit"
            )
        }
        items(report.categories, key = { it.category.name }) { catRow ->
            val cat = catRow.category
            val barColor = when {
                catRow.usedPercent == null -> MaterialTheme.colorScheme.primary
                catRow.usedPercent >= 100.0 -> wealthColors.loss
                catRow.usedPercent >= 75.0 -> wealthColors.warning
                else -> wealthColors.profit
            }
            WealthCard(
                modifier = Modifier.clickable {
                    editingCategoryKey = cat.name
                    editingAutoLimit = catRow.autoSumLimit
                    editingCustomLimit = catRow.customOverrideLimit
                    editingCustomId = catRow.customOverrideBudgetId
                    editingTitle = "${cat.displayName} (${report.shortPeriodTitle})"
                }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(expenseCategoryColor(cat).copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = expenseCategoryIcon(cat),
                                contentDescription = null,
                                tint = expenseCategoryColor(cat),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${cat.displayName} (${cat.gujaratiLabel})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (catRow.effectiveLimit != null) {
                                    val src = if (catRow.isCustomTarget) "Custom" else "12m Sum"
                                    "${InrFormatter.format(catRow.spentAmount)} of ${InrFormatter.format(catRow.effectiveLimit)} ($src)"
                                } else {
                                    "${InrFormatter.format(catRow.spentAmount)} (${InrFormatter.formatPercent(catRow.sharePercent)} share)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        catRow.usedPercent?.let { pct ->
                            Text(
                                text = InrFormatter.formatPercent(pct),
                                style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                color = barColor
                            )
                        }
                    }
                    if (catRow.effectiveLimit != null && catRow.usedPercent != null) {
                        LinearProgressIndicator(
                            progress = { (catRow.usedPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }

        // Export Official PDF, Print & Excel Bar
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Download Annual Budget Report (${report.shortPeriodTitle})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val pdf = AnnualBudgetPdfGenerator.generateAnnualBudgetPdf(context, report)
                                    AnnualBudgetPdfGenerator.shareAnnualBudgetPdf(
                                        context = context,
                                        pdfFile = pdf,
                                        chooserTitle = "Share Annual Budget PDF"
                                    )
                                }.onFailure {
                                    onShowMessage("Annual PDF failed: ${it.localizedMessage}")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AnnualNavyDeep),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("annual_export_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = "Share Annual PDF", tint = AnnualGoldBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Annual PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val pdf = AnnualBudgetPdfGenerator.generateAnnualBudgetPdf(context, report)
                                    AnnualBudgetPdfGenerator.printAnnualBudgetPdf(
                                        context = context,
                                        pdfFile = pdf,
                                        jobName = "Annual_Budget_${report.periodKey}"
                                    )
                                }.onFailure {
                                    onShowMessage("Print failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                                .testTag("annual_print_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.Print, contentDescription = "Print Annual Report", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val table = AnnualBudgetCalculator.buildReportTable(report)
                                    val xlsx = ReportExporter.exportToExcelXlsx(context, table)
                                    ReportExporter.shareFile(
                                        context = context,
                                        file = xlsx,
                                        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        chooserTitle = "Share Annual Budget Excel"
                                    )
                                }.onFailure {
                                    onShowMessage("Excel export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                                .testTag("annual_export_excel_btn")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = "Export Annual Excel", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel", maxLines = 1)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
    }

    editingCategoryKey?.let { catKey ->
        AnnualBudgetOverrideDialog(
            title = editingTitle,
            periodLabel = report.periodLabel,
            autoSumLimit = editingAutoLimit,
            existingCustomLimit = editingCustomLimit,
            existingCustomId = editingCustomId,
            onDismiss = { editingCategoryKey = null },
            onSave = { limit ->
                onSaveBudget(report.periodKey, catKey, limit)
                editingCategoryKey = null
            },
            onResetToAuto = { id ->
                onDeleteBudget(id)
                editingCategoryKey = null
            }
        )
    }
}

@Composable
private fun AnnualGroupedBarChart(months: List<AnnualMonthBudgetRow>) {
    val maxVal = remember(months) {
        max(1.0, months.maxOfOrNull { max(it.spentAmount, it.budgetLimit ?: 0.0) } ?: 1.0)
    }
    val budgetBarColor = Color(0xFF94A3B8)
    val spendOkColor = AnnualNavyMid
    val spendWarnColor = AnnualAmber
    val spendOverColor = AnnualRed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = budgetBarColor, label = "Budget Limit")
            LegendDot(color = spendOkColor, label = "Spent (OK)")
            LegendDot(color = spendOverColor, label = "Over Budget")
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val slotW = size.width / months.size.coerceAtLeast(1)
            val barW = (slotW * 0.30f).coerceIn(4f, 18f)
            val gap = (barW * 0.25f).coerceAtLeast(2f)
            val baseline = size.height - 6f

            // Subtle baseline
            drawLine(
                color = Color(0xFFCBD5E1),
                start = Offset(0f, baseline),
                end = Offset(size.width, baseline),
                strokeWidth = 1.2f
            )

            months.forEachIndexed { idx, row ->
                val center = idx * slotW + slotW / 2f
                val limitH = ((row.budgetLimit ?: 0.0) / maxVal).toFloat().coerceIn(0f, 1f) * (baseline - 8f)
                val spentH = (row.spentAmount / maxVal).toFloat().coerceIn(0f, 1f) * (baseline - 8f)

                if (limitH > 0f) {
                    drawRoundRect(
                        color = budgetBarColor,
                        topLeft = Offset(center - barW - gap / 2f, baseline - limitH),
                        size = Size(barW, limitH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                if (spentH > 0f) {
                    val sColor = when (row.status) {
                        MonthlyBudgetStatus.OVER_BUDGET -> spendOverColor
                        MonthlyBudgetStatus.NEAR_LIMIT -> spendWarnColor
                        else -> spendOkColor
                    }
                    drawRoundRect(
                        color = sColor,
                        topLeft = Offset(center + gap / 2f, baseline - spentH),
                        size = Size(barW, spentH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            months.forEach { row ->
                Text(
                    text = row.shortMonthLabel.take(1),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AnnualBudgetOverrideDialog(
    title: String,
    periodLabel: String,
    autoSumLimit: Double?,
    existingCustomLimit: Double?,
    existingCustomId: String?,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onResetToAuto: (String) -> Unit
) {
    var limitText by remember(existingCustomLimit, autoSumLimit) {
        val seed = existingCustomLimit ?: autoSumLimit
        mutableStateOf(seed?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.0f", it) }.orEmpty())
    }
    val parsedLimit = limitText.toDoubleOrNull() ?: 0.0
    val valid = parsedLimit > 0.0 && parsedLimit <= 1e11

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(title)
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = autoSumLimit?.let {
                        "12 મહિનાના બજેટનો આપમેળે સરવાળો: ${InrFormatter.format(it)}. તમે અહીં અલગ વાર્ષિક મર્યાદા સેટ કરી શકો છો."
                    } ?: "આ વર્ષ માટે તમારી કસ્ટમ વાર્ષિક બજેટ મર્યાદા (₹) સેટ કરો.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Annual Budget Limit (₹) *") },
                    placeholder = { Text("e.g. 240000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("annual_budget_limit_input")
                )
                if (existingCustomId != null) {
                    TextButton(
                        onClick = { onResetToAuto(existingCustomId) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("reset_annual_budget_auto_btn")
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset to Auto 12-Month Sum")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(parsedLimit) },
                enabled = valid,
                modifier = Modifier.testTag("confirm_annual_budget_btn")
            ) {
                Text("Save Yearly Limit")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
