package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.PaymentMethod
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanPayment
import com.example.data.repository.ExpenseRepository
import com.example.domain.AttendanceCalculator
import com.example.domain.ExpenseAnalytics
import com.example.domain.InrFormatter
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

sealed interface ExpenseUiState {
    data object Loading : ExpenseUiState
    data class Success(
        val selectedYearMonth: String,
        val allExpenses: List<DailyExpense>,
        val monthExpenses: List<DailyExpense>,
        val allBudgets: List<ExpenseBudget>,
        val monthBudgets: List<ExpenseBudget>,
        val summary: ExpenseMonthlySummary,
        val prePlanItems: List<PrePlanExpense> = emptyList(),
        val prePlanPayments: List<PrePlanPayment> = emptyList()
    ) : ExpenseUiState
    data class Error(val message: String) : ExpenseUiState
}

class ExpenseViewModel(
    private val repository: ExpenseRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedYearMonth = MutableStateFlow(InrFormatter.currentYearMonth())
    val selectedYearMonth: StateFlow<String> = _selectedYearMonth.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<ExpenseUiState> = combine(
        _selectedYearMonth,
        repository.observeExpenses(currentUserId),
        repository.observeBudgets(currentUserId),
        repository.observePrePlanItems(currentUserId),
        repository.observePrePlanPayments(currentUserId)
    ) { yearMonth, expenses, budgets, prePlanItems, prePlanPayments ->
        val monthExpenses = expenses.filter { it.expenseDate.startsWith(yearMonth) }
        val monthBudgets = budgets.filter { it.yearMonth == yearMonth }
        val summary = ExpenseAnalytics.computeMonthlySummary(yearMonth, expenses, budgets)
        ExpenseUiState.Success(
            selectedYearMonth = yearMonth,
            allExpenses = expenses,
            monthExpenses = monthExpenses,
            allBudgets = budgets,
            monthBudgets = monthBudgets,
            summary = summary,
            prePlanItems = prePlanItems,
            prePlanPayments = prePlanPayments
        ) as ExpenseUiState
    }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val rootError = fsError ?: error
            Log.w(TAG, "Error observing expense streams", rootError)
            emit(ExpenseUiState.Error(rootError.localizedMessage ?: "Failed to load daily expenses."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ExpenseUiState.Loading
        )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun shiftMonth(delta: Int) {
        _selectedYearMonth.value = AttendanceCalculator.shiftYearMonth(_selectedYearMonth.value, delta)
    }

    fun addExpense(expense: DailyExpense, accountName: String?) {
        viewModelScope.launch {
            repository.addExpense(currentUserId, expense)
                .onSuccess {
                    val acctNote = if (expense.deductedFromAccount && !accountName.isNullOrBlank()) {
                        " & deducted from $accountName"
                    } else ""
                    _statusMessage.value = "Saved ${InrFormatter.format(expense.amount)} for ${expense.title}$acctNote."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save expense."
                }
        }
    }

    fun updateExpense(original: DailyExpense, updated: DailyExpense) {
        viewModelScope.launch {
            repository.updateExpense(currentUserId, original, updated)
                .onSuccess {
                    _statusMessage.value = "Updated expense \"${updated.title}\"."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update expense."
                }
        }
    }

    fun deleteExpense(expense: DailyExpense) {
        viewModelScope.launch {
            repository.deleteExpense(currentUserId, expense)
                .onSuccess {
                    val refundNote = if (expense.deductedFromAccount && expense.linkedAccountId.isNotBlank()) {
                        " & refunded to linked account"
                    } else ""
                    _statusMessage.value = "Removed \"${expense.title}\"$refundNote."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete expense."
                }
        }
    }

    fun saveBudget(yearMonth: String, categoryKey: String, limitAmount: Double) {
        viewModelScope.launch {
            repository.saveBudget(currentUserId, yearMonth, categoryKey, limitAmount)
                .onSuccess {
                    _statusMessage.value = "Budget updated to ${InrFormatter.format(limitAmount)}."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save budget."
                }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(currentUserId, budgetId)
                .onSuccess { _statusMessage.value = "Budget removed." }
                .onFailure { err -> _statusMessage.value = err.localizedMessage ?: "Failed to remove budget." }
        }
    }

    fun savePrePlanItem(item: PrePlanExpense) {
        viewModelScope.launch {
            repository.savePrePlanItem(currentUserId, item)
                .onSuccess {
                    val mode = if (item.recurringMonthly) "monthly recurring" else "this month"
                    _statusMessage.value = "Saved Pre-Plan \"${item.title}\" (${InrFormatter.format(item.plannedAmount)}, $mode)."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save Pre-Plan item."
                }
        }
    }

    fun deletePrePlanItem(item: PrePlanExpense) {
        viewModelScope.launch {
            repository.deletePrePlanItem(currentUserId, item.id)
                .onSuccess {
                    _statusMessage.value = "Removed Pre-Plan \"${item.title}\"."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to remove Pre-Plan item."
                }
        }
    }

    fun markPrePlanPaid(
        item: PrePlanExpense,
        yearMonth: String,
        actualAmount: Double,
        paidDate: String,
        logExpenseAndDeductBank: Boolean,
        accountId: String,
        accountName: String?,
        paymentMethod: PaymentMethod,
        notes: String
    ) {
        viewModelScope.launch {
            repository.markPrePlanPaid(
                userId = currentUserId,
                item = item,
                yearMonth = yearMonth,
                actualAmount = actualAmount,
                paidDate = paidDate,
                logExpenseAndDeductBank = logExpenseAndDeductBank,
                accountId = accountId,
                paymentMethod = paymentMethod,
                notes = notes
            ).onSuccess {
                val suffix = if (logExpenseAndDeductBank && !accountName.isNullOrBlank()) {
                    " → logged to Daily Expenses & deducted from $accountName"
                } else {
                    " (checklist marked Paid)"
                }
                _statusMessage.value = "Paid ${item.title} (${InrFormatter.format(actualAmount)})$suffix."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to mark Pre-Plan item Paid."
            }
        }
    }

    fun unmarkPrePlanPaid(item: PrePlanExpense, yearMonth: String, hadLinkedExpense: Boolean) {
        viewModelScope.launch {
            repository.unmarkPrePlanPaid(currentUserId, yearMonth, item.id)
                .onSuccess {
                    val hint = if (hadLinkedExpense) {
                        " (Note: linked Daily Expense can be edited/deleted in Daily Log)"
                    } else ""
                    _statusMessage.value = "Marked \"${item.title}\" Pending again$hint."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update Pre-Plan status."
                }
        }
    }

    private companion object {
        const val TAG = "ExpenseVM"
    }
}
