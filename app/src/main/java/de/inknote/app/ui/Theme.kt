package de.inknote.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Akzentfarben zur Auswahl in den Einstellungen. */
data class Accent(val name: String, val light: Color, val dark: Color, val container: Color, val containerDark: Color)

val ACCENTS = listOf(
    Accent("Blau", Color(0xFF0A64D6), Color(0xFF5AA2FF), Color(0xFFDCE9FB), Color(0xFF1E3A63)),
    Accent("Lavendel", Color(0xFF6C63D9), Color(0xFFB9B3FF), Color(0xFFE7E4FB), Color(0xFF3B3670)),
    Accent("Salbei", Color(0xFF2F8A5F), Color(0xFF7FD4A8), Color(0xFFDDEFE6), Color(0xFF214A3A)),
    Accent("Koralle", Color(0xFFD2503A), Color(0xFFFF9F8C), Color(0xFFFBE3DC), Color(0xFF6B2E22)),
    Accent("Orange", Color(0xFFD9650B), Color(0xFFFFB067), Color(0xFFFBE8D6), Color(0xFF5C3310)),
    Accent("Graphit", Color(0xFF3A3A40), Color(0xFFD1D1D6), Color(0xFFE5E5EA), Color(0xFF3A3A40)),
)

@Composable
fun InkNoteTheme(themeMode: Int, accentIndex: Int, content: @Composable () -> Unit) {
    val dark = when (themeMode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val a = ACCENTS.getOrElse(accentIndex) { ACCENTS[0] }
    // Schlichte, neutrale Grautöne wie bei Apple; Farbe nur über die Akzentfarbe
    val colors = if (dark) darkColorScheme(
        primary = a.dark, onPrimary = Color(0xFF0B0B0E),
        primaryContainer = a.containerDark, onPrimaryContainer = Color(0xFFF2F2F7),
        secondaryContainer = Color(0xFF2C2C30), onSecondaryContainer = Color(0xFFF2F2F7),
        background = Color(0xFF141416), onBackground = Color(0xFFF2F2F7),
        surface = Color(0xFF1C1C1E), onSurface = Color(0xFFF2F2F7),
        surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFFAEAEB5),
        surfaceContainer = Color(0xFF1C1C1E), surfaceContainerHigh = Color(0xFF2C2C2E),
        surfaceContainerLow = Color(0xFF18181A), surfaceContainerHighest = Color(0xFF3A3A3C),
        outline = Color(0xFF545458), outlineVariant = Color(0xFF38383A),
    ) else lightColorScheme(
        primary = a.light, onPrimary = Color.White,
        primaryContainer = a.container, onPrimaryContainer = Color(0xFF1C1C1E),
        secondaryContainer = Color(0xFFE5E5EA), onSecondaryContainer = Color(0xFF1C1C1E),
        background = Color(0xFFF2F2F6), onBackground = Color(0xFF1C1C1E),
        surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1C1C1E),
        surfaceVariant = Color(0xFFE9E9EE), onSurfaceVariant = Color(0xFF6C6C72),
        surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF2F2F6),
        surfaceContainerLow = Color(0xFFF7F7FA), surfaceContainerHighest = Color(0xFFE5E5EA),
        outline = Color(0xFFC7C7CC), outlineVariant = Color(0xFFE5E5EA),
    )
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(10.dp),
            small = RoundedCornerShape(14.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(32.dp),
        ),
        content = content,
    )
}

val COVER_COLORS = listOf(
    0xFF6C63D9.toInt(), 0xFF2F6FDB.toInt(), 0xFF3E8A6A.toInt(), 0xFFD2604A.toInt(),
    0xFFE0A63A.toInt(), 0xFF8E8AB8.toInt(), 0xFF2C3340.toInt(), 0xFFC9A98C.toInt(),
)

val COVER_STYLES = listOf("Schlicht", "Streifen", "Punkte", "Leinen", "Verlauf", "Rahmen", "Wellen", "Karo")

val PEN_COLORS = listOf(
    0xFF1B1B1F.toInt(), 0xFF2F5FBF.toInt(), 0xFFC62828.toInt(), 0xFF2E7D32.toInt(),
    0xFF6A1B9A.toInt(), 0xFFE65100.toInt(), 0xFF00838F.toInt(), 0xFF8D6E63.toInt(),
)

val HIGHLIGHTER_COLORS = listOf(
    0xFFFFE34D.toInt(), 0xFF8BEA7B.toInt(), 0xFFFF8AD8.toInt(), 0xFF7FD3FF.toInt(), 0xFFFFB36B.toInt(), 0xFFC9A7FF.toInt(),
)
