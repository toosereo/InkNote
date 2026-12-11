package de.inknote.app.model

enum class Template(val label: String) {
    BLANK("Blanko"),
    LINED("Liniert"),
    GRID("Kariert"),
    DOTTED("Punktraster"),
    CORNELL("Cornell"),
    MUSIC("Notenpapier"),
    TODO("To-do"),
    DAILY("Tagesplaner"),
    WEEKLY("Wochenplaner"),
    MONTHLY("Monatsplaner"),
    STUDY("Lernzettel"),
    VOCAB("Vokabelblatt"),
    MATH("Mathepapier"),
    ISOMETRIC("Isometrisch"),
    CUSTOM("Eigene Vorlage");

    companion object {
        val builtIn = entries.filter { it != CUSTOM }
        fun of(i: Int) = entries.getOrElse(i) { LINED }
    }
}

/** Aussehen einer Seite. */
data class PageStyle(
    val template: Template = Template.LINED,
    val paperColor: Int = PAPER_COLORS[0],
    val lineColor: Int = LINE_COLORS[0],
    val spacing: Float = 34f,
    val margin: Float = 60f,
    /** Bild als eigene Vorlage (Dateiname im App-Speicher), nur bei [Template.CUSTOM]. */
    val customBg: String? = null,
)

val PAPER_COLORS = listOf(
    0xFFFFFEFB.toInt(), 0xFFFAF6EC.toInt(), 0xFFF3F6FA.toInt(), 0xFFF2F7F0.toInt(),
    0xFFFDF1F1.toInt(), 0xFF2A2B2F.toInt(), 0xFF1E2A22.toInt(),
)
val LINE_COLORS = listOf(
    0xFFCFDCEA.toInt(), 0xFFD9D4C7.toInt(), 0xFFC9D8C6.toInt(), 0xFFE7C9C9.toInt(),
    0xFFB9B9C9.toInt(), 0xFF4A4D55.toInt(),
)
