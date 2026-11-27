package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * 100% Offline Open-Source OCR Engine powered by Tesseract4Android (Apache 2.0).
 * Supports English (eng), Bengali (ben), and Bilingual (ben+eng) traineddata packs
 * bundled in assets/tessdata or imported offline from device storage via SAF.
 */
class OfflineOcrEngine(private val context: Context) {

    private val tessRootDir: File
        get() = File(context.filesDir, "tesseract").apply { if (!exists()) mkdirs() }

    private val tessDataDir: File
        get() = File(tessRootDir, "tessdata").apply { if (!exists()) mkdirs() }

    suspend fun getPackStatus(): OcrPackStatus = withContext(Dispatchers.IO) {
        copyBundledAssetsIfPresent()
        OcrPackStatus(
            engInstalled = File(tessDataDir, "eng.traineddata").let { it.exists() && it.length() > 10_000 },
            benInstalled = File(tessDataDir, "ben.traineddata").let { it.exists() && it.length() > 10_000 },
            tessDataDirPath = tessDataDir.absolutePath
        )
    }

    suspend fun importTrainedDataFromUri(uri: Uri, targetLangCode: String): OcrPackStatus = withContext(Dispatchers.IO) {
        val cleanCode = if (targetLangCode == "ben") "ben" else "eng"
        val destFile = File(tessDataDir, "$cleanCode.traineddata")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not open selected .traineddata file.")
        if (destFile.length() < 10_000) {
            destFile.delete()
            throw IllegalArgumentException("Selected file is not a valid Tesseract .traineddata pack.")
        }
        getPackStatus()
    }

    suspend fun recognizeBitmap(
        sourceBitmap: Bitmap,
        pageIndex: Int,
        languageCode: String
    ): OcrPageResult = withContext(Dispatchers.IO) {
        copyBundledAssetsIfPresent()
        val requiredLangs = languageCode.split("+").filter { it.isNotBlank() }
        val missing = requiredLangs.filterNot { File(tessDataDir, "$it.traineddata").exists() }
        if (missing.isNotEmpty()) {
            throw IllegalStateException(
                "Offline language pack missing: ${missing.joinToString { "$it.traineddata" }}. " +
                    "Import the free open-source Tesseract tessdata_fast file from device storage to run offline OCR."
            )
        }

        val startTime = System.currentTimeMillis()
        val preprocessed = preprocessForOcr(sourceBitmap)
        val tess = TessBaseAPI()
        try {
            val initialized = tess.init(tessRootDir.absolutePath, languageCode)
            if (!initialized) {
                throw IllegalStateException("Failed to initialize Tesseract OCR for language '$languageCode'.")
            }
            tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            tess.setImage(preprocessed)
            val text = tess.utF8Text?.trim().orEmpty()
            val confidence = tess.meanConfidence()
            OcrPageResult(
                pageIndex = pageIndex,
                language = languageCode,
                text = text,
                confidence = confidence,
                durationMs = System.currentTimeMillis() - startTime
            )
        } finally {
            runCatching { tess.recycle() }
            if (preprocessed !== sourceBitmap) preprocessed.recycle()
        }
    }

    private fun copyBundledAssetsIfPresent() {
        val bundled = runCatching { context.assets.list("tessdata") }.getOrNull() ?: return
        for (name in bundled) {
            if (!name.endsWith(".traineddata")) continue
            val dest = File(tessDataDir, name)
            if (!dest.exists() || dest.length() < 10_000) {
                runCatching {
                    context.assets.open("tessdata/$name").use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    }
                }
            }
        }
    }

    /**
     * Converts rendered PDF bitmap to high-contrast grayscale for markedly higher Bengali & English OCR accuracy.
     */
    private fun preprocessForOcr(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.35f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMatrix)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }
}
