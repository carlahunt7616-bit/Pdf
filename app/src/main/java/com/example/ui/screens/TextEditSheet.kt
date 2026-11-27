package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.pdf.BundledFontOption
import com.example.pdf.FontCompatibilityResult
import com.example.pdf.PdfFontInfo
import com.example.pdf.PdfTextBlock
import com.example.pdf.TextAlignmentMode
import com.example.ui.components.ColorSwatchCircle
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

val EditorTextColorSwatches = listOf(
    0xFF0F172A.toInt() to "Ink Black",
    0xFF2563EB.toInt() to "Deep Blue",
    0xFF0D9488.toInt() to "Teal",
    0xFFDC2626.toInt() to "Crimson",
    0xFF16A34A.toInt() to "Forest Green",
    0xFF475569.toInt() to "Slate"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditExistingTextSheet(
    block: PdfTextBlock,
    checkCompatibility: suspend (PdfTextBlock, String) -> FontCompatibilityResult,
    onApply: (
        newText: String,
        fontSizePt: Float,
        colorArgb: Int,
        alignment: TextAlignmentMode,
        offsetXPt: Float,
        offsetYPt: Float,
        chosenFont: BundledFontOption
    ) -> Unit,
    onDeleteText: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editedText by remember(block.id) { mutableStateOf(block.text) }
    var fontSizePt by remember(block.id) { mutableFloatStateOf(block.fontSizePt.coerceIn(7f, 44f)) }
    var colorArgb by remember(block.id) { mutableIntStateOf(block.colorArgb) }
    var alignment by remember(block.id) { mutableStateOf(TextAlignmentMode.LEFT) }
    var offsetXPt by remember(block.id) { mutableFloatStateOf(0f) }
    var offsetYPt by remember(block.id) { mutableFloatStateOf(0f) }
    var chosenFont by remember(block.id) { mutableStateOf(BundledFontOption.ORIGINAL) }
    var compatResult by remember(block.id) { mutableStateOf<FontCompatibilityResult?>(null) }

    LaunchedEffect(block.id, editedText) {
        compatResult = checkCompatibility(block, editedText)
    }

    val needsExplicitFallback = chosenFont == BundledFontOption.ORIGINAL && compatResult is FontCompatibilityResult.MissingGlyphs

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("edit_existing_text_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Edit PDF Text", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = onDeleteText,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ErrorRed),
                    border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("delete_text_block_button")
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete")
                }
            }

            // Original Embedded Font Detection Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FontDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detected Original Font: ${block.fontDisplayName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = buildString {
                                append("Resource /${block.fontResourceName}")
                                append(if (block.isOriginalFontEmbedded) " • Embedded" else " • External")
                                if (block.isOriginalFontSubset) append(" • Subset")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live Font Compatibility Indicator (NEVER silently substitutes!)
            when (val compat = compatResult) {
                is FontCompatibilityResult.Compatible -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SuccessGreen.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (compat.requiresComplexShaping) {
                                    "Bengali script detected — HarfBuzz shaping + searchable Unicode layer will preserve conjuncts accurately."
                                } else {
                                    "All characters supported by original font (${compat.fontName}). Original font will be preserved."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                is FontCompatibilityResult.MissingGlyphs -> {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WarningAmber.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("font_compatibility_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(20.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Original Font Missing Glyphs",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = WarningAmber
                                )
                                val missingPreview = compat.missingCharacters.joinToString(" ")
                                Text(
                                    text = "${compat.originalFontName}${if (compat.isSubset) " (embedded subset)" else ""} cannot encode: $missingPreview. Select a matching Unicode font below instead of silent substitution.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                null -> Unit
            }

            OutlinedTextField(
                value = editedText,
                onValueChange = { editedText = it },
                label = { Text("Text Content (English / বাংলা Unicode)") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_text_content_input")
            )

            // Font Choice Row
            Text("Font Choice", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BundledFontOption.entries.forEach { opt ->
                    FilterChip(
                        selected = chosenFont == opt,
                        onClick = { chosenFont = opt },
                        label = { Text(opt.displayName) }
                    )
                }
            }

            // Font Size
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Font Size", style = MaterialTheme.typography.labelLarge)
                Text(
                    text = "${fontSizePt.toInt()} pt",
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = MonoFontFamily
                )
            }
            Slider(
                value = fontSizePt,
                onValueChange = { fontSizePt = it },
                valueRange = 7f..44f
            )

            // Alignment + Color Swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextAlignmentMode.entries.forEach { mode ->
                        val icon = when (mode) {
                            TextAlignmentMode.LEFT -> Icons.AutoMirrored.Filled.FormatAlignLeft
                            TextAlignmentMode.CENTER -> Icons.Filled.FormatAlignCenter
                            TextAlignmentMode.RIGHT -> Icons.AutoMirrored.Filled.FormatAlignRight
                        }
                        FilterChip(
                            selected = alignment == mode,
                            onClick = { alignment = mode },
                            label = { Icon(icon, contentDescription = mode.label, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EditorTextColorSwatches.take(5).forEach { (argb, label) ->
                        ColorSwatchCircle(
                            colorArgb = argb,
                            selected = colorArgb == argb,
                            contentDescription = label,
                            onClick = { colorArgb = argb }
                        )
                    }
                }
            }

            // Precision Move Controls (Move X / Y in points)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Position Offset (${offsetXPt.toInt()}pt, ${offsetYPt.toInt()}pt)",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { offsetXPt -= 8f }) { Text("←") }
                    OutlinedButton(onClick = { offsetXPt += 8f }) { Text("→") }
                    OutlinedButton(onClick = { offsetYPt += 8f }) { Text("↑") }
                    OutlinedButton(onClick = { offsetYPt -= 8f }) { Text("↓") }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onApply(editedText, fontSizePt, colorArgb, alignment, offsetXPt, offsetYPt, chosenFont)
                    },
                    enabled = editedText.isNotBlank() && !needsExplicitFallback,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("apply_text_edit_button")
                ) {
                    Text(if (needsExplicitFallback) "Select Unicode Font" else "Apply to PDF")
                }
            }
        }
    }
}

@Composable
fun InsertNewTextDialog(
    defaultFontOption: BundledFontOption,
    onInsert: (
        text: String,
        fontSizePt: Float,
        colorArgb: Int,
        alignment: TextAlignmentMode,
        fontOption: BundledFontOption
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    var fontSizePt by remember { mutableFloatStateOf(14f) }
    var colorArgb by remember { mutableIntStateOf(0xFF0F172A.toInt()) }
    var alignment by remember { mutableStateOf(TextAlignmentMode.LEFT) }
    var chosenFont by remember {
        mutableStateOf(
            if (defaultFontOption == BundledFontOption.ORIGINAL) BundledFontOption.NOTO_SANS_BENGALI
            else defaultFontOption
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Text") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Enter English or বাংলা text") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("insert_new_text_input")
                )
                Text("Embedded Font", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BundledFontOption.entries.filter { it != BundledFontOption.ORIGINAL }.forEach { opt ->
                        FilterChip(
                            selected = chosenFont == opt,
                            onClick = { chosenFont = opt },
                            label = { Text(opt.displayName) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Size", style = MaterialTheme.typography.labelLarge)
                    Text("${fontSizePt.toInt()} pt", fontFamily = MonoFontFamily)
                }
                Slider(value = fontSizePt, onValueChange = { fontSizePt = it }, valueRange = 8f..42f)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextAlignmentMode.entries.forEach { mode ->
                        FilterChip(
                            selected = alignment == mode,
                            onClick = { alignment = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorTextColorSwatches.forEach { (argb, label) ->
                        ColorSwatchCircle(
                            colorArgb = argb,
                            selected = colorArgb == argb,
                            contentDescription = label,
                            onClick = { colorArgb = argb }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onInsert(text, fontSizePt, colorArgb, alignment, chosenFont) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("confirm_insert_text_button")
            ) {
                Text("Insert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun FontInspectorDialog(
    fonts: List<PdfFontInfo>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.FontDownload, contentDescription = null) },
        title = { Text("Embedded PDF Fonts (${fonts.size})") },
        text = {
            if (fonts.isEmpty()) {
                Text("No fonts detected in this PDF (it may be an image-based / scanned document).")
            } else {
                LazyColumn(
                    modifier = Modifier.height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(fonts) { font ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(font.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "/${font.resourceName} • ${font.fontType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = MonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (font.isEmbedded) "Embedded" else "Not Embedded",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (font.isEmbedded) SuccessGreen else WarningAmber
                                    )
                                    if (font.isSubset) {
                                        Text("• Subset", style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (font.supportsBengali) {
                                        Text("• বাংলা", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun StickyNoteDialog(
    onAddNote: (title: String, body: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("Note") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add PDF Sticky Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Comment") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddNote(title, body) },
                enabled = body.isNotBlank()
            ) { Text("Attach Note") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
