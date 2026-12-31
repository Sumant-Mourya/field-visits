package com.ganakya.fieldvisits.ui.owner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.team.Shop
import com.ganakya.fieldvisits.ui.common.EmptyNote
import com.ganakya.fieldvisits.ui.common.Initials
import com.ganakya.fieldvisits.ui.common.OutlinedPanel
import com.ganakya.fieldvisits.ui.common.PanelDivider
import com.ganakya.fieldvisits.ui.common.SectionTitle
import com.ganakya.fieldvisits.ui.common.openMap
import com.ganakya.fieldvisits.ui.log.VisitFormValidator

/** Who is on the team, and which shops it visits. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamTab(viewModel: OwnerViewModel, onAddAgent: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    val shops by viewModel.shops.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Team", style = MaterialTheme.typography.titleLarge) })
        PrimaryTabRow(selectedTabIndex = page) {
            Tab(selected = page == 0, onClick = { page = 0 }, text = { Text("Agents") })
            Tab(selected = page == 1, onClick = { page = 1 }, text = { Text("Shops") })
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            val list = if (page == 0) agents else shops
            when {
                list == null -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                page == 0 -> AgentsPage(viewModel, agents.orEmpty(), onAddAgent)
                else -> ShopsPage(viewModel, shops.orEmpty())
            }
        }
    }
}

@Composable
private fun AgentsPage(viewModel: OwnerViewModel, agents: List<Member>, onAddAgent: () -> Unit) {
    var removing by remember { mutableStateOf<Member?>(null) }
    var newPasswordFor by remember { mutableStateOf<Member?>(null) }
    val (active, removed) = agents.partition { it.active }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Text(
            "Agents sign in with the email and password you give them.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onAddAgent) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Add agent", modifier = Modifier.padding(start = 4.dp))
        }
    }
    if (active.isEmpty()) {
        EmptyNote(Icons.Rounded.Groups, "No agents yet", "Add each one with an email and a password.")
    } else {
        OutlinedPanel(Modifier.padding(top = 8.dp)) {
            active.forEachIndexed { index, agent ->
                if (index > 0) PanelDivider()
                AgentRow(agent, listOf("New password" to { newPasswordFor = agent }, "Remove from team" to { removing = agent }))
            }
        }
    }
    if (removed.isNotEmpty()) {
        SectionTitle("Removed")
        OutlinedPanel {
            removed.forEachIndexed { index, agent ->
                if (index > 0) PanelDivider()
                AgentRow(agent, listOf("Let back in" to { viewModel.letBackIn(agent.uid) }))
            }
        }
    }

    newPasswordFor?.let { agent -> PasswordLinkDialog(viewModel, agent, onDismiss = { newPasswordFor = null }) }
    removing?.let { agent ->
        ConfirmDialog(
            title = "Remove ${agent.name}?",
            text = "They can no longer send visits or see anything of the company. The visits they've already sent stay.",
            confirm = "Remove",
            onConfirm = { viewModel.removeAgent(agent.uid) },
            onDismiss = { removing = null },
        )
    }
}

@Composable
private fun AgentRow(agent: Member, menu: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)) {
        Initials(agent.name)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
        ) {
            Text(agent.name, style = MaterialTheme.typography.titleSmall)
            Text(agent.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More for ${agent.name}") }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                menu.forEach { (label, onClick) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        open = false
                        onClick()
                    })
                }
            }
        }
    }
}

@Composable
private fun ShopsPage(viewModel: OwnerViewModel, shops: List<Shop>) {
    var adding by rememberSaveable { mutableStateOf(false) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Text(
            "A shop is added by itself with its first visit. Its place is where that visit was logged.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { adding = true }) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Add shop", modifier = Modifier.padding(start = 4.dp))
        }
    }
    if (shops.isEmpty()) {
        EmptyNote(Icons.Rounded.Storefront, "No shops yet", "Add the ones your agents should visit, or let their first visits add them.")
    } else {
        OutlinedPanel(Modifier.padding(top = 8.dp)) {
            shops.forEachIndexed { index, shop ->
                if (index > 0) PanelDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openId = shop.id }
                        .padding(16.dp),
                ) {
                    Icon(Icons.Rounded.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(shop.name, style = MaterialTheme.typography.titleSmall)
                        if (shop.place == null) {
                            Text(
                                "No place yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (adding) AddShopDialog(viewModel, onDismiss = { adding = false })
    shops.firstOrNull { it.id == openId }?.let { shop -> ShopDialog(viewModel, shop, onDismiss = { openId = null }) }
}

@Composable
private fun AddShopDialog(viewModel: OwnerViewModel, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a shop") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Agents can pick it from the list. Its place is saved with the first visit.")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(VisitFormValidator.MAX_SHOP_NAME) },
                    label = { Text("Shop name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { viewModel.addShop(name, onDone = onDismiss) }, enabled = name.trim().length >= 2 && !viewModel.action.isRunning) {
                Text("Add")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ShopDialog(viewModel: OwnerViewModel, shop: Shop, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(shop.name) },
        text = {
            Text(
                if (shop.place == null) {
                    "This shop has no place yet. It is saved with the first visit."
                } else {
                    "Visits logged far from this shop's place are marked \"Worth a look\". To correct the place, open a " +
                        "visit that was logged at the right spot."
                },
            )
        },
        confirmButton = {
            if (shop.place != null) {
                TextButton(onClick = { context.openMap(shop.place.latitude, shop.place.longitude, shop.name) }) { Text("Open map") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.deleteShop(shop.id, onDone = onDismiss) }, enabled = !viewModel.action.isRunning) {
                Text("Remove from list", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
