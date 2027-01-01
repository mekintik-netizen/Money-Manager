package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BankAccount
import com.example.data.model.BusinessProfile
import com.example.data.model.DraftOrderExpense
import com.example.data.model.PaymentMethod
import com.example.data.model.SoundBillType
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderPresets
import com.example.data.model.SoundOrderStatus
import com.example.domain.InrFormatter
import com.example.domain.SoundOrderBillData
import com.example.domain.SoundOrderBillPdfGenerator
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddEditSoundOrderDialog(
    existingOrder: SoundOrder?,
    existingExpenses: List<SoundOrderExpense>,
    businesses: List<BusinessProfile>,
    defaultBusinessId: String?,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onSave: (SoundOrder, List<DraftOrderExpense>) -> Unit,
    onDelete: (() -> Unit)? = null,
    onQuickAddAccount: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val initialBusiness = businesses.firstOrNull { it.id == (existingOrder?.businessId ?: defaultBusinessId) }
        ?: businesses.firstOrNull()

    var selectedBusinessId by remember { mutableStateOf(initialBusiness?.id ?: "") }
    var orderTitle by remember { mutableStateOf(existingOrder?.orderTitle ?: "") }
    var clientName by remember { mutableStateOf(existingOrder?.clientName ?: "") }
    var clientPhone by remember { mutableStateOf(existingOrder?.clientPhone ?: "") }
    var serviceDetails by remember { mutableStateOf(existingOrder?.serviceDetails ?: "") }
    var venue by remember { mutableStateOf(existingOrder?.venue ?: "") }
    var eventDate by remember { mutableStateOf(existingOrder?.eventDate?.ifBlank { InrFormatter.todayIso() } ?: InrFormatter.todayIso()) }
    var status by remember { mutableStateOf(existingOrder?.statusEnum ?: SoundOrderStatus.COMPLETED) }
    var totalAmountText by remember {
        mutableStateOf(
            existingOrder?.totalAmount?.takeIf { it > 0.0 }?.let { formatPlainAmount(it) } ?: ""
        )
    }
    var receivedAmountText by remember {
        mutableStateOf(
            existingOrder?.let { formatPlainAmount(it.receivedAmount) } ?: ""
        )
    }
    var receivedManuallyEdited by remember { mutableStateOf(existingOrder != null) }
    var paymentMethod by remember { mutableStateOf(existingOrder?.paymentMethodEnum ?: PaymentMethod.CASH) }
    var syncedToBank by remember { mutableStateOf(existingOrder?.syncedToBank ?: false) }
    var selectedAccountId by remember {
        mutableStateOf(
            existingOrder?.linkedAccountId?.takeIf { it.isNotBlank() }
                ?: initialBusiness?.defaultAccountId?.takeIf { id -> accounts.any { it.id == id } }
                ?: accounts.firstOrNull()?.id
                ?: ""
        )
    }
    var notes by remember { mutableStateOf(existingOrder?.notes ?: "") }

    val draftExpenses = remember {
        mutableStateListOf<DraftOrderExpense>().apply {
            existingExpenses.forEach { e ->
                add(
                    DraftOrderExpense(
                        existingId = e.id,
                        title = e.title,
                        category = e.category,
                        amount = e.amount,
                        notes = e.notes
                    )
                )
            }
        }
    }
    var newExpTitle by remember { mutableStateOf("") }
    var newExpCategory by remember { mutableStateOf("Transport / Tempo") }
    var newExpAmountText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val parsedTotal = totalAmountText.toDoubleOrNull() ?: 0.0
    val parsedExpenseTotal = draftExpenses.sumOf { it.amount }
    val pendingExpenseDraftAmt = newExpAmountText.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
    val previewTotalExpense = parsedExpenseTotal + if (newExpTitle.isNotBlank()) pendingExpenseDraftAmt else 0.0
    val previewNetSaving = parsedTotal - previewTotalExpense

    val selectedBusiness = businesses.firstOrNull { it.id == selectedBusinessId } ?: initialBusiness

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingOrder == null) "નવો સાઉન્ડ ઓર્ડર (New Order)" else "ઓર્ડર સુધારો (Edit Order)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_sound_order_btn")
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete order",
                            tint = wealthColors.loss
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Saving Preview Card
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = (if (previewNetSaving >= 0.0) wealthColors.profit else wealthColors.loss).copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "આવક ${InrFormatter.format(parsedTotal)} − ખર્ચ ${InrFormatter.format(previewTotalExpense)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "ચોખ્ખી બચત (Net Saving)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = InrFormatter.formatSigned(previewNetSaving),
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = if (previewNetSaving >= 0.0) wealthColors.profit else wealthColors.loss
                        )
                    }
                }

                // Business Picker (only if user has > 1 business)
                if (businesses.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(businesses, key = { it.id }) { biz ->
                            FilterChip(
                                selected = selectedBusinessId == biz.id,
                                onClick = { selectedBusinessId = biz.id },
                                label = { Text(biz.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                // Quick Event Presets
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SoundOrderPresets.eventTitlePresets) { preset ->
                        FilterChip(
                            selected = orderTitle == preset,
                            onClick = { orderTitle = preset },
                            label = { Text(preset, maxLines = 1) }
                        )
                    }
                }

                OutlinedTextField(
                    value = orderTitle,
                    onValueChange = { orderTitle = it; errorMessage = null },
                    label = { Text("ઓર્ડર / પ્રસંગનું નામ * (દા.ત. નવચંડી)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("order_title_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = eventDate,
                        onValueChange = { eventDate = it; errorMessage = null },
                        label = { Text("તારીખ (YYYY-MM-DD) *") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("order_date_input")
                    )
                    OutlinedTextField(
                        value = totalAmountText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            totalAmountText = clean
                            if (!receivedManuallyEdited && status == SoundOrderStatus.COMPLETED) {
                                receivedAmountText = clean
                            }
                            errorMessage = null
                        },
                        label = { Text("કુલ આવક ₹ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("order_income_input")
                    )
                }

                // Status Selector
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SoundOrderStatus.entries.forEachIndexed { idx, st ->
                        SegmentedButton(
                            selected = status == st,
                            onClick = {
                                status = st
                                if (st == SoundOrderStatus.COMPLETED && !receivedManuallyEdited) {
                                    receivedAmountText = totalAmountText
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = SoundOrderStatus.entries.size),
                            modifier = Modifier.testTag("order_status_${st.name.lowercase()}")
                        ) {
                            Text(st.gujaratiLabel, maxLines = 1)
                        }
                    }
                }

                // Payment Status Quick Selector: Payment Pending vs Payment Done
                if (status != SoundOrderStatus.CANCELLED) {
                    val parsedRec = receivedAmountText.toDoubleOrNull() ?: 0.0
                    val isCurrentlyPaid = parsedTotal > 0.0 && (parsedTotal - parsedRec) <= 0.01
                    val remainingPreview = (parsedTotal - parsedRec).coerceAtLeast(0.0)
                    val payStatusColor = if (isCurrentlyPaid) wealthColors.profit else wealthColors.loss

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "પેમેન્ટ સ્ટેટસ (Bill Receipt Payment Status)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !isCurrentlyPaid,
                                onClick = {
                                    receivedManuallyEdited = true
                                    if (isCurrentlyPaid) {
                                        receivedAmountText = "0"
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier.testTag("order_payment_pending_btn")
                            ) {
                                Text("Payment Pending", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = isCurrentlyPaid,
                                onClick = {
                                    receivedManuallyEdited = true
                                    receivedAmountText = totalAmountText
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("order_payment_done_btn")
                            ) {
                                Text("Payment Done", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = payStatusColor.copy(alpha = 0.10f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (isCurrentlyPaid) {
                                    "રસીદ સ્ટેટસ: PAYMENT DONE (પેમેન્ટ પૂર્ણ)"
                                } else {
                                    "રસીદ સ્ટેટસ: PAYMENT PENDING (બાકી ${InrFormatter.format(remainingPreview)})"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = payStatusColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Received / Advance Amount + Client / Venue
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = receivedAmountText,
                        onValueChange = { raw ->
                            receivedManuallyEdited = true
                            receivedAmountText = raw.filter { it.isDigit() || it == '.' }
                            errorMessage = null
                        },
                        label = { Text(if (status == SoundOrderStatus.BOOKED) "એડવાન્સ જમા ₹" else "મળેલ રકમ ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("order_received_input")
                    )
                    OutlinedTextField(
                        value = clientName,
                        onValueChange = { clientName = it },
                        label = { Text("ગ્રાહક / પાર્ટી (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = clientPhone,
                        onValueChange = { clientPhone = it },
                        label = { Text("ગ્રાહક મોબાઇલ (Optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = venue,
                        onValueChange = { venue = it },
                        label = { Text("ગામ / સ્થળ (Venue)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = serviceDetails,
                    onValueChange = { serviceDetails = it },
                    label = { Text("સાઉન્ડ સેટઅપ / પેકેજ વિગત (બિલમાં છપાશે)") },
                    placeholder = { Text("દા.ત. 2 Top + 2 Bass + 2 Mic + Mixer") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()

                // Inline Order Expenses Builder
                Text(
                    text = "આ ઓર્ડરના ખર્ચ (${draftExpenses.size}) — કુલ ${InrFormatter.format(parsedExpenseTotal)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SoundOrderPresets.expensePresets) { preset ->
                        FilterChip(
                            selected = newExpTitle == preset.label,
                            onClick = {
                                newExpTitle = preset.label
                                newExpCategory = preset.category
                            },
                            label = { Text(preset.label, maxLines = 1) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newExpTitle,
                        onValueChange = { newExpTitle = it; errorMessage = null },
                        label = { Text("ખર્ચ (દા.ત. ટેમ્પો ભાડું)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("order_inline_exp_title")
                    )
                    OutlinedTextField(
                        value = newExpAmountText,
                        onValueChange = { newExpAmountText = it.filter { c -> c.isDigit() || c == '.' }; errorMessage = null },
                        label = { Text("₹ રકમ") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("order_inline_exp_amount")
                    )
                    IconButton(
                        onClick = {
                            val amt = newExpAmountText.toDoubleOrNull()
                            if (newExpTitle.isBlank() || amt == null || amt <= 0.0) {
                                errorMessage = "ખર્ચનું નામ અને ₹ રકમ દાખલ કરો."
                            } else {
                                draftExpenses.add(
                                    DraftOrderExpense(
                                        title = newExpTitle.trim(),
                                        category = newExpCategory,
                                        amount = amt
                                    )
                                )
                                newExpTitle = ""
                                newExpAmountText = ""
                                errorMessage = null
                            }
                        },
                        modifier = Modifier.testTag("order_inline_exp_add_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add expense to order", tint = wealthColors.profit)
                    }
                }

                if (draftExpenses.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        draftExpenses.forEachIndexed { idx, exp ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = wealthColors.loss.copy(alpha = 0.10f),
                                border = BorderStroke(0.8.dp, wealthColors.loss.copy(alpha = 0.25f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = "${exp.title}: ${InrFormatter.format(exp.amount)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Outlined.Close,
                                        contentDescription = "Remove ${exp.title}",
                                        tint = wealthColors.loss,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { draftExpenses.removeAt(idx) }
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Payment Method
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER)) { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm.displayName) }
                        )
                    }
                }

                // Optional Bank / Cash Balance Sync Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "બેંક / કેશ બેલેન્સમાં ઉમેરો",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "આ ઓર્ડરની બચત મુખ્ય બેંક/કેશમાં ઓટોમેટિક અપડેટ થશે",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = syncedToBank,
                        onCheckedChange = { syncedToBank = it },
                        modifier = Modifier.testTag("order_sync_bank_switch")
                    )
                }

                if (syncedToBank) {
                    if (accounts.isEmpty()) {
                        OutlinedButton(onClick = onQuickAddAccount, modifier = Modifier.fillMaxWidth()) {
                            Text("+ Add Bank / Cash Account First")
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(accounts, key = { it.id }) { acct ->
                                FilterChip(
                                    selected = selectedAccountId == acct.id,
                                    onClick = { selectedAccountId = acct.id },
                                    label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("નોંધ (Notes - Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMessage != null) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = wealthColors.loss
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val biz = selectedBusiness
                    val totalAmt = totalAmountText.toDoubleOrNull()
                    val recAmt = receivedAmountText.toDoubleOrNull()
                        ?: if (status == SoundOrderStatus.COMPLETED) (totalAmt ?: 0.0) else 0.0

                    if (biz == null) {
                        errorMessage = "Please create/select a Sound Business first."
                        return@Button
                    }
                    if (orderTitle.isBlank()) {
                        errorMessage = "ઓર્ડરનું નામ દાખલ કરો (દા.ત. નવચંડી)."
                        return@Button
                    }
                    if (!Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(eventDate.trim())) {
                        errorMessage = "તારીખ YYYY-MM-DD ફોર્મેટમાં રાખો."
                        return@Button
                    }
                    if (totalAmt == null || totalAmt < 0.0) {
                        errorMessage = "સાચી ઓર્ડર આવક દાખલ કરો."
                        return@Button
                    }
                    if (syncedToBank && selectedAccountId.isBlank()) {
                        errorMessage = "બેંક સિંક માટે એકાઉન્ટ પસંદ કરો."
                        return@Button
                    }

                    // Auto-include any filled inline expense row user forgot to tap '+' on
                    val finalDrafts = draftExpenses.toMutableList()
                    val pendingAmt = newExpAmountText.toDoubleOrNull()
                    if (newExpTitle.isNotBlank() && pendingAmt != null && pendingAmt > 0.0) {
                        finalDrafts.add(
                            DraftOrderExpense(
                                title = newExpTitle.trim(),
                                category = newExpCategory,
                                amount = pendingAmt
                            )
                        )
                    }

                    val updatedOrder = (existingOrder ?: SoundOrder()).copy(
                        businessId = biz.id,
                        businessName = biz.name,
                        orderTitle = orderTitle.trim(),
                        clientName = clientName.trim(),
                        clientPhone = clientPhone.trim(),
                        serviceDetails = serviceDetails.trim(),
                        venue = venue.trim(),
                        eventDate = eventDate.trim(),
                        status = status.name,
                        totalAmount = totalAmt,
                        receivedAmount = recAmt.coerceAtLeast(0.0),
                        totalExpense = finalDrafts.sumOf { it.amount },
                        paymentMethod = paymentMethod.name,
                        syncedToBank = syncedToBank,
                        linkedAccountId = if (syncedToBank) selectedAccountId else "",
                        notes = notes.trim()
                    )
                    onSave(updatedOrder, finalDrafts)
                },
                modifier = Modifier.testTag("save_sound_order_btn")
            ) {
                Text(if (existingOrder == null) "ઓર્ડર સેવ કરો" else "અપડેટ કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun QuickAddOrderExpenseDialog(
    order: SoundOrder,
    currentTotalExpense: Double,
    onDismiss: () -> Unit,
    onAdd: (DraftOrderExpense) -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Transport / Tempo") }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val addedAmt = amountText.toDoubleOrNull() ?: 0.0
    val nextSaving = order.totalAmount - (currentTotalExpense + addedAmt)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("ઓર્ડર ખર્ચ ઉમેરો (+ Expense)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    text = "${order.orderTitle} (${order.eventDate})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SoundOrderPresets.expensePresets) { preset ->
                        FilterChip(
                            selected = title == preset.label,
                            onClick = {
                                title = preset.label
                                category = preset.category
                                errorMsg = null
                            },
                            label = { Text(preset.label, maxLines = 1) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("ખર્ચની વિગત * (દા.ત. ટેમ્પો ભાડું)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_exp_title_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                    label = { Text("રકમ ₹ *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_exp_amount_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("નોંધ (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("નવી બચત (New Saving)", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = InrFormatter.formatSigned(nextSaving),
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = if (nextSaving >= 0.0) wealthColors.profit else wealthColors.loss
                        )
                    }
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.labelSmall, color = wealthColors.loss)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    if (title.isBlank() || amt == null || amt <= 0.0) {
                        errorMsg = "ખર્ચની વિગત અને સાચી રકમ દાખલ કરો."
                    } else {
                        onAdd(DraftOrderExpense(title = title.trim(), category = category, amount = amt, notes = notes.trim()))
                    }
                },
                modifier = Modifier.testTag("confirm_quick_exp_btn")
            ) {
                Text("ખર્ચ ઉમેરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CompleteSoundOrderDialog(
    order: SoundOrder,
    effectiveTotalExpense: Double,
    accounts: List<BankAccount>,
    onDismiss: () -> Unit,
    onConfirmComplete: (finalReceived: Double, syncToBank: Boolean, accountId: String, method: PaymentMethod) -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var receivedText by remember { mutableStateOf(formatPlainAmount(order.totalAmount)) }
    var syncToBank by remember { mutableStateOf(order.syncedToBank) }
    var selectedAccountId by remember {
        mutableStateOf(
            order.linkedAccountId.takeIf { it.isNotBlank() }
                ?: accounts.firstOrNull()?.id
                ?: ""
        )
    }
    var paymentMethod by remember { mutableStateOf(order.paymentMethodEnum) }

    val netSaving = order.totalAmount - effectiveTotalExpense

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("ઓર્ડર પૂર્ણ કરો (Mark Completed)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${order.orderTitle} • ${order.eventDate}\nઆવક: ${InrFormatter.format(order.totalAmount)} | ખર્ચ: ${InrFormatter.format(effectiveTotalExpense)} | બચત: ${InrFormatter.formatSigned(netSaving)}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = receivedText,
                    onValueChange = { receivedText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("કુલ મળેલ રકમ ₹ (Total Received)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER)) { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm.displayName) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("બેંક / કેશમાં બચત જમા કરો", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = syncToBank, onCheckedChange = { syncToBank = it })
                }
                if (syncToBank && accounts.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(accounts, key = { it.id }) { acct ->
                            FilterChip(
                                selected = selectedAccountId == acct.id,
                                onClick = { selectedAccountId = acct.id },
                                label = { Text(acct.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rec = receivedText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: order.totalAmount
                    onConfirmComplete(rec, syncToBank && selectedAccountId.isNotBlank(), selectedAccountId, paymentMethod)
                },
                modifier = Modifier.testTag("confirm_complete_order_btn")
            ) {
                Text("પૂર્ણ કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun UpdateOrderPaymentStatusDialog(
    order: SoundOrder,
    onDismiss: () -> Unit,
    onSavePaymentStatus: (receivedAmount: Double, paymentMethod: PaymentMethod) -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val initialIsPaid = order.totalAmount > 0.0 && (order.totalAmount - order.receivedAmount) <= 0.01
    var isPaymentDone by remember(order.id) { mutableStateOf(initialIsPaid) }
    var receivedText by remember(order.id) {
        mutableStateOf(formatPlainAmount(order.receivedAmount))
    }
    var paymentMethod by remember(order.id) { mutableStateOf(order.paymentMethodEnum) }

    val parsedReceived = if (isPaymentDone) {
        order.totalAmount
    } else {
        (receivedText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, order.totalAmount)
    }
    val remainingAmount = (order.totalAmount - parsedReceived).coerceAtLeast(0.0)
    val effectiveDone = order.totalAmount > 0.0 && remainingAmount <= 0.01
    val statusColor = if (effectiveDone) wealthColors.profit else wealthColors.loss

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "પેમેન્ટ સ્ટેટસ અપડેટ કરો",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "${order.orderTitle} • કુલ બિલ ${InrFormatter.format(order.totalAmount)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isPaymentDone,
                        onClick = {
                            isPaymentDone = false
                            val currentVal = receivedText.toDoubleOrNull() ?: 0.0
                            if (currentVal >= order.totalAmount - 0.01) {
                                receivedText = "0"
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("dialog_status_payment_pending")
                    ) {
                        Text("Payment Pending", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = isPaymentDone,
                        onClick = {
                            isPaymentDone = true
                            receivedText = formatPlainAmount(order.totalAmount)
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("dialog_status_payment_done")
                    ) {
                        Text("Payment Done", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (!isPaymentDone) {
                    OutlinedTextField(
                        value = receivedText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            receivedText = clean
                            val v = clean.toDoubleOrNull() ?: 0.0
                            if (order.totalAmount > 0.0 && v >= order.totalAmount - 0.01) {
                                isPaymentDone = true
                            }
                        },
                        label = { Text("મળેલ / એડવાન્સ રકમ ₹ (Received so far)") },
                        supportingText = { Text("જો કંઈ ન મળ્યું હોય તો 0 રાખો") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_payment_received_input")
                    )
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(PaymentMethod.CASH, PaymentMethod.UPI, PaymentMethod.BANK_TRANSFER)) { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm.displayName) }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (effectiveDone) {
                                "PAYMENT DONE • પેમેન્ટ પૂર્ણ"
                            } else {
                                "PAYMENT PENDING • પેમેન્ટ બાકી"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = statusColor
                        )
                        Text(
                            text = if (effectiveDone) {
                                "મળેલ: ${InrFormatter.format(parsedReceived)} • બાકી: ₹0\nPDF રસીદમાં 'PAYMENT DONE' લખાઈને આવશે."
                            } else {
                                "મળેલ: ${InrFormatter.format(parsedReceived)} • બાકી: ${InrFormatter.format(remainingAmount)}\nPDF રસીદમાં 'PAYMENT PENDING' લખાઈને આવશે."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSavePaymentStatus(parsedReceived, paymentMethod) },
                colors = ButtonDefaults.buttonColors(containerColor = statusColor),
                modifier = Modifier.testTag("save_payment_status_btn")
            ) {
                Text(if (effectiveDone) "Payment Done સેવ કરો" else "Payment Pending સેવ કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun OfficialOrderBillDialog(
    order: SoundOrder,
    business: BusinessProfile?,
    onDismiss: () -> Unit,
    onEditBusinessHeader: () -> Unit,
    onUpdatePaymentStatus: (receivedAmount: Double, paymentMethod: PaymentMethod) -> Unit,
    onPrintBill: (SoundOrderBillData) -> Unit,
    onShareBill: (SoundOrderBillData) -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var billType by remember(order.id, order.status) {
        mutableStateOf(
            if (order.statusEnum == SoundOrderStatus.BOOKED) {
                SoundBillType.BOOKING_CONFIRMATION
            } else {
                SoundBillType.PAYMENT_BILL
            }
        )
    }

    val billData = remember(business, order, billType) {
        SoundOrderBillPdfGenerator.buildBillData(business, order, billType)
    }
    val missingContact = business == null || !business.hasOfficialContactInfo

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "ઓફિશિયલ કસ્ટમર બિલ (Official PDF Bill)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "Bill No: ${billData.invoiceNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Document Type Switch: Booking Confirmation vs Official Payment Bill
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SoundBillType.entries.forEachIndexed { idx, type ->
                        SegmentedButton(
                            selected = billType == type,
                            onClick = { billType = type },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = SoundBillType.entries.size),
                            modifier = Modifier.testTag("bill_type_${type.name.lowercase()}")
                        ) {
                            Text(type.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // 1-Tap Payment Status Switch directly inside Official Bill Preview
                if (order.statusEnum != SoundOrderStatus.CANCELLED) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "પેમેન્ટ સ્ટેટસ બદલો (Update Payment Status):",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = billData.isPaymentPending,
                                onClick = {
                                    if (!billData.isPaymentPending) {
                                        onUpdatePaymentStatus(0.0, order.paymentMethodEnum)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                modifier = Modifier.testTag("bill_quick_payment_pending")
                            ) {
                                Text("Payment Pending", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            SegmentedButton(
                                selected = billData.isPaymentDone,
                                onClick = {
                                    if (!billData.isPaymentDone) {
                                        onUpdatePaymentStatus(order.totalAmount, order.paymentMethodEnum)
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                modifier = Modifier.testTag("bill_quick_payment_done")
                            ) {
                                Text("Payment Done", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Prompt to add Business Mobile Number & Address if not configured yet
                if (missingContact) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = wealthColors.gold.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, wealthColors.gold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = wealthColors.gold,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "બિલમાં મોબાઇલ નંબર અને એડ્રેસ ઉમેરો",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            OutlinedButton(
                                onClick = onEditBusinessHeader,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bill_edit_business_header_btn")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("બિઝનેસ મોબાઇલ & એડ્રેસ સેટ કરો")
                            }
                        }
                    }
                }

                // Official Bill Preview Card (mirrors the Landscape Royal-Navy Gujarati Bill Receipt)
                val receiptNavy = Color(0xFF00132A)
                val receiptNavyMid = Color(0xFF0A2458)
                val receiptGold = Color(0xFFF7C928)
                val receiptIceBlue = Color(0xFFDCEBFA)
                val receiptDarkText = Color(0xFF081938)
                val statusBadgeColor = when {
                    billData.isPaymentDone -> wealthColors.profit
                    billData.isPaymentPending -> wealthColors.loss
                    else -> MaterialTheme.colorScheme.outline
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    border = BorderStroke(1.8.dp, receiptNavyMid),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Royal Navy Header with Emblem + Title + Gold Contact
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(receiptNavy)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.bg_receipt_sound_emblem),
                                contentDescription = "Sound business emblem",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(74.dp)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = billData.businessName.uppercase(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color(0xFFFF4B42),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Mo. ${billData.businessPhone.ifBlank { "Not set" }}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = receiptGold,
                                    maxLines = 1
                                )
                                if (billData.ownerName.isNotBlank() || billData.businessAddress.isNotBlank()) {
                                    Text(
                                        text = listOfNotNull(
                                            billData.ownerName.takeIf { it.isNotBlank() },
                                            billData.businessAddress.takeIf { it.isNotBlank() }
                                        ).joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        // Gold Accent Ribbon
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(receiptGold)
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Centered Pill + Receipt No & Date
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = receiptNavyMid
                                ) {
                                    Text(
                                        text = if (billData.billType == SoundBillType.BOOKING_CONFIRMATION) {
                                            "બુકિંગ રસીદ / BOOKING RECEIPT"
                                        } else {
                                            "રસીદ / BILL RECEIPT"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "રસીદ નં. : ${billData.invoiceNumber}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = receiptDarkText
                                )
                                Text(
                                    text = "તારીખ : ${SoundOrderBillPdfGenerator.formatDisplayDate(billData.issueDate)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = receiptDarkText
                                )
                            }

                            // Ice-Blue Customer Box
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = receiptIceBlue,
                                border = BorderStroke(1.dp, receiptNavyMid),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                    Text(
                                        text = "પ્રતિ, શ્રીમાન, ${billData.clientName}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = receiptDarkText
                                    )
                                    val subParty = listOfNotNull(
                                        billData.venue.takeIf { it.isNotBlank() },
                                        billData.clientPhone.takeIf { it.isNotBlank() }?.let { "Mo. $it" }
                                    ).joinToString(" • ")
                                    if (subParty.isNotBlank()) {
                                        Text(
                                            text = subParty,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = receiptDarkText
                                        )
                                    }
                                }
                            }

                            // Particulars + Total Band
                            Text(
                                text = "1. ${billData.orderTitle}  •  1 કાર્યક્રમ (${SoundOrderBillPdfGenerator.formatDisplayDate(billData.eventDate)})",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = receiptDarkText
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(receiptNavyMid)
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = billData.amountInGujaratiWords,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "(${billData.amountInWords})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = SoundOrderBillPdfGenerator.formatBillRupees(billData.totalAmount),
                                    style = MoneyMetricStyle.copy(fontWeight = FontWeight.ExtraBold),
                                    color = receiptGold
                                )
                            }

                            // Payment Status Stamp Preview + Advance/Pending Balance
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "મળેલ: ₹${SoundOrderBillPdfGenerator.formatBillRupees(billData.receivedAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = receiptDarkText
                                    )
                                    Text(
                                        text = "બાકી: ₹${SoundOrderBillPdfGenerator.formatBillRupees(billData.balanceDue)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = statusBadgeColor
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusBadgeColor.copy(alpha = 0.12f),
                                    border = BorderStroke(1.4.dp, statusBadgeColor)
                                ) {
                                    Text(
                                        text = if (billData.isPaymentDone) {
                                            "✓ Payment Done"
                                        } else if (billData.isPaymentPending) {
                                            "⏱ Payment Pending"
                                        } else {
                                            "Cancelled"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = statusBadgeColor,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "નોંધ: કસ્ટમર PDF બિલમાં તમારો ખાનગી ખર્ચ (ટેમ્પો/હેલ્પર) કે નફો છપાશે નહીં.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Primary Actions: Direct Print + Share PDF
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onPrintBill(billData) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("official_bill_print_btn")
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("પ્રિન્ટ કરો", maxLines = 1)
                    }
                    Button(
                        onClick = { onShareBill(billData) },
                        colors = ButtonDefaults.buttonColors(containerColor = wealthColors.profit),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("official_bill_share_btn")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("શેર PDF", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            if (!missingContact) {
                TextButton(
                    onClick = onEditBusinessHeader,
                    modifier = Modifier.testTag("bill_edit_header_link")
                ) {
                    Text("બિલ હેડર સુધારો")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun formatPlainAmount(value: Double): String {
    return if (value % 1.0 == 0.0) value.toLong().toString() else "%.2f".format(value)
}
