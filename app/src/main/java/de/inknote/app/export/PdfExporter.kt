package de.inknote.app.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import de.inknote.app.data.AppGraph
import de.inknote.app.data.Doc
import de.inknote.app.data.DocKind
import de.inknote.app.data.PageInfo
import de.inknote.app.data.newId
import de.inknote.app.ink.DrawSink
import de.inknote.app.ink.ImageCache
import de.inknote.app.ink.PdfPages
import de.inknote.app.ink.Renderer
import de.inknote.app.ink.TextLayouts
import de.inknote.app.model.ImageItem
import de.inknote.app.model.PageStyle
import de.inknote.app.model.Template
import de.inknote.app.model.TextItem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlinx.coroutines.launch

/** PDF-Import (offline, Android PdfRenderer + PDFBox für Text). */
object PdfImport {
    private var inited = false
    fun init(context: Context) { if (!inited) { PDFBoxResourceLoader.init(context.applicationContext); inited = true } }

    /** Kopiert eine PDF in den App-Speicher. Gibt den Dateinamen zurück. */
    fun copyIn(context: Context, uri: Uri): String {
        val name = newId() + ".pdf"
        context.contentResolver.openInputStream(uri)?.use { ins -> File(AppGraph.repo.pdfDir, name).outputStream().use { ins.copyTo(it) } }
            ?: error("Datei nicht lesbar")
        // Prüfen, ob Android die PDF öffnen kann (z. B. nicht passwortgeschützt)
        try { PdfPages.pageCount(name) } catch (e: Exception) {
            File(AppGraph.repo.pdfDir, name).delete()
            throw IllegalStateException("Diese PDF kann nicht geöffnet werden (evtl. passwortgeschützt oder beschädigt).")
        }
        return name
    }

    fun displayName(context: Context, uri: Uri): String {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0)
            }
        }
        return (name ?: "PDF").removeSuffix(".pdf").removeSuffix(".PDF")
    }

    private fun pagesFor(docId: String, file: String, startPos: Int): List<PageInfo> {
        val sizes = PdfPages.sizes(file)
        val now = System.currentTimeMillis()
        return sizes.mapIndexed { i, (w, h) ->
            PageInfo(
                id = newId(), docId = docId, position = startPos + i, width = 1000f, height = 1000f * h / w,
                template = Template.BLANK.ordinal, paperColor = 0xFFFFFFFF.toInt(), lineColor = 0xFFCFDCEA.toInt(),
                spacing = 34f, margin = 60f, pdfIndex = i, pdfFile = file, modified = now,
            )
        }
    }

    /** Neues PDF-Dokument aus einer Datei. */
    suspend fun importAsDoc(context: Context, uri: Uri, folderId: String?): Doc {
        init(context)
        val file = copyIn(context, uri)
        val now = System.currentTimeMillis()
        val doc = Doc(newId(), folderId, displayName(context, uri), DocKind.PDF, 0, 0xFFD2604A.toInt(), created = now, modified = now, opened = now, pdfFile = file)
        val repo = AppGraph.repo
        repo.dao.upsertDoc(doc)
        val pages = pagesFor(doc.id, file, 0)
        repo.dao.upsertPages(pages)
        repo.updateDoc(doc.id) { it.copy(pageCount = pages.size) }
        // PDF-Text für die Suche im Hintergrund auslesen – das Öffnen wartet nicht darauf
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { indexText(doc.id, file, pages) }
        return doc
    }

    /** Hängt die Seiten einer weiteren PDF an ein Dokument an (PDFs zusammenführen). */
    suspend fun appendTo(context: Context, uri: Uri, docId: String): Int {
        init(context)
        val file = copyIn(context, uri)
        val repo = AppGraph.repo
        val existing = repo.dao.pages(docId).size
        val pages = pagesFor(docId, file, existing)
        repo.insertPages(docId, existing, pages)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { indexText(docId, file, pages) }
        return pages.size
    }

    /** PDF-Text für die Suche speichern. */
    private suspend fun indexText(docId: String, file: String, pages: List<PageInfo>) {
        runCatching {
            PDDocument.load(File(AppGraph.repo.pdfDir, file)).use { pd ->
                val stripper = PDFTextStripper()
                pages.forEach { p ->
                    stripper.startPage = p.pdfIndex + 1
                    stripper.endPage = p.pdfIndex + 1
                    val text = stripper.getText(pd).trim()
                    if (text.isNotEmpty()) AppGraph.repo.setSearchText(docId, p.id, 2, text)
                }
            }
        }
    }
}

/** Zeichnet in eine PDF-Seite (Vektoren). Koordinaten wie auf dem Bildschirm (y nach unten). */
class PdfSink(private val doc: PDDocument, private val cs: PDPageContentStream) : DrawSink {
    private val states = HashMap<Int, PDExtendedGraphicsState>()

    private fun color(c: Int, stroke: Boolean) {
        val r = ((c shr 16) and 0xFF) / 255f; val g = ((c shr 8) and 0xFF) / 255f; val b = (c and 0xFF) / 255f
        if (stroke) cs.setStrokingColor(r, g, b) else cs.setNonStrokingColor(r, g, b)
        val a = ((c ushr 24) and 0xFF)
        val bucket = (a / 8) * 8
        val gs = states.getOrPut(bucket) {
            PDExtendedGraphicsState().apply { strokingAlphaConstant = bucket / 255f; nonStrokingAlphaConstant = bucket / 255f }
        }
        cs.setGraphicsStateParameters(gs)
    }

    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        color(color, true); cs.setLineWidth(width); cs.setLineCapStyle(1)
        cs.moveTo(x1, y1); cs.lineTo(x2, y2); cs.stroke()
    }

    override fun quad(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, width: Float, color: Int) {
        color(color, true); cs.setLineWidth(width); cs.setLineCapStyle(1)
        cs.moveTo(x0, y0)
        cs.curveTo(x0 + 2f / 3f * (cx - x0), y0 + 2f / 3f * (cy - y0), x1 + 2f / 3f * (cx - x1), y1 + 2f / 3f * (cy - y1), x1, y1)
        cs.stroke()
    }

    override fun polyline(pts: FloatArray, stride: Int, n: Int, width: Float, color: Int, squareCap: Boolean) {
        if (n <= 0) return
        color(color, true); cs.setLineWidth(width); cs.setLineCapStyle(if (squareCap) 2 else 1); cs.setLineJoinStyle(1)
        cs.moveTo(pts[0], pts[1])
        if (n == 1) cs.lineTo(pts[0] + 0.1f, pts[1])
        var px = pts[0]; var py = pts[1]
        for (i in 1 until n - 1) {
            val cx = pts[i * stride]; val cy = pts[i * stride + 1]
            val mx = (cx + pts[(i + 1) * stride]) / 2f; val my = (cy + pts[(i + 1) * stride + 1]) / 2f
            cs.curveTo(px + 2f / 3f * (cx - px), py + 2f / 3f * (cy - py), mx + 2f / 3f * (cx - mx), my + 2f / 3f * (cy - my), mx, my)
            px = mx; py = my
        }
        if (n > 1) cs.lineTo(pts[(n - 1) * stride], pts[(n - 1) * stride + 1])
        cs.stroke()
    }

    override fun fillCircle(x: Float, y: Float, r: Float, color: Int) {
        color(color, false)
        val k = 0.5523f * r
        cs.moveTo(x + r, y)
        cs.curveTo(x + r, y + k, x + k, y + r, x, y + r)
        cs.curveTo(x - k, y + r, x - r, y + k, x - r, y)
        cs.curveTo(x - r, y - k, x - k, y - r, x, y - r)
        cs.curveTo(x + k, y - r, x + r, y - k, x + r, y)
        cs.fill()
    }

    override fun fillRect(l: Float, t: Float, r: Float, b: Float, color: Int) {
        color(color, false); cs.addRect(l, t, r - l, b - t); cs.fill()
    }

    override fun strokeRect(l: Float, t: Float, r: Float, b: Float, width: Float, color: Int) {
        color(color, true); cs.setLineWidth(width); cs.addRect(l, t, r - l, b - t); cs.stroke()
    }

    override fun label(x: Float, y: Float, text: String, size: Float, color: Int, bold: Boolean) {
        color(color, false)
        val safe = text.map { if (it.code in 32..255) it else '?' }.joinToString("")
        runCatching {
            cs.beginText()
            cs.setFont(if (bold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, size)
            cs.setTextMatrix(Matrix(1f, 0f, 0f, -1f, x, y))
            cs.showText(safe)
            cs.endText()
        }
    }

    /** Textfelder werden scharf gerastert (3-fach) eingebettet. */
    override fun text(item: TextItem) {
        val scale = 3f
        val layout = TextLayouts.layout(item)
        val w = ((item.w + 20f) * scale).toInt().coerceAtLeast(1)
        val h = ((item.h + 12f) * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.scale(scale, scale)
        if (item.bg != 0) {
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = item.bg }
            c.drawRoundRect(0f, 0f, item.w + 20f, item.h + 12f, 10f, 10f, p)
        }
        c.translate(10f, 10f)
        layout.draw(c)
        placeImage(LosslessFactory.createFromImage(doc, bmp), item.x - 10f, item.y - 6f, item.w + 20f, item.h + 12f, item.rotation)
        bmp.recycle()
    }

    override fun image(item: ImageItem) {
        val src = ImageCache.get(item.file, 2400) ?: return
        val r = Rect((item.cropL * src.width).toInt(), (item.cropT * src.height).toInt(), (item.cropR * src.width).toInt(), (item.cropB * src.height).toInt())
        val cropped = Bitmap.createBitmap(src, r.left, r.top, r.width().coerceAtLeast(1), r.height().coerceAtLeast(1))
        placeImage(JPEGFactory.createFromImage(doc, cropped, 0.9f), item.x, item.y, item.w, item.h, item.rotation)
        if (item.caption.isNotBlank()) label(item.x, item.y + item.h + 26f, item.caption, 20f, 0xFF555555.toInt())
    }

    override fun bitmap(bmp: Bitmap, l: Float, t: Float, r: Float, b: Float) {
        placeImage(JPEGFactory.createFromImage(doc, bmp, 0.92f), l, t, r - l, b - t, 0f)
    }

    /** Bild in einem (gedrehten) Rechteck platzieren. Wegen der gespiegelten y-Achse wird das Bild zurückgespiegelt. */
    private fun placeImage(img: com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject, x: Float, y: Float, w: Float, h: Float, rot: Float) {
        cs.saveGraphicsState()
        if (rot != 0f) {
            val cx = x + w / 2f; val cy = y + h / 2f
            cs.transform(Matrix.getTranslateInstance(cx, cy))
            cs.transform(Matrix.getRotateInstance(Math.toRadians(rot.toDouble()), 0f, 0f))
            cs.transform(Matrix.getTranslateInstance(-cx, -cy))
        }
        cs.drawImage(img, Matrix(w, 0f, 0f, -h, x, y + h))
        cs.restoreGraphicsState()
    }

    override fun save() = cs.saveGraphicsState()
    override fun restore() = cs.restoreGraphicsState()
    override fun clip(l: Float, t: Float, r: Float, b: Float) { cs.addRect(l, t, r - l, b - t); cs.clip() }
}

/** PDF-Export: PDF-Seiten bleiben unverändert, Anmerkungen kommen als Vektor-Ebene darüber. */
object PdfExport {

    fun export(context: Context, doc: Doc, pages: List<PageInfo>, withAnnotations: Boolean): File {
        PdfImport.init(context)
        val repo = AppGraph.repo
        val out = PDDocument()
        val sources = HashMap<String, PDDocument>()
        try {
            for (p in pages) {
                val pdfPage: PDPage
                val pw: Float; val ph: Float; val rot: Int
                if (p.pdfIndex >= 0 && p.pdfFile != null) {
                    val src = sources.getOrPut(p.pdfFile) { PDDocument.load(File(repo.pdfDir, p.pdfFile)) }
                    pdfPage = out.importPage(src.getPage(p.pdfIndex))
                    rot = (pdfPage.rotation + p.rotation) % 360
                    pdfPage.rotation = rot
                    pw = pdfPage.mediaBox.width; ph = pdfPage.mediaBox.height
                } else {
                    val w = 595f; val h = 595f * p.height / p.width
                    pdfPage = PDPage(PDRectangle(w, h))
                    out.addPage(pdfPage)
                    pw = w; ph = h; rot = 0
                }
                val displayedW = if (rot % 180 == 0) pw else ph
                val s = displayedW / p.width
                PDPageContentStream(out, pdfPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    // Bildschirm-Koordinaten (y nach unten, gedrehte Anzeige) auf PDF-Koordinaten abbilden
                    val m = when (rot) {
                        90 -> Matrix(0f, 1f, 1f, 0f, 0f, 0f)
                        180 -> Matrix(-1f, 0f, 0f, 1f, pw, 0f)
                        270 -> Matrix(0f, -1f, -1f, 0f, pw, ph)
                        else -> Matrix(1f, 0f, 0f, -1f, 0f, ph)
                    }
                    cs.transform(m)
                    cs.transform(Matrix.getScaleInstance(s, s))
                    val sink = PdfSink(out, cs)
                    if (p.pdfIndex < 0) {
                        val style: PageStyle = repo.styleOf(p)
                        Renderer.drawPaper(sink, style, p.width, p.height)
                    }
                    if (withAnnotations) Renderer.drawItems(sink, repo.loadItems(p.id))
                }
            }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600_000) it.delete() }
            val safe = doc.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "InkNote" }
            val suffix = if (pages.size == 1 && doc.pageCount > 1) " Seite ${pages[0].position + 1}" else ""
            val f = File(dir, "$safe$suffix.pdf")
            out.save(f)
            return f
        } finally {
            out.close()
            sources.values.forEach { runCatching { it.close() } }
        }
    }

    /** Kopiert die Datei nach Download/InkNote. */
    fun saveToDownloads(context: Context, file: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/InkNote")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Speichern nicht möglich")
        context.contentResolver.openOutputStream(uri)?.use { os -> file.inputStream().use { it.copyTo(os) } }
        return uri
    }

    fun print(context: Context, file: File, jobName: String) {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print(jobName, object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(PrintDocumentInfo.Builder(file.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
            }
            override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                try {
                    FileInputStream(file).use { ins -> FileOutputStream(dest.fileDescriptor).use { ins.copyTo(it) } }
                    cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    cb.onWriteFailed(e.message)
                }
            }
        }, null)
    }
}
