package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.StrikethroughS
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.pdf.BundledFontOption
import com.example.pdf.EditorTool
import com.example.pdf.FontCompatibilityResult
import com.example.pdf.PdfPageRenderer
import com.example.pdf.PdfTextBlock
import com.example.pdf.ShapeType
import com.example.pdf.StrokePoint
import com.example.pdf.TextAlignmentMode
import com.example.ui.components.ColorSwatchCircle
import com.example.ui.components.OverwriteConfirmationDialog
import com.example.ui.components.PdfPageBitmapView
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.ActiveEditorState
import kotlin.math.min
import kotlin.math.roundToInt

private val HighlightSwatches = listOf(
    0xFFFDE047.toInt() to "Yellow",
    0xFF86EFAC.toInt() to "Mint",
    0xFF93C5FD.toInt() to "Sky",
    0xFFFDA4AF.toInt() to "Rose"
)

private val InkSwatches = listOf(
    0xFF2563EB.toInt() to "Blue",
    0xFF0F172A.toInt() to "Black",
    0xFFDC2626.toInt() to "Red",
    0xFF0D9488.toInt() to "Teal",
    0xFF16A34A.toInt() to "Green"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfEditorScreen(
    activeDoc: ActiveEditorState?,
    defaultFontOption: BundledFontOption,
    confirmBeforeOverwrite: Boolean,
    pageRenderer: PdfPageRenderer,
    checkFontCompatibility: suspend (PdfTextBlock, String) -> FontCompatibilityResult,
    onBack: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onSelectTextBlock: (PdfTextBlock?) -> Unit,
    onApplyEditText: (PdfTextBlock, String, Float, Int, TextAlignmentMode, Float, Float, BundledFontOption) -> Unit,
    onDeleteText: (PdfTextBlock) -> Unit,
    onInsertNewText: (String, Float, Float, Float, Int, TextAlignmentMode, BundledFontOption) -> Unit,
    onPlaceSignature: (Float, Float) -> Unit,
    onUpdateSignatureTransform: (Float, Float) -> Unit,
    onOpenSignatureStudio: () -> Unit,
    onPickImageForPage: () -> Unit,
    onApplyHighlight: (Float, Float, Float, Float) -> Unit,
    onApplyUnderlineOrStrike: (Float, Float, Float, Float, Boolean) -> Unit,
    onApplyFreehand: (List<List<StrokePoint>>) -> Unit,
    onApplyShape: (Float, Float, Float, Float) -> Unit,
    onApplyStickyNote: (Float, Float, String, String) -> Unit,
    onSetAnnotationColor: (Int) -> Unit,
    onSetHighlightColor: (Int) -> Unit,
    onSetStrokeWidth: (Float) -> Unit,
    onSetShapeType: (ShapeType) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOverwriteOriginal: () -> Unit,
    onSaveAsPicker: () -> Unit,
    onOpenPages: () -> Unit,
    onOpenOcr: () -> Unit,
    onOpenPrintExport: () -> Unit
) {
    if (activeDoc == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Open a PDF to start editing", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onBack) { Text("Back to Home") }
            }
        }
        return
    }

    var showFontInspector by remember { mutableStateOf(false) }
    var showSaveConfirm by remember { mutableStateOf(false) }
    var pendingInsertPoint by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var pendingNotePoint by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    // Interactive drawing / drag state
    var pagePixelSize by remember { mutableStateOf(IntSize(1, 1)) }
    val liveStrokes = remember(activeDoc.currentPageIndex, activeDoc.activeTool) {
        mutableStateListOf<List<StrokePoint>>()
    }
    var currentStroke by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    var dragStartNorm by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var dragEndNorm by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    val pageInfo = activeDoc.metadata.pages.getOrNull(activeDoc.currentPageIndex)
    val pageAspect = if (pageInfo != null && pageInfo.heightPt > 0f) {
        (pageInfo.widthPt / pageInfo.heightPt).coerceIn(0.45f, 1.8f)
    } else 0.707f
    val pageCount = activeDoc.metadata.pageCount.coerceAtLeast(1)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeDoc.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (activeDoc.hasUnsavedChanges) {
                                Text(" •", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(
                            text = "Page ${activeDoc.currentPageIndex + 1}/$pageCount • ${activeDoc.activeTool.label}",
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
                        onClick = onUndo,
                        enabled = activeDoc.canUndo,
                        modifier = Modifier.testTag("editor_undo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = activeDoc.canRedo,
                        modifier = Modifier.testTag("editor_redo_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { showFontInspector = true },
                        modifier = Modifier.testTag("editor_fonts_button")
                    ) {
                        Icon(Icons.Filled.FontDownload, contentDescription = "Inspect embedded PDF fonts")
                    }
                    IconButton(onClick = onOpenPages) {
                        Icon(Icons.Filled.GridView, contentDescription = "Manage pages")
                    }
                    IconButton(onClick = onOpenPrintExport) {
                        Icon(Icons.Filled.Print, contentDescription = "Print and export")
                    }
                    IconButton(
                        onClick = {
                            if (activeDoc.originalUriString != null && confirmBeforeOverwrite) {
                                showSaveConfirm = true
                            } else if (activeDoc.originalUriString != null) {
                                onOverwriteOriginal()
                            } else {
                                onSaveAsPicker()
                            }
                        },
                        modifier = Modifier.testTag("editor_save_button")
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = "Save PDF",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    // Contextual Annotation / Tool Sub-Bar
                    EditorContextualSubBar(
                        activeDoc = activeDoc,
                        hasLiveDrawing = liveStrokes.isNotEmpty(),
                        onSetHighlightColor = onSetHighlightColor,
                        onSetAnnotationColor = onSetAnnotationColor,
                        onSetStrokeWidth = onSetStrokeWidth,
                        onSetShapeType = onSetShapeType,
                        onClearDrawing = { liveStrokes.clear(); currentStroke = emptyList() },
                        onCommitDrawing = {
                            onApplyFreehand(liveStrokes.toList())
                            liveStrokes.clear()
                        },
                        onOpenSignatureStudio = onOpenSignatureStudio,
                        onUpdateSignatureTransform = onUpdateSignatureTransform
                    )

                    // Main Compact Tool Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EditorToolButton(EditorTool.SELECT, Icons.Filled.TouchApp, activeDoc.activeTool == EditorTool.SELECT) {
                            onSelectTool(EditorTool.SELECT)
                        }
                        EditorToolButton(EditorTool.EDIT_TEXT, Icons.Filled.Title, activeDoc.activeTool == EditorTool.EDIT_TEXT) {
                            onSelectTool(EditorTool.EDIT_TEXT)
                        }
                        EditorToolButton(EditorTool.ADD_TEXT, Icons.Filled.TextFields, activeDoc.activeTool == EditorTool.ADD_TEXT) {
                            onSelectTool(EditorTool.ADD_TEXT)
                        }
                        EditorToolButton(EditorTool.SIGNATURE, Icons.Filled.Draw, activeDoc.activeTool == EditorTool.SIGNATURE) {
                            onSelectTool(EditorTool.SIGNATURE)
                            if (activeDoc.pendingSignature == null) onOpenSignatureStudio()
                        }
                        EditorToolButton(EditorTool.HIGHLIGHT, Icons.Filled.BorderColor, activeDoc.activeTool == EditorTool.HIGHLIGHT) {
                            onSelectTool(EditorTool.HIGHLIGHT)
                        }
                        EditorToolButton(EditorTool.UNDERLINE, Icons.Filled.FormatUnderlined, activeDoc.activeTool == EditorTool.UNDERLINE) {
                            onSelectTool(EditorTool.UNDERLINE)
                        }
                        EditorToolButton(EditorTool.STRIKETHROUGH, Icons.Filled.StrikethroughS, activeDoc.activeTool == EditorTool.STRIKETHROUGH) {
                            onSelectTool(EditorTool.STRIKETHROUGH)
                        }
                        EditorToolButton(EditorTool.DRAW, Icons.Filled.Brush, activeDoc.activeTool == EditorTool.DRAW) {
                            onSelectTool(EditorTool.DRAW)
                        }
                        EditorToolButton(EditorTool.SHAPES, Icons.Filled.Category, activeDoc.activeTool == EditorTool.SHAPES) {
                            onSelectTool(EditorTool.SHAPES)
                        }
                        EditorToolButton(EditorTool.NOTE, Icons.AutoMirrored.Filled.StickyNote2, activeDoc.activeTool == EditorTool.NOTE) {
                            onSelectTool(EditorTool.NOTE)
                        }
                        EditorToolButton(EditorTool.IMAGE, Icons.Filled.Image, activeDoc.activeTool == EditorTool.IMAGE) {
                            onSelectTool(EditorTool.IMAGE)
                            onPickImageForPage()
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .testTag("pdf_editor_screen")
        ) {
            // Scanned PDF Distinction Banner
            AnimatedVisibility(visible = pageInfo?.isLikelyScanned == true) {
                Surface(
                    color = WarningAmber.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.DocumentScanner, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Scanned / image page detected — use Offline OCR to extract text.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = onOpenOcr) { Text("Run OCR") }
                    }
                }
            }

            // Helpful single-line mode hint bar + page navigation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hint = when (activeDoc.activeTool) {
                    EditorTool.SELECT, EditorTool.EDIT_TEXT -> "Tap any highlighted text block to edit or delete"
                    EditorTool.ADD_TEXT -> "Tap anywhere on the page to insert text"
                    EditorTool.SIGNATURE -> if (activeDoc.pendingSignature != null) "Tap page to place '${activeDoc.pendingSignature.signatureName}'" else "Choose or draw a signature"
                    EditorTool.HIGHLIGHT -> "Drag across text to highlight"
                    EditorTool.UNDERLINE -> "Drag across text to underline"
                    EditorTool.STRIKETHROUGH -> "Drag across text to strikethrough"
                    EditorTool.DRAW -> "Draw with finger, then tap Apply"
                    EditorTool.SHAPES -> "Drag to place ${activeDoc.selectedShape.label}"
                    EditorTool.NOTE -> "Tap page to attach a sticky note"
                    EditorTool.IMAGE -> "Pick an image to embed on this page"
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (pageCount > 1) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { onSelectPage(activeDoc.currentPageIndex - 1) },
                            enabled = activeDoc.currentPageIndex > 0,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                        }
                        Text(
                            text = "${activeDoc.currentPageIndex + 1}/$pageCount",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily
                        )
                        IconButton(
                            onClick = { onSelectPage(activeDoc.currentPageIndex + 1) },
                            enabled = activeDoc.currentPageIndex < pageCount - 1,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                        }
                    }
                }
            }

            // Primary Focus: Interactive PDF Page Canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(pageAspect)
                        .onSizeChanged { pagePixelSize = it },
                    shape = RoundedCornerShape(4.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeDoc.activeTool, activeDoc.pendingSignature, activeDoc.currentPageIndex) {
                                when (activeDoc.activeTool) {
                                    EditorTool.ADD_TEXT -> {
                                        detectTapGestures { pos ->
                                            val xNorm = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.04f, 0.92f)
                                            val yNorm = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.94f)
                                            pendingInsertPoint = xNorm to yNorm
                                        }
                                    }
                                    EditorTool.NOTE -> {
                                        detectTapGestures { pos ->
                                            val xNorm = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.04f, 0.92f)
                                            val yNorm = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.05f, 0.94f)
                                            pendingNotePoint = xNorm to yNorm
                                        }
                                    }
                                    EditorTool.SIGNATURE -> {
                                        detectTapGestures { pos ->
                                            if (activeDoc.pendingSignature != null) {
                                                val xNorm = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                                val yNorm = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                                onPlaceSignature(xNorm, yNorm)
                                            } else {
                                                onOpenSignatureStudio()
                                            }
                                        }
                                    }
                                    EditorTool.DRAW -> {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val pt = StrokePoint(
                                                    (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                                    (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                )
                                                currentStroke = listOf(pt)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val pt = StrokePoint(
                                                    (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                                                    (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                )
                                                currentStroke = currentStroke + pt
                                            },
                                            onDragEnd = {
                                                if (currentStroke.size >= 2) {
                                                    liveStrokes.add(currentStroke)
                                                }
                                                currentStroke = emptyList()
                                            }
                                        )
                                    }
                                    EditorTool.HIGHLIGHT, EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH, EditorTool.SHAPES -> {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val pt = (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) to
                                                    (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                dragStartNorm = pt
                                                dragEndNorm = pt
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                dragEndNorm = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) to
                                                    (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            },
                                            onDragEnd = {
                                                val s = dragStartNorm
                                                val e = dragEndNorm
                                                if (s != null && e != null) {
                                                    when (activeDoc.activeTool) {
                                                        EditorTool.HIGHLIGHT -> onApplyHighlight(s.first, s.second, e.first, e.second)
                                                        EditorTool.UNDERLINE -> onApplyUnderlineOrStrike(s.first, s.second, e.first, e.second, false)
                                                        EditorTool.STRIKETHROUGH -> onApplyUnderlineOrStrike(s.first, s.second, e.first, e.second, true)
                                                        EditorTool.SHAPES -> onApplyShape(s.first, s.second, e.first, e.second)
                                                        else -> Unit
                                                    }
                                                }
                                                dragStartNorm = null
                                                dragEndNorm = null
                                            }
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                    ) {
                        PdfPageBitmapView(
                            renderer = pageRenderer,
                            filePath = activeDoc.workingFilePath,
                            pageIndex = activeDoc.currentPageIndex,
                            renderVersion = activeDoc.renderVersion,
                            targetWidthPx = 1100,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Interactive real PDF text block overlays in Select / Edit Text modes
                        if (activeDoc.activeTool == EditorTool.SELECT || activeDoc.activeTool == EditorTool.EDIT_TEXT) {
                            val density = LocalDensity.current
                            activeDoc.pageTextBlocks.forEach { block ->
                                val boxLeftPx = (block.leftNormalized * pagePixelSize.width).roundToInt()
                                val boxTopPx = (block.topNormalized * pagePixelSize.height).roundToInt()
                                val boxW = with(density) { (block.widthNormalized * pagePixelSize.width).toDp().coerceAtLeast(24.dp) }
                                val boxH = with(density) { (block.heightNormalized * pagePixelSize.height).toDp().coerceAtLeast(18.dp) }
                                val isEditMode = activeDoc.activeTool == EditorTool.EDIT_TEXT

                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(boxLeftPx, boxTopPx) }
                                        .size(width = boxW, height = boxH)
                                        .background(
                                            if (isEditMode) PrimaryBlue.copy(alpha = 0.09f) else Color.Transparent,
                                            RoundedCornerShape(3.dp)
                                        )
                                        .border(
                                            width = if (isEditMode) 1.dp else 0.5.dp,
                                            color = if (isEditMode) PrimaryBlue.copy(alpha = 0.55f) else PrimaryBlue.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(3.dp)
                                        )
                                        .clickable { onSelectTextBlock(block) }
                                        .testTag("pdf_text_block_${block.id}")
                                )
                            }
                        }

                        // Live Freehand & Drag Annotation Preview Overlay
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val allStrokes = if (currentStroke.isNotEmpty()) liveStrokes + listOf(currentStroke) else liveStrokes
                            allStrokes.forEach { stroke ->
                                if (stroke.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(stroke.first().xNorm * size.width, stroke.first().yNorm * size.height)
                                        for (i in 1 until stroke.size) {
                                            lineTo(stroke[i].xNorm * size.width, stroke[i].yNorm * size.height)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(activeDoc.annotationColorArgb),
                                        style = Stroke(
                                            width = activeDoc.strokeWidthPt * 2f,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                            }

                            val s = dragStartNorm
                            val e = dragEndNorm
                            if (s != null && e != null) {
                                val x1 = s.first * size.width
                                val y1 = s.second * size.height
                                val x2 = e.first * size.width
                                val y2 = e.second * size.height
                                val left = min(x1, x2)
                                val top = min(y1, y2)
                                val rectW = kotlin.math.abs(x2 - x1).coerceAtLeast(8f)
                                val rectH = kotlin.math.abs(y2 - y1).coerceAtLeast(8f)

                                when (activeDoc.activeTool) {
                                    EditorTool.HIGHLIGHT -> {
                                        drawRect(
                                            color = Color(activeDoc.highlightColorArgb).copy(alpha = 0.4f),
                                            topLeft = Offset(left, top),
                                            size = Size(rectW, rectH)
                                        )
                                    }
                                    EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH -> {
                                        val lineY = if (activeDoc.activeTool == EditorTool.STRIKETHROUGH) (y1 + y2) / 2f else maxOf(y1, y2)
                                        drawLine(
                                            color = Color(activeDoc.annotationColorArgb),
                                            start = Offset(left, lineY),
                                            end = Offset(left + rectW, lineY),
                                            strokeWidth = 4f
                                        )
                                    }
                                    EditorTool.SHAPES -> {
                                        val c = Color(activeDoc.annotationColorArgb)
                                        when (activeDoc.selectedShape) {
                                            ShapeType.RECTANGLE -> drawRect(c, Offset(left, top), Size(rectW, rectH), style = Stroke(4f))
                                            ShapeType.OVAL -> drawOval(c, Offset(left, top), Size(rectW, rectH), style = Stroke(4f))
                                            ShapeType.LINE, ShapeType.ARROW -> drawLine(c, Offset(x1, y1), Offset(x2, y2), strokeWidth = 4f)
                                        }
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Active Existing Text Edit Sheet
    activeDoc.selectedTextBlock?.let { block ->
        EditExistingTextSheet(
            block = block,
            checkCompatibility = checkFontCompatibility,
            onApply = { newText, sizePt, color, align, ox, oy, fontOpt ->
                onApplyEditText(block, newText, sizePt, color, align, ox, oy, fontOpt)
            },
            onDeleteText = { onDeleteText(block) },
            onDismiss = { onSelectTextBlock(null) }
        )
    }

    // Insert New Text Dialog
    pendingInsertPoint?.let { (xNorm, yNorm) ->
        InsertNewTextDialog(
            defaultFontOption = defaultFontOption,
            onInsert = { text, sizePt, color, align, fontOpt ->
                onInsertNewText(text, xNorm, yNorm, sizePt, color, align, fontOpt)
                pendingInsertPoint = null
            },
            onDismiss = { pendingInsertPoint = null }
        )
    }

    // Sticky Note Dialog
    pendingNotePoint?.let { (xNorm, yNorm) ->
        StickyNoteDialog(
            onAddNote = { title, body ->
                onApplyStickyNote(xNorm, yNorm, title, body)
                pendingNotePoint = null
            },
            onDismiss = { pendingNotePoint = null }
        )
    }

    if (showFontInspector) {
        FontInspectorDialog(
            fonts = activeDoc.metadata.embeddedFonts,
            onDismiss = { showFontInspector = false }
        )
    }

    if (showSaveConfirm) {
        OverwriteConfirmationDialog(
            fileName = activeDoc.displayName,
            onConfirmOverwrite = {
                showSaveConfirm = false
                onOverwriteOriginal()
            },
            onChooseSaveAs = {
                showSaveConfirm = false
                onSaveAsPicker()
            },
            onDismiss = { showSaveConfirm = false }
        )
    }
}

@Composable
private fun EditorContextualSubBar(
    activeDoc: ActiveEditorState,
    hasLiveDrawing: Boolean,
    onSetHighlightColor: (Int) -> Unit,
    onSetAnnotationColor: (Int) -> Unit,
    onSetStrokeWidth: (Float) -> Unit,
    onSetShapeType: (ShapeType) -> Unit,
    onClearDrawing: () -> Unit,
    onCommitDrawing: () -> Unit,
    onOpenSignatureStudio: () -> Unit,
    onUpdateSignatureTransform: (Float, Float) -> Unit
) {
    when (activeDoc.activeTool) {
        EditorTool.HIGHLIGHT -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Highlight:", style = MaterialTheme.typography.labelLarge)
                HighlightSwatches.forEach { (argb, label) ->
                    ColorSwatchCircle(argb, activeDoc.highlightColorArgb == argb, label) {
                        onSetHighlightColor(argb)
                    }
                }
            }
        }
        EditorTool.DRAW -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InkSwatches.forEach { (argb, label) ->
                    ColorSwatchCircle(argb, activeDoc.annotationColorArgb == argb, label) {
                        onSetAnnotationColor(argb)
                    }
                }
                FilterChip(
                    selected = activeDoc.strokeWidthPt <= 2f,
                    onClick = { onSetStrokeWidth(1.6f) },
                    label = { Text("Thin") }
                )
                FilterChip(
                    selected = activeDoc.strokeWidthPt in 2.1f..4f,
                    onClick = { onSetStrokeWidth(3.0f) },
                    label = { Text("Med") }
                )
                FilterChip(
                    selected = activeDoc.strokeWidthPt > 4f,
                    onClick = { onSetStrokeWidth(5.5f) },
                    label = { Text("Bold") }
                )
                if (hasLiveDrawing) {
                    TextButton(onClick = onClearDrawing) { Text("Clear") }
                    Button(onClick = onCommitDrawing, modifier = Modifier.testTag("commit_drawing_button")) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply")
                    }
                }
            }
        }
        EditorTool.SHAPES -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShapeType.entries.forEach { shape ->
                    FilterChip(
                        selected = activeDoc.selectedShape == shape,
                        onClick = { onSetShapeType(shape) },
                        label = { Text(shape.label) }
                    )
                }
                InkSwatches.take(4).forEach { (argb, label) ->
                    ColorSwatchCircle(argb, activeDoc.annotationColorArgb == argb, label) {
                        onSetAnnotationColor(argb)
                    }
                }
            }
        }
        EditorTool.UNDERLINE, EditorTool.STRIKETHROUGH -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Line Color:", style = MaterialTheme.typography.labelLarge)
                InkSwatches.forEach { (argb, label) ->
                    ColorSwatchCircle(argb, activeDoc.annotationColorArgb == argb, label) {
                        onSetAnnotationColor(argb)
                    }
                }
            }
        }
        EditorTool.SIGNATURE -> {
            val sig = activeDoc.pendingSignature
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sig != null) "Ready: ${sig.signatureName} (Tap page to place)" else "No signature selected",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(onClick = onOpenSignatureStudio) {
                        Text("Signature Studio")
                    }
                }
                if (sig != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Size", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = sig.widthNorm,
                            onValueChange = { onUpdateSignatureTransform(it, sig.rotationDegrees) },
                            valueRange = 0.14f..0.75f,
                            modifier = Modifier.weight(1f)
                        )
                        Text("Rotate ${sig.rotationDegrees.toInt()}°", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = sig.rotationDegrees,
                            onValueChange = { onUpdateSignatureTransform(sig.widthNorm, it) },
                            valueRange = -35f..35f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun EditorToolButton(
    tool: EditorTool,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        modifier = Modifier.testTag("editor_tool_${tool.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tool.label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = tool.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
