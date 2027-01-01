package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.IncomeSource
import com.example.data.model.MonthlyIncome
import com.example.data.model.PendingSalaryApproval
import com.example.domain.InrFormatter
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle

private enum class IncomeDepositMode(val label: String) {
    BANK_DEPOSIT("Bank Deposit (બેંક ડિપોઝિટ)"),
    CASH_WALLET("Cash / Wallet"),
    RECORD_ONLY("Record Only")
}

@Composable
fun SalaryApprovalBannerCard(
    pending: PendingSalaryApproval,
    onApproveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val wealthColors = LocalWealthColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = wealthColors.gold.copy(alpha = 0.12f),
        border = BorderStroke(1.2.dp, wealthColors.gold.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("salary_approval_banner_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(wealthColors.gold.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountBalance,
                            contentDescription = "Approve Salary to Bank",
                            tint = wealthColors.gold,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (pending.isFirstOfMonth) {
                                "1 તારીખ • પગાર મંજૂર કરો"
                            } else {
                                "પગાર બેંકમાં જમા કરો (Salary Approval)"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (pending.totalSalaryAdvance > 0.0) {
                                "${pending.monthLabel} • Gross ${InrFormatter.format(pending.grossPayableSalary)} − ઉપાડ ${InrFormatter.format(pending.totalSalaryAdvance)}"
                            } else {
                                "${pending.monthLabel} Salary • Approve to auto-add to Bank Balance"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = InrFormatter.format(pending.payableSalary),
                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                        color = wealthColors.profit
                    )
                    if (pending.totalSalaryAdvance > 0.0) {
                        Text(
                            text = "બાકી રકમ (Net)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = onApproveClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("approve_salary_banner_btn")
            ) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (pending.totalSalaryAdvance > 0.0) {
                        "Approve Remaining ${InrFormatter.format(pending.payableSalary)} to Bank"
                    } else {
                        "Approve & Add to Bank (બેંકમાં ઉમેરો)"
                    }
                )
            }
        }
    }
}

@Composable
fun ApproveSalaryToBankDialog(
    yearMonth: String,
    monthLabel: String,
    defaultAmount: Double,
    accounts: List<BankAccount>,
    grossSalaryAmount: Double = defaultAmount,
    totalSalaryAdvance: Double = 0.0,
    advanceCount: Int = 0,
    onDismiss: () -> Unit,
    onConfirmApprove: (Double, BankAccount, String) -> Unit,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    val bankFirstAccounts = remember(accounts) {
        accounts.sortedBy {
            when (it.typeEnum) {
                AccountType.BANK -> 0
                AccountType.CASH -> 1
                AccountType.WALLET -> 2
                AccountType.DEMAT -> 3
            }
        }
    }

    var amountText by remember(yearMonth, defaultAmount) {
        mutableStateOf(if (defaultAmount > 0.0) String.format(java.util.Locale.US, "%.0f", defaultAmount) else "")
    }
    var selectedAccountId by remember {
        mutableStateOf(bankFirstAccounts.firstOrNull()?.id.orEmpty())
    }
    var notes by remember(yearMonth, totalSalaryAdvance) {
        mutableStateOf(
            if (totalSalaryAdvance > 0.0) {
                "Net salary after deducting ${InrFormatter.format(totalSalaryAdvance)} advance ($advanceCount entries)"
            } else ""
        )
    }

    LaunchedEffect(bankFirstAccounts) {
        if (bankFirstAccounts.none { it.id == selectedAccountId } && bankFirstAccounts.isNotEmpty()) {
            selectedAccountId = bankFirstAccounts.first().id
        }
    }

    val selectedAccount = bankFirstAccounts.firstOrNull { it.id == selectedAccountId }
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val canApprove = parsedAmount > 0.0 && selectedAccount != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("પગાર મંજૂર કરો • Approve Salary")
                Text(
                    text = "$monthLabel → Auto-Credit Remaining Salary to Bank",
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
                if (totalSalaryAdvance > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = wealthColors.gold.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, wealthColors.gold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "પગાર અને ઉપાડની ગણતરી (Advance Deduction)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = wealthColors.gold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Attendance Salary", style = MaterialTheme.typography.bodySmall)
                                Text(InrFormatter.format(grossSalaryAmount), style = MaterialTheme.typography.bodySmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Less: Advance / ઉપાડ ($advanceCount)", style = MaterialTheme.typography.bodySmall, color = wealthColors.loss)
                                Text("-${InrFormatter.format(totalSalaryAdvance)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = wealthColors.loss)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("બાકી રકમ (Net to Bank)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    InrFormatter.format(defaultAmount),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = wealthColors.profit
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Once approved, this salary amount will be automatically added to your selected Bank Account balance. Expenses & SIP always deduct from Bank Balance.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = {
                        Text(
                            if (totalSalaryAdvance > 0.0) {
                                "Remaining Salary to Credit (બાકી રકમ ₹) *"
                            } else {
                                "Salary Amount to Credit (₹ INR) *"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("approve_salary_amount_input")
                )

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
                        Text(
                            text = "Select Bank Account (કયા બેંક ખાતામાં જમા કરવો?)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (bankFirstAccounts.isEmpty()) {
                            Text(
                                text = "Add a Bank Account first so your approved salary credits directly to Bank Balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = wealthColors.warning
                            )
                            if (onQuickAddAccount != null) {
                                OutlinedButton(
                                    onClick = onQuickAddAccount,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("salary_quick_add_account_btn")
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Bank Account")
                                }
                            }
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(bankFirstAccounts, key = { it.id }) { acct ->
                                    FilterChip(
                                        selected = selectedAccount?.id == acct.id,
                                        onClick = { selectedAccountId = acct.id },
                                        label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                                    )
                                }
                            }
                            if (selectedAccount != null && parsedAmount > 0.0) {
                                val newBalance = selectedAccount.balance + parsedAmount
                                Text(
                                    text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(newBalance)} (+${InrFormatter.format(parsedAmount)})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = wealthColors.profit
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    placeholder = { Text("e.g. 1st of month salary credit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val acct = selectedAccount ?: return@Button
                    if (parsedAmount > 0.0) {
                        onConfirmApprove(parsedAmount, acct, notes.trim())
                    }
                },
                enabled = canApprove,
                modifier = Modifier.testTag("confirm_approve_salary_btn")
            ) {
                Text("Approve & Credit")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddEditIncomeDialog(
    existing: MonthlyIncome? = null,
    defaultYearMonth: String = InrFormatter.currentYearMonth(),
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (MonthlyIncome, BankAccount?) -> Unit,
    onDelete: ((MonthlyIncome) -> Unit)? = null,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    val bankAccounts = remember(accounts) { accounts.filter { it.typeEnum == AccountType.BANK } }
    val cashWalletAccounts = remember(accounts) {
        accounts.filter { it.typeEnum == AccountType.CASH || it.typeEnum == AccountType.WALLET }
    }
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

    val defaultDate = remember(existing, defaultYearMonth) {
        val today = InrFormatter.todayIso()
        existing?.incomeDate?.ifBlank { today }
            ?: if (today.startsWith(defaultYearMonth)) today else "$defaultYearMonth-01"
    }

    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var amountText by remember(existing) {
        mutableStateOf(existing?.amount?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var source by remember(existing) {
        mutableStateOf(existing?.sourceEnum ?: IncomeSource.OTHER)
    }
    var customSource by remember(existing) { mutableStateOf(existing?.customSource.orEmpty()) }
    var incomeDate by remember(existing) { mutableStateOf(defaultDate) }

    val initialMode = remember(existing, accounts) {
        if (existing == null) {
            IncomeDepositMode.BANK_DEPOSIT
        } else if (!existing.creditedToAccount || existing.linkedAccountId.isBlank()) {
            IncomeDepositMode.RECORD_ONLY
        } else {
            val linked = accounts.firstOrNull { it.id == existing.linkedAccountId }
            if (linked?.typeEnum == AccountType.CASH || linked?.typeEnum == AccountType.WALLET) {
                IncomeDepositMode.CASH_WALLET
            } else {
                IncomeDepositMode.BANK_DEPOSIT
            }
        }
    }

    var depositMode by remember(existing) { mutableStateOf(initialMode) }
    var selectedAccountId by remember(existing) {
        mutableStateOf(
            existing?.linkedAccountId?.takeIf { it.isNotBlank() }
                ?: bankAccounts.firstOrNull()?.id
                ?: prioritizedAccounts.firstOrNull()?.id.orEmpty()
        )
    }

    val availableAccountsForMode = remember(depositMode, bankAccounts, cashWalletAccounts, prioritizedAccounts) {
        when (depositMode) {
            IncomeDepositMode.BANK_DEPOSIT -> if (bankAccounts.isNotEmpty()) bankAccounts else prioritizedAccounts
            IncomeDepositMode.CASH_WALLET -> if (cashWalletAccounts.isNotEmpty()) cashWalletAccounts else prioritizedAccounts
            IncomeDepositMode.RECORD_ONLY -> emptyList()
        }
    }

    LaunchedEffect(availableAccountsForMode, depositMode) {
        if (depositMode != IncomeDepositMode.RECORD_ONLY && availableAccountsForMode.isNotEmpty()) {
            if (availableAccountsForMode.none { it.id == selectedAccountId }) {
                selectedAccountId = availableAccountsForMode.first().id
            }
        }
    }

    val selectedAccount = availableAccountsForMode.firstOrNull { it.id == selectedAccountId }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val dateValid = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(incomeDate.trim())
    val accountRequirementMet = depositMode == IncomeDepositMode.RECORD_ONLY || selectedAccount != null
    val canSave = title.isNotBlank() && parsedAmount > 0.0 && dateValid && accountRequirementMet

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (existing == null) "અન્ય આવક / બેંક ડિપોઝિટ" else "Edit Income / Deposit")
                    Text(
                        text = "Add Other Income & Auto-Add to Bank Balance",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (existing != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(existing) },
                        modifier = Modifier.testTag("delete_income_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete income",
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
                    onValueChange = { title = it },
                    label = { Text("Income Title (e.g. Shop Income, Bonus, Freelance) *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("income_amount_input")
                    )
                    OutlinedTextField(
                        value = incomeDate,
                        onValueChange = { incomeDate = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        isError = !dateValid,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Income Source (આવકનો સ્ત્રોત)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(IncomeSource.entries) { src ->
                        FilterChip(
                            selected = source == src,
                            onClick = { source = src },
                            label = { Text("${src.displayName} • ${src.gujaratiLabel}") }
                        )
                    }
                }

                if (source == IncomeSource.OTHER) {
                    OutlinedTextField(
                        value = customSource,
                        onValueChange = { customSource = it },
                        label = { Text("Custom Source Name (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Deposit Mode Selector (Bank Deposit default ON -> auto-adds to Bank Balance!)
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Payments,
                                contentDescription = null,
                                tint = wealthColors.profit,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Deposit Mode (ક્યાં જમા થશે?)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(IncomeDepositMode.entries) { modeOption ->
                                FilterChip(
                                    selected = depositMode == modeOption,
                                    onClick = { depositMode = modeOption },
                                    label = { Text(modeOption.label) },
                                    modifier = Modifier.testTag("income_mode_${modeOption.name.lowercase()}")
                                )
                            }
                        }

                        if (depositMode != IncomeDepositMode.RECORD_ONLY) {
                            if (availableAccountsForMode.isEmpty()) {
                                Text(
                                    text = "Add a Bank Account so your Bank Deposit automatically increases your Bank Balance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = wealthColors.warning
                                )
                                if (onQuickAddAccount != null) {
                                    OutlinedButton(
                                        onClick = onQuickAddAccount,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("income_quick_add_account_btn")
                                    ) {
                                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Add Bank Account")
                                    }
                                }
                            } else {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(availableAccountsForMode, key = { it.id }) { acct ->
                                        FilterChip(
                                            selected = selectedAccount?.id == acct.id,
                                            onClick = { selectedAccountId = acct.id },
                                            label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                                        )
                                    }
                                }
                                if (selectedAccount != null && parsedAmount > 0.0) {
                                    val newBalance = if (existing != null && existing.creditedToAccount && existing.linkedAccountId == selectedAccount.id) {
                                        selectedAccount.balance - existing.amount + parsedAmount
                                    } else {
                                        selectedAccount.balance + parsedAmount
                                    }
                                    Text(
                                        text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(newBalance)} (+${InrFormatter.format(parsedAmount)})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = wealthColors.profit
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Logged in report without modifying Bank/Cash account balance.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val acct = if (depositMode != IncomeDepositMode.RECORD_ONLY) selectedAccount else null
                    val result = MonthlyIncome(
                        id = existing?.id.orEmpty(),
                        title = title.trim(),
                        amount = parsedAmount,
                        source = source.name,
                        customSource = customSource.trim(),
                        incomeDate = incomeDate.trim(),
                        linkedAccountId = acct?.id.orEmpty(),
                        creditedToAccount = acct != null,
                        notes = notes.trim()
                    )
                    onSave(result, acct)
                },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_save_income_btn")
            ) {
                Text(
                    when {
                        existing != null -> "Update"
                        depositMode == IncomeDepositMode.BANK_DEPOSIT -> "Add to Bank"
                        else -> "Save Income"
                    }
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
