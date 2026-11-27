package com.cyron.UserInterface.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.LocalAIEngine.PersonaStyle
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonViolet
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.AIPersonaViewModel
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory

@Composable
fun AIPersonaScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: AIPersonaViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "ai_personas",
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .background(AmoledBlack)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        CyronTopBar(
            title = "Persona studio",
            subtitle = "Reply style for the local model",
            onBack = onBack,
        )
        Spacer(Modifier.height(8.dp))

        PersonaStyle.entries.forEach { persona ->
            val selected = state.persona == persona
            SectionCard(
                title = persona.label,
                subtitle = persona.tagline,
                accent = if (selected) SignalGreen else NeonViolet,
            ) {
                Text(
                    text = persona.systemPrompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (selected) {
                        Text(
                            text = "ACTIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        GhostButton(
                            text = "Use ${persona.label}",
                            onClick = { viewModel.select(persona) },
                            accent = NeonCyan,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (state.message.isNotBlank()) {
            Text(state.message, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "The persona is a local system prompt. It never leaves the device.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(24.dp))
    }
}
