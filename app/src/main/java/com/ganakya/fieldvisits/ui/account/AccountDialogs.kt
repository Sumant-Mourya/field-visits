package com.ganakya.fieldvisits.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ganakya.fieldvisits.account.Role
import com.ganakya.fieldvisits.ui.common.ErrorNote
import com.ganakya.fieldvisits.ui.common.UserAction

/** Says exactly what will be deleted, and asks for the password before doing it. */
@Composable
fun DeleteAccountDialog(role: Role?, action: UserAction, onDelete: (password: String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!action.isRunning) onDismiss() },
        title = { Text(if (role == Role.OWNER) "Delete the whole team?" else "Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    when (role) {
                        Role.OWNER ->
                            "This deletes your account and everything in the company: all visits, photos, shops and reports, " +
                                "and every agent's place in it. It can't be undone."
                        Role.AGENT ->
                            "This deletes your account, and any visits on this phone that haven't been sent. Visits you've " +
                                "already sent stay with your company as its records. It can't be undone."
                        null -> "This deletes your account. It can't be undone."
                    },
                )
                PasswordField(value = password, onValueChange = { password = it }, onDone = { onDelete(password) })
                action.error?.let { ErrorNote(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(password) }, enabled = !action.isRunning && password.isNotEmpty()) {
                if (action.isRunning) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text("Delete", color = if (password.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !action.isRunning) { Text("Cancel") }
        },
    )
}
