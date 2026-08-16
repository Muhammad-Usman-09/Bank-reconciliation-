package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentSource
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import com.example.ui.components.EditEntryDialog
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
import com.example.ui.theme.StatusMatchedGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.ReconciliationViewModel
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    viewModel: ReconciliationViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()

    var editingEntry by remember { mutableStateOf<TransactionEntry?>(null) }
    var isAddingNewRow by remember { mutableStateOf(false) }

    val currentList = if (uiState.reviewTab == DocumentSource.BANK_BOOK) {
        uiState.reviewBankBookEntries
    } else {
        uiState.reviewBankStatementEntries
    }

    val lowConfidenceCount = currentList.count { it.isLowConfidence }

    val displayedList = if (uiState.reviewFilterLowConfidenceOnly) {
        currentList.filter { it.isLowConfidence }
    } else {
        currentList
    }

    val totalCount = uiState.reviewBankBookEntries.size + uiState.reviewBankStatementEntries.size

    Scaffold(
        topBar = {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { viewModel.navigateTo(AppScreen.UPLOAD) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                    .testTag("back_to_upload_button")
                            ) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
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
                                    text = "Review & Verify Data",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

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
                                    .background(Color(0xFF4ADE80), CircleShape)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Step 2: Human Verification (${totalCount} Total Entries)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingEntry = TransactionEntry(
                        id = UUID.randomUUID().toString(),
                        source = uiState.reviewTab,
                        date = "",
                        referenceCode = "",
                        particulars = "",
                        amount = 0.0,
                        type = if (uiState.reviewTab == DocumentSource.BANK_BOOK) TransactionType.PAYMENT else TransactionType.DEBIT,
                        confidence = 1.0f,
                        isLowConfidence = false,
                        isUserModified = true
                    )
                },
                containerColor = PtvNavyPrimary,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("add_row_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Missed Row")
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
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "$totalCount Verified Rows",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = NeutralTextPrimary
                        )
                        Text(
                            text = "${uiState.reviewBankBookEntries.size} Book · ${uiState.reviewBankStatementEntries.size} Statement",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeutralTextMuted
                        )
                    }
                    Button(
                        onClick = { viewModel.runReconciliation() },
                        colors = ButtonDefaults.buttonColors(containerColor = PtvNavyPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reconcile_now_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reconcile Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(NeutralLightBg)
        ) {
            // Tab Switcher
            TabRow(
                selectedTabIndex = if (uiState.reviewTab == DocumentSource.BANK_BOOK) 0 else 1,
                containerColor = NeutralSurface,
                contentColor = PtvNavyPrimary
            ) {
                Tab(
                    selected = uiState.reviewTab == DocumentSource.BANK_BOOK,
                    onClick = { viewModel.setReviewTab(DocumentSource.BANK_BOOK) },
                    text = {
                        Text(
                            text = "Bank Book (${uiState.reviewBankBookEntries.size})",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    modifier = Modifier.testTag("tab_bank_book")
                )
                Tab(
                    selected = uiState.reviewTab == DocumentSource.BANK_STATEMENT,
                    onClick = { viewModel.setReviewTab(DocumentSource.BANK_STATEMENT) },
                    text = {
                        Text(
                            text = "Bank Statement (${uiState.reviewBankStatementEntries.size})",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    modifier = Modifier.testTag("tab_bank_statement")
                )
            }

            // Quality / Verification Banner
            if (lowConfidenceCount > 0) {
                Surface(
                    color = WarningAmberBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = WarningAmber)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$lowConfidenceCount row(s) highlighted in yellow need visual check",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarningAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FilterChip(
                            selected = uiState.reviewFilterLowConfidenceOnly,
                            onClick = { viewModel.toggleFilterLowConfidence() },
                            label = { Text(if (uiState.reviewFilterLowConfidenceOnly) "Show All" else "Filter Low Conf") },
                            modifier = Modifier.testTag("filter_low_conf_chip")
                        )
                    }
                }
            } else {
                Surface(
                    color = Color(0xFFE8F5E9),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = StatusMatchedGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "All rows extracted with high confidence / verified",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusMatchedGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Editable Spreadsheet-like Rows List
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (displayedList.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (uiState.reviewFilterLowConfidenceOnly) "No low confidence rows in this document." else "No transactions found.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        editingEntry = TransactionEntry(
                                            id = UUID.randomUUID().toString(),
                                            source = uiState.reviewTab,
                                            date = "",
                                            referenceCode = "",
                                            particulars = "",
                                            amount = 0.0,
                                            type = if (uiState.reviewTab == DocumentSource.BANK_BOOK) TransactionType.PAYMENT else TransactionType.DEBIT,
                                            confidence = 1.0f,
                                            isLowConfidence = false,
                                            isUserModified = true
                                        )
                                    }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Row Manually")
                                }
                            }
                        }
                    }
                } else {
                    items(displayedList, key = { it.id }) { entry ->
                        ReviewEntryCard(
                            entry = entry,
                            onEdit = { editingEntry = entry },
                            onDelete = { viewModel.deleteEntry(entry.id, entry.source) }
                        )
                    }
                }
            }
        }
    }

    // Edit / Add Row Dialog
    if (editingEntry != null) {
        EditEntryDialog(
            entry = editingEntry,
            source = uiState.reviewTab,
            onDismiss = { editingEntry = null },
            onSave = { updated ->
                viewModel.updateEntry(updated)
                editingEntry = null
            }
        )
    }
}

@Composable
fun ReviewEntryCard(
    entry: TransactionEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isYellowHighlight = entry.isLowConfidence
    val cardBg = if (isYellowHighlight) WarningAmberBg else MaterialTheme.colorScheme.surface
    val borderCol = if (isYellowHighlight) WarningAmber else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isYellowHighlight) 1.5.dp else 1.dp,
                color = borderCol,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onEdit() }
            .testTag("review_row_${entry.referenceCode}"),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header Row: Reference & Amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = PtvNavyPrimary.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = if (entry.referenceCode.isNotBlank()) "Ref: ${entry.referenceCode}" else "NO-REF",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = PtvNavyPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (entry.date.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = entry.date,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "PKR ${String.format("%,.2f", entry.amount)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PtvNavyPrimary
                )
            }

            Spacer(Modifier.height(6.dp))

            // Body: Particulars / Name
            Text(
                text = entry.particulars,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(8.dp))

            // Footer: Badges & Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isYellowHighlight) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = WarningAmber.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "⚠️ Low Confidence OCR - Tap to Verify",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = WarningAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (entry.isUserModified) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = StatusMatchedGreen.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "✓ Verified / Edited",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusMatchedGreen,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (entry.confidence >= 0.99f) "Trusted Digital Data" else "OCR Confidence ${(entry.confidence * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Row", tint = PtvNavyPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Row", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
