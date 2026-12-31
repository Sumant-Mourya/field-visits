package com.ganakya.fieldvisits.ui.owner

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.data.Outcome
import com.ganakya.fieldvisits.team.ReportFiles
import com.ganakya.fieldvisits.team.ReportRow
import com.ganakya.fieldvisits.ui.common.EmptyNote
import com.ganakya.fieldvisits.ui.common.ErrorNote
import com.ganakya.fieldvisits.ui.common.OutlinedPanel
import com.ganakya.fieldvisits.ui.common.PanelDivider
import com.ganakya.fieldvisits.ui.common.SectionTitle
import com.ganakya.fieldvisits.ui.common.colors
import com.ganakya.fieldvisits.ui.common.countLabel
import com.ganakya.fieldvisits.ui.history.SavedCopyNote

/** Totals for a period, per agent, and an Excel file of the same with every visit behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportTab(
    owner: Member,
    onOpenAgent: (agentId: String, period: Period) -> Unit,
    viewModel: ReportViewModel = viewModel(factory = ReportViewModel.factory(owner)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.exported.collect { uri ->
            val send = Intent(Intent.ACTION_SEND)
                .setType(ReportFiles.XLSX)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, "Send the report"))
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Reports", style = MaterialTheme.typography.titleLarge) },
            actions = {
                val canExport = state.visits.isNotEmpty() && !viewModel.action.isRunning
                TextButton(onClick = viewModel::export, enabled = canExport) {
                    Icon(Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Excel", modifier = Modifier.padding(start = 6.dp))
                }
            },
        )
        PeriodChips(period, onSelect = viewModel::setPeriod)
        val report = state.report
        if (report == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            if (state.fromPhone) SavedCopyNote()
            viewModel.action.error?.let { ErrorNote(it, Modifier.padding(vertical = 8.dp)) }
            SectionTitle(report.range.label())
            OutlinedPanel { ReportRowView(report.total, title = "Whole team", onClick = null) }
            SectionTitle("By agent")
            if (report.rows.isEmpty()) {
                EmptyNote(Icons.Rounded.Groups, "No agents yet", "Add them in the Team tab.")
            } else {
                OutlinedPanel {
                    report.rows.forEachIndexed { index, row ->
                        if (index > 0) PanelDivider()
                        ReportRowView(row, title = row.name, onClick = { onOpenAgent(row.agentId!!, period) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportRowView(row: ReportRow, title: String, onClick: (() -> Unit)?) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Show their visits", onClick = onClick) else Modifier)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${row.visits} ${if (row.visits == 1) "visit" else "visits"}", style = MaterialTheme.typography.titleMedium)
        }
        if (row.visits == 0) {
            Text(
                "None in this period",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Text(
            "Orders on ${row.orderRate}% of visits  ·  out on ${row.daysOut} ${if (row.daysOut == 1) "day" else "days"}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Outcome.entries.filter { row[it] > 0 }.forEach { outcome ->
                val colors = outcome.colors()
                Surface(shape = CircleShape, color = colors.container, contentColor = colors.content) {
                    Text(
                        outcome.countLabel(row[outcome]),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}
