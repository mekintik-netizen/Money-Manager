package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BankAccount
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.MonthlySavingsReport
import com.example.data.model.PortfolioSummary
import com.example.ui.components.ComplianceDisclaimerBanner
import com.example.ui.theme.EmeraldDeep
import com.example.ui.viewmodel.AiChatMessage
import com.example.ui.viewmodel.AiStreamState
import com.example.ui.viewmodel.WealthAiViewModel

private val GujaratiAndEnglishQuickPrompts = listOf(
    "આ મહિને હાથ પર કેટલા પૈસા બચ્યા?",
    "મારી માસિક બચત કેવી રીતે વધારી શકું?",
    "આ મહિને મારો કુલ ખર્ચ કેટલો થયો?",
    "કઈ કેટેગરીમાં સૌથી વધુ ખર્ચ થયો?",
    "મારું કુલ રોકાણ કેટલું છે?",
    "મારી બધી SIP મળીને કેટલી થાય છે?",
    "કયા રોકાણમાં કેટલો નફો થયો?",
    "કયા રોકાણમાં નુકસાન છે?",
    "એક વર્ષમાં મારું રોકાણ કેટલું થઈ શકે?",
    "મારી રોકાણ કેટેગરી પ્રમાણે કેટલા ટકા પૈસા છે?",
    "મારા ₹10 લાખના લક્ષ્ય સુધી પહોંચવા કેટલું રોકાણ કરવું જોઈએ?",
    "મારી SIP વધારવી જોઈએ કે નહીં?",
    "Analyze my portfolio risk concentration & diversification",
    "Give me a monthly & yearly investment summary"
)

@Composable
fun AiAssistantScreen(
    aiViewModel: WealthAiViewModel,
    summary: PortfolioSummary,
    investments: List<Investment>,
    accounts: List<BankAccount>,
    goals: List<InvestmentGoal>,
    expenseSummary: ExpenseMonthlySummary? = null,
    savingsReport: MonthlySavingsReport? = null,
    onNavigateBack: (() -> Unit)? = null
) {
    val messages by aiViewModel.messages.collectAsStateWithLifecycle()
    val streamState by aiViewModel.streamState.collectAsStateWithLifecycle()
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isBusy = streamState is AiStreamState.Loading || streamState is AiStreamState.Streaming

    LaunchedEffect(messages.size, streamState) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (onNavigateBack != null) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("ai_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("AI Wealth Assistant", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "ગુજરાતી & English • Private Authenticated Data Only",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = { aiViewModel.clearConversation() },
                enabled = !isBusy
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reset chat")
            }
        }

        ComplianceDisclaimerBanner(
            text = "Financial education only (not SEBI-registered advice). Future values are estimates, never guaranteed. AI cannot execute buy/sell trades.",
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(8.dp))

        // Gujarati + English Prompt Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(GujaratiAndEnglishQuickPrompts) { prompt ->
                SuggestionChip(
                    onClick = {
                        if (!isBusy) {
                            aiViewModel.askQuestion(prompt, summary, investments, accounts, goals, expenseSummary, savingsReport)
                        }
                    },
                    label = { Text(prompt, maxLines = 1) }
                )
            }
        }

        // Chat Stream
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(message = msg)
            }
        }

        // Input Composer
        Surface(
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask in ગુજરાતી or English…") },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val q = inputText.trim()
                        if (q.isNotEmpty() && !isBusy) {
                            inputText = ""
                            aiViewModel.askQuestion(q, summary, investments, accounts, goals, expenseSummary, savingsReport)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    modifier = Modifier.testTag("ai_send_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send question",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: AiChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.fromUser) 16.dp else 4.dp,
                bottomEnd = if (message.fromUser) 4.dp else 16.dp
            ),
            color = when {
                message.fromUser -> EmeraldDeep
                message.error -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = if (message.fromUser) null else BorderStroke(
                1.dp,
                if (message.error) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth(0.90f)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (message.streaming && message.text.isBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Analyzing your portfolio…", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = when {
                            message.fromUser -> Color.White
                            message.error -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }
    }
}
