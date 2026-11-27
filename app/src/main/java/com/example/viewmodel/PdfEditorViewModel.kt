package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PdfEditorApplication
import com.example.data.local.RecentDocumentEntity
import com.example.data.local.SavedSignatureEntity
import com.example.data.preferences.AppSettings
import com.example.data.preferences.CompressionPreset
import com.example.data.preferences.ThemeMode
import com.example.pdf.BundledFontOption
import com.example.pdf.CompressionResult
import com.example.pdf.EditorTool
import com.example.pdf.FontCompatibilityResult
import com.example.pdf.OcrPackStatus
import com.example.pdf.OcrPageResult
import com.example.pdf.PageNumberPosition
import com.example.pdf.PdfDocumentMetadata
import com.example.pdf.PdfTextBlock
import com.example.pdf.SearchMatch
import com.example.pdf.ShapeType
import com.example.pdf.StrokePoint
import com.example.pdf.TextAlignmentMode
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PendingPasswordRequest(
    val sourceFile: File,
    val displayName: String,
    val originalUriString: String?,
    val wrongPasswordError: Boolean = false
)

data class PendingSignaturePlacement(
    val signatureName: String,
    val pngFilePath: String,
    val widthNorm: Float = 0.34f,
    val rotationDegrees: Float = 0f
)

data class ActiveEditorState(
    val recentDocId: Long = 0L,
    val workingFilePath: String,
    val originalUriString: String?,
    val displayName: String,
    val password: String? = null,
    val metadata: PdfDocumentMetadata,
    val currentPageIndex: Int = 0,
    val renderVersion: Long = System.currentTimeMillis(),
    val pageTextBlocks: List<PdfTextBlock> = emptyList(),
    val selectedTextBlock: PdfTextBlock? = null,
    val activeTool: EditorTool = EditorTool.SELECT,
    val annotationColorArgb: Int = 0xFF2563EB.toInt(),
    val highlightColorArgb: Int = 0xFFFDE047.toInt(),
    val strokeWidthPt: Float = 2.8f,
    val selectedShape: ShapeType = ShapeType.RECTANGLE,
    val pendingSignature: PendingSignaturePlacement? = null,
    val searchQuery: String = "",
    val searchMatches: List<SearchMatch> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hasUnsavedChanges: Boolean = false
)

data class MainUiState(
    val activeDoc: ActiveEditorState? = null,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val snackbarMessage: String? = null,
    val passwordRequest: PendingPasswordRequest? = null,
    val workspaceFiles: List<File> = emptyList(),
    val ocrPackStatus: OcrPackStatus? = null,
    val lastOcrResult: OcrPageResult? = null,
    val lastCompressionResult: CompressionResult? = null
)

class PdfEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PdfEditorApplication
    private val repository = app.pdfRepository
    private val settingsRepo = app.settingsRepository
    private val fontEngine = app.fontEngine
    private val textEngine = app.textContentEngine
    private val annotationEngine = app.annotationEngine
    private val toolsEngine = app.documentToolsEngine
    val pageRenderer = app.pageRenderer
    private val ocrEngine = app.ocrEngine

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val recentDocuments: StateFlow<List<RecentDocumentEntity>> = repository.recentDocuments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSignatures: StateFlow<List<SavedSignatureEntity>> = repository.savedSignatures
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val undoStack = ArrayDeque<File>()
    private val redoStack = ArrayDeque<File>()
    private val maxHistorySteps = 15

    init {
        refreshWorkspaceFiles()
        refreshOcrPackStatus()
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun refreshWorkspaceFiles() {
        viewModelScope.launch {
            val files = repository.listWorkspacePdfFiles()
            _uiState.update { it.copy(workspaceFiles = files) }
        }
    }

    fun openPdfFromUri(uri: Uri, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            setBusy("Opening PDF document…")
            try {
                val displayName = repository.resolveDisplayName(uri)
                val importedFile = repository.importUriToWorkspace(uri)
                openLocalPdfInternal(importedFile, displayName, uri.toString(), null, onOpened)
            } catch (e: Exception) {
                finishBusy("Could not open PDF: ${e.message ?: "Unsupported file"}")
            }
        }
    }

    fun openRecentDocument(entity: RecentDocumentEntity, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            setBusy("Loading ${entity.displayName}…")
            try {
                val file = when {
                    entity.hasAutosaveDraft && !entity.autosavePath.isNullOrBlank() && File(entity.autosavePath).exists() ->
                        File(entity.autosavePath)
                    File(entity.localFilePath).exists() ->
                        File(entity.localFilePath)
                    !entity.originalUriString.isNullOrBlank() ->
                        repository.importUriToWorkspace(Uri.parse(entity.originalUriString))
                    else -> throw IllegalStateException("File is no longer available on device.")
                }
                openLocalPdfInternal(file, entity.displayName, entity.originalUriString, null, onOpened)
            } catch (e: Exception) {
                finishBusy("Unable to reopen document: ${e.message}")
            }
        }
    }

    fun openWorkspaceFile(file: File, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            setBusy("Opening ${file.name}…")
            try {
                openLocalPdfInternal(file, file.name, null, null, onOpened)
            } catch (e: Exception) {
                finishBusy("Unable to open file: ${e.message}")
            }
        }
    }

    fun submitPasswordAndOpen(password: String, onOpened: () -> Unit = {}) {
        val req = _uiState.value.passwordRequest ?: return
        viewModelScope.launch {
            setBusy("Unlocking encrypted PDF…")
            try {
                val unlockedFile = File(repository.workspaceDir, "unlocked_${System.currentTimeMillis()}_${req.sourceFile.name}")
                withContext(Dispatchers.IO) {
                    toolsEngine.decryptToWorkingCopy(req.sourceFile, password, unlockedFile)
                }
                _uiState.update { it.copy(passwordRequest = null) }
                openLocalPdfInternal(unlockedFile, req.displayName, req.originalUriString, null, onOpened, wasEncrypted = true)
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        passwordRequest = req.copy(wrongPasswordError = true)
                    )
                }
            }
        }
    }

    fun dismissPasswordPrompt() {
        _uiState.update { it.copy(passwordRequest = null) }
    }

    fun createAndOpenSamplePdf(onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            setBusy("Creating English & Bengali sample PDF…")
            try {
                val sampleFile = File(repository.workspaceDir, "Sample_Bilingual_Brief.pdf")
                withContext(Dispatchers.IO) {
                    toolsEngine.createBilingualSamplePdf(sampleFile)
                }
                openLocalPdfInternal(sampleFile, "Sample_Bilingual_Brief.pdf", null, null, onOpened)
            } catch (e: Exception) {
                finishBusy("Failed to create sample PDF: ${e.message}")
            }
        }
    }

    private suspend fun openLocalPdfInternal(
        file: File,
        displayName: String,
        originalUriString: String?,
        password: String?,
        onOpened: () -> Unit,
        wasEncrypted: Boolean = false
    ) {
        val needsPassword = withContext(Dispatchers.IO) { toolsEngine.isPasswordRequired(file) }
        if (needsPassword && password == null) {
            _uiState.update {
                it.copy(
                    isBusy = false,
                    passwordRequest = PendingPasswordRequest(file, displayName, originalUriString)
                )
            }
            return
        }

        val workingCopy = File(repository.workspaceDir, "active_${System.currentTimeMillis()}.pdf")
        withContext(Dispatchers.IO) { file.copyTo(workingCopy, overwrite = true) }

        val metadata = withContext(Dispatchers.IO) {
            toolsEngine.inspectDocument(workingCopy, displayName, originalUriString, password, wasEncrypted)
        }
        val firstPageBlocks = withContext(Dispatchers.IO) {
            PDDocument.load(workingCopy, password ?: "").use { doc ->
                textEngine.extractTextBlocksOnPage(doc, 0)
            }
        }
        val version = System.currentTimeMillis()
        pageRenderer.openDocument(workingCopy, version)
        clearHistory()
        val recentEntity = repository.recordRecentDocument(
            displayName = displayName,
            originalUriString = originalUriString,
            localFilePath = workingCopy.absolutePath,
            pageCount = metadata.pageCount,
            isEncrypted = wasEncrypted
        )
        refreshWorkspaceFiles()

        _uiState.update {
            it.copy(
                isBusy = false,
                busyMessage = "",
                lastOcrResult = null,
                lastCompressionResult = null,
                activeDoc = ActiveEditorState(
                    recentDocId = recentEntity.id,
                    workingFilePath = workingCopy.absolutePath,
                    originalUriString = originalUriString,
                    displayName = displayName,
                    password = password,
                    metadata = metadata,
                    currentPageIndex = 0,
                    renderVersion = version,
                    pageTextBlocks = firstPageBlocks
                )
            )
        }
        onOpened()
    }

    fun selectPage(pageIndex: Int) {
        val active = _uiState.value.activeDoc ?: return
        val clamped = pageIndex.coerceIn(0, (active.metadata.pageCount - 1).coerceAtLeast(0))
        if (clamped == active.currentPageIndex) return
        _uiState.update {
            it.copy(
                activeDoc = active.copy(
                    currentPageIndex = clamped,
                    selectedTextBlock = null,
                    pageTextBlocks = emptyList()
                )
            )
        }
        loadTextBlocksForCurrentPage()
    }

    fun loadTextBlocksForCurrentPage() {
        val active = _uiState.value.activeDoc ?: return
        val pageIndex = active.currentPageIndex
        viewModelScope.launch(Dispatchers.IO) {
            val blocks = runCatching {
                PDDocument.load(File(active.workingFilePath), active.password ?: "").use { doc ->
                    textEngine.extractTextBlocksOnPage(doc, pageIndex)
                }
            }.getOrDefault(emptyList())
            _uiState.update { state ->
                val cur = state.activeDoc
                if (cur != null && cur.currentPageIndex == pageIndex) {
                    state.copy(activeDoc = cur.copy(pageTextBlocks = blocks))
                } else state
            }
        }
    }

    fun setActiveTool(tool: EditorTool) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(activeTool = tool, selectedTextBlock = null))
            } ?: state
        }
    }

    fun selectTextBlock(block: PdfTextBlock?) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(selectedTextBlock = block))
            } ?: state
        }
    }

    fun setAnnotationColor(colorArgb: Int) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(annotationColorArgb = colorArgb))
            } ?: state
        }
    }

    fun setHighlightColor(colorArgb: Int) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(highlightColorArgb = colorArgb))
            } ?: state
        }
    }

    fun setStrokeWidth(widthPt: Float) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(strokeWidthPt = widthPt))
            } ?: state
        }
    }

    fun setSelectedShape(shape: ShapeType) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(selectedShape = shape))
            } ?: state
        }
    }

    fun prepareSignaturePlacement(signature: SavedSignatureEntity) {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(
                    activeDoc = doc.copy(
                        activeTool = EditorTool.SIGNATURE,
                        pendingSignature = PendingSignaturePlacement(
                            signatureName = signature.name,
                            pngFilePath = signature.pngFilePath
                        )
                    )
                )
            } ?: state
        }
    }

    fun updatePendingSignatureTransform(widthNorm: Float, rotationDegrees: Float) {
        _uiState.update { state ->
            val doc = state.activeDoc ?: return@update state
            val sig = doc.pendingSignature ?: return@update state
            state.copy(
                activeDoc = doc.copy(
                    pendingSignature = sig.copy(
                        widthNorm = widthNorm.coerceIn(0.12f, 0.85f),
                        rotationDegrees = rotationDegrees.coerceIn(-45f, 45f)
                    )
                )
            )
        }
    }

    fun cancelPendingSignature() {
        _uiState.update { state ->
            state.activeDoc?.let { doc ->
                state.copy(activeDoc = doc.copy(pendingSignature = null))
            } ?: state
        }
    }

    /**
     * Checks whether the original embedded font in the PDF supports every character of newText.
     * Never silently substitutes fonts!
     */
    suspend fun checkOriginalFontCompatibility(block: PdfTextBlock, newText: String): FontCompatibilityResult {
        val active = _uiState.value.activeDoc ?: return FontCompatibilityResult.MissingGlyphs(
            block.fontDisplayName,
            block.isOriginalFontSubset,
            emptyList(),
            fontEngine.containsBengaliScript(newText)
        )
        return withContext(Dispatchers.IO) {
            runCatching {
                PDDocument.load(File(active.workingFilePath), active.password ?: "").use { doc ->
                    val page = doc.getPage(block.pageIndex)
                    val originalFont = fontEngine.findFontResourceOnPage(page, block.fontResourceName)
                    fontEngine.checkOriginalFontCompatibility(originalFont, newText)
                }
            }.getOrElse {
                FontCompatibilityResult.MissingGlyphs(
                    block.fontDisplayName,
                    block.isOriginalFontSubset,
                    emptyList(),
                    fontEngine.containsBengaliScript(newText)
                )
            }
        }
    }

    fun applyEditExistingText(
        originalBlock: PdfTextBlock,
        newText: String,
        fontSizePt: Float,
        colorArgb: Int,
        alignment: TextAlignmentMode,
        offsetXPt: Float,
        offsetYPt: Float,
        fontOption: BundledFontOption
    ) {
        mutateActivePdf("Updating PDF text stream…") { workingFile, active ->
            textEngine.editExistingTextBlock(
                pdfFile = workingFile,
                password = active.password,
                originalBlock = originalBlock,
                newText = newText,
                newFontSizePt = fontSizePt,
                newColorArgb = colorArgb,
                newAlignment = alignment,
                newXPt = (originalBlock.xPt + offsetXPt).coerceAtLeast(8f),
                newBaselineYPt = (originalBlock.baselineYPt + offsetYPt).coerceAtLeast(12f),
                chosenFontOption = fontOption
            )
            "Text updated in PDF stream"
        }
    }

    fun deleteExistingText(block: PdfTextBlock) {
        mutateActivePdf("Removing text from content stream…") { workingFile, active ->
            val removed = textEngine.deleteTextBlockFromStream(workingFile, active.password, block)
            if (removed) "Text removed from PDF content stream"
            else "Could not isolate this text operator in the stream"
        }
    }

    fun applyInsertNewText(
        text: String,
        xNorm: Float,
        yNormFromTop: Float,
        fontSizePt: Float,
        colorArgb: Int,
        alignment: TextAlignmentMode,
        fontOption: BundledFontOption
    ) {
        if (text.isBlank()) return
        mutateActivePdf("Inserting text…") { workingFile, active ->
            textEngine.insertNewText(
                pdfFile = workingFile,
                password = active.password,
                pageIndex = active.currentPageIndex,
                text = text,
                xNorm = xNorm,
                yNormFromTop = yNormFromTop,
                fontSizePt = fontSizePt,
                colorArgb = colorArgb,
                alignment = alignment,
                chosenFontOption = fontOption
            )
            "Text added to page ${active.currentPageIndex + 1}"
        }
    }

    fun placePendingSignature(centerXNorm: Float, centerYNormFromTop: Float) {
        val active = _uiState.value.activeDoc ?: return
        val sig = active.pendingSignature ?: return
        mutateActivePdf("Placing signature…") { workingFile, docState ->
            val bmp = BitmapFactory.decodeFile(sig.pngFilePath)
                ?: throw IllegalStateException("Signature image not found.")
            try {
                annotationEngine.placeSignatureOrImageOnPage(
                    pdfFile = workingFile,
                    password = docState.password,
                    pageIndex = docState.currentPageIndex,
                    bitmap = bmp,
                    centerXNorm = centerXNorm,
                    centerYNormFromTop = centerYNormFromTop,
                    widthNorm = sig.widthNorm,
                    rotationDegrees = sig.rotationDegrees
                )
            } finally {
                bmp.recycle()
            }
            "Signature placed on page ${docState.currentPageIndex + 1}"
        }
    }

    fun applyImageToCurrentPage(uri: Uri, centerXNorm: Float = 0.5f, centerYNorm: Float = 0.5f) {
        mutateActivePdf("Embedding image into PDF…") { workingFile, docState ->
            val bmp = app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: throw IllegalStateException("Unable to read selected image.")
            try {
                annotationEngine.placeSignatureOrImageOnPage(
                    pdfFile = workingFile,
                    password = docState.password,
                    pageIndex = docState.currentPageIndex,
                    bitmap = bmp,
                    centerXNorm = centerXNorm,
                    centerYNormFromTop = centerYNorm,
                    widthNorm = 0.48f,
                    rotationDegrees = 0f
                )
            } finally {
                bmp.recycle()
            }
            "Image added to page ${docState.currentPageIndex + 1}"
        }
    }

    fun applyHighlight(left: Float, top: Float, right: Float, bottom: Float) {
        mutateActivePdf("Adding highlight…") { workingFile, active ->
            annotationEngine.addHighlight(
                workingFile, active.password, active.currentPageIndex,
                left, top, right, bottom, active.highlightColorArgb
            )
            "Highlight added"
        }
    }

    fun applyUnderlineOrStrike(left: Float, top: Float, right: Float, bottom: Float, isStrike: Boolean) {
        mutateActivePdf(if (isStrike) "Adding strikethrough…" else "Adding underline…") { workingFile, active ->
            annotationEngine.addUnderlineOrStrikethrough(
                workingFile, active.password, active.currentPageIndex,
                left, top, right, bottom, isStrike, active.annotationColorArgb
            )
            if (isStrike) "Strikethrough added" else "Underline added"
        }
    }

    fun applyFreehandDrawing(strokes: List<List<StrokePoint>>) {
        if (strokes.isEmpty()) return
        mutateActivePdf("Saving drawing…") { workingFile, active ->
            annotationEngine.addFreehandDrawing(
                workingFile, active.password, active.currentPageIndex,
                strokes, active.annotationColorArgb, active.strokeWidthPt
            )
            "Freehand drawing saved"
        }
    }

    fun applyShape(startX: Float, startY: Float, endX: Float, endY: Float) {
        mutateActivePdf("Adding shape…") { workingFile, active ->
            annotationEngine.addShape(
                workingFile, active.password, active.currentPageIndex,
                active.selectedShape, startX, startY, endX, endY,
                active.annotationColorArgb, active.strokeWidthPt
            )
            "${active.selectedShape.label} added"
        }
    }

    fun applyStickyNote(xNorm: Float, yNorm: Float, title: String, content: String) {
        if (content.isBlank()) return
        mutateActivePdf("Adding note…") { workingFile, active ->
            annotationEngine.addStickyNote(
                workingFile, active.password, active.currentPageIndex,
                xNorm, yNorm, title, content
            )
            "Sticky note attached"
        }
    }

    // Page Management
    fun rotatePage(pageIndex: Int, deltaDegrees: Int = 90) {
        mutateActivePdf("Rotating page ${pageIndex + 1}…") { workingFile, active ->
            toolsEngine.rotatePage(workingFile, active.password, pageIndex, deltaDegrees)
            "Page ${pageIndex + 1} rotated"
        }
    }

    fun deletePages(indices: Set<Int>) {
        mutateActivePdf("Deleting selected pages…") { workingFile, active ->
            toolsEngine.deletePages(workingFile, active.password, indices)
            "Deleted ${indices.size} page(s)"
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val active = _uiState.value.activeDoc ?: return
        val total = active.metadata.pageCount
        if (fromIndex !in 0 until total || toIndex !in 0 until total || fromIndex == toIndex) return
        val order = (0 until total).toMutableList()
        val moved = order.removeAt(fromIndex)
        order.add(toIndex, moved)
        mutateActivePdf("Reordering pages…") { workingFile, docState ->
            toolsEngine.reorderPages(workingFile, docState.password, order)
            "Moved page ${fromIndex + 1} to position ${toIndex + 1}"
        }
    }

    fun addPageNumbers(position: PageNumberPosition, formatTemplate: String) {
        mutateActivePdf("Adding page numbers…") { workingFile, active ->
            toolsEngine.addPageNumbers(workingFile, active.password, position, 10f, formatTemplate)
            "Page numbers applied to all pages"
        }
    }

    fun addWatermark(text: String, opacity: Float, colorArgb: Int) {
        mutateActivePdf("Adding watermark…") { workingFile, active ->
            toolsEngine.addTextWatermark(workingFile, active.password, text, 44f, opacity, colorArgb)
            "Watermark applied to all pages"
        }
    }

    // Undo / Redo
    fun undo() {
        val active = _uiState.value.activeDoc ?: return
        if (undoStack.isEmpty()) return
        viewModelScope.launch {
            setBusy("Undoing change…")
            try {
                val workingFile = File(active.workingFilePath)
                val redoCopy = createSnapshotFile("redo")
                withContext(Dispatchers.IO) {
                    workingFile.copyTo(redoCopy, overwrite = true)
                    val prev = undoStack.removeLast()
                    prev.copyTo(workingFile, overwrite = true)
                    prev.delete()
                }
                redoStack.addLast(redoCopy)
                refreshAfterMutation(workingFile, active, "Undid last edit")
            } catch (e: Exception) {
                finishBusy("Undo failed: ${e.message}")
            }
        }
    }

    fun redo() {
        val active = _uiState.value.activeDoc ?: return
        if (redoStack.isEmpty()) return
        viewModelScope.launch {
            setBusy("Redoing change…")
            try {
                val workingFile = File(active.workingFilePath)
                val undoCopy = createSnapshotFile("undo")
                withContext(Dispatchers.IO) {
                    workingFile.copyTo(undoCopy, overwrite = true)
                    val next = redoStack.removeLast()
                    next.copyTo(workingFile, overwrite = true)
                    next.delete()
                }
                undoStack.addLast(undoCopy)
                refreshAfterMutation(workingFile, active, "Redid edit")
            } catch (e: Exception) {
                finishBusy("Redo failed: ${e.message}")
            }
        }
    }

    // Saving & Exporting
    fun saveOverwriteOriginal() {
        val active = _uiState.value.activeDoc ?: return
        val origUri = active.originalUriString?.let { Uri.parse(it) }
        viewModelScope.launch {
            setBusy("Saving PDF…")
            try {
                val workingFile = File(active.workingFilePath)
                if (origUri != null) {
                    repository.writeFileToUri(workingFile, origUri)
                }
                repository.clearAutosaveDraft(active.recentDocId)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = "Saved successfully",
                        activeDoc = active.copy(hasUnsavedChanges = false)
                    )
                }
            } catch (e: Exception) {
                finishBusy("Cannot overwrite original location (${e.message}). Use Save As to pick a destination.")
            }
        }
    }

    fun saveAsToUri(targetUri: Uri) {
        val active = _uiState.value.activeDoc ?: return
        viewModelScope.launch {
            setBusy("Saving PDF copy…")
            try {
                val workingFile = File(active.workingFilePath)
                repository.writeFileToUri(workingFile, targetUri)
                repository.clearAutosaveDraft(active.recentDocId)
                val newName = repository.resolveDisplayName(targetUri)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackbarMessage = "Saved as $newName",
                        activeDoc = active.copy(hasUnsavedChanges = false)
                    )
                }
            } catch (e: Exception) {
                finishBusy("Save As failed: ${e.message}")
            }
        }
    }

    fun exportPasswordProtectedToUri(targetUri: Uri, newPassword: String) {
        val active = _uiState.value.activeDoc ?: return
        if (newPassword.length < 3) {
            showMessage("Enter a password with at least 3 characters.")
            return
        }
        viewModelScope.launch {
            setBusy("Encrypting and exporting PDF…")
            try {
                val tempLocked = File(repository.exportsDir, "protected_${System.currentTimeMillis()}.pdf")
                withContext(Dispatchers.IO) {
                    toolsEngine.exportWithPassword(File(active.workingFilePath), active.password, newPassword, tempLocked)
                }
                repository.writeFileToUri(tempLocked, targetUri)
                tempLocked.delete()
                finishBusy("Password-protected PDF exported")
            } catch (e: Exception) {
                finishBusy("Encryption export failed: ${e.message}")
            }
        }
    }

    // Search
    fun searchDocument(query: String) {
        val active = _uiState.value.activeDoc ?: return
        _uiState.update { it.copy(activeDoc = active.copy(searchQuery = query)) }
        if (query.isBlank()) {
            _uiState.update { it.copy(activeDoc = it.activeDoc?.copy(searchMatches = emptyList())) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val matches = runCatching {
                textEngine.searchDocument(File(active.workingFilePath), active.password, query)
            }.getOrDefault(emptyList())
            _uiState.update { state ->
                state.activeDoc?.let { cur ->
                    state.copy(activeDoc = cur.copy(searchMatches = matches))
                } ?: state
            }
        }
    }

    // Document Tools (Merge, Split, Compress, Image-to-PDF)
    fun mergePdfs(uris: List<Uri>, outputName: String, onMerged: () -> Unit) {
        viewModelScope.launch {
            setBusy("Merging ${uris.size} PDF files…")
            try {
                val localInputs = uris.map { repository.importUriToWorkspace(it) }
                val safeName = (outputName.ifBlank { "Merged_Document" }).removeSuffix(".pdf") + ".pdf"
                val outFile = File(repository.workspaceDir, safeName)
                withContext(Dispatchers.IO) {
                    toolsEngine.mergePdfs(localInputs, outFile)
                }
                openLocalPdfInternal(outFile, safeName, null, null, onMerged)
                showMessage("Merged ${uris.size} PDFs into $safeName")
            } catch (e: Exception) {
                finishBusy("Merge failed: ${e.message}")
            }
        }
    }

    fun splitCurrentPdf(rangeSpec: String, selectedZeroBased: Set<Int>, outputName: String, onSplitDone: () -> Unit) {
        val active = _uiState.value.activeDoc ?: return
        viewModelScope.launch {
            setBusy("Extracting selected pages…")
            try {
                val pages = if (rangeSpec.isNotBlank()) {
                    toolsEngine.parsePageRanges(rangeSpec, active.metadata.pageCount)
                } else {
                    selectedZeroBased.sorted()
                }
                require(pages.isNotEmpty()) { "Select at least one page or enter a valid range like 1-2." }
                val safeName = (outputName.ifBlank { "Extracted_Pages" }).removeSuffix(".pdf") + ".pdf"
                val outFile = File(repository.workspaceDir, safeName)
                withContext(Dispatchers.IO) {
                    toolsEngine.splitOrExtractPages(File(active.workingFilePath), active.password, pages, outFile)
                }
                openLocalPdfInternal(outFile, safeName, null, null, onSplitDone)
                showMessage("Extracted ${pages.size} page(s) to $safeName")
            } catch (e: Exception) {
                finishBusy("Split failed: ${e.message}")
            }
        }
    }

    fun compressCurrentPdf(preset: CompressionPreset) {
        val active = _uiState.value.activeDoc ?: return
        viewModelScope.launch {
            setBusy("Compressing PDF (${preset.label})…")
            try {
                val outFile = File(repository.workspaceDir, "Compressed_${active.displayName}")
                val result = withContext(Dispatchers.IO) {
                    toolsEngine.compressPdf(File(active.workingFilePath), active.password, preset, outFile)
                }
                refreshWorkspaceFiles()
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        lastCompressionResult = result,
                        snackbarMessage = "Compressed (${result.savedPercent}% smaller)"
                    )
                }
            } catch (e: Exception) {
                finishBusy("Compression failed: ${e.message}")
            }
        }
    }

    fun convertImagesToPdf(imageUris: List<Uri>, outputName: String, onCreated: () -> Unit) {
        if (imageUris.isEmpty()) return
        viewModelScope.launch {
            setBusy("Converting ${imageUris.size} image(s) to PDF…")
            try {
                val safeName = (outputName.ifBlank { "Images_Document" }).removeSuffix(".pdf") + ".pdf"
                val outFile = File(repository.workspaceDir, safeName)
                withContext(Dispatchers.IO) {
                    toolsEngine.imagesToPdf(imageUris, outFile)
                }
                openLocalPdfInternal(outFile, safeName, null, null, onCreated)
                showMessage("Created $safeName from ${imageUris.size} image(s)")
            } catch (e: Exception) {
                finishBusy("Image to PDF failed: ${e.message}")
            }
        }
    }

    // Signatures
    fun saveDrawnSignature(
        name: String,
        strokes: List<List<Pair<Float, Float>>>,
        canvasW: Int,
        canvasH: Int,
        inkColorArgb: Int,
        strokeWidthPx: Float,
        onSaved: (SavedSignatureEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            setBusy("Saving transparent signature…")
            try {
                val bmp = withContext(Dispatchers.IO) {
                    annotationEngine.renderStrokesToTransparentBitmap(strokes, canvasW, canvasH, inkColorArgb, strokeWidthPx)
                } ?: throw IllegalStateException("Draw your signature before saving.")
                val pngFile = File(repository.signaturesDir, "sig_${System.currentTimeMillis()}.png")
                withContext(Dispatchers.IO) {
                    annotationEngine.saveBitmapAsPng(bmp, pngFile)
                }
                val id = repository.saveSignature(name.ifBlank { "My Signature" }, pngFile, bmp.width, bmp.height)
                val entity = SavedSignatureEntity(id, name.ifBlank { "My Signature" }, pngFile.absolutePath, bmp.width, bmp.height)
                bmp.recycle()
                finishBusy("Signature saved locally")
                onSaved(entity)
            } catch (e: Exception) {
                finishBusy("Could not save signature: ${e.message}")
            }
        }
    }

    fun saveImportedSignature(
        name: String,
        imageUri: Uri,
        removeBackground: Boolean,
        onSaved: (SavedSignatureEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            setBusy("Importing signature image…")
            try {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(imageUri)?.use { BitmapFactory.decodeStream(it) }
                } ?: throw IllegalStateException("Cannot decode selected image.")
                val processed = withContext(Dispatchers.IO) {
                    if (removeBackground) annotationEngine.removeLightBackground(raw) else raw
                }
                val pngFile = File(repository.signaturesDir, "sig_img_${System.currentTimeMillis()}.png")
                withContext(Dispatchers.IO) {
                    annotationEngine.saveBitmapAsPng(processed, pngFile)
                }
                val id = repository.saveSignature(name.ifBlank { "Imported Signature" }, pngFile, processed.width, processed.height)
                val entity = SavedSignatureEntity(id, name.ifBlank { "Imported Signature" }, pngFile.absolutePath, processed.width, processed.height)
                if (processed !== raw) processed.recycle()
                raw.recycle()
                finishBusy("Signature imported with transparent background")
                onSaved(entity)
            } catch (e: Exception) {
                finishBusy("Signature import failed: ${e.message}")
            }
        }
    }

    fun deleteSignature(entity: SavedSignatureEntity) {
        viewModelScope.launch {
            repository.deleteSignature(entity)
            showMessage("Signature deleted")
        }
    }

    // Offline OCR
    fun refreshOcrPackStatus() {
        viewModelScope.launch {
            val status = ocrEngine.getPackStatus()
            _uiState.update { it.copy(ocrPackStatus = status) }
        }
    }

    fun importOcrTrainedData(uri: Uri, langCode: String) {
        viewModelScope.launch {
            setBusy("Installing offline $langCode.traineddata…")
            try {
                val status = ocrEngine.importTrainedDataFromUri(uri, langCode)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        ocrPackStatus = status,
                        snackbarMessage = "Offline OCR pack ($langCode) installed"
                    )
                }
            } catch (e: Exception) {
                finishBusy("Failed to import OCR pack: ${e.message}")
            }
        }
    }

    fun runOfflineOcrOnCurrentPage(languageCode: String) {
        val active = _uiState.value.activeDoc ?: return
        viewModelScope.launch {
            setBusy("Running offline OCR ($languageCode) on page ${active.currentPageIndex + 1}…")
            try {
                val pageBmp = pageRenderer.renderPage(
                    file = File(active.workingFilePath),
                    pageIndex = active.currentPageIndex,
                    targetWidthPx = 1650,
                    versionTag = active.renderVersion
                ) ?: throw IllegalStateException("Unable to render page for OCR.")
                val result = ocrEngine.recognizeBitmap(pageBmp, active.currentPageIndex, languageCode)
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        lastOcrResult = result,
                        snackbarMessage = "OCR completed (${result.confidence}% confidence)"
                    )
                }
            } catch (e: Exception) {
                finishBusy(e.message ?: "Offline OCR failed")
            }
        }
    }

    // Recents & Settings
    fun toggleRecentPinned(entity: RecentDocumentEntity) {
        viewModelScope.launch { repository.togglePinned(entity.id, !entity.isPinned) }
    }

    fun deleteRecent(entity: RecentDocumentEntity) {
        viewModelScope.launch { repository.removeRecent(entity.id) }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun updateAutoSave(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoSaveEnabled(enabled) }
    }

    fun updateDefaultFont(fontKey: String) {
        viewModelScope.launch { settingsRepo.setDefaultFontKey(fontKey) }
    }

    fun updateDefaultOcrLang(lang: String) {
        viewModelScope.launch { settingsRepo.setDefaultOcrLanguage(lang) }
    }

    fun updateDefaultCompression(preset: CompressionPreset) {
        viewModelScope.launch { settingsRepo.setDefaultCompression(preset) }
    }

    fun updateConfirmOverwrite(confirm: Boolean) {
        viewModelScope.launch { settingsRepo.setConfirmBeforeOverwrite(confirm) }
    }

    fun clearCache() {
        viewModelScope.launch {
            val bytes = repository.clearTemporaryCache()
            pageRenderer.invalidateCache()
            val kb = bytes / 1024L
            showMessage("Cleared ${kb} KB of temporary cache")
        }
    }

    // Internal Helpers
    private fun mutateActivePdf(
        progressMessage: String,
        action: suspend (workingFile: File, active: ActiveEditorState) -> String
    ) {
        val active = _uiState.value.activeDoc ?: return
        viewModelScope.launch {
            setBusy(progressMessage)
            try {
                val workingFile = File(active.workingFilePath)
                pushUndoSnapshot(workingFile)
                val successMsg = withContext(Dispatchers.IO) { action(workingFile, active) }
                refreshAfterMutation(workingFile, active, successMsg)
            } catch (e: Exception) {
                // Roll back snapshot if action failed
                if (undoStack.isNotEmpty()) {
                    undoStack.removeLast().delete()
                }
                finishBusy("Operation failed: ${e.message ?: "Unexpected error"}")
            }
        }
    }

    private suspend fun refreshAfterMutation(workingFile: File, active: ActiveEditorState, message: String) {
        val version = System.currentTimeMillis()
        pageRenderer.invalidateCache()
        val metadata = withContext(Dispatchers.IO) {
            toolsEngine.inspectDocument(
                workingFile, active.displayName, active.originalUriString,
                active.password, active.metadata.isEncrypted
            )
        }
        val safePageIndex = active.currentPageIndex.coerceIn(0, (metadata.pageCount - 1).coerceAtLeast(0))
        val blocks = withContext(Dispatchers.IO) {
            PDDocument.load(workingFile, active.password ?: "").use { doc ->
                textEngine.extractTextBlocksOnPage(doc, safePageIndex)
            }
        }
        pageRenderer.openDocument(workingFile, version)

        if (settings.value.autoSaveEnabled && active.recentDocId != 0L) {
            repository.saveAutosaveDraft(active.recentDocId, workingFile)
        }

        _uiState.update {
            it.copy(
                isBusy = false,
                busyMessage = "",
                snackbarMessage = message,
                activeDoc = active.copy(
                    metadata = metadata,
                    currentPageIndex = safePageIndex,
                    renderVersion = version,
                    pageTextBlocks = blocks,
                    selectedTextBlock = null,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty(),
                    hasUnsavedChanges = true
                )
            )
        }
    }

    private suspend fun pushUndoSnapshot(workingFile: File) = withContext(Dispatchers.IO) {
        val snap = createSnapshotFile("undo")
        workingFile.copyTo(snap, overwrite = true)
        undoStack.addLast(snap)
        while (undoStack.size > maxHistorySteps) {
            undoStack.removeFirst().delete()
        }
        while (redoStack.isNotEmpty()) {
            redoStack.removeFirst().delete()
        }
    }

    private fun createSnapshotFile(prefix: String): File =
        File(repository.historyDir, "${prefix}_${System.nanoTime()}.pdf")

    private fun clearHistory() {
        undoStack.forEach { it.delete() }
        redoStack.forEach { it.delete() }
        undoStack.clear()
        redoStack.clear()
    }

    private fun setBusy(message: String) {
        _uiState.update { it.copy(isBusy = true, busyMessage = message) }
    }

    private fun finishBusy(message: String) {
        _uiState.update { it.copy(isBusy = false, busyMessage = "", snackbarMessage = message) }
    }
}
