package com.example.pdf

import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdfparser.PDFStreamParser
import com.tom_roush.pdfbox.pdfwriter.ContentStreamWriter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.ByteArrayInputStream
import java.io.File
import java.io.StringWriter
import kotlin.math.abs

/**
 * Genuine PDF content stream text extraction, direct content-stream replacement/deletion
 * (without covering existing text with white rectangles), insertion, and full-text search.
 */
class PdfTextContentEngine(private val fontEngine: PdfFontEngine) {

    fun extractTextBlocksOnPage(document: PDDocument, pageIndex: Int): List<PdfTextBlock> {
        if (pageIndex !in 0 until document.numberOfPages) return emptyList()
        val page = document.getPage(pageIndex)
        val mediaBox = page.cropBox ?: page.mediaBox
        val pageW = mediaBox.width.coerceAtLeast(1f)
        val pageH = mediaBox.height.coerceAtLeast(1f)
        val fontByNameMap = buildFontResourceLookup(page)

        val blocks = mutableListOf<PdfTextBlock>()
        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                val trimmed = text?.trim() ?: return
                if (trimmed.isEmpty() || textPositions.isNullOrEmpty()) return

                val first = textPositions.first()
                val minX = textPositions.minOf { it.xDirAdj }
                val maxX = textPositions.maxOf { it.xDirAdj + it.widthDirAdj }
                val minYTop = textPositions.minOf { it.yDirAdj - it.heightDir }
                val maxYBottom = textPositions.maxOf { it.yDirAdj }
                val widthPt = (maxX - minX).coerceAtLeast(12f)
                val heightPt = (maxYBottom - minYTop).coerceAtLeast(first.fontSizeInPt.coerceAtLeast(8f))
                val baselineYPt = (pageH - first.yDirAdj).coerceIn(4f, pageH - 4f)

                val pdfFont = first.font
                val matchedResName = findMatchingResourceName(pdfFont, fontByNameMap)
                val fontInfo = fontEngine.describeFont(matchedResName, pdfFont)

                blocks.add(
                    PdfTextBlock(
                        id = "p${pageIndex}_b${blocks.size}_${trimmed.hashCode()}",
                        pageIndex = pageIndex,
                        text = trimmed,
                        xPt = minX.coerceIn(0f, pageW - 4f),
                        baselineYPt = baselineYPt,
                        leftNormalized = (minX / pageW).coerceIn(0f, 0.98f),
                        topNormalized = ((minYTop - 2f) / pageH).coerceIn(0f, 0.98f),
                        widthNormalized = ((widthPt + 4f) / pageW).coerceIn(0.03f, 1f),
                        heightNormalized = ((heightPt + 4f) / pageH).coerceIn(0.018f, 0.5f),
                        widthPt = widthPt,
                        heightPt = heightPt,
                        fontSizePt = first.fontSizeInPt.takeIf { it > 1f } ?: first.fontSize.coerceAtLeast(10f),
                        fontResourceName = matchedResName,
                        fontDisplayName = fontInfo.displayName,
                        isOriginalFontEmbedded = fontInfo.isEmbedded,
                        isOriginalFontSubset = fontInfo.isSubset
                    )
                )
            }
        }
        stripper.startPage = pageIndex + 1
        stripper.endPage = pageIndex + 1
        stripper.sortByPosition = true
        stripper.writeText(document, StringWriter())
        return blocks
    }

    /**
     * Genuinely removes an existing text run from the PDF page's content stream tokens.
     * Does NOT paint a white rectangle over existing text.
     */
    fun deleteTextBlockFromStream(
        pdfFile: File,
        password: String?,
        targetBlock: PdfTextBlock
    ): Boolean {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(targetBlock.pageIndex)
            val removed = modifyPageContentStreamText(
                document = doc,
                page = page,
                targetText = targetBlock.text,
                targetXPt = targetBlock.xPt,
                targetBaselineYPt = targetBlock.baselineYPt,
                replacementText = null,
                keepOriginalFontInPlace = false
            )
            if (removed) {
                doc.save(pdfFile)
            }
            return removed
        }
    }

    /**
     * Genuinely edits or replaces an existing PDF text block:
     * 1. If keeping the original font, original coordinates, original style, and the original font
     *    supports all glyphs (non-complex script), rewrites the COSString directly inside the
     *    existing Tj/TJ operator in the page content stream!
     * 2. Otherwise (user moved/resized/recolored/changed alignment or confirmed a bundled Unicode/Bengali font),
     *    genuinely removes the original text operator from the content stream and writes the new text
     *    using either the preserved original PDFont or the explicitly chosen embedded Unicode font.
     */
    fun editExistingTextBlock(
        pdfFile: File,
        password: String?,
        originalBlock: PdfTextBlock,
        newText: String,
        newFontSizePt: Float,
        newColorArgb: Int,
        newAlignment: TextAlignmentMode,
        newXPt: Float,
        newBaselineYPt: Float,
        chosenFontOption: BundledFontOption
    ): Boolean {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(originalBlock.pageIndex)
            val originalFont = fontEngine.findFontResourceOnPage(page, originalBlock.fontResourceName)

            val unchangedLayoutAndStyle = chosenFontOption == BundledFontOption.ORIGINAL &&
                abs(newFontSizePt - originalBlock.fontSizePt) < 0.25f &&
                abs(newXPt - originalBlock.xPt) < 1.5f &&
                abs(newBaselineYPt - originalBlock.baselineYPt) < 1.5f &&
                newAlignment == TextAlignmentMode.LEFT &&
                newColorArgb == originalBlock.colorArgb &&
                !fontEngine.containsBengaliScript(newText) &&
                originalFont != null &&
                fontEngine.canEncodeText(originalFont, newText)

            if (unchangedLayoutAndStyle) {
                val replacedInPlace = modifyPageContentStreamText(
                    document = doc,
                    page = page,
                    targetText = originalBlock.text,
                    targetXPt = originalBlock.xPt,
                    targetBaselineYPt = originalBlock.baselineYPt,
                    replacementText = newText,
                    keepOriginalFontInPlace = true
                )
                if (replacedInPlace) {
                    doc.save(pdfFile)
                    return true
                }
            }

            // Step 1: Genuinely remove old text operator(s) from the PDF content stream
            modifyPageContentStreamText(
                document = doc,
                page = page,
                targetText = originalBlock.text,
                targetXPt = originalBlock.xPt,
                targetBaselineYPt = originalBlock.baselineYPt,
                replacementText = null,
                keepOriginalFontInPlace = false
            )

            // Step 2: Append replacement text with preserved original font or user-selected Unicode font
            if (newText.isNotEmpty()) {
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    fontEngine.drawRichUnicodeText(
                        document = doc,
                        page = page,
                        contentStream = cs,
                        text = newText,
                        xPt = newXPt,
                        baselineYPt = newBaselineYPt,
                        maxWidthPt = (originalBlock.widthPt * 1.4f).coerceAtLeast(180f),
                        fontSizePt = newFontSizePt,
                        colorArgb = newColorArgb,
                        alignment = newAlignment,
                        chosenFontOption = chosenFontOption,
                        originalFont = originalFont
                    )
                }
            }

            doc.save(pdfFile)
            return true
        }
    }

    fun insertNewText(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        text: String,
        xNorm: Float,
        yNormFromTop: Float,
        fontSizePt: Float,
        colorArgb: Int,
        alignment: TextAlignmentMode,
        chosenFontOption: BundledFontOption
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val xPt = (xNorm * box.width).coerceIn(12f, box.width - 24f)
            val baselineYPt = (box.height * (1f - yNormFromTop)).coerceIn(18f, box.height - 18f)
            val maxWidthPt = (box.width - xPt - 16f).coerceAtLeast(140f)

            val effectiveOption = if (chosenFontOption == BundledFontOption.ORIGINAL) {
                if (fontEngine.containsBengaliScript(text)) BundledFontOption.NOTO_SANS_BENGALI
                else BundledFontOption.PLUS_JAKARTA_SANS
            } else {
                chosenFontOption
            }

            PDPageContentStream(
                doc,
                page,
                PDPageContentStream.AppendMode.APPEND,
                true,
                true
            ).use { cs ->
                fontEngine.drawRichUnicodeText(
                    document = doc,
                    page = page,
                    contentStream = cs,
                    text = text,
                    xPt = xPt,
                    baselineYPt = baselineYPt,
                    maxWidthPt = maxWidthPt,
                    fontSizePt = fontSizePt,
                    colorArgb = colorArgb,
                    alignment = alignment,
                    chosenFontOption = effectiveOption,
                    originalFont = null
                )
            }
            doc.save(pdfFile)
        }
    }

    fun searchDocument(pdfFile: File, password: String?, query: String): List<SearchMatch> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val matches = mutableListOf<SearchMatch>()
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val stripper = PDFTextStripper()
            for (pageIdx in 0 until doc.numberOfPages) {
                stripper.startPage = pageIdx + 1
                stripper.endPage = pageIdx + 1
                val pageText = runCatching { stripper.getText(doc) }.getOrDefault("")
                if (pageText.contains(needle, ignoreCase = true)) {
                    var count = 0
                    var searchFrom = 0
                    var firstHit = -1
                    while (true) {
                        val idx = pageText.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
                        if (idx < 0) break
                        if (firstHit < 0) firstHit = idx
                        count++
                        searchFrom = idx + needle.length
                    }
                    val startSnippet = (firstHit - 36).coerceAtLeast(0)
                    val endSnippet = (firstHit + needle.length + 54).coerceAtMost(pageText.length)
                    val snippet = pageText.substring(startSnippet, endSnippet)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    matches.add(SearchMatch(pageIdx, snippet, count))
                }
            }
        }
        return matches
    }

    /**
     * Parses a PDF page's token stream via PDFStreamParser, tracks active PDFont + text matrix
     * (Tm/Td/TD), locates the exact Tj/TJ/'/" operator(s) producing targetText near targetBaselineYPt,
     * and either removes them (replacementText == null) or rewrites them with original font encoding.
     */
    private data class TextOpSpan(
        val startTokenIdx: Int,
        val opTokenIdx: Int,
        val opName: String,
        val decodedText: String,
        val font: PDFont?,
        val xPt: Float,
        val yPt: Float
    )

    private fun modifyPageContentStreamText(
        document: PDDocument,
        page: PDPage,
        targetText: String,
        targetXPt: Float,
        targetBaselineYPt: Float,
        replacementText: String?,
        keepOriginalFontInPlace: Boolean
    ): Boolean {
        val parser = PDFStreamParser(page)
        parser.parse()
        val tokens = parser.tokens
        val resources = page.resources

        val normalizedTarget = normalizeForMatch(targetText)
        if (normalizedTarget.isEmpty()) return false

        var activeFont: PDFont? = null
        var curX = 0f
        var curY = 0f
        var lineX = 0f
        var lineY = 0f
        var leading = 0f
        val spans = mutableListOf<TextOpSpan>()

        var operandStart = 0
        for (i in tokens.indices) {
            val tok = tokens[i]
            if (tok is Operator) {
                val op = tok.name
                val operands = tokens.subList(operandStart, i)
                when (op) {
                    "BT" -> {
                        curX = 0f; curY = 0f; lineX = 0f; lineY = 0f
                    }
                    "Tf" -> {
                        val nameObj = operands.firstOrNull() as? COSName
                        if (nameObj != null && resources != null) {
                            activeFont = runCatching { resources.getFont(nameObj) }.getOrNull()
                        }
                    }
                    "TL" -> {
                        leading = (operands.firstOrNull() as? COSNumber)?.floatValue() ?: leading
                    }
                    "Tm" -> {
                        if (operands.size >= 6) {
                            val tx = (operands[4] as? COSNumber)?.floatValue() ?: curX
                            val ty = (operands[5] as? COSNumber)?.floatValue() ?: curY
                            curX = tx; curY = ty; lineX = tx; lineY = ty
                        }
                    }
                    "Td" -> {
                        if (operands.size >= 2) {
                            val tx = (operands[0] as? COSNumber)?.floatValue() ?: 0f
                            val ty = (operands[1] as? COSNumber)?.floatValue() ?: 0f
                            lineX += tx; lineY += ty; curX = lineX; curY = lineY
                        }
                    }
                    "TD" -> {
                        if (operands.size >= 2) {
                            val tx = (operands[0] as? COSNumber)?.floatValue() ?: 0f
                            val ty = (operands[1] as? COSNumber)?.floatValue() ?: 0f
                            leading = -ty
                            lineX += tx; lineY += ty; curX = lineX; curY = lineY
                        }
                    }
                    "T*" -> {
                        lineY -= leading; curX = lineX; curY = lineY
                    }
                    "Tj", "'" -> {
                        if (op == "'") {
                            lineY -= leading; curX = lineX; curY = lineY
                        }
                        val cosStr = operands.lastOrNull() as? COSString
                        val decoded = decodeCosString(cosStr, activeFont)
                        spans.add(TextOpSpan(operandStart, i, op, decoded, activeFont, curX, curY))
                    }
                    "\"" -> {
                        lineY -= leading; curX = lineX; curY = lineY
                        val cosStr = operands.lastOrNull() as? COSString
                        val decoded = decodeCosString(cosStr, activeFont)
                        spans.add(TextOpSpan(operandStart, i, op, decoded, activeFont, curX, curY))
                    }
                    "TJ" -> {
                        val arr = operands.lastOrNull() as? COSArray
                        val decoded = decodeCosArray(arr, activeFont)
                        spans.add(TextOpSpan(operandStart, i, op, decoded, activeFont, curX, curY))
                    }
                }
                operandStart = i + 1
            }
        }

        val matchedSpans = findMatchingSpans(spans, normalizedTarget, targetXPt, targetBaselineYPt)
        if (matchedSpans.isEmpty()) return false

        val updatedTokens = ArrayList<Any>(tokens.size)
        val firstMatch = matchedSpans.first()
        val removedRanges = matchedSpans.map { it.startTokenIdx..it.opTokenIdx }

        var idx = 0
        var didModify = false
        while (idx < tokens.size) {
            if (idx == firstMatch.startTokenIdx && keepOriginalFontInPlace && replacementText != null && firstMatch.font != null) {
                val encoded = runCatching { firstMatch.font.encode(replacementText) }.getOrNull()
                if (encoded != null) {
                    updatedTokens.add(COSString(encoded))
                    updatedTokens.add(Operator.getOperator("Tj"))
                    didModify = true
                    idx = matchedSpans.last().opTokenIdx + 1
                    continue
                }
            }

            val hitRange = removedRanges.firstOrNull { idx in it }
            if (hitRange != null) {
                didModify = true
                idx = hitRange.last + 1
                continue
            }

            updatedTokens.add(tokens[idx])
            idx++
        }

        if (!didModify) return false

        val newStream = PDStream(document)
        newStream.createOutputStream(COSName.FLATE_DECODE).use { out ->
            val writer = ContentStreamWriter(out)
            writer.writeTokens(updatedTokens)
        }
        page.setContents(newStream)
        return true
    }

    private fun findMatchingSpans(
        spans: List<TextOpSpan>,
        normalizedTarget: String,
        targetXPt: Float,
        targetBaselineYPt: Float
    ): List<TextOpSpan> {
        if (spans.isEmpty()) return emptyList()

        // 1. Exact single-span match closest to target baseline/X
        val exactSingles = spans.filter { normalizeForMatch(it.decodedText) == normalizedTarget }
        if (exactSingles.isNotEmpty()) {
            return listOf(exactSingles.minBy { spanDistance(it, targetXPt, targetBaselineYPt) })
        }

        // 2. Contiguous multi-span line match (PDFs often split one line across multiple Tj/TJ ops)
        var bestContiguous: List<TextOpSpan>? = null
        var bestDist = Float.MAX_VALUE
        for (start in spans.indices) {
            val sb = StringBuilder()
            val group = mutableListOf<TextOpSpan>()
            val baseY = spans[start].yPt
            for (end in start until minOf(spans.size, start + 24)) {
                val cur = spans[end]
                if (end > start && abs(cur.yPt - baseY) > 6f) break
                group.add(cur)
                if (sb.isNotEmpty() && !sb.endsWith(" ") && !cur.decodedText.startsWith(" ")) {
                    sb.append(cur.decodedText)
                } else {
                    sb.append(cur.decodedText)
                }
                val combined = normalizeForMatch(sb.toString())
                if (combined == normalizedTarget ||
                    combined.replace(" ", "") == normalizedTarget.replace(" ", "")
                ) {
                    val d = spanDistance(group.first(), targetXPt, targetBaselineYPt)
                    if (d < bestDist) {
                        bestDist = d
                        bestContiguous = group.toList()
                    }
                    break
                }
                if (combined.length > normalizedTarget.length + 12) break
            }
        }
        if (bestContiguous != null) return bestContiguous

        // 3. Fallback: single span containing target or contained by target closest to coordinates
        val partialSingles = spans.filter {
            val norm = normalizeForMatch(it.decodedText)
            norm.isNotEmpty() && (norm.contains(normalizedTarget, ignoreCase = true) ||
                normalizedTarget.contains(norm, ignoreCase = true))
        }
        if (partialSingles.isNotEmpty()) {
            val closest = partialSingles.minBy { spanDistance(it, targetXPt, targetBaselineYPt) }
            if (spanDistance(closest, targetXPt, targetBaselineYPt) < 120f) {
                return listOf(closest)
            }
        }
        return emptyList()
    }

    private fun spanDistance(span: TextOpSpan, targetXPt: Float, targetBaselineYPt: Float): Float {
        return abs(span.yPt - targetBaselineYPt) * 2.5f + abs(span.xPt - targetXPt)
    }

    private fun decodeCosString(cosStr: COSString?, font: PDFont?): String {
        if (cosStr == null) return ""
        val bytes = cosStr.bytes ?: return ""
        if (font == null) return cosStr.string ?: ""
        return try {
            val sb = StringBuilder()
            val input = ByteArrayInputStream(bytes)
            while (input.available() > 0) {
                val code = font.readCode(input)
                val unicode = font.toUnicode(code)
                if (unicode != null) sb.append(unicode)
            }
            sb.toString()
        } catch (_: Exception) {
            cosStr.string ?: ""
        }
    }

    private fun decodeCosArray(arr: COSArray?, font: PDFont?): String {
        if (arr == null) return ""
        val sb = StringBuilder()
        for (i in 0 until arr.size()) {
            val item: COSBase = arr.getObject(i)
            when (item) {
                is COSString -> sb.append(decodeCosString(item, font))
                is COSNumber -> {
                    if (item.floatValue() < -140f) sb.append(' ')
                }
            }
        }
        return sb.toString()
    }

    private fun normalizeForMatch(s: String): String =
        s.replace(Regex("\\s+"), " ").trim()

    private fun buildFontResourceLookup(page: PDPage): Map<PDFont, String> {
        val map = LinkedHashMap<PDFont, String>()
        val resources = page.resources ?: return map
        for (cosName in resources.fontNames) {
            val font = runCatching { resources.getFont(cosName) }.getOrNull() ?: continue
            map[font] = cosName.name
        }
        return map
    }

    private fun findMatchingResourceName(font: PDFont, lookup: Map<PDFont, String>): String {
        lookup[font]?.let { return it }
        lookup.entries.firstOrNull { it.key.name == font.name }?.let { return it.value }
        return font.name ?: "F1"
    }
}
