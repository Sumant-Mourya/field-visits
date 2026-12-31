package com.ganakya.fieldvisits.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.containerViewModel
import com.ganakya.fieldvisits.team.DayRange
import com.ganakya.fieldvisits.team.Synced
import com.ganakya.fieldvisits.team.TeamRepository
import com.ganakya.fieldvisits.team.TeamVisit
import com.ganakya.fieldvisits.team.day
import com.ganakya.fieldvisits.ui.common.EmptyNote
import com.ganakya.fieldvisits.ui.common.TeamVisitCard
import com.ganakya.fieldvisits.ui.common.TeamVisitSheet
import com.ganakya.fieldvisits.ui.common.formatDay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** What the agent has sent over the last month, from the company's database, whichever phone it was on. */
class HistoryViewModel(member: Member, team: TeamRepository) : ViewModel() {
    val visits: StateFlow<Synced<List<TeamVisit>>?> = team.visits(member, DayRange.lastDays(DAYS))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        const val DAYS = 30
        fun factory(member: Member) = containerViewModel { HistoryViewModel(member, it.team) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    member: Member,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(member)),
) {
    val visits by viewModel.visits.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Sent visits", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val loaded = visits
        if (loaded == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (loaded.fromPhone) item { SavedCopyNote() }
            if (loaded.items.isEmpty()) {
                item {
                    EmptyNote(Icons.Rounded.History, "Nothing here yet", "Visits you've sent in the last ${HistoryViewModel.DAYS} days show up here.")
                }
            }
            loaded.items.groupBy { it.day() }.forEach { (day, ofDay) ->
                item(key = "day-$day") {
                    Text(
                        "${formatDay(day)}  ·  ${ofDay.size}",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(start = 20.dp, top = 8.dp),
                    )
                }
                items(ofDay, key = { it.id }) { visit ->
                    TeamVisitCard(visit, flags = emptyList(), showAgent = false, onClick = { openId = visit.id })
                }
            }
        }
        loaded.items.firstOrNull { it.id == openId }?.let { visit ->
            TeamVisitSheet(visit, flags = emptyList(), showAgent = false, onDismiss = { openId = null })
        }
    }
}

/** Said at the top of a list that couldn't be refreshed. */
@Composable
fun SavedCopyNote(modifier: Modifier = Modifier) {
    Text(
        "No connection. This is what this phone had saved.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}
