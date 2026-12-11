package de.inknote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.inknote.app.handwriting.HandFont
import de.inknote.app.ink.CanvasSink
import de.inknote.app.ink.InkCanvasView
import de.inknote.app.ink.Renderer

// ------------------------------------------------------------------ Handschrift anlernen

/** Pixel pro Millimeter auf diesem Bildschirm. */
@Composable
private fun pxPerMm(): Float = LocalContext.current.resources.displayMetrics.ydpi / 25.4f

/** Höhe einer Schreibzelle in Pixeln: 1× = so groß wie im echten Heft (7 mm Linienabstand). */
@Composable
private fun cellPx(zoom: Float): Float = HandFont.CELL_PER_LINE * 7.1f * pxPerMm() * zoom

/** Vollbild: jedes Zeichen bis zu 3-mal auf Heftlinien schreiben – in echter Größe. */
@Composable
fun HandFontSetup(onClose: () -> Unit) {
    HandFont.ensureLoaded()
    var index by remember { mutableIntStateOf(HandFont.CHARS.indexOfFirst { HandFont.count(it) < HandFont.VARIANTS }.coerceAtLeast(0)) }
    var version by remember { mutableIntStateOf(0) }
    var st by remember { mutableStateOf(HandFont.settings) }
    val c = HandFont.CHARS[index]
    val listState = rememberLazyListState()
    LaunchedEffect(index) { listState.animateScrollToItem((index - 4).coerceAtLeast(0)) }
    fun close() { HandFont.updateSettings(st); onClose() }
    val density = LocalDensity.current
    val hPx = cellPx(st.zoom)
    val hDp = with(density) { hPx.toDp() }
    val wDp = hDp * 2.6f
    // Strichdicke im gleichen Verhältnis wie später auf der Seite (Heftlinie = 34 Einheiten)
    val strokePx = st.thickness * hPx / (HandFont.CELL_PER_LINE * 34f)

    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
                .palmSafe().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Meine Handschrift", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Schreib jedes Zeichen bis zu 3-mal auf die Linie – so wie im Heft. ${HandFont.doneChars()} von ${HandFont.CHARS.size} Zeichen fertig.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = { HandFont.save(); index = (index - 1).coerceAtLeast(0) }, enabled = index > 0) { Text("Zurück") }
                Spacer(Modifier.width(8.dp))
                Text("${index + 1} / ${HandFont.CHARS.size}", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                if (index < HandFont.CHARS.size - 1) Button(onClick = { HandFont.save(); index++ }) { Text("Weiter") }
                else Button(onClick = { close() }) { Text("Fertig") }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.glass()) { GlassIcon(Icons.Rounded.Close, "Schließen", size = 48) { close() } }
            }
            Spacer(Modifier.height(14.dp))
            LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(HandFont.CHARS) { i, ch ->
                    val n = remember(version, ch) { HandFont.count(ch) }
                    val on = i == index
                    val cs = MaterialTheme.colorScheme
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .background(when { on -> cs.primary; n >= HandFont.VARIANTS -> cs.primary.copy(alpha = 0.18f); n > 0 -> cs.onSurface.copy(alpha = 0.10f); else -> Color.Transparent })
                            .border(1.dp, cs.onSurface.copy(alpha = if (on) 0f else 0.15f), CircleShape)
                            .clickable { HandFont.save(); index = i },
                        contentAlignment = Alignment.Center,
                    ) { Text(ch.toString(), fontSize = 18.sp, color = if (on) cs.onPrimary else cs.onSurface) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(c.toString(), fontSize = 44.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(60.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Größe beim Schreiben: ${"%.1f".format(st.zoom)}×" + if (st.zoom < 1.05f) " (wie im echten Heft)" else "",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(st.zoom, { st = st.copy(zoom = it) }, valueRange = 1f..3f)
                }
                Column(Modifier.weight(1f)) {
                    Text("Strichdicke: ${"%.1f".format(st.thickness)}", style = MaterialTheme.typography.labelLarge)
                    Slider(st.thickness, { st = st.copy(thickness = it) }, valueRange = 0.8f..8f)
                }
            }
            Text(
                "Blaue Linie = Grundlinie. Kleinbuchstaben ungefähr bis zur gestrichelten Linie, Großbuchstaben bis zur oberen Linie. g, j, p, q, y dürfen nach unten herausragen.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row {
                for (v in 0 until HandFont.VARIANTS) {
                    Box(Modifier.width(wDp), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { HandFont.setVariant(c, v, null); HandFont.saveAsync(); version++ }) {
                            Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("${v + 1}. löschen")
                        }
                    }
                }
            }
            // Heftzeile mit drei Feldern nebeneinander – darunter bleibt Platz für die Hand
            Row(
                Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFFEFA))
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
            ) {
                for (v in 0 until HandFont.VARIANTS) {
                    GlyphCell(c, v, version, Modifier.width(wDp).height(hDp * 1.36f), hPx, strokePx, first = v == 0) { version++ }
                }
            }
            Spacer(Modifier.height(260.dp))
        }
    }
}

/** Ein Schreibfeld auf der Heftzeile. Gespeichert wird relativ zur Zellhöhe [hPx]. */
@Composable
private fun GlyphCell(c: Char, v: Int, version: Int, modifier: Modifier, hPx: Float, strokePx: Float, first: Boolean, onChanged: () -> Unit) {
    val strokes = remember(c, v, version) { mutableStateListOf<FloatArray>().apply { HandFont.variant(c, v)?.let { addAll(it) } } }
    val live = remember { mutableStateListOf<Float>() }
    Canvas(
        modifier.pointerInput(c, v, version, hPx) {
            awaitEachGesture {
                val down = awaitFirstDown()
                if (down.type == androidx.compose.ui.input.pointer.PointerType.Touch && PalmGuard.stylusEverSeen) return@awaitEachGesture
                live.clear()
                live.add(down.position.x / hPx); live.add(down.position.y / hPx); live.add(down.pressure.coerceIn(0.05f, 1f))
                down.consume()
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    live.add(ch.position.x / hPx); live.add(ch.position.y / hPx); live.add(ch.pressure.coerceIn(0.05f, 1f))
                    ch.consume()
                }
                if (live.size >= 3) {
                    strokes.add(live.toFloatArray())
                    HandFont.setVariant(c, v, strokes.toList())
                    HandFont.saveAsync()
                }
                live.clear()
                onChanged()
            }
        },
    ) {
        val h = hPx
        val line = Color(0xFF97ABC6)
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        // Heftlinien: obere Linie, gestrichelte Mittellinie, Grundlinie, nächste Linie
        drawLine(line, Offset(0f, h * (HandFont.BASE - 1f / HandFont.CELL_PER_LINE)), Offset(size.width, h * (HandFont.BASE - 1f / HandFont.CELL_PER_LINE)), 2f)
        drawLine(line.copy(alpha = 0.6f), Offset(0f, h * HandFont.XH), Offset(size.width, h * HandFont.XH), 1.5f, pathEffect = dash)
        drawLine(Color(0xFF0A64D6).copy(alpha = 0.6f), Offset(0f, h * HandFont.BASE), Offset(size.width, h * HandFont.BASE), 2.5f)
        drawLine(line, Offset(0f, h * (HandFont.BASE + 1f / HandFont.CELL_PER_LINE)), Offset(size.width, h * (HandFont.BASE + 1f / HandFont.CELL_PER_LINE)), 2f)
        if (!first) drawLine(Color(0x22000000), Offset(0f, 0f), Offset(0f, size.height), 1.5f, pathEffect = dash)
        val ink = Color(0xFF1C1C1E)
        fun drawArr(a: FloatArray) {
            if (a.size == 3) { drawCircle(ink, strokePx * (0.55f + 0.6f * a[2]) / 2f, Offset(a[0] * h, a[1] * h)); return }
            var i = 3
            while (i < a.size) {
                drawLine(ink, Offset(a[i - 3] * h, a[i - 2] * h), Offset(a[i] * h, a[i + 1] * h), strokePx * (0.55f + 0.6f * a[i + 2]), StrokeCap.Round)
                i += 3
            }
        }
        strokes.forEach { drawArr(it) }
        if (live.size >= 3) drawArr(live.toFloatArray())
    }
}

// ------------------------------------------------------------------ Text in Handschrift

@Composable
fun TextToHandDialog(view: InkCanvasView, onDismiss: () -> Unit, onSetup: () -> Unit) {
    HandFont.ensureLoaded()
    val t = tools
    var text by remember { mutableStateOf("") }
    var s by remember { mutableStateOf(HandFont.settings) }
    var seed by remember { mutableIntStateOf(1) }
    val done = HandFont.doneChars()
    val style = remember { view.currentStyle() }
    val pdf = remember { view.currentIsPdf() }
    val rule = if (pdf) null else HandFont.ruling(style)
    val pw = remember { view.pageWidth() }
    val startX = if (!pdf && style?.template == de.inknote.app.model.Template.LINED) (style?.margin ?: 60f) + 42f else pw * 0.07f
    val maxW = pw - startX - pw * 0.05f
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(20.dp).width(760.dp).heightIn(max = 820.dp).palmSafe().glass(RoundedCornerShape(30.dp), 16)
                .verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Text in Handschrift", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (done == 0) {
                Text("Du hast noch keine Buchstaben gezeichnet. Leg zuerst deine Handschrift an – das dauert ein paar Minuten.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onSetup) { Text("Handschrift anlegen") }
                return@Column
            }
            OutlinedTextField(text, { text = it }, label = { Text("Text") }, minLines = 2, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth())

            val (unit, step) = HandFont.metrics(s, rule)
            // Vorschau: Ausschnitt der echten Seite im richtigen Maßstab
            val firstBase = rule?.let { (l, y0) -> y0 + l * 2 } ?: (unit * 1.2f)
            val preview = remember(text, s, seed, t.penColor, t.brush, unit, step) {
                HandFont.layout(text.ifBlank { "So sieht deine Schrift aus" }, s, unit, step, t.brush, t.penColor, t.penOpacity, startX, firstBase, maxW, seed)
            }
            val top = firstBase - unit * 1.1f
            val shownH = (preview.height + unit * 0.9f).coerceIn(step * 2.5f, step * 7f)
            Text("Vorschau – so groß wie auf der Seite", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val k = constraints.maxWidth / pw
                val hDp = with(LocalDensity.current) { (shownH * k).toDp() }
                Canvas(Modifier.fillMaxWidth().height(hDp).clip(RoundedCornerShape(14.dp))) {
                    drawIntoCanvas { cv ->
                        val nc = cv.nativeCanvas
                        nc.save(); nc.scale(k, k); nc.translate(0f, -top)
                        val sink = CanvasSink(nc)
                        if (style != null && !pdf) Renderer.drawPaper(sink, style, pw, top + shownH + 40f)
                        else sink.fillRect(0f, top, pw, top + shownH, 0xFFFFFFFF.toInt())
                        Renderer.drawItems(sink, preview.items)
                        nc.restore()
                    }
                }
            }
            if (preview.missing.isNotEmpty()) Text(
                "Noch nicht gezeichnet: " + preview.missing.joinToString(" "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            )

            @Composable
            fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, set: (Float) -> Unit) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(170.dp))
                    Slider(value, set, valueRange = range, modifier = Modifier.weight(1f))
                    Text(shown, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp).padding(start = 8.dp))
                }
            }
            if (rule != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auf die Linien der Seite schreiben", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(s.snap, { s = s.copy(snap = it) })
            }
            if (rule != null && s.snap) {
                SliderRow("Größe", s.scale, 0.6f..1.5f, "${(s.scale * 100).toInt()} %") { s = s.copy(scale = it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Zeilen", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(170.dp))
                    Pill("Jede Linie", s.every == 1) { s = s.copy(every = 1) }
                    Spacer(Modifier.width(8.dp))
                    Pill("Jede 2. Linie", s.every == 2) { s = s.copy(every = 2) }
                }
            } else {
                SliderRow("Größe", s.size, 20f..140f, "${s.size.toInt()}") { s = s.copy(size = it) }
                SliderRow("Zeilenabstand", s.line, 0.5f..2f, "%.2f".format(s.line)) { s = s.copy(line = it) }
            }
            SliderRow("Strichdicke", s.thickness, 0.8f..8f, "%.1f".format(s.thickness)) { s = s.copy(thickness = it) }
            SliderRow("Buchstabenabstand", s.letter, -0.15f..0.4f, "%.2f".format(s.letter)) { s = s.copy(letter = it) }
            SliderRow("Wortabstand", s.word, 0.1f..1.2f, "%.2f".format(s.word)) { s = s.copy(word = it) }
            SliderRow("Natürliche Unruhe", s.jitter, 0f..1f, "${(s.jitter * 100).toInt()} %") { s = s.copy(jitter = it) }
            Text("Farbe und Stiftart kommen vom aktuellen Stift.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { HandFont.updateSettings(s); onSetup() }) { Text("Buchstaben bearbeiten") }
                TextButton(onClick = { seed++ }) { Text("Neu mischen") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Abbrechen") }
                Button(enabled = text.isNotBlank(), onClick = {
                    HandFont.updateSettings(s)
                    val need = view.visibleTopOnPage() + unit * HandFont.BASE + 6f
                    val base = rule?.takeIf { s.snap }?.let { (l, y0) ->
                        if (need <= y0) y0 else y0 + kotlin.math.ceil((need - y0) / l) * l
                    } ?: need
                    val res = HandFont.layout(text, s, unit, step, t.brush, t.penColor, t.penOpacity, startX, base, maxW, seed)
                    view.addItems(res.items, true)
                    onDismiss()
                }) { Text("Einfügen") }
            }
        }
    }
}

// ------------------------------------------------------------------ Werkzeug „Handschrift-Text“

/**
 * Leiste unter der oberen Werkzeugleiste: Text eintippen (erscheint live in Handschrift auf der Seite),
 * Größe, Dicke und weitere Einstellungen.
 */
@Composable
fun HandTextBar(
    text: String, onText: (String) -> Unit, hasPoint: Boolean,
    s: HandFont.Settings, snapAvailable: Boolean, onSettings: (HandFont.Settings) -> Unit,
    focus: androidx.compose.ui.focus.FocusRequester,
    onShuffle: () -> Unit, onSetup: () -> Unit, onDone: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var more by remember { mutableStateOf(false) }
    if (HandFont.doneChars() == 0) {
        Row(Modifier.glass().height(52.dp).padding(horizontal = 16.dp).palmSafe(), verticalAlignment = Alignment.CenterVertically) {
            Text("Leg zuerst deine Handschrift an.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(12.dp))
            Button(onClick = onSetup) { Text("Buchstaben zeichnen") }
        }
        return
    }
    val snap = snapAvailable && s.snap
    Row(
        Modifier.glass().height(52.dp).padding(horizontal = 8.dp).palmSafe(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.width(320.dp).height(38.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.07f)).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (text.isEmpty()) Text(
                if (hasPoint) "Text schreiben …" else "Auf die Seite tippen, dann hier schreiben",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, maxLines = 1,
            )
            androidx.compose.foundation.text.BasicTextField(
                text, onText, singleLine = false, maxLines = 2,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(cs.primary),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        HSep()
        Text("Größe", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        GlassIcon(Icons.Rounded.Remove, "Kleiner", size = 36) {
            onSettings(if (snap) s.copy(scale = (s.scale - 0.1f).coerceAtLeast(0.5f)) else s.copy(size = (s.size - 4f).coerceAtLeast(16f)))
        }
        Text(if (snap) "${(s.scale * 100).toInt()} %" else "${s.size.toInt()}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
        GlassIcon(Icons.Rounded.Add, "Größer", size = 36) {
            onSettings(if (snap) s.copy(scale = (s.scale + 0.1f).coerceAtMost(1.6f)) else s.copy(size = (s.size + 4f).coerceAtMost(160f)))
        }
        HSep()
        Text("Dicke", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        GlassIcon(Icons.Rounded.Remove, "Dünner", size = 36) { onSettings(s.copy(thickness = (s.thickness - 0.4f).coerceAtLeast(0.6f))) }
        Text("%.1f".format(s.thickness), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(34.dp))
        GlassIcon(Icons.Rounded.Add, "Dicker", size = 36) { onSettings(s.copy(thickness = (s.thickness + 0.4f).coerceAtMost(10f))) }
        HSep()
        Box {
            GlassIcon(Icons.Rounded.Tune, "Weitere Einstellungen", more, size = 38) { more = true }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.width(360.dp).padding(horizontal = 16.dp, vertical = 8.dp).palmSafe()) {
                    @Composable
                    fun Sl(label: String, v: Float, r: ClosedFloatingPointRange<Float>, shown: String, set: (Float) -> Unit) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(shown, style = MaterialTheme.typography.labelLarge)
                        }
                        Slider(v, set, valueRange = r)
                    }
                    if (snapAvailable) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auf die Linien schreiben", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(s.snap, { onSettings(s.copy(snap = it)) })
                    }
                    if (snap) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                        Pill("Jede Linie", s.every == 1) { onSettings(s.copy(every = 1)) }
                        Spacer(Modifier.width(8.dp))
                        Pill("Jede 2. Linie", s.every == 2) { onSettings(s.copy(every = 2)) }
                    } else Sl("Zeilenabstand", s.line, 0.5f..2f, "%.2f".format(s.line)) { onSettings(s.copy(line = it)) }
                    Sl("Buchstabenabstand", s.letter, -0.15f..0.4f, "%.2f".format(s.letter)) { onSettings(s.copy(letter = it)) }
                    Sl("Wortabstand", s.word, 0.1f..1.2f, "%.2f".format(s.word)) { onSettings(s.copy(word = it)) }
                    Sl("Natürliche Unruhe", s.jitter, 0f..1f, "${(s.jitter * 100).toInt()} %") { onSettings(s.copy(jitter = it)) }
                    Row {
                        TextButton(onClick = onShuffle) { Text("Neu mischen") }
                        TextButton(onClick = { more = false; onSetup() }) { Text("Buchstaben bearbeiten") }
                    }
                }
            }
        }
        Box(
            Modifier.height(36.dp).clip(CircleShape).background(cs.primary).clickable(onClick = onDone).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Fertig", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onPrimary) }
    }
}

@Composable
private fun HSep() = Box(Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)))
