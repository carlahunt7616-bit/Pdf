package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.pdf.BundledFontOption
import com.example.pdf.PdfPrintHelper
import com.example.pdf.TextAlignmentMode
import com.example.ui.components.BusyOverlay
import com.example.ui.components.PasswordUnlockDialog
import com.example.ui.navigation.Routes
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AllFilesScreen
import com.example.ui.screens.CompressPdfScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MergePdfScreen
import com.example.ui.screens.OcrScreen
import com.example.ui.screens.PageManagementScreen
import com.example.ui.screens.PdfEditorScreen
import com.example.ui.screens.PdfViewerScreen
import com.example.ui.screens.PrintExportScreen
import com.example.ui.screens.RecentDocumentsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SignatureEditorScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SplitPdfScreen
import com.example.ui.theme.PdfEditorTheme
import com.example.viewmodel.PdfEditorViewModel
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val incomingPdfUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        setContent {
            val viewModel: PdfEditorViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            PdfEditorTheme(themeMode = settings.themeMode) {
                PdfEditorAppRoot(
                    viewModel = viewModel,
                    incomingPdfUri = incomingPdfUri
                )
            }
        }
    }
}

private data class TopLevelNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopLevelTabs = listOf(
    TopLevelNavTab(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    TopLevelNavTab(Routes.RECENT, "Recent", Icons.Filled.History, Icons.Outlined.History),
    TopLevelNavTab(Routes.ALL_FILES, "Files", Icons.Filled.Folder, Icons.Outlined.Folder),
    TopLevelNavTab(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
private fun PdfEditorAppRoot(
    viewModel: PdfEditorViewModel,
    incomingPdfUri: Uri?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val recentDocs by viewModel.recentDocuments.collectAsStateWithLifecycle()
    val savedSignatures by viewModel.savedSignatures.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    // Local picker auxiliary states
    val mergeFileQueue = remember { mutableStateListOf<Pair<Uri, String>>() }
    var pendingSigRemoveBg by remember { mutableStateOf(true) }
    var pendingOcrImportLang by remember { mutableStateOf("eng") }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var openTargetRouteAfterPick by remember { mutableStateOf(Routes.EDITOR) }

    // SAF & Photo Picker Launchers (Zero broad storage permissions — 100% Play Policy compliant)
    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openPdfFromUri(uri) {
                navController.navigate(openTargetRouteAfterPick) {
                    launchSingleTop = true
                }
            }
        }
    }

    val mergePdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val name = (context.applicationContext as PdfEditorApplication).pdfRepository.resolveDisplayName(uri)
            mergeFileQueue.add(uri to name)
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val pwd = pendingExportPassword
            if (pwd != null) {
                pendingExportPassword = null
                viewModel.exportPasswordProtectedToUri(uri, pwd)
            } else {
                viewModel.saveAsToUri(uri)
            }
        } else {
            pendingExportPassword = null
        }
    }

    val pickImagesForPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.convertImagesToPdf(uris, "Images_${System.currentTimeMillis() % 10000}") {
                navController.navigate(Routes.EDITOR) { launchSingleTop = true }
            }
        }
    }

    val pickImageForPageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.applyImageToCurrentPage(uri)
        }
    }

    val pickSignatureImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.saveImportedSignature("Imported Signature", uri, pendingSigRemoveBg) { sig ->
                if (uiState.activeDoc != null) {
                    viewModel.prepareSignaturePlacement(sig)
                    navController.popBackStack()
                }
            }
        }
    }

    val pickOcrPackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importOcrTrainedData(uri, pendingOcrImportLang)
        }
    }

    // Handle external PDF opened via ACTION_VIEW
    LaunchedEffect(incomingPdfUri) {
        if (incomingPdfUri != null) {
            viewModel.openPdfFromUri(incomingPdfUri) {
                navController.navigate(Routes.EDITOR) {
                    popUpTo(Routes.SPLASH) { inclusive = true }
                }
            }
        }
    }

    // Show snackbar messages
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val shareFile: (File) -> Unit = { file ->
        runCatching {
            val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share PDF"))
        }.onFailure {
            viewModel.showMessage("Unable to share PDF: ${it.message}")
        }
    }

    val showTopLevelNav = currentRoute in TopLevelTabs.map { it.route }
    val defaultFontOpt = remember(settings.defaultFontKey) {
        runCatching { BundledFontOption.valueOf(settings.defaultFontKey) }.getOrDefault(BundledFontOption.NOTO_SANS_BENGALI)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = showTopLevelNav && maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail {
                    TopLevelTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(Routes.HOME) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showTopLevelNav && !useNavRail) {
                        NavigationBar {
                            TopLevelTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.HOME) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (showTopLevelNav) innerPadding else androidx.compose.foundation.layout.PaddingValues(0.dp))
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.SPLASH
                    ) {
                        composable(Routes.SPLASH) {
                            SplashScreen(
                                onFinished = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.SPLASH) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.HOME) {
                            HomeDashboardScreen(
                                recentDocuments = recentDocs,
                                hasActiveDocument = uiState.activeDoc != null,
                                activeDocumentName = uiState.activeDoc?.displayName,
                                onOpenPdfPicker = {
                                    openTargetRouteAfterPick = Routes.EDITOR
                                    openPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onCreateSamplePdf = {
                                    viewModel.createAndOpenSamplePdf {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                },
                                onResumeActiveEditor = {
                                    navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                },
                                onOpenRecentInEditor = { doc ->
                                    viewModel.openRecentDocument(doc) {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                },
                                onOpenRecentInViewer = { doc ->
                                    viewModel.openRecentDocument(doc) {
                                        navController.navigate(Routes.VIEWER) { launchSingleTop = true }
                                    }
                                },
                                onTogglePinRecent = viewModel::toggleRecentPinned,
                                onDeleteRecent = viewModel::deleteRecent,
                                onNavigateAllRecent = {
                                    navController.navigate(Routes.RECENT) { launchSingleTop = true }
                                },
                                onNavigateMerge = { navController.navigate(Routes.MERGE) },
                                onNavigateSplit = { navController.navigate(Routes.SPLIT) },
                                onNavigateCompress = { navController.navigate(Routes.COMPRESS) },
                                onNavigateSignature = { navController.navigate(Routes.SIGNATURE) },
                                onPickImagesToPdf = {
                                    pickImagesForPdfLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onNavigateOcr = { navController.navigate(Routes.OCR) },
                                onNavigateSettings = { navController.navigate(Routes.SETTINGS) }
                            )
                        }

                        composable(Routes.RECENT) {
                            RecentDocumentsScreen(
                                recentDocuments = recentDocs,
                                onOpenPdfPicker = {
                                    openTargetRouteAfterPick = Routes.EDITOR
                                    openPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onOpenInEditor = { doc ->
                                    viewModel.openRecentDocument(doc) {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                },
                                onOpenInViewer = { doc ->
                                    viewModel.openRecentDocument(doc) {
                                        navController.navigate(Routes.VIEWER) { launchSingleTop = true }
                                    }
                                },
                                onTogglePin = viewModel::toggleRecentPinned,
                                onDelete = viewModel::deleteRecent
                            )
                        }

                        composable(Routes.ALL_FILES) {
                            AllFilesScreen(
                                workspaceFiles = uiState.workspaceFiles,
                                onRefresh = viewModel::refreshWorkspaceFiles,
                                onBrowseDeviceStorage = {
                                    openTargetRouteAfterPick = Routes.EDITOR
                                    openPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onOpenWorkspaceFile = { file ->
                                    viewModel.openWorkspaceFile(file) {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.VIEWER) {
                            PdfViewerScreen(
                                activeDoc = uiState.activeDoc,
                                pageRenderer = viewModel.pageRenderer,
                                onBack = { navController.popBackStack() },
                                onSelectPage = viewModel::selectPage,
                                onSearch = viewModel::searchDocument,
                                onOpenEditor = { navController.navigate(Routes.EDITOR) { launchSingleTop = true } },
                                onOpenPages = { navController.navigate(Routes.PAGES) },
                                onOpenOcr = { navController.navigate(Routes.OCR) },
                                onOpenPrintExport = { navController.navigate(Routes.PRINT_EXPORT) }
                            )
                        }

                        composable(Routes.EDITOR) {
                            PdfEditorScreen(
                                activeDoc = uiState.activeDoc,
                                defaultFontOption = defaultFontOpt,
                                confirmBeforeOverwrite = settings.confirmBeforeOverwrite,
                                pageRenderer = viewModel.pageRenderer,
                                checkFontCompatibility = viewModel::checkOriginalFontCompatibility,
                                onBack = { navController.popBackStack() },
                                onSelectPage = viewModel::selectPage,
                                onSelectTool = viewModel::setActiveTool,
                                onSelectTextBlock = viewModel::selectTextBlock,
                                onApplyEditText = viewModel::applyEditExistingText,
                                onDeleteText = viewModel::deleteExistingText,
                                onInsertNewText = viewModel::applyInsertNewText,
                                onPlaceSignature = viewModel::placePendingSignature,
                                onUpdateSignatureTransform = viewModel::updatePendingSignatureTransform,
                                onOpenSignatureStudio = { navController.navigate(Routes.SIGNATURE) },
                                onPickImageForPage = {
                                    pickImageForPageLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onApplyHighlight = viewModel::applyHighlight,
                                onApplyUnderlineOrStrike = viewModel::applyUnderlineOrStrike,
                                onApplyFreehand = viewModel::applyFreehandDrawing,
                                onApplyShape = viewModel::applyShape,
                                onApplyStickyNote = viewModel::applyStickyNote,
                                onSetAnnotationColor = viewModel::setAnnotationColor,
                                onSetHighlightColor = viewModel::setHighlightColor,
                                onSetStrokeWidth = viewModel::setStrokeWidth,
                                onSetShapeType = viewModel::setSelectedShape,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onOverwriteOriginal = viewModel::saveOverwriteOriginal,
                                onSaveAsPicker = {
                                    pendingExportPassword = null
                                    saveAsLauncher.launch(uiState.activeDoc?.displayName ?: "Edited_Document.pdf")
                                },
                                onOpenPages = { navController.navigate(Routes.PAGES) },
                                onOpenOcr = { navController.navigate(Routes.OCR) },
                                onOpenPrintExport = { navController.navigate(Routes.PRINT_EXPORT) }
                            )
                        }

                        composable(Routes.SIGNATURE) {
                            SignatureEditorScreen(
                                savedSignatures = savedSignatures,
                                hasActiveDocument = uiState.activeDoc != null,
                                onBack = { navController.popBackStack() },
                                onSaveDrawnSignature = { name, strokes, w, h, color, strokeW, placeNow ->
                                    viewModel.saveDrawnSignature(name, strokes, w, h, color, strokeW) { sig ->
                                        if (placeNow && uiState.activeDoc != null) {
                                            viewModel.prepareSignaturePlacement(sig)
                                            navController.popBackStack()
                                        }
                                    }
                                },
                                onImportImageSignature = { removeBg ->
                                    pendingSigRemoveBg = removeBg
                                    pickSignatureImageLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onSelectSignatureToPlace = { sig ->
                                    if (uiState.activeDoc != null) {
                                        viewModel.prepareSignaturePlacement(sig)
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    } else {
                                        viewModel.showMessage("Open a PDF first to place '${sig.name}'")
                                    }
                                },
                                onDeleteSignature = viewModel::deleteSignature
                            )
                        }

                        composable(Routes.PAGES) {
                            PageManagementScreen(
                                activeDoc = uiState.activeDoc,
                                pageRenderer = viewModel.pageRenderer,
                                onBack = { navController.popBackStack() },
                                onOpenPageInEditor = { pageIdx ->
                                    viewModel.selectPage(pageIdx)
                                    navController.popBackStack()
                                },
                                onRotatePage = { viewModel.rotatePage(it, 90) },
                                onDeletePages = viewModel::deletePages,
                                onMovePage = viewModel::movePage,
                                onExtractSelectedPages = { indices ->
                                    viewModel.splitCurrentPdf("", indices, "Extracted_${System.currentTimeMillis() % 1000}") {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                },
                                onAddPageNumbers = viewModel::addPageNumbers,
                                onAddWatermark = viewModel::addWatermark
                            )
                        }

                        composable(Routes.MERGE) {
                            MergePdfScreen(
                                selectedUris = mergeFileQueue,
                                onBack = { navController.popBackStack() },
                                onPickMorePdfs = { mergePdfsLauncher.launch(arrayOf("application/pdf")) },
                                onMoveItem = { from, to ->
                                    if (from in mergeFileQueue.indices && to in mergeFileQueue.indices) {
                                        val item = mergeFileQueue.removeAt(from)
                                        mergeFileQueue.add(to, item)
                                    }
                                },
                                onRemoveItem = { idx ->
                                    if (idx in mergeFileQueue.indices) mergeFileQueue.removeAt(idx)
                                },
                                onMerge = { outName ->
                                    val uris = mergeFileQueue.map { it.first }
                                    viewModel.mergePdfs(uris, outName) {
                                        mergeFileQueue.clear()
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.SPLIT) {
                            SplitPdfScreen(
                                activeDoc = uiState.activeDoc,
                                onBack = { navController.popBackStack() },
                                onPickPdf = {
                                    openTargetRouteAfterPick = Routes.SPLIT
                                    openPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onSplit = { rangeSpec, selectedPages, outName ->
                                    viewModel.splitCurrentPdf(rangeSpec, selectedPages, outName) {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.COMPRESS) {
                            CompressPdfScreen(
                                activeDoc = uiState.activeDoc,
                                defaultPreset = settings.defaultCompression,
                                lastResult = uiState.lastCompressionResult,
                                onBack = { navController.popBackStack() },
                                onPickPdf = {
                                    openTargetRouteAfterPick = Routes.COMPRESS
                                    openPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onCompress = viewModel::compressCurrentPdf,
                                onOpenCompressedFile = { file ->
                                    viewModel.openWorkspaceFile(file) {
                                        navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                    }
                                },
                                onShareCompressedFile = shareFile
                            )
                        }

                        composable(Routes.OCR) {
                            OcrScreen(
                                activeDoc = uiState.activeDoc,
                                defaultLanguage = settings.defaultOcrLanguage,
                                packStatus = uiState.ocrPackStatus,
                                lastResult = uiState.lastOcrResult,
                                onBack = { navController.popBackStack() },
                                onPickPdf = {
                                    openTargetRouteAfterPick = Routes.OCR
                                    openPdfLauncher.launch(arrayOf("application/pdf"))
                                },
                                onImportTrainedData = { lang ->
                                    pendingOcrImportLang = lang
                                    pickOcrPackLauncher.launch(arrayOf("*/*"))
                                },
                                onRunOcr = viewModel::runOfflineOcrOnCurrentPage,
                                onInsertOcrTextToPdf = { extractedText ->
                                    viewModel.applyInsertNewText(
                                        text = extractedText,
                                        xNorm = 0.08f,
                                        yNormFromTop = 0.14f,
                                        fontSizePt = 12f,
                                        colorArgb = 0xFF0F172A.toInt(),
                                        alignment = TextAlignmentMode.LEFT,
                                        fontOption = BundledFontOption.NOTO_SANS_BENGALI
                                    )
                                    navController.navigate(Routes.EDITOR) { launchSingleTop = true }
                                },
                                onCopiedMessage = viewModel::showMessage
                            )
                        }

                        composable(Routes.PRINT_EXPORT) {
                            PrintExportScreen(
                                activeDoc = uiState.activeDoc,
                                onBack = { navController.popBackStack() },
                                onSaveAs = {
                                    pendingExportPassword = null
                                    saveAsLauncher.launch(uiState.activeDoc?.displayName ?: "Exported_Document.pdf")
                                },
                                onSharePdf = {
                                    uiState.activeDoc?.let { shareFile(File(it.workingFilePath)) }
                                },
                                onPrintPdf = {
                                    uiState.activeDoc?.let { doc ->
                                        PdfPrintHelper.printPdfFile(context, File(doc.workingFilePath), doc.displayName)
                                    }
                                },
                                onExportPasswordProtected = { password ->
                                    pendingExportPassword = password
                                    val base = uiState.activeDoc?.displayName?.removeSuffix(".pdf") ?: "Protected"
                                    saveAsLauncher.launch("${base}_Protected.pdf")
                                }
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                onBack = if (showTopLevelNav) null else ({ navController.popBackStack() }),
                                onThemeModeChange = viewModel::updateThemeMode,
                                onAutoSaveChange = viewModel::updateAutoSave,
                                onConfirmOverwriteChange = viewModel::updateConfirmOverwrite,
                                onDefaultFontChange = viewModel::updateDefaultFont,
                                onDefaultOcrLangChange = viewModel::updateDefaultOcrLang,
                                onDefaultCompressionChange = viewModel::updateDefaultCompression,
                                onClearCache = viewModel::clearCache,
                                onNavigateAbout = { navController.navigate(Routes.ABOUT) }
                            )
                        }

                        composable(Routes.ABOUT) {
                            AboutScreen(onBack = { navController.popBackStack() })
                        }
                    }

                    // Global Password Prompt & Processing Overlay
                    uiState.passwordRequest?.let { req ->
                        PasswordUnlockDialog(
                            fileName = req.displayName,
                            isWrongPassword = req.wrongPasswordError,
                            onSubmit = { pwd ->
                                viewModel.submitPasswordAndOpen(pwd) {
                                    navController.navigate(openTargetRouteAfterPick) { launchSingleTop = true }
                                }
                            },
                            onDismiss = viewModel::dismissPasswordPrompt
                        )
                    }

                    BusyOverlay(isBusy = uiState.isBusy, message = uiState.busyMessage)
                }
            }
        }
    }
}
