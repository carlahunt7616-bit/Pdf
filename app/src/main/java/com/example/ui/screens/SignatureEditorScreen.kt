package com.example.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedSignatureEntity
import com.example.ui.components.ColorSwatchCircle

private val SignatureInkColors = listOf(
    0xFF0F172A.toInt() to "Ink Black",
    0xFF1E3A8A.toInt() to "Executive Navy",
    0xFF2563EB.toInt() to "Royal Blue",
    0xFF0D9488.toInt() to "Teal",
    0xFFB91C1C.toInt() to "Red"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignatureEditorScreen(
    savedSignatures: List<SavedSignatureEntity>,
    hasActiveDocument: Boolean,
    onBack: () -> Unit,
    onSaveDrawnSignature: (
        name: String,
        strokes: List<List<Pair<Float, Float>>>,
        canvasW: Int,
        canvasH: Int,
        inkColorArgb: Int,
        strokeWidthPx: Float,
        placeImmediately: Boolean
    ) -> Unit,
    onImportImageSignature: (removeBackground: Boolean) -> Unit,
    onSelectSignatureToPlace: (SavedSignatureEntity) -> Unit,
    onDeleteSignature: (SavedSignatureEntity) -> Unit
) {
    var signatureName by remember { mutableStateOf("My Signature") }
    var inkColorArgb by remember { mutableIntStateOf(0xFF0F172A.toInt()) }
    var strokeWidthPx by remember { mutableFloatStateOf(8f) }
    var removeBgOnImport by remember { mutableStateOf(true) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Signature Studio") },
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
                .testTag("signature_editor_screen"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = signatureName,
                onValueChange = { signatureName = it },
                label = { Text("Signature Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Drawing Canvas with Transparency Checkerboard
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activeStroke = listOf(start.x to start.y)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStroke = activeStroke + (change.position.x to change.position.y)
                                    },
                                    onDragEnd = {
                                        if (activeStroke.isNotEmpty()) {
                                            strokes.add(activeStroke)
                                            activeStroke = emptyList()
                                        }
                                    }
                                )
                            }
                            .testTag("signature_draw_canvas")
                    ) {
                        // Subtle transparent background checkerboard
                        val cell = 24f
                        val cols = (size.width / cell).toInt() + 1
                        val rows = (size.height / cell).toInt() + 1
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                drawRect(
                                    color = if ((r + c) % 2 == 0) Color(0xFFFFFFFF) else Color(0xFFF1F5F9),
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell, cell)
                                )
                            }
                        }
                        // Baseline guide
                        drawLine(
                            color = Color(0xFFCBD5E1),
                            start = Offset(24f, size.height * 0.78f),
                            end = Offset(size.width - 24f, size.height * 0.78f),
                            strokeWidth = 2f
                        )

                        val all = if (activeStroke.isNotEmpty()) strokes + listOf(activeStroke) else strokes
                        all.forEach { stroke ->
                            if (stroke.size >= 2) {
                                val path = Path().apply {
                                    moveTo(stroke.first().first, stroke.first().second)
                                    for (i in 1 until stroke.size) {
                                        val prev = stroke[i - 1]
                                        val cur = stroke[i]
                                        quadraticTo(prev.first, prev.second, (prev.first + cur.first) / 2f, (prev.second + cur.second) / 2f)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = Color(inkColorArgb),
                                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        IconButton(
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo stroke")
                        }
                        IconButton(
                            onClick = { strokes.clear(); activeStroke = emptyList() },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear signature")
                        }
                    }
                }
            }

            // Ink Color & Thickness
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Ink:", style = MaterialTheme.typography.labelLarge)
                SignatureInkColors.forEach { (argb, label) ->
                    ColorSwatchCircle(argb, inkColorArgb == argb, label) { inkColorArgb = argb }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pen Size", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = strokeWidthPx,
                    onValueChange = { strokeWidthPx = it },
                    valueRange = 3f..16f,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onSaveDrawnSignature(signatureName, strokes.toList(), canvasSize.width, canvasSize.height, inkColorArgb, strokeWidthPx, false)
                        strokes.clear()
                    },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_signature_button")
                ) {
                    Text("Save Only")
                }
                Button(
                    onClick = {
                        onSaveDrawnSignature(signatureName, strokes.toList(), canvasSize.width, canvasSize.height, inkColorArgb, strokeWidthPx, hasActiveDocument)
                        strokes.clear()
                    },
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("save_and_place_signature_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (hasActiveDocument) "Save & Place" else "Save Signature")
                }
            }

            // Import PNG / JPG Signature Card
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
                    Text("Import Signature Image (PNG / JPG)", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Auto-remove light paper background",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = removeBgOnImport, onCheckedChange = { removeBgOnImport = it })
                    }
                    OutlinedButton(
                        onClick = { onImportImageSignature(removeBgOnImport) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_signature_image_button")
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick Signature Photo (Zero Permission)")
                    }
                }
            }

            // Saved Reusable Signatures Gallery
            Text(
                text = "Saved Signatures (${savedSignatures.size})",
                style = MaterialTheme.typography.titleMedium
            )
            if (savedSignatures.isEmpty()) {
                Text(
                    text = "Saved transparent-background signatures appear here for 1-tap reuse on any PDF.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(savedSignatures, key = { it.id }) { sig ->
                        val bmp = remember(sig.pngFilePath) {
                            runCatching { BitmapFactory.decodeFile(sig.pngFilePath) }.getOrNull()
                        }
                        Card(
                            modifier = Modifier
                                .width(170.dp)
                                .clickable { onSelectSignatureToPlace(sig) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(68.dp)
                                        .background(Color(0xFFF8FAFC), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = sig.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sig.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onDeleteSignature(sig) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete signature", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
