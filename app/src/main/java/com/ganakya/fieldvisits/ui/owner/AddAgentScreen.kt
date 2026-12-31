package com.ganakya.fieldvisits.ui.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ganakya.fieldvisits.account.AccountRepository
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.cloud.UserMessageException
import com.ganakya.fieldvisits.containerViewModel
import com.ganakya.fieldvisits.team.TeamRepository
import com.ganakya.fieldvisits.ui.account.AccountViewModel
import com.ganakya.fieldvisits.ui.account.PasswordField
import com.ganakya.fieldvisits.ui.account.checkEmail
import com.ganakya.fieldvisits.ui.account.checkName
import com.ganakya.fieldvisits.ui.account.checkNewPassword
import com.ganakya.fieldvisits.ui.common.ErrorNote
import com.ganakya.fieldvisits.ui.common.MainButton
import com.ganakya.fieldvisits.ui.common.OutlinedPanel
import com.ganakya.fieldvisits.ui.common.UserAction
import com.ganakya.fieldvisits.ui.common.shareText
import kotlinx.coroutines.flow.first

class AddAgentViewModel(
    private val owner: Member,
    private val team: TeamRepository,
    private val accounts: AccountRepository,
) : ViewModel() {

    val action = UserAction(viewModelScope)

    /** Kept here, so it outlives a turn of the phone but is never written to its storage. */
    var password by mutableStateOf("")

    /** The account exists, and the owner can pass its details on. */
    var isAdded by mutableStateOf(false)
        private set

    /** Makes the agent's account. They sign in with exactly this email and password. */
    fun add(name: String, email: String) = action.run {
        checkName(name, "Enter the agent's name")
        checkEmail(email)
        checkNewPassword(password)
        team.agents(owner.companyId).first().firstOrNull { it.email.equals(email.trim(), ignoreCase = true) }?.let {
            throw UserMessageException(
                if (it.active) "${it.name} already uses this email" else "${it.name} used this email. Let them back in from the Removed list.",
            )
        }
        accounts.addAgent(owner, name, email, password)
        isAdded = true
    }

    companion object {
        fun factory(owner: Member) = containerViewModel { AddAgentViewModel(owner, it.team, it.accounts) }
    }
}

/** The owner chooses an agent's email and password. Once the account exists, they can send both to the agent. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAgentScreen(
    owner: Member,
    onBack: () -> Unit,
    viewModel: AddAgentViewModel = viewModel(factory = AddAgentViewModel.factory(owner)),
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (viewModel.isAdded) "Agent added" else "Add an agent", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (viewModel.isAdded) {
                SignInDetails(name.trim(), email.trim(), viewModel.password, onDone = onBack)
            } else {
                AgentForm(viewModel, name, { name = it }, email, { email = it })
            }
        }
    }
}

@Composable
private fun AgentForm(
    viewModel: AddAgentViewModel,
    name: String,
    onNameChange: (String) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
) {
    val focus = LocalFocusManager.current
    val add = {
        focus.clearFocus()
        viewModel.add(name, email)
    }
    Text(
        "They sign in on their own phone with the email and password you choose here.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = name,
        onValueChange = {
            onNameChange(it.take(AccountViewModel.MAX_NAME))
            viewModel.action.clearError()
        },
        label = { Text("Agent's name") },
        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = email,
        onValueChange = {
            onEmailChange(it)
            viewModel.action.clearError()
        },
        label = { Text("Email") },
        leadingIcon = { Icon(Icons.Rounded.Mail, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    PasswordField(
        value = viewModel.password,
        onValueChange = {
            viewModel.password = it
            viewModel.action.clearError()
        },
        onDone = add,
        isNew = true,
        startVisible = true,
        supportingText = "At least ${AccountViewModel.MIN_PASSWORD} characters",
    )
    viewModel.action.error?.let { ErrorNote(it) }
    MainButton("Create account", isBusy = viewModel.action.isRunning, onClick = add)
}

/** The only time the password can be seen: it isn't stored anywhere the app can read it back from. */
@Composable
private fun SignInDetails(name: String, email: String, password: String, onDone: () -> Unit) {
    val context = LocalContext.current
    Text("$name can sign in now", style = MaterialTheme.typography.headlineSmall)
    Text(
        "Send them these details, or write them down. The password isn't shown again.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedPanel {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp)) {
                Detail("Email", email)
                Detail("Password", password)
            }
        }
    }
    FilledTonalButton(
        onClick = { context.shareText("Your sign-in for the Field Visits app\n\nEmail: $email\nPassword: $password") },
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("Send to $name", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
    }
    MainButton("Done", isBusy = false, onClick = onDone)
}

@Composable
private fun Detail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
