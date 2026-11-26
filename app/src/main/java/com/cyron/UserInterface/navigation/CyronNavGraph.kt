package com.cyron.UserInterface.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.cyron.CyronCore.CyronContainer
import com.cyron.UserInterface.screens.DashboardScreen
import com.cyron.UserInterface.screens.DiagnosticsScreen
import com.cyron.UserInterface.screens.PrivacyScreen
import com.cyron.UserInterface.screens.SecurityScreen
import com.cyron.UserInterface.screens.SettingsScreen
import com.cyron.UserInterface.screens.SplashScreen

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
    }
}
