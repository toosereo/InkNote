package de.inknote.app.ink

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import de.inknote.app.data.AppGraph
import de.inknote.app.model.Brush
import de.inknote.app.model.ImageItem
import de.inknote.app.model.InkItem
import de.inknote.app.model.PageItem
import de.inknote.app.model.PageStyle
import de.inknote.app.model.Template
import de.inknote.app.model.TextItem
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Zeichenziel: Bildschirm-Canvas oder PDF. So nutzen Anzeige und Export denselben Zeichencode. */
interface DrawSink {
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int)
    fun quad(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, width: Float, color: Int)
    /** Ein einziger geglätteter Pfad (für halbtransparente Striche). */
    fun polyline(pts: FloatArray, stride: Int, n: Int, width: Float, color: Int, squareCap: Boolean)
    fun fillCircle(x: Float, y: Float, r: Float, color: Int)
    fun fillRect(l: Float, t: Float, r: Float, b: Float, color: Int)
    fun strokeRect(l: Float, t: Float, r: Float, b: Float, width: Float, color: Int)
    fun label(x: Float, y: Float, text: String, size: Float, color: Int, bold: Boolean = false)
    fun text(item: TextItem)
    fun image(item: ImageItem)
    fun bitmap(bmp: Bitmap, l: Float, t: Float, r: Float, b: Float)
    fun save()
    fun restore()
    fun clip(l: Float, t: Float, r: Float, b: Float)
}

/** Schriftarten für Textfelder. Eigene Schriften liegen im App-Speicher (Index ab 100). */
object Fonts {
    /** Kein echter Font: Textfeld wird beim Schreiben in die eigene Handschrift umgewandelt. */
    const val HAND = 50
    val names = listOf("Sans", "Serif", "Mono", "Handschrift", "Schreibschrift", "Schmal")
    private val families = listOf("sans-serif", "serif", "monospace", "casual", "cursive", "sans-serif-condensed")
    private val custom = HashMap<Int, Typeface>()

    fun customFiles(): List<File> =
        File(AppGraph.repo.root, "fonts").apply { mkdirs() }.listFiles()?.filter { it.extension.lowercase() in setOf("ttf", "otf") }?.sortedBy { it.name } ?: emptyList()

    fun label(font: Int): String =
        if (font == HAND) "Meine Handschrift" else if (font >= 100) customFiles().getOrNull(font - 100)?.nameWithoutExtension ?: "Eigene" else names.getOrElse(font) { "Sans" }

    fun typeface(font: Int, bold: Boolean, italic: Boolean): Typeface {
        val style = when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL }
        val base = if (font >= 100) {
            custom.getOrPut(font) {
                customFiles().getOrNull(font - 100)?.let { runCatching { Typeface.createFromFile(it) }.getOrNull() } ?: Typeface.DEFAULT
            }
        } else Typeface.create(families.getOrElse(font) { "sans-serif" }, Typeface.NORMAL)
        return Typeface.create(base, style)
    }
}

object TextLayouts {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    fun layout(item: TextItem, width: Float = item.w): StaticLayout {
        paint.textSize = item.size
        paint.color = item.color
        paint.typeface = Fonts.typeface(item.font, item.bold, item.italic)
        paint.isUnderlineText = item.underline
        val align = when (item.align) { 1 -> Layout.Alignment.ALIGN_CENTER; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
        val text = item.displayText().ifEmpty { " " }
        return StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(paint), max(10, width.toInt()))
            .setAlignment(align)
            .setIncludePad(false)
            .build()
    }

    /** Höhe, die der Text bei seiner Breite braucht. */
    fun measureHeight(item: TextItem): Float =
        if (item.font == Fonts.HAND) de.inknote.app.handwriting.HandText.height(item) else layout(item).height.toFloat() + 8f

    /** Abstand von der Oberkante bis zur ersten Grundlinie (damit Text auf der Heftlinie sitzt). */
    fun firstBaseline(item: TextItem): Float =
        if (item.font == Fonts.HAND) item.size * de.inknote.app.handwriting.HandText.BASE_OFF else layout(item).getLineBaseline(0).toFloat()
}

/** Zwischenspeicher für eingefügte Bilder. */
object ImageCache {
    private val cache = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun get(file: String, maxSize: Int = 2048): Bitmap? {
        val key = "$file@$maxSize"
        cache.get(key)?.let { return it }
        val f = File(AppGraph.repo.imagesDir, file)
        if (!f.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, opts)
        var sample = 1
        while (max(opts.outWidth, opts.outHeight) / sample > maxSize) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        cache.put(key, bmp)
        return bmp
    }

    fun getTemplate(file: String): Bitmap? {
        val key = "tpl:$file"
        cache.get(key)?.let { return it }
        val f = File(AppGraph.repo.templatesDir, file)
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 1 }) ?: return null
        cache.put(key, bmp)
        return bmp
    }
}

class CanvasSink(var canvas: Canvas) : DrawSink {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val src = Rect()
    private val dst = RectF()

    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        stroke.color = color; stroke.strokeWidth = width; stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(x1, y1, x2, y2, stroke)
    }

    override fun quad(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float, width: Float, color: Int) {
        stroke.color = color; stroke.strokeWidth = width; stroke.strokeCap = Paint.Cap.ROUND
        path.reset(); path.moveTo(x0, y0); path.quadTo(cx, cy, x1, y1)
        canvas.drawPath(path, stroke)
    }

    override fun polyline(pts: FloatArray, stride: Int, n: Int, width: Float, color: Int, squareCap: Boolean) {
        if (n <= 0) return
        stroke.color = color; stroke.strokeWidth = width
        stroke.strokeCap = if (squareCap) Paint.Cap.SQUARE else Paint.Cap.ROUND
        smoothPath(path, pts, stride, n)
        canvas.drawPath(path, stroke)
        stroke.strokeCap = Paint.Cap.ROUND
    }

    override fun fillCircle(x: Float, y: Float, r: Float, color: Int) {
        fill.color = color; canvas.drawCircle(x, y, r, fill)
    }

    override fun fillRect(l: Float, t: Float, r: Float, b: Float, color: Int) {
        fill.color = color; canvas.drawRect(l, t, r, b, fill)
    }

    override fun strokeRect(l: Float, t: Float, r: Float, b: Float, width: Float, color: Int) {
        stroke.color = color; stroke.strokeWidth = width; stroke.strokeCap = Paint.Cap.SQUARE
        canvas.drawRect(l, t, r, b, stroke)
        stroke.strokeCap = Paint.Cap.ROUND
    }

    override fun label(x: Float, y: Float, text: String, size: Float, color: Int, bold: Boolean) {
        textPaint.textSize = size; textPaint.color = color
        textPaint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        textPaint.isUnderlineText = false
        canvas.drawText(text, x, y, textPaint)
    }

    override fun text(item: TextItem) {
        val layout = TextLayouts.layout(item)
        canvas.save()
        canvas.rotate(item.rotation, item.x + item.w / 2f, item.y + item.h / 2f)
        if (item.bg != 0) {
            fill.color = item.bg
            canvas.drawRoundRect(item.x - 10f, item.y - 6f, item.x + item.w + 10f, item.y + item.h + 6f, 10f, 10f, fill)
        }
        canvas.translate(item.x, item.y + 4f)
        layout.draw(canvas)
        canvas.restore()
    }

    override fun image(item: ImageItem) {
        val bmp = ImageCache.get(item.file)
        canvas.save()
        canvas.rotate(item.rotation, item.x + item.w / 2f, item.y + item.h / 2f)
        dst.set(item.x, item.y, item.x + item.w, item.y + item.h)
        if (bmp == null) {
            fill.color = 0xFFE0E0E0.toInt(); canvas.drawRect(dst, fill)
        } else {
            src.set((item.cropL * bmp.width).toInt(), (item.cropT * bmp.height).toInt(), (item.cropR * bmp.width).toInt(), (item.cropB * bmp.height).toInt())
            canvas.drawBitmap(bmp, src, dst, bmpPaint)
        }
        if (item.caption.isNotBlank()) {
            textPaint.textSize = 20f; textPaint.color = 0xFF555555.toInt(); textPaint.typeface = Typeface.DEFAULT
            textPaint.isUnderlineText = false
            val tw = textPaint.measureText(item.caption)
            canvas.drawText(item.caption, item.x + (item.w - tw) / 2f, item.y + item.h + 26f, textPaint)
        }
        canvas.restore()
    }

    override fun bitmap(bmp: Bitmap, l: Float, t: Float, r: Float, b: Float) {
        dst.set(l, t, r, b)
        canvas.drawBitmap(bmp, null, dst, bmpPaint)
    }

    fun fillPath(p: Path, color: Int) {
        fill.color = color
        canvas.drawPath(p, fill)
    }

    override fun save() { canvas.save() }
    override fun restore() { canvas.restore() }
    override fun clip(l: Float, t: Float, r: Float, b: Float) { canvas.clipRect(l, t, r, b) }
}

fun smoothPath(path: Path, pts: FloatArray, stride: Int, n: Int) {
    path.reset()
    path.moveTo(pts[0], pts[1])
    if (n == 1) { path.lineTo(pts[0] + 0.1f, pts[1]); return }
    for (i in 1 until n - 1) {
        val cx = pts[i * stride]; val cy = pts[i * stride + 1]
        path.quadTo(cx, cy, (cx + pts[(i + 1) * stride]) / 2f, (cy + pts[(i + 1) * stride + 1]) / 2f)
    }
    path.lineTo(pts[(n - 1) * stride], pts[(n - 1) * stride + 1])
}

fun withAlpha(color: Int, a: Float): Int {
    val base = (color ushr 24) and 0xFF
    val na = (base * a.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
    return (color and 0x00FFFFFF) or (na shl 24)
}

/** Zeichnet Papier und Objekte. */
object Renderer {

    /** Reihenfolge: Bilder, Textmarker (hinter Text und Schrift), Text, übrige Handschrift. */
    fun drawItems(sink: DrawSink, items: List<PageItem>, skip: Set<Long> = emptySet()) {
        for (it in items) if (it is ImageItem && it.id !in skip) sink.image(it)
        for (it in items) if (it is InkItem && it.brush == Brush.HIGHLIGHTER && it.id !in skip) drawInk(sink, it)
        for (it in items) if (it is TextItem && it.id !in skip) sink.text(it)
        for (it in items) if (it is InkItem && it.brush != Brush.HIGHLIGHTER && it.id !in skip) drawInk(sink, it)
    }

    fun drawItem(sink: DrawSink, it: PageItem) {
        when (it) {
            is InkItem -> drawInk(sink, it)
            is TextItem -> if (it.font == Fonts.HAND) de.inknote.app.handwriting.HandText.layout(it).items.forEach { s -> drawInk(sink, s) } else sink.text(it)
            is ImageItem -> sink.image(it)
        }
    }

    fun drawInk(sink: DrawSink, s: InkItem) {
        if (sink is CanvasSink && s.brush != Brush.HIGHLIGHTER && s.brush != Brush.MARKER) {
            sink.fillPath(InkPaths.pathFor(s), inkColor(s.brush, s.color, s.opacity))
        } else drawInk(sink, s.brush, s.color, s.width, s.opacity, s.pts, s.n)
    }

    /** Farbe eines Stifts als gefüllter Umriss (Bleistift leicht transparent). */
    fun inkColor(brush: Brush, color: Int, opacity: Float): Int =
        withAlpha(color, opacity * if (brush == Brush.PENCIL) 0.8f else 1f)

    /** Entstehender Strich auf dem Bildschirm. */
    fun drawLiveInk(sink: CanvasSink, brush: Brush, color: Int, width: Float, opacity: Float, pts: FloatArray, n: Int) {
        if (brush == Brush.HIGHLIGHTER || brush == Brush.MARKER) drawInk(sink as DrawSink, brush, color, width, opacity, pts, n)
        else sink.fillPath(InkPaths.build(brush, width, pts, n), inkColor(brush, color, opacity))
    }

    fun drawInk(sink: DrawSink, brush: Brush, color: Int, width: Float, opacity: Float, pts: FloatArray, n: Int) {
        if (n <= 0) return
        val st = InkItem.STRIDE
        when (brush) {
            Brush.HIGHLIGHTER -> { sink.polyline(pts, st, n, width, withAlpha(color, opacity), true); return }
            Brush.MARKER -> { sink.polyline(pts, st, n, width, withAlpha(color, opacity), false); return }
            else -> if (opacity < 0.99f) {
                sink.polyline(pts, st, n, width * 0.8f, withAlpha(color, opacity), false); return
            }
        }
        val col = if (brush == Brush.PENCIL) withAlpha(color, 0.78f) else color
        if (n == 1) { sink.fillCircle(pts[0], pts[1], w(brush, width, pts, 0, n) / 2f, col); return }
        if (n == 2) { sink.line(pts[0], pts[1], pts[st], pts[st + 1], w(brush, width, pts, 1, n), col); return }
        var pmx = (pts[0] + pts[st]) / 2f
        var pmy = (pts[1] + pts[st + 1]) / 2f
        sink.line(pts[0], pts[1], pmx, pmy, w(brush, width, pts, 0, n), col)
        for (i in 1 until n - 1) {
            val cx = pts[i * st]; val cy = pts[i * st + 1]
            val mx = (cx + pts[(i + 1) * st]) / 2f
            val my = (cy + pts[(i + 1) * st + 1]) / 2f
            val c = if (brush == Brush.PENCIL) withAlpha(color, 0.62f + 0.3f * grain(i)) else col
            sink.quad(pmx, pmy, cx, cy, mx, my, w(brush, width, pts, i, n), c)
            pmx = mx; pmy = my
        }
        val l = (n - 1) * st
        sink.line(pmx, pmy, pts[l], pts[l + 1], w(brush, width, pts, n - 1, n), col)
    }

    private fun grain(i: Int): Float {
        val h = (i * 2654435761L) and 0xFFFF
        return h / 65535f
    }

    /** Strichbreite je Stifttyp an Punkt i. */
    fun w(brush: Brush, base: Float, pts: FloatArray, i: Int, n: Int): Float {
        val st = InkItem.STRIDE
        val p = pts[i * st + 2]
        val tilt = pts[i * st + 3]
        return when (brush) {
            Brush.BALLPOINT -> base * (0.78f + 0.22f * p)
            Brush.FINELINER -> base
            Brush.PENCIL -> base * (0.55f + 0.45f * p) * (1f + tilt * 1.6f)
            Brush.FOUNTAIN -> {
                val j = if (i == 0) 1 else i
                val dx = pts[j * st] - pts[(j - 1) * st]
                val dy = pts[j * st + 1] - pts[(j - 1) * st + 1]
                val ang = atan2(dy, dx)
                val nib = 0.3f + 0.7f * abs(sin(ang - Math.PI.toFloat() / 4f))
                base * (0.35f + 0.65f * p) * (0.45f + 0.9f * nib)
            }
            Brush.BRUSH -> {
                val taper = min(1f, min(i, n - 1 - i) / 6f + 0.25f)
                base * (0.12f + 1.3f * p) * taper
            }
            else -> base
        }
    }

    // ---------------------------------------------------------------- Papier

    fun drawPaper(sink: DrawSink, style: PageStyle, w: Float, h: Float, background: Bitmap? = null) {
        sink.fillRect(0f, 0f, w, h, style.paperColor)
        if (background != null) { sink.bitmap(background, 0f, 0f, w, h); return }
        if (style.template == Template.CUSTOM) {
            style.customBg?.let { ImageCache.getTemplate(it) }?.let { sink.bitmap(it, 0f, 0f, w, h) }
            return
        }
        val lc = style.lineColor
        val s = style.spacing.coerceIn(12f, 120f)
        val m = style.margin
        val lw = 1.3f
        val accent = 0xFFE8A0A0.toInt()
        val labelColor = withAlpha(lc, 1f).let { darker(it) }
        sink.save()
        sink.clip(0f, 0f, w, h)
        when (style.template) {
            Template.BLANK, Template.CUSTOM -> Unit
            Template.LINED -> {
                var y = 110f
                while (y < h - 30f) { sink.line(0f, y, w, y, lw, lc); y += s }
                sink.line(m + 30f, 0f, m + 30f, h, lw, accent)
            }
            Template.GRID -> grid(sink, w, h, s, lc, lw)
            Template.DOTTED -> {
                var y = s
                while (y < h) { var x = s; while (x < w) { sink.fillCircle(x, y, 1.8f, lc); x += s }; y += s }
            }
            Template.CORNELL -> {
                val top = 150f; val bottom = h - 260f; val col = w * 0.28f
                sink.label(m, 60f, "Thema / Datum", 20f, labelColor)
                sink.line(0f, top, w, top, 2f, lc)
                var y = top + s
                while (y < bottom) { sink.line(col, y, w - m / 2, y, lw, lc); y += s }
                sink.line(col, top, col, bottom, 2f, lc)
                sink.line(0f, bottom, w, bottom, 2f, lc)
                sink.label(m / 2, top + 28f, "Stichworte", 18f, labelColor)
                sink.label(col + 12f, top + 28f, "Notizen", 18f, labelColor)
                sink.label(m / 2, bottom + 30f, "Zusammenfassung", 18f, labelColor)
            }
            Template.MUSIC -> {
                var y = 120f
                val gap = s * 0.36f
                while (y + gap * 4 < h - 40f) {
                    for (k in 0 until 5) sink.line(m, y + k * gap, w - m, y + k * gap, 1.4f, darker(lc))
                    y += gap * 4 + s * 2.2f
                }
            }
            Template.TODO -> {
                sink.label(m, 80f, "To-do", 34f, labelColor, true)
                var y = 140f
                while (y < h - 50f) {
                    sink.strokeRect(m, y + 8f, m + 26f, y + 34f, 2f, darker(lc))
                    sink.line(m + 46f, y + 36f, w - m, y + 36f, lw, lc)
                    y += 56f
                }
            }
            Template.DAILY -> {
                sink.label(m, 70f, "Datum:", 26f, labelColor, true)
                sink.line(m + 100f, 74f, w * 0.55f, 74f, lw, lc)
                val top = 120f; val col = w * 0.58f
                val hours = 17
                val rowH = (h - top - 40f) / hours
                for (k in 0..hours) {
                    val y = top + k * rowH
                    sink.line(m, y, col - 20f, y, lw, lc)
                    if (k < hours) sink.label(m + 4f, y + 26f, "${6 + k}:00", 18f, labelColor)
                }
                sink.line(m + 72f, top, m + 72f, top + hours * rowH, lw, lc)
                sink.label(col, top + 20f, "Prioritäten", 22f, labelColor, true)
                for (k in 0 until 5) {
                    val y = top + 40f + k * 52f
                    sink.strokeRect(col, y + 10f, col + 24f, y + 34f, 2f, darker(lc))
                    sink.line(col + 40f, y + 36f, w - m, y + 36f, lw, lc)
                }
                val nTop = top + 340f
                sink.label(col, nTop, "Notizen", 22f, labelColor, true)
                var y = nTop + s
                while (y < h - 40f) { sink.line(col, y, w - m, y, lw, lc); y += s }
            }
            Template.WEEKLY -> {
                val days = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag", "Notizen")
                sink.label(m, 70f, "Woche:", 26f, labelColor, true)
                val top = 100f; val cw = (w - 2 * m) / 2; val ch = (h - top - 40f) / 4
                for (k in days.indices) {
                    val cx = m + (k % 2) * cw; val cy = top + (k / 2) * ch
                    sink.strokeRect(cx, cy, cx + cw, cy + ch, 1.6f, lc)
                    sink.label(cx + 12f, cy + 30f, days[k], 20f, labelColor, true)
                }
            }
            Template.MONTHLY -> {
                sink.label(m, 70f, "Monat:", 26f, labelColor, true)
                val days = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
                val top = 130f; val cw = (w - 2 * m) / 7; val ch = (h - top - 40f) / 6
                for (k in days.indices) sink.label(m + k * cw + 10f, top - 12f, days[k], 20f, labelColor, true)
                for (r in 0..6) sink.line(m, top + r * ch, w - m, top + r * ch, 1.4f, lc)
                for (c in 0..7) sink.line(m + c * cw, top, m + c * cw, top + 6 * ch, 1.4f, lc)
            }
            Template.STUDY -> {
                sink.strokeRect(m, 50f, w - m, 140f, 2f, darker(lc))
                sink.label(m + 14f, 82f, "Thema", 18f, labelColor, true)
                val bottom = h - 220f
                var y = 140f + s
                while (y < bottom - 10f) { sink.line(m, y, w - m, y, lw, lc); y += s }
                sink.strokeRect(m, bottom, w - m, h - 40f, 2f, darker(lc))
                sink.label(m + 14f, bottom + 30f, "Merksätze", 18f, labelColor, true)
            }
            Template.VOCAB -> {
                sink.label(m, 90f, "Wort", 24f, labelColor, true)
                sink.label(w / 2 + 16f, 90f, "Bedeutung", 24f, labelColor, true)
                sink.line(w / 2, 60f, w / 2, h - 40f, 2f, lc)
                sink.line(m / 2, 110f, w - m / 2, 110f, 2f, lc)
                var y = 110f + s
                while (y < h - 40f) { sink.line(m / 2, y, w - m / 2, y, lw, lc); y += s }
            }
            Template.MATH -> {
                val fine = s * 0.58f
                var k = 0; var x = 0f
                while (x < w) { sink.line(x, 0f, x, h, if (k % 5 == 0) 1.4f else 0.8f, lc); x += fine; k++ }
                k = 0; var y = 0f
                while (y < h) { sink.line(0f, y, w, y, if (k % 5 == 0) 1.4f else 0.8f, lc); y += fine; k++ }
                sink.line(w - m * 1.6f, 0f, w - m * 1.6f, h, 2f, accent)
            }
            Template.ISOMETRIC -> {
                val t = tan(Math.toRadians(30.0)).toFloat()
                val dx = s * 0.866f
                var x = 0f
                while (x <= w) { sink.line(x, 0f, x, h, 0.9f, lc); x += dx }
                var c = -w * t
                while (c < h + w * t) {
                    sink.line(0f, c, w, c + w * t, 0.9f, lc)
                    sink.line(0f, c, w, c - w * t, 0.9f, lc)
                    c += s
                }
            }
        }
        sink.restore()
    }

    private fun grid(sink: DrawSink, w: Float, h: Float, s: Float, lc: Int, lw: Float) {
        var x = s
        while (x < w) { sink.line(x, 0f, x, h, lw * 0.85f, lc); x += s }
        var y = s
        while (y < h) { sink.line(0f, y, w, y, lw * 0.85f, lc); y += s }
    }

    private fun darker(c: Int): Int {
        val r = ((c shr 16) and 0xFF) * 7 / 10
        val g = ((c shr 8) and 0xFF) * 7 / 10
        val b = (c and 0xFF) * 7 / 10
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}


/**
 * Striche als gefüllte Umrisse: ein Pfad pro Strich statt hunderter Einzelsegmente.
 * Viel schneller beim Zeichnen, keine dunkleren Überlappungen bei Transparenz.
 */
object InkPaths {
    private val cache = java.util.WeakHashMap<InkItem, Path>()

    fun pathFor(s: InkItem): Path = synchronized(cache) { cache.getOrPut(s) { build(s.brush, s.width, s.pts, s.n) } }

    fun build(brush: Brush, base: Float, pts: FloatArray, n: Int): Path {
        val path = Path()
        path.fillType = Path.FillType.WINDING
        if (n <= 0) return path
        val st = InkItem.STRIDE
        if (n == 1) {
            path.addCircle(pts[0], pts[1], (Renderer.w(brush, base, pts, 0, n) / 2f).coerceAtLeast(0.4f), Path.Direction.CW)
            return path
        }
        val lx = FloatArray(n); val ly = FloatArray(n); val rx = FloatArray(n); val ry = FloatArray(n); val hw = FloatArray(n)
        var nx = 0f; var ny = -1f
        for (i in 0 until n) {
            val i0 = maxOf(0, i - 1); val i1 = minOf(n - 1, i + 1)
            val dx = pts[i1 * st] - pts[i0 * st]; val dy = pts[i1 * st + 1] - pts[i0 * st + 1]
            val len = kotlin.math.hypot(dx, dy)
            if (len > 1e-4f) { nx = -dy / len; ny = dx / len }
            val h = (Renderer.w(brush, base, pts, i, n) / 2f).coerceAtLeast(0.35f)
            hw[i] = h
            val x = pts[i * st]; val y = pts[i * st + 1]
            lx[i] = x + nx * h; ly[i] = y + ny * h
            rx[i] = x - nx * h; ry[i] = y - ny * h
        }
        val oval = RectF()
        path.moveTo(lx[0], ly[0])
        for (i in 1 until n - 1) path.quadTo(lx[i], ly[i], (lx[i] + lx[i + 1]) / 2f, (ly[i] + ly[i + 1]) / 2f)
        path.lineTo(lx[n - 1], ly[n - 1])
        cap(path, oval, pts[(n - 1) * st], pts[(n - 1) * st + 1], hw[n - 1], lx[n - 1], ly[n - 1])
        path.lineTo(rx[n - 1], ry[n - 1])
        for (i in n - 2 downTo 1) path.quadTo(rx[i], ry[i], (rx[i] + rx[i - 1]) / 2f, (ry[i] + ry[i - 1]) / 2f)
        path.lineTo(rx[0], ry[0])
        cap(path, oval, pts[0], pts[1], hw[0], rx[0], ry[0])
        path.close()
        return path
    }

    /** Halbkreis vom Punkt (fx, fy) um (cx, cy) auf die gegenüberliegende Seite. */
    private fun cap(path: Path, oval: RectF, cx: Float, cy: Float, r: Float, fx: Float, fy: Float) {
        oval.set(cx - r, cy - r, cx + r, cy + r)
        val start = Math.toDegrees(kotlin.math.atan2((fy - cy).toDouble(), (fx - cx).toDouble())).toFloat()
        path.arcTo(oval, start, -180f, false)
    }
}
