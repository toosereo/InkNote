package de.inknote.app.handwriting

import de.inknote.app.model.Brush
import de.inknote.app.model.Ids
import de.inknote.app.model.InkItem
import de.inknote.app.model.TextItem

/**
 * Textfeld in der eigenen Handschrift (TextItem mit font = Fonts.HAND).
 * Bleibt Text (jederzeit wieder bearbeitbar, Rücktaste geht), wird aber als Handschrift gezeichnet.
 * Geometrie: erste Grundlinie = y + 0,93 × Größe (wie normale Schrift), Zeilenabstand 1,214 × Größe
 * (bei Größe 28 genau eine Heftlinie). Strichdicke steckt in `bg` (× 1000), weil Handschrift keinen Hintergrund hat.
 */
object HandText {
    const val UNIT = 1.9f
    const val BASE_OFF = 0.93f
    const val STEP = 1.214f

    fun thickness(t: TextItem): Float = if (t.bg > 0) t.bg / 1000f else HandFont.settings.thickness
    fun encodeThickness(v: Float): Int = (v * 1000).toInt().coerceAtLeast(1)

    private val cache = object : LinkedHashMap<Any, HandFont.Result>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, HandFont.Result>?) = size > 96
    }

    @Synchronized
    fun layout(t: TextItem): HandFont.Result {
        val key = listOf(t.id, t.text, t.x, t.y, t.w, t.size, t.color, t.bg, HandFont.version)
        cache[key]?.let { return it }
        val unit = t.size * UNIT
        val s = HandFont.settings.copy(thickness = thickness(t))
        val r = HandFont.layout(
            t.text, s, unit, t.size * STEP, Brush.BALLPOINT, t.color, 1f,
            t.x, t.y + t.size * BASE_OFF, t.w.coerceAtLeast(unit * 2), t.id.toInt(),
        )
        cache[key] = r
        return r
    }

    fun height(t: TextItem): Float = (layout(t).endBaseline - t.y + t.size * UNIT * 0.4f).coerceAtLeast(t.size * 1.3f)

    /** Echte Stiftstriche (z. B. zum Wegradieren einzelner Buchstaben). */
    fun toInk(t: TextItem): List<InkItem> {
        val g = Ids.next()
        return layout(t).items.map { InkItem(Ids.next(), g, false, it.brush, it.color, it.width, it.opacity, it.pts, it.n) }
    }
}
