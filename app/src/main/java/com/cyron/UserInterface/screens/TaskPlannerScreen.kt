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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cyron.CyronCore.CyronContainer
import com.cyron.TaskPlanner.PlanStep
import com.cyron.TaskPlanner.StepStatus
import com.cyron.UserInterface.components.CyronTopBar
import com.cyron.UserInterface.components.GhostButton
import com.cyron.UserInterface.components.LabelValueRow
import com.cyron.UserInterface.components.NeonButton
import com.cyron.UserInterface.components.SectionCard
import com.cyron.UserInterface.theme.AmoledBlack
import com.cyron.UserInterface.theme.NeonCyan
import com.cyron.UserInterface.theme.NeonMagenta
import com.cyron.UserInterface.theme.SignalGreen
import com.cyron.UserInterface.theme.TextMuted
import com.cyron.UserInterface.theme.TextPrimary
import com.cyron.UserInterface.theme.TextSecondary
import com.cyron.UserInterface.viewmodel.CyronViewModelFactory
import com.cyron.UserInterface.viewmodel.TaskPlannerViewModel

@Composable
fun TaskPlannerScreen(container: CyronContainer, onBack: () -> Unit) {
    val viewModel: TaskPlannerViewModel = viewModel(
        factory = CyronViewModelFactory(container),
        key = "task_planner",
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
            title = "Task planner",
            subtitle = "Multi-step device plans, executed on this phone",
            onBack = onBack,
        )
        Spacer(Modifier.height(8.dp))

        SectionCard(
            title = "Request",
            subtitle = "Hindi, English or Hinglish. Join steps with “then” or “फिर”.",
            accent = NeonCyan,
        ) {
            OutlinedTextField(
                value = state.request,
                onValueChange = viewModel::setRequest,
                modifier = Modifier.fillMaxWidth(),
                placeholder = {
                    Text("open Camera then set a timer for 5 minutes", color = TextMuted)
                },
                maxLines = 3,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    text = "Build plan",
                    onClick = viewModel::plan,
                    enabled = state.request.isNotBlank() && !state.running,
                )
                GhostButton(
                    text = "Execute",
                    onClick = viewModel::execute,
                    enabled = state.plan != null && !state.running,
                    accent = SignalGreen,
                )
                if (state.running) {
                    GhostButton(
                        text = "Cancel",
                        onClick = viewModel::cancel,
                        accent = NeonMagenta,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        state.plan?.let { plan ->
            SectionCard(
                title = "Plan",
                subtitle = plan.summary,
                accent = NeonCyan,
            ) {
                LabelValueRow(
                    label = "Steps",
                    value = "${plan.completed} of ${plan.steps.size} done",
                    valueColor = if (plan.finished) SignalGreen else TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                plan.steps.forEachIndexed { index, step ->
                    StepRow(index = index + 1, step = step)
                }
            }
        }

        state.error?.let { error ->
            Spacer(Modifier.height(10.dp))
            Text(error, style = MaterialTheme.typography.bodySmall, color = NeonMagenta)
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Plans run through the instant router first; only unmatched steps reach the local model.",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StepRow(index: Int, step: PlanStep) {
    val color = when (step.status) {
        StepStatus.DONE -> SignalGreen
        StepStatus.RUNNING -> NeonCyan
        StepStatus.FAILED -> NeonMagenta
        StepStatus.SKIPPED -> TextMuted
        StepStatus.PENDING -> TextSecondary
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            text = "$index. ${step.description}",
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
        )
        Text(
            text = step.status.name + if (step.reply.isNotBlank()) " · ${step.reply}" else "",
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}
