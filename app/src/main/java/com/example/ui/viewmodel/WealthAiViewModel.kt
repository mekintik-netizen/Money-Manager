package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BankAccount
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PortfolioSummary
import com.example.data.repository.WealthAiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class AiChatMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val streaming: Boolean = false,
    val error: Boolean = false
)

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

class WealthAiViewModel(
    private val aiRepository: WealthAiRepository = WealthAiRepository()
) : ViewModel() {

    private val _messages = MutableStateFlow<List<AiChatMessage>>(
        listOf(
            AiChatMessage(
                id = "welcome",
                fromUser = false,
                text = "નમસ્તે! Welcome to your AI Investment & Wealth Assistant inside MY MONEY MANAGER.\n\n" +
                    "Ask me anything about your portfolio or daily expenses (રોજિંદા ખર્ચ અને બજેટ) in Gujarati or English — total spending, top expense categories, budget health, total investments, SIP totals, profit/loss breakdown, or goal planning (e.g., ₹10 લાખનું લક્ષ્ય).\n\n" +
                    "Note: Insights are strictly for financial education based on your recorded data. Future figures are estimates (not guaranteed returns), and I cannot execute buy/sell transactions."
            )
        )
    )
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _streamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val streamState: StateFlow<AiStreamState> = _streamState.asStateFlow()

    fun clearConversation() {
        _messages.value = _messages.value.take(1)
        _streamState.value = AiStreamState.Idle
    }

    fun askQuestion(
        question: String,
        summary: PortfolioSummary,
        investments: List<Investment>,
        accounts: List<BankAccount>,
        goals: List<InvestmentGoal>,
        expenseSummary: ExpenseMonthlySummary? = null,
        savingsReport: MonthlySavingsReport? = null
    ) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _streamState.value is AiStreamState.Loading || _streamState.value is AiStreamState.Streaming) {
            return
        }

        val userMsg = AiChatMessage(
            id = "u_${System.currentTimeMillis()}",
            fromUser = true,
            text = trimmed
        )
        val assistantMsgId = "a_${System.currentTimeMillis() + 1}"
        val recentHistory = _messages.value
            .drop(1)
            .filter { !it.error }
            .map { (if (it.fromUser) "User" else "Assistant") to it.text }

        _messages.value = _messages.value + userMsg + AiChatMessage(
            id = assistantMsgId,
            fromUser = false,
            text = "",
            streaming = true
        )

        viewModelScope.launch {
            _streamState.value = AiStreamState.Loading
            val accumulated = StringBuilder()
            try {
                val context = aiRepository.buildUserPortfolioContext(
                    summary = summary,
                    investments = investments,
                    accounts = accounts,
                    goals = goals,
                    expenseSummary = expenseSummary,
                    savingsReport = savingsReport
                )
                withTimeout(60_000L) {
                    aiRepository.streamAdvice(trimmed, context, recentHistory).collect { chunk ->
                        accumulated.append(chunk)
                        val currentText = accumulated.toString()
                        _streamState.value = AiStreamState.Streaming(currentText)
                        updateAssistantBubble(assistantMsgId, currentText, streaming = true, error = false)
                    }
                }
                if (accumulated.isNotBlank()) {
                    updateAssistantBubble(assistantMsgId, accumulated.toString(), streaming = false, error = false)
                    _streamState.value = AiStreamState.Idle
                } else {
                    val emptyMsg = "AI returned an empty response. Please try rephrasing your question."
                    updateAssistantBubble(assistantMsgId, emptyMsg, streaming = false, error = true)
                    _streamState.value = AiStreamState.Error(emptyMsg)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI streaming timed out", e)
                val msg = "Response timed out after 60 seconds. Please try again."
                updateAssistantBubble(assistantMsgId, msg, streaming = false, error = true)
                _streamState.value = AiStreamState.Error(msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI generation failed", e)
                val msg = e.localizedMessage ?: "Unable to connect to AI Wealth Assistant right now."
                updateAssistantBubble(assistantMsgId, msg, streaming = false, error = true)
                _streamState.value = AiStreamState.Error(msg)
            }
        }
    }

    private fun updateAssistantBubble(id: String, text: String, streaming: Boolean, error: Boolean) {
        _messages.value = _messages.value.map { msg ->
            if (msg.id == id) msg.copy(text = text, streaming = streaming, error = error) else msg
        }
    }

    private companion object {
        const val TAG = "WealthAiVM"
    }
}
