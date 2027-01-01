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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import com.example.data.model.CompoundingFrequency
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentStatus
import com.example.data.model.PriceSource
import com.example.domain.FinancialCalculators
import com.example.domain.InrFormatter
import com.example.ui.theme.LocalWealthColors

@Composable
fun AddInvestmentDialog(
    initialCategory: InvestmentCategory = InvestmentCategory.MUTUAL_FUND,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (Investment, BankAccount?) -> Unit,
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

    var category by remember { mutableStateOf(initialCategory) }
    var name by remember { mutableStateOf("") }
    var subType by remember { mutableStateOf("") }
    var customCategory by remember { mutableStateOf("") }
    var symbol by remember { mutableStateOf("") }
    var exchange by remember { mutableStateOf("NSE") }
    var institution by remember { mutableStateOf("") }
    var accountRef by remember { mutableStateOf("") }
    var principalText by remember { mutableStateOf("") }
    var currentValText by remember { mutableStateOf("") }
    var unitsText by remember { mutableStateOf("") }
    var buyPriceText by remember { mutableStateOf("") }
    var currentUnitPriceText by remember { mutableStateOf("") }
    var monthlySipText by remember { mutableStateOf("") }
    var sipDayText by remember { mutableStateOf("5") }
    var expectedReturnText by remember { mutableStateOf("12") }
    var feesText by remember { mutableStateOf("0") }
    var employerContribText by remember { mutableStateOf("0") }
    var rentalText by remember { mutableStateOf("0") }
    var compounding by remember { mutableStateOf(CompoundingFrequency.QUARTERLY) }
    var startDate by remember { mutableStateOf(InrFormatter.todayIso()) }
    var maturityDate by remember { mutableStateOf("") }
    var priceSource by remember { mutableStateOf(PriceSource.MANUAL) }
    var notes by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(prioritizedAccounts.firstOrNull()?.id.orEmpty()) }

    LaunchedEffect(prioritizedAccounts) {
        if (prioritizedAccounts.none { it.id == selectedAccountId } && prioritizedAccounts.isNotEmpty()) {
            selectedAccountId = prioritizedAccounts.first().id
        }
    }
    val selectedAccount = prioritizedAccounts.firstOrNull { it.id == selectedAccountId }

    val previewUnits = unitsText.toDoubleOrNull() ?: 0.0
    val previewBuyPrice = buyPriceText.toDoubleOrNull() ?: 0.0
    val previewPrincipal = principalText.toDoubleOrNull() ?: (previewUnits * previewBuyPrice)
    val previewFees = feesText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalInitialDebit = previewPrincipal.coerceAtLeast(0.0) + previewFees
    val needsBankAccount = totalInitialDebit > 0.0 || (monthlySipText.toDoubleOrNull() ?: 0.0) > 0.0

    val subTypePresets = when (category) {
        InvestmentCategory.MUTUAL_FUND -> listOf("Monthly SIP", "Lump Sum", "ELSS Tax Saver", "Index Fund", "Debt Fund")
        InvestmentCategory.STOCK -> listOf("Large Cap", "Mid Cap", "Small Cap", "ETF")
        InvestmentCategory.GOLD_SILVER -> listOf("Physical Gold", "Digital Gold", "Gold ETF", "Silver")
        InvestmentCategory.FD_RD -> listOf("Fixed Deposit (FD)", "Recurring Deposit (RD)")
        InvestmentCategory.RETIREMENT -> listOf("PPF", "EPF", "NPS Tier 1", "NPS Tier 2")
        InvestmentCategory.BONDS_GOVT -> listOf("Govt Bond", "Corporate Bond", "RBI Floating Rate", "Post Office", "NSC", "SGB")
        InvestmentCategory.REAL_ESTATE -> listOf("Residential Property", "Land / Plot", "Commercial Property")
        InvestmentCategory.CUSTOM -> listOf("Custom Asset")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add New Investment") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Asset Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(InvestmentCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                subType = ""
                                expectedReturnText = when (cat) {
                                    InvestmentCategory.FD_RD -> "7.25"
                                    InvestmentCategory.RETIREMENT -> "8.1"
                                    InvestmentCategory.BONDS_GOVT -> "7.5"
                                    InvestmentCategory.GOLD_SILVER -> "9.5"
                                    else -> "12"
                                }
                            },
                            label = { Text(cat.shortLabel) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(subTypePresets) { preset ->
                        FilterChip(
                            selected = subType == preset,
                            onClick = { subType = preset },
                            label = { Text(preset) }
                        )
                    }
                }

                if (category == InvestmentCategory.CUSTOM) {
                    OutlinedTextField(
                        value = customCategory,
                        onValueChange = { customCategory = it },
                        label = { Text("Custom Category Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(
                            when (category) {
                                InvestmentCategory.MUTUAL_FUND -> "Mutual Fund Name *"
                                InvestmentCategory.STOCK -> "Company / Stock Name *"
                                InvestmentCategory.GOLD_SILVER -> "Gold / Silver Asset Name *"
                                InvestmentCategory.FD_RD -> "FD / RD Title *"
                                InvestmentCategory.RETIREMENT -> "PPF / EPF / NPS Account Name *"
                                InvestmentCategory.BONDS_GOVT -> "Bond / Govt Scheme Name *"
                                InvestmentCategory.REAL_ESTATE -> "Property / Asset Name *"
                                InvestmentCategory.CUSTOM -> "Asset Name *"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_investment_name_input")
                )

                if (category == InvestmentCategory.STOCK) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = symbol,
                            onValueChange = { symbol = it },
                            label = { Text("Symbol (e.g. TCS)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = exchange,
                            onValueChange = { exchange = it },
                            label = { Text("Exchange") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }

                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = {
                        Text(
                            when (category) {
                                InvestmentCategory.FD_RD -> "Bank Name"
                                InvestmentCategory.MUTUAL_FUND -> "AMC / Platform"
                                InvestmentCategory.STOCK -> "Broker / Demat"
                                else -> "Institution / Issuer (Optional)"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (category in listOf(InvestmentCategory.MUTUAL_FUND, InvestmentCategory.STOCK, InvestmentCategory.GOLD_SILVER)) {
                    val unitLabel = when (category) {
                        InvestmentCategory.MUTUAL_FUND -> "Units Purchased"
                        InvestmentCategory.STOCK -> "Quantity (Shares)"
                        else -> "Quantity (Grams)"
                    }
                    val priceLabel = when (category) {
                        InvestmentCategory.MUTUAL_FUND -> "Buy NAV (₹)"
                        InvestmentCategory.STOCK -> "Buy Price (₹)"
                        else -> "Buy Price / g (₹)"
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unitsText,
                            onValueChange = { unitsText = it },
                            label = { Text(unitLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = buyPriceText,
                            onValueChange = { buyPriceText = it },
                            label = { Text(priceLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = currentUnitPriceText,
                        onValueChange = { currentUnitPriceText = it },
                        label = { Text("Current NAV / Price per Unit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = principalText,
                        onValueChange = { principalText = it },
                        label = { Text("Invested Principal (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_investment_principal_input")
                    )
                    OutlinedTextField(
                        value = currentValText,
                        onValueChange = { currentValText = it },
                        label = { Text("Current Value (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (category == InvestmentCategory.MUTUAL_FUND ||
                    (category == InvestmentCategory.FD_RD && subType.contains("RD", ignoreCase = true)) ||
                    category == InvestmentCategory.RETIREMENT
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = monthlySipText,
                            onValueChange = { monthlySipText = it },
                            label = { Text("Monthly SIP / RD (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = sipDayText,
                            onValueChange = { sipDayText = it },
                            label = { Text("Day (1-28)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = expectedReturnText,
                        onValueChange = { expectedReturnText = it },
                        label = { Text("Exp. Return / Rate %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = feesText,
                        onValueChange = { feesText = it },
                        label = { Text("Brokerage / Exp (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (category == InvestmentCategory.RETIREMENT) {
                    OutlinedTextField(
                        value = employerContribText,
                        onValueChange = { employerContribText = it },
                        label = { Text("Employer Contribution (EPF/NPS ₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (category == InvestmentCategory.REAL_ESTATE) {
                    OutlinedTextField(
                        value = rentalText,
                        onValueChange = { rentalText = it },
                        label = { Text("Monthly Rental Income (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (category == InvestmentCategory.FD_RD || category == InvestmentCategory.BONDS_GOVT) {
                    Text("Compounding Frequency", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CompoundingFrequency.entries) { comp ->
                            FilterChip(
                                selected = compounding == comp,
                                onClick = { compounding = comp },
                                label = { Text(comp.displayName) }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startDate,
                        onValueChange = { startDate = it },
                        label = { Text("Start Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maturityDate,
                        onValueChange = { maturityDate = it },
                        label = { Text("Maturity Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = accountRef,
                    onValueChange = { accountRef = it },
                    label = { Text("Folio / Receipt / UAN / PRAN (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Valuation Price Source (Never fakes live prices)", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PriceSource.entries) { src ->
                        FilterChip(
                            selected = priceSource == src,
                            onClick = { priceSource = src },
                            label = { Text(src.displayName) }
                        )
                    }
                }

                // Mandatory Bank Account Debit Section (SIP & Investments deduct from Bank Balance, NEVER Salary)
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
                            text = "Deduct SIP / Investment from Bank Account",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "SIP અને રોકાણ બેંક બેલેન્સમાંથી જ બાદ થશે (પગારમાંથી નહીં)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (prioritizedAccounts.isEmpty()) {
                            Text(
                                text = "Add a Bank Account first so SIP & investment purchases deduct directly from your Bank Balance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = wealthColors.warning
                            )
                            if (onQuickAddAccount != null) {
                                OutlinedButton(
                                    onClick = onQuickAddAccount,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invest_quick_add_account_btn")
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
                            if (selectedAccount != null && totalInitialDebit > 0.0) {
                                val afterBal = selectedAccount.balance - totalInitialDebit
                                Text(
                                    text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(afterBal)}" +
                                        if (afterBal < 0.0) " (Low balance)" else "",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (afterBal < 0.0) wealthColors.warning else wealthColors.profit
                                )
                            } else if (selectedAccount != null) {
                                Text(
                                    text = "Linked to ${selectedAccount.name} for future SIP installments.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val units = unitsText.toDoubleOrNull() ?: 0.0
                    val buyPrice = buyPriceText.toDoubleOrNull() ?: 0.0
                    val currUnitPrice = currentUnitPriceText.toDoubleOrNull() ?: buyPrice
                    val rawPrincipal = principalText.toDoubleOrNull() ?: (units * buyPrice)
                    val rate = expectedReturnText.toDoubleOrNull() ?: 12.0

                    // Auto-estimate FD maturity value if user didn't enter custom currentValue
                    val autoCurrentVal = when {
                        currentValText.toDoubleOrNull() != null -> currentValText.toDouble()
                        units > 0.0 && currUnitPrice > 0.0 -> units * currUnitPrice
                        category == InvestmentCategory.FD_RD && maturityDate.length == 10 && rawPrincipal > 0.0 -> {
                            val days = InrFormatter.daysBetween(startDate, maturityDate).coerceAtLeast(1L)
                            val yrs = days / 365.0
                            FinancialCalculators.calculateFd(rawPrincipal, rate, yrs, compounding).maturityValue
                        }
                        else -> rawPrincipal
                    }

                    val inv = Investment(
                        name = name.trim(),
                        category = category.name,
                        subType = subType.ifBlank { subTypePresets.first() },
                        customCategory = customCategory.trim(),
                        symbol = symbol.trim().uppercase(),
                        exchange = if (category == InvestmentCategory.STOCK) exchange.trim().uppercase() else "",
                        institution = institution.trim(),
                        accountRef = accountRef.trim(),
                        status = InvestmentStatus.ACTIVE.name,
                        priceSource = priceSource.name,
                        priceUpdatedDate = InrFormatter.todayIso(),
                        investedPrincipal = rawPrincipal.coerceAtLeast(0.0),
                        currentValue = autoCurrentVal.coerceAtLeast(0.0),
                        feesAndTaxes = feesText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        unitsOrQuantity = units.coerceAtLeast(0.0),
                        avgBuyPrice = if (buyPrice > 0.0) buyPrice else if (units > 0.0) rawPrincipal / units else 0.0,
                        currentUnitPrice = currUnitPrice.coerceAtLeast(0.0),
                        monthlySipAmount = monthlySipText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        expectedReturnRate = rate,
                        employerContribution = employerContribText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        monthlyRentalIncome = rentalText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                        additionalExpenses = if (category == InvestmentCategory.REAL_ESTATE) (feesText.toDoubleOrNull() ?: 0.0) else 0.0,
                        compounding = compounding.name,
                        startDate = startDate.ifBlank { InrFormatter.todayIso() },
                        maturityDate = maturityDate.trim(),
                        sipDayOfMonth = sipDayText.toLongOrNull()?.coerceIn(1L, 28L) ?: 5L,
                        notes = notes.trim()
                    )
                    onSave(inv, selectedAccount)
                },
                enabled = name.isNotBlank() && (!needsBankAccount || selectedAccount != null),
                modifier = Modifier.testTag("confirm_add_investment_btn")
            ) {
                Text(if (totalInitialDebit > 0.0) "Deduct & Save" else "Save Investment")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
