@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package de.inknote.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.inknote.app.data.AppGraph
import de.inknote.app.data.Folder
import de.inknote.app.ink.CanvasSink
import de.inknote.app.ink.Renderer
import de.inknote.app.model.PageStyle
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sin

// ------------------------------------------------------------------ Cover

@Composable
fun CoverArt(style: Int, color: Int, image: String?, title: String, modifier: Modifier = Modifier, showTitle: Boolean = true) {
    val shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 16.dp, bottomEnd = 16.dp)
    val img = image?.let { loadBitmap(File(AppGraph.repo.coversDir, it), 600) }
    Box(modifier.shadow(5.dp, shape).clip(shape).background(Color(color))) {
        if (img != null) {
            Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Canvas(Modifier.fillMaxSize()) { drawCoverPattern(style) }
        }
        Box(Modifier.width(10.dp).fillMaxHeight().background(Color.Black.copy(alpha = 0.16f)))
        if (showTitle) {
            Box(
                Modifier.align(Alignment.Center).padding(horizontal = 18.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.93f))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color(0xFF26252B), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCoverPattern(style: Int) {
    val light = Color.White.copy(alpha = 0.16f)
    val dark = Color.Black.copy(alpha = 0.10f)
    val w = size.width; val h = size.height
    when (style) {
        1 -> { var x = -h; while (x < w) { drawLine(light, Offset(x, h), Offset(x + h, 0f), strokeWidth = 14f); x += 46f } }
        2 -> { var y = 18f; var row = 0; while (y < h) { var x = if (row % 2 == 0) 18f else 40f; while (x < w) { drawCircle(light, 5f, Offset(x, y)); x += 44f }; y += 38f; row++ } }
        3 -> { var y = 0f; while (y < h) { drawLine(dark, Offset(0f, y), Offset(w, y), 1.2f); y += 5f }; var x = 0f; while (x < w) { drawLine(light, Offset(x, 0f), Offset(x, h), 1f); x += 6f } }
        4 -> drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.25f)), Offset.Zero, Offset(w, h)))
        5 -> { drawRect(light, Offset(22f, 22f), Size(w - 44f, h - 44f), style = Stroke(5f)); drawRect(light, Offset(34f, 34f), Size(w - 68f, h - 68f), style = Stroke(2f)) }
        6 -> {
            var y = h * 0.55f
            while (y < h + 40f) {
                val p = Path(); p.moveTo(0f, y)
                var x = 0f; while (x <= w) { p.lineTo(x, y + sin(x / 28f) * 10f); x += 6f }
                drawPath(p, light, style = Stroke(6f)); y += 26f
            }
        }
        7 -> { var x = 0f; while (x < w) { drawLine(light, Offset(x, 0f), Offset(x, h), 10f); x += 40f }; var y = 0f; while (y < h) { drawLine(light, Offset(0f, y), Offset(w, y), 10f); y += 40f } }
        else -> Unit
    }
}

// ------------------------------------------------------------------ Bilder laden

@Composable
fun loadBitmap(file: File, maxSize: Int): ImageBitmap? {
    val state = produceState<ImageBitmap?>(null, file.path, file.lastModified()) {
        value = withContext(AppGraph.io) { decodeSampled(file, maxSize)?.asImageBitmap() }
    }
    return state.value
}

fun decodeSampled(file: File, maxSize: Int): Bitmap? {
    if (!file.exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, o)
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > maxSize) s *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
}

// ------------------------------------------------------------------ Glas (schwebende Leisten im Apple-Stil)

/** true, wenn das dunkle Design aktiv ist. */
@Composable
fun isDarkUi(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Durchscheinende, abgerundete Fläche mit feinem Rand und weichem Schatten. */
@Composable
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = CircleShape, elevation: Int = 10): Modifier {
    val dark = isDarkUi()
    val fill = if (dark) Color(0xFF2C2C30).copy(alpha = 0.86f) else Color.White.copy(alpha = 0.84f)
    val edge = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f)
    return this
        .shadow(elevation.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = if (dark) 0.5f else 0.18f))
        .clip(shape).background(fill).border(0.8.dp, edge, shape)
}

/** Runder Symbol-Knopf (44 dp) – optional ausgewählt (Akzentfarbe gefüllt). */
@Composable
fun GlassIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean = false,
    enabled: Boolean = true, size: Int = 44, onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(size.dp).clip(CircleShape)
            .background(if (selected) cs.primary else Color.Transparent)
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, null, modifier = Modifier.size(22.dp),
            tint = when { selected -> cs.onPrimary; !enabled -> cs.onSurface.copy(alpha = 0.3f); else -> cs.onSurface },
        )
    }
}

/** Pille mit Text (z. B. Filter). */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = if (selected) cs.onSurface else cs.onSurface.copy(alpha = 0.08f)
    Box(Modifier.height(36.dp).clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) cs.surface else cs.onSurface)
    }
}

// ------------------------------------------------------------------ Kleine Bausteine

@Composable
fun ColorDot(color: Color, selected: Boolean, size: Int = 30, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).clickable(onClick = onClick)
            .border(
                if (selected) 2.5.dp else 0.8.dp,
                if (selected) (if (color.luminance() > 0.85f) MaterialTheme.colorScheme.onSurface else color) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                CircleShape,
            )
            .padding(if (selected) 4.5.dp else 1.dp).clip(CircleShape).background(color),
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 18.dp, bottom = 10.dp))
}

@Composable
fun TextInputDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, danger: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Ordnerauswahl als Baum. [exclude] verhindert z. B., dass ein Ordner in sich selbst verschoben wird. */
@Composable
fun FolderPickerDialog(title: String, folders: List<Folder>, exclude: String? = null, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    fun children(parent: String?): List<Folder> = folders.filter { it.parentId == parent && it.id != exclude }
    val rows = ArrayList<Pair<Folder, Int>>()
    fun walk(parent: String?, depth: Int) { children(parent).forEach { rows += it to depth; walk(it.id, depth + 1) } }
    walk(null, 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().clickable { onPick(null) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Home, null); Spacer(Modifier.width(12.dp)); Text("Bibliothek (oberste Ebene)")
                    }
                }
                items(rows) { (f, depth) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(f.id) }.padding(start = (depth * 20).dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Folder, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text(f.name)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ------------------------------------------------------------------ Farbwähler

/** Farbwähler mit Farbton/Sättigung/Helligkeit, RGB und HEX. */
@Composable
fun ColorPickerDialog(initial: Int, palette: List<Int>, onDismiss: () -> Unit, onAddToPalette: (Int) -> Unit, onPick: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    val color = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v))
    var hex by remember { mutableStateOf("") }
    LaunchedEffect(color) { hex = String.format("#%06X", color and 0xFFFFFF) }
    fun setFrom(c: Int) {
        val t = FloatArray(3); android.graphics.Color.colorToHSV(c, t); h = t[0]; s = t[1]; v = t[2]
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Farbe wählen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp)).background(Color(color)))
                SectionLabel("Farbton")
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient(
                    (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) })))
                Slider(h, { h = it }, valueRange = 0f..360f)
                Text("Sättigung", style = MaterialTheme.typography.labelMedium)
                Slider(s, { s = it })
                Text("Helligkeit", style = MaterialTheme.typography.labelMedium)
                Slider(v, { v = it })
                val r = (color shr 16) and 0xFF; val g = (color shr 8) and 0xFF; val b = color and 0xFF
                Text("RGB  $r · $g · $b", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = hex,
                    onValueChange = { t ->
                        hex = t
                        val clean = t.trim().removePrefix("#")
                        if (clean.length == 6) clean.toLongOrNull(16)?.let { setFrom((0xFF000000 or it).toInt()) }
                    },
                    label = { Text("HEX") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                if (palette.isNotEmpty()) {
                    SectionLabel("Eigene Palette")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        palette.forEach { c -> ColorDot(Color(c), c == color, 28) { setFrom(c) } }
                    }
                }
                TextButton(onClick = { onAddToPalette(color) }) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Zur Palette hinzufügen")
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Icon(Icons.Filled.Check, null); Spacer(Modifier.width(4.dp)); Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ------------------------------------------------------------------ Vorlagen-Vorschau

@Composable
fun TemplatePreview(style: PageStyle, landscape: Boolean, selected: Boolean, label: String, onClick: () -> Unit) {
    val w = if (landscape) 1414f else 1000f
    val hgt = if (landscape) 1000f else 1414f
    val bmp = produceState<ImageBitmap?>(null, style, landscape) {
        value = withContext(AppGraph.io) {
            val px = 180
            val sc = px / w
            val b = Bitmap.createBitmap(px, (hgt * sc).toInt(), Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b); c.scale(sc, sc)
            Renderer.drawPaper(CanvasSink(c), style, w, hgt)
            b.asImageBitmap()
        }
    }.value
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(92.dp).clickable(onClick = onClick)) {
        Box(
            Modifier.width(84.dp).height(if (landscape) 60.dp else 118.dp).clip(RoundedCornerShape(8.dp))
                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
        ) {
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(top = 4.dp))
    }
}
