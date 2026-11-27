package com.cyron.UserInterface.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.SurfaceElevated
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.AIChatViewModel
import com.cyron.UserInterface.viewmodel.ChatMessage
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory

@Composable
fun AIChatScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: AIChatViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "ai_chat",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .padding(horizontal = 16.dp),
    ) {
        CyronTopBar(
            title = "AI chat tester",
            subtitle = if (state.llm.loaded) {
                state.llm.modelLabel + " · " + state.llm.persona.label
            } else {
                "Instant router first · local model loads on demand"
            },
            onBack = onBack,
            trailing = {
                GhostButton(
                    text = "Clear",
                    onClick = viewModel::clearHistory,
                    accent = NeonMagenta,
                )
            },
        )

        if (state.messages.isEmpty()) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = "Ask anything in Hindi, English or Hinglish.\n" +
                        "Device commands answer instantly; chat uses the local model.\n" +
                        "Every turn is saved to encrypted memory.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.messages) { message -> ChatBubble(message) }
            }
        }

        state.error?.let { error ->
            Text(error, style = MaterialTheme.typography.labelSmall, color = NeonMagenta)
        }
        if (state.busy) {
            Text(
                text = "CYRON is thinking locally…",
                style = MaterialTheme.typography.labelSmall,
                color = NeonCyan,
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.input,
                onValueChange = viewModel::setInput,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message CYRON", color = TextMuted) },
                maxLines = 4,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = ImeAction.Send,
                ),
            )
            IconButton(
                onClick = viewModel::send,
                enabled = !state.busy && state.input.isNotBlank(),
            ) {
                Icon(Icons.Rounded.Send, contentDescription = "Send", tint = NeonCyan)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isUser) SurfaceElevated else NeonViolet.copy(alpha = 0.16f))
                .padding(12.dp),
        ) {
            Text(
                text = if (isUser) "You" else "CYRON",
                style = MaterialTheme.typography.labelSmall,
                color = if (isUser) TextMuted else SignalGreen,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
            )
        }
    }
}
