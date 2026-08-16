package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Money
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.DocumentSource
import com.example.data.model.TransactionEntry
import com.example.data.model.TransactionType
import com.example.engine.ExcelCsvParser

@Composable
fun EditEntryDialog(
    entry: TransactionEntry?,
    source: DocumentSource,
    onDismiss: () -> Unit,
    onSave: (TransactionEntry) -> Unit
) {
    if (entry == null) return

    var dateText by remember { mutableStateOf(entry.date) }
    var refText by remember { mutableStateOf(entry.referenceCode) }
    var particularsText by remember { mutableStateOf(entry.particulars) }
    var amountText by remember { mutableStateOf(if (entry.amount > 0) String.format("%.2f", entry.amount) else "") }
    var selectedType by remember { mutableStateOf(entry.type) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (entry.isUserModified && entry.particulars.isEmpty()) "Add New Row" else "Edit Extracted Transaction",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Document: ${if (source == DocumentSource.BANK_BOOK) "Bank Book (Internal Ledger)" else "Bank Statement"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                OutlinedTextField(
                    value = refText,
                    onValueChange = { refText = it },
                    label = { Text("Reference / Cheque No (e.g. 00008541)") },
                    leadingIcon = { Icon(Icons.Default.Tag, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_ref_field")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { 
                        amountText = it
                        errorMessage = null
                    },
                    label = { Text("Amount (in PKR)") },
                    leadingIcon = { Icon(Icons.Default.Money, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it, color = MaterialTheme.colorScheme.error) } },
                    modifier = Modifier.fillMaxWidth().testTag("edit_amount_field")
                )

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (e.g. 05/11/2025)") },
                    leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_date_field")
                )

                OutlinedTextField(
                    value = particularsText,
                    onValueChange = { particularsText = it },
                    label = { Text("Particulars / Payee Description") },
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("edit_particulars_field")
                )

                // Direction selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (source == DocumentSource.BANK_BOOK) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedType == TransactionType.PAYMENT,
                                onClick = { selectedType = TransactionType.PAYMENT }
                            )
                            Text("Payment", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedType == TransactionType.RECEIPT,
                                onClick = { selectedType = TransactionType.RECEIPT }
                            )
                            Text("Receipt", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedType == TransactionType.DEBIT,
                                onClick = { selectedType = TransactionType.DEBIT }
                            )
                            Text("Debit", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedType == TransactionType.CREDIT,
                                onClick = { selectedType = TransactionType.CREDIT }
                            )
                            Text("Credit", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedAmt = ExcelCsvParser.parseCleanAmount(amountText)
                    if (parsedAmt <= 0.0 && refText.isBlank()) {
                        errorMessage = "Please provide a valid Amount or Reference Code"
                        return@Button
                    }
                    val cleanRef = ExcelCsvParser.cleanReferenceCode(refText)
                    val updated = entry.copy(
                        date = ExcelCsvParser.standardizeDate(dateText),
                        referenceCode = cleanRef,
                        particulars = particularsText.trim().ifBlank { "Cheque #$cleanRef" },
                        amount = parsedAmt,
                        type = selectedType,
                        confidence = 1.0f,
                        isLowConfidence = false,
                        isUserModified = true
                    )
                    onSave(updated)
                },
                modifier = Modifier.testTag("save_edit_button")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
