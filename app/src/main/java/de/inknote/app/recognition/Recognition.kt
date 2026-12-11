package de.inknote.app.recognition

import android.graphics.BitmapFactory
import android.graphics.RectF
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.digitalink.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.Ink
import com.google.mlkit.vision.digitalink.RecognitionContext
import com.google.mlkit.vision.digitalink.WritingArea
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import de.inknote.app.data.AppGraph
import de.inknote.app.model.Brush
import de.inknote.app.model.InkItem
import kotlinx.coroutines.tasks.await
import java.io.File

/**
 * Handschrifterkennung mit ML Kit Digital Ink – läuft auf dem Gerät.
 * Das Sprachmodell (ca. 20 MB) wird einmalig von Google geladen, danach geht alles offline.
 */
object Handwriting {
    val languages = listOf("de-DE" to "Deutsch", "en-US" to "Englisch", "fr-FR" to "Französisch", "es-ES" to "Spanisch", "it-IT" to "Italienisch", "tr-TR" to "Türkisch")

    private var recognizer: DigitalInkRecognizer? = null
    private var recognizerLang: String? = null

    private fun model(lang: String): DigitalInkRecognitionModel? {
        val id = runCatching { DigitalInkRecognitionModelIdentifier.fromLanguageTag(lang) }.getOrNull() ?: return null
        return DigitalInkRecognitionModel.builder(id).build()
    }

    suspend fun isReady(lang: String): Boolean {
        val m = model(lang) ?: return false
        return runCatching { RemoteModelManager.getInstance().isModelDownloaded(m).await() }.getOrDefault(false)
    }

    /** Lädt das Sprachmodell herunter (braucht einmalig Internet). */
    suspend fun download(lang: String): Boolean {
        val m = model(lang) ?: return false
        return runCatching { RemoteModelManager.getInstance().download(m, DownloadConditions.Builder().build()).await(); true }.getOrDefault(false)
    }

    private fun client(lang: String): DigitalInkRecognizer? {
        if (recognizer != null && recognizerLang == lang) return recognizer
        val m = model(lang) ?: return null
        recognizer?.close()
        recognizer = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(m).build())
        recognizerLang = lang
        return recognizer
    }

    /** Teilt Striche in Zeilen auf (nach senkrechter Überlappung). */
    fun lines(strokes: List<InkItem>): List<List<InkItem>> {
        val sorted = strokes.filter { it.brush != Brush.HIGHLIGHTER && it.n > 0 }.sortedBy { it.bounds().centerY() }
        val lines = ArrayList<Pair<RectF, ArrayList<InkItem>>>()
        for (s in sorted) {
            val b = s.bounds()
            val line = lines.firstOrNull { (r, _) ->
                val overlap = minOf(r.bottom, b.bottom) - maxOf(r.top, b.top)
                overlap > minOf(r.height(), b.height()) * 0.35f
            }
            if (line != null) { line.first.union(b); line.second.add(s) } else lines.add(RectF(b) to arrayListOf(s))
        }
        return lines.sortedBy { it.first.top }.map { (_, l) -> l.sortedBy { it.bounds().left } }
    }

    /** Erkennt den Text einer Menge von Strichen. null = Modell fehlt oder Fehler. */
    suspend fun recognize(strokes: List<InkItem>, lang: String): String? {
        if (!isReady(lang)) return null
        val r = client(lang) ?: return null
        val out = StringBuilder()
        var pre = ""
        for (line in lines(strokes)) {
            val ink = Ink.builder()
            var t = 0L
            val box = RectF(line[0].bounds())
            for (s in line) {
                box.union(s.bounds())
                val sb = Ink.Stroke.builder()
                for (i in 0 until s.n) { sb.addPoint(Ink.Point.create(s.pts[i * 4], s.pts[i * 4 + 1], t)); t += 10 }
                ink.addStroke(sb.build())
                t += 200
            }
            val ctx = RecognitionContext.builder().setPreContext(pre).setWritingArea(WritingArea(box.width().coerceAtLeast(1f), box.height().coerceAtLeast(1f))).build()
            val text = runCatching { r.recognize(ink.build(), ctx).await().candidates.firstOrNull()?.text }.getOrNull() ?: continue
            if (out.isNotEmpty()) out.append('\n')
            out.append(text)
            pre = text.takeLast(20)
        }
        return out.toString()
    }
}

/** Texterkennung in Bildern (lateinische Schrift, Modell ist in der App enthalten – komplett offline). */
object ImageOcr {
    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val dir by lazy { File(AppGraph.repo.root, "ocr").apply { mkdirs() } }

    suspend fun textOf(imageFile: String): String {
        val cache = File(dir, "$imageFile.txt")
        if (cache.exists()) return cache.readText()
        val f = File(AppGraph.repo.imagesDir, imageFile)
        val bmp = BitmapFactory.decodeFile(f.path) ?: return ""
        val text = runCatching { client.process(InputImage.fromBitmap(bmp, 0)).await().text }.getOrDefault("")
        cache.writeText(text)
        return text
    }
}
