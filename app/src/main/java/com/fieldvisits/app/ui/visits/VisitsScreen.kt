package com.fieldvisits.app.ui.visits

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldvisits.app.data.SyncStatus
import com.fieldvisits.app.data.Visit
import com.fieldvisits.app.sync.FakeServerSettings
import com.fieldvisits.app.ui.common.OutcomeLabel
import com.fieldvisits.app.ui.common.ShopThumbnail
import com.fieldvisits.app.ui.common.SyncBadge
import com.fieldvisits.app.ui.common.accuracyLabel
import com.fieldvisits.app.ui.common.coordinates
import com.fieldvisits.app.ui.common.colors
import com.fieldvisits.app.ui.common.formatTime
import com.fieldvisits.app.ui.common.formatToday
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun VisitsRoute(
    onLogVisit: () -> Unit,
    showSavedMessage: Boolean,
    onSavedMessageShown: () -> Unit,
    viewModel: VisitsViewModel = viewModel(factory = VisitsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val serverSettings by viewModel.serverSettings.collectAsStateWithLifecycle()
    val serverReceived by viewModel.serverReceived.collectAsStateWithLifecycle()
    val serverRejectsNext by viewModel.serverRejectsNext.collectAsStateWithLifecycle()

    VisitsScreen(
        state = state,
        serverSettings = serverSettings,
        serverReceived = serverReceived,
        serverRejectsNext = serverRejectsNext,
        showSavedMessage = showSavedMessage,
        onSavedMessageShown = onSavedMessageShown,
        onLogVisit = onLogVisit,
        onSyncNow = viewModel::syncNow,
        onResend = viewModel::resend,
        onSimulatedOfflineChange = viewModel::setSimulatedOffline,
        onFailureRateChange = viewModel::setFailureRate,
        onRejectNextChange = viewModel::setRejectNext,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisitsScreen(
    state: VisitsUiState,
    serverSettings: FakeServerSettings,
    serverReceived: Int,
    serverRejectsNext: Boolean,
    showSavedMessage: Boolean,
    onSavedMessageShown: () -> Unit,
    onLogVisit: () -> Unit,
    onSyncNow: () -> Unit,
    onResend: (String) -> Unit,
    onSimulatedOfflineChange: (Boolean) -> Unit,
    onFailureRateChange: (Float) -> Unit,
    onRejectNextChange: (Boolean) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var selectedVisitId by rememberSaveable { mutableStateOf<String?>(null) }
    var showTestPanel by rememberSaveable { mutableStateOf(false) }

    // The pull-to-refresh spinner shows only for a pull, not for every background sync.
    val syncing by rememberUpdatedState(state.isSyncing)
    var pullRefreshing by remember { mutableStateOf(false) }
    LaunchedEffect(pullRefreshing) {
        if (pullRefreshing) {
            delay(800) // let WorkManager start the job
            snapshotFlow { syncing }.first { !it }
            pullRefreshing = false
        }
    }

    LaunchedEffect(showSavedMessage) {
        if (showSavedMessage) {
            onSavedMessageShown()
            val message = if (state.isOffline) {
                "Visit saved on this phone. It will sync when there's signal."
            } else {
                "Visit saved. Syncing now."
            }
            scope.launch { snackbarHostState.showSnackbar(message) }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Today's visits", style = MaterialTheme.typography.titleLarge)
                        Text(
                            formatToday(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onSyncNow) {
                        SyncIcon(spinning = state.isSyncing)
                    }
                    IconButton(onClick = { showTestPanel = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Test the sync")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onLogVisit,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Log visit") },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = pullRefreshing,
            onRefresh = {
                pullRefreshing = true
                onSyncNow()
            },
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "offline") {
                    AnimatedVisibility(visible = state.isOffline) {
                        OfflineBanner(simulated = state.offlineIsSimulated)
                    }
                }
                item(key = "summary") { SummaryCard(state) }
                if (!state.loading && state.visits.isEmpty()) {
                    item(key = "empty") { EmptyState() }
                }
                items(state.visits, key = { it.id }) { visit ->
                    VisitCard(
                        visit = visit,
                        onClick = { selectedVisitId = visit.id },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }

    // Looked up from the live list, so the sheet updates while the visit syncs.
    state.visits.firstOrNull { it.id == selectedVisitId }?.let { visit ->
        VisitDetailSheet(
            visit = visit,
            onDismiss = { selectedVisitId = null },
            onRetry = onSyncNow,
            onResend = { onResend(visit.id) },
        )
    }

    if (showTestPanel) {
        SyncTestSheet(
            settings = serverSettings,
            serverReceived = serverReceived,
            rejectNext = serverRejectsNext,
            onDismiss = { showTestPanel = false },
            onSimulatedOfflineChange = onSimulatedOfflineChange,
            onFailureRateChange = onFailureRateChange,
            onRejectNextChange = onRejectNextChange,
            onSyncNow = onSyncNow,
        )
    }
}

@Composable
private fun SyncIcon(spinning: Boolean) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(spinning) {
        if (spinning) {
            rotation.animateTo(
                targetValue = rotation.value - 360f,
                animationSpec = infiniteRepeatable(tween(durationMillis = 1_000, easing = LinearEasing)),
            )
        } else {
            // Finish the turn in the same direction rather than spinning back.
            rotation.animateTo(floor(rotation.value / 360f) * 360f, tween(durationMillis = 400))
            rotation.snapTo(0f)
        }
    }
    Icon(
        Icons.Rounded.Sync,
        contentDescription = if (spinning) "Syncing" else "Sync now",
        modifier = Modifier.rotate(rotation.value),
    )
}

@Composable
private fun OfflineBanner(simulated: Boolean) {
    val colors = SyncStatus.PENDING.colors()
    Surface(
        color = colors.container,
        contentColor = colors.content,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.WifiOff, contentDescription = null)
            Column {
                Text(
                    if (simulated) "No signal (simulated)" else "No signal",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Keep logging. Visits are saved on this phone and sync when the network is back.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(state: VisitsUiState) {
    val total = state.visits.size
    val synced = state.syncedCount
    val waiting = state.waitingCount
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$total", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (total == 1) "visit today" else "visits today",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { if (total == 0) 0f else synced / total.toFloat() },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val allSynced = total > 0 && synced == total
                Icon(
                    if (allSynced) Icons.Rounded.CheckCircle else Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    when {
                        total == 0 -> "Nothing to sync yet"
                        allSynced -> "All $total synced to the server"
                        state.rejectedCount > 0 ->
                            "$synced synced, $waiting waiting, ${state.rejectedCount} rejected"
                        else -> "$synced synced, $waiting waiting on this phone"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 48.dp, start = 32.dp, end = 32.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Icon(
                Icons.Rounded.Storefront,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .padding(22.dp)
                    .size(40.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text("No visits yet today", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Tap Log visit after each shop. It works without signal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun VisitCard(visit: Visit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ShopThumbnail(photoPath = visit.photoPath, size = 64.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        visit.shopName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formatTime(visit.createdAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                OutcomeLabel(visit.outcome)
                if (visit.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        visit.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                SyncBadge(visit.syncStatus)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VisitDetailSheet(visit: Visit, onDismiss: () -> Unit, onRetry: () -> Unit, onResend: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            if (visit.photoPath != null) {
                AsyncImage(
                    model = File(visit.photoPath),
                    contentDescription = "Shop front",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(20.dp)),
                )
                Spacer(Modifier.height(16.dp))
            }
            Text(visit.shopName, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutcomeLabel(visit.outcome)
                Text(
                    "  ·  ${formatTime(visit.createdAt)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visit.note.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text("Note", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(visit.note, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sync", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                SyncBadge(visit.syncStatus)
            }
            Spacer(Modifier.height(8.dp))
            DetailRow("Upload attempts", visit.syncAttempts.toString())
            visit.syncedAt?.let { DetailRow("Reached the server", formatTime(it)) }
            visit.lastSyncError?.let { DetailRow("Last error", it) }
            DetailRow("Visit ID", visit.id.take(8))
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            LocationDetail(visit)
            if (visit.syncStatus == SyncStatus.REJECTED) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "The server refused this visit, so it isn't retried by itself. " +
                        "Send it again once the problem is fixed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visit.syncStatus != SyncStatus.SYNCED) {
                Spacer(Modifier.height(16.dp))
                val rejected = visit.syncStatus == SyncStatus.REJECTED
                FilledTonalButton(onClick = if (rejected) onResend else onRetry, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (rejected) "Send again" else "Retry now")
                }
            }
        }
    }
}

/** Where the photo was taken, with a link out to a maps app to check it against the shop. */
@Composable
private fun LocationDetail(visit: Visit) {
    val context = LocalContext.current
    val location = visit.location
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (location != null) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Location", style = MaterialTheme.typography.titleSmall)
            Text(
                if (location != null) "${location.coordinates()}  ·  ${location.accuracyLabel()}" else "Not recorded",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (location != null) {
                Text(
                    "Located at ${formatTime(location.capturedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (location != null) {
            TextButton(onClick = {
                val label = Uri.encode(visit.shopName)
                val geo = Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}($label)")
                val web = Uri.parse("https://www.google.com/maps/search/?api=1&query=${location.latitude},${location.longitude}")
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, geo))
                } catch (e: ActivityNotFoundException) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, web)) }
                }
            }) { Text("Open map") }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
}

/** Controls for the fake server, so a reviewer can watch visits fail and retry on purpose. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncTestSheet(
    settings: FakeServerSettings,
    serverReceived: Int,
    rejectNext: Boolean,
    onDismiss: () -> Unit,
    onSimulatedOfflineChange: (Boolean) -> Unit,
    onFailureRateChange: (Float) -> Unit,
    onRejectNextChange: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
        ) {
            Text("Test the sync", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "The server is a stub inside the app. Use these to make uploads fail and watch them retry.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            ListItem(
                headlineContent = { Text("Simulate no signal") },
                supportingContent = { Text("Every upload fails as if the phone were offline") },
                trailingContent = {
                    Switch(checked = settings.offline, onCheckedChange = onSimulatedOfflineChange)
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Server failure rate: ${(settings.failureRate * 100).roundToInt()}%",
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = settings.failureRate,
                onValueChange = onFailureRateChange,
                valueRange = 0f..1f,
                steps = 9,
            )
            Text(
                "Half the failures are 503 errors. The other half save on the server but lose the reply, " +
                    "to show that a retry does not create a duplicate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            ListItem(
                headlineContent = { Text("Reject the next upload") },
                supportingContent = { Text("The server answers 400. That visit is not retried until you send it again.") },
                trailingContent = { Switch(checked = rejectNext, onCheckedChange = onRejectNextChange) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "The server holds $serverReceived ${if (serverReceived == 1) "visit" else "visits"} " +
                            "(since the app started)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth()) {
                Button(onClick = onSyncNow, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync now")
                }
            }
        }
    }
}
