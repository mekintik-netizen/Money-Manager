package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseCategory
import com.example.data.model.PaymentMethod
import com.example.domain.AttendanceCalculator
import com.example.domain.InrFormatter
import com.example.ui.theme.LocalWealthColors

fun expenseCategoryIcon(category: ExpenseCategory): ImageVector = when (category) {
    ExpenseCategory.GROCERIES -> Icons.Outlined.LocalGroceryStore
    ExpenseCategory.FOOD_DINING -> Icons.Outlined.Restaurant
    ExpenseCategory.TRANSPORT_FUEL -> Icons.Outlined.DirectionsCar
    ExpenseCategory.BILLS_UTILITIES -> Icons.Outlined.ReceiptLong
    ExpenseCategory.RENT_HOME -> Icons.Outlined.Home
    ExpenseCategory.HEALTH_MEDICAL -> Icons.Outlined.LocalHospital
    ExpenseCategory.SHOPPING -> Icons.Outlined.ShoppingBag
    ExpenseCategory.EDUCATION -> Icons.Outlined.School
    ExpenseCategory.ENTERTAINMENT -> Icons.Outlined.Movie
    ExpenseCategory.FAMILY_SOCIAL -> Icons.Outlined.Groups
    ExpenseCategory.EMI_LOAN -> Icons.Outlined.AccountBalance
    ExpenseCategory.OTHER -> Icons.Outlined.Category
}

fun expenseCategoryColor(category: ExpenseCategory): Color = when (category) {
    ExpenseCategory.GROCERIES -> Color(0xFF15803D)
    ExpenseCategory.FOOD_DINING -> Color(0xFFD97706)
    ExpenseCategory.TRANSPORT_FUEL -> Color(0xFF0284C7)
    ExpenseCategory.BILLS_UTILITIES -> Color(0xFF7C3AED)
    ExpenseCategory.RENT_HOME -> Color(0xFF0F766E)
    ExpenseCategory.HEALTH_MEDICAL -> Color(0xFFDC2626)
    ExpenseCategory.SHOPPING -> Color(0xFFDB2777)
    ExpenseCategory.EDUCATION -> Color(0xFF2563EB)
    ExpenseCategory.ENTERTAINMENT -> Color(0xFF9333EA)
    ExpenseCategory.FAMILY_SOCIAL -> Color(0xFFB45309)
    ExpenseCategory.EMI_LOAN -> Color(0xFF334155)
    ExpenseCategory.OTHER -> Color(0xFF64748B)
}

@Composable
fun AddEditExpenseDialog(
    existing: DailyExpense? = null,
    initialCategory: ExpenseCategory = ExpenseCategory.GROCERIES,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (DailyExpense, BankAccount?) -> Unit,
    onDelete: ((DailyExpense) -> Unit)? = null,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    val prioritizedAccounts = remember(accounts) {
        accounts.sortedBy {
            when (it.typeEnum) {
                AccountType.BANK -> 0
                AccountType.CASH -> 1
                AccountType.WALLET -> 2
                AccountType.DEMAT -> 3
            }
        }
    }

    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var amountText by remember(existing) {
        mutableStateOf(existing?.amount?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var category by remember(existing, initialCategory) {
        mutableStateOf(existing?.categoryEnum ?: initialCategory)
    }
    var customCategory by remember(existing) { mutableStateOf(existing?.customCategory.orEmpty()) }
    var paymentMethod by remember(existing) {
        mutableStateOf(existing?.paymentMethodEnum ?: PaymentMethod.UPI)
    }
    var expenseDate by remember(existing) {
        mutableStateOf(existing?.expenseDate?.ifBlank { InrFormatter.todayIso() } ?: InrFormatter.todayIso())
    }
    var selectedAccountId by remember(existing) {
        mutableStateOf(
            existing?.linkedAccountId?.takeIf { it.isNotBlank() }
                ?: prioritizedAccounts.firstOrNull()?.id.orEmpty()
        )
    }

    // Keep selection synced when accounts list loads or user adds a new Bank account inline
    LaunchedEffect(prioritizedAccounts, paymentMethod) {
        val currentMatch = prioritizedAccounts.firstOrNull { it.id == selectedAccountId }
        if (currentMatch == null && prioritizedAccounts.isNotEmpty()) {
            selectedAccountId = when (paymentMethod) {
                PaymentMethod.CASH -> prioritizedAccounts.firstOrNull { it.typeEnum == AccountType.CASH }?.id
                    ?: prioritizedAccounts.first().id
                else -> prioritizedAccounts.firstOrNull { it.typeEnum == AccountType.BANK }?.id
                    ?: prioritizedAccounts.first().id
            }
        }
    }

    val selectedAccount = prioritizedAccounts.firstOrNull { it.id == selectedAccountId }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    val parsedAmount = amountText.toDoubleOrNull()
    val validDate = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(expenseDate.trim())
    val canSave = title.isNotBlank() && parsedAmount != null && parsedAmount > 0.0 && validDate && selectedAccount != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Add Daily Expense (રોજિંદો ખર્ચ)" else "Edit Expense")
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
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹ INR)") },
                    placeholder = { Text("e.g. 250") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input")
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title / Item (e.g. Milk, Petrol, Electricity Bill)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_title_input")
                )

                Text("Category (કેટેગરી)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text("${cat.displayName} • ${cat.gujaratiLabel}") },
                            modifier = Modifier.testTag("expense_cat_chip_${cat.name.lowercase()}")
                        )
                    }
                }

                if (category == ExpenseCategory.OTHER) {
                    OutlinedTextField(
                        value = customCategory,
                        onValueChange = { customCategory = it },
                        label = { Text("Custom Category Name (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Payment Mode", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PaymentMethod.entries) { method ->
                        FilterChip(
                            selected = paymentMethod == method,
                            onClick = {
                                paymentMethod = method
                                // Smart account switch when toggling between Cash & Bank payment modes
                                if (method == PaymentMethod.CASH) {
                                    prioritizedAccounts.firstOrNull { it.typeEnum == AccountType.CASH }?.let {
                                        selectedAccountId = it.id
                                    }
                                } else {
                                    prioritizedAccounts.firstOrNull { it.typeEnum == AccountType.BANK }?.let {
                                        selectedAccountId = it.id
                                    }
                                }
                            },
                            label = { Text(method.displayName) },
                            modifier = Modifier.testTag("expense_pay_chip_${method.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = expenseDate,
                    onValueChange = { expenseDate = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = !validDate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_date_input")
                )

                // Mandatory Bank / Cash Balance Deduction Section (Never deducted from Salary)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Deduct from Bank / Cash Balance",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "બેંક બેલેન્સમાંથી જ ખર્ચ બાદ થશે (પગારમાંથી નહીં)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (prioritizedAccounts.isEmpty()) {
                            Text(
                                text = "Add a Bank or Cash Account first so daily expenses deduct directly from your Bank Balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = wealthColors.warning
                            )
                            if (onQuickAddAccount != null) {
                                OutlinedButton(
                                    onClick = onQuickAddAccount,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("expense_quick_add_account_btn")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Bank / Cash Account")
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(prioritizedAccounts, key = { it.id }) { acct ->
                                    FilterChip(
                                        selected = selectedAccount?.id == acct.id,
                                        onClick = { selectedAccountId = acct.id },
                                        label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                                    )
                                }
                            }
                            if (selectedAccount != null && parsedAmount != null && parsedAmount > 0.0) {
                                val effectiveAfter = if (existing != null && existing.deductedFromAccount && existing.linkedAccountId == selectedAccount.id) {
                                    selectedAccount.balance + existing.amount - parsedAmount
                                } else {
                                    selectedAccount.balance - parsedAmount
                                }
                                val previewColor = if (effectiveAfter < 0.0) wealthColors.warning else wealthColors.profit
                                Text(
                                    text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(effectiveAfter)}" +
                                        if (effectiveAfter < 0.0) " (Low balance)" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = previewColor
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null && onDelete != null) {
                    TextButton(
                        onClick = { onDelete(existing) },
                        modifier = Modifier.testTag("delete_expense_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (existing.deductedFromAccount) "Delete Expense & Refund Bank Account" else "Delete Expense",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = parsedAmount ?: return@Button
                    val acct = selectedAccount ?: return@Button
                    val item = DailyExpense(
                        id = existing?.id.orEmpty(),
                        title = title.trim(),
                        amount = amt,
                        category = category.name,
                        customCategory = if (category == ExpenseCategory.OTHER) customCategory.trim() else "",
                        paymentMethod = paymentMethod.name,
                        expenseDate = expenseDate.trim(),
                        linkedAccountId = acct.id,
                        deductedFromAccount = true,
                        notes = notes.trim()
                    )
                    onSave(item, acct)
                },
                enabled = canSave,
                modifier = Modifier.testTag("save_expense_btn")
            ) {
                Text(if (existing == null) "Deduct & Save" else "Update")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SetBudgetDialog(
    yearMonth: String,
    initialCategoryKey: String = ExpenseBudget.BUDGET_OVERALL_KEY,
    existingLimit: Double? = null,
    existingBudgetId: String? = null,
    onDismiss: () -> Unit,
    onSave: (String, Double) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    var selectedKey by remember(initialCategoryKey) { mutableStateOf(initialCategoryKey) }
    var limitText by remember(existingLimit) {
        mutableStateOf(existingLimit?.takeIf { it > 0 }?.toString().orEmpty())
    }
    val parsedLimit = limitText.toDoubleOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Set Monthly Budget (માસિક બજેટ)")
                Text(
                    text = AttendanceCalculator.formatMonthLabel(yearMonth),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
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
                Text("Budget Scope", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedKey == ExpenseBudget.BUDGET_OVERALL_KEY,
                            onClick = { selectedKey = ExpenseBudget.BUDGET_OVERALL_KEY },
                            label = { Text("Overall Monthly (કુલ)") },
                            modifier = Modifier.testTag("budget_scope_overall")
                        )
                    }
                    items(ExpenseCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedKey == cat.name,
                            onClick = { selectedKey = cat.name },
                            label = { Text("${cat.displayName} • ${cat.gujaratiLabel}") }
                        )
                    }
                }

                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text("Monthly Limit (₹ INR)") },
                    placeholder = { Text("e.g. 25000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("budget_limit_input")
                )

                if (existingBudgetId != null && onDelete != null) {
                    TextButton(onClick = { onDelete(existingBudgetId) }) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Remove Budget Limit", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lim = parsedLimit ?: return@Button
                    onSave(selectedKey, lim)
                },
                enabled = parsedLimit != null && parsedLimit > 0.0,
                modifier = Modifier.testTag("save_budget_btn")
            ) {
                Text("Save Budget")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
