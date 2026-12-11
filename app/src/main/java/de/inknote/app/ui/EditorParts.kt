@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package de.inknote.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AppSettings
import de.inknote.app.data.Doc
import de.inknote.app.data.PageInfo
import de.inknote.app.data.PenPreset
import de.inknote.app.data.newId
import de.inknote.app.ink.CanvasSink
import de.inknote.app.ink.Fonts
import de.inknote.app.ink.ImageCache
import de.inknote.app.ink.InkCanvasView
import de.inknote.app.ink.Renderer
import de.inknote.app.ink.SelectionInfo
import de.inknote.app.ink.Thumbs
import de.inknote.app.model.Brush
import de.inknote.app.model.EraserMode
import de.inknote.app.model.ImageItem
import de.inknote.app.model.LINE_COLORS
import de.inknote.app.model.PAPER_COLORS
import de.inknote.app.model.PageItem
import de.inknote.app.model.PageStyle
import de.inknote.app.model.ShapeType
import de.inknote.app.model.Template
import de.inknote.app.model.TextItem
import de.inknote.app.model.Tool
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ToolState {
    var tool by mutableStateOf(Tool.PEN)
    var prevTool = Tool.PEN
    var brush by mutableStateOf(Brush.BALLPOINT)
    var penColor by mutableIntStateOf(PEN_COLORS[0])
    var penWidth by mutableFloatStateOf(2.6f)
    var penOpacity by mutableFloatStateOf(1f)
    var hlColor by mutableIntStateOf(HIGHLIGHTER_COLORS[0])
    var hlWidth by mutableFloatStateOf(22f)
    var hlOpacity by mutableFloatStateOf(0.4f)
    var hlStraight by mutableStateOf(false)
    var eraserMode by mutableStateOf(EraserMode.STROKE)
    var eraserSize by mutableFloatStateOf(14f)
    var shape by mutableStateOf(ShapeType.RECT)
    /** Schrift für neue Textfelder (wird von der Schriftleiste geändert). */
    var textStyle by mutableStateOf(TextItem(0, x = 0f, y = 0f, w = 0f, h = 0f, text = "", size = 28f))
}

val STICKY_COLORS = listOf(0xFFFFF3A3.toInt(), 0xFFFFD6E0.toInt(), 0xFFCDEBFF.toInt(), 0xFFD7F5D0.toInt())

private val brushShort = mapOf(
    Brush.BALLPOINT to "Kugelschreiber", Brush.FOUNTAIN to "Füller", Brush.FINELINER to "Fineliner",
    Brush.PENCIL to "Bleistift", Brush.MARKER to "Marker", Brush.BRUSH to "Pinsel", Brush.HIGHLIGHTER to "Textmarker",
)

// ------------------------------------------------------------------ Werkzeug-Optionen

private val PEN_SIZES = listOf(1.4f, 2.6f, 5f)
private val HL_SIZES = listOf(14f, 22f, 36f)
private val ERASER_SHORT = mapOf(EraserMode.STROKE to "Striche", EraserMode.PARTIAL to "Teile", EraserMode.OBJECT to "Alles")

/** Kleine Glas-Leiste unter den Werkzeugen: nur das Nötigste (Farbe, Dicke). Alles Weitere im Werkzeug-Menü. */
@Composable
fun QuickOptions(view: InkCanvasView, onMore: () -> Unit) {
    val t = tools
    val cs = MaterialTheme.colorScheme
    val show = when (t.tool) {
        Tool.PEN, Tool.SHAPE, Tool.HIGHLIGHTER, Tool.ERASER -> true
        Tool.LASSO -> InkClipboard.items.isNotEmpty()
        else -> false
    }
    if (!show) return
    Row(
        Modifier.glass().horizontalScroll(rememberScrollState()).height(48.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (t.tool) {
            Tool.PEN, Tool.SHAPE, Tool.HIGHLIGHTER -> {
                val hl = t.tool == Tool.HIGHLIGHTER
                val base = if (hl) HIGHLIGHTER_COLORS.take(5) else PEN_COLORS.take(5)
                val cur = if (hl) t.hlColor else t.penColor
                (if (cur in base) base else base + cur).forEach { c ->
                    ColorDot(Color(c), c == cur, 30) { if (hl) t.hlColor = c else t.penColor = c }
                }
                Divider()
                val sizes = if (hl) HL_SIZES else PEN_SIZES
                val w = if (hl) t.hlWidth else t.penWidth
                sizes.forEachIndexed { i, sz ->
                    val on = kotlin.math.abs(w - sz) < 0.35f
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(if (on) cs.onSurface.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { if (hl) t.hlWidth = sz else t.penWidth = sz },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size((6 + i * 4.5f).dp).clip(CircleShape).background(cs.onSurface)) }
                }
            }
            Tool.ERASER -> EraserMode.entries.forEach { m -> Pill(ERASER_SHORT[m] ?: m.label, t.eraserMode == m) { t.eraserMode = m } }
            else -> TextButton(onClick = { view.paste(InkClipboard.items) }) { Text("Einfügen") }
        }
        if (t.tool != Tool.LASSO) {
            Divider()
            GlassIcon(Icons.Rounded.Tune, "Alle Einstellungen", size = 36, onClick = onMore)
        }
    }
}

/** Werkzeug-Menü (öffnet sich beim zweiten Tippen auf das Werkzeug). */
@Composable
fun ToolPanel(settings: AppSettings, view: InkCanvasView) {
    val scope = rememberCoroutineScope()
    var picker by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val t = tools
    val cs = MaterialTheme.colorScheme
    @Composable
    fun Label(a: String, b: String) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)) {
            Text(a, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(b, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        }
    }
    @Composable
    fun Sep() = Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp).height(1.dp).background(cs.onSurface.copy(alpha = 0.10f)))
    Column(
        Modifier.widthIn(max = 330.dp).heightIn(max = 560.dp).glass(RoundedCornerShape(26.dp), 16).verticalScroll(rememberScrollState()).padding(10.dp),
    ) {
        when (t.tool) {
            Tool.PEN, Tool.SHAPE -> {
                if (t.tool == Tool.SHAPE) {
                    FlowRow(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ShapeType.entries.forEach { s -> Pill(s.label, t.shape == s) { t.shape = s } }
                    }
                    Sep()
                }
                Brush.pens.forEach { b ->
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (t.brush == b) cs.onSurface.copy(alpha = 0.07f) else Color.Transparent)
                            .clickable { t.brush = b }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(34.dp).height(if (b == Brush.MARKER || b == Brush.BRUSH) 6.dp else 3.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = if (b == Brush.PENCIL) 0.5f else 1f)))
                        Spacer(Modifier.width(14.dp))
                        Text(brushShort[b] ?: b.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (t.brush == b) Icon(Icons.Rounded.Check, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    }
                }
                Sep()
                Label("Dicke", "%.1f".format(t.penWidth))
                Slider(t.penWidth, { t.penWidth = it }, valueRange = 0.8f..14f, modifier = Modifier.padding(horizontal = 8.dp))
                Label("Deckkraft", "${(t.penOpacity * 100).toInt()} %")
                Slider(t.penOpacity, { t.penOpacity = it }, valueRange = 0.15f..1f, modifier = Modifier.padding(horizontal = 8.dp))
                Sep()
                FlowRow(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (PEN_COLORS + settings.recentColors.filter { it !in PEN_COLORS }.take(6)).forEach { c -> ColorDot(Color(c), c == t.penColor, 32) { t.penColor = c } }
                    AddColorButton { picker = true }
                }
                if (t.tool == Tool.PEN) {
                    Sep()
                    FlowRow(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            val p = PenPreset(t.brush, t.penColor, t.penWidth, t.penOpacity)
                            scope.launch { AppGraph.settings.setPenFavorites((settings.penFavorites + p).distinct().takeLast(8)) }
                        }) { Icon(Icons.Filled.StarBorder, null); Spacer(Modifier.width(4.dp)); Text("Stift merken") }
                        settings.penFavorites.forEach { f ->
                            Row(
                                Modifier.height(36.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.07f))
                                    .combinedClickable(
                                        onClick = { t.brush = f.brush; t.penColor = f.color; t.penWidth = f.width; t.penOpacity = f.opacity },
                                        onLongClick = { scope.launch { AppGraph.settings.setPenFavorites(settings.penFavorites - f) } },
                                    ).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Star, null, tint = Color(f.color), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${brushShort[f.brush]} ${"%.1f".format(f.width)}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            Tool.HIGHLIGHTER -> {
                FlowRow(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (HIGHLIGHTER_COLORS + settings.recentColors.filter { it !in HIGHLIGHTER_COLORS }.take(4)).forEach { c -> ColorDot(Color(c), c == t.hlColor, 32) { t.hlColor = c } }
                    AddColorButton { picker = true }
                }
                Sep()
                Label("Dicke", "${t.hlWidth.toInt()}")
                Slider(t.hlWidth, { t.hlWidth = it }, valueRange = 8f..48f, modifier = Modifier.padding(horizontal = 8.dp))
                Label("Transparenz", "${(t.hlOpacity * 100).toInt()} %")
                Slider(t.hlOpacity, { t.hlOpacity = it }, valueRange = 0.15f..0.8f, modifier = Modifier.padding(horizontal = 8.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Gerade Linie", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(t.hlStraight, { t.hlStraight = it })
                }
            }
            Tool.ERASER -> {
                EraserMode.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (t.eraserMode == m) cs.onSurface.copy(alpha = 0.07f) else Color.Transparent)
                            .clickable { t.eraserMode = m }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(m.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (t.eraserMode == m) Icon(Icons.Rounded.Check, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    }
                }
                Sep()
                Label("Größe", "${t.eraserSize.toInt()}")
                Slider(t.eraserSize, { t.eraserSize = it }, valueRange = 6f..48f, modifier = Modifier.padding(horizontal = 8.dp))
                Sep()
                TextButton(onClick = { confirmClear = true }) { Text("Seite leeren", color = cs.error) }
                Text("Tipp: Nochmal auf den Radierer tippen = zurück zum Stift.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
            Tool.LASSO -> Text("Kreis um Objekte ziehen oder auf ein Objekt tippen. Größe: an einer Ecke ziehen, mit zwei Fingern auf der Auswahl auseinanderziehen oder +/− in der Leiste. Griff oben = Drehen.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            Tool.HANDTEXT -> Text("Auf die Seite tippen, dann oben Text eingeben – er erscheint sofort in deiner Handschrift.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(12.dp))
            Tool.TEXT -> Text("Auf die Seite tippen = neues Textfeld. Auf ein Textfeld tippen = bearbeiten. Verschieben mit dem Lasso.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(12.dp))
        }
    }
    if (picker) {
        val initial = if (t.tool == Tool.HIGHLIGHTER) t.hlColor else t.penColor
        ColorPickerDialog(initial, settings.palette, onDismiss = { picker = false },
            onAddToPalette = { c -> scope.launch { AppGraph.settings.setPalette((settings.palette + c).distinct().takeLast(16)) } }) { c ->
            picker = false
            if (t.tool == Tool.HIGHLIGHTER) t.hlColor = c else t.penColor = c
            scope.launch { AppGraph.settings.addRecentColor(c) }
        }
    }
    if (confirmClear) ConfirmDialog("Alles auf dieser Seite löschen?", "Du kannst das mit „Rückgängig“ zurückholen.", "Löschen", onDismiss = { confirmClear = false }) {
        confirmClear = false; view.clearPage()
    }
}

@Composable
private fun Divider() = Box(Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)))

@Composable
private fun AddColorButton(onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.Add, "Eigene Farbe", modifier = Modifier.size(18.dp)) }
}

// ------------------------------------------------------------------ Auswahl-Leiste

@Composable
fun SelectionBar(
    sel: SelectionInfo,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onColor: (Int) -> Unit,
    onGroup: () -> Unit,
    onLock: () -> Unit,
    onEditText: () -> Unit,
    onImageUpdate: (PageItem) -> Unit,
    extra: (suspend (List<PageItem>) -> List<PageItem>?) -> Unit,
    onScale: ((Float) -> Unit)? = null,
) {
    var colorMenu by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<ImageItem?>(null) }
    var caption by remember { mutableStateOf<ImageItem?>(null) }
    Box(Modifier.glass(RoundedCornerShape(26.dp), 12)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${sel.count} ausgewählt", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 10.dp))
            onScale?.let { sc ->
                GlassIcon(Icons.Rounded.Remove, "Kleiner", size = 40) { sc(1f / 1.15f) }
                GlassIcon(Icons.Rounded.Add, "Größer", size = 40) { sc(1.15f) }
                Box(Modifier.width(1.dp).height(22.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)))
            }
            sel.singleText?.let { TextButton(onClick = onEditText) { Text("Bearbeiten") } }
            sel.singleImage?.let { img ->
                TextButton(onClick = { crop = img }) { Text("Zuschneiden") }
                TextButton(onClick = { caption = img }) { Text("Beschriften") }
            }
            TextButton(onClick = onCopy) { Text("Kopieren") }
            TextButton(onClick = onCut) { Text("Ausschneiden") }
            TextButton(onClick = onDuplicate) { Text("Duplizieren") }
            if (sel.hasInk || sel.hasText) Box {
                TextButton(onClick = { colorMenu = true }) { Text("Farbe") }
                DropdownMenu(expanded = colorMenu, onDismissRequest = { colorMenu = false }) {
                    FlowRow(Modifier.padding(10.dp).width(220.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (PEN_COLORS + HIGHLIGHTER_COLORS).forEach { c -> ColorDot(Color(c), false, 30) { onColor(c); colorMenu = false } }
                    }
                }
            }
            if (sel.count > 1 || sel.grouped) TextButton(onClick = onGroup) { Text(if (sel.grouped) "Gruppe lösen" else "Gruppieren") }
            TextButton(onClick = onLock) { Text("Sperren") }
            EditorHooks.selectionActions.forEach { (label, action) ->
                if (sel.hasInk) TextButton(onClick = { extra(action) }) { Text(label) }
            }
            TextButton(onClick = onDelete) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
        }
    }
    crop?.let { img -> CropDialog(img, onDismiss = { crop = null }) { onImageUpdate(it); crop = null } }
    caption?.let { img ->
        TextInputDialog("Bildbeschriftung", img.caption, "Speichern", { caption = null }) { onImageUpdate(img.copy(caption = it)); caption = null }
    }
}

@Composable
private fun CropDialog(img: ImageItem, onDismiss: () -> Unit, onSave: (ImageItem) -> Unit) {
    var l by remember { mutableFloatStateOf(img.cropL) }
    var tp by remember { mutableFloatStateOf(img.cropT) }
    var r by remember { mutableFloatStateOf(img.cropR) }
    var b by remember { mutableFloatStateOf(img.cropB) }
    val bmp = produceState<ImageBitmap?>(null, img.file) { value = withContext(AppGraph.io) { ImageCache.get(img.file, 1200)?.asImageBitmap() } }.value
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bild zuschneiden") },
        text = {
            Column {
                if (bmp != null) {
                    Box(Modifier.fillMaxWidth().aspectRatio(bmp.width.toFloat() / bmp.height)) {
                        Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(Modifier.fillMaxSize()) {
                            val dim = Color.Black.copy(alpha = 0.5f)
                            drawRect(dim, Offset.Zero, Size(size.width, size.height * tp))
                            drawRect(dim, Offset(0f, size.height * b), Size(size.width, size.height * (1 - b)))
                            drawRect(dim, Offset(0f, size.height * tp), Size(size.width * l, size.height * (b - tp)))
                            drawRect(dim, Offset(size.width * r, size.height * tp), Size(size.width * (1 - r), size.height * (b - tp)))
                            drawRect(Color.White, Offset(size.width * l, size.height * tp), Size(size.width * (r - l), size.height * (b - tp)), style = Stroke(3f))
                        }
                    }
                }
                Text("Links", style = MaterialTheme.typography.labelMedium); Slider(l, { l = it.coerceAtMost(r - 0.05f) })
                Text("Rechts", style = MaterialTheme.typography.labelMedium); Slider(r, { r = it.coerceAtLeast(l + 0.05f) })
                Text("Oben", style = MaterialTheme.typography.labelMedium); Slider(tp, { tp = it.coerceAtMost(b - 0.05f) })
                Text("Unten", style = MaterialTheme.typography.labelMedium); Slider(b, { b = it.coerceAtLeast(tp + 0.05f) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // Größe so anpassen, dass der Maßstab gleich bleibt
                val oldW = img.cropR - img.cropL; val oldH = img.cropB - img.cropT
                val nw = img.w * (r - l) / oldW; val nh = img.h * (b - tp) / oldH
                onSave(img.copy(cropL = l, cropT = tp, cropR = r, cropB = b, w = nw, h = nh))
            }) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ------------------------------------------------------------------ Text bearbeiten

fun composeFont(font: Int): FontFamily = when (font) {
    1 -> FontFamily.Serif
    2 -> FontFamily.Monospace
    3, 4 -> FontFamily.Cursive
    in 100..999 -> runCatching { FontFamily(Fonts.typeface(font, false, false)) }.getOrDefault(FontFamily.Default)
    else -> FontFamily.SansSerif
}

@Composable
fun TextEditorDialog(initial: TextItem, onDismiss: () -> Unit, onSave: (TextItem) -> Unit, onDelete: () -> Unit) {
    var t by remember { mutableStateOf(initial) }
    var fontMenu by remember { mutableStateOf(false) }
    val customFonts = remember { Fonts.customFiles() }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(24.dp).width(620.dp),
        title = { Text(if (initial.text.isEmpty()) "Neues Textfeld" else "Text bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = t.text, onValueChange = { t = t.copy(text = it) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    textStyle = TextStyle(
                        fontFamily = composeFont(t.font), fontSize = (t.size * 0.62f).coerceIn(12f, 40f).sp, color = Color(t.color),
                        fontWeight = if (t.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (t.italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = if (t.underline) TextDecoration.Underline else null,
                        textAlign = when (t.align) { 1 -> TextAlign.Center; 2 -> TextAlign.End; else -> TextAlign.Start },
                    ),
                    keyboardOptions = KeyboardOptions.Default,
                    placeholder = { Text("Text eingeben …", color = Color(0xFF8A8890)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFFFFEFB), unfocusedContainerColor = Color(0xFFFFFEFB), cursorColor = Color(0xFF3B3670),
                    ),
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState())) {
                    Box {
                        OutlinedButton(onClick = { fontMenu = true }) { Text(Fonts.label(t.font)) }
                        DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }) {
                            Fonts.names.forEachIndexed { i, n -> DropdownMenuItem(text = { Text(n, fontFamily = composeFont(i)) }, onClick = { t = t.copy(font = i); fontMenu = false }) }
                            customFonts.forEachIndexed { i, f -> DropdownMenuItem(text = { Text(f.nameWithoutExtension) }, onClick = { t = t.copy(font = 100 + i); fontMenu = false }) }
                        }
                    }
                    IconToggleButton(t.bold, { t = t.copy(bold = it) }) { Icon(Icons.Filled.FormatBold, "Fett") }
                    IconToggleButton(t.italic, { t = t.copy(italic = it) }) { Icon(Icons.Filled.FormatItalic, "Kursiv") }
                    IconToggleButton(t.underline, { t = t.copy(underline = it) }) { Icon(Icons.Filled.FormatUnderlined, "Unterstrichen") }
                    IconToggleButton(t.align == 0, { t = t.copy(align = 0) }) { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, "Links") }
                    IconToggleButton(t.align == 1, { t = t.copy(align = 1) }) { Icon(Icons.Filled.FormatAlignCenter, "Mitte") }
                    IconToggleButton(t.align == 2, { t = t.copy(align = 2) }) { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, "Rechts") }
                    IconToggleButton(t.list == 1, { t = t.copy(list = if (it) 1 else 0) }) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, "Aufzählung") }
                    IconToggleButton(t.list == 2, { t = t.copy(list = if (it) 2 else 0) }) { Icon(Icons.Filled.FormatListNumbered, "Nummerierung") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Größe ${t.size.toInt()}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(80.dp))
                    Slider(t.size, { t = t.copy(size = it) }, valueRange = 12f..120f, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Drehung ${t.rotation.toInt()}°", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(80.dp))
                    Slider(((t.rotation % 360) + 360) % 360, { t = t.copy(rotation = it) }, valueRange = 0f..359f, modifier = Modifier.weight(1f))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    PEN_COLORS.forEach { c -> ColorDot(Color(c), c == t.color, 28) { t = t.copy(color = c) } }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    Text("Hintergrund (Kommentar)", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 10.dp))
                    FilterChip(t.bg == 0, { t = t.copy(bg = 0) }, { Text("Keiner") })
                    Spacer(Modifier.width(8.dp))
                    STICKY_COLORS.forEach { c -> ColorDot(Color(c), c == t.bg, 28) { t = t.copy(bg = c) }; Spacer(Modifier.width(6.dp)) }
                }
                Text(
                    "Markieren, Kopieren, Ausschneiden und Einfügen funktionieren direkt im Textfeld (lange drücken).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(t) }) { Text("Fertig") } },
        dismissButton = {
            Row {
                if (initial.text.isNotEmpty()) TextButton(onClick = onDelete) { Text("Textfeld löschen", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
            }
        },
    )
}

// ------------------------------------------------------------------ Papier & Vorlage

@Composable
fun PageStyleDialog(page: PageInfo, view: InkCanvasView, onDismiss: () -> Unit, onApply: (PageStyle, Boolean, Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var style by remember { mutableStateOf(AppGraph.repo.styleOf(page)) }
    var all by remember { mutableStateOf(false) }
    var asDefault by remember { mutableStateOf(false) }
    var customs by remember { mutableStateOf<List<String>>(AppGraph.repo.templatesDir.listFiles()?.sortedBy { it.lastModified() }?.map { it.name } ?: emptyList()) }
    val landscape = page.width > page.height
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(AppGraph.io) {
                runCatching {
                    val n = newId() + ".png"
                    ctx.contentResolver.openInputStream(uri)?.use { ins -> File(AppGraph.repo.templatesDir, n).outputStream().use { ins.copyTo(it) } }
                    n
                }.getOrNull()
            }
            if (name != null) { customs = customs + name; style = style.copy(template = Template.CUSTOM, customBg = name) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(24.dp).width(640.dp),
        title = { Text("Papier & Vorlage") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (page.pdfIndex >= 0) Text("Diese Seite hat eine PDF-Seite als Hintergrund. Vorlagen gelten nur für leere Seiten.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Template.builtIn) { t -> TemplatePreview(style.copy(template = t, customBg = null), landscape, style.template == t, t.label) { style = style.copy(template = t, customBg = null) } }
                    items(customs) { n ->
                        TemplatePreview(style.copy(template = Template.CUSTOM, customBg = n), landscape, style.customBg == n, "Eigene") { style = style.copy(template = Template.CUSTOM, customBg = n) }
                    }
                }
                Row(Modifier.padding(top = 6.dp)) {
                    TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Filled.Image, null); Spacer(Modifier.width(6.dp)); Text("Bild als Vorlage")
                    }
                    TextButton(onClick = {
                        val items = view.currentItems()
                        scope.launch {
                            val name = withContext(AppGraph.io) { saveAsTemplate(page, style, items) }
                            customs = customs + name
                            android.widget.Toast.makeText(ctx, "Als eigene Vorlage gespeichert", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("Diese Seite als Vorlage speichern") }
                }
                SectionLabel("Papierfarbe")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PAPER_COLORS.forEach { c -> ColorDot(Color(c), c == style.paperColor, 28) { style = style.copy(paperColor = c) } } }
                SectionLabel("Linienfarbe")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LINE_COLORS.forEach { c -> ColorDot(Color(c), c == style.lineColor, 28) { style = style.copy(lineColor = c) } } }
                SectionLabel("Linienabstand / Rastergröße: ${style.spacing.toInt()}")
                Slider(style.spacing, { style = style.copy(spacing = it) }, valueRange = 16f..80f)
                SectionLabel("Seitenrand: ${style.margin.toInt()}")
                Slider(style.margin, { style = style.copy(margin = it) }, valueRange = 20f..160f)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(all, { all = it }); Text("Auf alle Seiten anwenden") }
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(asDefault, { asDefault = it }); Text("Als Standard für neue Notizen") }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(style, all, asDefault) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private fun saveAsTemplate(page: PageInfo, style: PageStyle, items: List<PageItem>): String {
    val px = 1600
    val s = px / page.width
    val bmp = Bitmap.createBitmap(px, (page.height * s).toInt(), Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp); c.scale(s, s)
    val sink = CanvasSink(c)
    Renderer.drawPaper(sink, style, page.width, page.height)
    Renderer.drawItems(sink, items)
    val name = newId() + ".png"
    File(AppGraph.repo.templatesDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return name
}

// ------------------------------------------------------------------ Seitenübersicht

@Composable
fun PageThumb(p: PageInfo, modifier: Modifier) {
    val bmp = produceState<ImageBitmap?>(Thumbs.cached(p, 300)?.asImageBitmap(), p.id, p.modified, p.template, p.paperColor, p.rotation) {
        value = withContext(AppGraph.io) { Thumbs.render(p, 300).asImageBitmap() }
    }.value
    Box(modifier.background(Color.White)) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

@Composable
fun PageOverview(docId: String, pages: List<PageInfo>, current: Int, onGoTo: (Int) -> Unit, onClose: () -> Unit) {
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    var order by remember(pages) { mutableStateOf(pages) }
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var favOnly by remember { mutableStateOf(false) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var copyTarget by remember { mutableStateOf(false) }
    var importFrom by remember { mutableStateOf(false) }
    var importDoc by remember { mutableStateOf<Doc?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val docs by repo.dao.docsFlow().collectAsState(emptyList())
    val shown = if (favOnly) order.filter { it.favorite } else order

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
                    Text("Seiten (${order.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    FilterChip(favOnly, { favOnly = !favOnly }, { Text("Nur Favoriten") })
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { importFrom = true }) { Text("Aus Notizbuch einfügen") }
                    TextButton(onClick = {
                        val last = order.lastOrNull() ?: return@TextButton
                        scope.launch { repo.insertPage(docId, order.size, repo.styleOf(last).let { if (last.pdfIndex >= 0) it.copy(template = Template.BLANK) else it }, last.width > last.height && last.pdfIndex < 0) }
                    }) { Text("+ Seite") }
                    TextButton(onClick = { selecting = !selecting; selected.clear() }) { Text(if (selecting) "Fertig" else "Auswählen") }
                }
                Text(
                    if (selecting) "Seiten antippen, um sie auszuwählen." else "Antippen öffnet die Seite. Lange drücken und ziehen sortiert um.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp),
                )
                LazyVerticalGrid(
                    state = grid,
                    columns = GridCells.Adaptive(150.dp),
                    contentPadding = PaddingValues(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    itemsIndexed(shown, key = { _, p -> p.id }) { _, p ->
                        val idx = order.indexOf(p)
                        val dragging = dragId == p.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .graphicsLayer {
                                    if (dragging) { translationX = dragOffset.x; translationY = dragOffset.y; scaleX = 1.06f; scaleY = 1.06f; shadowElevation = 16f }
                                }
                                .pointerInput(p.id, favOnly) {
                                    if (favOnly) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { dragId = p.id; dragOffset = Offset.Zero },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount
                                            val info = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == p.id } ?: return@detectDragGesturesAfterLongPress
                                            val center = Offset(info.offset.x + info.size.width / 2f + dragOffset.x, info.offset.y + info.size.height / 2f + dragOffset.y)
                                            val target = grid.layoutInfo.visibleItemsInfo.firstOrNull {
                                                center.x >= it.offset.x && center.x <= it.offset.x + it.size.width && center.y >= it.offset.y && center.y <= it.offset.y + it.size.height
                                            }
                                            if (target != null && target.key != p.id) {
                                                val from = order.indexOfFirst { it.id == p.id }
                                                val to = order.indexOfFirst { it.id == target.key }
                                                if (from >= 0 && to >= 0) {
                                                    val list = order.toMutableList()
                                                    list.add(to, list.removeAt(from))
                                                    order = list
                                                    dragOffset += Offset((info.offset.x - target.offset.x).toFloat(), (info.offset.y - target.offset.y).toFloat())
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            dragId = null; dragOffset = Offset.Zero
                                            val ids = order.map { it.id }
                                            scope.launch { repo.reorderPages(docId, ids) }
                                        },
                                        onDragCancel = { dragId = null; dragOffset = Offset.Zero },
                                    )
                                },
                        ) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(p.width / p.height).clip(RoundedCornerShape(8.dp))
                                    .border(if (idx == current) 3.dp else 1.dp, if (idx == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (selecting) { if (p.id in selected) selected.remove(p.id) else selected.add(p.id) }
                                        else onGoTo(idx)
                                    },
                            ) {
                                PageThumb(p, Modifier.fillMaxSize())
                                if (selecting) Icon(
                                    if (p.id in selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                )
                                if (p.favorite) Icon(Icons.Filled.Star, null, tint = Color(0xFFE0A63A), modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(18.dp))
                            }
                            Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (selecting && selected.isNotEmpty()) {
                    Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${selected.size} ausgewählt", modifier = Modifier.padding(horizontal = 12.dp))
                            TextButton(onClick = { val ids = selected.toList(); selected.clear(); scope.launch { repo.duplicatePages(docId, ids) } }) { Text("Duplizieren") }
                            TextButton(onClick = { copyTarget = true }) { Text("Kopieren nach …") }
                            TextButton(onClick = {
                                val ids = selected.toList()
                                scope.launch { ids.forEach { id -> repo.dao.page(id)?.let { repo.updatePage(it.copy(favorite = !it.favorite)) } } }
                            }) { Text("Favorit an/aus") }
                            TextButton(onClick = { confirmDelete = true }, enabled = selected.size < order.size) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
    if (copyTarget) DocPickerDialog("Seiten kopieren nach", docs, onDismiss = { copyTarget = false }) { d ->
        copyTarget = false
        val ids = order.filter { it.id in selected }.map { it.id }
        selected.clear()
        scope.launch { repo.copyPagesTo(ids, d.id) }
    }
    if (importFrom) DocPickerDialog("Seiten einfügen aus", docs.filter { it.id != docId }, onDismiss = { importFrom = false }) { d -> importFrom = false; importDoc = d }
    importDoc?.let { d ->
        PagePickerDialog(d, onDismiss = { importDoc = null }) { ids -> importDoc = null; scope.launch { repo.copyPagesTo(ids, docId) } }
    }
    if (confirmDelete) ConfirmDialog("${selected.size} Seiten löschen?", "Die Seiten werden endgültig entfernt.", "Löschen", onDismiss = { confirmDelete = false }) {
        confirmDelete = false
        val ids = selected.toList(); selected.clear()
        scope.launch { repo.deletePages(docId, ids) }
    }
}

@Composable
fun DocPickerDialog(title: String, docs: List<Doc>, onDismiss: () -> Unit, onPick: (Doc) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(docs.sortedByDescending { it.modified }) { d ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(d) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DocThumb(d, Modifier.width(34.dp).height(46.dp), showTitle = false)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(d.title, style = MaterialTheme.typography.bodyLarge)
                            Text("${d.pageCount} Seiten", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun PagePickerDialog(d: Doc, onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val pages by AppGraph.repo.dao.pagesFlow(d.id).collectAsState(emptyList())
    val sel = remember { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(24.dp).width(640.dp),
        title = { Text("Seiten aus „${d.title}“") },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(110.dp), Modifier.heightIn(max = 520.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(pages, key = { _, p -> p.id }) { i, p ->
                    Box(Modifier.fillMaxWidth().aspectRatio(p.width / p.height).clip(RoundedCornerShape(6.dp))
                        .border(if (p.id in sel) 3.dp else 1.dp, if (p.id in sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                        .clickable { if (p.id in sel) sel.remove(p.id) else sel.add(p.id) }) {
                        PageThumb(p, Modifier.fillMaxSize())
                        Text("${i + 1}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomCenter).padding(4.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(pages.filter { it.id in sel }.map { it.id }) }, enabled = sel.isNotEmpty()) { Text("${sel.size} einfügen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
