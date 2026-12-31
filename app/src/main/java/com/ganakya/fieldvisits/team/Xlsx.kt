package com.ganakya.fieldvisits.team

import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a plain Excel workbook. An .xlsx file is a zip of small XML files, and a title, a table
 * and a total need very little of the format, so this stands in for a library many times the size
 * of the app.
 *
 * Every text is written as text and never as a formula, so a shop called "=1+1" stays just that.
 */
object Xlsx {

    /**
     * Title on row 1, row 2 empty, the table from row 3 with its heading row, then the total.
     * Cells may be text, numbers, dates, times or null for empty.
     */
    data class Sheet(
        val name: String,
        val title: String,
        val headings: List<String>,
        val rows: List<List<Any?>>,
        val total: List<Any?>?,
        val widths: List<Int>,
    )

    private const val PLAIN = 0
    private const val BOLD = 1
    private const val HEADING = 2
    private const val DATE = 3
    private const val TIME = 4

    fun write(sheets: List<Sheet>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun file(name: String, xml: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write((HEADER + xml).toByteArray())
                zip.closeEntry()
            }
            file("[Content_Types].xml", contentTypes(sheets.size))
            file("_rels/.rels", RELS)
            file("xl/workbook.xml", workbook(sheets))
            file("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            file("xl/styles.xml", STYLES)
            sheets.forEachIndexed { index, sheet -> file("xl/worksheets/sheet${index + 1}.xml", worksheet(sheet)) }
        }
        return out.toByteArray()
    }

    private fun worksheet(sheet: Sheet) = buildString {
        append("""<worksheet xmlns="$MAIN">""")
        // The heading row stays in view while the table scrolls.
        append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="3" topLeftCell="A4" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        append("<cols>")
        sheet.widths.forEachIndexed { index, width ->
            append("""<col min="${index + 1}" max="${index + 1}" width="$width" customWidth="1"/>""")
        }
        append("</cols><sheetData>")
        row(1, listOf(sheet.title), BOLD)
        row(3, sheet.headings, HEADING)
        sheet.rows.forEachIndexed { index, cells -> row(index + 4, cells, PLAIN) }
        sheet.total?.let { row(sheet.rows.size + 4, it, BOLD) }
        append("</sheetData>")
        if (sheet.rows.isNotEmpty()) {
            append("""<autoFilter ref="A3:${column(sheet.headings.size - 1)}${sheet.rows.size + 3}"/>""")
        }
        append("</worksheet>")
    }

    private fun StringBuilder.row(number: Int, cells: List<Any?>, style: Int) {
        append("""<row r="$number">""")
        cells.forEachIndexed { index, value -> cell("${column(index)}$number", value, style) }
        append("</row>")
    }

    private fun StringBuilder.cell(ref: String, value: Any?, style: Int) {
        when (value) {
            null -> Unit
            is Number -> append("""<c r="$ref" s="$style"><v>$value</v></c>""")
            is LocalDate -> append("""<c r="$ref" s="$DATE"><v>${ChronoUnit.DAYS.between(DAY_ZERO, value)}</v></c>""")
            is LocalTime -> append("""<c r="$ref" s="$TIME"><v>${value.toSecondOfDay() / 86_400.0}</v></c>""")
            else -> append("""<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${escape("$value")}</t></is></c>""")
        }
    }

    /** 0 is A, 25 is Z, 26 is AA. */
    internal fun column(index: Int): String {
        var left = index
        var name = ""
        while (left >= 0) {
            name = ('A' + left % 26) + name
            left = left / 26 - 1
        }
        return name
    }

    /** XML's own characters are escaped, and control characters, which XML can't hold, are dropped. */
    internal fun escape(text: String): String = buildString {
        text.forEach { char ->
            when {
                char == '&' -> append("&amp;")
                char == '<' -> append("&lt;")
                char == '>' -> append("&gt;")
                char == '"' -> append("&quot;")
                char < ' ' && char != '\n' && char != '\t' -> Unit
                char == '\uFFFE' || char == '\uFFFF' -> Unit
                else -> append(char)
            }
        }
    }

    private fun workbook(sheets: List<Sheet>) = buildString {
        append("""<workbook xmlns="$MAIN" xmlns:r="$REL"><sheets>""")
        sheets.forEachIndexed { index, sheet ->
            append("""<sheet name="${escape(sheet.name)}" sheetId="${index + 1}" r:id="rId${index + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRels(count: Int) = buildString {
        append("""<Relationships xmlns="$PACKAGE_REL">""")
        for (n in 1..count) append("""<Relationship Id="rId$n" Type="$REL/worksheet" Target="worksheets/sheet$n.xml"/>""")
        append("""<Relationship Id="rId${count + 1}" Type="$REL/styles" Target="styles.xml"/></Relationships>""")
    }

    private fun contentTypes(count: Int) = buildString {
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="$SHEET_TYPE.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="$SHEET_TYPE.styles+xml"/>""")
        for (n in 1..count) append("""<Override PartName="/xl/worksheets/sheet$n.xml" ContentType="$SHEET_TYPE.worksheet+xml"/>""")
        append("</Types>")
    }

    /** Excel counts days from here. */
    private val DAY_ZERO = LocalDate.of(1899, 12, 30)

    private const val HEADER = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PACKAGE_REL = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val SHEET_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml"
    private const val RELS =
        """<Relationships xmlns="$PACKAGE_REL"><Relationship Id="rId1" Type="$REL/officeDocument" Target="xl/workbook.xml"/></Relationships>"""

    /** In the order of the constants above: plain, bold, heading, date, time. */
    private const val STYLES = """<styleSheet xmlns="$MAIN">""" +
        """<numFmts count="2"><numFmt numFmtId="164" formatCode="d mmm yyyy"/><numFmt numFmtId="165" formatCode="h:mm AM/PM"/></numFmts>""" +
        """<fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font>""" +
        """<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>""" +
        """<fill><patternFill patternType="solid"><fgColor rgb="FF17614E"/></patternFill></fill></fills>""" +
        """<borders count="1"><border/></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="5">""" +
        """<xf fontId="0" fillId="0" borderId="0"/><xf fontId="1" fillId="0" borderId="0" applyFont="1"/>""" +
        """<xf fontId="2" fillId="2" borderId="0" applyFont="1" applyFill="1"/>""" +
        """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" applyNumberFormat="1"/>""" +
        """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" applyNumberFormat="1"/></cellXfs></styleSheet>"""
}
