package de.inknote.app.ink

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import de.inknote.app.data.AppGraph
import java.io.File

/** Liest PDF-Seiten mit dem in Android eingebauten PdfRenderer (offline, kein Server). */
object PdfPages {
    private val open = HashMap<String, Pair<ParcelFileDescriptor, PdfRenderer>>()

    private fun renderer(file: String): PdfRenderer {
        open[file]?.let { return it.second }
        val fd = ParcelFileDescriptor.open(File(AppGraph.repo.pdfDir, file), ParcelFileDescriptor.MODE_READ_ONLY)
        val r = PdfRenderer(fd)
        open[file] = fd to r
        return r
    }

    /** Seitengrößen in PDF-Punkten. */
    @Synchronized
    fun sizes(file: String): List<Pair<Float, Float>> {
        val r = renderer(file)
        return List(r.pageCount) { i -> r.openPage(i).use { p -> p.width.toFloat() to p.height.toFloat() } }
    }

    @Synchronized
    fun pageCount(file: String): Int = renderer(file).pageCount

    /** Rendert eine Seite in der gewünschten Breite (Pixel). Drehung in Grad (0/90/180/270). */
    @Synchronized
    fun render(file: String, index: Int, widthPx: Int, rotation: Int = 0): Bitmap? = runCatching {
        val r = renderer(file)
        if (index !in 0 until r.pageCount) return null
        r.openPage(index).use { page ->
            val rotated = rotation % 180 != 0
            val pw = if (rotated) page.height else page.width
            val ph = if (rotated) page.width else page.height
            val w = widthPx.coerceIn(64, 4096)
            val h = (w.toFloat() * ph / pw).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            val m = Matrix()
            val s = w.toFloat() / pw
            m.postScale(s, s)
            if (rotation != 0) {
                // Um die Mitte drehen und wieder in den sichtbaren Bereich schieben
                val cx = page.width * s / 2f; val cy = page.height * s / 2f
                m.postRotate(rotation.toFloat(), cx, cy)
                m.postTranslate(w / 2f - cx, h / 2f - cy)
            }
            page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }.getOrNull()

    @Synchronized
    fun close(file: String) {
        open.remove(file)?.let { runCatching { it.second.close(); it.first.close() } }
    }
}
