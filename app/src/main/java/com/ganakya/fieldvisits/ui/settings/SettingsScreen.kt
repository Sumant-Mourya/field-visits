package com.ganakya.fieldvisits.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ganakya.fieldvisits.BuildConfig
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Role
import com.ganakya.fieldvisits.ui.account.DeleteAccountDialog
import com.ganakya.fieldvisits.ui.common.Initials
import com.ganakya.fieldvisits.ui.common.OutlinedPanel
import com.ganakya.fieldvisits.ui.common.PanelDivider
import com.ganakya.fieldvisits.ui.common.SectionTitle
import kotlinx.coroutines.launch

private const val SOURCE_URL = "https://github.com/Sumant-Mourya/field-visits"
private const val PRIVACY_URL = "$SOURCE_URL/blob/main/PRIVACY.md"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    member: Member,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(member)),
) {
    val companyName by viewModel.companyName.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    // How many visits haven't been sent, while the sign-out question is open.
    var signOutWithUnsent by rememberSaveable { mutableStateOf<Int?>(null) }
    var deleteOpen by rememberSaveable { mutableStateOf(false) }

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
            SectionTitle("Account")
            OutlinedPanel {
                PlainRow(
                    title = member.name,
                    body = listOfNotNull(member.role.label, companyName).joinToString(" at ") + "\n" + member.email,
                    leading = { Initials(member.name) },
                )
                PanelDivider()
                PlainRow(
                    title = "Sign out",
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = {
                        scope.launch { if (member.role == Role.AGENT) signOutWithUnsent = viewModel.countNotSent() else signOutWithUnsent = 0 }
                    },
                )
            }

            if (member.role == Role.AGENT) {
                SectionTitle("Sync")
                OutlinedPanel {
                    ListItem(
                        headlineContent = { Text("Sync now") },
                        supportingContent = { Text("Send any visits still waiting on this phone") },
                        leadingContent = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                        trailingContent = {
                            if (isSyncing) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(enabled = !isSyncing, onClick = viewModel::syncNow),
                    )
                }
            }

            SectionTitle("Privacy")
            OutlinedPanel {
                PlainRow(
                    title = "Who sees your data",
                    body = if (member.role == Role.AGENT) {
                        "Visits you log, with their photo, location and time, go to your company. Its owner sees them. " +
                            "Other agents don't. Your location is only read while you log a visit."
                    } else {
                        "Only you see your team's visits. Each agent sees their own. The shop list is shared with the team."
                    },
                    icon = Icons.Rounded.Lock,
                )
                PanelDivider()
                LinkRow("Privacy policy", null, Icons.Rounded.PrivacyTip) { openLink(PRIVACY_URL) }
                PanelDivider()
                PlainRow(
                    title = if (member.role == Role.OWNER) "Delete account and team" else "Delete account",
                    icon = Icons.Rounded.DeleteForever,
                    color = MaterialTheme.colorScheme.error,
                    onClick = { deleteOpen = true },
                )
            }

            SectionTitle("About")
            OutlinedPanel {
                LinkRow("Source code", "github.com/Sumant-Mourya/field-visits", Icons.Rounded.Code) { openLink(SOURCE_URL) }
                PanelDivider()
                PlainRow(
                    title = "Version",
                    body = if (BuildConfig.FIREBASE_EMULATORS) "${BuildConfig.VERSION_NAME}, using the test server" else BuildConfig.VERSION_NAME,
                    icon = Icons.Rounded.Info,
                )
            }
        }
    }

    signOutWithUnsent?.let { unsent ->
        AlertDialog(
            onDismissRequest = { signOutWithUnsent = null },
            title = { Text("Sign out?") },
            text = {
                Text(
                    when (unsent) {
                        0 -> "You can sign in again at any time."
                        1 -> "1 visit hasn't been sent yet. It stays on this phone, and is sent when you sign in here again."
                        else -> "$unsent visits haven't been sent yet. They stay on this phone, and are sent when you sign in here again."
                    },
                )
            },
            confirmButton = { TextButton(onClick = viewModel::signOut) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { signOutWithUnsent = null }) { Text("Cancel") } },
        )
    }
    if (deleteOpen) {
        DeleteAccountDialog(
            role = member.role,
            action = viewModel.deleting,
            onDelete = viewModel::deleteAccount,
            onDismiss = {
                deleteOpen = false
                viewModel.deleting.clearError()
            },
        )
    }
}

@Composable
private fun PlainRow(
    title: String,
    body: String? = null,
    icon: ImageVector? = null,
    color: Color = Color.Unspecified,
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title, color = color) },
        supportingContent = body?.let { { Text(it) } },
        leadingContent = leading ?: icon?.let { { Icon(it, contentDescription = null, tint = if (color == Color.Unspecified) LocalContentColor.current else color) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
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
