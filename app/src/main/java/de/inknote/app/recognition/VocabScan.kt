package de.inknote.app.recognition

import android.content.Context
import android.graphics.Rect
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * Vokabelseite aus einem Foto lesen und in Paare (Fremdwort → Deutsch) zerlegen.
 * Erkennt die zwei Spalten einer Vokabelliste, fasst Formen zusammen (z. B. „amicus, amici m.“ oder
 * „laudare, laudo, laudavi, laudatum“ über mehrere Zeilen) und entfernt doppelte Einträge.
 */
object VocabScan {
    data class Pair2(val front: String, val back: String)

    private class Piece(val text: String, val box: Rect)

    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun scan(context: Context, uri: Uri): List<Pair2> {
        val bmp = decode(context, uri) ?: run {
            val img = InputImage.fromFilePath(context, uri)
            return parse(client.process(img).await(), img.width, img.height)
        }
        // Foto kann quer liegen: alle Lagen probieren, die mit dem meisten lesbaren Text gewinnt
        var bestText: Text? = null; var bestScore = -1; var bestRot = 0
        for (rot in intArrayOf(0, 90, 270, 180)) {
            val t = runCatching { client.process(InputImage.fromBitmap(bmp, rot)).await() }.getOrNull() ?: continue
            val sc = score(t)
            if (sc > bestScore) { bestScore = sc; bestText = t; bestRot = rot }
            if (rot == 0 && sc > 400) break // steht schon richtig
            if (rot == 270 && bestScore > 400) break
        }
        val t = bestText ?: return emptyList()
        val w = if (bestRot == 90 || bestRot == 270) bmp.height else bmp.width
        val h = if (bestRot == 90 || bestRot == 270) bmp.width else bmp.height
        return parse(t, w, h)
    }

    /** Bild laden (Drehung laut EXIF berücksichtigt, höchstens ~3000 px). */
    private fun decode(context: Context, uri: Uri): android.graphics.Bitmap? = runCatching {
        val src = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val m = maxOf(info.size.width, info.size.height)
            if (m > 3000) { val k = 3000f / m; d.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt()) }
        }
    }.getOrNull()

    /** Wie gut ist die Erkennung? Buchstaben in waagrechten Zeilen zählen. */
    private fun score(t: Text): Int {
        var n = 0
        for (b in t.textBlocks) for (l in b.lines) {
            val bb = l.boundingBox ?: continue
            if (bb.width() >= bb.height() * 1.2f) n += l.text.count { it.isLetter() }
        }
        return n
    }

    private val vocabHeading = Regex("(lern)?wortschatz|vokabel|vocabulary|wörter|words", RegexOption.IGNORE_CASE)
    private val stopHeading = Regex("^\\W*(\\d+\\s*)?(aufgaben|aufgabe|übung|übungen|grammatik|exercise|exercises|text\\b|lektionstext)", RegexOption.IGNORE_CASE)

    fun parse(t: Text, imgWidth: Int, imgHeight: Int = Int.MAX_VALUE): List<Pair2> {
        // 0) Nur den Vokabelteil lesen: unter „Lernwortschatz/Wortschatz/Vokabeln“, bis zur nächsten Überschrift
        val allLines = t.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        val head = allLines.filter { vocabHeading.containsMatchIn(it.text) && it.text.length < 40 && !stopHeading.containsMatchIn(it.text) }
            .minByOrNull { it.boundingBox!!.top }?.boundingBox
        var top = Int.MIN_VALUE; var bottom = Int.MAX_VALUE; var left = Int.MIN_VALUE; var right = Int.MAX_VALUE
        if (head != null) {
            top = head.bottom - head.height() / 3
            left = head.left - imgWidth / 20
            // rechts daneben beginnt etwas anderes (z. B. „Aufgaben“ auf der anderen Seite)?
            allLines.filter { stopHeading.containsMatchIn(it.text) && it.boundingBox!!.left > head.left + imgWidth / 4 }
                .minOfOrNull { it.boundingBox!!.left }?.let { right = it - imgWidth / 60 }
            // darunter in derselben Spalte die nächste Überschrift
            allLines.filter {
                val b = it.boundingBox!!
                stopHeading.containsMatchIn(it.text) && b.top > head.bottom && b.left < head.left + imgWidth / 6 && b.right < right
            }.minOfOrNull { it.boundingBox!!.top }?.let { bottom = it - 2 }
        }
        val width = if (right != Int.MAX_VALUE) (right - maxOf(left, 0)) else imgWidth

        // 1) Zeilen sammeln; große Lücken innerhalb einer Zeile = Spaltenwechsel → aufteilen
        val pieces = ArrayList<Piece>()
        for (b in t.textBlocks) for (l in b.lines) {
            val lb = l.boundingBox ?: continue
            if (lb.centerY() < top || lb.centerY() > bottom || lb.left < left || lb.centerX() > right) continue
            val els = l.elements.filter { it.boundingBox != null }
            val h = lb.height().coerceAtLeast(1)
            var cur = StringBuilder(); var box: Rect? = null; var lastRight = -1
            for (e in els) {
                val eb = e.boundingBox!!
                if (lastRight >= 0 && eb.left - lastRight > h * 1.8f && box != null) {
                    pieces += Piece(cur.toString(), box); cur = StringBuilder(); box = null
                }
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(e.text)
                box = if (box == null) Rect(eb) else Rect(box).apply { union(eb) }
                lastRight = eb.right
            }
            if (box != null && cur.isNotBlank()) pieces += Piece(cur.toString(), box)
            else if (els.isEmpty()) pieces += Piece(l.text, lb)
        }
        // reine Zeilennummern („2“, „10“) links am Rand weglassen
        pieces.removeAll { it.text.trim().matches(Regex("\\d{1,3}")) }
        if (pieces.isEmpty()) return emptyList()

        // 2) Trenner in einer Zeile („amicus – Freund“, „house = Haus“) → direkt aufteilen
        val sepRegex = Regex("\\s+[–—=:-]\\s+|\\t")

        // 3) Spaltengrenze: größte Lücke zwischen den linken Kanten (mindestens 12 % der Breite)
        val lefts = pieces.map { it.box.left }.sorted()
        var split = -1; var best = 0
        for (i in 1 until lefts.size) {
            val gap = lefts[i] - lefts[i - 1]
            if (gap > best && gap > width * 0.12f) { best = gap; split = (lefts[i] + lefts[i - 1]) / 2 }
        }

        // 4) Zeilen bilden (gleiche Höhe = eine Zeile)
        val sorted = pieces.sortedBy { it.box.centerY() }
        val rows = ArrayList<MutableList<Piece>>()
        for (p in sorted) {
            val row = rows.lastOrNull()
            if (row != null) {
                val top = row.minOf { it.box.top }; val bottom = row.maxOf { it.box.bottom }
                val overlap = minOf(bottom, p.box.bottom) - maxOf(top, p.box.top)
                if (overlap > p.box.height() * 0.45f) { row += p; continue }
            }
            rows += mutableListOf(p)
        }

        // 5) Jede Zeile in links/rechts zerlegen
        val raw = ArrayList<Pair2>()
        for (row in rows) {
            val inLine = row.sortedBy { it.box.left }
            var left: String; var right: String
            if (split > 0) {
                left = inLine.filter { it.box.centerX() < split }.joinToString(" ") { it.text }
                right = inLine.filter { it.box.centerX() >= split }.joinToString(" ") { it.text }
            } else {
                val all = inLine.joinToString(" ") { it.text }
                val parts = all.split(sepRegex, limit = 2)
                left = parts[0]; right = parts.getOrElse(1) { "" }
            }
            if (right.isBlank() && sepRegex.containsMatchIn(left)) {
                val parts = left.split(sepRegex, limit = 2); left = parts[0]; right = parts[1]
            }
            left = clean(left); right = clean(right)
            if (left.isBlank() && right.isBlank()) continue
            raw += Pair2(left, right)
        }

        // 6) Fortsetzungszeilen zusammenführen (Formen untereinander, umbrochene Übersetzungen)
        val merged = ArrayList<Pair2>()
        for (p in raw) {
            val prev = merged.lastOrNull()
            when {
                prev != null && p.front.isBlank() -> merged[merged.size - 1] = prev.copy(back = join(prev.back, p.back))
                // Eintrag läuft weiter (Formen enden auf „,“ – z. B. „congredī, | kämpfen,“ → „congredior, | zusammenstoßen“)
                prev != null && (prev.front.trimEnd().endsWith(",") || prev.back.trimEnd().endsWith(",")) && isContinuation(p.front) ->
                    merged[merged.size - 1] = Pair2(join(prev.front, p.front), join(prev.back, p.back))
                prev != null && p.back.isBlank() && (belongsTo(prev.front, p.front) || isContinuation(p.front)) -> merged[merged.size - 1] = prev.copy(front = join(prev.front, p.front))
                prev != null && prev.back.isBlank() && belongsTo(prev.front, p.front) -> merged[merged.size - 1] = Pair2(join(prev.front, p.front), p.back)
                else -> merged += p
            }
        }

        // 7) Überschriften raus, Doppelte raus
        val seen = HashSet<String>()
        val out = merged.filter { it.front.isNotBlank() && !isHeading(it) }.filter { seen.add(norm(it.front)) }

        // 8) Steht Deutsch links? Dann tauschen (Vorderseite = Fremdsprache)
        val gl = out.sumOf { germanScore(it.front) }; val gr = out.sumOf { germanScore(it.back) }
        return if (gl > gr * 1.3 && gl > 2) out.map { Pair2(it.back, it.front) } else out
    }

    /** Zeile ohne eigene Übersetzung, die nach Fortsetzung aussieht (kleiner Anfang, Formen, Silbentrennung). */
    private fun isContinuation(s: String): Boolean {
        val f = s.trim().firstOrNull() ?: return false
        return f.isLowerCase() || f == '-' || f == '(' || f == ','
    }

    private fun clean(s: String) = s.trim()
        .replace(Regex("^(\\d{1,3}[.)]?\\s+|[•·▪►→⟶➔\\-–>+]+\\s*)"), "")
        .replace(Regex("\\s+"), " ")
        .trim(' ', ';', '|')

    private fun join(a: String, b: String) = when {
        a.isBlank() -> b
        b.isBlank() -> a
        a.endsWith("-") && b.firstOrNull()?.isLowerCase() == true -> a.dropLast(1) + b
        a.endsWith(";") -> "$a $b"
        // „congressus“ + „sum“ → „congressus sum“
        !a.endsWith(",") && b.length <= 5 && b.all { it.isLowerCase() } -> "$a $b"
        a.endsWith(",") || b.startsWith(",") -> "$a $b"
        else -> "$a, $b"
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "")

    /** Gehört die Zeile zum vorigen Wort? (Formen mit gleichem Anfang, Endungen „-i“, Genus „m./f./n.“) */
    private fun belongsTo(prev: String, next: String): Boolean {
        val n = next.trim()
        if (n.isEmpty()) return false
        if (n.startsWith("-") || n.startsWith(",") || n.startsWith("(")) return true
        if (Regex("^(m|f|n|m\\.|f\\.|n\\.|Gen\\.?|Akk\\.?|Dat\\.?|Abl\\.?|Pl\\.?|Sg\\.?)(\\s|$)").containsMatchIn(n)) return true
        val a = prev.split(Regex("[,\\s]+")).firstOrNull()?.lowercase() ?: return false
        val b = n.split(Regex("[,\\s]+")).firstOrNull()?.lowercase() ?: return false
        val k = minOf(3, a.length, b.length)
        return k >= 2 && a.take(k) == b.take(k) && n.first().isLowerCase()
    }

    private fun isHeading(p: Pair2): Boolean {
        val f = p.front.lowercase()
        return p.back.isBlank() && (f.startsWith("lektion") || f.startsWith("unit") || f.startsWith("vokabel") || f.startsWith("kapitel") || f.startsWith("seite") || f.startsWith("page"))
    }

    private val germanWords = setOf("der", "die", "das", "ein", "eine", "und", "sein", "haben", "werden", "nicht", "mit", "zu", "auf")

    private fun germanScore(s: String): Int {
        var n = 0
        if (s.any { it in "äöüßÄÖÜ" }) n += 2
        s.lowercase().split(Regex("[^\\p{L}]+")).forEach { if (it in germanWords) n++ }
        return n
    }
}
