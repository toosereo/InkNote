@file:OptIn(ExperimentalMaterial3Api::class)

package de.inknote.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import de.inknote.app.AppHooks
import de.inknote.app.MainActivity
import de.inknote.app.data.AppGraph
import de.inknote.app.data.DocKind
import de.inknote.app.export.PdfExport
import de.inknote.app.export.PdfImport
import de.inknote.app.ink.InkCanvasView
import de.inknote.app.model.Ids
import de.inknote.app.model.ImageItem
import de.inknote.app.model.PAGE_H
import de.inknote.app.model.PAGE_W
import de.inknote.app.model.PageStyle
import de.inknote.app.model.Template
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportRequest(val docId: String, val pageId: String?)

/** Ausbaustufe 2: PDF-Import/Export, Teilen, Drucken, Bilder & Kamera. */
object Stage2 {
    var exportRequest by mutableStateOf<ExportRequest?>(null)
    private var pendingFolder: String? = null
    private var appendDoc: String? = null
    private var cameraView: InkCanvasView? = null
    private var cameraUri: Uri? = null
    private lateinit var pdfPicker: ActivityResultLauncher<Array<String>>
    private lateinit var appendPicker: ActivityResultLauncher<Array<String>>
    private lateinit var imagePicker: ActivityResultLauncher<PickVisualMediaRequest>
    private lateinit var camera: ActivityResultLauncher<Uri>

    fun install() {
        AppHooks.onStart += { a -> register(a) }
        AppHooks.onIntent += { a, i -> handleIntent(a, i) }
        AppHooks.overlays += { ExportOverlay() }
        LibraryHooks.importPdf = { folder -> pendingFolder = folder; pdfPicker.launch(arrayOf("application/pdf")) }
        LibraryHooks.importImage = { folder -> pendingFolder = folder; imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        LibraryHooks.exportDoc = { d -> exportRequest = ExportRequest(d.id, null) }
        EditorHooks.menuEntries += { ctx, close ->
            DropdownMenuItem(text = { Text("Exportieren / Teilen / Drucken …") }, onClick = {
                close(); ctx.save(); exportRequest = ExportRequest(ctx.docId, ctx.page?.id)
            })
            DropdownMenuItem(text = { Text("PDF-Seiten anhängen …") }, onClick = {
                close(); ctx.save(); appendDoc = ctx.docId; appendPicker.launch(arrayOf("application/pdf"))
            })
            DropdownMenuItem(text = { Text("Foto aufnehmen") }, onClick = { close(); takePhoto(ctx.view) })
        }
    }

    private fun register(a: MainActivity) {
        pdfPicker = a.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importPdf(a, uri, pendingFolder)
        }
        appendPicker = a.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val doc = appendDoc
            if (uri != null && doc != null) a.lifecycleScope.launch {
                try {
                    val n = withContext(AppGraph.io) { PdfImport.appendTo(a, uri, doc) }
                    Toast.makeText(a, "$n Seiten angehängt", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(a, e.message ?: "PDF konnte nicht gelesen werden.", Toast.LENGTH_LONG).show()
                }
            }
        }
        imagePicker = a.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) importImageAsDoc(a, uri, pendingFolder)
        }
        camera = a.registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val v = cameraView; val u = cameraUri
            if (ok && v != null && u != null) a.lifecycleScope.launch { insertImage(a, u, v) }
        }
    }

    private fun takePhoto(view: InkCanvasView) {
        val ctx = view.context
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "foto_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(ctx, "de.inknote.app.files", f)
        cameraView = view; cameraUri = uri
        try { camera.launch(uri) } catch (e: Exception) {
            Toast.makeText(ctx, "Keine Kamera-App gefunden.", Toast.LENGTH_LONG).show()
        }
    }

    private fun importPdf(a: MainActivity, uri: Uri, folder: String?) {
        a.lifecycleScope.launch {
            try {
                val d = withContext(AppGraph.io) { PdfImport.importAsDoc(a, uri, folder) }
                AppHooks.pendingOpen = d.id to 0
            } catch (e: Exception) {
                Toast.makeText(a, e.message ?: "PDF konnte nicht importiert werden.", Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Bild als neues Notizbuch: eine Seite mit dem Bild, darauf kann man schreiben. */
    private fun importImageAsDoc(a: MainActivity, uri: Uri, folder: String?) {
        a.lifecycleScope.launch {
            val res = withContext(AppGraph.io) { importImageFile(a, uri) }
            if (res == null) { Toast.makeText(a, "Bild konnte nicht geladen werden.", Toast.LENGTH_LONG).show(); return@launch }
            val (name, w, h) = res
            val repo = AppGraph.repo
            val landscape = w > h
            val stamp = SimpleDateFormat("d. MMM, HH:mm", Locale.GERMANY).format(Date())
            val doc = repo.createNotebook("Bild $stamp", folder, 4, COVER_COLORS[2], null, PageStyle(Template.BLANK), landscape, DocKind.NOTEBOOK)
            val page = repo.dao.pages(doc.id).first()
            val pw = if (landscape) PAGE_H else PAGE_W
            val ph = if (landscape) PAGE_W else PAGE_H
            val scale = minOf((pw - 80f) / w, (ph - 80f) / h)
            val iw = w * scale; val ih = h * scale
            val item = ImageItem(Ids.next(), x = (pw - iw) / 2f, y = (ph - ih) / 2f, w = iw, h = ih, file = name)
            withContext(AppGraph.io) { repo.saveItems(doc.id, page.id, listOf(item)) }
            AppHooks.pendingOpen = doc.id to 0
        }
    }

    private fun handleIntent(a: MainActivity, intent: Intent) {
        val found: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            else -> null
        }
        val uri: Uri = found ?: return
        val type = intent.type ?: a.contentResolver.getType(uri) ?: ""
        intent.action = Intent.ACTION_MAIN
        if (type.startsWith("image/")) importImageAsDoc(a, uri, null) else importPdf(a, uri, null)
    }

    // ------------------------------------------------------------------ Export-Dialog

    @Composable
    private fun ExportOverlay() {
        val req = exportRequest ?: return
        val ctx = LocalContext.current
        val scope = rememberCoroutineScope()
        var onlyPage by remember(req) { mutableStateOf(false) }
        var annotations by remember(req) { mutableStateOf(true) }
        var busy by remember(req) { mutableStateOf(false) }

        fun run(action: (File, String) -> Unit) {
            busy = true
            scope.launch {
                try {
                    val repo = AppGraph.repo
                    val doc = repo.dao.doc(req.docId) ?: return@launch
                    val all = repo.dao.pages(req.docId)
                    val pages = if (onlyPage && req.pageId != null) all.filter { it.id == req.pageId } else all
                    val file = withContext(AppGraph.io) { PdfExport.export(ctx, doc, pages, annotations) }
                    action(file, doc.title)
                    exportRequest = null
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Export fehlgeschlagen: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    busy = false
                }
            }
        }

        AlertDialog(
            onDismissRequest = { if (!busy) exportRequest = null },
            title = { Text("Exportieren") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (req.pageId != null) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(!onlyPage, { onlyPage = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Ganzes Dokument") }
                        SegmentedButton(onlyPage, { onlyPage = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Nur diese Seite") }
                    }
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(annotations, { annotations = true }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Mit Anmerkungen") }
                        SegmentedButton(!annotations, { annotations = false }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Ohne") }
                    }
                    Text("Original-PDFs bleiben unverändert; Handschrift wird als Vektor-Ebene darübergelegt.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    if (busy) Row { CircularProgressIndicator(Modifier.padding(4.dp)); Text("PDF wird erstellt …", Modifier.padding(12.dp)) }
                    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            run { f, _ ->
                                val uri = FileProvider.getUriForFile(ctx, "de.inknote.app.files", f)
                                val share = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                ctx.startActivity(Intent.createChooser(share, "PDF teilen"))
                            }
                        }) { Text("Teilen") }
                        OutlinedButton(onClick = {
                            run { f, _ -> PdfExport.saveToDownloads(ctx, f); Toast.makeText(ctx, "Gespeichert in Download/InkNote", Toast.LENGTH_LONG).show() }
                        }) { Text("In Downloads") }
                        OutlinedButton(onClick = { run { f, t -> PdfExport.print(ctx, f, t) } }) { Text("Drucken") }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { exportRequest = null }, enabled = !busy) { Text("Schließen") } },
        )
    }
}
