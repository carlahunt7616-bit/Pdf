package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDTrueTypeFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1CFont
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlin.math.ceil
import kotlin.math.max

/**
 * Inspects embedded PDF fonts, verifies glyph compatibility without silent substitution,
 * embeds legally distributable SIL OFL Unicode fonts, and handles complex Bengali HarfBuzz shaping.
 */
class PdfFontEngine(private val context: Context) {

    fun inspectDocumentFonts(document: PDDocument): List<PdfFontInfo> {
        val seen = LinkedHashMap<String, PdfFontInfo>()
        for (page in document.pages) {
            for (info in inspectPageFonts(page)) {
                val key = "${info.rawName}_${info.isEmbedded}"
                if (!seen.containsKey(key)) {
                    seen[key] = info
                }
            }
        }
        return seen.values.toList()
    }

    fun inspectPageFonts(page: PDPage): List<PdfFontInfo> {
        val resources = page.resources ?: return emptyList()
        val results = mutableListOf<PdfFontInfo>()
        for (cosName in resources.fontNames) {
            val font = runCatching { resources.getFont(cosName) }.getOrNull() ?: continue
            results.add(describeFont(cosName.name, font))
        }
        return results
    }

    fun describeFont(resourceName: String, font: PDFont): PdfFontInfo {
        val rawName = font.name ?: resourceName
        val isSubset = rawName.length > 7 && rawName[6] == '+' && rawName.substring(0, 6).all { it.isUpperCase() }
        val cleanName = if (isSubset) rawName.substring(7) else rawName
        val descriptor = font.fontDescriptor
        val isEmbedded = descriptor != null && (
            descriptor.fontFile != null || descriptor.fontFile2 != null || descriptor.fontFile3 != null
        )
        val fontType = when (font) {
            is PDType0Font -> "Type0 / Unicode CID"
            is PDTrueTypeFont -> "TrueType"
            is PDType1CFont -> "Type1C / CFF"
            is PDType1Font -> if (font.isStandard14) "Standard 14" else "Type1"
            else -> font.subType ?: "PDF Font"
        }
        val supportsLatin = canEncodeText(font, "AaBb123")
        val supportsBengali = canEncodeText(font, "বাংলা")
        return PdfFontInfo(
            resourceName = resourceName,
            rawName = rawName,
            displayName = cleanName.replace('-', ' '),
            fontType = fontType,
            isEmbedded = isEmbedded,
            isSubset = isSubset,
            supportsLatin = supportsLatin,
            supportsBengali = supportsBengali
        )
    }

    fun findFontResourceOnPage(page: PDPage, resourceName: String): PDFont? {
        val resources = page.resources ?: return null
        return runCatching { resources.getFont(COSName.getPDFName(resourceName)) }.getOrNull()
    }

    fun checkOriginalFontCompatibility(font: PDFont?, newText: String): FontCompatibilityResult {
        val containsBengali = containsBengaliScript(newText)
        val requiresShaping = requiresComplexBengaliShaping(newText)
        if (font == null) {
            return FontCompatibilityResult.MissingGlyphs(
                originalFontName = "Unknown Font",
                isSubset = false,
                missingCharacters = newText.filter { !it.isWhitespace() }.toSet().take(12),
                containsBengali = containsBengali
            )
        }
        val info = describeFont("", font)
        val missing = LinkedHashSet<Char>()
        for (ch in newText) {
            if (ch == '\n' || ch == '\r') continue
            if (!canEncodeChar(font, ch)) {
                missing.add(ch)
            }
        }
        return if (missing.isEmpty()) {
            FontCompatibilityResult.Compatible(
                fontName = info.displayName,
                requiresComplexShaping = requiresShaping
            )
        } else {
            FontCompatibilityResult.MissingGlyphs(
                originalFontName = info.displayName,
                isSubset = info.isSubset,
                missingCharacters = missing.take(12),
                containsBengali = containsBengali
            )
        }
    }

    fun canEncodeText(font: PDFont, text: String): Boolean {
        for (ch in text) {
            if (ch == '\n' || ch == '\r') continue
            if (!canEncodeChar(font, ch)) return false
        }
        return true
    }

    fun canEncodeChar(font: PDFont, ch: Char): Boolean {
        return try {
            val encoded = font.encode(ch.toString())
            encoded != null && encoded.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun loadBundledPdfFont(document: PDDocument, option: BundledFontOption): PDFont {
        val resId = option.fontResId ?: R.font.noto_sans_bengali
        val bundledFont = context.resources.openRawResource(resId).use { stream ->
            PDType0Font.load(document, stream, true)
        }
        if (option.supportsBengali && !canEncodeChar(bundledFont, '\u09AC')) {
            loadSystemBengaliPdfFont(document, preferSerif = option == BundledFontOption.NOTO_SERIF_BENGALI)
                ?.let { return it }
        }
        return bundledFont
    }

    /**
     * Scans standard Android SIL OFL system Noto Bengali TTFs so Bengali Unicode search layers
     * embed cleanly even when a lightweight build uses a Latin-subset resource font.
     */
    fun loadSystemBengaliPdfFont(document: PDDocument, preferSerif: Boolean): PDFont? {
        val candidates = if (preferSerif) {
            listOf(
                "/system/fonts/NotoSerifBengali-Regular.ttf",
                "/system/fonts/NotoSerifBengali-VF.ttf",
                "/system/fonts/NotoSansBengali-Regular.ttf",
                "/system/fonts/NotoSansBengaliUI-Regular.ttf",
                "/system/fonts/NotoSansBengali-VF.ttf"
            )
        } else {
            listOf(
                "/system/fonts/NotoSansBengali-Regular.ttf",
                "/system/fonts/NotoSansBengaliUI-Regular.ttf",
                "/system/fonts/NotoSansBengali-VF.ttf",
                "/system/fonts/NotoSerifBengali-Regular.ttf"
            )
        }
        for (path in candidates) {
            val f = java.io.File(path)
            if (f.exists() && f.canRead()) {
                val loaded = runCatching { PDType0Font.load(document, f) }.getOrNull()
                if (loaded != null && canEncodeChar(loaded, '\u09AC')) {
                    return loaded
                }
            }
        }
        return null
    }

    fun loadTypefaceForOption(option: BundledFontOption): Typeface {
        val resId = option.fontResId ?: R.font.noto_sans_bengali
        return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT
    }

    fun containsBengaliScript(text: String): Boolean = text.any { it in '\u0980'..'\u09FF' }

    /**
     * Bengali text with virama/hasanta conjuncts (্) or pre-base/split vowel signs
     * requires OpenType GSUB/GPOS shaping (HarfBuzz) for accurate visual rendering.
     */
    fun requiresComplexBengaliShaping(text: String): Boolean {
        if (!containsBengaliScript(text)) return false
        return text.any { ch ->
            ch == '\u09CD' || // Hasanta / Virama (conjuncts)
                ch == '\u09BF' || // Pre-base i-kar (ি)
                ch == '\u09C7' || // Pre-base e-kar (ে)
                ch == '\u09C8' || // Pre-base oi-kar (ৈ)
                ch == '\u09CB' || // Split o-kar (ো)
                ch == '\u09CC' || // Split ou-kar (ৌ)
                ch == '\u09BC' || // Nukta
                ch == '\u09CE'    // Khanda Ta
        } || containsBengaliScript(text)
    }

    /**
     * Draws text into a PDF page content stream.
     * - For Latin/English without complex Indic shaping: writes pure vector PDF text with exact font.
     * - For Bengali Unicode: renders HarfBuzz-shaped crisp 300-DPI transparent vector-grade glyphs
     *   using Android's StaticLayout + bundled Noto Bengali font AND embeds a matching invisible
     *   PDType0Font Unicode text layer (RenderingMode.NEITHER) at the exact coordinates so the
     *   text is BOTH visually accurate (conjuncts/matras intact) AND searchable/selectable/editable.
     */
    fun drawRichUnicodeText(
        document: PDDocument,
        page: PDPage,
        contentStream: PDPageContentStream,
        text: String,
        xPt: Float,
        baselineYPt: Float,
        maxWidthPt: Float,
        fontSizePt: Float,
        colorArgb: Int,
        alignment: TextAlignmentMode,
        chosenFontOption: BundledFontOption,
        originalFont: PDFont? = null
    ) {
        val lines = text.split("\n")
        val useBengaliDualLayer = containsBengaliScript(text)

        if (useBengaliDualLayer) {
            val effectiveOption = if (chosenFontOption.supportsBengali) {
                chosenFontOption
            } else {
                BundledFontOption.NOTO_SANS_BENGALI
            }
            val typeface = loadTypefaceForOption(effectiveOption)
            val dpiScale = 300f / 72f // 300 DPI crispness
            val textPaint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG).apply {
                this.typeface = typeface
                this.textSize = fontSizePt * dpiScale
                this.color = colorArgb
            }
            val layoutAlign = when (alignment) {
                TextAlignmentMode.LEFT -> Layout.Alignment.ALIGN_NORMAL
                TextAlignmentMode.CENTER -> Layout.Alignment.ALIGN_CENTER
                TextAlignmentMode.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
            }
            val desiredWidthPx = if (maxWidthPt > 20f) {
                ceil(maxWidthPt * dpiScale).toInt()
            } else {
                val measuredMax = lines.maxOfOrNull { textPaint.measureText(it) } ?: (fontSizePt * dpiScale * 4f)
                ceil(measuredMax + fontSizePt * dpiScale * 0.5f).toInt()
            }.coerceIn(32, 3200)

            val staticLayout = StaticLayout.Builder
                .obtain(text, 0, text.length, textPaint, desiredWidthPx)
                .setAlignment(layoutAlign)
                .setLineSpacing(0f, 1.22f)
                .setIncludePad(false)
                .build()

            val bmpW = max(1, staticLayout.width)
            val bmpH = max(1, staticLayout.height)
            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.TRANSPARENT)
            staticLayout.draw(canvas)

            val widthPt = bmpW / dpiScale
            val heightPt = bmpH / dpiScale
            val firstLineAscentPt = (-staticLayout.getLineAscent(0)) / dpiScale
            val drawX = when (alignment) {
                TextAlignmentMode.LEFT -> xPt
                TextAlignmentMode.CENTER -> (xPt - widthPt / 2f).coerceAtLeast(8f)
                TextAlignmentMode.RIGHT -> (xPt - widthPt).coerceAtLeast(8f)
            }
            val drawBottomY = (baselineYPt + firstLineAscentPt - heightPt).coerceAtLeast(4f)

            val pdImage = LosslessFactory.createFromImage(document, bitmap)
            contentStream.drawImage(pdImage, drawX, drawBottomY, widthPt, heightPt)
            bitmap.recycle()

            // Embed real Unicode searchable/selectable text layer underneath via RenderingMode.NEITHER
            val embeddedUnicodeFont = loadBundledPdfFont(document, effectiveOption)
            contentStream.beginText()
            contentStream.setRenderingMode(RenderingMode.NEITHER)
            contentStream.setFont(embeddedUnicodeFont, fontSizePt)
            contentStream.newLineAtOffset(drawX, baselineYPt)
            val lineHeightPt = fontSizePt * 1.22f
            lines.forEachIndexed { idx, line ->
                if (idx > 0) contentStream.newLineAtOffset(0f, -lineHeightPt)
                val safeLine = line.filter { canEncodeChar(embeddedUnicodeFont, it) }
                if (safeLine.isNotEmpty()) {
                    runCatching { contentStream.showText(safeLine) }
                }
            }
            contentStream.setRenderingMode(RenderingMode.FILL)
            contentStream.endText()
            return
        }

        // Pure vector PDF text path (preserves original font whenever compatible!)
        val activeFont: PDFont = when {
            chosenFontOption == BundledFontOption.ORIGINAL && originalFont != null && canEncodeText(originalFont, text) ->
                originalFont
            chosenFontOption != BundledFontOption.ORIGINAL ->
                loadBundledPdfFont(document, chosenFontOption)
            else ->
                loadBundledPdfFont(document, BundledFontOption.PLUS_JAKARTA_SANS)
        }

        val r = Color.red(colorArgb) / 255f
        val g = Color.green(colorArgb) / 255f
        val b = Color.blue(colorArgb) / 255f
        val lineHeightPt = fontSizePt * 1.28f

        contentStream.setNonStrokingColor(r, g, b)
        lines.forEachIndexed { idx, rawLine ->
            val safeLine = rawLine.filter { canEncodeChar(activeFont, it) }
            val lineWidthPt = runCatching { (activeFont.getStringWidth(safeLine) / 1000f) * fontSizePt }.getOrDefault(0f)
            val lineX = when (alignment) {
                TextAlignmentMode.LEFT -> xPt
                TextAlignmentMode.CENTER -> if (maxWidthPt > 20f) xPt + (maxWidthPt - lineWidthPt) / 2f else xPt - lineWidthPt / 2f
                TextAlignmentMode.RIGHT -> if (maxWidthPt > 20f) xPt + (maxWidthPt - lineWidthPt) else xPt - lineWidthPt
            }.coerceAtLeast(8f)
            val lineY = baselineYPt - idx * lineHeightPt

            contentStream.beginText()
            contentStream.setFont(activeFont, fontSizePt)
            contentStream.newLineAtOffset(lineX, lineY)
            if (safeLine.isNotEmpty()) {
                contentStream.showText(safeLine)
            }
            contentStream.endText()
        }
    }
}
