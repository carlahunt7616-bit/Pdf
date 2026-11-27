package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.example.data.preferences.CompressionPreset
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Full document-level PDF operations: inspect metadata, unlock encrypted PDFs,
 * merge, split/extract, delete/reorder/rotate pages, add page numbers, add watermarks,
 * compress PDFs, convert images to PDF, password-protect exports, and generate a bilingual sample PDF.
 */
class PdfDocumentToolsEngine(
    private val context: Context,
    private val fontEngine: PdfFontEngine
) {

    fun isPasswordRequired(pdfFile: File): Boolean {
        return try {
            PDDocument.load(pdfFile).use { false }
        } catch (e: Exception) {
            e.message?.contains("password", ignoreCase = true) == true ||
                e.javaClass.simpleName.contains("InvalidPassword", ignoreCase = true)
        }
    }

    /**
     * Unlocks an encrypted PDF into a local working file so Android PdfRenderer can render it
     * reliably on API 24+ while PDFBox handles all edits.
     */
    fun decryptToWorkingCopy(sourceFile: File, password: String, outputFile: File) {
        PDDocument.load(sourceFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(outputFile)
        }
    }

    fun inspectDocument(
        pdfFile: File,
        displayName: String,
        originalUriString: String?,
        password: String?,
        isEncrypted: Boolean
    ): PdfDocumentMetadata {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val stripper = PDFTextStripper()
            val pages = mutableListOf<PdfPageInfo>()
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                stripper.startPage = i + 1
                stripper.endPage = i + 1
                val charCount = runCatching { stripper.getText(doc).trim().length }.getOrDefault(0)
                var imageCount = 0
                val res = page.resources
                if (res != null) {
                    for (xName in res.xObjectNames) {
                        val xObj = runCatching { res.getXObject(xName) }.getOrNull()
                        if (xObj is PDImageXObject) imageCount++
                    }
                }
                val isLikelyScanned = charCount < 25 && imageCount > 0
                pages.add(
                    PdfPageInfo(
                        pageIndex = i,
                        widthPt = box.width,
                        heightPt = box.height,
                        rotation = page.rotation,
                        textCharCount = charCount,
                        imageCount = imageCount,
                        isLikelyScanned = isLikelyScanned,
                        fonts = fontEngine.inspectPageFonts(page)
                    )
                )
            }
            return PdfDocumentMetadata(
                fileName = displayName,
                localFilePath = pdfFile.absolutePath,
                originalUriString = originalUriString,
                pageCount = doc.numberOfPages,
                fileSizeBytes = pdfFile.length(),
                isEncrypted = isEncrypted,
                pages = pages,
                embeddedFonts = fontEngine.inspectDocumentFonts(doc)
            )
        }
    }

    fun mergePdfs(inputFiles: List<File>, outputFile: File) {
        require(inputFiles.size >= 2) { "Select at least two PDF files to merge." }
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        inputFiles.forEach { merger.addSource(it) }
        merger.mergeDocuments(null)
    }

    fun parsePageRanges(rangeSpec: String, totalPages: Int): List<Int> {
        val indices = LinkedHashSet<Int>()
        for (part in rangeSpec.split(",")) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.contains("-")) {
                val bounds = trimmed.split("-")
                val start = bounds.getOrNull(0)?.trim()?.toIntOrNull() ?: continue
                val end = bounds.getOrNull(1)?.trim()?.toIntOrNull() ?: continue
                val lo = min(start, end).coerceIn(1, totalPages)
                val hi = maxOf(start, end).coerceIn(1, totalPages)
                for (p in lo..hi) indices.add(p - 1)
            } else {
                val single = trimmed.toIntOrNull() ?: continue
                if (single in 1..totalPages) indices.add(single - 1)
            }
        }
        return indices.toList()
    }

    fun splitOrExtractPages(sourceFile: File, password: String?, zeroBasedPages: List<Int>, outputFile: File) {
        require(zeroBasedPages.isNotEmpty()) { "Select at least one page to extract." }
        PDDocument.load(sourceFile, password ?: "").use { src ->
            PDDocument().use { dst ->
                for (pageIdx in zeroBasedPages) {
                    if (pageIdx in 0 until src.numberOfPages) {
                        dst.importPage(src.getPage(pageIdx))
                    }
                }
                dst.save(outputFile)
            }
        }
    }

    fun rotatePage(pdfFile: File, password: String?, pageIndex: Int, deltaDegrees: Int = 90) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            page.rotation = (page.rotation + deltaDegrees + 360) % 360
            doc.save(pdfFile)
        }
    }

    fun deletePages(pdfFile: File, password: String?, pagesToDelete: Set<Int>) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            require(doc.numberOfPages - pagesToDelete.size >= 1) { "A PDF must keep at least one page." }
            pagesToDelete.sortedDescending().forEach { idx ->
                if (idx in 0 until doc.numberOfPages) {
                    doc.removePage(idx)
                }
            }
            doc.save(pdfFile)
        }
    }

    fun reorderPages(pdfFile: File, password: String?, newOrderIndices: List<Int>) {
        val tempOut = File(pdfFile.parentFile, "reordered_${System.currentTimeMillis()}.pdf")
        PDDocument.load(pdfFile, password ?: "").use { src ->
            PDDocument().use { dst ->
                for (idx in newOrderIndices) {
                    if (idx in 0 until src.numberOfPages) {
                        dst.importPage(src.getPage(idx))
                    }
                }
                dst.save(tempOut)
            }
        }
        tempOut.copyTo(pdfFile, overwrite = true)
        tempOut.delete()
    }

    fun addPageNumbers(
        pdfFile: File,
        password: String?,
        position: PageNumberPosition,
        fontSizePt: Float = 10f,
        formatTemplate: String = "Page {n} of {total}"
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val font = fontEngine.loadBundledPdfFont(doc, BundledFontOption.PLUS_JAKARTA_SANS)
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                val label = formatTemplate
                    .replace("{n}", "${i + 1}")
                    .replace("{total}", "$total")
                val textWidth = runCatching { (font.getStringWidth(label) / 1000f) * fontSizePt }.getOrDefault(48f)
                val margin = 28f
                val x = when (position) {
                    PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.TOP_CENTER -> (box.width - textWidth) / 2f
                    PageNumberPosition.BOTTOM_RIGHT, PageNumberPosition.TOP_RIGHT -> box.width - textWidth - margin
                }
                val y = when (position) {
                    PageNumberPosition.BOTTOM_CENTER, PageNumberPosition.BOTTOM_RIGHT -> margin
                    PageNumberPosition.TOP_CENTER, PageNumberPosition.TOP_RIGHT -> box.height - margin
                }
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.beginText()
                    cs.setNonStrokingColor(0.28f, 0.33f, 0.41f)
                    cs.setFont(font, fontSizePt)
                    cs.newLineAtOffset(x, y)
                    cs.showText(label)
                    cs.endText()
                }
            }
            doc.save(pdfFile)
        }
    }

    fun addTextWatermark(
        pdfFile: File,
        password: String?,
        watermarkText: String,
        fontSizePt: Float = 44f,
        opacity: Float = 0.22f,
        colorArgb: Int = 0xFF2563EB.toInt()
    ) {
        if (watermarkText.isBlank()) return
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val font = fontEngine.loadBundledPdfFont(
                doc,
                if (fontEngine.containsBengaliScript(watermarkText)) BundledFontOption.NOTO_SANS_BENGALI
                else BundledFontOption.PLUS_JAKARTA_SANS
            )
            val gs = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = opacity.coerceIn(0.08f, 0.7f)
            }
            val r = Color.red(colorArgb) / 255f
            val g = Color.green(colorArgb) / 255f
            val b = Color.blue(colorArgb) / 255f

            for (page in doc.pages) {
                val box = page.cropBox ?: page.mediaBox
                val textWidth = runCatching { (font.getStringWidth(watermarkText) / 1000f) * fontSizePt }.getOrDefault(180f)
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.saveGraphicsState()
                    cs.setGraphicsStateParameters(gs)
                    cs.setNonStrokingColor(r, g, b)
                    cs.beginText()
                    cs.setFont(font, fontSizePt)
                    val matrix = Matrix.getRotateInstance(Math.toRadians(38.0), box.width / 2f, box.height / 2f)
                    cs.setTextMatrix(matrix)
                    cs.newLineAtOffset(-textWidth / 2f, 0f)
                    val safeText = watermarkText.filter { fontEngine.canEncodeChar(font, it) }
                    if (safeText.isNotEmpty()) cs.showText(safeText)
                    cs.endText()
                    cs.restoreGraphicsState()
                }
            }
            doc.save(pdfFile)
        }
    }

    fun compressPdf(
        sourceFile: File,
        password: String?,
        preset: CompressionPreset,
        outputFile: File
    ): CompressionResult {
        val originalBytes = sourceFile.length()
        PDDocument.load(sourceFile, password ?: "").use { doc ->
            // Strip redundant XMP metadata to save bytes
            doc.documentCatalog.metadata = null

            val qualityFloat = preset.jpegQuality / 100f
            for (page in doc.pages) {
                val res = page.resources ?: continue
                for (name in res.xObjectNames.toList()) {
                    val xObj = runCatching { res.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject && !xObj.isStencil) {
                        runCatching {
                            val bmp = xObj.image ?: return@runCatching
                            val scaled = scaleDownIfNeeded(bmp, preset.maxImageDim)
                            val recompressed = JPEGFactory.createFromImage(doc, scaled, qualityFloat)
                            res.put(name, recompressed)
                            if (scaled !== bmp) scaled.recycle()
                            bmp.recycle()
                        }
                    }
                }
            }
            doc.save(outputFile)
        }
        // If already highly optimized and compressed output grew slightly, keep the smaller copy
        if (outputFile.length() > originalBytes && originalBytes > 0L) {
            sourceFile.copyTo(outputFile, overwrite = true)
        }
        return CompressionResult(
            outputFilePath = outputFile.absolutePath,
            originalBytes = originalBytes,
            compressedBytes = outputFile.length()
        )
    }

    fun imagesToPdf(imageUris: List<Uri>, outputFile: File) {
        require(imageUris.isNotEmpty()) { "Select at least one image." }
        PDDocument().use { doc ->
            for (uri in imageUris) {
                val bmp = decodeSampledBitmapFromUri(uri, 1800) ?: continue
                val pageRect = if (bmp.width > bmp.height) {
                    PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                } else {
                    PDRectangle.A4
                }
                val page = PDPage(pageRect)
                doc.addPage(page)

                val margin = 24f
                val availW = pageRect.width - margin * 2
                val availH = pageRect.height - margin * 2
                val scale = min(availW / bmp.width, availH / bmp.height)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val x = (pageRect.width - drawW) / 2f
                val y = (pageRect.height - drawH) / 2f

                val pdImage = JPEGFactory.createFromImage(doc, bmp, 0.88f)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(pdImage, x, y, drawW, drawH)
                }
                bmp.recycle()
            }
            doc.save(outputFile)
        }
    }

    fun exportWithPassword(sourceFile: File, currentPassword: String?, newPassword: String, outputFile: File) {
        PDDocument.load(sourceFile, currentPassword ?: "").use { doc ->
            val policy = StandardProtectionPolicy(newPassword, newPassword, AccessPermission()).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(outputFile)
        }
    }

    /**
     * Creates a rich offline bilingual English & Bengali PDF with embedded fonts
     * so users can immediately test genuine content editing, font preservation, search, and signatures.
     */
    fun createBilingualSamplePdf(outputFile: File) {
        PDDocument().use { doc ->
            val page1 = PDPage(PDRectangle.A4)
            doc.addPage(page1)
            val sansFont = fontEngine.loadBundledPdfFont(doc, BundledFontOption.PLUS_JAKARTA_SANS)
            val serifFont = fontEngine.loadBundledPdfFont(doc, BundledFontOption.NOTO_SERIF)

            PDPageContentStream(doc, page1).use { cs ->
                // Subtle editorial header bar
                cs.setNonStrokingColor(0.145f, 0.388f, 0.922f)
                cs.addRect(0f, 772f, PDRectangle.A4.width, 70f)
                cs.fill()

                cs.beginText()
                cs.setNonStrokingColor(1f, 1f, 1f)
                cs.setFont(sansFont, 22f)
                cs.newLineAtOffset(48f, 798f)
                cs.showText("Project Agreement & Brief")
                cs.endText()

                cs.beginText()
                cs.setNonStrokingColor(0.059f, 0.090f, 0.165f)
                cs.setFont(sansFont, 14f)
                cs.newLineAtOffset(48f, 728f)
                cs.showText("1. Genuine PDF Content Stream Editing")
                cs.endText()

                cs.beginText()
                cs.setNonStrokingColor(0.20f, 0.25f, 0.33f)
                cs.setFont(serifFont, 11.5f)
                cs.newLineAtOffset(48f, 704f)
                cs.showText("Tap Edit Text on this paragraph to modify real PDF content streams directly.")
                cs.endText()

                cs.beginText()
                cs.setNonStrokingColor(0.20f, 0.25f, 0.33f)
                cs.setFont(serifFont, 11.5f)
                cs.newLineAtOffset(48f, 684f)
                cs.showText("Original embedded fonts (Plus Jakarta Sans & Noto Serif) are detected automatically.")
                cs.endText()

                cs.beginText()
                cs.setNonStrokingColor(0.051f, 0.580f, 0.533f)
                cs.setFont(sansFont, 14f)
                cs.newLineAtOffset(48f, 636f)
                cs.showText("2. Bengali Unicode & Complex Shaping Support")
                cs.endText()

                // HarfBuzz-shaped Bengali + searchable Unicode layer
                fontEngine.drawRichUnicodeText(
                    document = doc,
                    page = page1,
                    contentStream = cs,
                    text = "বাংলাদেশ এবং বাংলা ভাষার যুক্তবর্ণ (ক্ষ, জ্ঞ, ক্ত, শিক্ষা) সম্পূর্ণ অফলাইনে নির্ভুলভাবে সম্পাদনা করুন।",
                    xPt = 48f,
                    baselineYPt = 604f,
                    maxWidthPt = 490f,
                    fontSizePt = 13f,
                    colorArgb = 0xFF0F172A.toInt(),
                    alignment = TextAlignmentMode.LEFT,
                    chosenFontOption = BundledFontOption.NOTO_SANS_BENGALI
                )

                // Signature box
                cs.setStrokingColor(0.79f, 0.84f, 0.88f)
                cs.setLineWidth(1f)
                cs.addRect(48f, 120f, 220f, 82f)
                cs.stroke()

                cs.beginText()
                cs.setNonStrokingColor(0.40f, 0.46f, 0.54f)
                cs.setFont(sansFont, 10f)
                cs.newLineAtOffset(58f, 132f)
                cs.showText("Authorized Signature Area")
                cs.endText()
            }

            // Page 2 for multi-page testing (split, reorder, rotate, page numbers, search)
            val page2 = PDPage(PDRectangle.A4)
            doc.addPage(page2)
            PDPageContentStream(doc, page2).use { cs ->
                cs.beginText()
                cs.setNonStrokingColor(0.059f, 0.090f, 0.165f)
                cs.setFont(sansFont, 18f)
                cs.newLineAtOffset(48f, 770f)
                cs.showText("Page 2: Offline Document Tools Checklist")
                cs.endText()

                val items = listOf(
                    "• Edit or delete real PDF text with original font preservation",
                    "• Insert Bengali & English Unicode text with custom alignment and color",
                    "• Draw or import transparent-background signatures",
                    "• Highlight, underline, draw freehand, add shapes and sticky notes",
                    "• Merge, split, reorder, rotate, watermark, number, compress, and print"
                )
                items.forEachIndexed { idx, line ->
                    cs.beginText()
                    cs.setNonStrokingColor(0.20f, 0.25f, 0.33f)
                    cs.setFont(sansFont, 12f)
                    cs.newLineAtOffset(48f, 725f - idx * 28f)
                    cs.showText(line)
                    cs.endText()
                }
            }

            FileOutputStream(outputFile).use { doc.save(it) }
        }
    }

    private fun scaleDownIfNeeded(bmp: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bmp.width, bmp.height)
        if (largest <= maxDim) return bmp
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = (bmp.width * ratio).toInt().coerceAtLeast(1)
        val h = (bmp.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bmp, w, h, true)
    }

    private fun decodeSampledBitmapFromUri(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}
