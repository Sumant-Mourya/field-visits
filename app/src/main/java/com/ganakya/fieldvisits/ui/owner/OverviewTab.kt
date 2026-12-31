package com.ganakya.fieldvisits.ui.owner

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ganakya.fieldvisits.team.VisitFlag
import com.ganakya.fieldvisits.ui.common.Initials
import com.ganakya.fieldvisits.ui.common.OutlinedPanel
import com.ganakya.fieldvisits.ui.common.PanelDivider
import com.ganakya.fieldvisits.ui.common.SectionTitle
import com.ganakya.fieldvisits.ui.common.StatTile
import com.ganakya.fieldvisits.ui.common.TeamVisitCard
import com.ganakya.fieldvisits.ui.common.formatDay
import com.ganakya.fieldvisits.ui.common.formatTime
import com.ganakya.fieldvisits.ui.history.SavedCopyNote
import com.ganakya.fieldvisits.ui.theme.LightStatusBarIcons
import com.ganakya.fieldvisits.ui.theme.heroColors

/** Today at a glance: the totals, who is out and who hasn't started, and visits worth a look. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewTab(
    viewModel: OwnerViewModel,
    onOpenSettings: () -> Unit,
    onAddAgent: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenAgent: (String) -> Unit,
) {
    val state by viewModel.overview.collectAsStateWithLifecycle()
    val company by viewModel.company.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val hero = heroColors()
    LightStatusBarIcons()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        company?.name.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatDay(state.today),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            },
            actions = {
                IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = hero.top,
                titleContentColor = Color.White,
                actionIconContentColor = Color.White,
            ),
        )
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "totals") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                        .background(hero.brush)
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 20.dp),
                ) {
                    StatTile("${state.visits.size}", if (state.visits.size == 1) "Visit" else "Visits", Modifier.weight(1f))
                    StatTile("${state.orders}", if (state.orders == 1) "Order" else "Orders", Modifier.weight(1f))
                    StatTile("${state.agentsOut}/${state.agents.size}", "Agents out", Modifier.weight(1f))
                }
            }
            if (state.loading) {
                item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                return@LazyColumn
            }
            if (state.fromPhone) item { SavedCopyNote() }
            if (state.agents.isEmpty()) {
                item(key = "first-agent") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        SectionTitle("Add your first agent")
                        OutlinedPanel {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "Choose an email and password for them. They sign in with those on their own phone, and " +
                                        "their visits show up here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FilledTonalButton(onClick = onAddAgent) { Text("Add agent") }
                            }
                        }
                    }
                }
            }
            if (state.visits.isNotEmpty()) {
                item(key = "map") {
                    OutlinedPanel(Modifier.padding(horizontal = 16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenMap)
                                .padding(16.dp),
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "See today's visits on the map",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 14.dp),
                            )
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }
            if (state.flags.isNotEmpty()) {
                item(key = "flags-title") { SectionTitle("Worth a look", Modifier.padding(horizontal = 16.dp)) }
                items(state.visits.filter { it.id in state.flags }, key = { it.id }) { visit ->
                    TeamVisitCard(visit, state.flags[visit.id].orEmpty(), showAgent = true, onClick = { openId = visit.id })
                }
            }
            if (state.agents.isNotEmpty()) {
                item(key = "agents") {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        SectionTitle("Agents today")
                        OutlinedPanel {
                            state.agents.forEachIndexed { index, day ->
                                if (index > 0) PanelDivider()
                                AgentDayRow(day, onClick = { onOpenAgent(day.agent.uid) })
                            }
                        }
                    }
                }
            }
        }
    }

    state.visits.firstOrNull { it.id == openId }?.let { visit ->
        OwnerVisitSheet(viewModel, visit, state.flags[visit.id].orEmpty<VisitFlag>(), onDismiss = { openId = null })
    }
}

@Composable
private fun AgentDayRow(day: AgentDay, onClick: () -> Unit) {
    val last = day.visits.maxByOrNull { it.loggedAt }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Initials(day.agent.name)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
        ) {
            Text(day.agent.name, style = MaterialTheme.typography.titleSmall)
            Text(
                if (last == null) "Not started yet" else "Last at ${formatTime(last.loggedAt)}, ${last.shopName}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (last != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${day.visits.size} ${if (day.visits.size == 1) "visit" else "visits"}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "${day.orders} ${if (day.orders == 1) "order" else "orders"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp).size(20.dp),
        )
    }
}
