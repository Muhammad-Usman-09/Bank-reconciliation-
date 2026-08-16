package com.example.engine

import com.example.data.model.DocumentSource
import com.example.data.model.ReconciliationCategory
import com.example.data.model.ReconciliationItem
import com.example.data.model.ReconciliationSession
import com.example.data.model.TransactionEntry
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

object ReconciliationEngine {

    data class ReconciliationOutput(
        val session: ReconciliationSession,
        val results: List<ReconciliationItem>,
        val duplicateWarnings: List<String>
    )

    /**
     * Converts a double amount to exact paisas (integer cents) to avoid floating-point inaccuracies.
     */
    fun toPaisa(amount: Double): Long {
        return (amount * 100.0).roundToLong()
    }

    fun normalizeRef(ref: String): String {
        return ref.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
    }

    fun isRefMatch(ref1: String, ref2: String): Boolean {
        val r1 = ref1.trim()
        val r2 = ref2.trim()
        if (r1.isBlank() || r2.isBlank()) return false
        if (r1.equals(r2, ignoreCase = true)) return true
        val norm1 = normalizeRef(r1)
        val norm2 = normalizeRef(r2)
        if (norm1.isNotEmpty() && norm1 == norm2) return true
        val digits1 = r1.filter { it.isDigit() }
        val digits2 = r2.filter { it.isDigit() }
        if (digits1.length >= 4 && digits1 == digits2) return true
        return false
    }

    fun reconcile(
        sessionId: String,
        period: String,
        bankBookFileName: String,
        bankStatementFileName: String,
        bankBookEntries: List<TransactionEntry>,
        bankStatementEntries: List<TransactionEntry>
    ): ReconciliationOutput {
        val results = mutableListOf<ReconciliationItem>()
        val duplicateWarnings = mutableListOf<String>()

        // 0. Check for duplicate reference codes on the same side
        val bookRefCounts = bankBookEntries.filter { it.referenceCode.isNotBlank() }
            .groupingBy { it.referenceCode }.eachCount()
        for ((ref, count) in bookRefCounts) {
            if (count > 1) {
                duplicateWarnings.add("Bank Book contains $count entries with duplicate Reference Code: $ref")
            }
        }

        val stmtRefCounts = bankStatementEntries.filter { it.referenceCode.isNotBlank() }
            .groupingBy { it.referenceCode }.eachCount()
        for ((ref, count) in stmtRefCounts) {
            if (count > 1) {
                duplicateWarnings.add("Bank Statement contains $count entries with duplicate Reference Code: $ref")
            }
        }

        val remainingBook = bankBookEntries.toMutableList()
        val remainingStatement = bankStatementEntries.toMutableList()

        // -----------------------------------------------------------------
        // PASS 1: Exact Reference Code + Exact Amount
        // -----------------------------------------------------------------
        val pass1MatchedBookIndices = mutableSetOf<Int>()
        val pass1MatchedStmtIndices = mutableSetOf<Int>()

        for (bIdx in remainingBook.indices) {
            val b = remainingBook[bIdx]
            if (b.referenceCode.isBlank()) continue

            // Find matching candidate on statement side
            for (sIdx in remainingStatement.indices) {
                if (sIdx in pass1MatchedStmtIndices) continue
                val s = remainingStatement[sIdx]
                if (s.referenceCode.isBlank()) continue

                if (isRefMatch(b.referenceCode, s.referenceCode) && toPaisa(b.amount) == toPaisa(s.amount)) {
                    pass1MatchedBookIndices.add(bIdx)
                    pass1MatchedStmtIndices.add(sIdx)

                    results.add(
                        ReconciliationItem(
                            id = UUID.randomUUID().toString(),
                            sessionId = sessionId,
                            category = ReconciliationCategory.MATCHED_EXACT,
                            referenceCode = b.referenceCode,
                            date = if (b.date.isNotBlank()) b.date else s.date,
                            particulars = "${b.particulars} | ${s.particulars}",
                            bookAmount = b.amount,
                            statementAmount = s.amount,
                            difference = 0.0,
                            bookEntryId = b.id,
                            statementEntryId = s.id,
                            matchMethod = "Pass 1: Exact Ref & Amount",
                            notes = "Clean match verified against both records"
                        )
                    )
                    break
                }
            }
        }

        // Remove Pass 1 matched items from remaining lists
        val afterPass1Book = remainingBook.filterIndexed { idx, _ -> idx !in pass1MatchedBookIndices }.toMutableList()
        val afterPass1Stmt = remainingStatement.filterIndexed { idx, _ -> idx !in pass1MatchedStmtIndices }.toMutableList()

        // -----------------------------------------------------------------
        // PASS 2: Same Reference Code, DIFFERENT Amount (DISPUTED)
        // -----------------------------------------------------------------
        val pass2MatchedBookIndices = mutableSetOf<Int>()
        val pass2MatchedStmtIndices = mutableSetOf<Int>()

        for (bIdx in afterPass1Book.indices) {
            val b = afterPass1Book[bIdx]
            if (b.referenceCode.isBlank()) continue

            for (sIdx in afterPass1Stmt.indices) {
                if (sIdx in pass2MatchedStmtIndices) continue
                val s = afterPass1Stmt[sIdx]
                if (s.referenceCode.isBlank()) continue

                if (isRefMatch(b.referenceCode, s.referenceCode)) {
                    pass2MatchedBookIndices.add(bIdx)
                    pass2MatchedStmtIndices.add(sIdx)

                    val exactDiff = b.amount - s.amount

                    results.add(
                        ReconciliationItem(
                            id = UUID.randomUUID().toString(),
                            sessionId = sessionId,
                            category = ReconciliationCategory.AMOUNT_MISMATCH,
                            referenceCode = b.referenceCode,
                            date = if (b.date.isNotBlank()) b.date else s.date,
                            particulars = "Book: ${b.particulars} vs Stmt: ${s.particulars}",
                            bookAmount = b.amount,
                            statementAmount = s.amount,
                            difference = exactDiff,
                            bookEntryId = b.id,
                            statementEntryId = s.id,
                            matchMethod = "Pass 2: Disputed Amount",
                            notes = if (exactDiff > 0) "Book exceeds Statement by Rs. ${String.format("%.2f", exactDiff)}" else "Statement exceeds Book by Rs. ${String.format("%.2f", abs(exactDiff))}"
                        )
                    )
                    break
                }
            }
        }

        val afterPass2Book = afterPass1Book.filterIndexed { idx, _ -> idx !in pass2MatchedBookIndices }.toMutableList()
        val afterPass2Stmt = afterPass1Stmt.filterIndexed { idx, _ -> idx !in pass2MatchedStmtIndices }.toMutableList()

        // -----------------------------------------------------------------
        // PASS 3: Exact Amount + Exact Date (ONLY IF 1-to-1 Unambiguous)
        // -----------------------------------------------------------------
        val pass3MatchedBookIndices = mutableSetOf<Int>()
        val pass3MatchedStmtIndices = mutableSetOf<Int>()

        for (bIdx in afterPass2Book.indices) {
            if (bIdx in pass3MatchedBookIndices) continue
            val b = afterPass2Book[bIdx]
            if (b.amount <= 0.0 || b.date.isBlank()) continue

            // Find all candidates on statement side with exact amount and exact date
            val stmtCandidates = afterPass2Stmt.indices.filter { sIdx ->
                sIdx !in pass3MatchedStmtIndices &&
                toPaisa(afterPass2Stmt[sIdx].amount) == toPaisa(b.amount) &&
                afterPass2Stmt[sIdx].date == b.date
            }

            // Find all candidates on book side with exact amount and exact date
            val bookCandidates = afterPass2Book.indices.filter { idx ->
                idx !in pass3MatchedBookIndices &&
                toPaisa(afterPass2Book[idx].amount) == toPaisa(b.amount) &&
                afterPass2Book[idx].date == b.date
            }

            // ONLY accept if unambiguous 1-to-1 match
            if (stmtCandidates.size == 1 && bookCandidates.size == 1) {
                val sIdx = stmtCandidates[0]
                val s = afterPass2Stmt[sIdx]

                pass3MatchedBookIndices.add(bIdx)
                pass3MatchedStmtIndices.add(sIdx)

                results.add(
                    ReconciliationItem(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        category = ReconciliationCategory.MATCHED_AMOUNT_DATE,
                        referenceCode = if (b.referenceCode.isNotBlank()) b.referenceCode else s.referenceCode.ifBlank { "NO-REF" },
                        date = b.date,
                        particulars = "${b.particulars} | ${s.particulars}",
                        bookAmount = b.amount,
                        statementAmount = s.amount,
                        difference = 0.0,
                        bookEntryId = b.id,
                        statementEntryId = s.id,
                        matchMethod = "Pass 3: Unambiguous Amount & Date Match",
                        notes = "Matched by exact amount (Rs. ${String.format("%.2f", b.amount)}) and date (${b.date})"
                    )
                )
            }
        }

        val remainingUnmatchedBook = afterPass2Book.filterIndexed { idx, _ -> idx !in pass3MatchedBookIndices }
        val remainingUnmatchedStmt = afterPass2Stmt.filterIndexed { idx, _ -> idx !in pass3MatchedStmtIndices }

        // -----------------------------------------------------------------
        // PASS 4: Outstanding Entries
        // -----------------------------------------------------------------
        for (b in remainingUnmatchedBook) {
            results.add(
                ReconciliationItem(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    category = ReconciliationCategory.OUTSTANDING_BANK_BOOK,
                    referenceCode = b.referenceCode.ifBlank { "N/A" },
                    date = b.date,
                    particulars = b.particulars,
                    bookAmount = b.amount,
                    statementAmount = null,
                    difference = null,
                    bookEntryId = b.id,
                    statementEntryId = null,
                    matchMethod = "Pass 4: Outstanding in Bank Book",
                    notes = "Issued in Bank Book but not yet cleared/presented at Bank"
                )
            )
        }

        for (s in remainingUnmatchedStmt) {
            results.add(
                ReconciliationItem(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    category = ReconciliationCategory.OUTSTANDING_BANK_STATEMENT,
                    referenceCode = s.referenceCode.ifBlank { "N/A" },
                    date = s.date,
                    particulars = s.particulars,
                    bookAmount = null,
                    statementAmount = s.amount,
                    difference = null,
                    bookEntryId = null,
                    statementEntryId = s.id,
                    matchMethod = "Pass 4: Outstanding in Bank Statement",
                    notes = "Debited/Credited in Bank Statement but not yet recorded in Bank Book"
                )
            )
        }

        // Calculate Totals and Summary
        val matchedItems = results.filter { it.category == ReconciliationCategory.MATCHED_EXACT || it.category == ReconciliationCategory.MATCHED_AMOUNT_DATE }
        val disputedItems = results.filter { it.category == ReconciliationCategory.AMOUNT_MISMATCH }
        val outBookItems = results.filter { it.category == ReconciliationCategory.OUTSTANDING_BANK_BOOK }
        val outStmtItems = results.filter { it.category == ReconciliationCategory.OUTSTANDING_BANK_STATEMENT }

        val matchedTotal = matchedItems.sumOf { it.bookAmount ?: 0.0 }
        val disputedTotalDiff = disputedItems.sumOf { abs(it.difference ?: 0.0) }
        val outBookTotal = outBookItems.sumOf { it.bookAmount ?: 0.0 }
        val outStmtTotal = outStmtItems.sumOf { it.statementAmount ?: 0.0 }

        val session = ReconciliationSession(
            id = sessionId,
            title = "PTV Pension Fund Reconciliation - $period",
            period = period,
            timestamp = System.currentTimeMillis(),
            bankBookFileName = bankBookFileName,
            bankStatementFileName = bankStatementFileName,
            bankBookRowCount = bankBookEntries.size,
            bankStatementRowCount = bankStatementEntries.size,
            matchedCount = matchedItems.size,
            matchedTotal = matchedTotal,
            amountMismatchCount = disputedItems.size,
            amountMismatchTotalDiff = disputedTotalDiff,
            outstandingBookCount = outBookItems.size,
            outstandingBookTotal = outBookTotal,
            outstandingStatementCount = outStmtItems.size,
            outstandingStatementTotal = outStmtTotal,
            duplicateWarningsJson = duplicateWarnings.joinToString(";;")
        )

        return ReconciliationOutput(session, results, duplicateWarnings)
    }
}
