package com.example.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.blend.BlendMode
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Handles transparent-background signatures (drawn or imported PNG/JPG),
 * highlights, underlines, strikethroughs, freehand vector ink, geometric shapes,
 * PDF sticky notes (PDAnnotationText), and image insertion.
 */
class PdfAnnotationAndSignatureEngine(private val fontEngine: PdfFontEngine) {

    /**
     * Renders drawn signature strokes onto a tightly cropped transparent-background PNG bitmap.
     */
    fun renderStrokesToTransparentBitmap(
        strokes: List<List<Pair<Float, Float>>>,
        canvasWidth: Int,
        canvasHeight: Int,
        inkColorArgb: Int,
        strokeWidthPx: Float
    ): Bitmap? {
        if (strokes.isEmpty() || canvasWidth <= 0 || canvasHeight <= 0) return null
        val fullBmp = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(fullBmp)
        canvas.drawColor(Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorArgb
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = strokeWidthPx
        }

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = 0f
        var maxY = 0f

        for (stroke in strokes) {
            if (stroke.isEmpty()) continue
            val path = Path()
            stroke.forEachIndexed { idx, (x, y) ->
                minX = min(minX, x)
                minY = min(minY, y)
                maxX = max(maxX, x)
                maxY = max(maxY, y)
                if (idx == 0) path.moveTo(x, y) else {
                    val prev = stroke[idx - 1]
                    path.quadTo(prev.first, prev.second, (prev.first + x) / 2f, (prev.second + y) / 2f)
                }
            }
            if (stroke.size == 1) {
                canvas.drawPoint(stroke[0].first, stroke[0].second, paint)
            } else {
                canvas.drawPath(path, paint)
            }
        }

        if (minX == Float.MAX_VALUE) {
            fullBmp.recycle()
            return null
        }

        val pad = (strokeWidthPx * 2.5f).toInt()
        val cropLeft = (minX.toInt() - pad).coerceAtLeast(0)
        val cropTop = (minY.toInt() - pad).coerceAtLeast(0)
        val cropRight = (maxX.toInt() + pad).coerceAtMost(canvasWidth)
        val cropBottom = (maxY.toInt() + pad).coerceAtMost(canvasHeight)
        val cropW = (cropRight - cropLeft).coerceAtLeast(16)
        val cropH = (cropBottom - cropTop).coerceAtLeast(16)

        val cropped = Bitmap.createBitmap(fullBmp, cropLeft, cropTop, cropW, cropH)
        fullBmp.recycle()
        return cropped
    }

    /**
     * Converts light paper backgrounds of imported JPG/PNG signature photos into clean transparency.
     */
    fun removeLightBackground(source: Bitmap, luminanceThreshold: Int = 215): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a == 0) continue
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            if (lum >= luminanceThreshold) {
                pixels[i] = Color.TRANSPARENT
            } else if (lum >= luminanceThreshold - 30) {
                val factor = (luminanceThreshold - lum) / 30f
                val newAlpha = (a * factor).toInt().coerceIn(0, 255)
                pixels[i] = Color.argb(newAlpha, r, g, b)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun saveBitmapAsPng(bitmap: Bitmap, targetFile: File) {
        FileOutputStream(targetFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    fun placeSignatureOrImageOnPage(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        bitmap: Bitmap,
        centerXNorm: Float,
        centerYNormFromTop: Float,
        widthNorm: Float,
        rotationDegrees: Float
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val targetW = (widthNorm * box.width).coerceIn(24f, box.width * 0.92f)
            val aspect = bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
            val targetH = (targetW * aspect).coerceIn(16f, box.height * 0.85f)
            val centerX = (centerXNorm * box.width).coerceIn(targetW / 2f, box.width - targetW / 2f)
            val centerY = ((1f - centerYNormFromTop) * box.height).coerceIn(targetH / 2f, box.height - targetH / 2f)

            val pdImage = LosslessFactory.createFromImage(doc, bitmap)
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.saveGraphicsState()
                val rad = Math.toRadians((-rotationDegrees).toDouble())
                cs.transform(Matrix.getTranslateInstance(centerX, centerY))
                if (rotationDegrees != 0f) {
                    cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
                }
                cs.drawImage(pdImage, -targetW / 2f, -targetH / 2f, targetW, targetH)
                cs.restoreGraphicsState()
            }
            doc.save(pdfFile)
        }
    }

    fun addHighlight(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float,
        colorArgb: Int
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val x = min(leftNorm, rightNorm) * box.width
            val w = (kotlin.math.abs(rightNorm - leftNorm) * box.width).coerceAtLeast(14f)
            val h = (kotlin.math.abs(bottomNorm - topNorm) * box.height).coerceAtLeast(12f)
            val y = box.height - max(topNorm, bottomNorm) * box.height

            val gs = PDExtendedGraphicsState().apply {
                nonStrokingAlphaConstant = 0.36f
                blendMode = BlendMode.MULTIPLY
            }
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.saveGraphicsState()
                cs.setGraphicsStateParameters(gs)
                cs.setNonStrokingColor(
                    Color.red(colorArgb) / 255f,
                    Color.green(colorArgb) / 255f,
                    Color.blue(colorArgb) / 255f
                )
                cs.addRect(x, y, w, h)
                cs.fill()
                cs.restoreGraphicsState()
            }
            doc.save(pdfFile)
        }
    }

    fun addUnderlineOrStrikethrough(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float,
        isStrikethrough: Boolean,
        colorArgb: Int
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val x1 = min(leftNorm, rightNorm) * box.width
            val x2 = max(leftNorm, rightNorm) * box.width
            val yPdf = if (isStrikethrough) {
                box.height - ((topNorm + bottomNorm) / 2f) * box.height
            } else {
                box.height - max(topNorm, bottomNorm) * box.height
            }
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.setStrokingColor(
                    Color.red(colorArgb) / 255f,
                    Color.green(colorArgb) / 255f,
                    Color.blue(colorArgb) / 255f
                )
                cs.setLineWidth(1.8f)
                cs.moveTo(x1, yPdf)
                cs.lineTo(x2, yPdf)
                cs.stroke()
            }
            doc.save(pdfFile)
        }
    }

    fun addFreehandDrawing(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        strokes: List<List<StrokePoint>>,
        colorArgb: Int,
        strokeWidthPt: Float
    ) {
        if (strokes.isEmpty()) return
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.setStrokingColor(
                    Color.red(colorArgb) / 255f,
                    Color.green(colorArgb) / 255f,
                    Color.blue(colorArgb) / 255f
                )
                cs.setLineWidth(strokeWidthPt)
                cs.setLineCapStyle(1) // Round cap
                cs.setLineJoinStyle(1) // Round join

                for (stroke in strokes) {
                    if (stroke.size < 2) continue
                    val first = stroke.first()
                    cs.moveTo(first.xNorm * box.width, (1f - first.yNorm) * box.height)
                    for (i in 1 until stroke.size) {
                        val pt = stroke[i]
                        cs.lineTo(pt.xNorm * box.width, (1f - pt.yNorm) * box.height)
                    }
                    cs.stroke()
                }
            }
            doc.save(pdfFile)
        }
    }

    fun addShape(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        shapeType: ShapeType,
        startXNorm: Float,
        startYNorm: Float,
        endXNorm: Float,
        endYNorm: Float,
        colorArgb: Int,
        strokeWidthPt: Float
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val x1 = startXNorm * box.width
            val y1 = (1f - startYNorm) * box.height
            val x2 = endXNorm * box.width
            val y2 = (1f - endYNorm) * box.height

            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.setStrokingColor(
                    Color.red(colorArgb) / 255f,
                    Color.green(colorArgb) / 255f,
                    Color.blue(colorArgb) / 255f
                )
                cs.setLineWidth(strokeWidthPt)
                when (shapeType) {
                    ShapeType.RECTANGLE -> {
                        val rx = min(x1, x2)
                        val ry = min(y1, y2)
                        cs.addRect(rx, ry, kotlin.math.abs(x2 - x1).coerceAtLeast(10f), kotlin.math.abs(y2 - y1).coerceAtLeast(10f))
                        cs.stroke()
                    }
                    ShapeType.OVAL -> {
                        val cx = (x1 + x2) / 2f
                        val cy = (y1 + y2) / 2f
                        val rx = (kotlin.math.abs(x2 - x1) / 2f).coerceAtLeast(8f)
                        val ry = (kotlin.math.abs(y2 - y1) / 2f).coerceAtLeast(8f)
                        val k = 0.5522848f
                        cs.moveTo(cx + rx, cy)
                        cs.curveTo(cx + rx, cy + ry * k, cx + rx * k, cy + ry, cx, cy + ry)
                        cs.curveTo(cx - rx * k, cy + ry, cx - rx, cy + ry * k, cx - rx, cy)
                        cs.curveTo(cx - rx, cy - ry * k, cx - rx * k, cy - ry, cx, cy - ry)
                        cs.curveTo(cx + rx * k, cy - ry, cx + rx, cy - ry * k, cx + rx, cy)
                        cs.closeAndStroke()
                    }
                    ShapeType.LINE -> {
                        cs.moveTo(x1, y1)
                        cs.lineTo(x2, y2)
                        cs.stroke()
                    }
                    ShapeType.ARROW -> {
                        cs.moveTo(x1, y1)
                        cs.lineTo(x2, y2)
                        val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                        val headLen = 12.0 + strokeWidthPt * 2.0
                        val a1 = angle - PI / 6.0
                        val a2 = angle + PI / 6.0
                        cs.moveTo(x2, y2)
                        cs.lineTo((x2 - headLen * cos(a1)).toFloat(), (y2 - headLen * sin(a1)).toFloat())
                        cs.moveTo(x2, y2)
                        cs.lineTo((x2 - headLen * cos(a2)).toFloat(), (y2 - headLen * sin(a2)).toFloat())
                        cs.stroke()
                    }
                }
            }
            doc.save(pdfFile)
        }
    }

    fun addStickyNote(
        pdfFile: File,
        password: String?,
        pageIndex: Int,
        xNorm: Float,
        yNormFromTop: Float,
        title: String,
        content: String
    ) {
        PDDocument.load(pdfFile, password ?: "").use { doc ->
            val page = doc.getPage(pageIndex)
            val box = page.cropBox ?: page.mediaBox
            val x = (xNorm * box.width).coerceIn(16f, box.width - 36f)
            val y = ((1f - yNormFromTop) * box.height).coerceIn(16f, box.height - 36f)

            // Real PDF sticky-note annotation object
            val note = PDAnnotationText().apply {
                this.titlePopup = title.ifBlank { "Note" }
                this.contents = content
                this.name = PDAnnotationText.NAME_COMMENT
                this.rectangle = PDRectangle(x, y, 22f, 22f)
            }
            page.annotations.add(note)

            // Also render a crisp visual note marker so Android PdfRenderer displays it clearly
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                cs.setNonStrokingColor(0.98f, 0.80f, 0.08f)
                cs.addRect(x, y, 20f, 20f)
                cs.fill()
                cs.setStrokingColor(0.71f, 0.52f, 0.04f)
                cs.setLineWidth(1f)
                cs.addRect(x, y, 20f, 20f)
                cs.stroke()
                cs.moveTo(x + 4f, y + 13f); cs.lineTo(x + 16f, y + 13f)
                cs.moveTo(x + 4f, y + 9f); cs.lineTo(x + 16f, y + 9f)
                cs.moveTo(x + 4f, y + 5f); cs.lineTo(x + 12f, y + 5f)
                cs.stroke()
            }
            doc.save(pdfFile)
        }
    }
}
