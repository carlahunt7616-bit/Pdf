package com.example.pdf

import androidx.annotation.FontRes
import com.example.R

data class PdfFontInfo(
    val resourceName: String,
    val rawName: String,
    val displayName: String,
    val fontType: String,
    val isEmbedded: Boolean,
    val isSubset: Boolean,
    val supportsLatin: Boolean,
    val supportsBengali: Boolean
)

data class PdfTextBlock(
    val id: String,
    val pageIndex: Int,
    val text: String,
    val xPt: Float,
    val baselineYPt: Float, // PDF bottom-up baseline Y in points
    val topNormalized: Float, // 0..1 from top of page for UI overlay
    val leftNormalized: Float, // 0..1 from left of page for UI overlay
    val widthNormalized: Float,
    val heightNormalized: Float,
    val widthPt: Float,
    val heightPt: Float,
    val fontSizePt: Float,
    val fontResourceName: String,
    val fontDisplayName: String,
    val isOriginalFontEmbedded: Boolean,
    val isOriginalFontSubset: Boolean,
    val colorArgb: Int = 0xFF0F172A.toInt()
)

data class PdfPageInfo(
    val pageIndex: Int,
    val widthPt: Float,
    val heightPt: Float,
    val rotation: Int,
    val textCharCount: Int,
    val imageCount: Int,
    val isLikelyScanned: Boolean,
    val fonts: List<PdfFontInfo>
)

data class PdfDocumentMetadata(
    val fileName: String,
    val localFilePath: String,
    val originalUriString: String?,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val isEncrypted: Boolean,
    val pages: List<PdfPageInfo>,
    val embeddedFonts: List<PdfFontInfo>
)

sealed class FontCompatibilityResult {
    data class Compatible(
        val fontName: String,
        val requiresComplexShaping: Boolean
    ) : FontCompatibilityResult()

    data class MissingGlyphs(
        val originalFontName: String,
        val isSubset: Boolean,
        val missingCharacters: List<Char>,
        val containsBengali: Boolean
    ) : FontCompatibilityResult()
}

enum class BundledFontOption(
    val displayName: String,
    val subtitle: String,
    @FontRes val fontResId: Int?,
    val supportsBengali: Boolean
) {
    ORIGINAL(
        displayName = "Preserve Original Font",
        subtitle = "Keep embedded PDF font unchanged",
        fontResId = null,
        supportsBengali = false
    ),
    NOTO_SANS_BENGALI(
        displayName = "Noto Sans Bengali",
        subtitle = "SIL OFL • Bengali & English Sans",
        fontResId = R.font.noto_sans_bengali,
        supportsBengali = true
    ),
    NOTO_SERIF_BENGALI(
        displayName = "Noto Serif Bengali",
        subtitle = "SIL OFL • Bengali & English Serif",
        fontResId = R.font.noto_serif_bengali,
        supportsBengali = true
    ),
    PLUS_JAKARTA_SANS(
        displayName = "Plus Jakarta Sans",
        subtitle = "SIL OFL • Modern English Sans",
        fontResId = R.font.plus_jakarta_sans,
        supportsBengali = false
    ),
    NOTO_SERIF(
        displayName = "Noto Serif",
        subtitle = "SIL OFL • Editorial English Serif",
        fontResId = R.font.noto_serif,
        supportsBengali = false
    ),
    JETBRAINS_MONO(
        displayName = "JetBrains Mono",
        subtitle = "SIL OFL • Monospace",
        fontResId = R.font.jetbrains_mono,
        supportsBengali = false
    )
}

enum class EditorTool(val label: String) {
    SELECT("Select"),
    EDIT_TEXT("Edit Text"),
    ADD_TEXT("Add Text"),
    SIGNATURE("Signature"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKETHROUGH("Strike"),
    DRAW("Draw"),
    SHAPES("Shapes"),
    NOTE("Note"),
    IMAGE("Image")
}

enum class TextAlignmentMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class ShapeType(val label: String) {
    RECTANGLE("Rectangle"),
    OVAL("Oval"),
    LINE("Line"),
    ARROW("Arrow")
}

enum class PageNumberPosition(val label: String) {
    BOTTOM_CENTER("Bottom Center"),
    BOTTOM_RIGHT("Bottom Right"),
    TOP_RIGHT("Top Right"),
    TOP_CENTER("Top Center")
}

data class SearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val occurrencesOnPage: Int
)

data class StrokePoint(val xNorm: Float, val yNorm: Float)

data class CompressionResult(
    val outputFilePath: String,
    val originalBytes: Long,
    val compressedBytes: Long
) {
    val savedPercent: Int
        get() = if (originalBytes <= 0L) 0 else (((originalBytes - compressedBytes) * 100L) / originalBytes).toInt().coerceIn(0, 99)
}

data class OcrPackStatus(
    val engInstalled: Boolean,
    val benInstalled: Boolean,
    val tessDataDirPath: String
)

data class OcrPageResult(
    val pageIndex: Int,
    val language: String,
    val text: String,
    val confidence: Int,
    val durationMs: Long
)
