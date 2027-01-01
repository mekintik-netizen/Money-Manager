package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Undo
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.ExpenseCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanItemStatus
import com.example.data.model.PrePlanMonthlySummary
import com.example.data.model.PrePlanTemplate
import com.example.data.model.PrePlanTemplates
import com.example.domain.InrFormatter
import com.example.domain.PrePlanCalculator
import com.example.ui.components.EmptyPortfolioBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.GoldBrushed
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyDisplayStyle
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle
import java.util.Locale

@Composable
fun PrePlanExpensesTab(
    summary: PrePlanMonthlySummary,
    accounts: List<BankAccount>,
    onSavePrePlanItem: (PrePlanExpense) -> Unit,
    onDeletePrePlanItem: (PrePlanExpense) -> Unit,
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
    ) -> Unit,
    onUnmarkPrePlanPaid: (PrePlanExpense, String, Boolean) -> Unit,
    onOpenSalarySetup: (() -> Unit)? = null,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    var templateForNew by remember { mutableStateOf<PrePlanTemplate?>(null) }
    var editingItem by remember { mutableStateOf<PrePlanExpense?>(null) }
    var payingStatus by remember { mutableStateOf<PrePlanItemStatus?>(null) }

    val pendingItems = remember(summary.items) { summary.items.filter { !it.isPaid } }
    val paidItems = remember(summary.items) { summary.items.filter { it.isPaid } }
    val accountsById = remember(accounts) { accounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. In-Hand Salary Waterfall Hero Card
        item {
            PrePlanInHandHeroCard(
                summary = summary,
                onOpenSalarySetup = onOpenSalarySetup
            )
        }

        // 2. Quick Add Templates (EMI, Light Bill, Rent, Wi-Fi, Gas, Petrol Budget...)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick Pre-Plan Templates (ઝડપી ફિક્સ ખર્ચ ઉમેરો)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PrePlanTemplates.presets) { tpl ->
                        val catColor = expenseCategoryColor(tpl.category)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clickable {
                                    templateForNew = tpl
                                    showAddDialog = true
                                }
                                .testTag("preplan_tpl_${tpl.category.name.lowercase()}_${tpl.defaultDueDay}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = expenseCategoryIcon(tpl.category),
                                    contentDescription = null,
                                    tint = catColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "+ ${tpl.gujaratiTitle}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Section Header + Add Custom Pre-Plan Button
        item {
            SectionHeader(
                title = "Pre-Plan List • પ્રી-પ્લાન યાદી",
                subtitle = "${summary.pendingCount} pending • ${summary.paidCount} paid in ${summary.monthLabel}",
                trailing = {
                    Button(
                        onClick = {
                            templateForNew = null
                            showAddDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("preplan_add_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Item", style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
        }

        if (summary.items.isEmpty()) {
            item {
                EmptyPortfolioBanner(
                    title = "No Pre-Plan Fixed Bills Yet",
                    description = "પગાર આવ્યા પહેલા EMI, લાઇટ બિલ, ઘર ભાડું અને અન્ય ફિક્સ ખર્ચ અહીં ઉમેરો — જેથી મહિનામાં હાથમાં કેટલો પગાર બચશે તે અગાઉથી જાણી શકાય.",
                    icon = Icons.Outlined.PlaylistAddCheck,
                    action = {
                        Button(
                            onClick = {
                                templateForNew = null
                                showAddDialog = true
                            },
                            modifier = Modifier.testTag("preplan_empty_add_btn")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add First Pre-Plan Expense")
                        }
                    }
                )
            }
        } else {
            // Pending Fixed Items
            if (pendingItems.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PENDING BILLS & EMIS (${pendingItems.size})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.gold
                        )
                        Text(
                            text = InrFormatter.format(summary.totalPendingFixed),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.loss
                        )
                    }
                }
                items(pendingItems, key = { "pending_${it.item.id}" }) { row ->
                    PrePlanRowCard(
                        status = row,
                        accountName = accountsById[row.item.defaultAccountId]?.name,
                        onClickEdit = { editingItem = row.item },
                        onClickMarkPaid = { payingStatus = row },
                        onClickUnmarkPaid = {}
                    )
                }
            }

            // Paid Fixed Items
            if (paidItems.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PAID IN ${summary.monthLabel.uppercase()} (${paidItems.size})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.profit
                        )
                        Text(
                            text = InrFormatter.format(summary.totalPaidFixed),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.profit
                        )
                    }
                }
                items(paidItems, key = { "paid_${it.item.id}" }) { row ->
                    val acctId = row.payment?.linkedAccountId?.ifBlank { row.item.defaultAccountId }.orEmpty()
                    PrePlanRowCard(
                        status = row,
                        accountName = accountsById[acctId]?.name,
                        onClickEdit = { editingItem = row.item },
                        onClickMarkPaid = {},
                        onClickUnmarkPaid = {
                            onUnmarkPrePlanPaid(
                                row.item,
                                summary.yearMonth,
                                !row.payment?.linkedExpenseId.isNullOrBlank()
                            )
                        }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showAddDialog) {
        AddEditPrePlanDialog(
            existing = null,
            template = templateForNew,
            defaultYearMonth = summary.yearMonth,
            accounts = accounts,
            onDismiss = {
                showAddDialog = false
                templateForNew = null
            },
            onSave = { item ->
                onSavePrePlanItem(item)
                showAddDialog = false
                templateForNew = null
            },
            onDelete = null,
            onQuickAddAccount = onQuickAddAccount
        )
    }

    editingItem?.let { existing ->
        AddEditPrePlanDialog(
            existing = existing,
            template = null,
            defaultYearMonth = summary.yearMonth,
            accounts = accounts,
            onDismiss = { editingItem = null },
            onSave = { updated ->
                onSavePrePlanItem(updated)
                editingItem = null
            },
            onDelete = { toDelete ->
                onDeletePrePlanItem(toDelete)
                editingItem = null
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    payingStatus?.let { status ->
        MarkPrePlanPaidDialog(
            item = status.item,
            yearMonth = summary.yearMonth,
            monthLabel = summary.monthLabel,
            accounts = accounts,
            onDismiss = { payingStatus = null },
            onConfirmPaid = { actualAmt, paidDate, syncBank, acctId, acctName, method, notes ->
                onMarkPrePlanPaid(
                    status.item,
                    summary.yearMonth,
                    actualAmt,
                    paidDate,
                    syncBank,
                    acctId,
                    acctName,
                    method,
                    notes
                )
                payingStatus = null
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }
}

@Composable
private fun PrePlanInHandHeroCard(
    summary: PrePlanMonthlySummary,
    onOpenSalarySetup: (() -> Unit)?
) {
    val inHandPositive = summary.inHandAfterFixed >= 0.0
    val freePositive = summary.freeInHandRemaining >= 0.0
    val paidRatio = if (summary.totalPlannedFixed > 0.0) {
        (summary.totalPaidFixed / summary.totalPlannedFixed).toFloat().coerceIn(0f, 1f)
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(EmeraldDeep, Color(0xFF14473B))
                )
            )
            .testTag("preplan_inhand_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PRE-PLAN IN-HAND • ${summary.monthLabel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = GoldHighlight
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = GoldBrushed.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, GoldHighlight.copy(alpha = 0.45f)),
                    modifier = if (onOpenSalarySetup != null) Modifier.clickable(onClick = onOpenSalarySetup) else Modifier
                ) {
                    Text(
                        text = if (summary.salaryConfigured) summary.salarySourceLabel else "+ Set Salary",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = GoldHighlight,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "In-Hand After Fixed & EMIs (ફિક્સ ખર્ચ અને EMI બાદ પગાર)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Text(
                    text = InrFormatter.format(summary.inHandAfterFixed, showDecimals = false),
                    style = MoneyDisplayStyle,
                    color = if (inHandPositive) Color.White else Color(0xFFFCA5A5)
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

            // Salary -> Fixed Pre-Plan -> Variable Daily Spend -> Free In-Hand Waterfall
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Expected Net Salary",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = InrFormatter.format(summary.expectedNetSalary, showDecimals = false),
                        style = MoneyMetricStyle,
                        color = Color(0xFF6EE7B7)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Total Pre-Plan Fixed (${summary.paidCount + summary.pendingCount})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "− ${InrFormatter.format(summary.totalPlannedFixed, showDecimals = false)}",
                        style = MoneyMetricStyle,
                        color = GoldHighlight
                    )
                }
            }

            if (summary.totalPlannedFixed > 0.0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Paid: ${InrFormatter.format(summary.totalPaidFixed)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF6EE7B7)
                        )
                        Text(
                            text = "Pending: ${InrFormatter.format(summary.totalPendingFixed)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFFFCD34D)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { paidRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50)),
                        color = Color(0xFF6EE7B7),
                        trackColor = Color.White.copy(alpha = 0.18f)
                    )
                }
            }

            // Live Remaining Free In-Hand after Daily Variable Spend
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.22f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live Free In-Hand Left (હાથમાં ચોખ્ખી બચત)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.90f)
                        )
                        Text(
                            text = "After daily variable spend of ${InrFormatter.format(summary.variableDailyExpenses)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    Text(
                        text = InrFormatter.format(summary.freeInHandRemaining, showDecimals = false),
                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                        color = if (freePositive) Color(0xFF6EE7B7) else Color(0xFFFCA5A5)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrePlanRowCard(
    status: PrePlanItemStatus,
    accountName: String?,
    onClickEdit: () -> Unit,
    onClickMarkPaid: () -> Unit,
    onClickUnmarkPaid: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val item = status.item
    val catColor = expenseCategoryColor(item.categoryEnum)

    WealthCard(
        modifier = Modifier
            .clickable(onClick = onClickEdit)
            .testTag("preplan_row_${item.id}")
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
                    .background(
                        (if (status.isPaid) wealthColors.profit else catColor).copy(alpha = 0.14f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (status.isPaid) Icons.Outlined.CheckCircle else expenseCategoryIcon(item.categoryEnum),
                    contentDescription = item.title,
                    tint = if (status.isPaid) wealthColors.profit else catColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (status.isPaid) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Due ${PrePlanCalculator.formatOrdinalDay(item.dueDayOfMonth)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status.isPaid) wealthColors.profit else wealthColors.gold
                    )
                    Text("•", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (item.recurringMonthly) "Monthly" else "One-Time",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!accountName.isNullOrBlank()) {
                        Text("•", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = accountName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (status.isPaid && status.payment != null) {
                    val syncTag = if (status.payment.linkedExpenseId.isNotBlank()) "Bank & Daily Log synced" else "Checklist paid"
                    Text(
                        text = "Paid on ${status.payment.paidDate} • $syncTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = wealthColors.profit
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = InrFormatter.format(status.effectiveAmount),
                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (status.isPaid) wealthColors.profit else MaterialTheme.colorScheme.onSurface
                )
                if (!status.isPaid) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = wealthColors.profit.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, wealthColors.profit.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clickable(onClick = onClickMarkPaid)
                            .testTag("preplan_mark_paid_${item.id}")
                    ) {
                        Text(
                            text = "✓ Paid",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.profit,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onClickUnmarkPaid,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("preplan_unmark_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Undo,
                            contentDescription = "Mark Pending again",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AddEditPrePlanDialog(
    existing: PrePlanExpense?,
    template: PrePlanTemplate?,
    defaultYearMonth: String,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (PrePlanExpense) -> Unit,
    onDelete: ((PrePlanExpense) -> Unit)?,
    onQuickAddAccount: (() -> Unit)? = null
) {
    var title by remember(existing, template) {
        mutableStateOf(existing?.title ?: template?.title.orEmpty())
    }
    var amountText by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.plannedAmount > 0.0) {
                String.format(Locale.US, "%.0f", existing.plannedAmount)
            } else ""
        )
    }
    var category by remember(existing, template) {
        mutableStateOf(existing?.categoryEnum ?: template?.category ?: ExpenseCategory.EMI_LOAN)
    }
    var dueDayText by remember(existing, template) {
        mutableStateOf((existing?.dueDayOfMonth ?: template?.defaultDueDay?.toLong() ?: 5L).toString())
    }
    var recurringMonthly by remember(existing) {
        mutableStateOf(existing?.recurringMonthly ?: true)
    }
    var defaultAccountId by remember(existing, accounts) {
        mutableStateOf(
            existing?.defaultAccountId?.takeIf { it.isNotBlank() }
                ?: accounts.firstOrNull { it.typeEnum == AccountType.BANK }?.id
                ?: accounts.firstOrNull()?.id.orEmpty()
        )
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "Add Pre-Plan Expense" else "Edit Pre-Plan Expense",
                    style = MaterialTheme.typography.titleLarge
                )
                if (existing != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(existing) },
                        modifier = Modifier.testTag("preplan_delete_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete Pre-Plan Item",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("Expense Name (e.g. Home EMI, Light Bill)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preplan_title_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; errorMsg = null },
                        label = { Text("Planned Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("preplan_amount_input")
                    )
                    OutlinedTextField(
                        value = dueDayText,
                        onValueChange = { dueDayText = it.filter(Char::isDigit).take(2); errorMsg = null },
                        label = { Text("Due Day") },
                        placeholder = { Text("1-31") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("preplan_dueday_input")
                    )
                }

                // Recurrence Toggle (Auto-Repeat Monthly vs One-Time This Month)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (recurringMonthly) Icons.Outlined.EventRepeat else Icons.Outlined.PendingActions,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (recurringMonthly) "Auto-Repeat Every Month" else "Only This Month ($defaultYearMonth)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = if (recurringMonthly) "દર મહિને આપમેળે યાદીમાં આવશે" else "ફક્ત આ મહિના માટેનો પ્રી-પ્લાન",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = recurringMonthly,
                            onCheckedChange = { recurringMonthly = it },
                            modifier = Modifier.testTag("preplan_recurring_switch")
                        )
                    }
                }

                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.displayName) }
                        )
                    }
                }

                if (accounts.isNotEmpty()) {
                    Text("Default Bank / Cash Account", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts) { acct ->
                            FilterChip(
                                selected = defaultAccountId == acct.id,
                                onClick = { defaultAccountId = acct.id },
                                label = { Text(acct.name) }
                            )
                        }
                    }
                } else if (onQuickAddAccount != null) {
                    OutlinedButton(onClick = onQuickAddAccount, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Bank Account")
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val amt = amountText.trim().toDoubleOrNull()
                    val dueDay = dueDayText.trim().toLongOrNull() ?: 5L
                    if (cleanTitle.isEmpty()) {
                        errorMsg = "Please enter an expense name."
                        return@Button
                    }
                    if (amt == null || amt <= 0.0) {
                        errorMsg = "Please enter a valid amount greater than ₹0."
                        return@Button
                    }
                    val clampedDay = dueDay.coerceIn(1L, 31L)
                    val startYm = existing?.startYearMonth?.takeIf { it.length == 7 } ?: defaultYearMonth
                    onSave(
                        PrePlanExpense(
                            id = existing?.id.orEmpty(),
                            title = cleanTitle,
                            category = category.name,
                            plannedAmount = amt,
                            dueDayOfMonth = clampedDay,
                            recurringMonthly = recurringMonthly,
                            startYearMonth = startYm,
                            targetYearMonth = if (recurringMonthly) "" else defaultYearMonth,
                            defaultAccountId = defaultAccountId,
                            active = true,
                            notes = notes.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("preplan_save_btn")
            ) {
                Text(if (existing == null) "Save Pre-Plan" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun MarkPrePlanPaidDialog(
    item: PrePlanExpense,
    yearMonth: String,
    monthLabel: String,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onConfirmPaid: (
        actualAmount: Double,
        paidDate: String,
        logExpenseAndDeductBank: Boolean,
        accountId: String,
        accountName: String?,
        paymentMethod: PaymentMethod,
        notes: String
    ) -> Unit,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    val bankFirst = remember(accounts) {
        accounts.sortedBy {
            when (it.typeEnum) {
                AccountType.BANK -> 0
                AccountType.CASH -> 1
                AccountType.WALLET -> 2
                AccountType.DEMAT -> 3
            }
        }
    }
    var amountText by remember(item) {
        mutableStateOf(String.format(Locale.US, "%.0f", item.plannedAmount))
    }
    var paidDate by remember(yearMonth) {
        val today = InrFormatter.todayIso()
        val initial = if (today.startsWith(yearMonth)) {
            today
        } else {
            val day = item.dueDayOfMonth.coerceIn(1L, 28L).toString().padStart(2, '0')
            "$yearMonth-$day"
        }
        mutableStateOf(initial)
    }
    var logAndDeductBank by remember(bankFirst) { mutableStateOf(bankFirst.isNotEmpty()) }
    var selectedAccountId by remember(item, bankFirst) {
        mutableStateOf(
            item.defaultAccountId.takeIf { id -> bankFirst.any { it.id == id } }
                ?: bankFirst.firstOrNull()?.id.orEmpty()
        )
    }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.UPI) }
    var notes by remember { mutableStateOf(item.notes) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedAccount = bankFirst.firstOrNull { it.id == selectedAccountId }
    val parsedAmount = amountText.trim().toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Mark Paid • ${item.title}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "$monthLabel • Planned ${InrFormatter.format(item.plannedAmount)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Actual Paid Amount (₹)") },
                    supportingText = { Text("Editable if bill amount differed (e.g. Light Bill)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preplan_paid_amount_input")
                )

                OutlinedTextField(
                    value = paidDate,
                    onValueChange = { paidDate = it; errorMsg = null },
                    label = { Text("Paid Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Sync to Daily Expenses + Bank Balance Toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Log to Daily Expenses & Deduct Bank",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (logAndDeductBank) {
                                    "રોજિંદા ખર્ચમાં નોંધાશે અને બેંકમાંથી બાદ થશે"
                                } else {
                                    "ફક્ત પ્રી-પ્લાન ચેકલિસ્ટમાં Paid ટિક થશે"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = logAndDeductBank,
                            onCheckedChange = { logAndDeductBank = it; errorMsg = null },
                            modifier = Modifier.testTag("preplan_paid_bank_sync_switch")
                        )
                    }
                }

                if (logAndDeductBank) {
                    if (bankFirst.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Add a Bank or Cash account first, or switch off Bank Sync to mark checklist-only.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                onQuickAddAccount?.let { onAdd ->
                                    OutlinedButton(onClick = onAdd) { Text("+ Add Bank Account") }
                                }
                            }
                        }
                    } else {
                        Text("Deduct From Account", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(bankFirst) { acct ->
                                FilterChip(
                                    selected = selectedAccountId == acct.id,
                                    onClick = { selectedAccountId = acct.id },
                                    label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                                )
                            }
                        }

                        if (selectedAccount != null && parsedAmount > 0.0) {
                            val nextBal = selectedAccount.balance - parsedAmount
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = wealthColors.gold.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, wealthColors.gold.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(nextBal)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Text("Payment Mode", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(PaymentMethod.entries) { pm ->
                                FilterChip(
                                    selected = paymentMethod == pm,
                                    onClick = { paymentMethod = pm },
                                    label = { Text(pm.displayName) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Payment Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                errorMsg?.let { msg ->
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.trim().toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        errorMsg = "Enter a valid paid amount > ₹0."
                        return@Button
                    }
                    if (!Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(paidDate.trim())) {
                        errorMsg = "Date must be in YYYY-MM-DD format."
                        return@Button
                    }
                    if (logAndDeductBank && selectedAccount == null) {
                        errorMsg = "Select a Bank/Cash account or turn off Bank Sync."
                        return@Button
                    }
                    onConfirmPaid(
                        amt,
                        paidDate.trim(),
                        logAndDeductBank,
                        selectedAccount?.id.orEmpty(),
                        selectedAccount?.name,
                        paymentMethod,
                        notes.trim()
                    )
                },
                modifier = Modifier.testTag("preplan_confirm_paid_btn")
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirm Paid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
