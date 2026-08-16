package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DocumentSource
import com.example.data.model.ReconciliationCategory
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import com.example.engine.ReconciliationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PTV Reconcile", appName)
    }

    @Test
    fun `test exact match reconciliation`() {
        val bookEntries = listOf(
            TransactionEntry(
                id = "1",
                source = DocumentSource.BANK_BOOK,
                date = "01/11/2025",
                referenceCode = "CHQ-882101",
                particulars = "Pension Nov 2025",
                amount = 45000.0,
                type = TransactionType.PAYMENT
            )
        )
        val statementEntries = listOf(
            TransactionEntry(
                id = "2",
                source = DocumentSource.BANK_STATEMENT,
                date = "04/11/2025",
                referenceCode = "882101",
                particulars = "Clrg CHQ-882101",
                amount = 45000.0,
                type = TransactionType.DEBIT
            )
        )

        val result = ReconciliationEngine.reconcile(bookEntries, statementEntries)
        assertEquals(1, result.items.size)
        assertEquals(ReconciliationCategory.MATCHED_EXACT, result.items[0].category)
        assertEquals(45000.0, result.items[0].bookAmount)
        assertEquals(45000.0, result.items[0].statementAmount)
    }

    @Test
    fun `test amount mismatch reconciliation`() {
        val bookEntries = listOf(
            TransactionEntry(
                id = "1",
                source = DocumentSource.BANK_BOOK,
                date = "01/11/2025",
                referenceCode = "CHQ-882102",
                particulars = "Pension Nov 2025",
                amount = 95000.0,
                type = TransactionType.PAYMENT
            )
        )
        val statementEntries = listOf(
            TransactionEntry(
                id = "2",
                source = DocumentSource.BANK_STATEMENT,
                date = "05/11/2025",
                referenceCode = "882102",
                particulars = "Clrg CHQ-882102",
                amount = 90000.0,
                type = TransactionType.DEBIT
            )
        )

        val result = ReconciliationEngine.reconcile(bookEntries, statementEntries)
        assertEquals(1, result.items.size)
        assertEquals(ReconciliationCategory.AMOUNT_MISMATCH, result.items[0].category)
        assertEquals(5000.0, result.items[0].difference ?: 0.0, 0.01)
    }
}
