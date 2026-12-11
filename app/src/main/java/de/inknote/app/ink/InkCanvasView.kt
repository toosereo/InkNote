package de.inknote.app.ink

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderNode
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.OverScroller
import de.inknote.app.data.PageInfo
import de.inknote.app.model.Brush
import de.inknote.app.model.EraserMode
import de.inknote.app.model.Ids
import de.inknote.app.model.ImageItem
import de.inknote.app.model.InkItem
import de.inknote.app.model.PageItem
import de.inknote.app.model.PageStyle
import de.inknote.app.model.ShapeType
import de.inknote.app.model.TextItem
import de.inknote.app.model.Tool
import de.inknote.app.model.segDist
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Was gerade ausgewählt ist – für die Kontextleiste in der Oberfläche. */
data class SelectionInfo(
    val count: Int,
    val hasInk: Boolean,
    val hasText: Boolean,
    val singleImage: ImageItem?,
    val singleText: TextItem?,
    val grouped: Boolean,
    val screenTop: Float,
    val screenBottom: Float,
    val screenCenterX: Float,
)

/**
 * Die Zeichenfläche: alle Seiten eines Dokuments untereinander, durchgehend scrollbar.
 *
 * - Jede Seite wird als RenderNode (Display-Liste) von der Grafikkarte gezeichnet:
 *   Verschieben und Zoomen kosten fast nichts und bleiben gestochen scharf.
 * - Striche sind gefüllte Umrisse (ein Pfad pro Strich).
 * - Bearbeitet wird immer die Seite, auf der der Stift aufsetzt („aktive Seite“).
 */
@SuppressLint("ViewConstructor")
class InkCanvasView(context: Context) : View(context) {

    // ================================================================= Einstellungen (von außen)
    var tool = Tool.PEN
        set(v) { if (field != v) { field = v; if (v != Tool.LASSO) clearSelection(); invalidate() } }
    var penBrush = Brush.BALLPOINT
    var penColor = 0xFF1B1B1F.toInt()
    var penWidth = 2.5f
    var penOpacity = 1f
    var hlColor = 0xFFFFE34D.toInt()
    var hlWidth = 22f
    var hlOpacity = 0.4f
    var hlStraight = false
    var eraserMode = EraserMode.STROKE
    var eraserSizeDp = 14f
    var shapeType = ShapeType.RECT
    var stylusOnly = false
    var twoFingerUndo = true
    var deskColor = 0xFFE6E6EB.toInt()
    /** Platz oben/unten für die schwebenden Leisten (Pixel). Die Seiten dürfen darunter weiterlaufen. */
    var topInset = 0f
    var bottomInset = 0f
        set(v) { if (field != v) { field = v; invalidate() } }

    /** Lernmodus: Textmarker-Stellen werden verdeckt; Antippen deckt sie auf. */
    var coverMode = false
        set(v) { if (field != v) { field = v; revealed.clear(); clearSelection(); slots.forEach { it.nodeValid = false }; invalidate() } }
    private val revealed = HashSet<Long>()

    var onChanged: (() -> Unit)? = null
    var onHistory: ((Boolean, Boolean) -> Unit)? = null
    var onStylusDetected: (() -> Unit)? = null
    var onSelection: ((SelectionInfo?) -> Unit)? = null
    var onTextRequest: ((TextItem?, Float, Float) -> Unit)? = null
    /** Seite braucht ihren Inhalt (Objekte) – bitte [setItems] aufrufen. */
    var onNeedItems: ((String) -> Unit)? = null
    /** PDF-Hintergrund in dieser Breite (Pixel) rendern – bitte [setBackground] aufrufen. */
    var onNeedBackground: ((String, Int) -> Unit)? = null
    /** Die Seite in der Bildmitte hat gewechselt. */
    var onPageVisible: ((Int) -> Unit)? = null
    /** Textfeld, das gerade direkt auf der Seite bearbeitet wird (wird dann nicht gezeichnet). */
    var editingTextId = 0L
        set(v) { if (field != v) { field = v; active?.nodeValid = false; invalidate() } }
    /** Ansicht verschoben oder gezoomt (für das Text-Eingabefeld über der Seite). */
    var onViewport: (() -> Unit)? = null
    /** Irgendeine Berührung der Zeichenfläche beginnt. */
    var onCanvasDown: (() -> Unit)? = null
    private var fingerTextTap = false
    /** Textfeld unter dem Finger/Stift beim Text-Werkzeug: Ziehen verschiebt es. */
    private var textGrab: TextItem? = null
    private var textDrag = false
    /** Ein Textfeld wird gerade mit dem Text-Werkzeug verschoben. */
    var onTextDrag: (() -> Unit)? = null

    /** Langes Drücken (Finger oder Lasso) auf die Seite: Bildschirm- und Seitenkoordinaten. */
    var onLongPress: ((Float, Float, Float, Float) -> Unit)? = null
    private val longPress = Runnable {
        if (mode != Mode.GESTURE && mode != Mode.LASSO) return@Runnable
        if (!activateAt(downX, downY)) return@Runnable
        lassoPts.clear()
        velocity?.recycle(); velocity = null
        mode = Mode.IGNORE
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        val p = toPage(downX, downY)
        onLongPress?.invoke(downX, downY, p[0], p[1])
        invalidate()
    }
    /** Handschrift-Text: Tippen auf die Seite legt den Startpunkt fest (Seitenkoordinaten). */
    var onHandTextTap: ((Float, Float) -> Unit)? = null
    /** Live-Vorschau der Handschrift auf der aktiven Seite. */
    var handPreview: List<InkItem> = emptyList()
        set(v) { field = v; invalidate() }
    /** Markierung, wo der Handschrift-Text beginnt (Seitenkoordinaten, x < 0 = keine). */
    var handCaretX = -1f
    var handCaretY = 0f
    var handCaretH = 0f
    private val caretPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A64D6.toInt() }

    /** Die Ansicht hat selbst das Werkzeug gewechselt (z. B. nach dem Einfügen eines Bildes → Lasso). */
    var onToolChanged: ((Tool) -> Unit)? = null

    /** Sagt voraus, wo der Stift gleich sein wird → der Strich hängt weniger hinterher. */
    private val predictor = runCatching { androidx.input.motionprediction.MotionEventPredictor.newInstance(this) }.getOrNull()
    private var predictTmp = FloatArray(0)

    // Zwei-Finger-Geste auf einer Auswahl = Auswahl vergrößern/verkleinern statt Seite zoomen
    private var pinchSel = false
    private val pinchBase = Matrix()
    private var pinchSpan = 0f
    private var pinchX = 0f
    private var pinchY = 0f
    private var scaleAnchor = 0

    init {
        // Android 15+: beim Schreiben/Scrollen die volle Bildrate (120 Hz) anfordern
        if (android.os.Build.VERSION.SDK_INT >= 35) runCatching { requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH }
    }

    // ================================================================= Seiten
    private class Slot(var info: PageInfo, var style: PageStyle) {
        var left = 0f
        var top = 0f
        val w get() = info.width
        val h get() = info.height
        val pdf get() = info.pdfIndex >= 0 && info.pdfFile != null
        var items: ArrayList<PageItem>? = null
        var requested = false
        var bg: Bitmap? = null
        var bgWant = 0
        var bgPending = false
        val node = RenderNode("page")
        var nodeValid = false
        var dirty = false
    }

    private val slots = ArrayList<Slot>()
    private val gap = 36f
    private var docW = 1000f
    private var docH = 1414f
    private var active: Slot? = null
    private var visibleIndex = -1

    /** Objekte der aktiven Seite. */
    private var items: ArrayList<PageItem>
        get() = active?.items ?: EMPTY
        set(v) { active?.items = v }

    private data class HistoryEntry(val pageId: String, val items: List<PageItem>)
    private val undoStack = ArrayDeque<HistoryEntry>()
    private val redoStack = ArrayDeque<HistoryEntry>()

    // ================================================================= Ansicht
    private var fitScale = 1f
    private var zoom = 1f
    private var minZoom = 0.4f
    private val maxZoom = 8f
    private var offX = 0f
    private var offY = 0f
    private var needsFit = true
    private var pendingScrollTo = -1
    private val viewMatrix = Matrix()
    private val pageMatrix = Matrix()
    private val pageInverse = Matrix()
    private val docInverse = Matrix()
    private val density = resources.displayMetrics.density
    private val scroller = OverScroller(context)
    private var velocity: VelocityTracker? = null

    private val screenSink = CanvasSink(Canvas())
    private val shadowPaint = Paint().apply { color = 0x26000000 }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * resources.displayMetrics.density; color = 0x99555555.toInt()
    }
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * resources.displayMetrics.density; color = 0xFF0A64D6.toInt()
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A64D6.toInt() }
    private val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val loadingPaint = Paint().apply { color = 0x10000000 }

    // ================================================================= Eingabe
    private enum class Mode { NONE, DRAW, ERASE, LASSO, SEL_MOVE, SEL_SCALE, SEL_ROTATE, SHAPE, TEXT_TAP, COVER_TAP, GESTURE, IGNORE }

    private var mode = Mode.NONE
    private var activePointer = -1
    private var stroke: Builder? = null
    private var eraseBefore: List<PageItem>? = null
    private var eraseChanged = false
    private var cursorX = -1f
    private var cursorY = -1f
    private var stylusNearUntil = 0L
    private var downX = 0f
    private var downY = 0f
    private val pt = FloatArray(2)

    private var shapeStartX = 0f
    private var shapeStartY = 0f
    private var shapePreview: List<InkItem> = emptyList()

    private val lassoPts = ArrayList<Float>()
    private val selected = LinkedHashSet<Long>()
    private val selMatrix = Matrix()
    private val selStartMatrix = Matrix()
    private var selBox = RectF()
    private var selStartX = 0f
    private var selStartY = 0f

    private var gStartSpan = 0f
    private var gStartZoom = 1f
    private var gLastX = 0f
    private var gLastY = 0f
    private var gPointers = 0
    private var gStartTime = 0L
    private var gMoved = false
    private var gMaxPointers = 0

    private val straighten = Runnable { straightenActiveStroke() }

    private class Builder(val brush: Brush, val color: Int, val width: Float, val opacity: Float) {
        var pts = FloatArray(4 * 256)
        var n = 0
        fun add(x: Float, y: Float, p: Float, t: Float) {
            if (n > 0) {
                val dx = x - pts[(n - 1) * 4]; val dy = y - pts[(n - 1) * 4 + 1]
                if (dx * dx + dy * dy < 0.25f) return
            }
            if ((n + 1) * 4 > pts.size) pts = pts.copyOf(pts.size * 2)
            val sp = if (n > 0) pts[(n - 1) * 4 + 2] * 0.55f + p * 0.45f else p
            pts[n * 4] = x; pts[n * 4 + 1] = y; pts[n * 4 + 2] = sp; pts[n * 4 + 3] = t
            n++
        }
        fun build() = InkItem(Ids.next(), 0, false, brush, color, width, opacity, pts.copyOf(n * 4), n)
    }

    // ================================================================= Öffentliche API: Seiten

    /**
     * Setzt die Seiten des Dokuments. Bereits geladene Inhalte bleiben erhalten;
     * geänderte Maße oder Vorlagen werden übernommen.
     */
    fun setPages(pages: List<Pair<PageInfo, PageStyle>>, scrollTo: Int = -1) {
        val old = slots.associateBy { it.info.id }
        val list = pages.map { (info, style) ->
            val s = old[info.id]
            if (s == null) Slot(info, style) else {
                val dimsChanged = s.info.width != info.width || s.info.height != info.height || s.info.rotation != info.rotation
                if (dimsChanged) { s.bg = null; s.bgWant = 0 }
                if (s.style != style || dimsChanged) s.nodeValid = false
                s.info = info; s.style = style
                s
            }
        }
        val firstLayout = slots.isEmpty()
        slots.clear(); slots.addAll(list)
        if (active != null && active !in slots) { active = null; selected.clear(); notifySelection() }
        layoutSlots()
        if (firstLayout) { needsFit = true; pendingScrollTo = scrollTo.coerceAtLeast(0) }
        else if (scrollTo >= 0) scrollToPage(scrollTo)
        updateMatrix()
        invalidate()
    }

    fun setItems(pageId: String, content: List<PageItem>) {
        val s = slots.firstOrNull { it.info.id == pageId } ?: return
        if (s.items != null && s.dirty) return
        s.items = ArrayList(content)
        s.nodeValid = false
        invalidate()
    }

    /** Inhalt einer Seite neu von der Festplatte holen (z. B. nach dem Drehen). */
    fun reloadItems(pageId: String) {
        val s = slots.firstOrNull { it.info.id == pageId } ?: return
        if (s == active) { selected.clear(); selMatrix.reset(); notifySelection() }
        s.items = null; s.requested = false; s.dirty = false; s.nodeValid = false
        invalidate()
    }

    fun setBackground(pageId: String, bmp: Bitmap?) {
        val s = slots.firstOrNull { it.info.id == pageId } ?: return
        s.bgPending = false
        if (bmp != null) { s.bg = bmp; s.nodeValid = false; invalidate() }
    }

    /** System meldet Speicherknappheit: alle PDF-Bilder freigeben, sie werden bei Bedarf neu geladen. */
    fun trimMemory() {
        for (s in slots) if (s.bg != null) { s.bg = null; s.bgWant = 0; s.nodeValid = false }
        invalidate()
    }

    /** Für einzelne Seiten außerhalb eines Dokuments (z. B. Karteikarten). */
    fun setPage(id: String, w: Float, h: Float, pageStyle: PageStyle, content: List<PageItem>, bg: Bitmap?, pdfBackground: Boolean) {
        val info = PageInfo(id, "", 0, w, h, pageStyle.template.ordinal, pageStyle.paperColor, pageStyle.lineColor, pageStyle.spacing, pageStyle.margin)
        slots.clear(); active = null
        setPages(listOf(info to pageStyle), 0)
        setItems(id, content)
        if (bg != null && !pdfBackground) setBackground(id, bg)
    }

    fun scrollToPage(i: Int) {
        val s = slots.getOrNull(i) ?: return
        if (width == 0 || needsFit) { pendingScrollTo = i; return }
        scroller.forceFinished(true)
        offY = 16f * density + topInset - s.top * scale()
        updateMatrix()
        checkVisible()
        invalidate()
    }

    /** Index der Seite in der Bildmitte. */
    fun currentIndex(): Int = visibleIndex.coerceAtLeast(0)

    fun currentPageId(): String? = slots.getOrNull(currentIndex())?.info?.id

    /** Liefert alle geänderten Seiten (Seiten-ID → Objekte) und setzt sie auf „gespeichert“. */
    fun takeDirty(): List<Pair<String, List<PageItem>>> {
        commitSelectionTransform()
        val out = ArrayList<Pair<String, List<PageItem>>>()
        for (s in slots) if (s.dirty && s.items != null) { out += s.info.id to ArrayList(s.items!!); s.dirty = false }
        return out
    }

    fun discardChanges(pageId: String) { slots.firstOrNull { it.info.id == pageId }?.dirty = false }

    fun itemsOf(pageId: String): List<PageItem>? = slots.firstOrNull { it.info.id == pageId }?.items?.let { ArrayList(it) }

    /** Objekte der aktuell sichtbaren Seite. */
    fun currentItems(): List<PageItem> = slots.getOrNull(currentIndex())?.items?.let { ArrayList(it) } ?: emptyList()

    // ================================================================= Öffentliche API: Bearbeiten

    fun undo() {
        val e = undoStack.removeLastOrNull() ?: return
        val s = slots.firstOrNull { it.info.id == e.pageId } ?: return
        selected.clear(); selMatrix.reset(); notifySelection()
        redoStack.addLast(HistoryEntry(e.pageId, ArrayList(s.items ?: EMPTY)))
        s.items = ArrayList(e.items)
        markChanged(s)
    }

    fun redo() {
        val e = redoStack.removeLastOrNull() ?: return
        val s = slots.firstOrNull { it.info.id == e.pageId } ?: return
        selected.clear(); selMatrix.reset(); notifySelection()
        undoStack.addLast(HistoryEntry(e.pageId, ArrayList(s.items ?: EMPTY)))
        s.items = ArrayList(e.items)
        markChanged(s)
    }

    /** Aktive Seite = sichtbare Seite (für Aktionen ohne Berührung, z. B. Einfügen). */
    private fun activateCurrent(): Boolean {
        val s = slots.getOrNull(currentIndex()) ?: return false
        if (s.items == null) return false
        if (active != s) { clearSelection(); active = s; updatePageMatrix() }
        return true
    }

    /** Mitte des sichtbaren Bereichs in Koordinaten der aktuellen Seite. */
    fun visibleCenter(): Pair<Float, Float> {
        val s = slots.getOrNull(currentIndex()) ?: return 500f to 700f
        val p = floatArrayOf(width / 2f, height / 2f)
        docInverse.mapPoints(p)
        return (p[0] - s.left).coerceIn(50f, s.w - 50f) to (p[1] - s.top).coerceIn(50f, s.h - 50f)
    }

    fun pageWidth() = (active ?: slots.getOrNull(currentIndex()))?.w ?: 1000f

    /** Oberkante des sichtbaren Bereichs (unter der Leiste) in Koordinaten der aktuellen Seite. */
    fun visibleTopOnPage(): Float {
        val sl = slots.getOrNull(currentIndex()) ?: return 100f
        val p = floatArrayOf(width / 2f, topInset + 8f * density)
        docInverse.mapPoints(p)
        return (p[1] - sl.top).coerceIn(0f, sl.h)
    }

    /** Rechteck eines Textfelds auf dem Bildschirm (aktive Seite). */
    fun textScreenRect(t: TextItem): RectF {
        val r = RectF(t.x, t.y, t.x + t.w, t.y + t.h)
        pageMatrix.mapRect(r)
        return r
    }

    /** Bildschirmpixel pro Seiteneinheit. */
    fun screenScale(): Float = scale()

    fun panBy(dx: Float, dy: Float) {
        scroller.forceFinished(true)
        offX += dx; offY += dy
        updateMatrix(); checkVisible(); invalidate()
    }

    fun deselect() { clearSelection(); invalidate() }

    /** Stil/PDF der Seite, auf der zuletzt geschrieben oder getippt wurde. */
    fun activeStyle(): PageStyle? = (active ?: slots.getOrNull(currentIndex()))?.style
    fun activeIsPdf(): Boolean = (active ?: slots.getOrNull(currentIndex()))?.pdf == true

    fun currentStyle(): PageStyle? = slots.getOrNull(currentIndex())?.style
    fun currentIsPdf(): Boolean = slots.getOrNull(currentIndex())?.pdf == true

    fun upsertText(t: TextItem) {
        if (active == null && !activateCurrent()) return
        commitSelectionTransform()
        pushHistory()
        val measured = t.copy(h = TextLayouts.measureHeight(t))
        val idx = items.indexOfFirst { it.id == t.id }
        if (t.text.isBlank()) { if (idx >= 0) items.removeAt(idx) }
        else if (idx >= 0) items[idx] = measured else items.add(measured)
        changed()
        refreshSelection()
    }

    fun addItems(list: List<PageItem>, select: Boolean, toActive: Boolean = false) {
        if (list.isEmpty()) return
        if (!(toActive && active?.items != null) && !activateCurrent()) return
        commitSelectionTransform()
        pushHistory()
        items.addAll(list)
        changed()
        if (select) {
            tool = Tool.LASSO
            onToolChanged?.invoke(Tool.LASSO)
            selected.clear(); list.forEach { selected.add(it.id) }
            selMatrix.reset(); computeSelBox(); active?.nodeValid = false; notifySelection()
        }
    }

    fun replaceItem(updated: PageItem) {
        val idx = items.indexOfFirst { it.id == updated.id }
        if (idx < 0) return
        commitSelectionTransform()
        pushHistory()
        items[idx] = updated
        changed()
        refreshSelection()
    }

    fun clearPage() {
        if (!activateCurrent() || items.none { !it.locked }) return
        pushHistory()
        items.removeAll { !it.locked }
        selected.clear(); selMatrix.reset(); notifySelection()
        changed()
    }

    fun unlockAll() {
        if (!activateCurrent() || items.none { it.locked }) return
        pushHistory()
        items = ArrayList(items.map { if (it.locked) it.withMeta(locked = false) else it })
        changed()
    }

    fun hasLocked() = slots.getOrNull(currentIndex())?.items?.any { it.locked } == true

    fun hasSelection() = selected.isNotEmpty()

    fun selectedItems(): List<PageItem> = items.filter { it.id in selected }.map { if (selMatrix.isIdentity) it else it.transformed(selMatrix) }

    fun deleteSelection() {
        if (selected.isEmpty()) return
        commitSelectionTransform()
        pushHistory()
        items.removeAll { it.id in selected }
        selected.clear(); notifySelection()
        changed()
    }

    fun duplicateSelection() {
        val copies = regroup(selectedItems().map { copyWithNewIds(it, 30f) })
        clearSelection()
        if (copies.isEmpty()) return
        pushHistory()
        items.addAll(copies)
        selected.clear(); copies.forEach { selected.add(it.id) }
        selMatrix.reset(); computeSelBox(); changed(); notifySelection()
    }

    fun recolorSelection(color: Int) {
        if (selected.isEmpty()) return
        commitSelectionTransform()
        pushHistory()
        items = ArrayList(items.map {
            if (it.id !in selected) it else when (it) {
                is InkItem -> it.withColor(color)
                is TextItem -> it.copy(color = color)
                else -> it
            }
        })
        changed()
        refreshSelection()
    }

    fun groupSelection(group: Boolean) {
        if (selected.isEmpty()) return
        commitSelectionTransform()
        pushHistory()
        val gid = if (group) Ids.next() else 0L
        items = ArrayList(items.map { if (it.id in selected) it.withMeta(groupId = gid) else it })
        changed()
        refreshSelection()
    }

    fun lockSelection() {
        if (selected.isEmpty()) return
        commitSelectionTransform()
        pushHistory()
        items = ArrayList(items.map { if (it.id in selected) it.withMeta(locked = true) else it })
        selected.clear(); notifySelection()
        changed()
    }

    fun replaceSelection(newItems: List<PageItem>) {
        commitSelectionTransform()
        pushHistory()
        items.removeAll { it.id in selected }
        items.addAll(newItems)
        selected.clear(); newItems.forEach { selected.add(it.id) }
        computeSelBox()
        changed()
        notifySelection()
    }

    fun clearSelection() {
        if (selected.isEmpty()) return
        commitSelectionTransform()
        selected.clear()
        active?.nodeValid = false
        notifySelection()
        invalidate()
    }

    fun paste(list: List<PageItem>) {
        if (list.isEmpty() || !activateCurrent()) return
        val (cx, cy) = visibleCenter()
        val b = RectF(list[0].bounds()); list.forEach { b.union(it.bounds()) }
        val m = Matrix().apply { setTranslate(cx - b.centerX(), cy - b.centerY()) }
        val copies = regroup(list.map { copyWithNewIds(it.transformed(m), 0f) })
        clearSelection()
        addItems(copies, true)
    }

    /** Einfügen mit der Mitte an (px, py) auf der aktiven Seite (z. B. nach langem Drücken). */
    fun pasteAt(list: List<PageItem>, px: Float, py: Float) {
        if (list.isEmpty() || active?.items == null) return
        val b = RectF(list[0].bounds()); list.forEach { b.union(it.bounds()) }
        val m = Matrix().apply { setTranslate(px - b.centerX(), py - b.centerY()) }
        val copies = regroup(list.map { copyWithNewIds(it.transformed(m), 0f) })
        clearSelection()
        addItems(copies, true, toActive = true)
    }

    fun revealAll(show: Boolean) {
        revealed.clear()
        if (show) slots.forEach { s -> s.items?.forEach { if (it is InkItem && it.brush == Brush.HIGHLIGHTER) revealed.add(it.id) } }
        slots.forEach { it.nodeValid = false }
        invalidate()
    }

    private fun copyWithNewIds(it: PageItem, offset: Float): PageItem {
        val moved = if (offset != 0f) it.transformed(Matrix().apply { setTranslate(offset, offset) }) else it
        return moved.withMeta(id = Ids.next(), locked = false)
    }

    private fun regroup(list: List<PageItem>): List<PageItem> {
        val map = HashMap<Long, Long>()
        return list.map { if (it.groupId == 0L) it else it.withMeta(groupId = map.getOrPut(it.groupId) { Ids.next() }) }
    }

    // ================================================================= Layout & Transformation

    private fun layoutSlots() {
        docW = slots.maxOfOrNull { it.w } ?: 1000f
        var y = 0f
        for (s in slots) {
            s.left = (docW - s.w) / 2f
            s.top = y
            y += s.h + gap
        }
        docH = (y - gap).coerceAtLeast(1f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw > 0 && w == oldw) {
            // Nur die Höhe hat sich geändert (z. B. andere Werkzeugleiste): Ansicht behalten
            updateMatrix(); checkVisible(); return
        }
        if (oldw > 0 && w > 0) pendingScrollTo = currentIndex()
        needsFit = true
    }

    private fun fitToView() {
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        // Hochkant: volle Breite. Quer: Seite etwas schmaler, damit mehr von ihr zu sehen ist.
        val landscape = w > h
        fitScale = if (landscape) min(w * 0.94f / docW, w * 0.62f / docW * 1.2f) else w * 0.94f / docW
        minZoom = min(1f, (h * 0.9f / (slots.firstOrNull()?.h ?: 1414f)) / fitScale) * 0.8f
        zoom = 1f
        offX = (w - docW * fitScale) / 2f
        offY = 16f * density + topInset
        needsFit = false
        updateMatrix()
        if (pendingScrollTo >= 0) { val i = pendingScrollTo; pendingScrollTo = -1; scrollToPage(i) }
        checkVisible()
    }

    private fun scale() = fitScale * zoom

    private fun clampOffsets() {
        val s = scale()
        val w = width.toFloat(); val h = height.toFloat()
        val dw = docW * s; val dh = docH * s
        val margin = 16f * density
        val top = margin + topInset; val bottom = margin + bottomInset
        offX = if (dw + 2 * margin <= w) (w - dw) / 2f else offX.coerceIn(w - dw - margin, margin)
        offY = if (dh + top + bottom <= h) offY.coerceIn(top, h - dh - bottom).let { if (dh < h * 0.5f) (h - dh) / 2f else it }
        else offY.coerceIn(h - dh - h * 0.35f, top)
    }

    private fun updateMatrix() {
        clampOffsets()
        val s = scale()
        viewMatrix.setScale(s, s)
        viewMatrix.postTranslate(offX, offY)
        viewMatrix.invert(docInverse)
        updatePageMatrix()
        onViewport?.invoke()
    }

    private fun updatePageMatrix() {
        val a = active
        pageMatrix.set(viewMatrix)
        if (a != null) pageMatrix.preTranslate(a.left, a.top)
        pageMatrix.invert(pageInverse)
    }

    /** Bildschirm → Koordinaten der aktiven Seite. */
    private fun toPage(x: Float, y: Float): FloatArray {
        pt[0] = x; pt[1] = y
        pageInverse.mapPoints(pt)
        return pt
    }

    private fun slotAt(x: Float, y: Float): Slot? {
        val p = floatArrayOf(x, y); docInverse.mapPoints(p)
        var best: Slot? = null; var bestD = Float.MAX_VALUE
        for (s in slots) {
            val d = when { p[1] < s.top -> s.top - p[1]; p[1] > s.top + s.h -> p[1] - s.top - s.h; else -> 0f }
            if (d < bestD) { bestD = d; best = s }
        }
        return if (bestD < gap) best else null
    }

    private fun checkVisible() {
        if (slots.isEmpty() || width == 0) return
        val p = floatArrayOf(width / 2f, height / 2f); docInverse.mapPoints(p)
        var idx = 0
        for ((i, s) in slots.withIndex()) if (p[1] >= s.top - gap / 2) idx = i
        if (idx != visibleIndex) { visibleIndex = idx; onPageVisible?.invoke(idx) }
    }

    // ================================================================= Zeichnen

    private fun recordSlot(s: Slot) {
        val c = s.node.beginRecording(s.w.toInt().coerceAtLeast(1), s.h.toInt().coerceAtLeast(1))
        s.node.setPosition(0, 0, s.w.toInt().coerceAtLeast(1), s.h.toInt().coerceAtLeast(1))
        try {
            val sink = CanvasSink(c)
            Renderer.drawPaper(sink, s.style, s.w, s.h, if (s.pdf) s.bg else null)
            val its = s.items
            if (its == null) {
                c.drawRect(0f, 0f, s.w, s.h, loadingPaint)
            } else if (coverMode) {
                val covers = its.filterIsInstance<InkItem>().filter { it.brush == Brush.HIGHLIGHTER && it.id !in revealed }
                Renderer.drawItems(sink, its, covers.map { it.id }.toSet())
                for (cv in covers) Renderer.drawInk(sink as DrawSink, Brush.MARKER, 0xFF4A4560.toInt(), cv.width * 1.25f, 1f, cv.pts, cv.n)
            } else {
                val skip = if (s == active && (selected.isNotEmpty() || editingTextId != 0L)) selected + editingTextId else emptySet()
                Renderer.drawItems(sink, its, skip)
            }
        } finally {
            s.node.endRecording()
        }
        s.nodeValid = true
    }

    override fun onDraw(canvas: Canvas) {
        if (needsFit) fitToView()
        // Nie außerhalb der eigenen Fläche zeichnen (sonst wird die Werkzeugleiste übermalt)
        canvas.clipRect(0, 0, width, height)
        canvas.drawColor(deskColor)
        if (slots.isEmpty()) return

        val top = floatArrayOf(0f, 0f); docInverse.mapPoints(top)
        val bottom = floatArrayOf(0f, height.toFloat()); docInverse.mapPoints(bottom)
        val s = scale()
        canvas.save()
        canvas.concat(viewMatrix)
        for ((i, slot) in slots.withIndex()) {
            val near = slot.top + slot.h >= top[1] - slot.h && slot.top <= bottom[1] + slot.h
            if (!near) {
                // Nicht sichtbare Seiten: großes PDF-Bild freigeben (Display-Liste ist ohnehin weg)
                if (slot.bg != null) { slot.bg = null; slot.bgWant = 0; slot.nodeValid = false; slot.node.discardDisplayList() }
                continue
            }
            if (slot.items == null && !slot.requested) { slot.requested = true; onNeedItems?.invoke(slot.info.id) }
            if (slot.pdf) {
                val want = (slot.w * s).toInt().coerceIn(400, MAX_BG_WIDTH)
                val have = slot.bg?.width ?: 0
                if (!slot.bgPending && (have < want * 0.75f || have > want * 2.5f) && mode != Mode.GESTURE && scroller.isFinished) {
                    slot.bgPending = true; slot.bgWant = want
                    onNeedBackground?.invoke(slot.info.id, want)
                }
            }
            val visible = slot.top + slot.h >= top[1] && slot.top <= bottom[1]
            if (!visible) continue
            canvas.save()
            canvas.translate(slot.left, slot.top)
            canvas.drawRect(3f, 5f, slot.w + 3f, slot.h + 5f, shadowPaint)
            // Android verwirft die Display-Liste, sobald die Seite eine Weile nicht gezeichnet wurde
            if (!slot.nodeValid || !slot.node.hasDisplayList()) recordSlot(slot)
            if (canvas.isHardwareAccelerated) canvas.drawRenderNode(slot.node)
            else drawSlotSoftware(canvas, slot)
            canvas.restore()
        }
        canvas.restore()

        // Aktive Seite: Auswahl, entstehender Strich, Formvorschau
        screenSink.canvas = canvas
        canvas.save()
        canvas.concat(pageMatrix)
        if (selected.isNotEmpty()) {
            canvas.save()
            canvas.concat(selMatrix)
            Renderer.drawItems(screenSink, items.filter { it.id in selected && it.id != editingTextId })
            canvas.restore()
        }
        stroke?.let { b -> drawLiveWithPrediction(b) }
        for (sh in shapePreview) Renderer.drawInk(screenSink, sh)
        for (hp in handPreview) Renderer.drawInk(screenSink, hp)
        if (handCaretX >= 0f) {
            caretPaint.strokeWidth = 2.5f / scale()
            canvas.drawLine(handCaretX, handCaretY - handCaretH, handCaretX, handCaretY + handCaretH * 0.25f, caretPaint)
        }
        canvas.restore()

        if (selected.isNotEmpty()) drawSelectionFrame(canvas)
        if (mode == Mode.LASSO && lassoPts.size >= 4) {
            val p = Path()
            p.moveTo(lassoPts[0], lassoPts[1])
            var i = 2
            while (i < lassoPts.size) { p.lineTo(lassoPts[i], lassoPts[i + 1]); i += 2 }
            canvas.drawPath(p, selPaint)
        }
        if (mode == Mode.ERASE && cursorX >= 0f) canvas.drawCircle(cursorX, cursorY, eraserRadiusPx(), cursorPaint)
    }

    private fun drawLiveWithPrediction(b: Builder) {
        val pe = if (mode == Mode.DRAW && b.n > 2) runCatching { predictor?.predict() }.getOrNull() else null
        if (pe == null) { Renderer.drawLiveInk(screenSink, b.brush, b.color, b.width, b.opacity, b.pts, b.n); return }
        val idx = pe.findPointerIndex(activePointer).let { if (it < 0) 0 else it }
        val extra = (pe.historySize + 1).coerceAtMost(4)
        val total = b.n + extra
        if (predictTmp.size < total * 4) predictTmp = FloatArray(total * 4 + 256)
        System.arraycopy(b.pts, 0, predictTmp, 0, b.n * 4)
        val last = (b.n - 1) * 4
        var n = b.n
        for (h in 0 until extra) {
            val hx = if (h < pe.historySize) pe.getHistoricalX(idx, h) else pe.getX(idx)
            val hy = if (h < pe.historySize) pe.getHistoricalY(idx, h) else pe.getY(idx)
            val pp = toPage(hx, hy)
            predictTmp[n * 4] = pp[0]; predictTmp[n * 4 + 1] = pp[1]
            predictTmp[n * 4 + 2] = b.pts[last + 2]; predictTmp[n * 4 + 3] = b.pts[last + 3]
            n++
        }
        pe.recycle()
        Renderer.drawLiveInk(screenSink, b.brush, b.color, b.width, b.opacity, predictTmp, n)
    }

    private fun drawSlotSoftware(canvas: Canvas, s: Slot) {
        val sink = CanvasSink(canvas)
        Renderer.drawPaper(sink, s.style, s.w, s.h, if (s.pdf) s.bg else null)
        s.items?.let { Renderer.drawItems(sink, it, if (s == active) selected else emptySet()) }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            offX = scroller.currX.toFloat(); offY = scroller.currY.toFloat()
            updateMatrix()
            checkVisible()
            postInvalidateOnAnimation()
        }
    }

    private fun selCorners(): FloatArray {
        val c = floatArrayOf(selBox.left, selBox.top, selBox.right, selBox.top, selBox.right, selBox.bottom, selBox.left, selBox.bottom)
        selMatrix.mapPoints(c)
        pageMatrix.mapPoints(c)
        return c
    }

    private fun rotateHandle(c: FloatArray): FloatArray {
        val mx = (c[0] + c[2]) / 2f; val my = (c[1] + c[3]) / 2f
        val ex = c[2] - c[0]; val ey = c[3] - c[1]
        val len = hypot(ex, ey).coerceAtLeast(1f)
        val d = 30f * density
        return floatArrayOf(mx + ey / len * d, my - ex / len * d, mx, my)
    }

    private fun drawSelectionFrame(canvas: Canvas) {
        val c = selCorners()
        val p = Path()
        p.moveTo(c[0], c[1]); p.lineTo(c[2], c[3]); p.lineTo(c[4], c[5]); p.lineTo(c[6], c[7]); p.close()
        canvas.drawPath(p, selPaint)
        val r = 11f * density
        for (k in 0 until 4) {
            canvas.drawCircle(c[k * 2], c[k * 2 + 1], r, handlePaint)
            canvas.drawCircle(c[k * 2], c[k * 2 + 1], r * 0.6f, handleFill)
        }
        val rh = rotateHandle(c)
        canvas.drawLine(rh[2], rh[3], rh[0], rh[1], selPaint)
        canvas.drawCircle(rh[0], rh[1], r, handlePaint)
        canvas.drawCircle(rh[0], rh[1], r * 0.45f, handleFill)
    }

    private fun eraserRadiusPx() = eraserSizeDp * density

    // ================================================================= Eingabe

    override fun onHoverEvent(event: MotionEvent): Boolean {
        val tt = event.getToolType(0)
        if (tt == MotionEvent.TOOL_TYPE_STYLUS || tt == MotionEvent.TOOL_TYPE_ERASER) {
            stylusNearUntil = event.eventTime + 500
            if (!stylusOnly) { stylusOnly = true; onStylusDetected?.invoke() }
        }
        return super.onHoverEvent(event)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        predictor?.record(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (e.pointerCount > 1 || hypot(e.x - downX, e.y - downY) > 10 * density) removeCallbacks(longPress)
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPress)
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDown(e)
            MotionEvent.ACTION_POINTER_DOWN -> onPointerDown(e)
            MotionEvent.ACTION_MOVE -> onMove(e)
            MotionEvent.ACTION_POINTER_UP -> onPointerUp(e)
            MotionEvent.ACTION_UP -> finish(e)
            MotionEvent.ACTION_CANCEL -> cancelInput()
        }
        if (mode == Mode.GESTURE) velocity?.addMovement(e)
        return true
    }

    private fun isPen(e: MotionEvent, i: Int): Boolean {
        val tt = e.getToolType(i)
        return tt == MotionEvent.TOOL_TYPE_STYLUS || tt == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun onDown(e: MotionEvent) {
        scroller.forceFinished(true)
        val pen = isPen(e, 0)
        if (pen && !stylusOnly) { stylusOnly = true; onStylusDetected?.invoke() }
        activePointer = e.getPointerId(0)
        downX = e.x; downY = e.y
        onCanvasDown?.invoke()
        fingerTextTap = false
        textGrab = null; textDrag = false
        when {
            pen || !stylusOnly || coverMode -> if (!startTool(e, 0)) beginGesture(e, -1)
            e.eventTime < stylusNearUntil -> mode = Mode.IGNORE
            (tool == Tool.TEXT || tool == Tool.HANDTEXT) && !coverMode -> if (activateAt(e.x, e.y)) { mode = Mode.TEXT_TAP; fingerTextTap = true } else beginGesture(e, -1)
            else -> beginGesture(e, -1)
        }
        if (mode == Mode.TEXT_TAP) {
            val p = toPage(e.x, e.y)
            textGrab = (items.lastOrNull { it is TextItem && !it.locked && it.hits(p[0], p[1], 6f) } as TextItem?)?.takeIf { it.id != editingTextId }
        }
        if ((mode == Mode.GESTURE && e.pointerCount == 1) || (mode == Mode.LASSO && selected.isEmpty())) postDelayed(longPress, 520)
    }

    /** Wählt die Seite unter dem Finger/Stift als aktive Seite. false = keine (geladene) Seite getroffen. */
    private fun activateAt(x: Float, y: Float): Boolean {
        val s = slotAt(x, y) ?: return false
        if (s.items == null) return false
        if (s != active) {
            if (selected.isNotEmpty()) clearSelection()
            active = s
            updatePageMatrix()
        }
        return true
    }

    private fun startTool(e: MotionEvent, i: Int): Boolean {
        val x = e.getX(i); val y = e.getY(i)
        if (!activateAt(x, y)) return false
        if (coverMode) { mode = Mode.COVER_TAP; return true }
        requestUnbufferedDispatch(e)
        val tt = e.getToolType(i)
        val buttonErase = (e.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0
        if (tt == MotionEvent.TOOL_TYPE_ERASER || buttonErase || tool == Tool.ERASER) {
            mode = Mode.ERASE
            eraseBefore = ArrayList(items)
            eraseChanged = false
            eraseAt(x, y)
            return true
        }
        when (tool) {
            Tool.PEN, Tool.HIGHLIGHTER -> {
                val hl = tool == Tool.HIGHLIGHTER
                if (hl && hlStraight) { beginShape(x, y); return true }
                mode = Mode.DRAW
                stroke = if (hl) Builder(Brush.HIGHLIGHTER, hlColor, hlWidth, hlOpacity) else Builder(penBrush, penColor, penWidth, penOpacity)
                val p = toPage(x, y)
                stroke?.add(p[0], p[1], pressure(e, i, -1), tilt(e, i, -1))
                scheduleStraighten()
                invalidate()
            }
            Tool.SHAPE -> beginShape(x, y)
            Tool.TEXT, Tool.HANDTEXT -> mode = Mode.TEXT_TAP
            Tool.LASSO -> startLassoOrSelection(x, y)
            Tool.ERASER -> Unit
        }
        return true
    }

    private fun onPointerDown(e: MotionEvent) {
        val idx = e.actionIndex
        when (mode) {
            Mode.GESTURE, Mode.IGNORE, Mode.NONE -> {
                if (isPen(e, idx)) {
                    if (mode == Mode.GESTURE) endGesture(false)
                    activePointer = e.getPointerId(idx)
                    downX = e.getX(idx); downY = e.getY(idx)
                    if (!startTool(e, idx)) beginGesture(e, -1)
                } else if (mode == Mode.GESTURE) beginGesture(e, -1)
            }
            else -> {
                val activeIdx = e.findPointerIndex(activePointer).coerceAtLeast(0)
                if (!isPen(e, idx) && !isPen(e, activeIdx)) {
                    abortToolForGesture()
                    beginGesture(e, -1)
                }
            }
        }
    }

    private fun onPointerUp(e: MotionEvent) {
        val idx = e.actionIndex
        if (mode == Mode.GESTURE) beginGesture(e, idx)
        else if (e.getPointerId(idx) == activePointer) finish(e)
    }

    private fun onMove(e: MotionEvent) {
        val idx = e.findPointerIndex(activePointer)
        when (mode) {
            Mode.DRAW -> {
                val b = stroke ?: return
                if (idx < 0) return
                for (h in 0 until e.historySize) {
                    val p = toPage(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h))
                    b.add(p[0], p[1], pressure(e, idx, h), tilt(e, idx, h))
                }
                val p = toPage(e.getX(idx), e.getY(idx))
                val before = b.n
                b.add(p[0], p[1], pressure(e, idx, -1), tilt(e, idx, -1))
                if (b.n != before) scheduleStraighten()
                invalidate()
            }
            Mode.ERASE -> {
                if (idx < 0) return
                for (h in 0 until e.historySize) eraseAt(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h))
                eraseAt(e.getX(idx), e.getY(idx))
            }
            Mode.SHAPE -> if (idx >= 0) updateShape(e.getX(idx), e.getY(idx))
            Mode.LASSO -> if (idx >= 0) { lassoPts.add(e.getX(idx)); lassoPts.add(e.getY(idx)); invalidate() }
            Mode.SEL_MOVE, Mode.SEL_SCALE, Mode.SEL_ROTATE -> if (idx >= 0) dragSelection(e.getX(idx), e.getY(idx))
            Mode.TEXT_TAP -> if (idx >= 0 && hypot(e.getX(idx) - downX, e.getY(idx) - downY) > 12 * density) {
                val g = textGrab
                if (g != null) {
                    // Textfeld anfassen und verschieben (wie ein Bild)
                    onTextDrag?.invoke()
                    selected.clear(); selected.add(g.id)
                    computeSelBox(); selMatrix.reset(); selStartMatrix.reset()
                    selStartX = downX; selStartY = downY
                    textDrag = true
                    mode = Mode.SEL_MOVE
                    active?.nodeValid = false
                    dragSelection(e.getX(idx), e.getY(idx))
                } else if (fingerTextTap) {
                    // Finger bewegt sich auf leerer Fläche: scrollen statt Textfeld
                    fingerTextTap = false; mode = Mode.NONE; beginGesture(e, -1)
                }
            }
            Mode.GESTURE -> moveGesture(e)
            else -> Unit
        }
    }

    private fun finish(e: MotionEvent?) {
        removeCallbacks(straighten)
        when (mode) {
            Mode.DRAW -> commitStroke()
            Mode.ERASE -> finishErase()
            Mode.SHAPE -> commitShape()
            Mode.LASSO -> finishLasso()
            Mode.SEL_MOVE, Mode.SEL_SCALE, Mode.SEL_ROTATE -> {
                val moved = e != null && hypot(e.x - downX, e.y - downY) > 8 * density
                if (moved) commitSelectionTransform()
                else { selMatrix.set(selStartMatrix); if (mode == Mode.SEL_MOVE && e != null && !textDrag) tapInSelection(e.x, e.y) }
                if (textDrag) { textDrag = false; clearSelection(); active?.nodeValid = false; invalidate() }
                notifySelection()
            }
            Mode.TEXT_TAP -> if (e != null && hypot(e.x - downX, e.y - downY) < 12 * density) {
                val p = toPage(downX, downY)
                val px = p[0]; val py = p[1]
                if (tool == Tool.HANDTEXT) onHandTextTap?.invoke(px, py)
                else {
                    val hit = items.lastOrNull { it is TextItem && !it.locked && it.hits(px, py, 6f) } as TextItem?
                    onTextRequest?.invoke(hit, px, py)
                }
            }
            Mode.COVER_TAP -> if (e != null && hypot(e.x - downX, e.y - downY) < 14 * density) {
                val p = toPage(downX, downY)
                val px = p[0]; val py = p[1]
                val tol = 8f * density / scale()
                val hit = items.lastOrNull { it is InkItem && it.brush == Brush.HIGHLIGHTER && it.hits(px, py, tol) }
                if (hit != null) { if (!revealed.add(hit.id)) revealed.remove(hit.id); active?.nodeValid = false }
            }
            Mode.GESTURE -> { endGesture(true); return }
            else -> Unit
        }
        mode = Mode.NONE
        activePointer = -1
        invalidate()
    }

    private fun cancelInput() {
        removeCallbacks(straighten)
        stroke = null
        shapePreview = emptyList()
        lassoPts.clear()
        eraseBefore?.let { if (eraseChanged) { items = ArrayList(it); active?.nodeValid = false } }
        eraseBefore = null
        cursorX = -1f
        if (mode == Mode.SEL_MOVE || mode == Mode.SEL_SCALE || mode == Mode.SEL_ROTATE) selMatrix.set(selStartMatrix)
        mode = Mode.NONE
        activePointer = -1
        velocity?.recycle(); velocity = null
        invalidate()
    }

    private fun abortToolForGesture() {
        removeCallbacks(straighten)
        stroke = null
        shapePreview = emptyList()
        lassoPts.clear()
        if (mode == Mode.ERASE) finishErase()
        if (mode == Mode.SEL_MOVE || mode == Mode.SEL_SCALE || mode == Mode.SEL_ROTATE) selMatrix.set(selStartMatrix)
    }

    private fun pressure(e: MotionEvent, i: Int, h: Int): Float {
        if (!isPen(e, i)) return 0.55f
        val p = if (h < 0) e.getPressure(i) else e.getHistoricalPressure(i, h)
        return p.coerceIn(0.05f, 1f)
    }

    private fun tilt(e: MotionEvent, i: Int, h: Int): Float {
        if (!isPen(e, i)) return 0f
        val t = if (h < 0) e.getAxisValue(MotionEvent.AXIS_TILT, i) else e.getHistoricalAxisValue(MotionEvent.AXIS_TILT, i, h)
        return (t / 1.5708f).coerceIn(0f, 1f)
    }

    // ---------- Striche

    private fun scheduleStraighten() {
        removeCallbacks(straighten)
        postDelayed(straighten, 650)
    }

    private fun straightenActiveStroke() {
        val b = stroke ?: return
        if (mode != Mode.DRAW || b.n < 8) return
        val x0 = b.pts[0]; val y0 = b.pts[1]
        val x1 = b.pts[(b.n - 1) * 4]; val y1 = b.pts[(b.n - 1) * 4 + 1]
        val len = hypot(x1 - x0, y1 - y0)
        if (len < 40f) return
        var maxDev = 0f
        for (i in 0 until b.n) maxDev = maxOf(maxDev, segDist(b.pts[i * 4], b.pts[i * 4 + 1], x0, y0, x1, y1))
        if (maxDev > len * 0.12f) return
        val nb = Builder(b.brush, b.color, b.width, b.opacity)
        val p = b.pts[(b.n - 1) * 4 + 2]
        nb.add(x0, y0, p, 0f); nb.add(x1, y1, p, 0f)
        stroke = nb
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        invalidate()
    }

    private fun commitStroke() {
        val b = stroke ?: return
        stroke = null
        if (b.n == 0 || active == null) return
        // Durchkritzeln = Löschen: Zickzack über etwas → das Darunterliegende und das Gekritzel verschwinden
        if (scribbleErase && b.brush != Brush.HIGHLIGHTER && tryScribbleErase(b.pts, b.n)) return
        pushHistory()
        items.add(b.build())
        changed()
    }

    /** Durchkritzeln zum Löschen an/aus (Einstellung). */
    var scribbleErase = true

    /**
     * Ist der Strich ein Gekritzel (mehrfaches Hin und Her) über vorhandenem Inhalt?
     * Dann wird alles gelöscht, was überwiegend darunter liegt, und true zurückgegeben.
     */
    private fun tryScribbleErase(pts: FloatArray, n: Int): Boolean {
        if (n < 12) return false
        val st = InkItem.STRIDE
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var len = 0f
        for (i in 0 until n) {
            val x = pts[i * st]; val y = pts[i * st + 1]
            minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y)
            if (i > 0) len += hypot(x - pts[(i - 1) * st], y - pts[(i - 1) * st + 1])
        }
        val w = maxX - minX; val h = maxY - minY
        val span = maxOf(w, h)
        if (span < 12f || len < span * 2.6f) return false
        // Richtungswechsel entlang der Hauptachse zählen (mit kleiner Schwelle gegen Zittern)
        val horizontal = w >= h
        val thr = span * 0.08f
        var reversals = 0; var dir = 0; var anchor = if (horizontal) pts[0] else pts[1]
        for (i in 1 until n) {
            val v = if (horizontal) pts[i * st] else pts[i * st + 1]
            val d = v - anchor
            if (dir >= 0 && d < -thr) { if (dir > 0) reversals++; dir = -1; anchor = v }
            else if (dir <= 0 && d > thr) { if (dir < 0) reversals++; dir = 1; anchor = v }
            else if ((dir > 0 && v > anchor) || (dir < 0 && v < anchor)) anchor = v
        }
        if (reversals < 4) return false
        // Was liegt unter dem Gekritzel?
        val box = RectF(minX, minY, maxX, maxY)
        val pad = maxOf(penWidth * 2f, span * 0.04f)
        val hitBox = RectF(box).apply { inset(-pad, -pad) }
        val r = maxOf(penWidth * 1.5f, 4f)
        val victims = HashSet<Long>()
        for (it in items) {
            if (it.locked) continue
            val ib = it.bounds()
            if (!RectF.intersects(hitBox, ib)) continue
            val inter = RectF(ib); if (!inter.intersect(hitBox)) continue
            val area = maxOf(ib.width() * ib.height(), 1f)
            val covered = inter.width() * inter.height() / area
            val thin = ib.width() < 8f || ib.height() < 8f // z. B. ein waagrechter Strich
            val mostlyInside = covered >= 0.55f || (thin && inter.width() >= ib.width() * 0.6f && inter.height() >= ib.height() * 0.6f)
            if (!mostlyInside) continue
            // wirklich getroffen? (das Gekritzel geht über das Objekt)
            var hit = false
            var i = 0
            while (i < n && !hit) {
                if (it.hits(pts[i * st], pts[i * st + 1], r)) hit = true
                i += 2
            }
            if (hit || it !is InkItem) victims += it.id
        }
        if (victims.isEmpty()) return false
        pushHistory()
        items.removeAll { it.id in victims }
        performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        changed()
        return true
    }

    // ---------- Formen

    private fun beginShape(x: Float, y: Float) {
        mode = Mode.SHAPE
        val p = toPage(x, y)
        shapeStartX = p[0]; shapeStartY = p[1]
        shapePreview = emptyList()
    }

    private fun updateShape(x: Float, y: Float) {
        val p = toPage(x, y)
        shapePreview = if (tool == Tool.HIGHLIGHTER) {
            Shapes.build(ShapeType.LINE, shapeStartX, shapeStartY, p[0], p[1], Brush.HIGHLIGHTER, hlColor, hlWidth, hlOpacity)
        } else {
            Shapes.build(shapeType, shapeStartX, shapeStartY, p[0], p[1], penBrush, penColor, penWidth, penOpacity)
        }
        invalidate()
    }

    private fun commitShape() {
        val list = shapePreview
        shapePreview = emptyList()
        if (list.isEmpty()) return
        val b = RectF(list[0].bounds()); list.forEach { b.union(it.bounds()) }
        if (b.width() < 6f && b.height() < 6f) return
        pushHistory()
        val gid = if (list.size > 1) Ids.next() else 0L
        items.addAll(list.map { if (gid != 0L) it.withMeta(groupId = gid) else it })
        changed()
    }

    // ---------- Radieren

    private fun eraseAt(sx: Float, sy: Float) {
        cursorX = sx; cursorY = sy
        val p = toPage(sx, sy)
        val px = p[0]; val py = p[1]
        val r = eraserRadiusPx() / scale()
        var changedAny = false
        val list = items
        var i = list.size - 1
        while (i >= 0) {
            val it = list[i]
            if (!it.locked && eraserMode != EraserMode.OBJECT && it is TextItem && it.font == Fonts.HAND && it.hits(px, py, r)) {
                val ink = de.inknote.app.handwriting.HandText.toInk(it)
                list.removeAt(i); list.addAll(i, ink)
                changedAny = true
                i += ink.size
                i--
                continue
            }
            if (!it.locked) {
                when (eraserMode) {
                    EraserMode.STROKE -> if (it is InkItem && it.hits(px, py, r)) { list.removeAt(i); changedAny = true }
                    EraserMode.OBJECT -> if (it.hits(px, py, r)) { list.removeAt(i); changedAny = true }
                    EraserMode.PARTIAL -> if (it is InkItem) {
                        val parts = it.eraseAt(px, py, r) { Ids.next() }
                        if (parts != null) {
                            list.removeAt(i)
                            list.addAll(i, parts.filter { s -> s.n > 0 })
                            changedAny = true
                        }
                    }
                }
            }
            i--
        }
        if (changedAny) { active?.nodeValid = false; eraseChanged = true }
        invalidate()
    }

    private fun finishErase() {
        val before = eraseBefore
        eraseBefore = null
        cursorX = -1f
        val a = active
        if (before != null && eraseChanged && a != null) {
            undoStack.addLast(HistoryEntry(a.info.id, before)); trimHistory()
            redoStack.clear()
            changed()
        }
        eraseChanged = false
    }

    // ---------- Lasso & Auswahl

    private fun startLassoOrSelection(x: Float, y: Float) {
        if (selected.isNotEmpty()) {
            val c = selCorners()
            val rh = rotateHandle(c)
            val hr = 30f * density
            selStartMatrix.set(selMatrix)
            selStartX = x; selStartY = y
            if (hypot(x - rh[0], y - rh[1]) < hr) { mode = Mode.SEL_ROTATE; return }
            for (k in 0 until 4) if (hypot(x - c[k * 2], y - c[k * 2 + 1]) < hr) { scaleAnchor = (k + 2) % 4; mode = Mode.SEL_SCALE; return }
            when {
                pointInPoly(x, y, c) -> { mode = Mode.SEL_MOVE; return }
            }
            clearSelection()
        }
        mode = Mode.LASSO
        lassoPts.clear()
        lassoPts.add(x); lassoPts.add(y)
    }

    private fun dragSelection(x: Float, y: Float) {
        selMatrix.set(selStartMatrix)
        when (mode) {
            Mode.SEL_MOVE -> {
                val s = scale()
                selMatrix.postTranslate((x - selStartX) / s, (y - selStartY) / s)
            }
            Mode.SEL_SCALE -> {
                val a = when (scaleAnchor) {
                    0 -> floatArrayOf(selBox.left, selBox.top)
                    1 -> floatArrayOf(selBox.right, selBox.top)
                    2 -> floatArrayOf(selBox.right, selBox.bottom)
                    else -> floatArrayOf(selBox.left, selBox.bottom)
                }
                selStartMatrix.mapPoints(a)
                val start = toPage(selStartX, selStartY).copyOf()
                val now = toPage(x, y).copyOf()
                val d0 = hypot(start[0] - a[0], start[1] - a[1]).coerceAtLeast(1f)
                val f = (hypot(now[0] - a[0], now[1] - a[1]) / d0).coerceIn(0.1f, 10f)
                selMatrix.postScale(f, f, a[0], a[1])
            }
            Mode.SEL_ROTATE -> {
                val ctr = floatArrayOf(selBox.centerX(), selBox.centerY())
                selStartMatrix.mapPoints(ctr)
                val start = toPage(selStartX, selStartY).copyOf()
                val now = toPage(x, y).copyOf()
                val a0 = atan2(start[1] - ctr[1], start[0] - ctr[0])
                val a1 = atan2(now[1] - ctr[1], now[0] - ctr[0])
                selMatrix.postRotate(Math.toDegrees((a1 - a0).toDouble()).toFloat(), ctr[0], ctr[1])
            }
            else -> Unit
        }
        invalidate()
    }

    private fun tapInSelection(x: Float, y: Float) {
        val sel = items.filter { it.id in selected }
        if (sel.size == 1 && sel[0] is TextItem) {
            val p = toPage(x, y)
            onTextRequest?.invoke(sel[0] as TextItem, p[0], p[1])
        }
    }

    private fun finishLasso() {
        val pts = lassoPts.toFloatArray()
        lassoPts.clear()
        val tapped = pts.size < 8 || polyLength(pts) < 24 * density
        selected.clear()
        if (tapped) {
            val p = toPage(downX, downY)
            val px = p[0]; val py = p[1]
            val tol = 10f * density / scale()
            items.lastOrNull { !it.locked && it.hits(px, py, tol) }?.let { selected.add(it.id) }
        } else {
            val poly = pts.copyOf()
            pageInverse.mapPoints(poly)
            val test = { x: Float, y: Float -> pointInPoly(x, y, poly) }
            for (it in items) if (!it.locked && it.insideFraction(test) >= 0.5f) selected.add(it.id)
        }
        val groups = items.filter { it.id in selected && it.groupId != 0L }.map { it.groupId }.toSet()
        if (groups.isNotEmpty()) items.forEach { if (it.groupId in groups && !it.locked) selected.add(it.id) }
        selMatrix.reset()
        computeSelBox()
        active?.nodeValid = false
        notifySelection()
    }

    private fun polyLength(p: FloatArray): Float {
        var l = 0f; var i = 2
        while (i + 1 < p.size) { l += hypot(p[i] - p[i - 2], p[i + 1] - p[i - 1]); i += 2 }
        return l
    }

    private fun computeSelBox() {
        val sel = items.filter { it.id in selected }
        if (sel.isEmpty()) { selBox = RectF(); return }
        val b = RectF(sel[0].bounds())
        sel.forEach { b.union(it.bounds()) }
        b.inset(-8f, -8f)
        selBox = b
    }

    /** Auswahl um ihre Mitte vergrößern (f > 1) oder verkleinern (f < 1). */
    fun scaleSelection(f: Float) {
        if (selected.isEmpty()) return
        commitSelectionTransform()
        selMatrix.reset()
        selMatrix.postScale(f, f, selBox.centerX(), selBox.centerY())
        commitSelectionTransform()
        active?.nodeValid = false
        notifySelection()
        invalidate()
    }

    private fun commitSelectionTransform() {
        if (selMatrix.isIdentity || selected.isEmpty()) { selMatrix.reset(); return }
        pushHistory()
        val m = Matrix(selMatrix)
        items = ArrayList(items.map { if (it.id in selected) it.transformed(m) else it })
        selMatrix.reset()
        computeSelBox()
        changed()
    }

    private fun refreshSelection() {
        val ids = items.map { it.id }.toSet()
        selected.retainAll(ids)
        computeSelBox()
        active?.nodeValid = false
        notifySelection()
        invalidate()
    }

    private fun notifySelection() {
        if (selected.isEmpty()) { onSelection?.invoke(null); return }
        val sel = items.filter { it.id in selected }
        val c = selCorners()
        val top = minOf(minOf(c[1], c[3]), minOf(c[5], c[7]))
        val bottom = maxOf(maxOf(c[1], c[3]), maxOf(c[5], c[7]))
        val cx = (minOf(minOf(c[0], c[2]), minOf(c[4], c[6])) + maxOf(maxOf(c[0], c[2]), maxOf(c[4], c[6]))) / 2f
        onSelection?.invoke(
            SelectionInfo(
                count = sel.size,
                hasInk = sel.any { it is InkItem },
                hasText = sel.any { it is TextItem },
                singleImage = sel.singleOrNull() as? ImageItem,
                singleText = sel.singleOrNull() as? TextItem,
                grouped = sel.isNotEmpty() && sel.all { it.groupId != 0L && it.groupId == sel[0].groupId },
                screenTop = top, screenBottom = bottom, screenCenterX = cx,
            )
        )
    }

    private fun pointInPoly(x: Float, y: Float, p: FloatArray): Boolean {
        var inside = false
        val n = p.size / 2
        var j = n - 1
        for (i in 0 until n) {
            val xi = p[i * 2]; val yi = p[i * 2 + 1]; val xj = p[j * 2]; val yj = p[j * 2 + 1]
            if ((yi > y) != (yj > y)) {
                val dy = if (yj - yi == 0f) 1e-6f else yj - yi
                if (x < (xj - xi) * (y - yi) / dy + xi) inside = !inside
            }
            j = i
        }
        return inside
    }

    // ---------- Scrollen, Zoomen, Zwei-Finger-Tippen

    private fun beginGesture(e: MotionEvent, excludeIndex: Int) {
        if (mode != Mode.GESTURE) {
            gStartTime = e.eventTime
            gMoved = false
            gMaxPointers = 0
            velocity?.recycle()
            velocity = VelocityTracker.obtain().also { it.addMovement(e) }
        }
        mode = Mode.GESTURE
        var sx = 0f; var sy = 0f; var count = 0
        for (i in 0 until e.pointerCount) {
            if (i == excludeIndex) continue
            sx += e.getX(i); sy += e.getY(i); count++
        }
        if (count == 0) return
        gMaxPointers = maxOf(gMaxPointers, count)
        gLastX = sx / count; gLastY = sy / count
        gPointers = count
        gStartSpan = span(e, excludeIndex, gLastX, gLastY)
        gStartZoom = zoom
        if (selected.isNotEmpty() && (pinchSel || (count >= 2 && nearSelection(gLastX, gLastY)))) {
            if (!pinchSel) { pinchSel = true; gMoved = true }
            pinchBase.set(selMatrix)
            pinchSpan = if (count >= 2) gStartSpan else 0f
            val pp = toPage(gLastX, gLastY); pinchX = pp[0]; pinchY = pp[1]
        }
    }

    private fun nearSelection(x: Float, y: Float): Boolean {
        val c = selCorners()
        val m = 40f * density
        val minX = minOf(minOf(c[0], c[2]), minOf(c[4], c[6])) - m; val maxX = maxOf(maxOf(c[0], c[2]), maxOf(c[4], c[6])) + m
        val minY = minOf(minOf(c[1], c[3]), minOf(c[5], c[7])) - m; val maxY = maxOf(maxOf(c[1], c[3]), maxOf(c[5], c[7])) + m
        return x in minX..maxX && y in minY..maxY
    }

    private fun span(e: MotionEvent, excludeIndex: Int, cx: Float, cy: Float): Float {
        var sum = 0f; var count = 0
        for (i in 0 until e.pointerCount) {
            if (i == excludeIndex) continue
            sum += hypot(e.getX(i) - cx, e.getY(i) - cy); count++
        }
        return if (count > 0) sum / count else 0f
    }

    private fun moveGesture(e: MotionEvent) {
        if (e.pointerCount != gPointers) { beginGesture(e, -1); return }
        var sx = 0f; var sy = 0f
        for (i in 0 until e.pointerCount) { sx += e.getX(i); sy += e.getY(i) }
        val cx = sx / e.pointerCount; val cy = sy / e.pointerCount
        if (pinchSel) {
            val f = if (e.pointerCount >= 2 && pinchSpan > 10f) (span(e, -1, cx, cy) / pinchSpan).coerceIn(0.1f, 10f) else 1f
            val now = toPage(cx, cy)
            selMatrix.set(pinchBase)
            selMatrix.postScale(f, f, pinchX, pinchY)
            selMatrix.postTranslate(now[0] - pinchX, now[1] - pinchY)
            invalidate()
            return
        }
        if (hypot(cx - gLastX, cy - gLastY) > 3f * density) gMoved = true
        val oldScale = scale()
        if (e.pointerCount >= 2 && gStartSpan > 10f) {
            val s = span(e, -1, cx, cy)
            if (abs(s - gStartSpan) > 8f * density) gMoved = true
            zoom = (gStartZoom * s / gStartSpan).coerceIn(minZoom, maxZoom)
        }
        val newScale = scale()
        val px = (gLastX - offX) / oldScale; val py = (gLastY - offY) / oldScale
        offX = cx - px * newScale; offY = cy - py * newScale
        gLastX = cx; gLastY = cy
        updateMatrix()
        checkVisible()
        invalidate()
    }

    private fun endGesture(allowFling: Boolean) {
        if (pinchSel) {
            pinchSel = false
            mode = Mode.NONE; activePointer = -1
            commitSelectionTransform()
            active?.nodeValid = false
            velocity?.recycle(); velocity = null
            notifySelection(); invalidate()
            return
        }
        val quickTap = twoFingerUndo && gMaxPointers == 2 && !gMoved &&
            android.os.SystemClock.uptimeMillis() - gStartTime < 300
        mode = Mode.NONE
        activePointer = -1
        if (quickTap) {
            undo()
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        } else if (allowFling && gMoved) {
            val v = velocity
            if (v != null) {
                v.computeCurrentVelocity(1000)
                val vx = v.xVelocity; val vy = v.yVelocity
                if (hypot(vx, vy) > 600f) {
                    val s = scale()
                    val w = width.toFloat(); val h = height.toFloat()
                    val minX = min(offX, w - docW * s - 16 * density).toInt(); val maxX = max(offX, 16 * density).toInt()
                    val minY = (h - docH * s - h * 0.35f).toInt(); val maxY = (16 * density + topInset).toInt()
                    scroller.fling(offX.toInt(), offY.toInt(), vx.toInt(), vy.toInt(), minX, maxX, min(minY, maxY), maxY)
                    postInvalidateOnAnimation()
                }
            }
        }
        velocity?.recycle(); velocity = null
        if (selected.isNotEmpty()) notifySelection()
        invalidate()
    }

    // ---------- Helfer

    private fun pushHistory() {
        val a = active ?: return
        undoStack.addLast(HistoryEntry(a.info.id, ArrayList(a.items ?: EMPTY)))
        trimHistory()
        redoStack.clear()
    }

    private fun trimHistory() { while (undoStack.size > 150) undoStack.removeFirst() }

    private fun changed() {
        active?.let { markChanged(it) }
    }

    private fun markChanged(s: Slot) {
        s.dirty = true
        s.nodeValid = false
        notifyHistory()
        onChanged?.invoke()
        invalidate()
    }

    private fun notifyHistory() = onHistory?.invoke(undoStack.isNotEmpty(), redoStack.isNotEmpty())

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(straighten)
        scroller.forceFinished(true)
        slots.forEach { it.node.discardDisplayList(); it.nodeValid = false }
    }

    companion object {
        private val EMPTY = ArrayList<PageItem>()
        /** Höchstbreite für PDF-Hintergründe (≈ 25 MB pro Seite). */
        const val MAX_BG_WIDTH = 2600
    }
}

/** Formen als Handschrift-Objekte (bleiben radier- und auswählbar). */
object Shapes {
    fun build(type: ShapeType, x0: Float, y0: Float, x1: Float, y1: Float, brush: Brush, color: Int, width: Float, opacity: Float): List<InkItem> {
        fun ink(p: FloatArray): InkItem {
            val n = p.size / 2
            val pts = FloatArray(n * 4)
            for (i in 0 until n) { pts[i * 4] = p[i * 2]; pts[i * 4 + 1] = p[i * 2 + 1]; pts[i * 4 + 2] = 0.6f; pts[i * 4 + 3] = 0f }
            return InkItem(Ids.next(), 0, false, brush, color, width, opacity, pts, n)
        }
        fun poly(vararg p: Float): InkItem {
            val out = ArrayList<Float>()
            val n = p.size / 2
            for (i in 0 until n - 1) {
                val ax = p[i * 2]; val ay = p[i * 2 + 1]; val bx = p[i * 2 + 2]; val by = p[i * 2 + 3]
                for (k in 0 until 8) { val t = k / 8f; out += ax + (bx - ax) * t; out += ay + (by - ay) * t }
            }
            out += p[(n - 1) * 2]; out += p[(n - 1) * 2 + 1]
            return ink(out.toFloatArray())
        }
        val l = minOf(x0, x1); val r = maxOf(x0, x1); val t = minOf(y0, y1); val b = maxOf(y0, y1)
        return when (type) {
            ShapeType.LINE -> listOf(ink(floatArrayOf(x0, y0, x1, y1)))
            ShapeType.ARROW -> {
                val ang = atan2(y1 - y0, x1 - x0)
                val len = (hypot(x1 - x0, y1 - y0) * 0.18f).coerceIn(14f, 60f)
                val a1 = ang + Math.PI.toFloat() * 0.82f
                val a2 = ang - Math.PI.toFloat() * 0.82f
                listOf(
                    ink(floatArrayOf(x0, y0, x1, y1)),
                    poly(x1 + len * cos(a1), y1 + len * sin(a1), x1, y1, x1 + len * cos(a2), y1 + len * sin(a2)),
                )
            }
            ShapeType.RECT -> listOf(poly(l, t, r, t, r, b, l, b, l, t))
            ShapeType.TRIANGLE -> listOf(poly((l + r) / 2f, t, r, b, l, b, (l + r) / 2f, t))
            ShapeType.ELLIPSE -> {
                val cx = (l + r) / 2f; val cy = (t + b) / 2f; val rx = (r - l) / 2f; val ry = (b - t) / 2f
                val steps = 72
                val p = FloatArray((steps + 1) * 2)
                for (i in 0..steps) {
                    val a = 2 * Math.PI * i / steps
                    p[i * 2] = cx + rx * cos(a).toFloat(); p[i * 2 + 1] = cy + ry * sin(a).toFloat()
                }
                listOf(ink(p))
            }
        }
    }
}
