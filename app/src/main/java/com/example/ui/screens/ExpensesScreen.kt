package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.DailyExpense
import com.example.data.model.DailySpendPoint
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseCategory
import com.example.data.model.ExpenseCategoryBreakdown
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.ExpenseReportType
import com.example.data.model.PaymentMethod
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanMonthlySummary
import com.example.domain.AttendanceCalculator
import com.example.domain.ExpenseAnalytics
import com.example.domain.InrFormatter
import com.example.domain.ReportExporter
import com.example.ui.components.EmptyPortfolioBanner
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.GoldBrushed
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle
import com.example.ui.viewmodel.ExpenseUiState

@Composable
fun ExpensesScreen(
    state: ExpenseUiState.Success,
    accounts: List<BankAccount>,
    prePlanSummary: PrePlanMonthlySummary,
    onShiftMonth: (Int) -> Unit,
    onAddExpense: (DailyExpense, BankAccount?) -> Unit,
    onUpdateExpense: (DailyExpense, DailyExpense) -> Unit,
    onDeleteExpense: (DailyExpense) -> Unit,
    onSaveBudget: (String, String, Double) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onSavePrePlanItem: (PrePlanExpense) -> Unit = {},
    onDeletePrePlanItem: (PrePlanExpense) -> Unit = {},
    onMarkPrePlanPaid: (
        item: PrePlanExpense,
        yearMonth: String,
        actualAmount: Double,
        paidDate: String,
        logExpenseAndDeductBank: Boolean,
        accountId: String,
        accountName: String?,
        paymentMethod: PaymentMethod,
        notes: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onUnmarkPrePlanPaid: (PrePlanExpense, String, Boolean) -> Unit = { _, _, _ -> },
    onOpenSalarySetup: (() -> Unit)? = null,
    onOpenAiAdvisor: () -> Unit,
    onOpenSavingsReport: () -> Unit = {},
    onQuickAddAccount: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    var activeSubTab by remember { mutableIntStateOf(0) } // 0=Daily Log, 1=Pre-Plan, 2=Budgets, 3=Analytics
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var presetAddCategory by remember { mutableStateOf(ExpenseCategory.GROCERIES) }
    var editingExpense by remember { mutableStateOf<DailyExpense?>(null) }

    var showBudgetDialog by remember { mutableStateOf(false) }
    var budgetCategoryKey by remember { mutableStateOf(ExpenseBudget.BUDGET_OVERALL_KEY) }
    var budgetExistingLimit by remember { mutableStateOf<Double?>(null) }
    var budgetExistingId by remember { mutableStateOf<String?>(null) }

    fun openBudgetEditor(categoryKey: String) {
        val existing = state.monthBudgets.firstOrNull { it.category == categoryKey }
        budgetCategoryKey = categoryKey
        budgetExistingLimit = existing?.limitAmount
        budgetExistingId = existing?.id
        showBudgetDialog = true
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header + Month Switcher + Segmented Sub-tabs
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Expenses", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "રોજિંદા ખર્ચ • INR ledger, budgets & account sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenAiAdvisor,
                        modifier = Modifier.testTag("expenses_open_ai_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "Ask AI Advisor",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onShiftMonth(-1) },
                        modifier = Modifier.testTag("expense_prev_month_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    IconButton(
                        onClick = { onShiftMonth(1) },
                        modifier = Modifier.testTag("expense_next_month_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Daily Log", "Pre-Plan", "Budgets", "Analytics").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = activeSubTab == idx,
                        onClick = { activeSubTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 4),
                        modifier = Modifier.testTag("expenses_subtab_$idx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        when (activeSubTab) {
            0 -> DailyExpenseLogTab(
                state = state,
                accounts = accounts,
                onQuickAdd = { cat ->
                    presetAddCategory = cat
                    showAddExpenseDialog = true
                },
                onEditExpense = { editingExpense = it },
                onSetOverallBudget = { openBudgetEditor(ExpenseBudget.BUDGET_OVERALL_KEY) }
            )

            1 -> PrePlanExpensesTab(
                summary = prePlanSummary,
                accounts = accounts,
                onSavePrePlanItem = onSavePrePlanItem,
                onDeletePrePlanItem = onDeletePrePlanItem,
                onMarkPrePlanPaid = onMarkPrePlanPaid,
                onUnmarkPrePlanPaid = onUnmarkPrePlanPaid,
                onOpenSalarySetup = onOpenSalarySetup,
                onQuickAddAccount = onQuickAddAccount
            )

            2 -> ExpenseBudgetsTab(
                state = state,
                onEditBudget = { openBudgetEditor(it) },
                onSaveAnnualBudget = onSaveBudget,
                onDeleteAnnualBudget = onDeleteBudget,
                onShowMessage = onShowMessage
            )

            3 -> ExpenseAnalyticsTab(
                state = state,
                onOpenSavingsReport = onOpenSavingsReport,
                onShowMessage = onShowMessage
            )
        }
    }

    if (showAddExpenseDialog) {
        AddEditExpenseDialog(
            existing = null,
            initialCategory = presetAddCategory,
            accounts = accounts,
            onDismiss = { showAddExpenseDialog = false },
            onSave = { item, acct ->
                onAddExpense(item, acct)
                showAddExpenseDialog = false
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    editingExpense?.let { exp ->
        AddEditExpenseDialog(
            existing = exp,
            initialCategory = exp.categoryEnum,
            accounts = accounts,
            onDismiss = { editingExpense = null },
            onSave = { updated, _ ->
                onUpdateExpense(exp, updated)
                editingExpense = null
            },
            onDelete = { toDelete ->
                onDeleteExpense(toDelete)
                editingExpense = null
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    if (showBudgetDialog) {
        SetBudgetDialog(
            yearMonth = state.selectedYearMonth,
            initialCategoryKey = budgetCategoryKey,
            existingLimit = budgetExistingLimit,
            existingBudgetId = budgetExistingId,
            onDismiss = { showBudgetDialog = false },
            onSave = { key, limit ->
                onSaveBudget(state.selectedYearMonth, key, limit)
                showBudgetDialog = false
            },
            onDelete = if (budgetExistingId != null) {
                { id ->
                    onDeleteBudget(id)
                    showBudgetDialog = false
                }
            } else null
        )
    }
}

@Composable
private fun HeroExpenseCard(
    summary: ExpenseMonthlySummary,
    onSetOverallBudget: () -> Unit
) {
    val monthLabel = AttendanceCalculator.formatMonthLabel(summary.yearMonth)
    val usedPct = summary.overallBudgetUsedPercent
    val budgetBarColor = when {
        usedPct == null -> GoldBrushed
        usedPct >= 100.0 -> Color(0xFFFCA5A5)
        usedPct >= 75.0 -> Color(0xFFFCD34D)
        else -> Color(0xFF6EE7B7)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(EmeraldDeep, Color(0xFF134439))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${monthLabel.uppercase()} SPEND",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = GoldHighlight
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GoldBrushed.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.4f)),
                    modifier = Modifier.clickable(onClick = onSetOverallBudget)
                ) {
                    Text(
                        text = summary.overallBudgetLimit?.let { "Budget ${InrFormatter.formatCompact(it)}" } ?: "+ Set Budget",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = GoldHighlight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = InrFormatter.format(summary.monthTotal, showDecimals = false),
                style = MoneyDisplayStyle,
                color = Color.White
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Today's Spend",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = InrFormatter.format(summary.todayTotal),
                        style = MoneyMetricStyle,
                        color = Color.White
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Daily Average (${summary.transactionCount} entries)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "${InrFormatter.format(summary.dailyAverage)}/day",
                        style = MoneyMetricStyle,
                        color = GoldHighlight
                    )
                }
            }

            if (summary.overallBudgetLimit != null && usedPct != null) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if ((summary.remainingBudget ?: 0.0) >= 0.0) {
                                "Remaining: ${InrFormatter.format(summary.remainingBudget ?: 0.0)}"
                            } else {
                                "Over budget by ${InrFormatter.format(-(summary.remainingBudget ?: 0.0))}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = budgetBarColor
                        )
                        Text(
                            text = InrFormatter.formatPercent(usedPct),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = budgetBarColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (usedPct / 100.0).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = budgetBarColor,
                        trackColor = Color.White.copy(alpha = 0.18f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyExpenseLogTab(
    state: ExpenseUiState.Success,
    accounts: List<BankAccount>,
    onQuickAdd: (ExpenseCategory) -> Unit,
    onEditExpense: (DailyExpense) -> Unit,
    onSetOverallBudget: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ExpenseCategory?>(null) }
    var showAllCategoryTotals by remember { mutableStateOf(false) }

    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    val breakdownByCategory = remember(state.summary.categoryBreakdown) {
        state.summary.categoryBreakdown.associateBy { it.category }
    }
    val spentCategories = remember(state.summary.categoryBreakdown) {
        state.summary.categoryBreakdown.filter { it.spentAmount > 0.0 }
    }

    val filtered = remember(state.monthExpenses, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        state.monthExpenses.filter { item ->
            val catOk = selectedCategory == null || item.categoryEnum == selectedCategory
            val qOk = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.notes.lowercase().contains(q) ||
                item.categoryDisplayLabel.lowercase().contains(q) ||
                item.categoryEnum.gujaratiLabel.contains(q)
            catOk && qOk
        }
    }
    val groupedByDate = remember(filtered) {
        filtered.groupBy { it.expenseDate }.toSortedMap(compareByDescending { it })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            HeroExpenseCard(
                summary = state.summary,
                onSetOverallBudget = onSetOverallBudget
            )
        }

        // Overspend Alert Banner
        if (state.summary.overBudgetCategoryCount > 0 || (state.summary.overallBudgetUsedPercent ?: 0.0) >= 100.0) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = wealthColors.loss.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, wealthColors.loss.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = "Budget Warning",
                            tint = wealthColors.loss,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (state.summary.overBudgetCategoryCount > 0) {
                                "${state.summary.overBudgetCategoryCount} category budget(s) exceeded this month. Review the Budgets tab."
                            } else {
                                "Monthly overall budget exceeded. Review spending categories."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Quick Add Presets Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick Add (ઝડપી ખર્ચ ઉમેરો)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val quickCats = listOf(
                        ExpenseCategory.GROCERIES,
                        ExpenseCategory.FOOD_DINING,
                        ExpenseCategory.TRANSPORT_FUEL,
                        ExpenseCategory.BILLS_UTILITIES,
                        ExpenseCategory.SHOPPING,
                        ExpenseCategory.HEALTH_MEDICAL
                    )
                    items(quickCats) { cat ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clickable { onQuickAdd(cat) }
                                .testTag("quick_add_${cat.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = expenseCategoryIcon(cat),
                                    contentDescription = null,
                                    tint = expenseCategoryColor(cat),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "+ ${cat.gujaratiLabel}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Daily & Month-to-Date Category Totals Strip (e.g., Petrol/Fuel, Groceries, Bills)
        if (spentCategories.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Category Totals • આ મહિનાના કેટેગરી ટોટલ",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Live month-to-date totals updated daily (tap any category to filter)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { showAllCategoryTotals = !showAllCategoryTotals },
                            modifier = Modifier.testTag("toggle_all_category_totals_btn")
                        ) {
                            Text(if (showAllCategoryTotals) "Hide List" else "All (${spentCategories.size})")
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("live_category_totals_row")
                    ) {
                        items(spentCategories, key = { "cat_total_${it.category.name}" }) { catStat ->
                            val isSelected = selectedCategory == catStat.category
                            val catColor = expenseCategoryColor(catStat.category)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) catColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) catColor else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .clickable {
                                        selectedCategory = if (isSelected) null else catStat.category
                                    }
                                    .testTag("cat_total_card_${catStat.category.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = expenseCategoryIcon(catStat.category),
                                            contentDescription = catStat.category.displayName,
                                            tint = catColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = catStat.category.gujaratiLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = InrFormatter.format(catStat.spentAmount, showDecimals = false),
                                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                        color = if (catStat.overBudget) wealthColors.loss else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = buildString {
                                            append("${catStat.count} ${if (catStat.count == 1) "entry" else "entries"}")
                                            if (catStat.todaySpentAmount > 0.0) {
                                                append(" • +${InrFormatter.formatCompact(catStat.todaySpentAmount)} today")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (catStat.todaySpentAmount > 0.0) catColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showAllCategoryTotals) {
                        WealthCard(modifier = Modifier.testTag("all_category_totals_table")) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${AttendanceCalculator.formatMonthLabel(state.selectedYearMonth)} — All Category Totals",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = InrFormatter.format(state.summary.monthTotal),
                                        style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                        color = wealthColors.loss
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                spentCategories.forEachIndexed { idx, catStat ->
                                    val catColor = expenseCategoryColor(catStat.category)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedCategory = catStat.category }
                                            .padding(vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .background(catColor, CircleShape)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(
                                                    text = "${catStat.category.displayName} (${catStat.category.gujaratiLabel})",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${catStat.count} entries • ${InrFormatter.formatPercent(catStat.sharePercent)}" +
                                                        if (catStat.todaySpentAmount > 0.0) " • Today ${InrFormatter.format(catStat.todaySpentAmount)}" else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = InrFormatter.format(catStat.spentAmount),
                                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (idx < spentCategories.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Search & Category Filter (with live inline INR totals on chips)
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search expenses (e.g. milk, petrol, D-Mart)...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_search_input")
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${state.monthExpenses.size})") }
                    )
                }
                items(ExpenseCategory.entries) { cat ->
                    val spent = breakdownByCategory[cat]?.spentAmount ?: 0.0
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = {
                            Text(
                                if (spent > 0.0) "${cat.displayName} • ${InrFormatter.formatCompact(spent)}"
                                else cat.displayName
                            )
                        }
                    )
                }
            }

            // Focused Selected Category Running Total Banner (e.g. Total Petrol/Fuel so far this month)
            selectedCategory?.let { selCat ->
                val stat = breakdownByCategory[selCat]
                val catTotal = stat?.spentAmount ?: 0.0
                val catToday = stat?.todaySpentAmount ?: 0.0
                val catCount = stat?.count ?: 0
                val catShare = stat?.sharePercent ?: 0.0
                val catColor = expenseCategoryColor(selCat)
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = catColor.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, catColor.copy(alpha = 0.40f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("selected_category_total_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${selCat.displayName} (${selCat.gujaratiLabel}) — આ મહિનાનું કુલ",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = catColor
                            )
                            Text(
                                text = InrFormatter.format(catTotal),
                                style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$catCount ${if (catCount == 1) "entry" else "entries"} • ${InrFormatter.formatPercent(catShare)} of month" +
                                    if (catToday > 0.0) " • Today: ${InrFormatter.format(catToday)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { onQuickAdd(selCat) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyPortfolioBanner(
                    title = "No Expenses Logged Yet",
                    description = "Track everyday groceries, tea/food, petrol, UPI payments, and bills in ₹ INR — synced automatically with your Bank/Cash accounts and budgets.",
                    icon = Icons.Outlined.ReceiptLong,
                    action = {
                        Button(
                            onClick = { onQuickAdd(ExpenseCategory.GROCERIES) },
                            modifier = Modifier.testTag("empty_add_expense_btn")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add First Expense")
                        }
                    }
                )
            }
        } else {
            groupedByDate.forEach { (dateIso, dayList) ->
                val dayTotal = dayList.sumOf { it.amount }
                item(key = "hdr_$dateIso") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ExpenseAnalytics.formatExpenseGroupDate(dateIso),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = InrFormatter.format(dayTotal),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.loss
                        )
                    }
                }
                items(dayList, key = { it.id }) { exp ->
                    val catColor = expenseCategoryColor(exp.categoryEnum)
                    val linkedName = accountsById[exp.linkedAccountId]?.name
                    WealthCard(
                        modifier = Modifier
                            .clickable { onEditExpense(exp) }
                            .testTag("expense_card_${exp.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(catColor.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = expenseCategoryIcon(exp.categoryEnum),
                                    contentDescription = exp.categoryDisplayLabel,
                                    tint = catColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exp.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${exp.categoryDisplayLabel} (${exp.categoryEnum.gujaratiLabel}) • ${exp.paymentMethodEnum.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (exp.deductedFromAccount && !linkedName.isNullOrBlank()) {
                                    Text(
                                        text = "Deducted from $linkedName",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else if (exp.notes.isNotBlank()) {
                                    Text(
                                        text = exp.notes,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "-${InrFormatter.format(exp.amount)}",
                                style = MoneyMetricStyle,
                                color = wealthColors.loss
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
    }
}

@Composable
private fun ExpenseBudgetsTab(
    state: ExpenseUiState.Success,
    onEditBudget: (String) -> Unit,
    onSaveAnnualBudget: (String, String, Double) -> Unit,
    onDeleteAnnualBudget: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var budgetHorizon by remember { mutableIntStateOf(0) } // 0 = Monthly, 1 = Annual

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            listOf("Monthly (માસિક)", "Annual (વાર્ષિક)").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = budgetHorizon == idx,
                    onClick = { budgetHorizon = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                    modifier = Modifier.testTag("budget_horizon_tab_$idx")
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (budgetHorizon == 1) {
            AnnualBudgetReportPane(
                selectedYearMonth = state.selectedYearMonth,
                allExpenses = state.allExpenses,
                allBudgets = state.allBudgets,
                onSaveBudget = onSaveAnnualBudget,
                onDeleteBudget = onDeleteAnnualBudget,
                onShowMessage = onShowMessage
            )
        } else {
            val summary = state.summary
            val monthLabel = AttendanceCalculator.formatMonthLabel(state.selectedYearMonth)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        // Overall Monthly Budget Card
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
                            Text("Overall Monthly Budget", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "$monthLabel • કુલ માસિક બજેટ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { onEditBudget(ExpenseBudget.BUDGET_OVERALL_KEY) },
                            modifier = Modifier.testTag("set_overall_budget_btn")
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (summary.overallBudgetLimit != null) "Edit" else "Set Limit")
                        }
                    }

                    if (summary.overallBudgetLimit != null) {
                        val pct = summary.overallBudgetUsedPercent ?: 0.0
                        val barColor = when {
                            pct >= 100.0 -> wealthColors.loss
                            pct >= 75.0 -> wealthColors.warning
                            else -> wealthColors.profit
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile("Spent", InrFormatter.format(summary.monthTotal), wealthColors.loss, Modifier.weight(1f))
                            MetricMiniTile("Limit", InrFormatter.format(summary.overallBudgetLimit), modifier = Modifier.weight(1f))
                            MetricMiniTile(
                                label = if ((summary.remainingBudget ?: 0.0) >= 0) "Remaining" else "Exceeded",
                                value = InrFormatter.format(kotlin.math.abs(summary.remainingBudget ?: 0.0)),
                                valueColor = barColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = barColor
                        )
                        Text(
                            text = "${InrFormatter.formatPercent(pct)} of monthly budget used",
                            style = MaterialTheme.typography.labelSmall,
                            color = barColor
                        )
                    } else {
                        Text(
                            text = "Set a monthly cap (e.g. ₹25,000) to get automatic progress bars and overspending alerts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Category Budgets",
                subtitle = "Tap any category to set or update its monthly ₹ limit",
                trailing = {
                    TextButton(
                        onClick = { onEditBudget(ExpenseCategory.GROCERIES.name) },
                        modifier = Modifier.testTag("add_category_budget_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Budget")
                    }
                }
            )
        }

        val allCats = ExpenseCategory.entries
        val breakdownByCat = summary.categoryBreakdown.associateBy { it.category }

        items(allCats, key = { it.name }) { cat ->
            val info = breakdownByCat[cat]
            val spent = info?.spentAmount ?: 0.0
            val limit = info?.budgetLimit
            val pct = info?.budgetUsedPercent
            val barColor = when {
                pct == null -> MaterialTheme.colorScheme.primary
                pct >= 100.0 -> wealthColors.loss
                pct >= 75.0 -> wealthColors.warning
                else -> wealthColors.profit
            }

            WealthCard(
                modifier = Modifier.clickable { onEditBudget(cat.name) }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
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
                                text = if (limit != null) {
                                    "Spent ${InrFormatter.format(spent)} of ${InrFormatter.format(limit)}"
                                } else {
                                    "Spent ${InrFormatter.format(spent)} • Tap to set limit"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (pct != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = barColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = InrFormatter.formatPercent(pct),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = barColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = limit != null) {
                        LinearProgressIndicator(
                            progress = { ((pct ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = barColor
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
        }
        }
    }
}

@Composable
private fun ExpenseAnalyticsTab(
    state: ExpenseUiState.Success,
    onOpenSavingsReport: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current
    val summary = state.summary
    var selectedReport by remember { mutableStateOf(ExpenseReportType.MONTHLY_REGISTER) }
    val reportData = remember(selectedReport, state.selectedYearMonth, state.allExpenses, state.allBudgets) {
        ExpenseAnalytics.buildExpenseReport(
            reportType = selectedReport,
            yearMonth = state.selectedYearMonth,
            allExpenses = state.allExpenses,
            allBudgets = state.allBudgets
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Category Donut Breakdown + Full Month-End Category Totals Ledger
        item {
            SectionHeader(
                title = "Category Breakdown",
                subtitle = "Spending distribution for ${AttendanceCalculator.formatMonthLabel(state.selectedYearMonth)}"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Box(modifier = Modifier.padding(16.dp)) {
                    ExpenseCategoryDonut(
                        categories = summary.categoryBreakdown.filter { it.spentAmount > 0.0 },
                        totalSpent = summary.monthTotal
                    )
                }
            }
        }

        val analyticsSpentCats = summary.categoryBreakdown.filter { it.spentAmount > 0.0 }
        if (analyticsSpentCats.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Month-End Category Totals • કેટેગરી કુલ ખર્ચ",
                    subtitle = "Complete category-wise sum for ${AttendanceCalculator.formatMonthLabel(state.selectedYearMonth)}"
                )
                Spacer(Modifier.height(8.dp))
                WealthCard(modifier = Modifier.testTag("analytics_category_totals_card")) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        analyticsSpentCats.forEachIndexed { idx, catStat ->
                            val catColor = expenseCategoryColor(catStat.category)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(catColor.copy(alpha = 0.14f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = expenseCategoryIcon(catStat.category),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "${catStat.category.displayName} (${catStat.category.gujaratiLabel})",
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${catStat.count} ${if (catStat.count == 1) "entry" else "entries"} • ${InrFormatter.formatPercent(catStat.sharePercent)}" +
                                                if (catStat.todaySpentAmount > 0.0) " • Today ${InrFormatter.format(catStat.todaySpentAmount)}" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = InrFormatter.format(catStat.spentAmount),
                                    style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (catStat.overBudget) wealthColors.loss else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (idx < analyticsSpentCats.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Month Total (${summary.transactionCount} entries)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = InrFormatter.format(summary.monthTotal),
                                style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                color = wealthColors.loss
                            )
                        }
                    }
                }
            }
        }

        // 7-Day Daily Spending Bar Chart
        item {
            SectionHeader(
                title = "Recent 7-Day Spending",
                subtitle = "Daily ₹ outflow pattern"
            )
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Box(modifier = Modifier.padding(16.dp)) {
                    SevenDaySpendBarChart(points = summary.recentDailySeries)
                }
            }
        }

        // Payment Method Split
        if (summary.paymentBreakdown.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Payment Mode Split",
                    subtitle = "UPI, Cash, Cards & Bank transfers"
                )
                Spacer(Modifier.height(8.dp))
                WealthCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        summary.paymentBreakdown.forEachIndexed { idx, pm ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Outlined.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(pm.method.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${pm.count} payment${if (pm.count > 1) "s" else ""} • ${InrFormatter.formatPercent(pm.sharePercent)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(InrFormatter.format(pm.amount), style = MoneyMetricStyle)
                            }
                            if (idx < summary.paymentBreakdown.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }

        // Monthly Savings & Cash-in-Hand Report Callout
        item {
            WealthCard(
                modifier = Modifier
                    .clickable(onClick = onOpenSavingsReport)
                    .testTag("expenses_open_savings_report_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Savings,
                            contentDescription = "Monthly Savings Report",
                            tint = wealthColors.gold,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "માસિક બચત અને હાથ પર વધેલા પૈસાનો રિપોર્ટ",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Total Income − Expenses − SIP • PDF & Excel Statement",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(onClick = onOpenSavingsReport) {
                        Text("Open")
                    }
                }
            }
        }

        // PDF & Excel Export Card
        item {
            SectionHeader(
                title = "Expense Reports (PDF & Excel)",
                subtitle = "Download or share monthly expense & budget statements"
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ExpenseReportType.entries) { rt ->
                    FilterChip(
                        selected = selectedReport == rt,
                        onClick = { selectedReport = rt },
                        label = { Text(rt.title) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(reportData.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        reportData.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val pdf = ReportExporter.exportToPdf(context, reportData)
                                    ReportExporter.shareFile(context, pdf, "application/pdf", "Share Expense PDF")
                                }.onFailure {
                                    onShowMessage("PDF export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_expense_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val xlsx = ReportExporter.exportToExcelXlsx(context, reportData)
                                    ReportExporter.shareFile(
                                        context,
                                        xlsx,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "Share Expense Excel"
                                    )
                                }.onFailure {
                                    onShowMessage("Excel export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_expense_xlsx_btn")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Excel")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
    }
}

@Composable
private fun ExpenseCategoryDonut(
    categories: List<ExpenseCategoryBreakdown>,
    totalSpent: Double
) {
    if (categories.isEmpty() || totalSpent <= 0.0) {
        Text(
            text = "Add expenses to see your category spending chart.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(136.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 20.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                var startAngle = -90f
                categories.forEach { cat ->
                    val sweep = ((cat.spentAmount / totalSpent) * 360.0).toFloat().coerceAtLeast(2f)
                    drawArc(
                        color = expenseCategoryColor(cat.category),
                        startAngle = startAngle,
                        sweepAngle = (sweep - 1.5f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = InrFormatter.formatCompact(totalSpent),
                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.take(5).forEach { cat ->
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
                                .size(9.dp)
                                .background(expenseCategoryColor(cat.category), CircleShape)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = cat.category.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = InrFormatter.formatPercent(cat.sharePercent),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun SevenDaySpendBarChart(points: List<DailySpendPoint>) {
    val maxVal = (points.maxOfOrNull { it.amount } ?: 0.0).coerceAtLeast(1.0)
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            if (points.isEmpty()) return@Canvas
            val slotW = size.width / points.size
            val barW = (slotW * 0.52f).coerceAtMost(32.dp.toPx())
            points.forEachIndexed { idx, pt ->
                val x = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                val barH = ((pt.amount / maxVal) * size.height).toFloat().coerceAtLeast(if (pt.amount > 0) 6.dp.toPx() else 0f)
                if (barH > 0f) {
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, size.height - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pt.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (pt.amount > 0) InrFormatter.formatCompact(pt.amount) else "—",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}
