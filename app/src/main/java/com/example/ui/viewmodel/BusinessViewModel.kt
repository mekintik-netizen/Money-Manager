package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.BusinessPeriodMode
import com.example.data.model.BusinessPnlSummary
import com.example.data.model.BusinessProfile
import com.example.data.model.BusinessProfileType
import com.example.data.model.DraftOrderExpense
import com.example.data.model.PaymentMethod
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderStatus
import com.example.data.model.SoundOrdersSummary
import com.example.data.repository.BusinessRepository
import com.example.domain.AttendanceCalculator
import com.example.domain.BusinessPnlCalculator
import com.example.domain.InrFormatter
import com.example.domain.SoundOrderCalculator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface BusinessUiState {
    data object Loading : BusinessUiState
    data class Success(
        val businesses: List<BusinessProfile>,
        val allEntries: List<BusinessEntry>,
        val filteredEntries: List<BusinessEntry>,
        val allOrders: List<SoundOrder>,
        val allOrderExpenses: List<SoundOrderExpense>,
        val selectedBusinessId: String?,
        val periodMode: BusinessPeriodMode,
        val selectedYearMonth: String,
        val selectedYear: Int,
        val selectedFyStartYear: Int,
        val pnlSummary: BusinessPnlSummary,
        val ordersSummary: SoundOrdersSummary
    ) : BusinessUiState
    data class Error(val message: String) : BusinessUiState
}

class BusinessViewModel(
    private val repository: BusinessRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedBusinessId = MutableStateFlow<String?>(null)
    private val _periodMode = MutableStateFlow(BusinessPeriodMode.MONTH)
    private val _selectedYearMonth = MutableStateFlow(InrFormatter.currentYearMonth())
    private val _selectedYear = MutableStateFlow(InrFormatter.currentYear().toIntOrNull() ?: 2026)
    private val _selectedFyStartYear = MutableStateFlow(BusinessPnlCalculator.currentFinancialYearStartYear())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private data class FilterState(
        val businessId: String?,
        val periodMode: BusinessPeriodMode,
        val yearMonth: String,
        val year: Int,
        val fyStartYear: Int
    )

    private val filterFlow = combine(
        _selectedBusinessId,
        _periodMode,
        _selectedYearMonth,
        _selectedYear,
        _selectedFyStartYear
    ) { bizId, mode, ym, yr, fy ->
        FilterState(bizId, mode, ym, yr, fy)
    }

    val uiState: StateFlow<BusinessUiState> = combine(
        repository.observeBusinesses(currentUserId),
        repository.observeBusinessEntries(currentUserId),
        repository.observeSoundOrders(currentUserId),
        repository.observeSoundOrderExpenses(currentUserId),
        filterFlow
    ) { businesses, entries, orders, orderExpenses, filter ->
        val validBizId = filter.businessId?.takeIf { id -> businesses.any { it.id == id } }
        val selectedBiz = businesses.firstOrNull { it.id == validBizId }
        val filteredEntries = BusinessPnlCalculator.filterEntries(
            allEntries = entries,
            selectedBusinessId = validBizId,
            periodMode = filter.periodMode,
            selectedYearMonth = filter.yearMonth,
            selectedYear = filter.year,
            selectedFyStartYear = filter.fyStartYear
        )
        val pnlSummary = BusinessPnlCalculator.computePnlSummary(
            filteredEntries = filteredEntries,
            selectedBusiness = selectedBiz,
            periodMode = filter.periodMode,
            selectedYearMonth = filter.yearMonth,
            selectedYear = filter.year,
            selectedFyStartYear = filter.fyStartYear
        )
        val filteredOrders = SoundOrderCalculator.filterOrders(
            allOrders = orders,
            selectedBusinessId = validBizId,
            periodMode = filter.periodMode,
            selectedYearMonth = filter.yearMonth,
            selectedYear = filter.year,
            selectedFyStartYear = filter.fyStartYear
        )
        val ordersSummary = SoundOrderCalculator.computeSummary(
            filteredOrders = filteredOrders,
            allOrderExpenses = orderExpenses,
            selectedBusiness = selectedBiz,
            periodMode = filter.periodMode,
            selectedYearMonth = filter.yearMonth,
            selectedYear = filter.year,
            selectedFyStartYear = filter.fyStartYear
        )
        BusinessUiState.Success(
            businesses = businesses,
            allEntries = entries,
            filteredEntries = filteredEntries,
            allOrders = orders,
            allOrderExpenses = orderExpenses,
            selectedBusinessId = validBizId,
            periodMode = filter.periodMode,
            selectedYearMonth = filter.yearMonth,
            selectedYear = filter.year,
            selectedFyStartYear = filter.fyStartYear,
            pnlSummary = pnlSummary,
            ordersSummary = ordersSummary
        ) as BusinessUiState
    }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val rootError = fsError ?: error
            Log.w(TAG, "Error observing business ledger & orders streams", rootError)
            emit(BusinessUiState.Error(rootError.localizedMessage ?: "Failed to load Business & Orders data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = BusinessUiState.Loading
        )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun selectBusiness(businessId: String?) {
        _selectedBusinessId.value = businessId
    }

    fun selectPeriodMode(mode: BusinessPeriodMode) {
        _periodMode.value = mode
    }

    fun shiftPeriod(delta: Int) {
        when (_periodMode.value) {
            BusinessPeriodMode.MONTH -> {
                _selectedYearMonth.value = AttendanceCalculator.shiftYearMonth(_selectedYearMonth.value, delta)
            }
            BusinessPeriodMode.CALENDAR_YEAR -> {
                _selectedYear.value = (_selectedYear.value + delta).coerceIn(2020, 2100)
            }
            BusinessPeriodMode.FINANCIAL_YEAR -> {
                _selectedFyStartYear.value = (_selectedFyStartYear.value + delta).coerceIn(2020, 2100)
            }
            BusinessPeriodMode.ALL_TIME -> Unit
        }
    }

    fun quickCreateSoundBusiness(defaultAccountId: String) {
        saveBusinessProfile(
            BusinessProfile(
                name = "Sound Business (સાઉન્ડ નો ધંધો)",
                profileType = BusinessProfileType.BUSINESS.name,
                category = "Sound & Events",
                defaultAccountId = defaultAccountId,
                active = true,
                notes = "DJ, Sound System & Event Booking"
            )
        )
    }

    fun saveBusinessProfile(profile: BusinessProfile) {
        viewModelScope.launch {
            repository.saveBusinessProfile(currentUserId, profile)
                .onSuccess { docId ->
                    if (profile.id.isBlank()) {
                        _selectedBusinessId.value = docId
                    }
                    _statusMessage.value = "Saved \"${profile.name}\"."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save business profile."
                }
        }
    }

    fun deleteBusinessProfile(businessId: String, businessName: String) {
        viewModelScope.launch {
            repository.deleteBusinessProfile(currentUserId, businessId)
                .onSuccess {
                    if (_selectedBusinessId.value == businessId) {
                        _selectedBusinessId.value = null
                    }
                    _statusMessage.value = "Removed business \"$businessName\"."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to remove business."
                }
        }
    }

    fun addBusinessEntry(entry: BusinessEntry, accountName: String?) {
        viewModelScope.launch {
            repository.addBusinessEntry(currentUserId, entry)
                .onSuccess {
                    val isIncome = entry.entryTypeEnum == BusinessEntryType.INCOME
                    val bankSuffix = if (entry.syncedToBank && !accountName.isNullOrBlank()) {
                        if (isIncome) " → credited to $accountName" else " → deducted from $accountName"
                    } else ""
                    val kind = if (isIncome) "Business Income" else "Business Expense"
                    _statusMessage.value = "$kind ${InrFormatter.format(entry.amount)} saved$bankSuffix."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save business entry."
                }
        }
    }

    fun updateBusinessEntry(original: BusinessEntry, updated: BusinessEntry) {
        viewModelScope.launch {
            repository.updateBusinessEntry(currentUserId, original, updated)
                .onSuccess {
                    _statusMessage.value = "Updated \"${updated.title}\" & synced Bank Balance."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update entry."
                }
        }
    }

    fun deleteBusinessEntry(entry: BusinessEntry) {
        viewModelScope.launch {
            repository.deleteBusinessEntry(currentUserId, entry)
                .onSuccess {
                    val bankNote = if (entry.syncedToBank) " & reversed on Bank Balance" else ""
                    _statusMessage.value = "Deleted \"${entry.title}\"$bankNote."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete entry."
                }
        }
    }

    // -------------------------------------------------------------------------
    // SOUND BUSINESS ORDERS ACTIONS
    // -------------------------------------------------------------------------

    fun saveSoundOrder(
        originalOrder: SoundOrder?,
        updatedOrder: SoundOrder,
        existingExpenses: List<SoundOrderExpense>,
        draftExpenses: List<DraftOrderExpense>
    ) {
        viewModelScope.launch {
            repository.saveSoundOrderWithExpenses(
                userId = currentUserId,
                originalOrder = originalOrder,
                updatedOrder = updatedOrder,
                existingExpenses = existingExpenses,
                draftExpenses = draftExpenses
            )
                .onSuccess {
                    val totalExp = draftExpenses.sumOf { it.amount }
                    val saving = updatedOrder.totalAmount - totalExp
                    _statusMessage.value = "ઓર્ડર \"${updatedOrder.orderTitle}\" સેવ થયો • બચત ${InrFormatter.formatSigned(saving)}"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save Sound Order."
                }
        }
    }

    fun addQuickOrderExpense(
        order: SoundOrder,
        currentExpenses: List<SoundOrderExpense>,
        expense: DraftOrderExpense
    ) {
        viewModelScope.launch {
            repository.addQuickOrderExpense(
                userId = currentUserId,
                order = order,
                currentExpenses = currentExpenses,
                expense = expense
            )
                .onSuccess {
                    _statusMessage.value = "\"${expense.title}\" (${InrFormatter.format(expense.amount)}) ઉમેરાયો."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to add order expense."
                }
        }
    }

    fun deleteQuickOrderExpense(
        order: SoundOrder,
        expense: SoundOrderExpense,
        remainingExpenses: List<SoundOrderExpense>
    ) {
        viewModelScope.launch {
            repository.deleteQuickOrderExpense(
                userId = currentUserId,
                order = order,
                expense = expense,
                remainingExpenses = remainingExpenses
            )
                .onSuccess {
                    _statusMessage.value = "ખર્ચ \"${expense.title}\" દૂર કર્યો."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete order expense."
                }
        }
    }

    fun markOrderCompleted(
        order: SoundOrder,
        currentExpenses: List<SoundOrderExpense>,
        finalReceivedAmount: Double,
        syncToBank: Boolean,
        accountId: String,
        paymentMethod: PaymentMethod
    ) {
        val drafts = currentExpenses.map {
            DraftOrderExpense(
                existingId = it.id,
                title = it.title,
                category = it.category,
                amount = it.amount,
                notes = it.notes
            )
        }
        val completedOrder = order.copy(
            status = SoundOrderStatus.COMPLETED.name,
            receivedAmount = finalReceivedAmount,
            syncedToBank = syncToBank,
            linkedAccountId = if (syncToBank) accountId else "",
            paymentMethod = paymentMethod.name
        )
        saveSoundOrder(
            originalOrder = order,
            updatedOrder = completedOrder,
            existingExpenses = currentExpenses,
            draftExpenses = drafts
        )
    }

    fun updateOrderPaymentStatus(
        order: SoundOrder,
        currentExpenses: List<SoundOrderExpense>,
        receivedAmount: Double,
        paymentMethod: PaymentMethod
    ) {
        val safeReceived = receivedAmount.coerceAtLeast(0.0)
        val drafts = currentExpenses.map {
            DraftOrderExpense(
                existingId = it.id,
                title = it.title,
                category = it.category,
                amount = it.amount,
                notes = it.notes
            )
        }
        val updatedOrder = order.copy(
            receivedAmount = safeReceived,
            paymentMethod = paymentMethod.name
        )
        viewModelScope.launch {
            repository.saveSoundOrderWithExpenses(
                userId = currentUserId,
                originalOrder = order,
                updatedOrder = updatedOrder,
                existingExpenses = currentExpenses,
                draftExpenses = drafts
            )
                .onSuccess {
                    val balanceDue = (updatedOrder.totalAmount - safeReceived).coerceAtLeast(0.0)
                    _statusMessage.value = if (balanceDue <= 0.01 && updatedOrder.totalAmount > 0.0) {
                        "\"${updatedOrder.orderTitle}\" — PAYMENT DONE (પેમેન્ટ પૂર્ણ) સેવ થયું."
                    } else {
                        "\"${updatedOrder.orderTitle}\" — PAYMENT PENDING (બાકી ${InrFormatter.format(balanceDue)}) સેવ થયું."
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update payment status."
                }
        }
    }

    fun deleteSoundOrder(order: SoundOrder, linkedExpenses: List<SoundOrderExpense>) {
        viewModelScope.launch {
            repository.deleteSoundOrder(currentUserId, order, linkedExpenses)
                .onSuccess {
                    val bankNote = if (order.syncedToBank) " (બેંક બેલેન્સ અપડેટ થયું)" else ""
                    _statusMessage.value = "ઓર્ડર \"${order.orderTitle}\" ડિલીટ થયો$bankNote."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete order."
                }
        }
    }

    private companion object {
        const val TAG = "BusinessVM"
    }
}
