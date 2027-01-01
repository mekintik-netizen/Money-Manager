package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.PriceSource
import com.example.data.model.TransactionType
import com.example.domain.FinancialCalculators
import com.example.domain.InrFormatter
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.PriceSourceBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneySmallStyle

private enum class DetailActionMode { OVERVIEW, UPDATE_PRICE, CASHFLOW, CORRECT }

@Composable
fun InvestmentDetailDialog(
    investment: Investment,
    transactions: List<InvestmentTransaction>,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onUpdateValuation: (Double, Double, PriceSource, String) -> Unit,
    onUpdateStatus: (InvestmentStatus) -> Unit,
    onRecordTransaction: (TransactionType, Double, Double, Double, Double, String, BankAccount?, String) -> Unit,
    onManualCorrection: (Investment, String) -> Unit,
    onDelete: () -> Unit,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    val prioritizedAccounts = remember(accounts) {
        accounts.sortedBy {
            when (it.typeEnum) {
                AccountType.BANK -> 0
                AccountType.DEMAT -> 1
                AccountType.CASH -> 2
                AccountType.WALLET -> 3
            }
        }
    }
    var mode by remember { mutableStateOf(DetailActionMode.OVERVIEW) }

    // Update price state
    var unitPriceText by remember { mutableStateOf(investment.currentUnitPrice.toString()) }
    var totalValText by remember { mutableStateOf(investment.currentValue.toString()) }
    var priceSource by remember { mutableStateOf(investment.priceSourceEnum) }
    var valDate by remember { mutableStateOf(InrFormatter.todayIso()) }

    // Cashflow tx state
    var txType by remember {
        mutableStateOf(
            if (investment.categoryEnum == InvestmentCategory.MUTUAL_FUND && investment.monthlySipAmount > 0.0) {
                TransactionType.SIP_INSTALLMENT
            } else {
                TransactionType.BUY
            }
        )
    }
    var txAmountText by remember {
        mutableStateOf(
            if (investment.monthlySipAmount > 0.0) investment.monthlySipAmount.toString() else ""
        )
    }
    var txUnitsText by remember { mutableStateOf("") }
    var txUnitPriceText by remember { mutableStateOf(investment.currentUnitPrice.toString()) }
    var txFeesText by remember { mutableStateOf("0") }
    var txDate by remember { mutableStateOf(InrFormatter.todayIso()) }
    var txNotes by remember { mutableStateOf("") }
    var selectedAccountId by remember {
        mutableStateOf(
            prioritizedAccounts.firstOrNull { it.id == investment.linkedAccountId }?.id
                ?: prioritizedAccounts.firstOrNull()?.id.orEmpty()
        )
    }
    LaunchedEffect(prioritizedAccounts) {
        if (prioritizedAccounts.none { it.id == selectedAccountId } && prioritizedAccounts.isNotEmpty()) {
            selectedAccountId = prioritizedAccounts.first().id
        }
    }
    val selectedAccount = prioritizedAccounts.firstOrNull { it.id == selectedAccountId }

    // Manual correction state
    var corrName by remember { mutableStateOf(investment.name) }
    var corrPrincipal by remember { mutableStateOf(investment.investedPrincipal.toString()) }
    var corrValue by remember { mutableStateOf(investment.currentValue.toString()) }
    var corrSip by remember { mutableStateOf(investment.monthlySipAmount.toString()) }
    var corrReason by remember { mutableStateOf("") }

    val holdingHistory = remember(transactions, investment.id) {
        transactions.filter { it.investmentId == investment.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(investment.name, style = MaterialTheme.typography.titleLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(investment.statusEnum)
                    PriceSourceBadge(investment.priceSourceEnum, investment.priceUpdatedDate)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Action Mode Selector
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = mode == DetailActionMode.OVERVIEW,
                            onClick = { mode = DetailActionMode.OVERVIEW },
                            label = { Text("Overview") }
                        )
                    }
                    item {
                        FilterChip(
                            selected = mode == DetailActionMode.CASHFLOW,
                            onClick = { mode = DetailActionMode.CASHFLOW },
                            label = { Text("Buy/Sell/SIP/Income") },
                            modifier = Modifier.testTag("detail_cashflow_tab")
                        )
                    }
                    item {
                        FilterChip(
                            selected = mode == DetailActionMode.UPDATE_PRICE,
                            onClick = { mode = DetailActionMode.UPDATE_PRICE },
                            label = { Text("Update Price") },
                            modifier = Modifier.testTag("detail_price_tab")
                        )
                    }
                    item {
                        FilterChip(
                            selected = mode == DetailActionMode.CORRECT,
                            onClick = { mode = DetailActionMode.CORRECT },
                            label = { Text("Correct") }
                        )
                    }
                }

                when (mode) {
                    DetailActionMode.OVERVIEW -> {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile("Invested Principal", InrFormatter.format(investment.investedPrincipal), modifier = Modifier.weight(1f))
                            MetricMiniTile("Current Value", InrFormatter.format(investment.currentValue), modifier = Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                "Unrealized P&L",
                                "${InrFormatter.formatSigned(investment.unrealizedProfit)} (${InrFormatter.formatPercent(investment.unrealizedProfitPercent, true)})",
                                valueColor = if (investment.unrealizedProfit >= 0) wealthColors.profit else wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                "Realized P&L",
                                InrFormatter.formatSigned(investment.realizedProfit),
                                valueColor = if (investment.realizedProfit >= 0) wealthColors.profit else wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile("Div/Int/Rent", InrFormatter.format(investment.incomeReceived), valueColor = wealthColors.gold, modifier = Modifier.weight(1f))
                            MetricMiniTile("Fees & Taxes", InrFormatter.format(investment.feesAndTaxes), modifier = Modifier.weight(1f))
                        }

                        if (investment.unitsOrQuantity > 0.0) {
                            Text(
                                text = "Units/Qty: ${InrFormatter.formatUnits(investment.unitsOrQuantity)}  •  Avg Buy: ${InrFormatter.format(investment.avgBuyPrice, true)}  •  Current: ${InrFormatter.format(investment.currentUnitPrice, true)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (investment.monthlySipAmount > 0.0) {
                            val est5Yr = FinancialCalculators.calculateLumpSum(investment.currentValue, investment.expectedReturnRate, 5.0).maturityValue +
                                FinancialCalculators.calculateSip(investment.monthlySipAmount, investment.expectedReturnRate, 5.0).maturityValue
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Monthly SIP: ${InrFormatter.format(investment.monthlySipAmount)} (Day ${investment.sipDayOfMonth})",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "5Y Est. Value @ ${investment.expectedReturnRate}%: ${InrFormatter.format(est5Yr)} (Estimate, not guaranteed)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // SIP / Holding Status Controls (Pause / Resume / Stop / Matured)
                        Text("Status Controls (Audit Logged)", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                InvestmentStatus.ACTIVE,
                                InvestmentStatus.PAUSED,
                                InvestmentStatus.STOPPED,
                                InvestmentStatus.MATURED,
                                InvestmentStatus.SOLD
                            ).forEach { st ->
                                item {
                                    FilterChip(
                                        selected = investment.statusEnum == st,
                                        onClick = { if (investment.statusEnum != st) onUpdateStatus(st) },
                                        label = { Text(st.displayName) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider()
                        Text("Audit & Transaction History (${holdingHistory.size})", style = MaterialTheme.typography.titleSmall)
                        if (holdingHistory.isEmpty()) {
                            Text(
                                "No transactions logged for this holding yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            holdingHistory.take(8).forEach { tx ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${tx.txTypeEnum.displayName} • ${tx.txDate}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            if (tx.notes.isNotBlank()) {
                                                Text(tx.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Text(
                                            InrFormatter.format(tx.amount),
                                            style = MoneySmallStyle
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DetailActionMode.UPDATE_PRICE -> {
                        Text(
                            "Update NAV, share price, or estimated market value. Never displays outdated prices as live.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (investment.unitsOrQuantity > 0.0) {
                            OutlinedTextField(
                                value = unitPriceText,
                                onValueChange = {
                                    unitPriceText = it
                                    val p = it.toDoubleOrNull()
                                    if (p != null) {
                                        totalValText = String.format(java.util.Locale.US, "%.2f", p * investment.unitsOrQuantity)
                                    }
                                },
                                label = { Text("New Unit Price / NAV (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = totalValText,
                            onValueChange = { totalValText = it },
                            label = { Text("New Total Current Value (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = valDate,
                            onValueChange = { valDate = it },
                            label = { Text("Valuation Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(PriceSource.entries) { src ->
                                FilterChip(
                                    selected = priceSource == src,
                                    onClick = { priceSource = src },
                                    label = { Text(src.displayName) }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val up = unitPriceText.toDoubleOrNull() ?: investment.currentUnitPrice
                                val tv = totalValText.toDoubleOrNull() ?: investment.currentValue
                                onUpdateValuation(up, tv, priceSource, valDate)
                                mode = DetailActionMode.OVERVIEW
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Valuation") }
                    }

                    DetailActionMode.CASHFLOW -> {
                        val cashflowTypes = listOf(
                            TransactionType.SIP_INSTALLMENT,
                            TransactionType.BUY,
                            TransactionType.SELL,
                            TransactionType.DIVIDEND,
                            TransactionType.INTEREST,
                            TransactionType.COUPON,
                            TransactionType.RENTAL,
                            TransactionType.FEE_TAX
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(cashflowTypes) { t ->
                                FilterChip(
                                    selected = txType == t,
                                    onClick = { txType = t },
                                    label = { Text(t.displayName) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = txAmountText,
                            onValueChange = { txAmountText = it },
                            label = { Text("Amount (₹ INR)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (txType in listOf(TransactionType.BUY, TransactionType.SIP_INSTALLMENT, TransactionType.SELL)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = txUnitsText,
                                    onValueChange = { txUnitsText = it },
                                    label = { Text("Units / Qty") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = txUnitPriceText,
                                    onValueChange = { txUnitPriceText = it },
                                    label = { Text("NAV / Price (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = txFeesText,
                                onValueChange = { txFeesText = it },
                                label = { Text("Brokerage/Tax (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = txDate,
                                onValueChange = { txDate = it },
                                label = { Text("Date") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        val isOutflow = txType in listOf(
                            TransactionType.SIP_INSTALLMENT,
                            TransactionType.BUY,
                            TransactionType.FEE_TAX
                        )
                        val parsedTxAmt = txAmountText.toDoubleOrNull() ?: 0.0
                        val parsedTxFees = txFeesText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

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
                                    text = if (isOutflow) {
                                        "Deduct from Bank Account (બેંક બેલેન્સમાંથી બાદ થશે)"
                                    } else {
                                        "Credit to Bank Account (બેંક બેલેન્સમાં જમા થશે)"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                if (prioritizedAccounts.isEmpty()) {
                                    Text(
                                        text = if (isOutflow) {
                                            "Add a Bank Account first so SIP & Buy amounts deduct strictly from Bank Balance (never from Salary)."
                                        } else {
                                            "Add a Bank Account to automatically deposit payout/sale proceeds."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = wealthColors.warning
                                    )
                                    if (onQuickAddAccount != null) {
                                        OutlinedButton(
                                            onClick = onQuickAddAccount,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Bank Account")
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
                                    if (selectedAccount != null && parsedTxAmt > 0.0) {
                                        val delta = when (txType) {
                                            TransactionType.BUY, TransactionType.SIP_INSTALLMENT -> -(parsedTxAmt + parsedTxFees)
                                            TransactionType.FEE_TAX -> -parsedTxAmt
                                            TransactionType.SELL -> (parsedTxAmt - parsedTxFees)
                                            else -> parsedTxAmt
                                        }
                                        val afterBal = selectedAccount.balance + delta
                                        Text(
                                            text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(afterBal)}" +
                                                if (afterBal < 0.0) " (Low balance)" else "",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (afterBal < 0.0) wealthColors.warning else wealthColors.profit
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = txNotes,
                            onValueChange = { txNotes = it },
                            label = { Text("Notes / Reference") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val amt = txAmountText.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    onRecordTransaction(
                                        txType,
                                        amt,
                                        txUnitsText.toDoubleOrNull() ?: 0.0,
                                        txUnitPriceText.toDoubleOrNull() ?: 0.0,
                                        txFeesText.toDoubleOrNull() ?: 0.0,
                                        txDate,
                                        selectedAccount,
                                        txNotes
                                    )
                                    mode = DetailActionMode.OVERVIEW
                                }
                            },
                            enabled = parsedTxAmt > 0.0 && (!isOutflow || selectedAccount != null),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (isOutflow) "Deduct & Record ${txType.displayName}"
                                else "Record ${txType.displayName}"
                            )
                        }
                    }

                    DetailActionMode.CORRECT -> {
                        OutlinedTextField(
                            value = corrName,
                            onValueChange = { corrName = it },
                            label = { Text("Holding Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = corrPrincipal,
                                onValueChange = { corrPrincipal = it },
                                label = { Text("Principal (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = corrValue,
                                onValueChange = { corrValue = it },
                                label = { Text("Current Val (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = corrSip,
                            onValueChange = { corrSip = it },
                            label = { Text("Monthly SIP Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = corrReason,
                            onValueChange = { corrReason = it },
                            label = { Text("Reason for Manual Correction (Audit Log)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val edited = investment.copy(
                                    name = corrName.ifBlank { investment.name },
                                    investedPrincipal = corrPrincipal.toDoubleOrNull() ?: investment.investedPrincipal,
                                    currentValue = corrValue.toDoubleOrNull() ?: investment.currentValue,
                                    monthlySipAmount = corrSip.toDoubleOrNull() ?: investment.monthlySipAmount
                                )
                                onManualCorrection(edited, corrReason)
                                mode = DetailActionMode.OVERVIEW
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Correction") }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Delete Holding") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
