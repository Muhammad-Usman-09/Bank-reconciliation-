package com.example.ui.screens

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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReconciliationSession
import com.example.ui.theme.NeutralBorder
import com.example.ui.theme.NeutralLightBg
import com.example.ui.theme.NeutralSurface
import com.example.ui.theme.NeutralTextMuted
import com.example.ui.theme.NeutralTextPrimary
import com.example.ui.theme.NeutralTextSecondary
import com.example.ui.theme.PtvNavyDark
import com.example.ui.theme.PtvNavyPrimary
import com.example.ui.theme.StatusDisputedBg
import com.example.ui.theme.StatusDisputedRed
import com.example.ui.theme.StatusMatchedBg
import com.example.ui.theme.StatusMatchedGreen
import com.example.ui.theme.StatusOutstandingOrange
import com.example.ui.theme.StatusOutstandingOrangeBg
import com.example.ui.viewmodel.AppScreen
import com.example.ui.viewmodel.ReconciliationViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: ReconciliationViewModel,
    modifier: Modifier = Modifier
) {
    val sessions by viewModel.savedSessions.collectAsState()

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
                                .testTag("history_back_button")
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
                                text = "Reconciliation Archive",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (sessions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
                        border = BorderStroke(1.dp, NeutralBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = NeutralTextMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "No past reconciliation sessions found.",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeutralTextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Whenever you complete a reconciliation, it is securely saved to your local on-device database.",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeutralTextSecondary
                            )
                        }
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                    HistorySessionCard(
                        session = session,
                        onOpen = { viewModel.loadSessionFromHistory(session) },
                        onDelete = { viewModel.deleteSession(session.id) }
                    )
                }
            }
        }
    }
}

@Composable
fun HistorySessionCard(
    session: ReconciliationSession,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    val formattedTime = sdf.format(Date(session.timestamp))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .testTag("history_card_${session.id}"),
        colors = CardDefaults.cardColors(containerColor = NeutralSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, NeutralBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = session.period,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeutralTextPrimary
                    )
                    Text(
                        text = "Reconciled: $formattedTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeutralTextMuted
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete Session",
                        tint = NeutralTextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Stats row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StatusMatchedBg,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Matched", style = MaterialTheme.typography.labelSmall, color = StatusMatchedGreen)
                        Text("${session.matchedCount}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StatusMatchedGreen)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StatusDisputedBg,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Disputed", style = MaterialTheme.typography.labelSmall, color = StatusDisputedRed)
                        Text("${session.amountMismatchCount}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StatusDisputedRed)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StatusOutstandingOrangeBg,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = StatusOutstandingOrange)
                        Text("${session.outstandingBookCount + session.outstandingStatementCount}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = StatusOutstandingOrange)
                    }
                }
            }
        }
    }
}
