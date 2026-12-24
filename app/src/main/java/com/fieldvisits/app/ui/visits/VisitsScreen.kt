package com.fieldvisits.app.ui.visits

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.fieldvisits.app.data.Outcome
import com.fieldvisits.app.data.SyncStatus
import com.fieldvisits.app.data.Visit
import com.fieldvisits.app.ui.common.OutcomePill
import com.fieldvisits.app.ui.common.ShopThumbnail
import com.fieldvisits.app.ui.common.SyncBadge
import com.fieldvisits.app.ui.common.SyncIndicator
import com.fieldvisits.app.ui.common.accuracyLabel
import com.fieldvisits.app.ui.common.colors
import com.fieldvisits.app.ui.common.coordinates
import com.fieldvisits.app.ui.common.formatDay
import com.fieldvisits.app.ui.common.formatWhen
import com.fieldvisits.app.ui.theme.LightStatusBarIcons
import com.fieldvisits.app.ui.theme.heroColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalTime
import kotlin.math.floor

@Composable
fun VisitsRoute(
    onLogVisit: () -> Unit,
    onOpenSettings: () -> Unit,
    showSavedMessage: Boolean,
    onSavedMessageShown: () -> Unit,
    viewModel: VisitsViewModel = viewModel(factory = VisitsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    VisitsScreen(
        state = state,
        showSavedMessage = showSavedMessage,
        onSavedMessageShown = onSavedMessageShown,
        onLogVisit = onLogVisit,
        onOpenSettings = onOpenSettings,
        onSyncNow = viewModel::syncNow,
        onResend = viewModel::resend,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisitsScreen(
    state: VisitsUiState,
    showSavedMessage: Boolean,
    onSavedMessageShown: () -> Unit,
    onLogVisit: () -> Unit,
    onOpenSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onResend: (String) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var selectedVisitId by rememberSaveable { mutableStateOf<String?>(null) }
    val hero = heroColors()
    LightStatusBarIcons() // the top of this screen is brand green in both themes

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

    // With no signal the sync job just waits for the network, so say so rather than seem to do nothing.
    val syncNow = {
        onSyncNow()
        if (state.isOffline) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("No signal. Visits will sync when the network is back.")
            }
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
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(greeting(LocalTime.now().hour), style = MaterialTheme.typography.titleLarge)
                        Text(
                            formatDay(state.today),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = syncNow) {
                        SyncIcon(spinning = state.isSyncing)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = hero.top,
                    scrolledContainerColor = hero.top,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onLogVisit,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                // The extended FAB hides its text from TalkBack and is announced by its icon's label.
                icon = { Icon(Icons.Rounded.Add, contentDescription = "Log visit") },
                text = { Text("Log visit") },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = pullRefreshing,
            onRefresh = {
                pullRefreshing = true
                syncNow()
            },
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "hero") { TodayHeader(state) }
                if (state.earlierNotSynced.isNotEmpty()) {
                    item(key = "earlier-header") {
                        SectionHeader("From earlier days", "not synced yet", Modifier.animateItem())
                    }
                    items(state.earlierNotSynced, key = { it.id }) { visit ->
                        VisitCard(
                            visit = visit,
                            onClick = { selectedVisitId = visit.id },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                if (state.visits.isNotEmpty()) {
                    item(key = "today-header") { SectionHeader("Today's visits", null, Modifier.animateItem()) }
                }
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

    // Looked up from the live lists, so the sheet updates while the visit syncs.
    (state.visits + state.earlierNotSynced).firstOrNull { it.id == selectedVisitId }?.let { visit ->
        VisitDetailSheet(
            visit = visit,
            isOffline = state.isOffline,
            onDismiss = { selectedVisitId = null },
            onRetry = onSyncNow,
            onResend = { onResend(visit.id) },
        )
    }
}

private fun greeting(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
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

/** The green block under the top bar: the day in numbers, and where syncing stands. */
@Composable
private fun TodayHeader(state: VisitsUiState) {
    val total = state.visits.size
    val orders = state.visits.count { it.outcome == Outcome.ORDER_PLACED }
    val synced = state.syncedCount
    val allSynced = total > 0 && synced == total && state.earlierNotSynced.isEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(heroColors().brush)
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
    ) {
        AnimatedVisibility(visible = state.isOffline) {
            OfflineNotice(simulated = state.offlineIsSimulated, modifier = Modifier.padding(bottom = 14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(value = "$total", label = if (total == 1) "Visit" else "Visits", modifier = Modifier.weight(1f))
            StatTile(value = "$orders", label = if (orders == 1) "Order" else "Orders", modifier = Modifier.weight(1f))
            StatTile(value = if (total == 0) "0" else "$synced/$total", label = "Synced", modifier = Modifier.weight(1f))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 14.dp, start = 2.dp),
        ) {
            Icon(
                when {
                    allSynced -> Icons.Rounded.CheckCircle
                    state.rejectedCount > 0 -> Icons.Rounded.ReportProblem
                    else -> Icons.Rounded.CloudQueue
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Text(syncSummary(state), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f))
        }
    }
}

private fun syncSummary(state: VisitsUiState): String {
    val total = state.visits.size
    val synced = state.syncedCount
    val waiting = state.waitingCount
    val earlier = state.earlierNotSynced.size
    return when {
        total == 0 && earlier > 0 -> "$earlier from earlier days not synced yet"
        total == 0 -> "Nothing to sync yet"
        synced == total && earlier > 0 -> "Today's are synced. $earlier from earlier days still to go"
        synced == total -> "All synced to the server"
        // Only the counts that aren't zero: "1 synced, 1 rejected", not "…, 0 waiting, …".
        else -> listOfNotNull(
            "$synced synced".takeIf { synced > 0 },
            "$waiting waiting on this phone".takeIf { waiting > 0 },
            "${state.rejectedCount} rejected".takeIf { state.rejectedCount > 0 },
        ).joinToString(", ")
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        contentColor = Color.White,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold))
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.78f))
        }
    }
}

@Composable
private fun OfflineNotice(simulated: Boolean, modifier: Modifier = Modifier) {
    val colors = SyncStatus.PENDING.colors()
    Surface(
        color = colors.container,
        contentColor = colors.content,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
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
private fun SectionHeader(title: String, detail: String?, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail != null) {
            Text(
                "  ·  $detail",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 40.dp, start = 32.dp, end = 32.dp),
    ) {
        Box(Modifier.size(116.dp)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(104.dp)) {
                Icon(
                    Icons.Rounded.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(26.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                border = BorderStroke(4.dp, MaterialTheme.colorScheme.background),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-2).dp, y = (-2).dp),
            ) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.padding(9.dp).size(22.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("No visits yet today", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "After each shop, tap Log visit. It works without signal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisitCard(visit: Visit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ShopThumbnail(photoPath = visit.photoPath, size = 72.dp)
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
                        formatWhen(visit.createdAt),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (visit.note.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        visit.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Outcome on the left, sync state on the right; on a narrow screen they stack.
                FlowRow(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutcomePill(visit.outcome)
                    SyncIndicator(visit.syncStatus)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VisitDetailSheet(
    visit: Visit,
    isOffline: Boolean,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onResend: () -> Unit,
) {
    // Opens fully: the sync record and the location are below the photo, and they're the point.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // The sheet's window keeps the white status-bar icons of the green screen behind it.
        properties = ModalBottomSheetProperties(
            isAppearanceLightStatusBars = false,
            isAppearanceLightNavigationBars = !isSystemInDarkTheme(),
        ),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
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
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutcomePill(visit.outcome)
                Spacer(Modifier.width(10.dp))
                Text(
                    formatWhen(visit.createdAt),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visit.note.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Note", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(visit.note, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sync", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        SyncBadge(visit.syncStatus)
                    }
                    Spacer(Modifier.height(6.dp))
                    DetailRow("Upload attempts", visit.syncAttempts.toString())
                    visit.syncedAt?.let { DetailRow("Reached the server", formatWhen(it)) }
                    visit.lastSyncError?.let { DetailRow("Last error", it) }
                    DetailRow("Visit ID", visit.id.take(8))
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LocationDetail(visit)
                }
            }
            val rejected = visit.syncStatus == SyncStatus.REJECTED
            if (rejected) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "The server refused this visit, so it isn't retried by itself. " +
                        "Send it again once the problem is fixed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visit.syncStatus != SyncStatus.SYNCED && !rejected && isOffline) {
                // Retrying can't help with no signal; it goes by itself once the network is back.
                Spacer(Modifier.height(16.dp))
                Text(
                    "No signal. This visit will be sent by itself when the network is back.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (visit.syncStatus != SyncStatus.SYNCED) {
                Spacer(Modifier.height(16.dp))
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
                    "Located at ${formatWhen(location.capturedAt)}",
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
