package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.PdfRepository
import com.example.pdf.OfflineOcrEngine
import com.example.pdf.PdfAnnotationAndSignatureEngine
import com.example.pdf.PdfDocumentToolsEngine
import com.example.pdf.PdfFontEngine
import com.example.pdf.PdfPageRenderer
import com.example.pdf.PdfTextContentEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class PdfEditorApplication : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var pdfRepository: PdfRepository
        private set
    lateinit var fontEngine: PdfFontEngine
        private set
    lateinit var textContentEngine: PdfTextContentEngine
        private set
    lateinit var annotationEngine: PdfAnnotationAndSignatureEngine
        private set
    lateinit var documentToolsEngine: PdfDocumentToolsEngine
        private set
    lateinit var pageRenderer: PdfPageRenderer
        private set
    lateinit var ocrEngine: OfflineOcrEngine
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)

        database = AppDatabase.getInstance(applicationContext)
        settingsRepository = SettingsRepository(applicationContext)
        pdfRepository = PdfRepository(
            context = applicationContext,
            recentDocumentDao = database.recentDocumentDao(),
            savedSignatureDao = database.savedSignatureDao()
        )
        fontEngine = PdfFontEngine(applicationContext)
        textContentEngine = PdfTextContentEngine(fontEngine)
        annotationEngine = PdfAnnotationAndSignatureEngine(fontEngine)
        documentToolsEngine = PdfDocumentToolsEngine(applicationContext, fontEngine)
        pageRenderer = PdfPageRenderer()
        ocrEngine = OfflineOcrEngine(applicationContext)
    }
}
