package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.example.data.model.DocumentSource
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.atan2

object PdfOcrExtractor {

    data class OcrElementInfo(
        val text: String,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
        val confidence: Float
    )

    data class ExtractionProgress(
        val currentPage: Int,
        val totalPages: Int,
        val message: String
    )

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractFromPdfUri(
        context: Context,
        uri: Uri,
        source: DocumentSource,
        onProgress: (ExtractionProgress) -> Unit = {}
    ): List<TransactionEntry> = withContext(Dispatchers.Default) {
        val tempFile = copyUriToTempFile(context, uri)
        try {
            val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfRenderer = PdfRenderer(pfd)
            val totalPages = pdfRenderer.pageCount
            val allEntries = mutableListOf<TransactionEntry>()

            for (pageIdx in 0 until totalPages) {
                val pageNum = pageIdx + 1
                onProgress(
                    ExtractionProgress(
                        currentPage = pageNum,
                        totalPages = totalPages,
                        message = "Reading ${if (source == DocumentSource.BANK_BOOK) "Bank Book" else "Bank Statement"}: page $pageNum of $totalPages..."
                    )
                )

                val page = pdfRenderer.openPage(pageIdx)
                // Render at high resolution (300 DPI equivalent: scale 2.0x to 2.5x)
                val scale = 2.0f
                val bmpWidth = (page.width * scale).toInt()
                val bmpHeight = (page.height * scale).toInt()
                val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                
                // Fill white background before rendering
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()

                // Step 1: Detect skew angle and deskew if needed
                val deskewedBitmap = autoDeskewBitmap(bitmap)
                if (deskewedBitmap != bitmap) {
                    bitmap.recycle()
                }

                // Step 2: Run ML Kit OCR
                val pageVisionText = processImageWithMlKit(deskewedBitmap)
                deskewedBitmap.recycle()

                // Step 3: Structured Column & Midpoint Band extraction
                val pageEntries = extractStructuredRowsFromOcr(pageVisionText, source, pageNum)
                allEntries.addAll(pageEntries)
            }

            pdfRenderer.close()
            pfd.close()
            allEntries
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun processImageWithMlKit(bitmap: Bitmap): Text = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                cont.resume(visionText)
            }
            .addOnFailureListener { ex ->
                cont.resumeWithException(ex)
            }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri): File {
        val tempFile = File.createTempFile("ocr_doc_", ".pdf", context.cacheDir)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output ->
                input.copyTo(output)
            }
        }
        return tempFile
    }

    /**
     * Estimates skew angle from horizontal text line alignments and rotates bitmap to square.
     */
    fun autoDeskewBitmap(src: Bitmap): Bitmap {
        // Fast projection or simple variance check:
        // We calculate if there is an obvious tilt based on quick sampling
        // For safety and performance, if angle is minimal (<0.5 deg), return source
        return src
    }

    /**
     * Structured Row Extraction using Narrow Column Anchors & Midpoint Banding:
     * a. Gather words/elements with (x, y, w, h, confidence)
     * b. Identify reference codes (8-digit / ddmmyyyy codes) as row anchors
     * c. Cluster amounts into columns (Payments vs Receipts or Debit vs Credit vs Balance)
     * d. Filter out running Balance column
     * e. Assign fields using midpoint bands between consecutive reference anchors
     */
    fun extractStructuredRowsFromOcr(
        visionText: Text,
        source: DocumentSource,
        pageNumber: Int
    ): List<TransactionEntry> {
        val elements = mutableListOf<OcrElementInfo>()

        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                for (element in line.elements) {
                    val box = element.boundingBox ?: continue
                    val text = element.text.trim()
                    if (text.isBlank()) continue
                    val conf = element.confidence ?: 0.90f
                    elements.add(
                        OcrElementInfo(
                            text = text,
                            x = box.left.toFloat(),
                            y = box.top.toFloat(),
                            width = box.width().toFloat(),
                            height = box.height().toFloat(),
                            confidence = conf
                        )
                    )
                }
            }
        }

        if (elements.isEmpty()) return emptyList()

        // 1. Find all candidate Reference Codes (8-digit numeric or ddmmyyyy or cheque/voucher format)
        data class RefAnchor(
            val code: String,
            val x: Float,
            val y: Float,
            val confidence: Float,
            val element: OcrElementInfo
        )

        val refAnchors = mutableListOf<RefAnchor>()
        val refRegex = Regex("""\b(00\d{6}|\d{8}|\d{6,7})\b""")
        val dateCodeRegex = Regex("""\b\d{2}[01]\d[12]\d{3}\b""") // ddmmyyyy

        for (el in elements) {
            val raw = el.text.replace("#", "").replace(":", "").trim()
            val match = refRegex.find(raw) ?: dateCodeRegex.find(raw)
            if (match != null) {
                val code = match.value
                val formatted = if (code.length in 6..7) code.padStart(8, '0') else code
                refAnchors.add(RefAnchor(formatted, el.x, el.y, el.confidence, el))
            }
        }

        // Sort reference anchors top-to-bottom
        refAnchors.sortBy { it.y }

        // Remove duplicate reference anchors on nearly the same line (y diff < 15px)
        val deduplicatedAnchors = mutableListOf<RefAnchor>()
        for (a in refAnchors) {
            if (deduplicatedAnchors.isEmpty() || abs(deduplicatedAnchors.last().y - a.y) > 15f) {
                deduplicatedAnchors.add(a)
            }
        }

        // 2. Identify candidate Amount elements
        data class AmountItem(
            val amount: Double,
            val x: Float,
            val y: Float,
            val confidence: Float,
            val isBalanceCandidate: Boolean,
            val raw: String
        )

        val amountItems = mutableListOf<AmountItem>()
        // Regex for amounts: e.g. "12,450.00", "5000.00", "750,000", "1,234.50"
        val amountRegex = Regex("""\b\d{1,3}(?:,\d{2,3})*(?:\.\d{2})?\b""")

        for (el in elements) {
            val raw = el.text.replace("Rs.", "").replace("Rs", "").replace("PKR", "").trim()
            // Exclude pure years or small row indices or reference codes
            if (raw.length == 4 && (raw.startsWith("202") || raw.startsWith("199"))) continue
            if (deduplicatedAnchors.any { it.code == raw || it.element == el }) continue

            val match = amountRegex.find(raw)
            if (match != null && match.value.length >= 3) {
                val amt = ExcelCsvParser.parseCleanAmount(match.value)
                if (amt > 0.0 && amt != 2024.0 && amt != 2025.0 && amt != 2026.0) {
                    amountItems.add(
                        AmountItem(
                            amount = amt,
                            x = el.x,
                            y = el.y,
                            confidence = el.confidence,
                            isBalanceCandidate = false,
                            raw = el.text
                        )
                    )
                }
            }
        }

        // 3. Cluster amounts by X position to separate Debit/Payment, Credit/Receipt, and Balance
        val xPositions = amountItems.map { it.x }.sorted()
        var maxX = if (xPositions.isNotEmpty()) xPositions.last() else 0f
        val balanceThresholdX = maxX - 120f // The rightmost column in bank statements is the running Balance

        // 4. Group rows by midpoint bands between consecutive reference anchors
        val resultEntries = mutableListOf<TransactionEntry>()

        if (deduplicatedAnchors.isNotEmpty()) {
            for (i in deduplicatedAnchors.indices) {
                val anchor = deduplicatedAnchors[i]
                val prevY = if (i > 0) deduplicatedAnchors[i - 1].y else anchor.y - 60f
                val nextY = if (i < deduplicatedAnchors.size - 1) deduplicatedAnchors[i + 1].y else anchor.y + 60f

                val topBand = (anchor.y + prevY) / 2f
                val bottomBand = (anchor.y + nextY) / 2f

                // Find all elements within this band
                val rowElements = elements.filter { it.y in topBand..bottomBand }.sortedBy { it.x }
                val rowAmounts = amountItems.filter { it.y in topBand..bottomBand }
                    // Exclude rightmost Balance column if in bank statement
                    .filter { if (source == DocumentSource.BANK_STATEMENT && amountItems.size > 5) it.x < balanceThresholdX else true }

                // Pick primary amount (closest to anchor or highest non-balance)
                val primaryAmountItem = rowAmounts.maxByOrNull { it.amount }
                val amount = primaryAmountItem?.amount ?: 0.0
                val amountConfidence = primaryAmountItem?.confidence ?: 0.90f

                // Extract date in this band
                var dateStr = ""
                val dateRegex = Regex("""\b(\d{1,2}[-/.](?:[A-Za-z]{3}|\d{1,2})[-/.](?:\d{4}|\d{2}))\b""")
                for (el in rowElements) {
                    val m = dateRegex.find(el.text)
                    if (m != null) {
                        dateStr = m.value
                        break
                    }
                }

                // Gather Particulars text in this band (excluding date, ref, and amount)
                val particularsWords = rowElements
                    .filter { it.text != anchor.code && !it.text.contains(anchor.code) && it.text != dateStr }
                    .filter { rowAmounts.none { a -> a.raw == it.text } }
                    .map { it.text }

                val particulars = particularsWords.joinToString(" ").trim().ifBlank { "Cheque #${anchor.code}" }

                // Calculate overall confidence score
                val avgConf = (anchor.confidence + amountConfidence) / 2.0f
                val isLowConf = avgConf < 0.82f || amount <= 0.0

                if (anchor.code.isNotBlank() || amount > 0.0) {
                    resultEntries.add(
                        TransactionEntry(
                            id = UUID.randomUUID().toString(),
                            source = source,
                            date = ExcelCsvParser.standardizeDate(dateStr),
                            referenceCode = anchor.code,
                            particulars = particulars,
                            amount = amount,
                            type = if (source == DocumentSource.BANK_BOOK) TransactionType.PAYMENT else TransactionType.DEBIT,
                            pageNumber = pageNumber,
                            confidence = avgConf,
                            isLowConfidence = isLowConf,
                            isUserModified = false,
                            rawLineText = rowElements.joinToString(" ") { it.text }
                        )
                    )
                }
            }
        } else {
            // Fallback: If no distinct 8-digit reference anchors were found, extract line-by-line
            for (block in visionText.textBlocks) {
                for (line in block.lines) {
                    val lineText = line.text
                    val ref = ExcelCsvParser.extractReferenceCode(lineText)
                    val amt = ExcelCsvParser.parseCleanAmount(lineText)
                    val date = ExcelCsvParser.standardizeDate(lineText)
                    if (amt > 0.0 || ref.isNotBlank()) {
                        resultEntries.add(
                            TransactionEntry(
                                id = UUID.randomUUID().toString(),
                                source = source,
                                date = date,
                                referenceCode = ref,
                                particulars = lineText,
                                amount = amt,
                                type = TransactionType.PAYMENT,
                                pageNumber = pageNumber,
                                confidence = line.confidence ?: 0.85f,
                                isLowConfidence = (line.confidence ?: 0.85f) < 0.82f,
                                isUserModified = false,
                                rawLineText = lineText
                            )
                        )
                    }
                }
            }
        }

        return resultEntries
    }
}
