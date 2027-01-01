package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.BankBalanceSnapshot
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.InvestmentReminder
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.PortfolioSummary
import com.example.data.model.PriceSource
import com.example.data.model.TransactionType
import com.example.data.repository.PortfolioRepository
import com.example.domain.BankBalanceLedgerEngine
import com.example.domain.FinancialCalculators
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

sealed interface PortfolioUiState {
    data object Loading : PortfolioUiState
    data class Success(
        val summary: PortfolioSummary,
        val investments: List<Investment>,
        val transactions: List<InvestmentTransaction>,
        val accounts: List<BankAccount>,
        val reminders: List<InvestmentReminder>,
        val goals: List<InvestmentGoal>,
        val bankBalanceSnapshot: BankBalanceSnapshot
    ) : PortfolioUiState
    data class Error(val message: String) : PortfolioUiState
}

class PortfolioViewModel(
    private val repository: PortfolioRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<PortfolioUiState> = combine(
        combine(
            repository.observeInvestments(currentUserId),
            repository.observeTransactions(currentUserId),
            repository.observeAccounts(currentUserId),
            repository.observeReminders(currentUserId),
            repository.observeGoals(currentUserId)
        ) { investments, transactions, accounts, reminders, goals ->
            val summary = FinancialCalculators.computePortfolioSummary(
                investments = investments,
                transactions = transactions,
                accounts = accounts,
                reminders = reminders,
                goals = goals
            )
            PortfolioUiState.Success(
                summary = summary,
                investments = investments,
                transactions = transactions,
                accounts = accounts,
                reminders = reminders,
                goals = goals,
                bankBalanceSnapshot = BankBalanceLedgerEngine.buildBankBalanceSnapshot(
                    accounts = accounts,
                    stateDoc = null
                )
            )
        },
        repository.observeBankBalanceState(currentUserId)
    ) { baseState, bankStateDoc ->
        baseState.copy(
            bankBalanceSnapshot = BankBalanceLedgerEngine.buildBankBalanceSnapshot(
                accounts = baseState.accounts,
                stateDoc = bankStateDoc
            )
        ) as PortfolioUiState
    }
        .catch { error ->
            // Two-tier Flow error unwrapping: preserve pure CancellationException
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing portfolio streams", rootError)
            emit(PortfolioUiState.Error(rootError.localizedMessage ?: "Failed to load portfolio data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = PortfolioUiState.Loading
        )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun addAccount(name: String, type: AccountType, bankName: String, balance: Double) {
        viewModelScope.launch {
            repository.addAccount(currentUserId, name, type, bankName, balance)
                .onSuccess { _statusMessage.value = "Account \"$name\" added." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to add account." }
        }
    }

    fun updateAccountBalance(accountId: String, newBalance: Double) {
        viewModelScope.launch {
            repository.updateAccountBalance(currentUserId, accountId, newBalance)
                .onSuccess { _statusMessage.value = "Account balance updated." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update balance." }
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            repository.deleteAccount(currentUserId, accountId)
                .onSuccess { _statusMessage.value = "Account removed." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete account." }
        }
    }

    fun addInvestment(investment: Investment, deductFromAccount: BankAccount?) {
        viewModelScope.launch {
            repository.addInvestment(currentUserId, investment, deductFromAccount)
                .onSuccess {
                    val acctMsg = if (deductFromAccount != null) " & deducted from ${deductFromAccount.name}" else ""
                    _statusMessage.value = "Added \"${investment.name}\"$acctMsg."
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to add investment." }
        }
    }

    fun updateValuation(
        investment: Investment,
        newUnitPrice: Double,
        newTotalValue: Double,
        priceSource: PriceSource,
        valuationDate: String
    ) {
        viewModelScope.launch {
            repository.updateValuation(currentUserId, investment, newUnitPrice, newTotalValue, priceSource, valuationDate)
                .onSuccess { _statusMessage.value = "Valuation updated (${priceSource.displayName})." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update valuation." }
        }
    }

    fun updateStatus(investment: Investment, newStatus: InvestmentStatus) {
        viewModelScope.launch {
            repository.updateInvestmentStatus(currentUserId, investment, newStatus)
                .onSuccess { _statusMessage.value = "Status changed to ${newStatus.displayName}." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update status." }
        }
    }

    fun recordTransaction(
        investment: Investment,
        txType: TransactionType,
        amount: Double,
        units: Double,
        unitPrice: Double,
        fees: Double,
        txDate: String,
        account: BankAccount?,
        notes: String
    ) {
        viewModelScope.launch {
            repository.recordCashFlowTransaction(
                userId = currentUserId,
                investment = investment,
                txType = txType,
                amount = amount,
                units = units,
                unitPrice = unitPrice,
                fees = fees,
                txDate = txDate,
                account = account,
                notes = notes
            )
                .onSuccess { _statusMessage.value = "${txType.displayName} recorded." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to record transaction." }
        }
    }

    fun updateInvestmentManualCorrection(updated: Investment, reason: String) {
        viewModelScope.launch {
            repository.updateInvestmentManualCorrection(currentUserId, updated, reason)
                .onSuccess { _statusMessage.value = "Manual correction saved to audit log." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save correction." }
        }
    }

    fun deleteInvestment(investmentId: String) {
        viewModelScope.launch {
            repository.deleteInvestment(currentUserId, investmentId)
                .onSuccess { _statusMessage.value = "Investment deleted." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete investment." }
        }
    }

    fun addReminder(reminder: InvestmentReminder) {
        viewModelScope.launch {
            repository.addReminder(currentUserId, reminder)
                .onSuccess { _statusMessage.value = "Reminder scheduled." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to add reminder." }
        }
    }

    fun toggleReminder(reminder: InvestmentReminder) {
        viewModelScope.launch {
            repository.toggleReminderCompleted(currentUserId, reminder)
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update reminder." }
        }
    }

    fun deleteReminder(reminderId: String) {
        viewModelScope.launch {
            repository.deleteReminder(currentUserId, reminderId)
                .onSuccess { _statusMessage.value = "Reminder removed." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to remove reminder." }
        }
    }

    fun addGoal(goal: InvestmentGoal) {
        viewModelScope.launch {
            repository.addGoal(currentUserId, goal)
                .onSuccess { _statusMessage.value = "Goal \"${goal.name}\" saved." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save goal." }
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            repository.deleteGoal(currentUserId, goalId)
                .onSuccess { _statusMessage.value = "Goal removed." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to remove goal." }
        }
    }

    private companion object {
        const val TAG = "PortfolioVM"
    }
}
