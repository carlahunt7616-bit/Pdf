package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.pdf.BundledFontOption
import com.example.pdf.OcrPackStatus
import com.example.pdf.OcrPageResult
import com.example.pdf.TextAlignmentMode
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.ActiveEditorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OcrScreen(
    activeDoc: ActiveEditorState?,
    defaultLanguage: String,
    packStatus: OcrPackStatus?,
    lastResult: OcrPageResult?,
    onBack: () -> Unit,
    onPickPdf: () -> Unit,
    onImportTrainedData: (langCode: String) -> Unit,
    onRunOcr: (languageCode: String) -> Unit,
    onInsertOcrTextToPdf: (String) -> Unit,
    onCopiedMessage: (String) -> Unit
) {
    var selectedLang by remember(defaultLanguage) { mutableStateOf(defaultLanguage) }
    var editableText by remember(lastResult?.text) { mutableStateOf(lastResult?.text ?: "") }
    val clipboard = LocalClipboardManager.current

    val pageInfo = activeDoc?.metadata?.pages?.getOrNull(activeDoc.currentPageIndex)
    val canRunSelectedLang = when (selectedLang) {
        "eng" -> packStatus?.engInstalled == true
        "ben" -> packStatus?.benInstalled == true
        else -> packStatus?.engInstalled == true && packStatus.benInstalled
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Offline OCR (Tesseract)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("ocr_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Native vs Scanned Detection Status
            if (activeDoc == null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Open a Scanned PDF", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Offline OCR uses open-source Tesseract (Apache 2.0) to extract Bengali & English text from scanned/image PDF pages without any internet connection.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onPickPdf, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open PDF Document")
                        }
                    }
                }
            } else {
                val isScanned = pageInfo?.isLikelyScanned == true
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isScanned) WarningAmber.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isScanned) Icons.Filled.DocumentScanner else Icons.Filled.Info,
                            contentDescription = null,
                            tint = if (isScanned) WarningAmber else MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = if (isScanned) {
                                    "Page ${activeDoc.currentPageIndex + 1}: Scanned / Image-Based Page Detected"
                                } else {
                                    "Page ${activeDoc.currentPageIndex + 1}: Native Text PDF (${pageInfo?.textCharCount ?: 0} chars)"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isScanned) {
                                    "OCR is recommended to extract editable Bengali or English text from this scanned image."
                                } else {
                                    "This page already contains native PDF text that you can edit directly in the PDF Editor with original font preservation. Optional OCR is still available below."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Offline Language Selector
            Text("OCR Language (100% Offline)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedLang == "eng",
                    onClick = { selectedLang = "eng" },
                    label = { Text("English") }
                )
                FilterChip(
                    selected = selectedLang == "ben",
                    onClick = { selectedLang = "ben" },
                    label = { Text("বাংলা (Bengali)") }
                )
                FilterChip(
                    selected = selectedLang == "ben+eng",
                    onClick = { selectedLang = "ben+eng" },
                    label = { Text("বাংলা + Eng") }
                )
            }

            // Offline Tesseract Traineddata Pack Manager (Honest Status!)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Offline Tesseract Language Data (.traineddata)", style = MaterialTheme.typography.titleSmall)
                    PackStatusRow(
                        label = "English (eng.traineddata)",
                        installed = packStatus?.engInstalled == true,
                        onImport = { onImportTrainedData("eng") }
                    )
                    PackStatusRow(
                        label = "Bengali (ben.traineddata)",
                        installed = packStatus?.benInstalled == true,
                        onImport = { onImportTrainedData("ben") }
                    )
                    Text(
                        text = "To keep APK size lightweight, import standard open-source tessdata_fast files once from your device storage. Release builds from GitHub Actions bundle them automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (activeDoc != null) {
                Button(
                    onClick = { onRunOcr(selectedLang) },
                    enabled = canRunSelectedLang,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("run_offline_ocr_button")
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (canRunSelectedLang) "Extract Text from Page ${activeDoc.currentPageIndex + 1}"
                        else "Import Required .traineddata Pack First"
                    )
                }
            }

            if (lastResult != null) {
                Text(
                    text = "Recognized Text • ${lastResult.confidence}% confidence • ${lastResult.durationMs} ms",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.secondary
                )
                OutlinedTextField(
                    value = editableText,
                    onValueChange = { editableText = it },
                    label = { Text("Extracted OCR Text (Editable)") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_extracted_text_field")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(editableText))
                            onCopiedMessage("Recognized text copied to clipboard")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                    if (activeDoc != null) {
                        Button(
                            onClick = { onInsertOcrTextToPdf(editableText) },
                            enabled = editableText.isNotBlank(),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("Insert onto Page")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PackStatusRow(
    label: String,
    installed: Boolean,
    onImport: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (installed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (installed) SuccessGreen else WarningAmber,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = if (installed) "Installed offline" else "Not installed yet",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (installed) SuccessGreen else WarningAmber
                )
            }
        }
        OutlinedButton(onClick = onImport) {
            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (installed) "Replace" else "Import")
        }
    }
}
