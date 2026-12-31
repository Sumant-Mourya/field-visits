package com.ganakya.fieldvisits.team

import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.data.Outcome
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** One line of the report: an agent, or everyone together. */
data class ReportRow(val agentId: String?, val name: String, val counts: Map<Outcome, Int>, val daysOut: Int) {
    val visits: Int get() = counts.values.sum()
    val orders: Int get() = this[Outcome.ORDER_PLACED]

    /** Orders per hundred visits, or null when there were none to divide by. */
    val orderRate: Int? get() = if (visits == 0) null else (orders * 100.0 / visits).roundToInt()

    operator fun get(outcome: Outcome): Int = counts[outcome] ?: 0
}

data class Report(val range: DayRange, val rows: List<ReportRow>, val total: ReportRow) {

    companion object {
        /**
         * Adds up [visits] per agent, most visits first. Agents who logged nothing are listed too:
         * that is often the line the owner is looking for. Removed agents appear only if they have
         * visits in the period.
         */
        fun of(
            range: DayRange,
            visits: List<TeamVisit>,
            agents: List<Member>,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Report {
            val byAgent = visits.groupBy { it.agentId }
            val names = visits.associate { it.agentId to it.agentName } + agents.associate { it.uid to it.name }
            val ids = byAgent.keys + agents.filter { it.active }.map { it.uid }
            val rows = ids.map { id ->
                val own = byAgent[id].orEmpty()
                ReportRow(id, names[id].orEmpty(), own.countOutcomes(), own.map { it.day(zone) }.distinct().size)
            }.sortedWith(compareByDescending<ReportRow> { it.visits }.thenBy { it.name.lowercase() })
            val total = ReportRow(null, "Total", visits.countOutcomes(), visits.map { it.day(zone) }.distinct().size)
            return Report(range, rows, total)
        }

        private fun List<TeamVisit>.countOutcomes() = groupingBy { it.outcome }.eachCount()
    }
}

fun TeamVisit.day(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(loggedAt).atZone(zone).toLocalDate()

/** The report as an Excel workbook: a sheet with the totals, and one with every visit behind them. */
object ReportWorkbook {
    private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

    fun of(
        company: String,
        report: Report,
        visits: List<TeamVisit>,
        outcomeLabel: (Outcome) -> String,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ByteArray {
        val period = if (report.range.first == report.range.last) {
            report.range.first.format(dayFormat)
        } else {
            "${report.range.first.format(dayFormat)} to ${report.range.last.format(dayFormat)}"
        }
        val summary = Xlsx.Sheet(
            name = "Summary",
            title = "$company: visits, $period",
            headings = listOf("Agent", "Visits") + Outcome.entries.map(outcomeLabel) + listOf("Order rate %", "Days out"),
            rows = report.rows.map { it.cells() },
            total = report.total.cells(),
            widths = listOf(26, 10) + Outcome.entries.map { 14 } + listOf(14, 10),
        )
        val list = Xlsx.Sheet(
            name = "Visits",
            title = "$company: every visit, $period",
            headings = listOf("Date", "Time", "Agent", "Shop", "Outcome", "Note", "Latitude", "Longitude", "Accuracy (m)"),
            rows = visits.sortedBy { it.loggedAt }.map { visit ->
                val at = Instant.ofEpochMilli(visit.loggedAt).atZone(zone)
                listOf(
                    at.toLocalDate(),
                    at.toLocalTime().withSecond(0).withNano(0),
                    visit.agentName,
                    visit.shopName,
                    outcomeLabel(visit.outcome),
                    visit.note,
                    visit.place.latitude,
                    visit.place.longitude,
                    visit.accuracyMeters.roundToInt(),
                )
            },
            total = null,
            widths = listOf(13, 9, 22, 28, 14, 48, 12, 12, 13),
        )
        return Xlsx.write(listOf(summary, list))
    }

    private fun ReportRow.cells(): List<Any?> =
        listOf(name, visits) + Outcome.entries.map { this[it] } + listOf(orderRate, daysOut)

    fun fileName(range: DayRange): String =
        if (range.first == range.last) "field-visits-${range.first}.xlsx" else "field-visits-${range.first}-to-${range.last}.xlsx"
}
