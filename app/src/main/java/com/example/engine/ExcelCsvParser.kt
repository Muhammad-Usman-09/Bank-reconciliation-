package com.example.engine

import android.content.Context
import android.net.Uri
import com.example.data.model.DocumentSource
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.math.abs

object ExcelCsvParser {

    data class ParseResult(
        val entries: List<TransactionEntry>,
        val detectedHeaders: Map<String, Int>,
        val headerRowIndex: Int,
        val totalRawRows: Int
    )

    fun parseUri(context: Context, uri: Uri, source: DocumentSource, fileName: String): ParseResult {
        val lowerName = fileName.lowercase()
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            if (lowerName.endsWith(".csv") || lowerName.endsWith(".txt")) {
                parseCsvStream(stream, source)
            } else if (lowerName.endsWith(".xlsx")) {
                parseXlsxStream(stream, source)
            } else {
                // Try CSV first, if fails try XLSX
                try {
                    parseCsvStream(stream, source)
                } catch (e: Exception) {
                    context.contentResolver.openInputStream(uri)?.use { stream2 ->
                        parseXlsxStream(stream2, source)
                    } ?: ParseResult(emptyList(), emptyMap(), -1, 0)
                }
            }
        } ?: ParseResult(emptyList(), emptyMap(), -1, 0)
    }

    fun parseCsvStream(inputStream: InputStream, source: DocumentSource): ParseResult {
        val reader = BufferedReader(InputStreamReader(inputStream))
        val rawGrid = mutableListOf<List<String>>()
        
        var line: String?
        while (reader.readLine().also { line = it } != null) {
            val current = line ?: continue
            if (current.isBlank()) continue
            val tokens = parseCsvLine(current)
            if (tokens.isNotEmpty() && tokens.any { it.isNotBlank() }) {
                rawGrid.add(tokens)
            }
        }

        return processRawGrid(rawGrid, source)
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '\"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '\"') {
                        sb.append('\"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.setLength(0)
                }
                c == '\t' && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.setLength(0)
                }
                else -> {
                    sb.append(c)
                }
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }

    fun parseXlsxStream(inputStream: InputStream, source: DocumentSource): ParseResult {
        val zip = ZipInputStream(inputStream)
        val sharedStrings = mutableListOf<String>()
        val sheetRows = mutableListOf<List<String>>()
        
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = false

        // Cache zip entries in memory for multi-part reading
        val entriesMap = mutableMapOf<String, ByteArray>()
        var zipEntry = zip.nextEntry
        while (zipEntry != null) {
            val name = zipEntry.name
            if (name.contains("sharedStrings.xml") || name.contains("sheet1.xml") || (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))) {
                entriesMap[name] = zip.readBytes()
            }
            zip.closeEntry()
            zipEntry = zip.nextEntry
        }

        // 1. Read sharedStrings
        entriesMap.keys.find { it.contains("sharedStrings.xml") }?.let { ssKey ->
            entriesMap[ssKey]?.inputStream()?.use { ssStream ->
                val parser = factory.newPullParser()
                parser.setInput(ssStream, "UTF-8")
                var eventType = parser.eventType
                var inT = false
                val currentText = StringBuilder()
                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "t") {
                                inT = true
                            }
                        }
                        XmlPullParser.TEXT -> {
                            if (inT) {
                                currentText.append(parser.text)
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "t") {
                                inT = false
                            } else if (parser.name == "si") {
                                sharedStrings.add(currentText.toString())
                                currentText.setLength(0)
                            }
                        }
                    }
                    eventType = parser.next()
                }
            }
        }

        // 2. Read first worksheet
        val sheetKey = entriesMap.keys.find { it.contains("sheet1.xml") } 
            ?: entriesMap.keys.find { it.startsWith("xl/worksheets/") }
        
        sheetKey?.let { sKey ->
            entriesMap[sKey]?.inputStream()?.use { sStream ->
                val parser = factory.newPullParser()
                parser.setInput(sStream, "UTF-8")
                var eventType = parser.eventType
                var currentRow = mutableListOf<String>()
                var cellType = ""
                var currentCellValue = StringBuilder()
                var currentCellColIndex = 0
                var maxCol = 0

                while (eventType != XmlPullParser.END_DOCUMENT) {
                    when (eventType) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "row") {
                                currentRow = mutableListOf()
                                currentCellColIndex = 0
                            } else if (parser.name == "c") {
                                cellType = parser.getAttributeValue(null, "t") ?: ""
                                val cellRef = parser.getAttributeValue(null, "r") ?: ""
                                val colIdx = cellRefToColIndex(cellRef)
                                while (currentRow.size < colIdx) {
                                    currentRow.add("")
                                }
                                currentCellValue.setLength(0)
                            }
                        }
                        XmlPullParser.TEXT -> {
                            currentCellValue.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "v") {
                                val rawVal = currentCellValue.toString().trim()
                                val resolvedVal = if (cellType == "s") {
                                    val idx = rawVal.toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) {
                                        sharedStrings[idx]
                                    } else rawVal
                                } else {
                                    rawVal
                                }
                                currentRow.add(resolvedVal)
                            } else if (parser.name == "is") {
                                currentRow.add(currentCellValue.toString().trim())
                            } else if (parser.name == "row") {
                                if (currentRow.isNotEmpty() && currentRow.any { it.isNotBlank() }) {
                                    sheetRows.add(currentRow)
                                }
                            }
                        }
                    }
                    eventType = parser.next()
                }
            }
        }

        return processRawGrid(sheetRows, source)
    }

    private fun cellRefToColIndex(ref: String): Int {
        var col = 0
        for (c in ref) {
            if (c in 'A'..'Z') {
                col = col * 26 + (c - 'A' + 1)
            } else {
                break
            }
        }
        return if (col > 0) col - 1 else 0
    }

    fun processRawGrid(grid: List<List<String>>, source: DocumentSource): ParseResult {
        if (grid.isEmpty()) return ParseResult(emptyList(), emptyMap(), -1, 0)

        // Find header row by scoring keywords in first 25 rows
        var bestHeaderRowIdx = 0
        var maxScore = -1
        val limit = minOf(grid.size, 25)

        for (i in 0 until limit) {
            val row = grid[i]
            val score = scoreHeaderRow(row, source)
            if (score > maxScore) {
                maxScore = score
                bestHeaderRowIdx = i
            }
        }

        val headerRow = grid[bestHeaderRowIdx]
        val colMap = mapHeaders(headerRow, source)

        val entries = mutableListOf<TransactionEntry>()
        for (i in (bestHeaderRowIdx + 1) until grid.size) {
            val row = grid[i]
            if (row.isEmpty() || row.all { it.isBlank() }) continue

            val entry = extractEntryFromRow(row, colMap, source, i)
            if (entry != null && (entry.amount > 0.0 || entry.referenceCode.isNotBlank())) {
                entries.add(entry)
            }
        }

        return ParseResult(entries, colMap, bestHeaderRowIdx, grid.size)
    }

    private fun scoreHeaderRow(row: List<String>, source: DocumentSource): Int {
        var score = 0
        val text = row.joinToString(" ").lowercase()
        if (text.contains("date") || text.contains("dt")) score += 2
        if (text.contains("cheque") || text.contains("chq") || text.contains("instrument") || text.contains("inst no") || text.contains("voucher")) score += 3
        if (text.contains("particular") || text.contains("description") || text.contains("narrat") || text.contains("name")) score += 2
        if (text.contains("debit") || text.contains("payment") || text.contains("dr") || text.contains("withdrawal")) score += 2
        if (text.contains("credit") || text.contains("receipt") || text.contains("cr") || text.contains("deposit")) score += 2
        if (text.contains("balance") || text.contains("bal")) score += 1
        return score
    }

    private fun mapHeaders(headerRow: List<String>, source: DocumentSource): Map<String, Int> {
        val map = mutableMapOf<String, Int>()

        for (idx in headerRow.indices) {
            val h = headerRow[idx].lowercase().trim()
            if (h.isBlank()) continue

            if (map["date"] == null && (h.contains("date") || h == "dt" || h.contains("val date") || h.contains("trans date"))) {
                map["date"] = idx
            }
            if (map["ref"] == null && (h.contains("cheque") || h.contains("chq") || h.contains("instrument") || h.contains("inst no") || h.contains("voucher") || h.contains("vchr") || h.contains("ref") || h.contains("personnel"))) {
                map["ref"] = idx
            }
            if (map["particulars"] == null && (h.contains("particular") || h.contains("description") || h.contains("narrat") || h.contains("name") || h.contains("detail"))) {
                map["particulars"] = idx
            }
            if (map["payment"] == null && (h.contains("payment") || h.contains("debit") || h == "dr" || h.contains("withdraw"))) {
                map["payment"] = idx
            }
            if (map["receipt"] == null && (h.contains("receipt") || h.contains("credit") || h == "cr" || h.contains("deposit"))) {
                map["receipt"] = idx
            }
            if (map["amount"] == null && (h == "amount" || h == "amt" || h.contains("trans amount"))) {
                map["amount"] = idx
            }
            if (map["balance"] == null && (h.contains("balance") || h == "bal")) {
                map["balance"] = idx
            }
        }

        return map
    }

    private fun extractEntryFromRow(
        row: List<String>,
        colMap: Map<String, Int>,
        source: DocumentSource,
        rowIndex: Int
    ): TransactionEntry? {
        val dateVal = colMap["date"]?.let { if (it in row.indices) row[it] else "" } ?: ""
        var refVal = colMap["ref"]?.let { if (it in row.indices) row[it] else "" } ?: ""
        val partVal = colMap["particulars"]?.let { if (it in row.indices) row[it] else "" } ?: ""

        val paymentVal = colMap["payment"]?.let { if (it in row.indices) row[it] else "" } ?: ""
        val receiptVal = colMap["receipt"]?.let { if (it in row.indices) row[it] else "" } ?: ""
        val genericAmountVal = colMap["amount"]?.let { if (it in row.indices) row[it] else "" } ?: ""

        val payAmt = parseCleanAmount(paymentVal)
        val recAmt = parseCleanAmount(receiptVal)
        val genAmt = parseCleanAmount(genericAmountVal)

        var finalAmount = 0.0
        var txType = TransactionType.PAYMENT

        if (payAmt > 0.0 && recAmt <= 0.0) {
            finalAmount = payAmt
            txType = TransactionType.PAYMENT
        } else if (recAmt > 0.0 && payAmt <= 0.0) {
            finalAmount = recAmt
            txType = TransactionType.RECEIPT
        } else if (payAmt > 0.0 && recAmt > 0.0) {
            // Pick higher non-zero or payment
            finalAmount = payAmt
            txType = TransactionType.PAYMENT
        } else if (genAmt > 0.0) {
            finalAmount = genAmt
            txType = TransactionType.PAYMENT
        }

        // If reference is blank, try extracting reference from particulars
        if (refVal.isBlank() && partVal.isNotBlank()) {
            refVal = extractReferenceCode(partVal)
        } else {
            refVal = cleanReferenceCode(refVal)
        }

        // If date is blank, try finding date pattern in row
        val cleanDate = if (dateVal.isNotBlank()) standardizeDate(dateVal) else extractDateFromRow(row)

        if (finalAmount <= 0.0 && refVal.isBlank()) {
            return null
        }

        return TransactionEntry(
            id = UUID.randomUUID().toString(),
            source = source,
            date = cleanDate,
            referenceCode = refVal,
            particulars = partVal.ifBlank { "Row #$rowIndex" },
            amount = finalAmount,
            type = txType,
            confidence = 1.0f,
            isLowConfidence = false,
            isUserModified = false,
            rawLineText = row.joinToString(" | ")
        )
    }

    fun parseCleanAmount(text: String): Double {
        if (text.isBlank()) return 0.0
        try {
            // Remove Rs, PKR, currency symbols, spaces, commas
            var cleaned = text.replace("Rs.", "", ignoreCase = true)
                .replace("Rs", "", ignoreCase = true)
                .replace("PKR", "", ignoreCase = true)
                .replace(",", "")
                .replace(" ", "")
                .trim()
            
            // Handle (100.00) accounting format
            if (cleaned.startsWith("(") && cleaned.endsWith(")")) {
                cleaned = cleaned.substring(1, cleaned.length - 1)
            }
            
            // Handle trailing CR/DR
            cleaned = cleaned.replace("CR", "", ignoreCase = true).replace("DR", "", ignoreCase = true).trim()

            val d = cleaned.toDoubleOrNull() ?: 0.0
            return abs(d)
        } catch (e: Exception) {
            return 0.0
        }
    }

    fun cleanReferenceCode(raw: String): String {
        val trimmed = raw.trim().replace("'", "").replace("\"", "")
        // Extract 6 to 10 digit number or ddmmyyyy
        val regex = Regex("""\b(\d{6,10})\b""")
        val match = regex.find(trimmed)
        if (match != null) {
            val code = match.value
            // Standardize 8-digit cheque format with leading zeros if 6-7 digits
            return if (code.length in 6..7 && code.all { it.isDigit() }) {
                code.padStart(8, '0')
            } else {
                code
            }
        }
        // Fallback to pure digits
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.length in 6..10) {
            return if (digitsOnly.length in 6..7) digitsOnly.padStart(8, '0') else digitsOnly
        }
        return trimmed
    }

    fun extractReferenceCode(text: String): String {
        // Look for Cheque No, Chq No, Inst No patterns
        val prefixRegex = Regex("""(?:cheque|chq|inst(?:rument)?|no|ref|vchr)[\s.:#-]*(\d{5,10})""", RegexOption.IGNORE_CASE)
        val prefixMatch = prefixRegex.find(text)
        if (prefixMatch != null) {
            val digits = prefixMatch.groupValues[1]
            return if (digits.length in 6..7) digits.padStart(8, '0') else digits
        }

        // Look for 8-digit pattern
        val eightDigitRegex = Regex("""\b(\d{8})\b""")
        val m8 = eightDigitRegex.find(text)
        if (m8 != null) return m8.value

        // Look for 6-7 digit pattern
        val sixDigitRegex = Regex("""\b(\d{6,7})\b""")
        val m6 = sixDigitRegex.find(text)
        if (m6 != null) return m6.value.padStart(8, '0')

        return ""
    }

    fun standardizeDate(raw: String): String {
        val trimmed = raw.trim()
        val datePattern = Regex("""(\d{1,4})[-/.](\d{1,2}|[A-Za-z]{3})[-/.](\d{2,4})""")
        val match = datePattern.find(trimmed)
        return match?.value ?: trimmed
    }

    private fun extractDateFromRow(row: List<String>): String {
        for (cell in row) {
            val d = standardizeDate(cell)
            if (d.length >= 6 && (d.contains("/") || d.contains("-") || d.contains("."))) {
                return d
            }
        }
        return ""
    }
}
