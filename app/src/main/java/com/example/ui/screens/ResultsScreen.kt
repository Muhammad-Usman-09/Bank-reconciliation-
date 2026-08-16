package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReconciliationCategory
import com.example.data.model.ReconciliationItem
import com.example.ui.theme.NeutralBorder
import com.example.ui.theme.NeutralBorderSubtle
import com.example.ui.theme.NeutralLightBg
import com.example.ui.theme.NeutralSurface
import com.example.ui.theme.NeutralTextMuted
import com.example.ui.theme.NeutralTextPrimary
import com.example.ui.theme.NeutralTextSecondary
import com.example.ui.theme.PtvGold
import com.example.ui.theme.PtvNavyDark
import com.example.ui.theme.PtvNavyPrimary
import com.example.ui.theme.StatusBookBg
import com.example.ui.theme.StatusBookBlue
import com.example.ui.theme.StatusDisputedBg
import com.example.ui.theme.StatusDisputedRed
import com.example.ui.theme.StatusMatchedBg
import com.example.ui.theme.StatusMatchedGreen
import com.example.ui.theme.StatusOutstandingOrange
import com.example.ui.theme.StatusOutstandingOrangeBg
import com.example.ui.theme.StatusStatementBg
import com.example.ui.theme.StatusStatementPurple
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.ReconciliationViewModel
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultsScreen(
    viewModel: ReconciliationViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val session = uiState.activeSession
    val allResults = uiState.reconciliationResults

    var selectedItemForDetail by remember { mutableStateOf<ReconciliationItem?>(null) }
    var showExportMenu by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToastMessage()
        }
    }

    // Filter results based on search and category tab
    val filteredResults = remember(allResults, uiState.selectedResultCategory, uiState.searchQuery) {
        allResults.filter { item ->
            val matchesCategory = when (uiState.selectedResultCategory) {
                null -> true
                ReconciliationCategory.MATCHED_EXACT -> item.category == ReconciliationCategory.MATCHED_EXACT || item.category == ReconciliationCategory.MATCHED_AMOUNT_DATE
                else -> item.category == uiState.selectedResultCategory
            }
            val q = uiState.searchQuery.trim().lowercase()
            val matchesQuery = if (q.isBlank()) true else {
                item.referenceCode.lowercase().contains(q) ||
                item.particulars.lowercase().contains(q) ||
                item.date.lowercase().contains(q) ||
                (item.bookAmount?.toString()?.contains(q) == true) ||
                (item.statementAmount?.toString()?.contains(q) == true) ||
                (item.difference?.toString()?.contains(q) == true)
            }
            matchesCategory && matchesQuery
        }
    }

    // Pulse animation for verified badge
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Scaffold(
        topBar = {
            // Header: Deep Royal Navy with rounded bottom corners and status badge
            Surface(
                color = PtvNavyPrimary,
                shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "PTV PENSION FUND",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.8.sp
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Bank Reconciliation",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { viewModel.navigateTo(AppScreen.REVIEW) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                    .testTag("back_to_review_button")
                            ) {
                                Icon(
                                    Icons.Default.ArrowBack,
                                    contentDescription = "Back to Review",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.navigateTo(AppScreen.UPLOAD) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                    .testTag("new_reconciliation_button")
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "New Reconciliation",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.navigateTo(AppScreen.HELP) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                    .testTag("results_help_button")
                            ) {
                                Icon(
                                    Icons.Default.HelpOutline,
                                    contentDescription = "Help Guide",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Status Pill
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(pulseAlpha)
                                    .background(Color(0xFF4ADE80), CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${session?.period ?: "Active Session"} • Verified Audit Data",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = NeutralSurface,
                border = BorderStroke(1.dp, NeutralBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { viewModel.exportFullExcel() },
                        enabled = !uiState.isExporting && session != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PtvNavyPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_excel_button")
                    ) {
                        if (uiState.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Exporting...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Export Excel (.xlsx)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = { showExportMenu = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFF1F5F9),
                            contentColor = NeutralTextSecondary
                        ),
                        border = BorderStroke(1.dp, NeutralBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("export_options_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Export Options", tint = NeutralTextSecondary)
                    }
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NeutralLightBg),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 4 Summary Metrics Cards (Grid 2x2 with Professional Polish aesthetic)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Matched Card
                        SummaryMetricCard(
                            title = "MATCHED",
                            count = session?.matchedCount ?: 0,
                            subLabel = "✓ 100% Exact",
                            subLabelColor = StatusMatchedGreen,
                            accentColor = StatusMatchedGreen,
                            isSelected = uiState.selectedResultCategory == ReconciliationCategory.MATCHED_EXACT,
                            onClick = {
                                viewModel.setSelectedCategoryFilter(
                                    if (uiState.selectedResultCategory == ReconciliationCategory.MATCHED_EXACT) null else ReconciliationCategory.MATCHED_EXACT
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "metric_matched"
                        )

                        // 2. Disputed Card
                        SummaryMetricCard(
                            title = "DISPUTED",
                            count = session?.amountMismatchCount ?: 0,
                            subLabel = "• ₨ ${String.format("%,.0f", session?.amountMismatchTotalDiff ?: 0.0)} Diff",
                            subLabelColor = StatusDisputedRed,
                            accentColor = StatusDisputedRed,
                            isDisputedHeader = true,
                            isSelected = uiState.selectedResultCategory == ReconciliationCategory.AMOUNT_MISMATCH,
                            onClick = {
                                viewModel.setSelectedCategoryFilter(
                                    if (uiState.selectedResultCategory == ReconciliationCategory.AMOUNT_MISMATCH) null else ReconciliationCategory.AMOUNT_MISMATCH
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "metric_disputed"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 3. Outstanding in Book Card
                        SummaryMetricCard(
                            title = "IN BANK BOOK ONLY",
                            count = session?.outstandingBookCount ?: 0,
                            subLabel = "• ₨ ${String.format("%,.0f", session?.outstandingBookTotal ?: 0.0)} Total",
                            subLabelColor = StatusBookBlue,
                            accentColor = StatusBookBlue,
                            isSelected = uiState.selectedResultCategory == ReconciliationCategory.OUTSTANDING_BANK_BOOK,
                            onClick = {
                                viewModel.setSelectedCategoryFilter(
                                    if (uiState.selectedResultCategory == ReconciliationCategory.OUTSTANDING_BANK_BOOK) null else ReconciliationCategory.OUTSTANDING_BANK_BOOK
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "metric_out_book"
                        )

                        // 4. Outstanding in Statement Card
                        SummaryMetricCard(
                            title = "IN STATEMENT ONLY",
                            count = session?.outstandingStatementCount ?: 0,
                            subLabel = "• ₨ ${String.format("%,.0f", session?.outstandingStatementTotal ?: 0.0)} Total",
                            subLabelColor = StatusStatementPurple,
                            accentColor = StatusStatementPurple,
                            isSelected = uiState.selectedResultCategory == ReconciliationCategory.OUTSTANDING_BANK_STATEMENT,
                            onClick = {
                                viewModel.setSelectedCategoryFilter(
                                    if (uiState.selectedResultCategory == ReconciliationCategory.OUTSTANDING_BANK_STATEMENT) null else ReconciliationCategory.OUTSTANDING_BANK_STATEMENT
                                )
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "metric_out_stmt"
                        )
                    }
                }
            }

            // Duplicate Reference Warnings Banner if any
            if (uiState.duplicateWarnings.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = WarningAmberBg),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = WarningAmber)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Data Quality Notice (${uiState.duplicateWarnings.size} duplicate references)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = WarningAmber
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            for (warning in uiState.duplicateWarnings) {
                                Text(
                                    text = "• $warning",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarningAmber
                                )
                            }
                        }
                    }
                }
            }

            // Search Bar with Clean Polish
            item {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = { Text("Search by Cheque / Ref #, amount, payee, date...", color = NeutralTextMuted, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = NeutralTextMuted) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = NeutralTextMuted)
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = NeutralSurface,
                        unfocusedContainerColor = NeutralSurface,
                        focusedBorderColor = PtvNavyPrimary,
                        unfocusedBorderColor = NeutralBorder
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_results_field")
                )
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.selectedResultCategory == null,
                        onClick = { viewModel.setSelectedCategoryFilter(null) },
                        label = { Text("All (${allResults.size})", fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PtvNavyPrimary,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_chip_all")
                    )
                    FilterChip(
                        selected = uiState.selectedResultCategory == ReconciliationCategory.AMOUNT_MISMATCH,
                        onClick = { viewModel.setSelectedCategoryFilter(ReconciliationCategory.AMOUNT_MISMATCH) },
                        label = { Text("Disputed (${session?.amountMismatchCount ?: 0})", fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusDisputedRed,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_chip_disputed")
                    )
                    FilterChip(
                        selected = uiState.selectedResultCategory == ReconciliationCategory.OUTSTANDING_BANK_BOOK,
                        onClick = { viewModel.setSelectedCategoryFilter(ReconciliationCategory.OUTSTANDING_BANK_BOOK) },
                        label = { Text("Book Only (${session?.outstandingBookCount ?: 0})", fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusBookBlue,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_chip_book_only")
                    )
                    FilterChip(
                        selected = uiState.selectedResultCategory == ReconciliationCategory.OUTSTANDING_BANK_STATEMENT,
                        onClick = { viewModel.setSelectedCategoryFilter(ReconciliationCategory.OUTSTANDING_BANK_STATEMENT) },
                        label = { Text("Statement Only (${session?.outstandingStatementCount ?: 0})", fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusStatementPurple,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_chip_stmt_only")
                    )
                    FilterChip(
                        selected = uiState.selectedResultCategory == ReconciliationCategory.MATCHED_EXACT,
                        onClick = { viewModel.setSelectedCategoryFilter(ReconciliationCategory.MATCHED_EXACT) },
                        label = { Text("Matched (${session?.matchedCount ?: 0})", fontWeight = FontWeight.Medium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusMatchedGreen,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_chip_matched")
                    )
                }
            }

            // Results Section Card Header
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                    border = BorderStroke(1.dp, NeutralBorder)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Critical Discrepancies & Audit Log",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeutralTextPrimary
                            )
                            Surface(
                                color = Color(0xFFF1F5F9),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (uiState.selectedResultCategory == null) "Filter: All" else "Filtered (${filteredResults.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeutralTextMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(NeutralBorderSubtle)
                        )

                        if (filteredResults.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "No reconciliation entries match your filter.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = NeutralTextMuted
                                )
                            }
                        } else {
                            Column {
                                filteredResults.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.dp)
                                                .background(NeutralBorderSubtle)
                                        )
                                    }
                                    ReconciliationResultRow(
                                        item = item,
                                        onClick = { selectedItemForDetail = item }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Detail Bottom Sheet
    if (selectedItemForDetail != null) {
        val item = selectedItemForDetail!!
        ModalBottomSheet(
            onDismissRequest = { selectedItemForDetail = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = NeutralSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Transaction Audit Detail",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeutralTextPrimary
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = getCategoryBadgeBg(item.category)
                ) {
                    Text(
                        text = item.matchMethod,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = getCategoryBadgeColor(item.category),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Reference / Cheque No", style = MaterialTheme.typography.labelSmall, color = NeutralTextMuted)
                        Text(item.referenceCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Date", style = MaterialTheme.typography.labelSmall, color = NeutralTextMuted)
                        Text(item.date, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }

                // Amount Breakdown Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                    border = BorderStroke(1.dp, NeutralBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.bookAmount != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Book Record:", style = MaterialTheme.typography.bodyMedium, color = NeutralTextSecondary)
                                Text("₨ ${String.format("%,.2f", item.bookAmount)}", fontWeight = FontWeight.Bold, color = NeutralTextPrimary)
                            }
                        }
                        if (item.statementAmount != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Bank Statement Record:", style = MaterialTheme.typography.bodyMedium, color = NeutralTextSecondary)
                                Text("₨ ${String.format("%,.2f", item.statementAmount)}", fontWeight = FontWeight.Bold, color = NeutralTextPrimary)
                            }
                        }
                        if (item.difference != null && abs(item.difference) > 0.001) {
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(NeutralBorder))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Exact Rupee Discrepancy:", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = StatusDisputedRed)
                                Text(
                                    text = "${if (item.difference > 0) "+" else "-"}₨ ${String.format("%,.2f", abs(item.difference))}",
                                    fontWeight = FontWeight.Bold,
                                    color = StatusDisputedRed
                                )
                            }
                        }
                    }
                }

                Text("Particulars / Narrative:", style = MaterialTheme.typography.labelSmall, color = NeutralTextMuted)
                Text(item.particulars, style = MaterialTheme.typography.bodyMedium, color = NeutralTextPrimary)

                if (item.notes.isNotBlank()) {
                    Text("Audit Remarks:", style = MaterialTheme.typography.labelSmall, color = NeutralTextMuted)
                    Text(item.notes, style = MaterialTheme.typography.bodyMedium, color = PtvNavyPrimary, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Export Options Modal Sheet
    if (showExportMenu) {
        ModalBottomSheet(
            onDismissRequest = { showExportMenu = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = NeutralSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Export Options",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeutralTextPrimary
                )
                Text(
                    text = "Select a format or specific category to export and share:",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeutralTextMuted
                )

                Button(
                    onClick = {
                        showExportMenu = false
                        viewModel.exportFullExcel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PtvNavyPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Full 5-Sheet Excel (.xlsx) Report", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        showExportMenu = false
                        viewModel.exportCategoryCsv(ReconciliationCategory.AMOUNT_MISMATCH)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Disputed Mismatches Only (.csv)")
                }

                OutlinedButton(
                    onClick = {
                        showExportMenu = false
                        viewModel.exportCategoryCsv(ReconciliationCategory.OUTSTANDING_BANK_BOOK)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Outstanding in Bank Book (.csv)")
                }

                OutlinedButton(
                    onClick = {
                        showExportMenu = false
                        viewModel.exportCategoryCsv(ReconciliationCategory.OUTSTANDING_BANK_STATEMENT)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Outstanding in Statement (.csv)")
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
fun SummaryMetricCard(
    title: String,
    count: Int,
    subLabel: String,
    subLabelColor: Color,
    accentColor: Color,
    isDisputedHeader: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    Card(
        modifier = modifier
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) accentColor else NeutralBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isDisputedHeader) StatusDisputedRed else NeutralTextMuted,
                letterSpacing = 0.8.sp,
                maxLines = 1
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (count < 10) "0$count" else "$count",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (isDisputedHeader) StatusDisputedRed else NeutralTextPrimary
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = subLabelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ReconciliationResultRow(
    item: ReconciliationItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(14.dp)
            .testTag("result_card_${item.referenceCode}")
    ) {
        // Line 1: Monospace Reference & Difference / Status Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (item.referenceCode.isNotBlank()) item.referenceCode else "UNREFERENCED",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = when (item.category) {
                    ReconciliationCategory.OUTSTANDING_BANK_BOOK -> StatusOutstandingOrange
                    ReconciliationCategory.AMOUNT_MISMATCH -> StatusDisputedRed
                    else -> NeutralTextPrimary
                }
            )

            // Pill tag
            when (item.category) {
                ReconciliationCategory.AMOUNT_MISMATCH -> {
                    val diff = item.difference ?: 0.0
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusDisputedBg
                    ) {
                        Text(
                            text = "${if (diff > 0) "+" else "-"}₨ ${String.format("%,.2f", abs(diff))}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = StatusDisputedRed,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                ReconciliationCategory.MATCHED_EXACT, ReconciliationCategory.MATCHED_AMOUNT_DATE -> {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusMatchedBg
                    ) {
                        Text(
                            text = "✓ Matched",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = StatusMatchedGreen,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                ReconciliationCategory.OUTSTANDING_BANK_BOOK -> {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusOutstandingOrangeBg
                    ) {
                        Text(
                            text = "Outstanding",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = StatusOutstandingOrange,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                ReconciliationCategory.OUTSTANDING_BANK_STATEMENT -> {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StatusStatementBg
                    ) {
                        Text(
                            text = "Statement Only",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = StatusStatementPurple,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        // Line 2: Book vs Bank amount comparison
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (item.category) {
                ReconciliationCategory.AMOUNT_MISMATCH -> {
                    Text(
                        text = "Book: ₨ ${String.format("%,.2f", item.bookAmount ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Bank: ₨ ${String.format("%,.2f", item.statementAmount ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextSecondary,
                        fontSize = 12.sp
                    )
                }
                ReconciliationCategory.OUTSTANDING_BANK_BOOK -> {
                    Text(
                        text = "Book: ₨ ${String.format("%,.2f", item.bookAmount ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = item.date,
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextMuted,
                        fontSize = 12.sp
                    )
                }
                ReconciliationCategory.OUTSTANDING_BANK_STATEMENT -> {
                    Text(
                        text = "Bank: ₨ ${String.format("%,.2f", item.statementAmount ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = item.date,
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextMuted,
                        fontSize = 12.sp
                    )
                }
                ReconciliationCategory.MATCHED_EXACT, ReconciliationCategory.MATCHED_AMOUNT_DATE -> {
                    Text(
                        text = "Amount: ₨ ${String.format("%,.2f", item.bookAmount ?: item.statementAmount ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = item.date,
                        style = MaterialTheme.typography.bodySmall,
                        color = NeutralTextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(3.dp))

        // Line 3: Italic particulars & reference note
        Text(
            text = "Ref: ${item.particulars} • ${item.date}",
            style = MaterialTheme.typography.labelSmall,
            fontStyle = FontStyle.Italic,
            color = NeutralTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

fun getCategoryLabel(category: ReconciliationCategory): String {
    return when (category) {
        ReconciliationCategory.MATCHED_EXACT -> "✓ Matched (Pass 1 Exact)"
        ReconciliationCategory.MATCHED_AMOUNT_DATE -> "✓ Matched (Pass 3 Amount & Date)"
        ReconciliationCategory.AMOUNT_MISMATCH -> "⚠️ Amount Mismatch (Disputed)"
        ReconciliationCategory.OUTSTANDING_BANK_BOOK -> "Outstanding in Bank Book"
        ReconciliationCategory.OUTSTANDING_BANK_STATEMENT -> "Outstanding in Statement"
    }
}

fun getCategoryBadgeColor(category: ReconciliationCategory): Color {
    return when (category) {
        ReconciliationCategory.MATCHED_EXACT, ReconciliationCategory.MATCHED_AMOUNT_DATE -> StatusMatchedGreen
        ReconciliationCategory.AMOUNT_MISMATCH -> StatusDisputedRed
        ReconciliationCategory.OUTSTANDING_BANK_BOOK -> StatusOutstandingOrange
        ReconciliationCategory.OUTSTANDING_BANK_STATEMENT -> StatusStatementPurple
    }
}

fun getCategoryBadgeBg(category: ReconciliationCategory): Color {
    return when (category) {
        ReconciliationCategory.MATCHED_EXACT, ReconciliationCategory.MATCHED_AMOUNT_DATE -> StatusMatchedBg
        ReconciliationCategory.AMOUNT_MISMATCH -> StatusDisputedBg
        ReconciliationCategory.OUTSTANDING_BANK_BOOK -> StatusOutstandingOrangeBg
        ReconciliationCategory.OUTSTANDING_BANK_STATEMENT -> StatusStatementBg
    }
}

