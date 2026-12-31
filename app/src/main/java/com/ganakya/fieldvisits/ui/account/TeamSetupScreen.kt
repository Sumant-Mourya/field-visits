package com.ganakya.fieldvisits.ui.account

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ganakya.fieldvisits.ui.common.ErrorNote
import com.ganakya.fieldvisits.ui.common.MainButton

/** After signing up: the owner names their company. An agent only gets here if their team was deleted. */
@Composable
fun TeamSetupScreen(email: String, viewModel: AccountViewModel = viewModel(factory = AccountViewModel.Factory)) {
    var name by rememberSaveable { mutableStateOf("") }
    var company by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val action = viewModel.action

    AccountPage(title = "Your company", body = "One more step. Then you can add your agents.") {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(AccountViewModel.MAX_NAME) },
            label = { Text("Your name") },
            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = company,
            onValueChange = { company = it.take(AccountViewModel.MAX_NAME) },
            label = { Text("Company name") },
            leadingIcon = { Icon(Icons.Rounded.Business, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        action.error?.let { ErrorNote(it) }
        MainButton("Start company", isBusy = action.isRunning, onClick = { viewModel.startCompany(name, company) })
        Text(
            "Signed in as $email. If you're a field agent, you're not on a team right now: ask the owner to add you.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.align(Alignment.CenterHorizontally)) {
            TextButton(onClick = viewModel::signOut) { Text("Sign out") }
            TextButton(onClick = { deleting = true }) { Text("Delete account") }
        }
    }

    if (deleting) {
        DeleteAccountDialog(role = null, action = action, onDelete = viewModel::deleteAccount, onDismiss = { deleting = false })
    }
}
