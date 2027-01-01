package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BankAccount
import com.example.data.model.MonthlyIncome
import com.example.data.repository.IncomeRepository
import com.example.domain.InrFormatter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface IncomeUiState {
    data object Loading : IncomeUiState
    data class Success(val incomes: List<MonthlyIncome>) : IncomeUiState
    data class Error(val message: String) : IncomeUiState
}

class IncomeViewModel(
    private val repository: IncomeRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<IncomeUiState> = repository.observeIncomes(currentUserId)
        .map { list -> IncomeUiState.Success(list) as IncomeUiState }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val rootError = fsError ?: error
            Log.w(TAG, "Error observing monthly incomes", rootError)
            emit(IncomeUiState.Error(rootError.localizedMessage ?: "Failed to load monthly income entries."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = IncomeUiState.Loading
        )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun addIncome(income: MonthlyIncome, accountName: String?) {
        viewModelScope.launch {
            repository.addIncome(currentUserId, income)
                .onSuccess {
                    val acctNote = if (income.creditedToAccount && !accountName.isNullOrBlank()) {
                        " & credited to $accountName"
                    } else ""
                    _statusMessage.value = "Saved income ${InrFormatter.format(income.amount)} (${income.title})$acctNote."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save income entry."
                }
        }
    }

    fun updateIncome(original: MonthlyIncome, updated: MonthlyIncome) {
        viewModelScope.launch {
            repository.updateIncome(currentUserId, original, updated)
                .onSuccess {
                    _statusMessage.value = "Updated income \"${updated.title}\"."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update income entry."
                }
        }
    }

    fun deleteIncome(income: MonthlyIncome) {
        viewModelScope.launch {
            repository.deleteIncome(currentUserId, income)
                .onSuccess {
                    val note = if (income.creditedToAccount && income.linkedAccountId.isNotBlank()) {
                        " & reversed from linked account"
                    } else ""
                    _statusMessage.value = "Removed income \"${income.title}\"$note."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to remove income entry."
                }
        }
    }

    fun approveSalaryToBank(
        yearMonth: String,
        monthLabel: String,
        amount: Double,
        account: BankAccount,
        notes: String = ""
    ) {
        viewModelScope.launch {
            repository.approveMonthlySalaryToBank(
                userId = currentUserId,
                yearMonth = yearMonth,
                monthLabel = monthLabel,
                amount = amount,
                accountId = account.id,
                notes = notes
            )
                .onSuccess {
                    _statusMessage.value = "Approved ${InrFormatter.format(amount)} ($monthLabel salary) → credited to ${account.name}."
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to approve salary to bank."
                }
        }
    }

    private companion object {
        const val TAG = "IncomeVM"
    }
}
