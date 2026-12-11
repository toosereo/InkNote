@file:OptIn(ExperimentalMaterial3Api::class)

package de.inknote.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.key
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoFixNormal
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AppSettings
import de.inknote.app.data.PageInfo
import de.inknote.app.data.newId
import de.inknote.app.handwriting.HandFont
import de.inknote.app.ink.InkCanvasView
import de.inknote.app.ink.PdfPages
import de.inknote.app.ink.SelectionInfo
import de.inknote.app.model.Ids
import de.inknote.app.model.ImageItem
import de.inknote.app.model.PageItem
import de.inknote.app.model.TextItem
import de.inknote.app.model.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Zwischenablage für Objekte – funktioniert über Seiten und Notizbücher hinweg. */
object InkClipboard {
    var items: List<PageItem> = emptyList()
}

/** Merkt sich die zuletzt geöffnete Seite je Dokument. */
object LastPage {
    val map = HashMap<String, Int>()
}

/** Erweiterungen aus späteren Ausbaustufen (Handschrifterkennung, Audio, Export …). */
object EditorHooks {
    /** Zusätzliche Einträge im Auswahlmenü: (Beschriftung, Aktion mit ausgewählten Objekten → Ersatz oder null). */
    val selectionActions = ArrayList<Pair<String, suspend (List<PageItem>) -> List<PageItem>?>>()
    /** Zusätzliche Einträge im ⋮-Menü des Editors. */
    val menuEntries = ArrayList<@Composable (EditorContext, () -> Unit) -> Unit>()
    /** Inhalte über der Zeichenfläche (z. B. Audio-Leiste). */
    val overlays = ArrayList<@Composable (EditorContext) -> Unit>()
    /** Wird nach dem Speichern einer Seite aufgerufen (z. B. Handschrift für die Suche erkennen). */
    var onPageSaved: ((docId: String, pageId: String, items: List<PageItem>) -> Unit)? = null
}

/** Was Erweiterungen über den Editor wissen dürfen. */
class EditorContext(val docId: String, val page: PageInfo?, val pages: List<PageInfo>, val view: InkCanvasView, val save: () -> Unit, val goToPage: (Int) -> Unit)

/** Werkzeug-Einstellungen bleiben beim Wechsel zwischen Notizbüchern erhalten. */
val tools = ToolState()

@Composable
fun EditorScreen(docId: String, startPage: Int, settings: AppSettings, onBack: () -> Unit, topExtra: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    val doc by repo.dao.docFlow(docId).collectAsState(null)
    val pages by repo.dao.pagesFlow(docId).collectAsState(emptyList())
    var pageIndex by rememberSaveable { mutableIntStateOf(if (startPage >= 0) startPage else LastPage.map[docId] ?: 0) }
    val page = pages.getOrNull(pageIndex.coerceAtMost((pages.size - 1).coerceAtLeast(0)))
    LaunchedEffect(pages.size) { if (pages.isNotEmpty() && pageIndex > pages.size - 1) pageIndex = pages.size - 1 }
    LaunchedEffect(pageIndex) { LastPage.map[docId] = pageIndex }

    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<SelectionInfo?>(null) }
    var menu by remember { mutableStateOf(false) }
    var showStyle by remember { mutableStateOf(false) }
    var showOverview by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDeletePage by remember { mutableStateOf(false) }
    var pendingScroll by remember { mutableIntStateOf(-1) }
    var pagesSet by remember { mutableStateOf(false) }
    var stylusOnly by remember { mutableStateOf(settings.stylusOnly) }
    val focus = remember { FocusRequester() }

    val view = remember { InkCanvasView(context) }
    var saveJob by remember { mutableStateOf<Job?>(null) }

    fun saveNow() {
        saveJob?.cancel()
        val dirty = view.takeDirty()
        if (dirty.isEmpty()) return
        AppGraph.ioScope.launch {
            for ((pid, snap) in dirty) {
                repo.saveItems(docId, pid, snap)
                EditorHooks.onPageSaved?.invoke(docId, pid, snap)
            }
        }
    }

    // ---------------- Text direkt auf der Seite schreiben
    var editing by remember { mutableStateOf<TextItem?>(null) }
    var longPressAt by remember { mutableStateOf<FloatArray?>(null) }
    var handSettings by remember { HandFont.ensureLoaded(); mutableStateOf(HandFont.settings) }
    var editingNew by remember { mutableStateOf(false) }
    var vpTick by remember { mutableIntStateOf(0) }
    fun hideKeyboard() {
        context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
    }
    /** Textfeld in eigener Handschrift: genau so, wie es später auf der Seite gezeichnet wird. */
    fun handFor(t: TextItem): HandFont.Result = de.inknote.app.handwriting.HandText.layout(t)
    fun clearHandPreview() { view.handPreview = emptyList(); view.handCaretX = -1f; view.invalidate() }
    fun commitEdit() {
        val t = editing ?: return
        editing = null
        view.editingTextId = 0L
        hideKeyboard()
        clearHandPreview()
        // Handschrift bleibt ein Textfeld: später wieder antippen und weiterschreiben/löschen
        if (t.text.isBlank()) { if (!editingNew) view.upsertText(t.copy(text = "")) } else view.upsertText(t)
    }
    fun startEdit(t: TextItem, isNew: Boolean) {
        commitEdit()
        view.clearSelection()
        editingNew = isNew
        editing = t
        view.editingTextId = t.id
    }
    /** Neues Textfeld an (x, y). Auf linierten/karierten Seiten sitzt die Schrift auf der Linie unter dem Finger. */
    fun newTextAt(x: Float, y: Float) {
        var st = tools.textStyle
        if (st.font == de.inknote.app.ink.Fonts.HAND && st.bg <= 0) st = st.copy(bg = de.inknote.app.handwriting.HandText.encodeThickness(handSettings.thickness))
        val rule = if (view.activeIsPdf()) null else HandFont.ruling(view.activeStyle())
        val off = de.inknote.app.ink.TextLayouts.firstBaseline(st.copy(text = "A"))
        val top = if (rule != null) {
            val (l, y0) = rule
            val base = if (y <= y0) y0 else y0 + kotlin.math.ceil((y - y0 - l * 0.15f) / l) * l
            base - off
        } else y - st.size * 0.65f
        val t = st.copy(id = Ids.next(), x = x, y = top.coerceAtLeast(0f), w = (view.pageWidth() - x - 40f).coerceIn(160f, 700f), h = st.size * 1.3f, text = "")
        startEdit(t, true)
    }

    fun deleteEdit() {
        val t = editing ?: return
        editing = null; view.editingTextId = 0L; hideKeyboard(); clearHandPreview()
        if (!editingNew) view.upsertText(t.copy(text = ""))
    }

    // ---------------- Handschrift-Text: tippen → erscheint live in eigener Handschrift
    var handPoint by remember { mutableStateOf<Pair<Float, Float>?>(null) } // Start-x, Grundlinie (Seite)
    var handText by remember { mutableStateOf("") }
    var handSeed by remember { mutableIntStateOf(1) }
    val handFocus = remember { FocusRequester() }
    fun handRule() = if (view.activeIsPdf()) null else HandFont.ruling(view.activeStyle())
    fun handLayout(text: String): HandFont.Result? {
        val p = handPoint ?: return null
        val (unit, step) = HandFont.metrics(handSettings, handRule())
        val pw = view.pageWidth()
        return HandFont.layout(text, handSettings, unit, step, tools.brush, tools.penColor, tools.penOpacity, p.first, p.second, (pw * 0.95f - p.first).coerceAtLeast(unit * 3), handSeed)
    }
    fun commitHand() {
        val res = if (handText.isNotBlank()) handLayout(handText) else null
        if (res != null && res.items.isNotEmpty()) view.addItems(res.items, false, toActive = true)
        HandFont.updateSettings(handSettings)
        handText = ""; handPoint = null; handSeed++
        view.handPreview = emptyList(); view.handCaretX = -1f; view.invalidate()
        hideKeyboard()
    }
    fun placeHand(px: Float, py: Float) {
        val rule = handRule()
        val (unit, _) = HandFont.metrics(handSettings, rule)
        val style = view.activeStyle()
        val base = if (rule != null && handSettings.snap) {
            val (l, y0) = rule
            if (py <= y0) y0 else y0 + kotlin.math.ceil((py - y0 - l * 0.35f) / l).toFloat() * l
        } else py + unit * 0.2f
        val minX = if (!view.activeIsPdf() && style?.template == de.inknote.app.model.Template.LINED) (style?.margin ?: 60f) + 42f else 12f
        handPoint = px.coerceAtLeast(minX) to base
    }

    fun leave() { commitEdit(); commitHand(); saveNow(); onBack() }

    DisposableEffect(view) {
        view.onHistory = { u, r -> canUndo = u; canRedo = r }
        view.onStylusDetected = { if (!stylusOnly) { stylusOnly = true; scope.launch { AppGraph.settings.setStylusOnly(true) } } }
        view.onSelection = { selection = it }
        view.onTextRequest = { existing, x, y ->
            if (existing == null || existing.id != editing?.id) {
                if (existing != null) startEdit(existing, false)
                else newTextAt(x, y)
            }
        }
        view.onCanvasDown = { if (editing != null && tools.tool != Tool.TEXT) commitEdit() }
        view.onTextDrag = { commitEdit() }
        view.onLongPress = { sx, sy, px, py -> longPressAt = floatArrayOf(sx, sy, px, py) }
        view.onHandTextTap = { px, py ->
            if (handText.isNotBlank()) commitHand()
            placeHand(px, py)
            runCatching { handFocus.requestFocus() }
        }
        view.onViewport = { if (editing != null) vpTick++ }
        view.onChanged = {
            saveJob?.cancel()
            saveJob = scope.launch { delay(1200); saveNow() }
        }
        onDispose {
            view.onHistory = null; view.onStylusDetected = null; view.onSelection = null; view.onTextRequest = null; view.onChanged = null; view.onCanvasDown = null; view.onViewport = null; view.onHandTextTap = null; view.onTextDrag = null; view.onLongPress = null
        }
    }

    DisposableEffect(view) {
        val cb = object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) { if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) view.trimMemory() }
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}
            @Deprecated("") override fun onLowMemory() { view.trimMemory() }
        }
        context.registerComponentCallbacks(cb)
        onDispose { context.unregisterComponentCallbacks(cb) }
    }

    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { commitEdit(); commitHand(); saveNow() } }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs); saveNow() }
    }
    LaunchedEffect(editing, handSettings, tools.brush) {
        val t = editing
        if (t == null || t.font != de.inknote.app.ink.Fonts.HAND) { if (view.handCaretX >= 0f || view.handPreview.isNotEmpty()) clearHandPreview(); return@LaunchedEffect }
        val res = handFor(t)
        view.handPreview = res.items
        view.handCaretX = res.endX
        view.handCaretY = res.endBaseline
        view.handCaretH = t.size * de.inknote.app.handwriting.HandText.UNIT * 0.55f
        view.invalidate()
    }

    BackHandler { if (editing != null) commitEdit() else if (showOverview) showOverview = false else leave() }
    LaunchedEffect(docId) { repo.markOpened(docId) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    // Alle Seiten untereinander: Inhalte und PDF-Hintergründe werden nach Bedarf nachgeladen
    val latestPages by rememberUpdatedState(pages)
    DisposableEffect(view) {
        view.onNeedItems = { id ->
            scope.launch {
                val items = withContext(AppGraph.io) { repo.loadItems(id) }
                view.setItems(id, items)
            }
        }
        view.onNeedBackground = { id, w ->
            val p = latestPages.firstOrNull { it.id == id }
            if (p?.pdfFile != null) scope.launch {
                val b = withContext(Dispatchers.Default) {
                    // Bei Speichermangel mit halber Auflösung erneut versuchen, damit die Seite nie leer bleibt
                    (PdfPages.render(p.pdfFile, p.pdfIndex, w, p.rotation)
                        ?: PdfPages.render(p.pdfFile, p.pdfIndex, w / 2, p.rotation))?.let { sw ->
                        val hw = runCatching { sw.copy(android.graphics.Bitmap.Config.HARDWARE, false) }.getOrNull()
                        if (hw != null) { sw.recycle(); hw } else sw
                    }
                }
                view.setBackground(id, b)
            } else view.setBackground(id, null)
        }
        view.onPageVisible = { i -> pageIndex = i }
        view.onToolChanged = { t -> tools.tool = t }
        onDispose { view.onNeedItems = null; view.onNeedBackground = null; view.onPageVisible = null; view.onToolChanged = null }
    }
    LaunchedEffect(pages) {
        if (pages.isEmpty()) return@LaunchedEffect
        val target = when {
            !pagesSet -> pageIndex.coerceIn(0, pages.size - 1)
            pendingScroll >= 0 -> pendingScroll.coerceIn(0, pages.size - 1)
            else -> -1
        }
        view.setPages(pages.map { it to repo.styleOf(it) }, target)
        pagesSet = true
        pendingScroll = -1
    }

    fun goTo(i: Int) { if (i in pages.indices) { pageIndex = i; view.scrollToPage(i) } }
    val ctx = EditorContext(docId, page, pages, view, { saveNow() }, { goTo(it) })

    fun addPage(after: Boolean = true) {
        val p = page ?: return
        saveNow()
        scope.launch {
            val at = pageIndex + if (after) 1 else 0
            pendingScroll = at
            repo.insertPage(docId, at, repo.styleOf(p).let { if (it.template == de.inknote.app.model.Template.CUSTOM && it.customBg == null) it.copy(template = de.inknote.app.model.Template.BLANK) else it }, p.width > p.height && p.pdfIndex < 0)
        }
    }

    fun rotatePage() {
        val p = page ?: return
        val items = view.itemsOf(p.id) ?: return
        view.discardChanges(p.id)
        scope.launch {
            val m = Matrix().apply { setRotate(90f); postTranslate(p.height, 0f) }
            val rotated = items.map { it.transformed(m) }
            withContext(AppGraph.io) { repo.saveItems(docId, p.id, rotated) }
            repo.updatePage(p.copy(width = p.height, height = p.width, rotation = (p.rotation + 90) % 360))
            view.reloadItems(p.id)
        }
    }

    // Bild einfügen
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { insertImage(context, uri, view) }
    }

    view.tool = tools.tool
    view.penBrush = tools.brush; view.penColor = tools.penColor; view.penWidth = tools.penWidth; view.penOpacity = tools.penOpacity
    view.hlColor = tools.hlColor; view.hlWidth = tools.hlWidth; view.hlOpacity = tools.hlOpacity; view.hlStraight = tools.hlStraight
    view.eraserMode = tools.eraserMode; view.eraserSizeDp = tools.eraserSize; view.shapeType = tools.shape
    view.stylusOnly = stylusOnly
    view.twoFingerUndo = settings.twoFingerUndo
    view.scribbleErase = settings.scribbleErase
    view.deskColor = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0xFF141416.toInt() else 0xFFE6E6EB.toInt()

    var toolMenu by remember { mutableStateOf(false) }
    var showHandText by remember { mutableStateOf(false) }
    var showHandSetup by remember { mutableStateOf(false) }
    var handSetupFromDialog by remember { mutableStateOf(false) }
    fun selectTool(t: Tool) {
        commitEdit()
        if (t != Tool.HANDTEXT) commitHand()
        if (t == Tool.ERASER && tools.tool == Tool.ERASER) { tools.tool = tools.prevTool; toolMenu = false; return }
        if (t == tools.tool) { toolMenu = !toolMenu; return }
        toolMenu = false
        if (tools.tool != Tool.ERASER) tools.prevTool = tools.tool
        tools.tool = t
    }

    fun copySel() { InkClipboard.items = view.selectedItems() }

    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density).toFloat()

    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Beim Schreiben in einem Textfeld gehören alle Tasten (Rücktaste, Buchstaben, Strg+C …) dem Textfeld
                if (editing != null) return@onPreviewKeyEvent false
                val ctrl = e.isCtrlPressed
                when {
                    ctrl && e.key == Key.Z && e.isShiftPressed -> { view.redo(); true }
                    ctrl && e.key == Key.Z -> { view.undo(); true }
                    ctrl && e.key == Key.Y -> { view.redo(); true }
                    ctrl && e.key == Key.C -> { copySel(); true }
                    ctrl && e.key == Key.X -> { copySel(); view.deleteSelection(); true }
                    ctrl && e.key == Key.V -> { view.paste(InkClipboard.items); true }
                    ctrl && e.key == Key.D -> { view.duplicateSelection(); true }
                    e.key == Key.Delete || e.key == Key.Backspace -> { view.deleteSelection(); true }
                    e.key == Key.PageDown || (ctrl && e.key == Key.DirectionRight) -> { goTo(pageIndex + 1); true }
                    e.key == Key.PageUp || (ctrl && e.key == Key.DirectionLeft) -> { goTo(pageIndex - 1); true }
                    !ctrl && e.key == Key.P -> { selectTool(Tool.PEN); true }
                    !ctrl && e.key == Key.H -> { selectTool(Tool.HIGHLIGHTER); true }
                    !ctrl && e.key == Key.E -> { selectTool(Tool.ERASER); true }
                    !ctrl && e.key == Key.L -> { selectTool(Tool.LASSO); true }
                    !ctrl && e.key == Key.T -> { selectTool(Tool.TEXT); true }
                    !ctrl && e.key == Key.S -> { selectTool(Tool.SHAPE); true }
                    else -> false
                }
            },
    ) {
        val roomy = maxWidth >= 1000.dp
        val narrow = maxWidth < 760.dp // Handy: Werkzeuge in eigene Zeile
        // Die Seiten laufen unter den schwebenden Leisten durch; beim Öffnen beginnen sie darunter
        view.topInset = statusTop + with(density) { (if (narrow) 134.dp else 72.dp).toPx() }
        view.bottomInset = with(density) { 56.dp.toPx() }
        val toolsBar: @Composable () -> Unit = {
            Row(Modifier.glass().horizontalScroll(rememberScrollState()).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                GlassIcon(InkIcons.Pen, "Stift", tools.tool == Tool.PEN) { selectTool(Tool.PEN) }
                GlassIcon(InkIcons.Highlighter, "Textmarker", tools.tool == Tool.HIGHLIGHTER) { selectTool(Tool.HIGHLIGHTER) }
                GlassIcon(InkIcons.Eraser, "Radierer", tools.tool == Tool.ERASER) { selectTool(Tool.ERASER) }
                GlassIcon(InkIcons.Lasso, "Lasso", tools.tool == Tool.LASSO) { selectTool(Tool.LASSO) }
                GlassIcon(Icons.Outlined.TextFields, "Text", tools.tool == Tool.TEXT) { selectTool(Tool.TEXT) }
                GlassIcon(Icons.Outlined.Image, "Bild") { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                GlassIcon(Icons.Outlined.Category, "Formen", tools.tool == Tool.SHAPE) { selectTool(Tool.SHAPE) }
            }
        }
        // ------------------------------------------------ Zeichenfläche (ganzer Bildschirm)
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
            selection?.let { sel ->
                val density = LocalDensity.current
                val barH = with(density) { 56.dp.toPx() }
                val gap = with(density) { 52.dp.toPx() }
                val y = if (sel.screenTop - barH - gap > 0f) sel.screenTop - barH - gap else (sel.screenBottom + gap / 2)
                Box(Modifier.fillMaxWidth().offset { IntOffset(0, y.toInt().coerceAtLeast(0)) }.palmSafe(), contentAlignment = Alignment.TopCenter) {
                    SelectionBar(
                        sel,
                        onCopy = { copySel(); Toast.makeText(context, "Kopiert", Toast.LENGTH_SHORT).show() },
                        onCut = { copySel(); view.deleteSelection() },
                        onDuplicate = { view.duplicateSelection() },
                        onDelete = { view.deleteSelection() },
                        onColor = { view.recolorSelection(it) },
                        onGroup = { view.groupSelection(!sel.grouped) },
                        onLock = { view.lockSelection() },
                        onEditText = { sel.singleText?.let { startEdit(it, false) } },
                        onImageUpdate = { view.replaceItem(it) },
                        onScale = { view.scaleSelection(it) },
                        extra = { action ->
                            scope.launch {
                                val result = action(view.selectedItems())
                                if (result != null) view.replaceSelection(result)
                            }
                        },
                    )
                }
            }
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 118.dp)) { EditorHooks.overlays.forEach { it(ctx) } }

        // Text direkt auf der Seite
        editing?.let { t ->
            val r = remember(vpTick, t) { view.textScreenRect(t) }
            key(t.id) { InlineTextEditor(t, r.left, r.top, view.screenScale()) { n -> editing = n } }
            // Tastatur verdeckt das Textfeld? Seite ein Stück hochschieben
            val imeBottom = WindowInsets.ime.getBottom(density)
            val boxH = constraints.maxHeight
            LaunchedEffect(imeBottom, t.id, t.h) {
                val limit = boxH - imeBottom - with(density) { 24.dp.toPx() }
                val rr = view.textScreenRect(t)
                if (imeBottom > 0 && rr.bottom > limit) view.panBy(0f, limit - rr.bottom)
            }
        }

        // ------------------------------------------------ Schwebende Glas-Leisten oben
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).palmSafe()) {
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.glass()) { GlassIcon(Icons.Rounded.ArrowBackIosNew, "Zurück", size = 48) { leave() } }
                    if (roomy) doc?.let { d ->
                        Row(
                            Modifier.glass().height(48.dp).widthIn(max = 280.dp).clickable { saveNow(); showOverview = true }.padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(d.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (!narrow) Box(Modifier.align(Alignment.Center)) { toolsBar() }
                Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.glass().padding(2.dp)) {
                        GlassIcon(Icons.AutoMirrored.Rounded.Undo, "Rückgängig", enabled = canUndo) { view.undo() }
                        GlassIcon(Icons.AutoMirrored.Rounded.Redo, "Wiederholen", enabled = canRedo) { view.redo() }
                    }
                    Row(Modifier.glass().padding(2.dp)) {
                        GlassIcon(Icons.Rounded.GridView, "Seitenübersicht") { saveNow(); showOverview = true }
                        Box {
                            GlassIcon(Icons.Rounded.MoreHoriz, "Mehr") { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(20.dp)) {
                            DropdownMenuItem(text = { Text("Text in Handschrift …") }, onClick = { menu = false; showHandText = true })
                            DropdownMenuItem(text = { Text("Papier & Vorlage …") }, onClick = { menu = false; showStyle = true })
                            DropdownMenuItem(text = { Text("Seite danach einfügen") }, onClick = { menu = false; addPage(true) })
                            DropdownMenuItem(text = { Text("Seite davor einfügen") }, onClick = { menu = false; addPage(false) })
                            DropdownMenuItem(text = { Text("Seite duplizieren") }, onClick = {
                                menu = false; val p = page ?: return@DropdownMenuItem
                                saveNow(); pendingScroll = pageIndex + 1; scope.launch { repo.duplicatePages(docId, listOf(p.id)) }
                            })
                            DropdownMenuItem(text = { Text("Seite drehen") }, onClick = { menu = false; rotatePage() })
                            DropdownMenuItem(text = { Text("Seite löschen") }, enabled = pages.size > 1, onClick = { menu = false; confirmDeletePage = true })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("Einfügen") }, enabled = InkClipboard.items.isNotEmpty(), onClick = { menu = false; view.paste(InkClipboard.items) })
                            DropdownMenuItem(text = { Text("Alles auf der Seite löschen") }, onClick = { menu = false; confirmClear = true })
                            if (view.hasLocked()) DropdownMenuItem(text = { Text("Gesperrte Objekte entsperren") }, onClick = { menu = false; view.unlockAll() })
                            DropdownMenuItem(
                                text = { Text("Nur Stift zeichnet") },
                                trailingIcon = { Checkbox(stylusOnly, null) },
                                onClick = { stylusOnly = !stylusOnly; scope.launch { AppGraph.settings.setStylusOnly(stylusOnly) } },
                            )
                            EditorHooks.menuEntries.forEach { it(ctx) { menu = false } }
                            }
                        }
                    }
                }
            }
            if (narrow) Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.TopCenter) { toolsBar() }
            Box(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Box(Modifier.align(Alignment.TopCenter)) {
                    if (editing != null || tools.tool == Tool.TEXT) {
                        TextOptionsBar(
                            editing ?: tools.textStyle, editing != null,
                            onChange = { n ->
                                val e = editing
                                if (e != null) editing = n.copy(h = de.inknote.app.ink.TextLayouts.measureHeight(n))
                                tools.textStyle = tools.textStyle.copy(
                                    font = n.font, size = n.size, color = n.color, bold = n.bold, italic = n.italic,
                                    underline = n.underline, align = n.align, list = n.list, bg = n.bg,
                                )
                            },
                            onDone = { commitEdit() },
                            onDelete = { deleteEdit() },
                            handThickness = (editing ?: tools.textStyle).let { if (it.bg > 0 && it.font == de.inknote.app.ink.Fonts.HAND) it.bg / 1000f else handSettings.thickness },
                            onHandThickness = { v ->
                                handSettings = handSettings.copy(thickness = v); HandFont.updateSettings(handSettings)
                                editing?.let { e -> editing = e.copy(bg = de.inknote.app.handwriting.HandText.encodeThickness(v)).let { n -> n.copy(h = de.inknote.app.ink.TextLayouts.measureHeight(n)) } }
                            },
                            onHandToggle = {
                                if (HandFont.doneChars() == 0) showHandSetup = true
                                else {
                                    val cur = editing ?: tools.textStyle
                                    val toHand = cur.font != de.inknote.app.ink.Fonts.HAND
                                    val n = cur.copy(
                                        font = if (toHand) de.inknote.app.ink.Fonts.HAND else 0,
                                        bg = if (toHand) de.inknote.app.handwriting.HandText.encodeThickness(handSettings.thickness) else 0,
                                    )
                                    if (editing != null) editing = n.copy(h = de.inknote.app.ink.TextLayouts.measureHeight(n))
                                    tools.textStyle = tools.textStyle.copy(font = n.font, bg = n.bg)
                                }
                            },
                        )
                    } else if (!toolMenu) QuickOptions(view) { toolMenu = true }
                }
            }
        }
        if (toolMenu) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, (statusTop + with(density) { (if (narrow) 128.dp else 70.dp).toPx() }).toInt()),
                onDismissRequest = { toolMenu = false },
                properties = PopupProperties(focusable = true),
            ) { Box(Modifier.padding(16.dp).palmSafe()) { ToolPanel(settings, view) } }
        }

        // Langes Drücken auf die Seite: Einfügen & Co.
        longPressAt?.let { lp ->
            Box(Modifier.offset { IntOffset(lp[0].toInt(), lp[1].toInt()) }) {
                DropdownMenu(expanded = true, onDismissRequest = { longPressAt = null }, shape = RoundedCornerShape(20.dp)) {
                    DropdownMenuItem(
                        text = { Text(if (InkClipboard.items.isEmpty()) "Einfügen (nichts kopiert)" else "Einfügen") },
                        enabled = InkClipboard.items.isNotEmpty(),
                        leadingIcon = { Icon(Icons.Filled.ContentPaste, null) },
                        onClick = { longPressAt = null; view.pasteAt(InkClipboard.items, lp[2], lp[3]) },
                    )
                    DropdownMenuItem(
                        text = { Text("Text hier schreiben") }, leadingIcon = { Icon(Icons.Outlined.TextFields, null) },
                        onClick = { longPressAt = null; commitEdit(); tools.tool = Tool.TEXT; newTextAt(lp[2], lp[3]) },
                    )
                    DropdownMenuItem(
                        text = { Text("Bild einfügen") }, leadingIcon = { Icon(Icons.Outlined.Image, null) },
                        onClick = { longPressAt = null; imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    )
                }
            }
        }

        // Hinweis: Handballen-Schutz aktiv
        if (PalmGuard.shield) Row(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 18.dp, bottom = 18.dp).glass().height(36.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text("Finger gesperrt", style = MaterialTheme.typography.labelMedium)
        }

        // ------------------------------------------------ Seiten-Pille unten
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp).palmSafe().glass().height(44.dp).padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Vorherige Seite", enabled = pageIndex > 0, size = 40) { goTo(pageIndex - 1) }
            Text("${pageIndex + 1} von ${pages.size}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp))
            GlassIcon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Nächste Seite", enabled = pageIndex < pages.size - 1, size = 40) { goTo(pageIndex + 1) }
            Box(Modifier.width(1.dp).height(22.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)))
            GlassIcon(Icons.Rounded.Add, "Seite hinzufügen", size = 40) { addPage(true) }
        }
    }

    if (showHandText) TextToHandDialog(view, onDismiss = { showHandText = false }, onSetup = { showHandText = false; handSetupFromDialog = true; showHandSetup = true })
    if (showHandSetup) HandFontSetup(onClose = { showHandSetup = false; if (handSetupFromDialog) showHandText = true; handSetupFromDialog = false })
    if (showOverview) {
        PageOverview(docId, pages, pageIndex, onGoTo = { i -> showOverview = false; goTo(i) }, onClose = { showOverview = false })
    }

    if (showStyle) page?.let { p ->
        PageStyleDialog(p, view, onDismiss = { showStyle = false }) { style, scopeAll, asDefault ->
            showStyle = false
            scope.launch {
                val targets = if (scopeAll) pages else listOf(p)
                targets.forEach { t ->
                    repo.updatePage(t.copy(template = style.template.ordinal, paperColor = style.paperColor, lineColor = style.lineColor, spacing = style.spacing, margin = style.margin, customBg = style.customBg))
                }
                if (asDefault) AppGraph.settings.setDefaultTemplate(style.template.ordinal)
            }
        }
    }
    if (confirmClear) ConfirmDialog("Alles auf dieser Seite löschen?", "Alle nicht gesperrten Objekte werden entfernt. Du kannst das mit „Rückgängig“ zurückholen.", "Löschen", onDismiss = { confirmClear = false }) {
        confirmClear = false; view.clearPage()
    }
    if (confirmDeletePage) ConfirmDialog("Seite ${pageIndex + 1} löschen?", "Die Seite wird endgültig entfernt.", "Löschen", onDismiss = { confirmDeletePage = false }) {
        confirmDeletePage = false
        val p = page ?: return@ConfirmDialog
        saveNow(); view.discardChanges(p.id)
        scope.launch { repo.deletePages(docId, listOf(p.id)) }
    }
}

/** Kopiert ein Bild in den App-Speicher (verkleinert auf max. 2400 px) und fügt es mittig ein. */
suspend fun insertImage(context: android.content.Context, uri: Uri, view: InkCanvasView) {
    val result = withContext(AppGraph.io) { importImageFile(context, uri) }
    if (result == null) {
        Toast.makeText(context, "Bild konnte nicht geladen werden.", Toast.LENGTH_LONG).show(); return
    }
    val (name, w, h) = result
    val (cx, cy) = view.visibleCenter()
    val iw = view.pageWidth() * 0.6f
    val ih = iw * h / w
    view.addItems(listOf(ImageItem(Ids.next(), x = cx - iw / 2f, y = cy - ih / 2f, w = iw, h = ih, file = name)), true)
}

fun importImageFile(context: android.content.Context, uri: Uri): Triple<String, Int, Int>? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > 2400) s *= 2
    var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
    // Ausrichtung aus EXIF übernehmen
    val rot = runCatching {
        context.contentResolver.openInputStream(uri)?.use { ins ->
            when (androidx.exifinterface.media.ExifInterface(ins).getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)
    if (rot != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { setRotate(rot) }, true)
    val name = newId() + ".jpg"
    File(AppGraph.repo.imagesDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    Triple(name, bmp.width, bmp.height)
}.getOrNull()
