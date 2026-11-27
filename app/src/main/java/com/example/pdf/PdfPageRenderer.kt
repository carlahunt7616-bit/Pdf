package com.example.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Thread-safe, memory-bounded Android PdfRenderer engine with LRU bitmap caching
 * so multi-page and large PDF documents render smoothly without OutOfMemoryError.
 */
class PdfPageRenderer {

    private val mutex = Mutex()
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var currentPath: String? = null
    private var currentVersionTag: Long = 0L

    private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8192, 40960)
    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun openDocument(file: File, versionTag: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeLocked()
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfRenderer = PdfRenderer(pfd)
            fileDescriptor = pfd
            renderer = pdfRenderer
            currentPath = file.absolutePath
            currentVersionTag = versionTag
            bitmapCache.evictAll()
            pdfRenderer.pageCount
        }
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int,
        versionTag: Long
    ): Bitmap? = withContext(Dispatchers.IO) {
        val clampedWidth = targetWidthPx.coerceIn(160, 2000)
        val cacheKey = "${file.absolutePath}_${versionTag}_${pageIndex}_$clampedWidth"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        mutex.withLock {
            if (currentPath != file.absolutePath || currentVersionTag != versionTag || renderer == null) {
                closeLocked()
                if (!file.exists()) return@withContext null
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                fileDescriptor = pfd
                renderer = PdfRenderer(pfd)
                currentPath = file.absolutePath
                currentVersionTag = versionTag
                bitmapCache.evictAll()
            }

            val r = renderer ?: return@withContext null
            if (pageIndex !in 0 until r.pageCount) return@withContext null

            r.openPage(pageIndex).use { page ->
                val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                val heightPx = (clampedWidth * aspect).toInt().coerceIn(160, 2800)
                val bitmap = Bitmap.createBitmap(clampedWidth, heightPx, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmapCache.put(cacheKey, bitmap)
                bitmap
            }
        }
    }

    suspend fun invalidateCache() = withContext(Dispatchers.IO) {
        mutex.withLock {
            bitmapCache.evictAll()
            closeLocked()
        }
    }

    private fun closeLocked() {
        runCatching { renderer?.close() }
        runCatching { fileDescriptor?.close() }
        renderer = null
        fileDescriptor = null
        currentPath = null
    }
}
