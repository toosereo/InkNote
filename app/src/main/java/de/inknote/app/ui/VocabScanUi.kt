package de.inknote.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import de.inknote.app.data.AppGraph
import de.inknote.app.data.Card
import de.inknote.app.data.newId
import de.inknote.app.recognition.VocabScan
import kotlinx.coroutines.launch
import java.io.File

/** Eine erkannte Vokabel in der Vorschau (änderbar, abwählbar). */
private class Row2(front: String, back: String, on: Boolean) {
    var front by mutableStateOf(front)
    var back by mutableStateOf(back)
    var on by mutableStateOf(on)
}

/**
 * Vokabelseite fotografieren (oder aus der Galerie) → Karten.
 * Zeigt kurz die erkannten Paare; ein Tipp auf „Hinzufügen“ legt alle Karten im Stapel an.
 */
@Composable
fun VocabScanDialog(deckId: String, existingFronts: Set<String>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val rows = remember { mutableStateListOf<Row2>() }
    var cardType by remember { mutableStateOf(0) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    fun run(uri: Uri) {
        busy = true; error = null
        scope.launch {
            val res = runCatching { VocabScan.scan(context, uri) }
            busy = false
            res.onSuccess { list ->
                rows.clear()
                val norm = { s: String -> s.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "") }
                list.forEach { p -> rows += Row2(p.front, p.back, p.back.isNotBlank() && norm(p.front) !in existingFronts) }
                if (list.isEmpty()) error = "Keine Vokabeln erkannt. Fotografiere die Seite gerade von oben und mit gutem Licht."
            }.onFailure { error = "Texterkennung fehlgeschlagen: ${it.message}" }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) photoUri?.let { run(it) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) run(uri) }
    fun takePhoto() {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "vokabeln_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "de.inknote.app.files", f)
        photoUri = uri
        runCatching { camera.launch(uri) }.onFailure { error = "Keine Kamera-App gefunden." }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(20.dp).width(760.dp).heightIn(max = 860.dp).palmSafe().glass(RoundedCornerShape(30.dp), 16).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Vokabeln scannen", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Fotografiere eine Vokabelseite (Latein, Englisch, …). InkNote erkennt die zwei Spalten, fasst Formen wie " +
                    "„amicus, amici m.“ zusammen und lässt doppelte Vokabeln weg. Vorderseite = Fremdsprache, Rückseite = Deutsch.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { takePhoto() }, enabled = !busy) { Icon(Icons.Filled.CameraAlt, null); Spacer(Modifier.width(8.dp)); Text("Foto aufnehmen") }
                OutlinedButton(onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) {
                    Icon(Icons.Filled.Photo, null); Spacer(Modifier.width(8.dp)); Text("Aus der Galerie")
                }
            }
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp); Spacer(Modifier.width(10.dp)); Text("Seite wird gelesen …")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }

            if (rows.isNotEmpty()) {
                val chosen = rows.count { it.on && it.front.isNotBlank() }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${rows.size} erkannt · $chosen ausgewählt", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { rows.forEach { r -> val f = r.front; r.front = r.back; r.back = f } }) {
                        Icon(Icons.Filled.SwapHoriz, null); Spacer(Modifier.width(4.dp)); Text("Seiten tauschen")
                    }
                    Pill("Umdrehen", cardType == 0) { cardType = 0 }
                    Spacer(Modifier.width(6.dp))
                    Pill("Eintippen", cardType == 2) { cardType = 2 }
                }
                LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(rows) { _, r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(r.on, { r.on = it })
                            OutlinedTextField(
                                r.front, { r.front = it }, singleLine = true, shape = RoundedCornerShape(12.dp),
                                textStyle = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                            )
                            Text("→", modifier = Modifier.padding(horizontal = 8.dp))
                            OutlinedTextField(
                                r.back, { r.back = it }, singleLine = true, shape = RoundedCornerShape(12.dp),
                                textStyle = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                                placeholder = { Text("Übersetzung fehlt") },
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Schließen") }
                if (rows.isNotEmpty()) {
                    val chosen = rows.filter { it.on && it.front.isNotBlank() }
                    Button(enabled = chosen.isNotEmpty(), onClick = {
                        val now = System.currentTimeMillis()
                        val cards = chosen.mapIndexed { i, r -> Card(newId(), deckId, cardType, r.front.trim(), r.back.trim(), created = now + i) }
                        scope.launch { AppGraph.repo.dao.upsertCards(cards); onDismiss() }
                    }) { Text("${chosen.size} Karten hinzufügen") }
                }
            }
        }
    }
}
