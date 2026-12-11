package de.inknote.app.model

import android.graphics.Matrix
import android.graphics.RectF
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Standard-Seitengröße in Seiten-Einheiten (A4). Jede Seite kann eigene Maße haben (Querformat, PDF). */
const val PAGE_W = 1000f
const val PAGE_H = 1414f

enum class Brush(val label: String) {
    BALLPOINT("Kugelschreiber"),
    FOUNTAIN("Füller"),
    FINELINER("Fineliner"),
    PENCIL("Bleistift"),
    MARKER("Marker"),
    HIGHLIGHTER("Textmarker"),
    BRUSH("Pinselstift");

    companion object {
        val pens = listOf(BALLPOINT, FOUNTAIN, FINELINER, PENCIL, MARKER, BRUSH)
    }
}

enum class Tool(val label: String) { PEN("Stift"), HIGHLIGHTER("Textmarker"), ERASER("Radierer"), LASSO("Lasso"), TEXT("Text"), SHAPE("Formen"), HANDTEXT("Handschrift-Text") }

enum class EraserMode(val label: String) { STROKE("Ganze Striche"), PARTIAL("Teile von Strichen"), OBJECT("Alle Objekte") }

enum class ShapeType(val label: String) { LINE("Linie"), ARROW("Pfeil"), RECT("Rechteck"), ELLIPSE("Ellipse"), TRIANGLE("Dreieck") }

/** Ein Objekt auf einer Seite. Alle Objekte sind unveränderlich; Änderungen erzeugen neue Objekte. */
sealed class PageItem {
    abstract val id: Long
    abstract val groupId: Long
    abstract val locked: Boolean
    abstract fun bounds(): RectF
    abstract fun transformed(m: Matrix): PageItem
    abstract fun withMeta(id: Long = this.id, groupId: Long = this.groupId, locked: Boolean = this.locked): PageItem
    abstract fun hits(x: Float, y: Float, r: Float): Boolean
    /** Anteil (0..1) des Objekts, der im Lasso liegt. */
    abstract fun insideFraction(lasso: (Float, Float) -> Boolean): Float
}

/** Handschrift. Punkte als (x, y, Druck, Neigung) im Array [pts]. */
class InkItem(
    override val id: Long,
    override val groupId: Long,
    override val locked: Boolean,
    val brush: Brush,
    val color: Int,
    val width: Float,
    val opacity: Float,
    val pts: FloatArray,
    val n: Int,
) : PageItem() {
    private val box: RectF by lazy {
        var a = Float.MAX_VALUE; var b = Float.MAX_VALUE; var c = -Float.MAX_VALUE; var d = -Float.MAX_VALUE
        for (i in 0 until n) {
            val x = pts[i * STRIDE]; val y = pts[i * STRIDE + 1]
            a = min(a, x); b = min(b, y); c = max(c, x); d = max(d, y)
        }
        val pad = width / 2f
        RectF(a - pad, b - pad, c + pad, d + pad)
    }

    override fun bounds() = RectF(box)

    override fun transformed(m: Matrix): PageItem {
        val out = pts.copyOf()
        val tmp = FloatArray(2)
        for (i in 0 until n) {
            tmp[0] = pts[i * STRIDE]; tmp[1] = pts[i * STRIDE + 1]
            m.mapPoints(tmp)
            out[i * STRIDE] = tmp[0]; out[i * STRIDE + 1] = tmp[1]
        }
        return InkItem(id, groupId, locked, brush, color, width * matrixScale(m), opacity, out, n)
    }

    override fun withMeta(id: Long, groupId: Long, locked: Boolean): PageItem =
        InkItem(id, groupId, locked, brush, color, width, opacity, pts, n)

    fun withColor(c: Int) = InkItem(id, groupId, locked, brush, c, width, opacity, pts, n)

    override fun hits(x: Float, y: Float, r: Float): Boolean {
        val pad = r + width
        if (x < box.left - pad || x > box.right + pad || y < box.top - pad || y > box.bottom + pad) return false
        val rr = r + width / 2f
        if (n == 1) return hypot(x - pts[0], y - pts[1]) <= rr
        for (i in 1 until n) {
            if (segDist(x, y, pts[(i - 1) * STRIDE], pts[(i - 1) * STRIDE + 1], pts[i * STRIDE], pts[i * STRIDE + 1]) <= rr) return true
        }
        return false
    }

    fun pointHit(i: Int, x: Float, y: Float, r: Float) = hypot(x - pts[i * STRIDE], y - pts[i * STRIDE + 1]) <= r + width / 2f

    override fun insideFraction(lasso: (Float, Float) -> Boolean): Float {
        if (n == 0) return 0f
        var c = 0
        for (i in 0 until n) if (lasso(pts[i * STRIDE], pts[i * STRIDE + 1])) c++
        return c.toFloat() / n
    }

    /** Teilt den Strich an radierten Stellen. Gibt null zurück, wenn nichts getroffen wurde. */
    fun eraseAt(x: Float, y: Float, r: Float, newId: () -> Long): List<InkItem>? {
        if (!hits(x, y, r)) return null
        val parts = ArrayList<InkItem>()
        var start = -1
        var anyHit = false
        for (i in 0..n) {
            val keep = i < n && !pointHit(i, x, y, r)
            if (i < n && !keep) anyHit = true
            if (keep && start < 0) start = i
            if (!keep && start >= 0) {
                val cnt = i - start
                parts += InkItem(newId(), groupId, locked, brush, color, width, opacity, pts.copyOfRange(start * STRIDE, i * STRIDE), cnt)
                start = -1
            }
        }
        if (!anyHit) {
            // Treffer nur zwischen zwei Punkten: Strich an der nächsten Stelle teilen
            var best = 1; var bestD = Float.MAX_VALUE
            for (i in 1 until n) {
                val d = segDist(x, y, pts[(i - 1) * STRIDE], pts[(i - 1) * STRIDE + 1], pts[i * STRIDE], pts[i * STRIDE + 1])
                if (d < bestD) { bestD = d; best = i }
            }
            return listOf(
                InkItem(newId(), groupId, locked, brush, color, width, opacity, pts.copyOfRange(0, best * STRIDE), best),
                InkItem(newId(), groupId, locked, brush, color, width, opacity, pts.copyOfRange(best * STRIDE, n * STRIDE), n - best),
            )
        }
        return parts
    }

    companion object {
        const val STRIDE = 4
    }
}

data class TextItem(
    override val id: Long,
    override val groupId: Long = 0,
    override val locked: Boolean = false,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val text: String,
    val font: Int = 0,
    val size: Float = 28f,
    val color: Int = 0xFF1B1B1F.toInt(),
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: Int = 0,
    val list: Int = 0,
    /** Hintergrundfarbe (0 = keine). Mit Farbe wird das Textfeld zum Notizzettel/Kommentar. */
    val bg: Int = 0,
) : PageItem() {
    override fun bounds() = rotatedBounds(x, y, w, h, rotation)
    override fun transformed(m: Matrix): PageItem {
        val (nx, ny, s, r) = transformBox(m, x, y, w, h)
        return copy(x = nx - w * s / 2f, y = ny - h * s / 2f, w = w * s, h = h * s, size = size * s, rotation = rotation + r)
    }
    override fun withMeta(id: Long, groupId: Long, locked: Boolean): PageItem = copy(id = id, groupId = groupId, locked = locked)
    override fun hits(x: Float, y: Float, r: Float) = inRotatedBox(x, y, this.x, this.y, w, h, rotation, r)
    override fun insideFraction(lasso: (Float, Float) -> Boolean) = boxInside(x, y, w, h, rotation, lasso)

    /** Text so formatiert, wie er angezeigt wird (mit Aufzählungszeichen / Nummern). */
    fun displayText(): String = when (list) {
        1 -> text.lines().joinToString("\n") { if (it.isBlank()) it else "•  $it" }
        2 -> {
            var k = 0
            text.lines().joinToString("\n") { if (it.isBlank()) it else "${++k}.  $it" }
        }
        else -> text
    }
}

data class ImageItem(
    override val id: Long,
    override val groupId: Long = 0,
    override val locked: Boolean = false,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val file: String,
    /** Zuschnitt als Anteile des Originalbilds (links, oben, rechts, unten). */
    val cropL: Float = 0f,
    val cropT: Float = 0f,
    val cropR: Float = 1f,
    val cropB: Float = 1f,
    val caption: String = "",
) : PageItem() {
    override fun bounds() = rotatedBounds(x, y, w, h, rotation)
    override fun transformed(m: Matrix): PageItem {
        val (nx, ny, s, r) = transformBox(m, x, y, w, h)
        return copy(x = nx - w * s / 2f, y = ny - h * s / 2f, w = w * s, h = h * s, rotation = rotation + r)
    }
    override fun withMeta(id: Long, groupId: Long, locked: Boolean): PageItem = copy(id = id, groupId = groupId, locked = locked)
    override fun hits(x: Float, y: Float, r: Float) = inRotatedBox(x, y, this.x, this.y, w, h, rotation, r)
    override fun insideFraction(lasso: (Float, Float) -> Boolean) = boxInside(x, y, w, h, rotation, lasso)
}

// ---------------------------------------------------------------- Geometrie-Helfer

fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val vx = bx - ax; val vy = by - ay
    val len2 = vx * vx + vy * vy
    if (len2 < 1e-6f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * vx + (py - ay) * vy) / len2).coerceIn(0f, 1f)
    return hypot(px - (ax + t * vx), py - (ay + t * vy))
}

fun matrixScale(m: Matrix): Float {
    val v = FloatArray(9); m.getValues(v)
    return sqrt(v[Matrix.MSCALE_X] * v[Matrix.MSCALE_X] + v[Matrix.MSKEW_Y] * v[Matrix.MSKEW_Y])
}

fun matrixRotation(m: Matrix): Float {
    val v = FloatArray(9); m.getValues(v)
    return Math.toDegrees(atan2(v[Matrix.MSKEW_Y].toDouble(), v[Matrix.MSCALE_X].toDouble())).toFloat()
}

data class BoxTransform(val cx: Float, val cy: Float, val scale: Float, val rot: Float)

fun transformBox(m: Matrix, x: Float, y: Float, w: Float, h: Float): BoxTransform {
    val c = floatArrayOf(x + w / 2f, y + h / 2f)
    m.mapPoints(c)
    return BoxTransform(c[0], c[1], matrixScale(m), matrixRotation(m))
}

fun rotatedBounds(x: Float, y: Float, w: Float, h: Float, rot: Float): RectF {
    if (rot == 0f) return RectF(x, y, x + w, y + h)
    val m = Matrix().apply { setRotate(rot, x + w / 2f, y + h / 2f) }
    val r = RectF(x, y, x + w, y + h)
    m.mapRect(r)
    return r
}

fun inRotatedBox(px: Float, py: Float, x: Float, y: Float, w: Float, h: Float, rot: Float, pad: Float): Boolean {
    val cx = x + w / 2f; val cy = y + h / 2f
    val a = Math.toRadians(-rot.toDouble())
    val dx = px - cx; val dy = py - cy
    val lx = (dx * cos(a) - dy * sin(a)).toFloat()
    val ly = (dx * sin(a) + dy * cos(a)).toFloat()
    return lx >= -w / 2f - pad && lx <= w / 2f + pad && ly >= -h / 2f - pad && ly <= h / 2f + pad
}

fun boxInside(x: Float, y: Float, w: Float, h: Float, rot: Float, lasso: (Float, Float) -> Boolean): Float {
    val m = Matrix().apply { setRotate(rot, x + w / 2f, y + h / 2f) }
    val p = floatArrayOf(x, y, x + w, y, x + w, y + h, x, y + h, x + w / 2f, y + h / 2f)
    m.mapPoints(p)
    var c = 0
    for (i in 0 until 5) if (lasso(p[i * 2], p[i * 2 + 1])) c++
    return c / 5f
}

/** Erzeugt fortlaufende, eindeutige Objekt-IDs. */
object Ids {
    private var last = System.currentTimeMillis() * 1000
    @Synchronized
    fun next(): Long {
        val now = System.currentTimeMillis() * 1000
        last = if (now > last) now else last + 1
        return last
    }
}
