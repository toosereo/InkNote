package de.inknote.app.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import de.inknote.app.data.AppGraph
import de.inknote.app.data.PageInfo

/** Miniaturansichten von Seiten (für Seitenübersicht und Bibliothek). Nur im Hintergrund aufrufen. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(p: PageInfo, widthPx: Int): Bitmap? = cache.get(key(p, widthPx))

    private fun key(p: PageInfo, widthPx: Int) = "${p.id}@${p.modified}@${p.template}@${p.paperColor}@${p.rotation}@$widthPx"

    fun render(p: PageInfo, widthPx: Int): Bitmap {
        cache.get(key(p, widthPx))?.let { return it }
        val repo = AppGraph.repo
        val s = widthPx / p.width
        val h = (p.height * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(s, s)
        val sink = CanvasSink(c)
        val bg = if (p.pdfIndex >= 0 && p.pdfFile != null) PdfPages.render(p.pdfFile, p.pdfIndex, widthPx, p.rotation) else null
        Renderer.drawPaper(sink, repo.styleOf(p), p.width, p.height, bg)
        Renderer.drawItems(sink, repo.loadItems(p.id))
        cache.put(key(p, widthPx), bmp)
        return bmp
    }
}
