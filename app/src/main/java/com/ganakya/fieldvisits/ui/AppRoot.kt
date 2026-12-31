package com.ganakya.fieldvisits.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ganakya.fieldvisits.AppContainer
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Role
import com.ganakya.fieldvisits.account.Session
import com.ganakya.fieldvisits.team.PhotoSize
import com.ganakya.fieldvisits.ui.account.LoadingScreen
import com.ganakya.fieldvisits.ui.account.RemovedScreen
import com.ganakya.fieldvisits.ui.account.SignInScreen
import com.ganakya.fieldvisits.ui.account.TeamSetupScreen
import com.ganakya.fieldvisits.ui.common.LocalVisitPhotos
import com.ganakya.fieldvisits.ui.history.HistoryScreen
import com.ganakya.fieldvisits.ui.log.LogVisitRoute
import com.ganakya.fieldvisits.ui.owner.AddAgentScreen
import com.ganakya.fieldvisits.ui.owner.OwnerHome
import com.ganakya.fieldvisits.ui.settings.SettingsScreen
import com.ganakya.fieldvisits.ui.update.UpdatePrompt
import com.ganakya.fieldvisits.ui.visits.VisitsRoute
import com.ganakya.fieldvisits.ui.welcome.WelcomeScreen

private object Routes {
    const val HOME = "home"
    const val LOG_VISIT = "log-visit"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val ADD_AGENT = "add-agent"
}

private const val VISIT_SAVED = "visit_saved"

/** Decides which side of the app to show, from who is signed in. It follows changes as they happen. */
@Composable
fun AppRoot(container: AppContainer) {
    val session by container.accounts.session.collectAsStateWithLifecycle()
    var welcomeDone by remember { mutableStateOf(container.preferences.welcomeDone) }
    var isLoggingVisit by remember { mutableStateOf(false) }

    when (val now = session) {
        Session.Loading -> LoadingScreen(onSignOut = container.accounts::signOut)
        Session.SignedOut -> if (welcomeDone) {
            SignInScreen()
        } else {
            WelcomeScreen(
                onGetStarted = {
                    container.preferences.welcomeDone = true
                    welcomeDone = true
                },
            )
        }
        is Session.NoTeam -> TeamSetupScreen(now.email)
        is Session.Removed -> RemovedScreen(now.member, onSignOut = container.accounts::signOut)
        is Session.SignedIn -> {
            val photos: suspend (String, PhotoSize) -> java.io.File? = remember(now.member.companyId) {
                { visitId, size -> container.cloudPhotos.file(now.member.companyId, visitId, size) }
            }
            // Someone else signing in starts from a clean slate.
            key(now.member.uid) {
                CompositionLocalProvider(LocalVisitPhotos provides photos) {
                    if (now.member.role == Role.OWNER) OwnerNavHost(now.member) else AgentNavHost(now.member, onLoggingVisit = { isLoggingVisit = it })
                }
            }
        }
    }
    // Even a compulsory update waits for a visit that is being filled in.
    if (!isLoggingVisit) UpdatePrompt(container.updates)
}

@Composable
private fun OwnerNavHost(owner: Member) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            OwnerHome(
                owner,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onAddAgent = { navController.navigate(Routes.ADD_AGENT) },
            )
        }
        composable(Routes.ADD_AGENT) { entry -> AddAgentScreen(owner, onBack = { navController.leave(entry) }) }
        composable(Routes.SETTINGS) { entry -> SettingsScreen(owner, onBack = { navController.leave(entry) }) }
    }
}

@Composable
private fun AgentNavHost(agent: Member, onLoggingVisit: (Boolean) -> Unit) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) { entry ->
            val justSaved by entry.savedStateHandle.getStateFlow(VISIT_SAVED, false).collectAsStateWithLifecycle()
            VisitsRoute(
                name = agent.name,
                onLogVisit = { navController.navigate(Routes.LOG_VISIT) },
                onOpenHistory = { navController.navigate(Routes.HISTORY) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                showSavedMessage = justSaved,
                onSavedMessageShown = { entry.savedStateHandle[VISIT_SAVED] = false },
            )
        }
        composable(Routes.LOG_VISIT) {
            DisposableEffect(Unit) {
                onLoggingVisit(true)
                onDispose { onLoggingVisit(false) }
            }
            LogVisitRoute(
                onDone = { saved ->
                    if (saved) navController.previousBackStackEntry?.savedStateHandle?.set(VISIT_SAVED, true)
                    navController.popBackStack()
                },
            )
        }
        composable(Routes.HISTORY) { entry -> HistoryScreen(agent, onBack = { navController.leave(entry) }) }
        composable(Routes.SETTINGS) { entry -> SettingsScreen(agent, onBack = { navController.leave(entry) }) }
    }
}

/** Goes back from [entry], ignoring a second tap while the screen is already leaving. */
private fun NavHostController.leave(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) popBackStack()
}
