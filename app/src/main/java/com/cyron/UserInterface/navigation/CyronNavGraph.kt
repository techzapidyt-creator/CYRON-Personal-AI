package com.cyron.UserInterface.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.screens.AICenterScreen
import com.cyron.UserInterface.screens.AIChatScreen
import com.cyron.UserInterface.screens.AIPersonaScreen
import com.cyron.UserInterface.screens.TaskPlannerScreen
import com.cyron.UserInterface.screens.CommunicationCenterScreen
import com.cyron.UserInterface.screens.DashboardScreen
import com.cyron.UserInterface.screens.DeviceCenterScreen
import com.cyron.UserInterface.screens.DiagnosticsScreen
import com.cyron.UserInterface.screens.FileManagerScreen
import com.cyron.UserInterface.screens.MemoryCenterScreen
import com.cyron.UserInterface.screens.ModelManagerScreen
import com.cyron.UserInterface.screens.PrivacyScreen
import com.cyron.UserInterface.screens.SecurityScreen
import com.cyron.UserInterface.screens.SettingsScreen
import com.cyron.UserInterface.screens.SplashScreen
import com.cyron.UserInterface.screens.VoiceAssistantCenterScreen
import com.cyron.UserInterface.screens.VoiceIdentityScreen
import com.cyron.UserInterface.screens.WakeWordCenterScreen

@Composable
fun CyronNavGraph(
    container: CyronContainer,
    activity: FragmentActivity,
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = CyronRoutes.SPLASH,
        modifier = modifier,
    ) {
        composable(CyronRoutes.SPLASH) {
            SplashScreen(
                container = container,
                onEnterDashboard = {
                    navController.navigate(CyronRoutes.DASHBOARD) {
                        popUpTo(CyronRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onOpenDiagnostics = {
                    navController.navigate(CyronRoutes.DIAGNOSTICS) {
                        popUpTo(CyronRoutes.SPLASH) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(CyronRoutes.DIAGNOSTICS) {
            DiagnosticsScreen(
                container = container,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(CyronRoutes.DASHBOARD) {
                            popUpTo(CyronRoutes.DIAGNOSTICS) { inclusive = true }
                        }
                    }
                },
                onContinue = {
                    navController.navigate(CyronRoutes.DASHBOARD) {
                        popUpTo(CyronRoutes.DIAGNOSTICS) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(CyronRoutes.DASHBOARD) {
            DashboardScreen(
                container = container,
                onOpenSettings = { navController.navigate(CyronRoutes.SETTINGS) },
                onOpenPrivacy = { navController.navigate(CyronRoutes.PRIVACY) },
                onOpenSecurity = { navController.navigate(CyronRoutes.SECURITY) },
                onOpenDiagnostics = { navController.navigate(CyronRoutes.DIAGNOSTICS) },
                onOpenModels = { navController.navigate(CyronRoutes.MODELS) },
                onOpenWakeWord = { navController.navigate(CyronRoutes.WAKE_WORD) },
                onOpenVoiceIdentity = { navController.navigate(CyronRoutes.VOICE_IDENTITY) },
                onOpenVoiceAssistant = { navController.navigate(CyronRoutes.VOICE_ASSISTANT) },
                onOpenDeviceCenter = { navController.navigate(CyronRoutes.DEVICE_CENTER) },
                onOpenCommunication = { navController.navigate(CyronRoutes.COMMUNICATION) },
                onOpenFiles = { navController.navigate(CyronRoutes.FILES) },
                onOpenMemory = { navController.navigate(CyronRoutes.MEMORY) },
                onOpenAICenter = { navController.navigate(CyronRoutes.AI_CENTER) },
                onOpenAIChat = { navController.navigate(CyronRoutes.AI_CHAT) },
                onOpenAIPersonas = { navController.navigate(CyronRoutes.AI_PERSONAS) },
                onOpenAIPlanner = { navController.navigate(CyronRoutes.AI_PLANNER) },
            )
        }

        composable(CyronRoutes.SETTINGS) {
            SettingsScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.PRIVACY) {
            PrivacyScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.SECURITY) {
            SecurityScreen(
                container = container,
                activity = activity,
                onBack = { navController.popBackStack() },
            )
        }

        // ------------------------------------------------------------ Step 2
        composable(CyronRoutes.MODELS) {
            ModelManagerScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.WAKE_WORD) {
            WakeWordCenterScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(CyronRoutes.SETTINGS) },
            )
        }

        composable(CyronRoutes.VOICE_IDENTITY) {
            VoiceIdentityScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.VOICE_ASSISTANT) {
            VoiceAssistantCenterScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        // ------------------------------------------------------------ Step 3
        composable(CyronRoutes.DEVICE_CENTER) {
            DeviceCenterScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.COMMUNICATION) {
            CommunicationCenterScreen(
                container = container,
                activity = activity,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.FILES) {
            FileManagerScreen(
                container = container,
                activity = activity,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.MEMORY) {
            MemoryCenterScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        // ------------------------------------------------------------ Step 4
        composable(CyronRoutes.AI_CENTER) {
            AICenterScreen(
                container = container,
                onBack = { navController.popBackStack() },
                onOpenChat = { navController.navigate(CyronRoutes.AI_CHAT) },
                onOpenPersonas = { navController.navigate(CyronRoutes.AI_PERSONAS) },
                onOpenPlanner = { navController.navigate(CyronRoutes.AI_PLANNER) },
            )
        }

        composable(CyronRoutes.AI_CHAT) {
            AIChatScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.AI_PERSONAS) {
            AIPersonaScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }

        composable(CyronRoutes.AI_PLANNER) {
            TaskPlannerScreen(
                container = container,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
