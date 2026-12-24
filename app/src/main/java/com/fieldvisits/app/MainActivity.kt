package com.fieldvisits.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fieldvisits.app.data.AppPreferences
import com.fieldvisits.app.ui.log.LogVisitRoute
import com.fieldvisits.app.ui.settings.SettingsRoute
import com.fieldvisits.app.ui.theme.FieldVisitsTheme
import com.fieldvisits.app.ui.visits.VisitsRoute
import com.fieldvisits.app.ui.welcome.WelcomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Shows the launch screen (the shop icon on green) until the first frame is drawn.
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = (application as FieldVisitsApp).container.preferences
        setContent {
            FieldVisitsTheme {
                AppNavHost(preferences)
            }
        }
    }
}

private object Routes {
    const val WELCOME = "welcome"
    const val VISITS = "visits"
    const val LOG_VISIT = "log-visit"
    const val SETTINGS = "settings"
}

private const val VISIT_SAVED = "visit_saved"

@Composable
private fun AppNavHost(preferences: AppPreferences) {
    val navController = rememberNavController()
    // Decided once, so turning the phone after Get started doesn't bring the welcome back.
    val start = rememberSaveable { if (preferences.welcomeDone) Routes.VISITS else Routes.WELCOME }
    NavHost(navController = navController, startDestination = start) {
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onGetStarted = {
                    preferences.welcomeDone = true
                    navController.navigate(Routes.VISITS) {
                        popUpTo(Routes.WELCOME) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.VISITS) { entry ->
            val justSaved by entry.savedStateHandle.getStateFlow(VISIT_SAVED, false)
                .collectAsStateWithLifecycle()
            VisitsRoute(
                onLogVisit = { navController.navigate(Routes.LOG_VISIT) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                showSavedMessage = justSaved,
                onSavedMessageShown = { entry.savedStateHandle[VISIT_SAVED] = false },
            )
        }
        composable(Routes.LOG_VISIT) {
            LogVisitRoute(
                onDone = { saved ->
                    if (saved) navController.previousBackStackEntry?.savedStateHandle?.set(VISIT_SAVED, true)
                    navController.popBackStack()
                },
            )
        }
        composable(Routes.SETTINGS) { entry ->
            SettingsRoute(onBack = { navController.leave(entry) })
        }
    }
}

/** Goes back from [entry], ignoring a second tap while the screen is already leaving. */
private fun NavHostController.leave(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) popBackStack()
}
