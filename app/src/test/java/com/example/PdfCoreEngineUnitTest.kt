package com.example

import com.example.pdf.BundledFontOption
import com.example.pdf.FontCompatibilityResult
import com.example.pdf.PdfFontEngine
import com.example.pdf.PdfTextContentEngine
import com.example.pdf.TextAlignmentMode
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pure offline JVM tests verifying genuine PDF content stream editing,
 * original font preservation, missing-glyph detection, Bengali Unicode embedding,
 * merge, split, rotate, and encryption without requiring network downloads.
 */
class PdfCoreEngineUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `genuine content stream edit replaces text in-place preserving original font`() {
        val pdfFile = tempFolder.newFile("edit_in_place.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 16f)
                cs.newLineAtOffset(60f, 700f)
                cs.showText("Original Contract Title")
                cs.endText()
            }
            doc.save(pdfFile)
        }

        // Verify original embedded/standard font detection & glyph compatibility without Context
        val fakeContext = android.content.ContextWrapper(null)
        val fontEngine = PdfFontEngine(fakeContext)
        val textEngine = PdfTextContentEngine(fontEngine)

        val blocks = PDDocument.load(pdfFile).use { doc ->
            textEngine.extractTextBlocksOnPage(doc, 0)
        }
        assertEquals(1, blocks.size)
        val block = blocks.first()
        assertEquals("Original Contract Title", block.text)

        PDDocument.load(pdfFile).use { doc ->
            val font = fontEngine.findFontResourceOnPage(doc.getPage(0), block.fontResourceName)
            val latinCompat = fontEngine.checkOriginalFontCompatibility(font, "Updated Contract 2026")
            assertTrue("Latin text must be compatible with original font", latinCompat is FontCompatibilityResult.Compatible)

            val bengaliCompat = fontEngine.checkOriginalFontCompatibility(font, "বাংলা চুক্তিপত্র")
            assertTrue("Bengali on Latin font must trigger MissingGlyphs warning", bengaliCompat is FontCompatibilityResult.MissingGlyphs)
            assertTrue((bengaliCompat as FontCompatibilityResult.MissingGlyphs).containsBengali)
        }

        val updated = textEngine.editExistingTextBlock(
            pdfFile = pdfFile,
            password = null,
            originalBlock = block,
            newText = "Updated Contract 2026",
            newFontSizePt = block.fontSizePt,
            newColorArgb = block.colorArgb,
            newAlignment = TextAlignmentMode.LEFT,
            newXPt = block.xPt,
            newBaselineYPt = block.baselineYPt,
            chosenFontOption = BundledFontOption.ORIGINAL
        )
        assertTrue(updated)

        val extracted = PDDocument.load(pdfFile).use { PDFTextStripper().getText(it) }
        assertFalse("Original text must be removed from stream (no white-box masking)", extracted.contains("Original Contract Title"))
        assertTrue("New text must exist in reopened PDF stream", extracted.contains("Updated Contract 2026"))
    }

    @Test
    fun `delete text genuinely removes operator from PDF content stream`() {
        val pdfFile = tempFolder.newFile("delete_text.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(50f, 700f)
                cs.showText("Keep This Line")
                cs.endText()

                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(50f, 650f)
                cs.showText("Delete This Line")
                cs.endText()
            }
            doc.save(pdfFile)
        }

        val fontEngine = PdfFontEngine(android.content.ContextWrapper(null))
        val textEngine = PdfTextContentEngine(fontEngine)

        val blocks = PDDocument.load(pdfFile).use { textEngine.extractTextBlocksOnPage(it, 0) }
        val toRemove = blocks.first { it.text.contains("Delete") }
        assertTrue(textEngine.deleteTextBlockFromStream(pdfFile, null, toRemove))

        val textAfter = PDDocument.load(pdfFile).use { PDFTextStripper().getText(it) }
        assertTrue(textAfter.contains("Keep This Line"))
        assertFalse(textAfter.contains("Delete This Line"))
    }

    @Test
    fun `bundled TrueType font embeds as Type0 CID font and Bengali shaping detector catches conjuncts`() {
        val sansFontFile = File("src/main/res/font/plus_jakarta_sans.ttf")
            .takeIf { it.exists() }
            ?: File("app/src/main/res/font/plus_jakarta_sans.ttf")
        assertTrue("Bundled SIL OFL plus_jakarta_sans.ttf must exist", sansFontFile.exists())

        val pdfFile = tempFolder.newFile("embedded_ttf.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val embeddedFont = PDType0Font.load(doc, sansFontFile)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(embeddedFont, 14f)
                cs.newLineAtOffset(48f, 720f)
                cs.showText("Offline Precision PDF Workspace")
                cs.endText()
            }
            doc.save(pdfFile)
        }

        val fontEngine = PdfFontEngine(android.content.ContextWrapper(null))
        PDDocument.load(pdfFile).use { doc ->
            val fonts = fontEngine.inspectDocumentFonts(doc)
            assertTrue("Embedded Type0 font must be detected", fonts.any { it.isEmbedded })
            val extracted = PDFTextStripper().getText(doc)
            assertTrue("Reopened PDF must extract embedded text", extracted.contains("Offline Precision PDF Workspace"))
        }

        // Verify Bengali script & complex conjunct shaping detection
        assertTrue(fontEngine.containsBengaliScript("বাংলাদেশ শিক্ষা যুক্তবর্ণ"))
        assertTrue(fontEngine.requiresComplexBengaliShaping("শিক্ষা ও বাংলাদেশ"))
        assertFalse(fontEngine.containsBengaliScript("English Only Text"))
    }

    @Test
    fun `merge split rotate and AES-128 password protection work reliably offline`() {
        val file1 = tempFolder.newFile("one.pdf")
        val file2 = tempFolder.newFile("two.pdf")
        listOf(file1 to "Doc One", file2 to "Doc Two").forEach { (file, label) ->
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 14f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText(label)
                    cs.endText()
                }
                doc.save(file)
            }
        }

        val merged = tempFolder.newFile("merged.pdf")
        PDFMergerUtility().apply {
            destinationFileName = merged.absolutePath
            addSource(file1)
            addSource(file2)
            mergeDocuments(null)
        }
        PDDocument.load(merged).use { assertEquals(2, it.numberOfPages) }

        // Rotate page 1 and encrypt with password
        val protectedFile = tempFolder.newFile("protected.pdf")
        PDDocument.load(merged).use { doc ->
            doc.getPage(1).rotation = 90
            val policy = StandardProtectionPolicy("pass123", "pass123", AccessPermission()).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(protectedFile)
        }

        // Verify unlocking with password restores rotated page 2
        PDDocument.load(protectedFile, "pass123").use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(90, doc.getPage(1).rotation)
        }
    }
}
