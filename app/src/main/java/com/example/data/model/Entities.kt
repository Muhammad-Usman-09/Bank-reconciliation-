package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class DocumentSource {
    BANK_BOOK,
    BANK_STATEMENT
}

enum class TransactionType {
    DEBIT,
    CREDIT,
    PAYMENT,
    RECEIPT
}

@Entity(tableName = "transaction_entries")
data class TransactionEntry(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String = "",
    val source: DocumentSource,
    val date: String,
    val referenceCode: String,
    val particulars: String,
    val amount: Double,
    val type: TransactionType = TransactionType.PAYMENT,
    val pageNumber: Int? = null,
    val confidence: Float = 1.0f,
    val isLowConfidence: Boolean = false,
    val isUserModified: Boolean = false,
    val rawLineText: String = ""
)

enum class ReconciliationCategory {
    MATCHED_EXACT,          // Pass 1: Exact reference code + exact amount
    MATCHED_AMOUNT_DATE,    // Pass 3: Unambiguous match by exact amount + exact date
    AMOUNT_MISMATCH,        // Pass 2: Disputed - Same reference code, different amount
    OUTSTANDING_BANK_BOOK,  // Pass 4: In Bank Book only (unpresented cheques/transfers)
    OUTSTANDING_BANK_STATEMENT // Pass 4: In Bank Statement only (direct debits/charges/unrecorded)
}

@Entity(tableName = "reconciliation_results")
data class ReconciliationItem(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val category: ReconciliationCategory,
    val referenceCode: String,
    val date: String,
    val particulars: String,
    val bookAmount: Double?,
    val statementAmount: Double?,
    val difference: Double?, // bookAmount - statementAmount
    val bookEntryId: String? = null,
    val statementEntryId: String? = null,
    val matchMethod: String = "",
    val notes: String = ""
)

@Entity(tableName = "reconciliation_sessions")
data class ReconciliationSession(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val period: String,
    val timestamp: Long = System.currentTimeMillis(),
    val bankBookFileName: String = "",
    val bankStatementFileName: String = "",
    val bankBookRowCount: Int = 0,
    val bankStatementRowCount: Int = 0,
    val matchedCount: Int = 0,
    val matchedTotal: Double = 0.0,
    val amountMismatchCount: Int = 0,
    val amountMismatchTotalDiff: Double = 0.0,
    val outstandingBookCount: Int = 0,
    val outstandingBookTotal: Double = 0.0,
    val outstandingStatementCount: Int = 0,
    val outstandingStatementTotal: Double = 0.0,
    val duplicateWarningsJson: String = "[]"
)
