package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.cyron.CyronCore.CyronContainer

class CyronViewModelFactory(
    private val container: CyronContainer,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(DashboardViewModel::class.java) -> DashboardViewModel(container) as T
        modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container) as T
        modelClass.isAssignableFrom(DiagnosticsViewModel::class.java) -> DiagnosticsViewModel(container) as T
        modelClass.isAssignableFrom(PrivacyViewModel::class.java) -> PrivacyViewModel(container) as T
        modelClass.isAssignableFrom(SecurityViewModel::class.java) -> SecurityViewModel(container) as T
        modelClass.isAssignableFrom(ModelManagerViewModel::class.java) -> ModelManagerViewModel(container) as T
        modelClass.isAssignableFrom(WakeWordViewModel::class.java) -> WakeWordViewModel(container) as T
        modelClass.isAssignableFrom(VoiceIdentityViewModel::class.java) -> VoiceIdentityViewModel(container) as T
        modelClass.isAssignableFrom(VoiceAssistantViewModel::class.java) -> VoiceAssistantViewModel(container) as T
        modelClass.isAssignableFrom(DeviceCenterViewModel::class.java) -> DeviceCenterViewModel(container) as T
        modelClass.isAssignableFrom(CommunicationCenterViewModel::class.java) -> CommunicationCenterViewModel(container) as T
        modelClass.isAssignableFrom(FileManagerViewModel::class.java) -> FileManagerViewModel(container) as T
        modelClass.isAssignableFrom(MemoryCenterViewModel::class.java) -> MemoryCenterViewModel(container) as T
        modelClass.isAssignableFrom(AICenterViewModel::class.java) -> AICenterViewModel(container) as T
        modelClass.isAssignableFrom(AIChatViewModel::class.java) -> AIChatViewModel(container) as T
        modelClass.isAssignableFrom(AIPersonaViewModel::class.java) -> AIPersonaViewModel(container) as T
        modelClass.isAssignableFrom(TaskPlannerViewModel::class.java) -> TaskPlannerViewModel(container) as T
        else -> throw IllegalArgumentException("Unknown CYRON view model: ${modelClass.name}")
    }
}
