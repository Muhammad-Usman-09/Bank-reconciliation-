package com.example.engine

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.ReconciliationCategory
import com.example.data.model.ReconciliationItem
import com.example.data.model.ReconciliationSession
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ExcelExporter {

    fun exportReconciliationToXlsx(
        context: Context,
        session: ReconciliationSession,
        results: List<ReconciliationItem>
    ): File {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()

        val safePeriod = session.period.replace(" ", "_").replace("/", "-")
        val fileName = "PTV_Reconciliation_${safePeriod}_${System.currentTimeMillis()}.xlsx"
        val outFile = File(exportDir, fileName)

        val matchedItems = results.filter { it.category == ReconciliationCategory.MATCHED_EXACT || it.category == ReconciliationCategory.MATCHED_AMOUNT_DATE }
        val disputedItems = results.filter { it.category == ReconciliationCategory.AMOUNT_MISMATCH }
        val outBookItems = results.filter { it.category == ReconciliationCategory.OUTSTANDING_BANK_BOOK }
        val outStmtItems = results.filter { it.category == ReconciliationCategory.OUTSTANDING_BANK_STATEMENT }

        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            // 1. [Content_Types].xml
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(getContentTypesXml().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 2. _rels/.rels
            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(getRootRelsXml().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 3. xl/_rels/workbook.xml.rels
            zip.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zip.write(getWorkbookRelsXml().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 4. xl/styles.xml
            zip.putNextEntry(ZipEntry("xl/styles.xml"))
            zip.write(getStylesXml().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 5. xl/workbook.xml
            zip.putNextEntry(ZipEntry("xl/workbook.xml"))
            zip.write(getWorkbookXml().toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 6. xl/worksheets/sheet1.xml (Summary)
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zip.write(generateSummarySheetXml(session).toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 7. xl/worksheets/sheet2.xml (Amount Mismatches)
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet2.xml"))
            zip.write(generateDisputedSheetXml(disputedItems).toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 8. xl/worksheets/sheet3.xml (Outstanding Bank Book)
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet3.xml"))
            zip.write(generateOutstandingBookSheetXml(outBookItems).toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 9. xl/worksheets/sheet4.xml (Outstanding Bank Statement)
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet4.xml"))
            zip.write(generateOutstandingStmtSheetXml(outStmtItems).toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()

            // 10. xl/worksheets/sheet5.xml (Matched Audit Trail)
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet5.xml"))
            zip.write(generateMatchedSheetXml(matchedItems).toByteArray(StandardCharsets.UTF_8))
            zip.closeEntry()
        }

        return outFile
    }

    fun exportCategoryToCsv(
        context: Context,
        categoryName: String,
        items: List<ReconciliationItem>
    ): File {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()

        val safeName = categoryName.replace(" ", "_")
        val fileName = "PTV_Reconciliation_${safeName}_${System.currentTimeMillis()}.csv"
        val outFile = File(exportDir, fileName)

        outFile.bufferedWriter().use { writer ->
            writer.write("Reference Code,Date,Particulars,Book Amount (PKR),Statement Amount (PKR),Difference (PKR),Match Status,Notes\n")
            for (item in items) {
                val ref = escapeCsv(item.referenceCode)
                val dt = escapeCsv(item.date)
                val part = escapeCsv(item.particulars)
                val bookAmt = item.bookAmount?.let { String.format(Locale.US, "%.2f", it) } ?: ""
                val stmtAmt = item.statementAmount?.let { String.format(Locale.US, "%.2f", it) } ?: ""
                val diff = item.difference?.let { String.format(Locale.US, "%.2f", it) } ?: ""
                val status = escapeCsv(item.matchMethod)
                val notes = escapeCsv(item.notes)
                writer.write("$ref,$dt,$part,$bookAmt,$stmtAmt,$diff,$status,$notes\n")
            }
        }

        return outFile
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = IntentChooser(context, intent, "Share Reconciliation Report")
        context.startActivity(chooser)
    }

    private fun IntentChooser(context: Context, target: Intent, title: String): Intent {
        return Intent.createChooser(target, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // -------------------------------------------------------------
    // OpenXML Template Generators
    // -------------------------------------------------------------

    private fun getContentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet3.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet4.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet5.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private fun getRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun getWorkbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet3.xml"/>
  <Relationship Id="rId4" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet4.xml"/>
  <Relationship Id="rId5" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet5.xml"/>
  <Relationship Id="rId6" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun getWorkbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Summary" sheetId="1" r:id="rId1"/>
    <sheet name="Amount Mismatches (Disputed)" sheetId="2" r:id="rId2"/>
    <sheet name="Outstanding in Bank Book" sheetId="3" r:id="rId3"/>
    <sheet name="Outstanding in Statement" sheetId="4" r:id="rId4"/>
    <sheet name="Matched Audit Trail" sheetId="5" r:id="rId5"/>
  </sheets>
</workbook>"""

    private fun getStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="13"/><color rgb="FF0D254C"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFB71C1C"/><name val="Calibri"/></font>
  </fonts>
  <fills count="5">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0D254C"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFFEBEE"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE8F5E9"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCCCCCC"/></left>
      <right style="thin"><color rgb="FFCCCCCC"/></right>
      <top style="thin"><color rgb="FFCCCCCC"/></top>
      <bottom style="thin"><color rgb="FFCCCCCC"/></bottom>
    </border>
  </borders>
  <cellXfs count="5">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="0" applyFont="1"/>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1"/>
    <xf numFmtId="0" fontId="0" fillId="4" borderId="1" applyFill="1" applyBorder="1"/>
  </cellXfs>
</styleSheet>"""

    private fun generateSummarySheetXml(session: ReconciliationSession): String {
        val sdf = SimpleDateFormat("dd-MMM-yyyy HH:mm", Locale.US)
        val formattedDate = sdf.format(Date(session.timestamp))

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
    <row r="1">
      <c r="A1" s="2" t="inlineStr"><is><t>PTV PENSION FUND - BANK RECONCILIATION REPORT</t></is></c>
    </row>
    <row r="2">
      <c r="A2" t="inlineStr"><is><t>Accounts Department - PTV Headquarters Islamabad</t></is></c>
    </row>
    <row r="3">
      <c r="A3" t="inlineStr"><is><t>Period: ${session.period} | Reconciled On: $formattedDate</t></is></c>
    </row>
    <row r="5">
      <c r="A5" s="1" t="inlineStr"><is><t>Reconciliation Category</t></is></c>
      <c r="B5" s="1" t="inlineStr"><is><t>Count</t></is></c>
      <c r="C5" s="1" t="inlineStr"><is><t>Total Value (PKR)</t></is></c>
      <c r="D5" s="1" t="inlineStr"><is><t>Audit Remarks</t></is></c>
    </row>
    <row r="6">
      <c r="A6" s="4" t="inlineStr"><is><t>Matched Entries (Clean)</t></is></c>
      <c r="B6" s="0"><v>${session.matchedCount}</v></c>
      <c r="C6" s="0"><v>${String.format(Locale.US, "%.2f", session.matchedTotal)}</v></c>
      <c r="D6" s="0" t="inlineStr"><is><t>Fully reconciled against both documents</t></is></c>
    </row>
    <row r="7">
      <c r="A7" s="3" t="inlineStr"><is><t>Amount Mismatches (Disputed)</t></is></c>
      <c r="B7" s="0"><v>${session.amountMismatchCount}</v></c>
      <c r="C7" s="0"><v>${String.format(Locale.US, "%.2f", session.amountMismatchTotalDiff)}</v></c>
      <c r="D7" s="0" t="inlineStr"><is><t>Discrepancies requiring immediate investigation</t></is></c>
    </row>
    <row r="8">
      <c r="A8" s="0" t="inlineStr"><is><t>Outstanding in Bank Book Only</t></is></c>
      <c r="B8" s="0"><v>${session.outstandingBookCount}</v></c>
      <c r="C8" s="0"><v>${String.format(Locale.US, "%.2f", session.outstandingBookTotal)}</v></c>
      <c r="D8" s="0" t="inlineStr"><is><t>Unpresented cheques issued by PTV</t></is></c>
    </row>
    <row r="9">
      <c r="A9" s="0" t="inlineStr"><is><t>Outstanding in Bank Statement Only</t></is></c>
      <c r="B9" s="0"><v>${session.outstandingStatementCount}</v></c>
      <c r="C9" s="0"><v>${String.format(Locale.US, "%.2f", session.outstandingStatementTotal)}</v></c>
      <c r="D9" s="0" t="inlineStr"><is><t>Bank debits/charges not yet booked</t></is></c>
    </row>
  </sheetData>
</worksheet>"""
    }

    private fun generateDisputedSheetXml(items: List<ReconciliationItem>): String {
        val rows = StringBuilder()
        rows.append("""
    <row r="1">
      <c r="A1" s="1" t="inlineStr"><is><t>Ref / Cheque No</t></is></c>
      <c r="B1" s="1" t="inlineStr"><is><t>Date</t></is></c>
      <c r="C1" s="1" t="inlineStr"><is><t>Particulars</t></is></c>
      <c r="D1" s="1" t="inlineStr"><is><t>Book Amount (PKR)</t></is></c>
      <c r="E1" s="1" t="inlineStr"><is><t>Statement Amount (PKR)</t></is></c>
      <c r="F1" s="1" t="inlineStr"><is><t>Difference (PKR)</t></is></c>
      <c r="G1" s="1" t="inlineStr"><is><t>Discrepancy Detail</t></is></c>
    </row>""")

        var rIdx = 2
        for (item in items) {
            val bookAmt = item.bookAmount?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"
            val stmtAmt = item.statementAmount?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"
            val diffAmt = item.difference?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"

            rows.append("""
    <row r="$rIdx">
      <c r="A$rIdx" s="3" t="inlineStr"><is><t>${xmlEscape(item.referenceCode)}</t></is></c>
      <c r="B$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.date)}</t></is></c>
      <c r="C$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.particulars)}</t></is></c>
      <c r="D$rIdx" s="0"><v>$bookAmt</v></c>
      <c r="E$rIdx" s="0"><v>$stmtAmt</v></c>
      <c r="F$rIdx" s="3"><v>$diffAmt</v></c>
      <c r="G$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.notes)}</t></is></c>
    </row>""")
            rIdx++
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$rows
  </sheetData>
</worksheet>"""
    }

    private fun generateOutstandingBookSheetXml(items: List<ReconciliationItem>): String {
        val rows = StringBuilder()
        rows.append("""
    <row r="1">
      <c r="A1" s="1" t="inlineStr"><is><t>Cheque / Ref No</t></is></c>
      <c r="B1" s="1" t="inlineStr"><is><t>Date Issued</t></is></c>
      <c r="C1" s="1" t="inlineStr"><is><t>Name / Particulars</t></is></c>
      <c r="D1" s="1" t="inlineStr"><is><t>Amount (PKR)</t></is></c>
      <c r="E1" s="1" t="inlineStr"><is><t>Audit Status</t></is></c>
    </row>""")

        var rIdx = 2
        for (item in items) {
            val amt = item.bookAmount?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"
            rows.append("""
    <row r="$rIdx">
      <c r="A$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.referenceCode)}</t></is></c>
      <c r="B$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.date)}</t></is></c>
      <c r="C$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.particulars)}</t></is></c>
      <c r="D$rIdx" s="0"><v>$amt</v></c>
      <c r="E$rIdx" s="0" t="inlineStr"><is><t>Unpresented Cheque (In Book Only)</t></is></c>
    </row>""")
            rIdx++
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$rows
  </sheetData>
</worksheet>"""
    }

    private fun generateOutstandingStmtSheetXml(items: List<ReconciliationItem>): String {
        val rows = StringBuilder()
        rows.append("""
    <row r="1">
      <c r="A1" s="1" t="inlineStr"><is><t>Reference / Instrument No</t></is></c>
      <c r="B1" s="1" t="inlineStr"><is><t>Bank Date</t></is></c>
      <c r="C1" s="1" t="inlineStr"><is><t>Bank Particulars</t></is></c>
      <c r="D1" s="1" t="inlineStr"><is><t>Amount (PKR)</t></is></c>
      <c r="E1" s="1" t="inlineStr"><is><t>Audit Status</t></is></c>
    </row>""")

        var rIdx = 2
        for (item in items) {
            val amt = item.statementAmount?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"
            rows.append("""
    <row r="$rIdx">
      <c r="A$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.referenceCode)}</t></is></c>
      <c r="B$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.date)}</t></is></c>
      <c r="C$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.particulars)}</t></is></c>
      <c r="D$rIdx" s="0"><v>$amt</v></c>
      <c r="E$rIdx" s="0" t="inlineStr"><is><t>Unrecorded Bank Item (In Statement Only)</t></is></c>
    </row>""")
            rIdx++
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$rows
  </sheetData>
</worksheet>"""
    }

    private fun generateMatchedSheetXml(items: List<ReconciliationItem>): String {
        val rows = StringBuilder()
        rows.append("""
    <row r="1">
      <c r="A1" s="1" t="inlineStr"><is><t>Reference Code</t></is></c>
      <c r="B1" s="1" t="inlineStr"><is><t>Date</t></is></c>
      <c r="C1" s="1" t="inlineStr"><is><t>Particulars</t></is></c>
      <c r="D1" s="1" t="inlineStr"><is><t>Reconciled Amount (PKR)</t></is></c>
      <c r="E1" s="1" t="inlineStr"><is><t>Match Method</t></is></c>
    </row>""")

        var rIdx = 2
        for (item in items) {
            val amt = item.bookAmount?.let { String.format(Locale.US, "%.2f", it) } ?: "0.00"
            rows.append("""
    <row r="$rIdx">
      <c r="A$rIdx" s="4" t="inlineStr"><is><t>${xmlEscape(item.referenceCode)}</t></is></c>
      <c r="B$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.date)}</t></is></c>
      <c r="C$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.particulars)}</t></is></c>
      <c r="D$rIdx" s="0"><v>$amt</v></c>
      <c r="E$rIdx" s="0" t="inlineStr"><is><t>${xmlEscape(item.matchMethod)}</t></is></c>
    </row>""")
            rIdx++
        }

        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>$rows
  </sheetData>
</worksheet>"""
    }

    private fun xmlEscape(str: String): String {
        return str.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
