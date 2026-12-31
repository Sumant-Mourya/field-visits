package com.ganakya.fieldvisits.ui.owner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.team.TeamVisit
import com.ganakya.fieldvisits.team.VisitFlag
import com.ganakya.fieldvisits.ui.common.TeamVisitSheet

private enum class OwnerTab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.Today),
    VISITS("Visits", Icons.Rounded.Storefront),
    REPORTS("Reports", Icons.Rounded.Assessment),
    TEAM("Team", Icons.Rounded.Groups),
}

/** The owner's side of the app: four tabs over the same company. */
@Composable
fun OwnerHome(
    owner: Member,
    onOpenSettings: () -> Unit,
    onAddAgent: () -> Unit,
    viewModel: OwnerViewModel = viewModel(factory = OwnerViewModel.factory(owner)),
    feed: FeedViewModel = viewModel(factory = FeedViewModel.factory(owner)),
) {
    var tab by rememberSaveable { mutableStateOf(OwnerTab.TODAY) }
    var showMap by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    BackHandler(enabled = tab != OwnerTab.TODAY) { tab = OwnerTab.TODAY }

    // Whatever the owner changed and couldn't be saved is said here, on every tab.
    val error = viewModel.action.error
    LaunchedEffect(error) {
        if (error != null) {
            snackbarHostState.showSnackbar(error)
            viewModel.action.clearError()
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                OwnerTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0), // each tab's own top bar takes care of the status bar
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                OwnerTab.TODAY -> OverviewTab(
                    viewModel = viewModel,
                    onOpenSettings = onOpenSettings,
                    onAddAgent = onAddAgent,
                    onOpenMap = {
                        feed.setFilter(FeedFilter())
                        showMap = true
                        tab = OwnerTab.VISITS
                    },
                    onOpenAgent = { agentId ->
                        feed.setFilter(FeedFilter(agentId = agentId))
                        showMap = false
                        tab = OwnerTab.VISITS
                    },
                )
                OwnerTab.VISITS -> FeedTab(
                    viewModel = viewModel,
                    feed = feed,
                    showMap = showMap,
                    onShowMapChange = { showMap = it },
                )
                OwnerTab.REPORTS -> ReportTab(
                    owner = owner,
                    onOpenAgent = { agentId, period ->
                        feed.setFilter(FeedFilter(period = period, agentId = agentId))
                        showMap = false
                        tab = OwnerTab.VISITS
                    },
                )
                OwnerTab.TEAM -> TeamTab(viewModel, onAddAgent)
            }
        }
    }
}

/** A visit with what the owner can do about it. */
@Composable
fun OwnerVisitSheet(viewModel: OwnerViewModel, visit: TeamVisit, flags: List<VisitFlag>, onDismiss: () -> Unit) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // The list only compares the days it shows; this looks for the same photo on any day.
    val reusedElsewhere by produceState<TeamVisit?>(null, visit.id) {
        if (flags.none { it is VisitFlag.SamePhoto }) value = viewModel.visitWithSamePhoto(visit)
    }
    val allFlags = flags + listOfNotNull(reusedElsewhere?.let { VisitFlag.SamePhoto(it.shopName) })

    TeamVisitSheet(visit = visit, flags = allFlags, showAgent = true, onDismiss = onDismiss) {
        Spacer(Modifier.height(16.dp))
        if (flags.any { it is VisitFlag.FarFromShop }) {
            FilledTonalButton(
                onClick = { viewModel.moveShopTo(visit) },
                enabled = !viewModel.action.isRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.EditLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("The shop is here: correct its place")
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Delete visit", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this visit?") },
            text = { Text("${visit.agentName}'s visit to ${visit.shopName} and its photo will be deleted for good.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.deleteVisit(visit.id, onDone = onDismiss)
                    },
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
