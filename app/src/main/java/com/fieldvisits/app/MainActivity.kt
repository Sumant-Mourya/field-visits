package com.fieldvisits.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fieldvisits.app.ui.log.LogVisitRoute
import com.fieldvisits.app.ui.theme.FieldVisitsTheme
import com.fieldvisits.app.ui.visits.VisitsRoute

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FieldVisitsTheme {
                AppNavHost()
            }
        }
    }
}

private object Routes {
    const val VISITS = "visits"
    const val LOG_VISIT = "log-visit"
}

private const val VISIT_SAVED = "visit_saved"

@Composable
private fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.VISITS) {
        composable(Routes.VISITS) { entry ->
            val justSaved by entry.savedStateHandle.getStateFlow(VISIT_SAVED, false)
                .collectAsStateWithLifecycle()
            VisitsRoute(
                onLogVisit = { navController.navigate(Routes.LOG_VISIT) },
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
    }
}
