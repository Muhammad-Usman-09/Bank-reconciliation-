package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SampleData
import com.example.data.db.AppDatabase
import com.example.data.model.DocumentSource
import com.example.data.model.ReconciliationCategory
import com.example.data.model.ReconciliationItem
import com.example.data.model.ReconciliationSession
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import com.example.engine.ExcelCsvParser
import com.example.engine.ExcelExporter
import com.example.engine.PdfOcrExtractor
import com.example.engine.ReconciliationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class AppScreen {
    UPLOAD,
    REVIEW,
    RESULTS,
    HISTORY,
    HELP
}

data class SelectedFile(
    val uri: Uri,
    val name: String,
    val size: Long = 0,
    val isPdf: Boolean = false
)

data class UiState(
    val currentScreen: AppScreen = AppScreen.UPLOAD,
    val period: String = "November 2025",
    
    // File inputs
    val bankBookFile: SelectedFile? = null,
    val bankStatementFile: SelectedFile? = null,
    
    // Ingestion state
    val isExtracting: Boolean = false,
    val extractionStatus: String = "",
    val extractionProgress: Float = 0f,
    val errorMessage: String? = null,
    
    // Extracted entries for Review
    val reviewBankBookEntries: List<TransactionEntry> = emptyList(),
    val reviewBankStatementEntries: List<TransactionEntry> = emptyList(),
    val reviewTab: DocumentSource = DocumentSource.BANK_BOOK,
    val reviewFilterLowConfidenceOnly: Boolean = false,
    
    // Active Reconciliation Result
    val activeSession: ReconciliationSession? = null,
    val reconciliationResults: List<ReconciliationItem> = emptyList(),
    val duplicateWarnings: List<String> = emptyList(),
    val selectedResultCategory: ReconciliationCategory? = null,
    val searchQuery: String = "",
    
    // Export state
    val isExporting: Boolean = false,
    val lastExportedFile: File? = null,
    val toastMessage: String? = null
)

class ReconciliationViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val dao = db.reconciliationDao()

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    val savedSessions = dao.getAllSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun navigateTo(screen: AppScreen) {
        _uiState.value = _uiState.value.copy(currentScreen = screen, errorMessage = null)
    }

    fun setPeriod(period: String) {
        _uiState.value = _uiState.value.copy(period = period)
    }

    fun selectBankBookFile(uri: Uri) {
        val name = getFileName(uri)
        val isPdf = name.lowercase().endsWith(".pdf")
        _uiState.value = _uiState.value.copy(
            bankBookFile = SelectedFile(uri, name, isPdf = isPdf),
            errorMessage = null
        )
    }

    fun selectBankStatementFile(uri: Uri) {
        val name = getFileName(uri)
        val isPdf = name.lowercase().endsWith(".pdf")
        _uiState.value = _uiState.value.copy(
            bankStatementFile = SelectedFile(uri, name, isPdf = isPdf),
            errorMessage = null
        )
    }

    fun clearBankBookFile() {
        _uiState.value = _uiState.value.copy(bankBookFile = null)
    }

    fun clearBankStatementFile() {
        _uiState.value = _uiState.value.copy(bankStatementFile = null)
    }

    fun clearToastMessage() {
        _uiState.value = _uiState.value.copy(toastMessage = null)
    }

    fun loadSampleData() {
        val bookEntries = SampleData.getSampleBankBook()
        val stmtEntries = SampleData.getSampleBankStatement()
        _uiState.value = _uiState.value.copy(
            bankBookFile = SelectedFile(Uri.EMPTY, "PTV_HQ_Bank_Book_Nov2025.xlsx", isPdf = false),
            bankStatementFile = SelectedFile(Uri.EMPTY, "NBP_Statement_Nov2025.pdf", isPdf = true),
            reviewBankBookEntries = bookEntries,
            reviewBankStatementEntries = stmtEntries,
            currentScreen = AppScreen.REVIEW,
            toastMessage = "Sample PTV dataset loaded. Review rows before reconciling."
        )
    }

    fun startExtraction() {
        val book = _uiState.value.bankBookFile
        val stmt = _uiState.value.bankStatementFile

        if (book == null || stmt == null) {
            _uiState.value = _uiState.value.copy(errorMessage = "Please upload both the Bank Book and the Bank Statement before continuing.")
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isExtracting = true,
                extractionStatus = "Preparing document parser...",
                extractionProgress = 0.05f,
                errorMessage = null
            )

            try {
                // 1. Extract Bank Book
                val bookEntries = extractEntries(book, DocumentSource.BANK_BOOK) { progress ->
                    _uiState.value = _uiState.value.copy(
                        extractionStatus = progress.message,
                        extractionProgress = 0.1f + (progress.currentPage.toFloat() / maxOf(1, progress.totalPages)) * 0.4f
                    )
                }

                // 2. Extract Bank Statement
                val stmtEntries = extractEntries(stmt, DocumentSource.BANK_STATEMENT) { progress ->
                    _uiState.value = _uiState.value.copy(
                        extractionStatus = progress.message,
                        extractionProgress = 0.5f + (progress.currentPage.toFloat() / maxOf(1, progress.totalPages)) * 0.45f
                    )
                }

                if (bookEntries.isEmpty() && stmtEntries.isEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        isExtracting = false,
                        errorMessage = "Could not extract transactions from the provided files. Please ensure the files contain tabular data."
                    )
                    return@launch
                }

                _uiState.value = _uiState.value.copy(
                    isExtracting = false,
                    extractionProgress = 1.0f,
                    reviewBankBookEntries = bookEntries,
                    reviewBankStatementEntries = stmtEntries,
                    currentScreen = AppScreen.REVIEW,
                    toastMessage = "Extracted ${bookEntries.size} book rows and ${stmtEntries.size} statement rows. Please review."
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isExtracting = false,
                    errorMessage = "Extraction failed: ${e.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    private suspend fun extractEntries(
        file: SelectedFile,
        source: DocumentSource,
        onProgress: (PdfOcrExtractor.ExtractionProgress) -> Unit
    ): List<TransactionEntry> = withContext(Dispatchers.IO) {
        if (file.isPdf) {
            PdfOcrExtractor.extractFromPdfUri(
                context = getApplication(),
                uri = file.uri,
                source = source,
                onProgress = onProgress
            )
        } else {
            val result = ExcelCsvParser.parseUri(
                context = getApplication(),
                uri = file.uri,
                source = source,
                fileName = file.name
            )
            result.entries
        }
    }

    // -------------------------------------------------------------
    // Review Screen Actions
    // -------------------------------------------------------------
    fun setReviewTab(tab: DocumentSource) {
        _uiState.value = _uiState.value.copy(reviewTab = tab)
    }

    fun toggleFilterLowConfidence() {
        _uiState.value = _uiState.value.copy(
            reviewFilterLowConfidenceOnly = !_uiState.value.reviewFilterLowConfidenceOnly
        )
    }

    fun updateEntry(updated: TransactionEntry) {
        val isBook = updated.source == DocumentSource.BANK_BOOK
        if (isBook) {
            val list = _uiState.value.reviewBankBookEntries.map { if (it.id == updated.id) updated.copy(isUserModified = true, isLowConfidence = false) else it }
            _uiState.value = _uiState.value.copy(reviewBankBookEntries = list)
        } else {
            val list = _uiState.value.reviewBankStatementEntries.map { if (it.id == updated.id) updated.copy(isUserModified = true, isLowConfidence = false) else it }
            _uiState.value = _uiState.value.copy(reviewBankStatementEntries = list)
        }
    }

    fun deleteEntry(entryId: String, source: DocumentSource) {
        if (source == DocumentSource.BANK_BOOK) {
            val list = _uiState.value.reviewBankBookEntries.filter { it.id != entryId }
            _uiState.value = _uiState.value.copy(reviewBankBookEntries = list)
        } else {
            val list = _uiState.value.reviewBankStatementEntries.filter { it.id != entryId }
            _uiState.value = _uiState.value.copy(reviewBankStatementEntries = list)
        }
    }

    fun addManualEntry(source: DocumentSource, date: String, refCode: String, particulars: String, amount: Double) {
        val entry = TransactionEntry(
            id = UUID.randomUUID().toString(),
            source = source,
            date = date,
            referenceCode = refCode,
            particulars = particulars,
            amount = amount,
            type = if (source == DocumentSource.BANK_BOOK) TransactionType.PAYMENT else TransactionType.DEBIT,
            confidence = 1.0f,
            isLowConfidence = false,
            isUserModified = true
        )
        if (source == DocumentSource.BANK_BOOK) {
            _uiState.value = _uiState.value.copy(reviewBankBookEntries = _uiState.value.reviewBankBookEntries + entry)
        } else {
            _uiState.value = _uiState.value.copy(reviewBankStatementEntries = _uiState.value.reviewBankStatementEntries + entry)
        }
    }

    // -------------------------------------------------------------
    // Run Reconciliation Matching
    // -------------------------------------------------------------
    fun runReconciliation() {
        val sessionId = UUID.randomUUID().toString()
        val period = _uiState.value.period
        val bookName = _uiState.value.bankBookFile?.name ?: "Bank_Book"
        val stmtName = _uiState.value.bankStatementFile?.name ?: "Bank_Statement"

        val output = ReconciliationEngine.reconcile(
            sessionId = sessionId,
            period = period,
            bankBookFileName = bookName,
            bankStatementFileName = stmtName,
            bankBookEntries = _uiState.value.reviewBankBookEntries,
            bankStatementEntries = _uiState.value.reviewBankStatementEntries
        )

        _uiState.value = _uiState.value.copy(
            activeSession = output.session,
            reconciliationResults = output.results,
            duplicateWarnings = output.duplicateWarnings,
            selectedResultCategory = null,
            searchQuery = "",
            currentScreen = AppScreen.RESULTS,
            toastMessage = "Reconciliation complete: ${output.session.matchedCount} matched, ${output.session.amountMismatchCount} disputed."
        )

        // Save session to local Room Database
        viewModelScope.launch(Dispatchers.IO) {
            dao.insertSession(output.session)
            dao.insertEntries(_uiState.value.reviewBankBookEntries + _uiState.value.reviewBankStatementEntries)
            dao.insertResults(output.results)
        }
    }

    // -------------------------------------------------------------
    // Results Filters & Search
    // -------------------------------------------------------------
    fun setSelectedCategoryFilter(category: ReconciliationCategory?) {
        _uiState.value = _uiState.value.copy(selectedResultCategory = category)
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    // -------------------------------------------------------------
    // Export Functions
    // -------------------------------------------------------------
    fun exportFullExcel() {
        val session = _uiState.value.activeSession ?: return
        val results = _uiState.value.reconciliationResults

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isExporting = true)
            try {
                val file = ExcelExporter.exportReconciliationToXlsx(getApplication(), session, results)
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    lastExportedFile = file,
                    toastMessage = "Excel report created successfully."
                )
                withContext(Dispatchers.Main) {
                    ExcelExporter.shareFile(
                        getApplication(),
                        file,
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "PTV Bank Reconciliation - ${session.period}"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    toastMessage = "Export error: ${e.localizedMessage}"
                )
            }
        }
    }

    fun exportCategoryCsv(category: ReconciliationCategory) {
        val results = _uiState.value.reconciliationResults.filter { it.category == category }
        if (results.isEmpty()) {
            _uiState.value = _uiState.value.copy(toastMessage = "No items in this category to export.")
            return
        }

        val categoryName = when (category) {
            ReconciliationCategory.AMOUNT_MISMATCH -> "Disputed_Mismatches"
            ReconciliationCategory.OUTSTANDING_BANK_BOOK -> "Outstanding_Bank_Book"
            ReconciliationCategory.OUTSTANDING_BANK_STATEMENT -> "Outstanding_Statement"
            ReconciliationCategory.MATCHED_EXACT, ReconciliationCategory.MATCHED_AMOUNT_DATE -> "Matched"
        }

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isExporting = true)
            try {
                val file = ExcelExporter.exportCategoryToCsv(getApplication(), categoryName, results)
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    lastExportedFile = file,
                    toastMessage = "CSV exported successfully."
                )
                withContext(Dispatchers.Main) {
                    ExcelExporter.shareFile(
                        getApplication(),
                        file,
                        "text/csv",
                        "PTV Reconciliation - $categoryName"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    toastMessage = "Export error: ${e.localizedMessage}"
                )
            }
        }
    }

    // -------------------------------------------------------------
    // History Actions
    // -------------------------------------------------------------
    fun loadSessionFromHistory(session: ReconciliationSession) {
        viewModelScope.launch(Dispatchers.IO) {
            val results = dao.getResultsForSession(session.id)
            val entries = dao.getEntriesForSession(session.id)
            val bookEntries = entries.filter { it.source == DocumentSource.BANK_BOOK }
            val stmtEntries = entries.filter { it.source == DocumentSource.BANK_STATEMENT }

            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    activeSession = session,
                    reconciliationResults = results,
                    reviewBankBookEntries = bookEntries,
                    reviewBankStatementEntries = stmtEntries,
                    currentScreen = AppScreen.RESULTS,
                    toastMessage = "Loaded report: ${session.period}"
                )
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.deleteSession(sessionId)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(toastMessage = "Session deleted.")
            }
        }
    }

    private fun getFileName(uri: Uri): String {
        var name = "Document"
        val cursor = getApplication<Application>().contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) {
                    name = it.getString(nameIndex)
                }
            }
        }
        return name
    }
}
