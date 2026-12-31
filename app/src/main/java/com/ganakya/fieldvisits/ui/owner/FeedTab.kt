package com.ganakya.fieldvisits.ui.owner

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.team.day
import com.ganakya.fieldvisits.ui.common.EmptyNote
import com.ganakya.fieldvisits.ui.common.TeamVisitCard
import com.ganakya.fieldvisits.ui.common.formatDay
import com.ganakya.fieldvisits.ui.common.label
import com.ganakya.fieldvisits.ui.history.SavedCopyNote
import java.time.LocalDate

/** All visits of a period, as a list or on the map, with filters that apply to both. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedTab(viewModel: OwnerViewModel, feed: FeedViewModel, showMap: Boolean, onShowMapChange: (Boolean) -> Unit) {
    val state by feed.state.collectAsStateWithLifecycle()
    val filter by feed.filter.collectAsStateWithLifecycle()
    val agents by viewModel.agents.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Visits", style = MaterialTheme.typography.titleLarge)
                    if (!state.loading) {
                        val shown = state.visits.size
                        Text(
                            if (filter.isNarrowed) "$shown of ${state.totalInPeriod}" else "$shown in this period",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            actions = {
                TextButton(onClick = { onShowMapChange(!showMap) }) {
                    Icon(if (showMap) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(if (showMap) "List" else "Map", modifier = Modifier.padding(start = 6.dp))
                }
            },
        )
        PeriodChips(filter.period, onSelect = { feed.setFilter(filter.copy(period = it)) })
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            ChoiceChip(
                all = "All agents",
                chosen = filter.agentId?.let { id -> agents?.firstOrNull { it.uid == id }?.name ?: "One agent" },
                options = agents.orEmpty().map { it.uid to it.name },
                onChoose = { feed.setFilter(filter.copy(agentId = it)) },
            )
            ChoiceChip(
                all = "All outcomes",
                chosen = filter.outcome?.label,
                options = Outcome.entries.map { it to it.label },
                onChoose = { feed.setFilter(filter.copy(outcome = it)) },
            )
            FilterChip(
                selected = filter.flaggedOnly,
                onClick = { feed.setFilter(filter.copy(flaggedOnly = !filter.flaggedOnly)) },
                label = { Text("Worth a look") },
                leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp)) },
            )
        }
        ShopSearch(filter.shop, onChange = { feed.setFilter(filter.copy(shop = it)) })

        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            showMap -> {
                val range = remember(filter.period) { filter.period.range(LocalDate.now()) }
                VisitMap(
                    visits = state.visits,
                    oneDay = range.first == range.last,
                    fitKey = filter,
                    onOpen = { openId = it.id },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (state.fromPhone) item { SavedCopyNote() }
                if (state.visits.isEmpty()) {
                    item {
                        if (state.totalInPeriod == 0) {
                            EmptyNote(Icons.Rounded.Storefront, "No visits in this period", "Visits show up here as soon as an agent's phone sends them.")
                        } else {
                            EmptyNote(Icons.Rounded.Search, "Nothing matches", "Try fewer filters, or a longer period.")
                        }
                    }
                }
                state.visits.groupBy { it.day() }.forEach { (day, ofDay) ->
                    item(key = "day-$day") {
                        Text(
                            "${formatDay(day)}  ·  ${ofDay.size}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                        )
                    }
                    items(ofDay, key = { it.id }) { visit ->
                        TeamVisitCard(visit, state.flags[visit.id].orEmpty(), showAgent = true, onClick = { openId = visit.id })
                    }
                }
            }
        }
    }

    state.visits.firstOrNull { it.id == openId }?.let { visit ->
        OwnerVisitSheet(viewModel, visit, state.flags[visit.id].orEmpty(), onDismiss = { openId = null })
    }
}

@Composable
private fun ShopSearch(value: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text("Search by shop") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (value.isEmpty()) {
            null
        } else {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") } }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** A filter chip that opens a menu: everything, or one of [options]. */
@Composable
private fun <T> ChoiceChip(all: String, chosen: String?, options: List<Pair<T, String>>, onChoose: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = chosen != null,
            onClick = { open = true },
            label = { Text(chosen ?: all) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(all) }, onClick = {
                open = false
                onChoose(null)
            })
            options.forEach { (value, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    open = false
                    onChoose(value)
                })
            }
        }
    }
}
