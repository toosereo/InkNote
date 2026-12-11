package de.inknote.app.ui

import android.graphics.Paint
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.doAfterTextChanged
import de.inknote.app.ink.Fonts
import de.inknote.app.ink.TextLayouts
import de.inknote.app.model.TextItem

/**
 * Eingabefeld direkt auf der Seite: liegt genau über dem Textfeld, gleiche Schrift und Größe
 * wie später auf der Seite (gezoomt mit der Ansicht).
 */
@Composable
fun InlineTextEditor(t: TextItem, left: Float, top: Float, scale: Float, onChange: (TextItem) -> Unit) {
    val density = LocalDensity.current
    val current by rememberUpdatedState(t)
    val change by rememberUpdatedState(onChange)
    AndroidView(
        factory = { ctx ->
            EditText(ctx).apply {
                background = null
                setPadding(0, 0, 0, 0)
                includeFontPadding = false
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                isSingleLine = false
                setHorizontallyScrolling(false)
                hint = "Text eingeben …"
                setHintTextColor(0x66000000)
                setText(t.text)
                setSelection(text.length)
                doAfterTextChanged { e ->
                    val n = current.copy(text = e?.toString() ?: "")
                    change(n.copy(h = TextLayouts.measureHeight(n)))
                }
                post {
                    requestFocus()
                    ctx.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                }
            }
        },
        update = { et ->
            val c = current
            et.setTextSize(TypedValue.COMPLEX_UNIT_PX, c.size * scale)
            et.typeface = Fonts.typeface(c.font, c.bold, c.italic)
            val handNow = c.font == Fonts.HAND
            et.setTextColor(if (handNow) 0 else c.color)
            et.isCursorVisible = !handNow
            et.hint = if (handNow) "" else "Text eingeben …"
            et.paintFlags = if (c.underline) et.paintFlags or Paint.UNDERLINE_TEXT_FLAG else et.paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
            et.gravity = Gravity.TOP or when (c.align) { 1 -> Gravity.CENTER_HORIZONTAL; 2 -> Gravity.END; else -> Gravity.START }
            if (c.bg != 0 && !handNow) et.setBackgroundColor(c.bg) else et.background = null
        },
        modifier = Modifier.offset { IntOffset(left.toInt(), top.toInt()) }.width(with(density) { (t.w * scale).toDp() }),
    )
}

/** Schriftleiste unter der oberen Leiste, solange das Text-Werkzeug aktiv ist oder ein Text bearbeitet wird. */
@Composable
fun TextOptionsBar(
    style: TextItem, editing: Boolean, onChange: (TextItem) -> Unit, onDone: () -> Unit, onDelete: () -> Unit,
    handThickness: Float = 2.6f, onHandThickness: (Float) -> Unit = {}, onHandToggle: () -> Unit = {},
) {
    val hand = style.font == Fonts.HAND
    val cs = MaterialTheme.colorScheme
    var fontMenu by remember { mutableStateOf(false) }
    var bgMenu by remember { mutableStateOf(false) }
    val customFonts = remember { Fonts.customFiles() }
    Row(
        Modifier.glass().horizontalScroll(rememberScrollState()).height(52.dp).padding(horizontal = 8.dp).palmSafe(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            Box(
                Modifier.height(36.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.08f)).clickable { fontMenu = true }.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text(Fonts.label(style.font), style = MaterialTheme.typography.labelLarge, fontFamily = composeFont(style.font)) }
            DropdownMenu(expanded = fontMenu, onDismissRequest = { fontMenu = false }, shape = RoundedCornerShape(20.dp)) {
                Fonts.names.forEachIndexed { i, n -> DropdownMenuItem(text = { Text(n, fontFamily = composeFont(i)) }, onClick = { onChange(style.copy(font = i)); fontMenu = false }) }
                customFonts.forEachIndexed { i, f -> DropdownMenuItem(text = { Text(f.nameWithoutExtension) }, onClick = { onChange(style.copy(font = 100 + i)); fontMenu = false }) }
            }
        }
        // Text in der eigenen Handschrift schreiben
        Box(
            Modifier.height(36.dp).clip(CircleShape).background(if (hand) cs.primary else cs.onSurface.copy(alpha = 0.08f))
                .clickable(onClick = onHandToggle).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.HistoryEdu, null, tint = if (hand) cs.onPrimary else cs.onSurface, modifier = Modifier.size(18.dp))
                androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                Text("Handschrift", style = MaterialTheme.typography.labelLarge, color = if (hand) cs.onPrimary else cs.onSurface)
            }
        }
        Sep()
        GlassIcon(Icons.Rounded.Remove, "Kleiner", size = 38) { onChange(style.copy(size = (style.size - 2f).coerceAtLeast(10f))) }
        Text("${style.size.toInt()}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(30.dp))
        GlassIcon(Icons.Rounded.Add, "Größer", size = 38) { onChange(style.copy(size = (style.size + 2f).coerceAtMost(160f))) }
        Sep()
        if (hand) {
            Text("Dicke", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            GlassIcon(Icons.Rounded.Remove, "Dünner", size = 38) { onHandThickness((handThickness - 0.4f).coerceAtLeast(0.6f)) }
            Text("%.1f".format(handThickness), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(34.dp))
            GlassIcon(Icons.Rounded.Add, "Dicker", size = 38) { onHandThickness((handThickness + 0.4f).coerceAtMost(10f)) }
        } else {
            GlassIcon(Icons.Rounded.FormatBold, "Fett", style.bold, size = 38) { onChange(style.copy(bold = !style.bold)) }
            GlassIcon(Icons.Rounded.FormatItalic, "Kursiv", style.italic, size = 38) { onChange(style.copy(italic = !style.italic)) }
            GlassIcon(Icons.Rounded.FormatUnderlined, "Unterstrichen", style.underline, size = 38) { onChange(style.copy(underline = !style.underline)) }
            Sep()
            GlassIcon(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Links", style.align == 0, size = 38) { onChange(style.copy(align = 0)) }
            GlassIcon(Icons.Rounded.FormatAlignCenter, "Mitte", style.align == 1, size = 38) { onChange(style.copy(align = 1)) }
            GlassIcon(Icons.AutoMirrored.Rounded.FormatAlignRight, "Rechts", style.align == 2, size = 38) { onChange(style.copy(align = 2)) }
            GlassIcon(Icons.AutoMirrored.Rounded.FormatListBulleted, "Aufzählung", style.list == 1, size = 38) { onChange(style.copy(list = if (style.list == 1) 0 else 1)) }
            GlassIcon(Icons.Rounded.FormatListNumbered, "Nummerierung", style.list == 2, size = 38) { onChange(style.copy(list = if (style.list == 2) 0 else 2)) }
        }
        Sep()
        PEN_COLORS.take(5).forEach { c -> ColorDot(Color(c), c == style.color, 28) { onChange(style.copy(color = c)) } }
        if (!hand) Box {
            GlassIcon(Icons.Rounded.StickyNote2, "Hintergrund", style.bg != 0, size = 38) { bgMenu = true }
            DropdownMenu(expanded = bgMenu, onDismissRequest = { bgMenu = false }, shape = RoundedCornerShape(20.dp)) {
                DropdownMenuItem(text = { Text("Kein Hintergrund") }, onClick = { onChange(style.copy(bg = 0)); bgMenu = false })
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    STICKY_COLORS.forEach { c -> ColorDot(Color(c), c == style.bg, 32) { onChange(style.copy(bg = c)); bgMenu = false } }
                }
            }
        }
        if (editing) {
            Sep()
            GlassIcon(Icons.Rounded.Delete, "Textfeld löschen", size = 38, onClick = onDelete)
            Box(
                Modifier.height(36.dp).clip(CircleShape).background(cs.primary).clickable(onClick = onDone).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Fertig", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onPrimary) }
        }
    }
}

@Composable
private fun Sep() = Box(Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)))
