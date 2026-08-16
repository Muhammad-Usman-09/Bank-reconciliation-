package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.NeutralBorder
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
import com.example.ui.theme.StatusStatementBg
import com.example.ui.theme.StatusStatementPurple
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.ReconciliationViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(
    viewModel: ReconciliationViewModel,
    modifier: Modifier = Modifier
) {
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
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.navigateTo(AppScreen.UPLOAD) },
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                .testTag("help_back_button")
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
                                text = "How Reconciliation Works",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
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
            // Core Purpose Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                    border = BorderStroke(1.dp, NeutralBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, tint = PtvNavyPrimary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Purpose & Process",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeutralTextPrimary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Every month, the Accounts Department compares the PTV Pension Fund Bank Book (our internal ledger) against the Bank Statement issued by the bank to identify exact discrepancies, unpresented cheques, and direct bank debits.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeutralTextSecondary
                        )
                    }
                }
            }

            // The 4 Categories Guide
            item {
                Text(
                    text = "Understanding the 4 Reconciliation Categories",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PtvNavyPrimary
                )
            }

            item {
                CategoryExplanationCard(
                    title = "1. Matched Entries (Clean)",
                    color = StatusMatchedGreen,
                    bgColor = StatusMatchedBg,
                    icon = Icons.Default.CheckCircle,
                    description = "Both the Reference / Cheque number and the exact Rupee amount match across the Bank Book and the Statement. No manual investigation needed."
                )
            }

            item {
                CategoryExplanationCard(
                    title = "2. Amount Mismatches (Disputed)",
                    color = StatusDisputedRed,
                    bgColor = StatusDisputedBg,
                    icon = Icons.Default.ErrorOutline,
                    description = "The Reference / Cheque number matches on both sides, but the Rupee amount differs (e.g. Bank Book has ₨ 95,000, Statement has ₨ 90,000). The app calculates the exact difference so staff can chase up the discrepancy immediately."
                )
            }

            item {
                CategoryExplanationCard(
                    title = "3. Outstanding in Bank Book",
                    color = StatusBookBlue,
                    bgColor = StatusBookBg,
                    icon = Icons.Default.Info,
                    description = "Cheques or transfers issued and recorded in PTV's Bank Book that have NOT yet cleared or been presented to the bank by the pension recipient."
                )
            }

            item {
                CategoryExplanationCard(
                    title = "4. Outstanding in Bank Statement",
                    color = StatusStatementPurple,
                    bgColor = StatusStatementBg,
                    icon = Icons.Default.Info,
                    description = "Entries appearing on the Bank Statement that are not yet recorded in the Bank Book (e.g. bank service charges, Federal Excise Duty, or direct dividend deposits)."
                )
            }

            // Zero Tolerance Principle
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                    border = BorderStroke(1.dp, NeutralBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = PtvNavyPrimary)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Zero Tolerance / Exact Matching Policy",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeutralTextPrimary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "In financial accounting, approximate or fuzzy matching is strictly prohibited. The matching engine compares amounts down to the exact paisa (1/100th of a Rupee) to ensure full audit compliance.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NeutralTextSecondary
                        )
                    }
                }
            }

            // Scanning Tips
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                    border = BorderStroke(1.dp, NeutralBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = PtvGold)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Tips for Scanned Document PDFs",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeutralTextPrimary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("• Lay pages as flat as possible without shadows.", style = MaterialTheme.typography.bodySmall, color = NeutralTextSecondary)
                        Text("• Ensure reference codes and cheque numbers are clearly legible.", style = MaterialTheme.typography.bodySmall, color = NeutralTextSecondary)
                        Text("• If any row has low OCR confidence, the Verification screen highlights it in yellow for a quick 1-tap check.", style = MaterialTheme.typography.bodySmall, color = NeutralTextSecondary)
                        Text("• You can always export the full audit trail to Excel (.xlsx) or CSV.", style = MaterialTheme.typography.bodySmall, color = NeutralTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryExplanationCard(
    title: String,
    color: Color,
    bgColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, NeutralBorder)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = bgColor,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
                Spacer(Modifier.height(4.dp))
                Text(text = description, style = MaterialTheme.typography.bodySmall, color = NeutralTextSecondary)
            }
        }
    }
}
