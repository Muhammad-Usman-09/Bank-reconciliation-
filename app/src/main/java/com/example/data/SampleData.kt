package com.example.data

import com.example.data.model.DocumentSource
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import java.util.UUID

object SampleData {

    fun getSampleBankBook(): List<TransactionEntry> {
        return listOf(
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "01/11/2025",
                referenceCode = "00008541",
                particulars = "Muhammad Aslam - Pension Gratuity Nov 2025",
                amount = 145800.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "02/11/2025",
                referenceCode = "00008542",
                particulars = "Syed Tariq Mahmood - Commutation Settlement",
                amount = 285450.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "03/11/2025",
                referenceCode = "03112025",
                particulars = "NBP Main Branch - Lump Sum HQ Pension Fund Transfer",
                amount = 12500000.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "04/11/2025",
                referenceCode = "00008543",
                particulars = "Rashida Begum (Widow Pension) - Monthly Allowance",
                amount = 54200.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            // Disputed entry: Book has 95,000, Bank has 90,000 (diff = 5,000)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "05/11/2025",
                referenceCode = "00008544",
                particulars = "Abdul Qayyum - Medical Reimbursement Claim",
                amount = 95000.00,
                type = TransactionType.PAYMENT,
                confidence = 0.78f, // Low confidence OCR simulation
                isLowConfidence = true
            ),
            // Disputed entry: Book has 312,500.00, Bank has 312,050.00 (diff = 450.00)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "07/11/2025",
                referenceCode = "00008545",
                particulars = "Farooq Ahmed Khan - Final Settlement Dues",
                amount = 312500.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "08/11/2025",
                referenceCode = "00008546",
                particulars = "Ghulam Mustafa - Monthly Pension",
                amount = 68400.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            // Outstanding in Bank Book (Unpresented cheque)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "10/11/2025",
                referenceCode = "00008547",
                particulars = "Nasreen Akhtar - Arrears Payment Cheque",
                amount = 184250.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            // Outstanding in Bank Book (Unpresented cheque)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "12/11/2025",
                referenceCode = "00008548",
                particulars = "Zahid Hussain - Group Insurance Benefit",
                amount = 500000.00,
                type = TransactionType.PAYMENT,
                confidence = 1.0f
            ),
            // Match by Amount + Date (No standard ref code)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_BOOK,
                date = "15/11/2025",
                referenceCode = "",
                particulars = "Direct Investment Dividend Return",
                amount = 750000.00,
                type = TransactionType.RECEIPT,
                confidence = 1.0f
            )
        )
    }

    fun getSampleBankStatement(): List<TransactionEntry> {
        return listOf(
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "01/11/2025",
                referenceCode = "00008541",
                particulars = "CHQ PAID / 00008541 / M ASLAM",
                amount = 145800.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "02/11/2025",
                referenceCode = "00008542",
                particulars = "CLEARING CHQ 00008542 TARIQ MAHMOOD",
                amount = 285450.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "03/11/2025",
                referenceCode = "03112025",
                particulars = "INTER-BRANCH TRF NBP MAIN 03112025",
                amount = 12500000.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "04/11/2025",
                referenceCode = "00008543",
                particulars = "CHQ NO 00008543 RASHIDA BEGUM",
                amount = 54200.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            // Disputed entry: Bank cleared 90,000 (diff = 5,000)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "05/11/2025",
                referenceCode = "00008544",
                particulars = "CLEARING / 00008544 / ABDUL QAYYUM",
                amount = 90000.00,
                type = TransactionType.DEBIT,
                confidence = 0.81f,
                isLowConfidence = true
            ),
            // Disputed entry: Bank cleared 312,050.00 (bank commission deducted / mismatch)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "07/11/2025",
                referenceCode = "00008545",
                particulars = "CHQ 00008545 FAROOQ AHMED",
                amount = 312050.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "08/11/2025",
                referenceCode = "00008546",
                particulars = "CHQ 00008546 GHULAM MUSTAFA",
                amount = 68400.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            // Match by Amount + Date
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "15/11/2025",
                referenceCode = "",
                particulars = "DIVIDEND CREDIT WHT EXEMPT",
                amount = 750000.00,
                type = TransactionType.CREDIT,
                confidence = 1.0f
            ),
            // Outstanding in Bank Statement (Bank service charge not recorded in book)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "28/11/2025",
                referenceCode = "00099812",
                particulars = "FED & ONLINE BANKING CHARGES NOV 2025",
                amount = 3450.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            ),
            // Outstanding in Bank Statement (Withholding tax deduction)
            TransactionEntry(
                id = UUID.randomUUID().toString(),
                source = DocumentSource.BANK_STATEMENT,
                date = "30/11/2025",
                referenceCode = "00099813",
                particulars = "WITHHOLDING TAX U/S 231A DEDUCTION",
                amount = 12600.00,
                type = TransactionType.DEBIT,
                confidence = 1.0f
            )
        )
    }
}
