package com.ganakya.fieldvisits.ui.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.ui.common.ErrorNote

/** For an agent who forgot their password. Firebase lets nobody else set it, not even the owner. */
@Composable
fun PasswordLinkDialog(viewModel: OwnerViewModel, agent: Member, onDismiss: () -> Unit) {
    val action = viewModel.passwordLink
    var sent by rememberSaveable { mutableStateOf(false) }
    // So the next one doesn't open with this one's error.
    DisposableEffect(action) { onDispose { action.clearError() } }
    AlertDialog(
        onDismissRequest = { if (!action.isRunning) onDismiss() },
        title = { Text(if (sent) "Email sent" else "New password for ${agent.name}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (sent) {
                        "Open the link in the email to ${agent.email} and choose the new password. It can take a few minutes, " +
                            "and may land in spam."
                    } else {
                        "This emails a link to ${agent.email}. Whoever opens it chooses the new password. The old one works until then."
                    },
                )
                action.error?.let { ErrorNote(it) }
            }
        },
        confirmButton = {
            if (sent) {
                TextButton(onClick = onDismiss) { Text("Close") }
            } else {
                TextButton(onClick = { viewModel.sendPasswordLink(agent, onDone = { sent = true }) }, enabled = !action.isRunning) {
                    if (action.isRunning) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp)) else Text("Send link")
                }
            }
        },
        dismissButton = { if (!sent) TextButton(onClick = onDismiss, enabled = !action.isRunning) { Text("Cancel") } },
    )
}
