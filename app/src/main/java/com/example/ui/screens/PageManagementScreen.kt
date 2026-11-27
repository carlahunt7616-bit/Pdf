package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.pdf.PageNumberPosition
import com.example.pdf.PdfPageRenderer
import com.example.ui.components.ColorSwatchCircle
import com.example.ui.components.PdfPageBitmapView
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.ActiveEditorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageManagementScreen(
    activeDoc: ActiveEditorState?,
    pageRenderer: PdfPageRenderer,
    onBack: () -> Unit,
    onOpenPageInEditor: (Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDeletePages: (Set<Int>) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onExtractSelectedPages: (Set<Int>) -> Unit,
    onAddPageNumbers: (PageNumberPosition, String) -> Unit,
    onAddWatermark: (String, Float, Int) -> Unit
) {
    if (activeDoc == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Open a PDF to manage pages", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBack) { Text("Back") }
            }
        }
        return
    }

    var selectedPages by remember(activeDoc.renderVersion) { mutableStateOf(setOf<Int>()) }
    var showPageNumbersDialog by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    val totalPages = activeDoc.metadata.pageCount

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Page Manager", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "$totalPages pages • ${selectedPages.size} selected",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showPageNumbersDialog = true },
                        modifier = Modifier.testTag("pages_add_numbers_button")
                    ) {
                        Icon(Icons.Filled.FormatListNumbered, contentDescription = "Add page numbers")
                    }
                    IconButton(
                        onClick = { showWatermarkDialog = true },
                        modifier = Modifier.testTag("pages_add_watermark_button")
                    ) {
                        Icon(Icons.Filled.BrandingWatermark, contentDescription = "Add watermark")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("page_management_screen")
        ) {
            // Document-wide Quick Action Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showPageNumbersDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.FormatListNumbered, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Page Numbers", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showWatermarkDialog = true },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.BrandingWatermark, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Watermark", maxLines = 1)
                }
            }

            if (selectedPages.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedPages.size} page(s) selected",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onExtractSelectedPages(selectedPages) }) {
                                Text("Extract")
                            }
                            if (totalPages - selectedPages.size >= 1) {
                                OutlinedButton(
                                    onClick = {
                                        onDeletePages(selectedPages)
                                        selectedPages = emptySet()
                                    }
                                ) {
                                    Text("Delete", color = ErrorRed)
                                }
                            }
                        }
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items((0 until totalPages).toList(), key = { "${activeDoc.renderVersion}_$it" }) { pageIdx ->
                    val isSelected = pageIdx in selectedPages
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPages = if (isSelected) selectedPages - pageIdx else selectedPages + pageIdx
                            }
                            .testTag("page_thumb_card_$pageIdx"),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.75f)
                            ) {
                                PdfPageBitmapView(
                                    renderer = pageRenderer,
                                    filePath = activeDoc.workingFilePath,
                                    pageIndex = pageIdx,
                                    renderVersion = activeDoc.renderVersion,
                                    targetWidthPx = 360,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                                ) {
                                    Text(
                                        text = "P.${pageIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = MonoFontFamily,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onMovePage(pageIdx, pageIdx - 1) },
                                    enabled = pageIdx > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move left", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRotatePage(pageIdx) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.RotateRight, contentDescription = "Rotate 90 degrees", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMovePage(pageIdx, pageIdx + 1) },
                                    enabled = pageIdx < totalPages - 1,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move right", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeletePages(setOf(pageIdx)) },
                                    enabled = totalPages > 1,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete page", tint = ErrorRed, modifier = Modifier.size(18.dp))
                                }
                            }
                            TextButton(
                                onClick = { onOpenPageInEditor(pageIdx) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Edit Page", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPageNumbersDialog) {
        AddPageNumbersDialog(
            onApply = { pos, fmt ->
                showPageNumbersDialog = false
                onAddPageNumbers(pos, fmt)
            },
            onDismiss = { showPageNumbersDialog = false }
        )
    }

    if (showWatermarkDialog) {
        AddWatermarkDialog(
            onApply = { text, opacity, color ->
                showWatermarkDialog = false
                onAddWatermark(text, opacity, color)
            },
            onDismiss = { showWatermarkDialog = false }
        )
    }
}

@Composable
private fun AddPageNumbersDialog(
    onApply: (PageNumberPosition, String) -> Unit,
    onDismiss: () -> Unit
) {
    var position by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }
    var format by remember { mutableStateOf("Page {n} of {total}") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Page Numbers") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Position", style = MaterialTheme.typography.labelLarge)
                PageNumberPosition.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { p ->
                            FilterChip(
                                selected = position == p,
                                onClick = { position = p },
                                label = { Text(p.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = format,
                    onValueChange = { format = it },
                    label = { Text("Format ({n} and {total})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onApply(position, format) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddWatermarkDialog(
    onApply: (String, Float, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("CONFIDENTIAL") }
    var opacity by remember { mutableFloatStateOf(0.22f) }
    var colorArgb by remember { mutableIntStateOf(0xFF2563EB.toInt()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Diagonal Watermark") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Watermark Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Opacity: ${(opacity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.1f..0.55f)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorTextColorSwatches.take(5).forEach { (argb, label) ->
                        ColorSwatchCircle(argb, colorArgb == argb, label) { colorArgb = argb }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(text, opacity, colorArgb) }, enabled = text.isNotBlank()) {
                Text("Apply Watermark")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
