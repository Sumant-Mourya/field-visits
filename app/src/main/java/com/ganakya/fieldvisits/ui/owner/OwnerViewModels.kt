package com.ganakya.fieldvisits.ui.owner

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ganakya.fieldvisits.account.AccountRepository
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.cloud.UserMessageException
import com.ganakya.fieldvisits.containerViewModel
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.data.todayChanges
import com.ganakya.fieldvisits.team.Company
import com.ganakya.fieldvisits.team.DayRange
import com.ganakya.fieldvisits.team.Report
import com.ganakya.fieldvisits.team.ReportFiles
import com.ganakya.fieldvisits.team.ReportWorkbook
import com.ganakya.fieldvisits.team.Shop
import com.ganakya.fieldvisits.team.TeamRepository
import com.ganakya.fieldvisits.team.TeamVisit
import com.ganakya.fieldvisits.team.VisitFlag
import com.ganakya.fieldvisits.team.flagged
import com.ganakya.fieldvisits.ui.common.UserAction
import com.ganakya.fieldvisits.ui.common.label
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.LocalDate

private fun <T> Flow<T>.stateWhileShown(scope: CoroutineScope, initial: T): StateFlow<T> =
    stateIn(scope, SharingStarted.WhileSubscribed(5_000), initial)

/** One agent's day so far. */
data class AgentDay(val agent: Member, val visits: List<TeamVisit>) {
    val orders: Int get() = visits.count { it.outcome == Outcome.ORDER_PLACED }
}

data class OverviewState(
    val today: LocalDate = LocalDate.now(),
    val loading: Boolean = true,
    val fromPhone: Boolean = false,
    val visits: List<TeamVisit> = emptyList(),
    val flags: Map<String, List<VisitFlag>> = emptyMap(),
    /** Everyone on the team: the busiest first, then those who haven't started. */
    val agents: List<AgentDay> = emptyList(),
) {
    val orders: Int get() = visits.count { it.outcome == Outcome.ORDER_PLACED }
    val agentsOut: Int get() = agents.count { it.visits.isNotEmpty() }
}

/** The team itself, today's overview, and everything the owner can change. */
@OptIn(ExperimentalCoroutinesApi::class)
class OwnerViewModel(
    private val owner: Member,
    private val team: TeamRepository,
    private val accounts: AccountRepository,
) : ViewModel() {

    val action = UserAction(viewModelScope)

    /** On its own, because its dialog shows the error itself. */
    val passwordLink = UserAction(viewModelScope)

    val company: StateFlow<Company?> = team.company(owner.companyId).stateWhileShown(viewModelScope, null)
    val agents: StateFlow<List<Member>?> = team.agents(owner.companyId).stateWhileShown(viewModelScope, null)
    val shops: StateFlow<List<Shop>?> = team.shops(owner.companyId).stateWhileShown(viewModelScope, null)

    val overview: StateFlow<OverviewState> = combine(
        todayChanges().flatMapLatest { today -> team.visits(owner, DayRange.day(today)) },
        team.agents(owner.companyId),
        team.shops(owner.companyId),
    ) { visits, agents, shops ->
        val byAgent = visits.items.groupBy { it.agentId }
        OverviewState(
            today = LocalDate.now(),
            loading = false,
            fromPhone = visits.fromPhone,
            visits = visits.items,
            flags = visits.items.flagged(shops),
            agents = agents.filter { it.active || it.uid in byAgent }
                .map { AgentDay(it, byAgent[it.uid].orEmpty()) }
                .sortedWith(compareByDescending<AgentDay> { it.visits.size }.thenBy { it.agent.name.lowercase() }),
        )
    }.flowOn(Dispatchers.Default).stateWhileShown(viewModelScope, OverviewState())

    /** An email to the agent's address with a link for setting a new password. */
    fun sendPasswordLink(agent: Member, onDone: () -> Unit) = passwordLink.run(onDone) { accounts.sendPasswordReset(agent.email) }

    fun removeAgent(agentId: String) = action.run { team.removeAgent(agentId) }
    fun letBackIn(agentId: String) = action.run { team.letBackIn(agentId) }

    fun addShop(name: String, onDone: () -> Unit) = action.run(onDone) {
        if (name.trim().length < 2) throw UserMessageException("Enter the shop's name")
        team.addShop(owner, name)
    }

    fun deleteShop(shopId: String, onDone: () -> Unit) = action.run(onDone) { team.deleteShop(owner.companyId, shopId) }

    /** Moves the shop to where this visit was logged. */
    fun moveShopTo(visit: TeamVisit) = action.run { team.setShopPlace(owner.companyId, visit.shopId, visit.place) }

    fun deleteVisit(visitId: String, onDone: () -> Unit) = action.run(onDone) { team.deleteVisit(owner.companyId, visitId) }

    /** The list on screen only compares its own days, so this looks through all of them. */
    suspend fun visitWithSamePhoto(visit: TeamVisit): TeamVisit? =
        runCatching { team.visitWithSamePhoto(owner.companyId, visit) }.getOrNull()

    companion object {
        fun factory(owner: Member) = containerViewModel { OwnerViewModel(owner, it.team, it.accounts) }
    }
}

data class FeedFilter(
    val period: Period = Period.Today,
    val agentId: String? = null,
    val outcome: Outcome? = null,
    val flaggedOnly: Boolean = false,
    val shop: String = "",
) {
    /** Whether anything but the period narrows the list. */
    val isNarrowed: Boolean get() = agentId != null || outcome != null || flaggedOnly || shop.isNotBlank()

    fun matches(visit: TeamVisit, flags: Map<String, List<VisitFlag>>): Boolean =
        (agentId == null || visit.agentId == agentId) &&
            (outcome == null || visit.outcome == outcome) &&
            (!flaggedOnly || visit.id in flags) &&
            (shop.isBlank() || visit.shopName.contains(shop.trim(), ignoreCase = true))
}

data class FeedState(
    val loading: Boolean = true,
    val fromPhone: Boolean = false,
    val visits: List<TeamVisit> = emptyList(),
    val flags: Map<String, List<VisitFlag>> = emptyMap(),
    /** Before the filters, to tell "no visits" from "none that match". */
    val totalInPeriod: Int = 0,
)

/** Every visit of a period, narrowed down by agent, outcome, shop and flags. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(owner: Member, team: TeamRepository) : ViewModel() {

    private val filters = MutableStateFlow(FeedFilter())
    val filter: StateFlow<FeedFilter> = filters
    private val period = MutableStateFlow<Period>(Period.Today)

    val state: StateFlow<FeedState> = combine(period, todayChanges(), ::Pair)
        .flatMapLatest { (period, today) ->
            combine(team.visits(owner, period.range(today)), team.shops(owner.companyId), filters) { visits, shops, filter ->
                // The period arrives a moment before its visits do: don't show the old ones under the new name.
                if (filter.period != period) return@combine FeedState()
                val flags = visits.items.flagged(shops)
                FeedState(
                    loading = false,
                    fromPhone = visits.fromPhone,
                    visits = visits.items.filter { filter.matches(it, flags) },
                    flags = flags,
                    totalInPeriod = visits.items.size,
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateWhileShown(viewModelScope, FeedState())

    fun setFilter(filter: FeedFilter) {
        filters.update { filter }
        period.value = filter.period
    }

    companion object {
        fun factory(owner: Member) = containerViewModel { FeedViewModel(owner, it.team) }
    }
}

data class ReportState(val report: Report? = null, val visits: List<TeamVisit> = emptyList(), val fromPhone: Boolean = false)

/** Totals per agent for a period, and the same as an Excel file. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModel(
    private val owner: Member,
    private val team: TeamRepository,
    private val files: ReportFiles,
) : ViewModel() {

    val action = UserAction(viewModelScope)

    private val chosenPeriod = MutableStateFlow<Period>(Period.LastDays(7))
    val period: StateFlow<Period> = chosenPeriod

    val state: StateFlow<ReportState> = combine(chosenPeriod, todayChanges(), ::Pair)
        .flatMapLatest { (period, today) ->
            val range = period.range(today)
            combine(team.visits(owner, range), team.agents(owner.companyId)) { visits, agents ->
                ReportState(Report.of(range, visits.items, agents), visits.items, visits.fromPhone)
            }
        }
        .flowOn(Dispatchers.Default)
        .stateWhileShown(viewModelScope, ReportState())

    private val exportedFiles = Channel<Uri>(Channel.BUFFERED)
    val exported: Flow<Uri> = exportedFiles.receiveAsFlow()

    fun setPeriod(period: Period) {
        chosenPeriod.value = period
    }

    fun export() = action.run {
        val current = state.value
        val report = current.report ?: return@run
        val company = team.company(owner.companyId).first()?.name.orEmpty()
        val workbook = withContext(Dispatchers.Default) {
            ReportWorkbook.of(company, report, current.visits, outcomeLabel = { it.label })
        }
        exportedFiles.send(files.save(ReportWorkbook.fileName(report.range), workbook))
    }

    companion object {
        fun factory(owner: Member) = containerViewModel { ReportViewModel(owner, it.team, it.reportFiles) }
    }
}
