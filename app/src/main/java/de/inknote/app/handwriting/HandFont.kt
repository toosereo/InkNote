package de.inknote.app.handwriting

import de.inknote.app.data.AppGraph
import de.inknote.app.model.Brush
import de.inknote.app.model.Ids
import de.inknote.app.model.InkItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Eigene Handschrift: Jeder Buchstabe wird bis zu 3-mal gezeichnet.
 * Beim Umwandeln von Text wird für jeden Buchstaben zufällig eine der Varianten gewählt.
 *
 * Koordinaten einer Variante: Einheit = Zellhöhe (1.0). Grundlinie bei [BASE].
 * Ein Strich ist ein FloatArray (x, y, Druck, x, y, Druck, …).
 */
object HandFont {
    const val VARIANTS = 3
    const val CAP = 0.20f
    const val XH = 0.42f
    const val BASE = 0.68f

    val CHARS: List<Char> = (
        "abcdefghijklmnopqrstuvwxyzäöüß" +
            "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÜ" +
            "0123456789" +
            ".,:;!?-+=()\"'/%&@€*#"
        ).toList()

    /** Verhältnis Zellhöhe : Linienabstand (Großbuchstaben füllen ca. 3/4 einer Heftzeile). */
    const val CELL_PER_LINE = 1.5625f

    data class Settings(
        val size: Float = 53f,       // Zellhöhe in Seiteneinheiten (frei, ohne Linien)
        val letter: Float = 0.06f,   // Buchstabenabstand (Anteil der Größe)
        val word: Float = 0.38f,     // Wortabstand
        val line: Float = 0.8f,      // Zeilenabstand (Vielfaches der Größe, frei)
        val jitter: Float = 0.35f,   // Natürliche Unruhe 0..1
        val thickness: Float = 2.6f, // Strichdicke (Seiteneinheiten)
        val snap: Boolean = true,    // auf die Linien der Seite schreiben
        val scale: Float = 1f,       // Größe relativ zur Heftlinie (bei snap)
        val every: Int = 1,          // jede / jede 2. Linie
        val zoom: Float = 1.6f,      // Vergrößerung beim Anlernen (1 = Originalgröße)
    )

    /** Liniert/kariert: Abstand und Lage der ersten Linie. null = Seite hat keine Linien. */
    fun ruling(style: de.inknote.app.model.PageStyle?): Pair<Float, Float>? {
        val sp = style?.spacing?.coerceIn(12f, 120f) ?: return null
        return when (style.template) {
            de.inknote.app.model.Template.LINED -> sp to 110f
            de.inknote.app.model.Template.CORNELL -> sp to 150f + sp
            de.inknote.app.model.Template.GRID, de.inknote.app.model.Template.MATH,
            de.inknote.app.model.Template.DOTTED -> sp to sp
            else -> null
        }
    }

    /** Zellhöhe und Zeilenvorschub für die gewählten Einstellungen. */
    fun metrics(s: Settings, rule: Pair<Float, Float>?): Pair<Float, Float> =
        if (s.snap && rule != null) {
            val l = rule.first
            (CELL_PER_LINE * l * s.scale) to (l * s.every.coerceIn(1, 3))
        } else s.size to (s.size * s.line)

    private val glyphs = HashMap<Char, Array<List<FloatArray>?>>()
    /** Steigt bei jeder Änderung an Buchstaben oder Einstellungen (für Zwischenspeicher). */
    @Volatile var version = 0; private set
    var settings = Settings(); private set
    private var loaded = false

    private val file get() = File(AppGraph.repo.root, "handfont.json")

    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        runCatching {
            val f = file
            if (!f.exists()) return
            val o = JSONObject(f.readText())
            o.optJSONObject("settings")?.let { s ->
                val d = Settings()
                settings = Settings(
                    s.optDouble("size", d.size.toDouble()).toFloat(), s.optDouble("letter", d.letter.toDouble()).toFloat(),
                    s.optDouble("word", d.word.toDouble()).toFloat(), s.optDouble("line", d.line.toDouble()).toFloat(),
                    s.optDouble("jitter", d.jitter.toDouble()).toFloat(), s.optDouble("thickness", d.thickness.toDouble()).toFloat(),
                    s.optBoolean("snap", d.snap), s.optDouble("scale", d.scale.toDouble()).toFloat(),
                    s.optInt("every", d.every), s.optDouble("zoom", d.zoom.toDouble()).toFloat(),
                )
            }
            val g = o.optJSONObject("glyphs") ?: return
            for (key in g.keys()) {
                val c = key.firstOrNull() ?: continue
                val vars = g.getJSONArray(key)
                val arr = arrayOfNulls<List<FloatArray>>(VARIANTS)
                for (v in 0 until minOf(VARIANTS, vars.length())) {
                    val strokes = vars.optJSONArray(v) ?: continue
                    val list = ArrayList<FloatArray>()
                    for (k in 0 until strokes.length()) {
                        val a = strokes.getJSONArray(k)
                        list += FloatArray(a.length()) { a.getDouble(it).toFloat() }
                    }
                    if (list.isNotEmpty()) arr[v] = list
                }
                glyphs[c] = arr
            }
        }
    }

    @Synchronized
    fun save() {
        runCatching {
            val g = JSONObject()
            for ((c, arr) in glyphs) {
                val vars = JSONArray()
                arr.forEach { strokes ->
                    val js = JSONArray()
                    strokes?.forEach { st -> js.put(JSONArray().apply { st.forEach { put((it * 10000).toInt() / 10000.0) } }) }
                    vars.put(js)
                }
                g.put(c.toString(), vars)
            }
            val s = settings
            val o = JSONObject()
                .put(
                    "settings",
                    JSONObject().put("size", s.size.toDouble()).put("letter", s.letter.toDouble()).put("word", s.word.toDouble())
                        .put("line", s.line.toDouble()).put("jitter", s.jitter.toDouble()).put("thickness", s.thickness.toDouble())
                        .put("snap", s.snap).put("scale", s.scale.toDouble()).put("every", s.every).put("zoom", s.zoom.toDouble()),
                )
                .put("glyphs", g)
            val tmp = File(file.path + ".tmp")
            tmp.writeText(o.toString())
            tmp.renameTo(file)
        }
    }

    /** Im Hintergrund speichern (nach jedem Strich, damit nichts verloren geht). */
    fun saveAsync() { AppGraph.ioScope.launch { save() } }

    @Synchronized fun variant(c: Char, v: Int): List<FloatArray>? { ensureLoaded(); return glyphs[c]?.getOrNull(v) }

    @Synchronized
    fun setVariant(c: Char, v: Int, strokes: List<FloatArray>?) {
        ensureLoaded()
        val arr = glyphs.getOrPut(c) { arrayOfNulls(VARIANTS) }
        arr[v] = strokes?.takeIf { it.isNotEmpty() }
        version++
    }

    @Synchronized fun count(c: Char): Int { ensureLoaded(); return glyphs[c]?.count { it != null } ?: 0 }

    fun doneChars(): Int = CHARS.count { count(it) > 0 }

    fun updateSettings(s: Settings) { if (s != settings) { settings = s; version++ }; save() }

    /** Ergebnis: fertige Striche + Zeichen, die noch nicht gezeichnet wurden. */
    class Result(val items: List<InkItem>, val missing: Set<Char>, val height: Float, val endX: Float = 0f, val endBaseline: Float = 0f)

    /**
     * Wandelt Text in Handschrift-Striche um.
     * [unit] = Zellhöhe, [step] = Abstand der Grundlinien, [firstBaseline] = Grundlinie der ersten Zeile.
     */
    fun layout(
        text: String, s: Settings, unit: Float, step: Float, brush: Brush, color: Int, opacity: Float,
        startX: Float, firstBaseline: Float, maxWidth: Float, seed: Int = Random.nextInt(),
    ): Result {
        ensureLoaded()
        val rnd = Random(seed)
        val group = Ids.next()
        val out = ArrayList<InkItem>()
        val missing = LinkedHashSet<Char>()
        var baseline = firstBaseline
        val usable = maxWidth.coerceAtLeast(unit * 2)

        class G(val strokes: List<FloatArray>?, val minX: Float, val w: Float)
        fun pick(c: Char): G {
            val arr = synchronized(this) { glyphs[c] ?: glyphs[c.lowercaseChar()] }?.filterNotNull()
            if (arr.isNullOrEmpty()) { missing += c; return G(null, 0f, 0.4f) }
            val st = arr[rnd.nextInt(arr.size)]
            var a = Float.MAX_VALUE; var b = -Float.MAX_VALUE
            st.forEach { p -> var i = 0; while (i < p.size) { a = minOf(a, p[i]); b = maxOf(b, p[i]); i += 3 } }
            return G(st, a, (b - a).coerceAtLeast(0.05f))
        }

        var lines = 0
        var endX = startX; var endBase = firstBaseline
        for (para in text.split('\n')) {
            var x = startX
            val words = para.split(' ')
            for ((wi, word) in words.withIndex()) {
                val gs = word.map { pick(it) }
                val ww = gs.sumOf { ((it.w + s.letter) * unit).toDouble() }.toFloat()
                if (x > startX && x + ww > startX + usable) { x = startX; baseline += step; lines++ }
                for (g in gs) {
                    val st = g.strokes
                    if (st != null) {
                        val j = s.jitter
                        val sc = 1f + (rnd.nextFloat() - 0.5f) * 0.10f * j
                        val baseY = baseline + (rnd.nextFloat() - 0.5f) * 0.05f * j * unit
                        for (p in st) {
                            val n = p.size / 3
                            if (n == 0) continue
                            val pts = FloatArray(n * InkItem.STRIDE)
                            for (i in 0 until n) {
                                pts[i * InkItem.STRIDE] = x + (p[i * 3] - g.minX) * unit * sc
                                pts[i * InkItem.STRIDE + 1] = baseY + (p[i * 3 + 1] - BASE) * unit * sc
                                pts[i * InkItem.STRIDE + 2] = p[i * 3 + 2]
                                pts[i * InkItem.STRIDE + 3] = 0f
                            }
                            out += InkItem(Ids.next(), group, false, brush, color, s.thickness, opacity, pts, n)
                        }
                    }
                    x += (g.w + s.letter) * unit
                }
                if (wi < words.size - 1) x += s.word * unit
            }
            endX = x; endBase = baseline
            baseline += step; lines++
        }
        return Result(out, missing, lines * step, endX, endBase)
    }
}
