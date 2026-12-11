package de.inknote.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Eigene Werkzeug-Symbole (Linien-Stil, 24 × 24), damit Marker und Radierer auch so aussehen. */
object InkIcons {
    private fun icon(name: String, vararg paths: Pair<String, Float>): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for ((d, w) in paths) addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = w,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    /** Kugelschreiber: schlanker Stift mit Spitze. */
    val Pen: ImageVector by lazy {
        icon(
            "Pen",
            "M17.2 3.2 L20.8 6.8 L9.2 18.4 L4.2 19.8 L5.6 14.8 Z" to 1.7f,
            "M15 5.4 L18.6 9" to 1.7f,
            "M5.6 14.8 L9.2 18.4" to 1.7f,
        )
    }

    /** Textmarker: schräger Marker mit breiter Spitze und Strich darunter. */
    val Highlighter: ImageVector by lazy {
        icon(
            "Highlighter",
            "M14.4 3.6 L20.4 9.6 L12.8 17.2 L6.8 11.2 Z" to 1.7f,
            "M6.8 11.2 L4.6 16 L8 19.4 L12.8 17.2" to 1.7f,
            "M3.2 21.2 L11 21.2" to 2.6f,
        )
    }

    /** Radiergummi: schräger Block mit Banderole und Linie darunter. */
    val Eraser: ImageVector by lazy {
        icon(
            "Eraser",
            "M14.9 3.9 L20.1 9.1 Q21 10 20.1 10.9 L12.4 18.6 L7.6 18.6 L3.9 14.9 Q3 14 3.9 13.1 Z" to 1.7f,
            "M9.3 9.5 L14.5 14.7" to 1.7f,
            "M12.4 18.6 L20.5 18.6" to 1.7f,
        )
    }

    /** Lasso: Schlinge mit Seilende. */
    val Lasso: ImageVector by lazy {
        icon(
            "Lasso",
            "M12 4 C16.7 4 20.5 6.2 20.5 9 C20.5 11.8 16.7 14 12 14 C7.3 14 3.5 11.8 3.5 9 C3.5 6.2 7.3 4 12 4 Z" to 1.7f,
            "M7.4 13.2 C6.3 15.1 6.7 17.2 8.5 18.3 C9.8 19.1 10 20.4 9.1 21.2" to 1.7f,
        )
    }
}
