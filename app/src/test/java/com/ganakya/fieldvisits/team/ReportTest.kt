package com.ganakya.fieldvisits.team

import com.ganakya.fieldvisits.account.Member
import com.ganakya.fieldvisits.account.Role
import com.ganakya.fieldvisits.data.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ReportTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val range = DayRange(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27))
    private val home = Place(28.6, 77.2)
    private val shop = Shop(Shop.idFor("Verma Stores"), "Verma Stores", home)

    private fun agent(id: String, name: String, active: Boolean = true) =
        Member(id, name, "$id@example.com", Role.AGENT, "acme", active)

    private fun visit(id: String, agentId: String, name: String, outcome: Outcome, at: String, note: String = "") =
        LocalDateTime.parse(at).atZone(zone).toInstant().toEpochMilli().let { millis ->
            TeamVisit(id, agentId, name, shop.id, shop.name, outcome, note, millis, millis + 1_000, home, 5f, "hash-$id")
        }

    private val visits = listOf(
        visit("1", "asha", "Asha", Outcome.ORDER_PLACED, "2026-12-21T10:00"),
        visit("2", "asha", "Asha", Outcome.NO_ORDER, "2026-12-21T12:00"),
        visit("3", "asha", "Asha", Outcome.ORDER_PLACED, "2026-12-22T00:30"),
        visit("4", "gone", "Gita", Outcome.SHOP_CLOSED, "2026-12-22T11:00"),
    )

    @Test
    fun `totals are per agent, with those who logged nothing`() {
        val agents = listOf(agent("asha", "Asha"), agent("ben", "Ben"), agent("gone", "Gita", active = false), agent("ex", "Ex", active = false))
        val report = Report.of(range, visits, agents, zone)

        assertEquals(listOf("Asha", "Gita", "Ben"), report.rows.map { it.name })
        val asha = report.rows.first()
        assertEquals(3, asha.visits)
        assertEquals(2, asha.orders)
        assertEquals(67, asha.orderRate)
        assertEquals("half past midnight is the next day", 2, asha.daysOut)
        assertNull("nothing to divide by", report.rows.last().orderRate)
        assertEquals(4, report.total.visits)
        assertEquals(2, report.total.daysOut)
    }

    @Test
    fun `suspicious visits are flagged, ordinary ones are not`() {
        val far = visits[0].copy(place = Place(28.7, 77.2))
        val clock = visits[1].copy(receivedAt = visits[1].loggedAt - 60 * 60_000)
        val same = visits[2].copy(photoHash = visits[3].photoHash)
        val flags = listOf(far, clock, same, visits[3]).flagged(listOf(shop))

        assertTrue(flags.getValue("1").single() is VisitFlag.FarFromShop)
        assertEquals(listOf(VisitFlag.ClockAhead), flags["2"])
        assertEquals(listOf(VisitFlag.SamePhoto("Verma Stores")), flags["3"])
        assertEquals(emptyMap<String, List<VisitFlag>>(), visits.flagged(listOf(shop)))
    }

    @Test
    fun `the workbook is valid XML with the title, table and total in place`() {
        val report = Report.of(range, visits, listOf(agent("asha", "Asha")), zone)
        val tricky = visits + visit("5", "asha", "Asha", Outcome.FOLLOW_UP, "2026-12-23T09:05", note = "=1+1 <b> & \"q\" \u0001")
        val files = unzip(ReportWorkbook.of("Acme & Sons", report, tricky, { it.name }, zone))

        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        files.values.forEach { parser.parse(it.inputStream()) } // throws if any part isn't well formed

        val summary = String(files.getValue("xl/worksheets/sheet1.xml"))
        assertTrue(summary.contains("Acme &amp; Sons: visits, 21 Dec 2026 to 27 Dec 2026"))
        assertTrue("headings on row 3", summary.contains("""<c r="A3" s="2" t="inlineStr"><is><t xml:space="preserve">Agent"""))
        assertTrue("no row 2", !summary.contains("""<row r="2">"""))
        assertTrue("total after two agents", summary.contains("""<c r="A6" s="1" t="inlineStr"><is><t xml:space="preserve">Total"""))
        val list = String(files.getValue("xl/worksheets/sheet2.xml"))
        assertTrue("a note is text, never a formula", list.contains("""t="inlineStr"><is><t xml:space="preserve">=1+1 &lt;b&gt; &amp; &quot;q&quot; </t>"""))
        assertTrue("dates are real dates: 21 Dec 2026 is day 46377", list.contains("""<c r="A4" s="3"><v>46377</v></c>"""))
        assertEquals("field-visits-2026-12-21-to-2026-12-27.xlsx", ReportWorkbook.fileName(range))
    }

    @Test
    fun `columns are named like Excel's`() {
        assertEquals(listOf("A", "Z", "AA", "AZ", "BA"), listOf(0, 25, 26, 51, 52).map(Xlsx::column))
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> = buildMap {
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                put(entry.name, zip.readBytes())
            }
        }
    }
}
