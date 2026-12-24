package com.fieldvisits.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fieldvisits.app.BuildConfig
import com.fieldvisits.app.sync.FakeServerSettings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SOURCE_URL = "https://github.com/Sumant-Mourya/field-visits"
private const val PRIVACY_URL = "$SOURCE_URL/blob/main/PRIVACY.md"

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.serverSettings.collectAsStateWithLifecycle()
    val serverReceived by viewModel.serverReceived.collectAsStateWithLifecycle()
    val rejectNext by viewModel.serverRejectsNext.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    SettingsScreen(
        settings = settings,
        serverReceived = serverReceived,
        rejectNext = rejectNext,
        isSyncing = isSyncing,
        onBack = onBack,
        onSyncNow = viewModel::syncNow,
        onSimulatedOfflineChange = viewModel::setSimulatedOffline,
        onFailureRateChange = viewModel::setFailureRate,
        onRejectNextChange = viewModel::setRejectNext,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: FakeServerSettings,
    serverReceived: Int,
    rejectNext: Boolean,
    isSyncing: Boolean,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    onSimulatedOfflineChange: (Boolean) -> Unit,
    onFailureRateChange: (Float) -> Unit,
    onRejectNextChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    fun openLink(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbarHostState.showSnackbar("No app on this phone can open the link") }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
        ) {
            SectionTitle("Sync")
            SettingsCard {
                ListItem(
                    headlineContent = { Text("Sync now") },
                    supportingContent = { Text("Send any visits still waiting on this phone") },
                    leadingContent = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                    trailingContent = {
                        if (isSyncing) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(enabled = !isSyncing, onClick = onSyncNow),
                )
            }

            SectionTitle("Test the sync")
            Text(
                "The server in this version is a demo inside the app. Use these to make uploads fail " +
                    "and watch them retry.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            SettingsCard {
                SwitchRow(
                    title = "Simulate no signal",
                    body = "Every upload fails as if the phone were offline",
                    icon = Icons.Rounded.WifiOff,
                    checked = settings.offline,
                    onCheckedChange = onSimulatedOfflineChange,
                )
                RowDivider()
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Server failure rate", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            "${(settings.failureRate * 100).roundToInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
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
                }
                RowDivider()
                SwitchRow(
                    title = "Reject the next upload",
                    body = "The server answers 400. That visit is not retried until you send it again.",
                    icon = Icons.Rounded.Block,
                    checked = rejectNext,
                    onCheckedChange = onRejectNextChange,
                )
                RowDivider()
                ListItem(
                    headlineContent = { Text("On the server") },
                    supportingContent = {
                        Text("$serverReceived ${if (serverReceived == 1) "visit" else "visits"} received since the app started")
                    },
                    leadingContent = {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }

            SectionTitle("About")
            SettingsCard {
                ListItem(
                    headlineContent = { Text("Your data stays on this phone") },
                    supportingContent = {
                        Text("Visits, photos and locations are kept on this phone. The demo server runs inside the app, so nothing is sent anywhere.")
                    },
                    leadingContent = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                RowDivider()
                LinkRow("Privacy policy", null, Icons.Rounded.PrivacyTip) { openLink(PRIVACY_URL) }
                RowDivider()
                LinkRow("Source code", "github.com/Sumant-Mourya/field-visits", Icons.Rounded.Code) { openLink(SOURCE_URL) }
                RowDivider()
                ListItem(
                    headlineContent = { Text("Version") },
                    supportingContent = { Text(BuildConfig.VERSION_NAME) },
                    leadingContent = { Icon(Icons.Rounded.Info, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(content = content)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun SwitchRow(
    title: String,
    body: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    )
}

@Composable
private fun LinkRow(title: String, body: String?, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = body?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}
