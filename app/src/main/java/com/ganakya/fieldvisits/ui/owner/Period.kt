package com.ganakya.fieldvisits.ui.owner

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ganakya.fieldvisits.team.DayRange
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** The days a list or report covers. */
sealed interface Period {
    fun range(today: LocalDate): DayRange

    data object Today : Period {
        override fun range(today: LocalDate) = DayRange.day(today)
    }

    data object Yesterday : Period {
        override fun range(today: LocalDate) = DayRange.day(today.minusDays(1))
    }

    data class LastDays(val count: Int) : Period {
        override fun range(today: LocalDate) = DayRange.lastDays(count, today)
    }

    data class Picked(val days: DayRange) : Period {
        override fun range(today: LocalDate) = days
    }
}

private val quickPeriods = listOf(Period.Today, Period.Yesterday, Period.LastDays(7), Period.LastDays(30))

private val dayAndMonth = DateTimeFormatter.ofPattern("d MMM")

fun Period.label(): String = when (this) {
    Period.Today -> "Today"
    Period.Yesterday -> "Yesterday"
    is Period.LastDays -> "Last $count days"
    is Period.Picked -> days.label()
}

fun DayRange.label(): String =
    if (first == last) first.format(dayAndMonth) else "${first.format(dayAndMonth)} to ${last.format(dayAndMonth)}"

@Composable
fun PeriodChips(selected: Period, onSelect: (Period) -> Unit, modifier: Modifier = Modifier) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        quickPeriods.forEach { period ->
            FilterChip(selected = selected == period, onClick = { onSelect(period) }, label = { Text(period.label()) })
        }
        FilterChip(
            selected = selected is Period.Picked,
            onClick = { picking = true },
            label = { Text(if (selected is Period.Picked) selected.label() else "Pick dates") },
        )
    }
    if (picking) {
        PickDatesDialog(
            onPick = {
                picking = false
                onSelect(Period.Picked(it))
            },
            onDismiss = { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDatesDialog(onPick: (DayRange) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.toDay().isAfter(LocalDate.now())
        },
    )
    val first = state.selectedStartDateMillis?.toDay()
    val last = state.selectedEndDateMillis?.toDay() ?: first
    val picked = if (first != null && last != null) DayRange(first, last) else null
    val tooLong = picked != null && picked.last.isAfter(picked.first.plusDays(MAX_DAYS - 1L))
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let(onPick) }, enabled = picked != null && !tooLong) { Text("Show") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    if (tooLong) "Pick up to $MAX_DAYS days" else "Pick a day, or the first and last",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (tooLong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            showModeToggle = false,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The date picker works in UTC days. */
private fun Long.toDay(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** Every visit of the period is read from the server, so it can't be endless. */
private const val MAX_DAYS = 92
