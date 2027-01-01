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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.data.model.BusinessCategoryPresets
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.BusinessProfile
import com.example.data.model.BusinessProfileType
import com.example.data.model.PaymentMethod
import com.example.domain.InrFormatter
import com.example.ui.theme.LocalWealthColors

@Composable
internal fun AddEditBusinessProfileDialog(
    existing: BusinessProfile?,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (BusinessProfile) -> Unit,
    onDelete: ((BusinessProfile) -> Unit)? = null
) {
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

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var profileType by remember(existing) { mutableStateOf(existing?.profileTypeEnum ?: BusinessProfileType.BUSINESS) }
    var category by remember(existing) { mutableStateOf(existing?.category.orEmpty()) }
    var defaultAccountId by remember(existing) {
        mutableStateOf(existing?.defaultAccountId?.takeIf { it.isNotBlank() } ?: bankFirst.firstOrNull()?.id.orEmpty())
    }
    var ownerName by remember(existing) { mutableStateOf(existing?.ownerName.orEmpty()) }
    var phoneNumber by remember(existing) { mutableStateOf(existing?.phoneNumber.orEmpty()) }
    var address by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
    var upiId by remember(existing) { mutableStateOf(existing?.upiId.orEmpty()) }
    var billTerms by remember(existing) {
        mutableStateOf(existing?.billTerms?.ifBlank { BusinessProfile.DEFAULT_BILL_TERMS } ?: BusinessProfile.DEFAULT_BILL_TERMS)
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    val quickTemplates = listOf(
        Triple("Sound Business (સાઉન્ડ નો ધંધો)", BusinessProfileType.BUSINESS, "Sound & Events"),
        Triple("DJ / Event Lighting", BusinessProfileType.BUSINESS, "Sound & Events"),
        Triple("Shop / Retail", BusinessProfileType.BUSINESS, "Shop / Trade"),
        Triple("Part-Time / Freelance Job", BusinessProfileType.SIDE_JOB, "Side Job")
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (existing == null) "નવો ધંધો / જોબ ઉમેરો" else "ધંધો / જોબ સુધારો")
                    Text(
                        text = "Add Business or Side Job for P&L & Reports",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (existing != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(existing) },
                        modifier = Modifier.testTag("delete_business_profile_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete business",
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
                if (existing == null) {
                    Text(
                        text = "Quick Templates (ઝડપી પસંદગી)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(quickTemplates) { (tplName, tplType, tplCat) ->
                            FilterChip(
                                selected = name == tplName,
                                onClick = {
                                    name = tplName
                                    profileType = tplType
                                    category = tplCat
                                },
                                label = { Text(tplName) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Business / Job Name (ધંધાનું નામ) *") },
                    placeholder = { Text("e.g. Sound Business, DJ Service, Shop") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("business_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BusinessProfileType.entries.forEach { t ->
                        FilterChip(
                            selected = profileType == t,
                            onClick = { profileType = t },
                            label = { Text("${t.displayName} (${t.gujaratiLabel})") }
                        )
                    }
                }

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (e.g. Sound & Events, Transport)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (bankFirst.isNotEmpty()) {
                    Text(
                        text = "Default Main Bank Account (આવક જમા થવાનું ખાતું)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(bankFirst, key = { it.id }) { acct ->
                            FilterChip(
                                selected = defaultAccountId == acct.id,
                                onClick = { defaultAccountId = acct.id },
                                label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                            )
                        }
                    }
                }

                Text(
                    text = "ઓફિશિયલ બિલ માહિતી (Official PDF Bill Header)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { ownerName = it },
                    label = { Text("Owner / Prop. Name (માલિકનું નામ)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("business_owner_input")
                )

                OutlinedTextField(
                    value = phoneNumber,
                    onValueChange = { phoneNumber = it },
                    label = { Text("Business Mobile Number (બિઝનેસ મોબાઇલ) *") },
                    placeholder = { Text("+91 98765 43210") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("business_phone_input")
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Business Address (બિઝનેસ એડ્રેસ) *") },
                    placeholder = { Text("Shop / Village / City, Gujarat") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("business_address_input")
                )

                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("UPI ID for Customer Bill (Optional)") },
                    placeholder = { Text("yourname@upi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = billTerms,
                    onValueChange = { billTerms = it },
                    label = { Text("Bill Terms & Conditions (શરતો)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Internal Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        BusinessProfile(
                            id = existing?.id.orEmpty(),
                            name = name.trim(),
                            profileType = profileType.name,
                            category = category.trim().ifBlank { "General" },
                            defaultAccountId = defaultAccountId,
                            active = existing?.active ?: true,
                            notes = notes.trim(),
                            ownerName = ownerName.trim(),
                            phoneNumber = phoneNumber.trim(),
                            address = address.trim(),
                            upiId = upiId.trim(),
                            billTerms = billTerms.trim()
                        )
                    )
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_save_business_btn")
            ) {
                Text(if (existing == null) "Create" else "Update")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun AddEditBusinessEntryDialog(
    existing: BusinessEntry?,
    initialEntryType: BusinessEntryType,
    businesses: List<BusinessProfile>,
    defaultBusinessId: String?,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (BusinessEntry, BankAccount?) -> Unit,
    onDelete: ((BusinessEntry) -> Unit)? = null,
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

    var entryType by remember(existing, initialEntryType) {
        mutableStateOf(existing?.entryTypeEnum ?: initialEntryType)
    }
    var selectedBusinessId by remember(existing, defaultBusinessId, businesses) {
        mutableStateOf(
            existing?.businessId?.takeIf { it.isNotBlank() }
                ?: defaultBusinessId?.takeIf { id -> businesses.any { it.id == id } }
                ?: businesses.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedBusiness = businesses.firstOrNull { it.id == selectedBusinessId }

    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var amountText by remember(existing) {
        mutableStateOf(existing?.amount?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.0f", it) }.orEmpty())
    }
    var entryDate by remember(existing) {
        mutableStateOf(existing?.entryDate?.ifBlank { InrFormatter.todayIso() } ?: InrFormatter.todayIso())
    }
    val categoryPresets = if (entryType == BusinessEntryType.INCOME) {
        BusinessCategoryPresets.incomeCategories
    } else {
        BusinessCategoryPresets.expenseCategories
    }
    var category by remember(existing, entryType) {
        mutableStateOf(
            existing?.category?.takeIf { it.isNotBlank() && existing.entryTypeEnum == entryType }
                ?: categoryPresets.first()
        )
    }
    var paymentMethod by remember(existing) {
        mutableStateOf(existing?.paymentMethodEnum ?: PaymentMethod.UPI)
    }
    var syncedToBank by remember(existing) {
        mutableStateOf(existing?.syncedToBank ?: true)
    }
    var selectedAccountId by remember(existing, selectedBusiness, bankFirst) {
        mutableStateOf(
            existing?.linkedAccountId?.takeIf { it.isNotBlank() }
                ?: selectedBusiness?.defaultAccountId?.takeIf { id -> bankFirst.any { it.id == id } }
                ?: bankFirst.firstOrNull()?.id.orEmpty()
        )
    }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    LaunchedEffect(bankFirst) {
        if (bankFirst.none { it.id == selectedAccountId } && bankFirst.isNotEmpty()) {
            selectedAccountId = bankFirst.first().id
        }
    }

    val selectedAccount = bankFirst.firstOrNull { it.id == selectedAccountId }
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val dateValid = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(entryDate.trim())
    val bankRequirementMet = !syncedToBank || selectedAccount != null
    val canSave = selectedBusiness != null && title.isNotBlank() && parsedAmount > 0.0 && dateValid && bankRequirementMet
    val isIncome = entryType == BusinessEntryType.INCOME

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        when {
                            existing != null -> "એન્ટ્રી સુધારો (Edit Entry)"
                            isIncome -> "ધંધાની આવક ઉમેરો (Business Income)"
                            else -> "ધંધાનો ખર્ચ ઉમેરો (Business Expense)"
                        }
                    )
                    Text(
                        text = if (isIncome) {
                            "Auto-adds to Main Bank Balance & Business P&L"
                        } else {
                            "Deducts from Bank Balance & calculates Net Profit"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isIncome) wealthColors.profit else wealthColors.loss
                    )
                }
                if (existing != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(existing) },
                        modifier = Modifier.testTag("delete_business_entry_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Delete entry",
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
                // Entry Type Switcher (Income vs Expense)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BusinessEntryType.entries.forEach { t ->
                        FilterChip(
                            selected = entryType == t,
                            onClick = {
                                entryType = t
                                val presets = if (t == BusinessEntryType.INCOME) {
                                    BusinessCategoryPresets.incomeCategories
                                } else {
                                    BusinessCategoryPresets.expenseCategories
                                }
                                if (category !in presets) category = presets.first()
                            },
                            label = { Text("${t.displayName} (${t.gujaratiLabel})") },
                            modifier = Modifier.testTag("biz_entry_type_${t.name.lowercase()}")
                        )
                    }
                }

                // Business Selector
                if (businesses.size > 1) {
                    Text("Business / Job", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(businesses, key = { it.id }) { biz ->
                            FilterChip(
                                selected = selectedBusinessId == biz.id,
                                onClick = { selectedBusinessId = biz.id },
                                label = { Text(biz.name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(
                            if (isIncome) {
                                "Event / Client / Income Title *"
                            } else {
                                "Expense Title (e.g. Generator, Tempo, Helper) *"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("biz_entry_title_input")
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
                            .testTag("biz_entry_amount_input")
                    )
                    OutlinedTextField(
                        value = entryDate,
                        onValueChange = { entryDate = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        isError = !dateValid,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categoryPresets) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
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

                // Main Bank Balance Sync Card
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Outlined.AccountBalance,
                                    contentDescription = null,
                                    tint = if (isIncome) wealthColors.profit else wealthColors.loss,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = if (isIncome) {
                                            "મેન બેંક બેલેન્સમાં ઉમેરો"
                                        } else {
                                            "મેન બેંક/કેશમાંથી બાદ કરો"
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (isIncome) "Credit to selected Bank Account" else "Deduct from selected Bank/Cash",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = syncedToBank,
                                onCheckedChange = { syncedToBank = it },
                                modifier = Modifier.testTag("biz_sync_bank_switch")
                            )
                        }

                        if (syncedToBank) {
                            if (bankFirst.isEmpty()) {
                                Text(
                                    text = "Add a Bank or Cash account first to sync with Main Bank Balance.",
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
                                    items(bankFirst, key = { it.id }) { acct ->
                                        FilterChip(
                                            selected = selectedAccount?.id == acct.id,
                                            onClick = { selectedAccountId = acct.id },
                                            label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                                        )
                                    }
                                }
                                if (selectedAccount != null && parsedAmount > 0.0) {
                                    val delta = if (isIncome) parsedAmount else -parsedAmount
                                    val previewBal = selectedAccount.balance + delta
                                    Text(
                                        text = "${selectedAccount.name}: ${InrFormatter.format(selectedAccount.balance)} → ${InrFormatter.format(previewBal)} (${InrFormatter.formatSigned(delta)})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isIncome) wealthColors.profit else wealthColors.loss
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Recorded in Business P&L ledger only without changing Bank Balance.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Client Details (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val biz = selectedBusiness ?: return@Button
                    val acct = if (syncedToBank) selectedAccount else null
                    onSave(
                        BusinessEntry(
                            id = existing?.id.orEmpty(),
                            businessId = biz.id,
                            businessName = biz.name,
                            entryType = entryType.name,
                            title = title.trim(),
                            category = category.trim(),
                            amount = parsedAmount,
                            entryDate = entryDate.trim(),
                            paymentMethod = paymentMethod.name,
                            linkedAccountId = acct?.id.orEmpty(),
                            syncedToBank = syncedToBank && acct != null,
                            notes = notes.trim()
                        ),
                        acct
                    )
                },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_save_biz_entry_btn")
            ) {
                Text(
                    when {
                        existing != null -> "Update"
                        isIncome -> "Add Income"
                        else -> "Add Expense"
                    }
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
