@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package de.inknote.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import de.inknote.app.AppHooks
import de.inknote.app.audio.AudioNotes
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AppSettings
import de.inknote.app.data.Backup
import de.inknote.app.data.Card
import de.inknote.app.data.Doc
import de.inknote.app.ink.Fonts
import de.inknote.app.model.Brush
import de.inknote.app.model.Ids
import de.inknote.app.model.ImageItem
import de.inknote.app.model.InkItem
import de.inknote.app.model.PageItem
import de.inknote.app.model.TextItem
import de.inknote.app.recognition.Handwriting
import de.inknote.app.recognition.ImageOcr
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Ausbaustufe 3: Erkennung, Suche, Lernen, Audio, Sperre, Sicherung, Schriften. */
object Stage3 {
    var coverOnOpen = false
    var coverActive by mutableStateOf(false)
    var audioPanel by mutableStateOf(false)
    var lockRequest by mutableStateOf<Doc?>(null)
    val unlocked = HashSet<String>()
    private val indexJobs = HashMap<String, Job>()

    fun hash(pin: String): String =
        MessageDigest.getInstance("SHA-256").digest(("inknote:" + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun install() {
        AppHooks.learn = { open -> LearnScreen(open) }
        AppHooks.onStart += { a -> a.lifecycleScope.launch(AppGraph.io) { runCatching { Backup.autoIfDue(a) } } }
        AppHooks.docGate = { docId, cancel, content -> DocGate(docId, cancel, content) }
        AppHooks.overlays += { LockRequestOverlay() }
        LibraryHooks.toggleLock = { d -> lockRequest = d }

        EditorHooks.selectionActions += ("In Text umwandeln" to { items -> convertToText(items) })
        EditorHooks.onPageSaved = { docId, pageId, items -> scheduleIndex(docId, pageId, items) }
        EditorHooks.menuEntries += { ctx, close ->
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Seite als Lernmaterial") }, onClick = {
                close()
                val p = ctx.page ?: return@DropdownMenuItem
                AppGraph.ioScope.launch {
                    AppGraph.repo.dao.upsertCard(Card("page_" + p.id, PAGES_DECK, 3, ctx.docId, p.id, created = System.currentTimeMillis()))
                }
                Toast.makeText(ctx.view.context, "Unter Lernen → Lernmaterial gespeichert", Toast.LENGTH_SHORT).show()
            })
            DropdownMenuItem(text = { Text(if (coverActive) "Lernmodus beenden" else "Lernmodus: Textmarker abdecken") }, onClick = { close(); coverActive = !coverActive })
            DropdownMenuItem(text = { Text("Audio-Aufnahmen") }, onClick = { close(); audioPanel = true })
            DropdownMenuItem(text = { Text("Handschrift der Seite als Text …") }, onClick = {
                close()
                val view = ctx.view
                val ink = view.currentItems().filterIsInstance<InkItem>()
                (view.context as? FragmentActivity)?.lifecycleScope?.launch {
                    val lang = AppGraph.settings.current().inkLang
                    val text = Handwriting.recognize(ink, lang)
                    if (text == null) Toast.makeText(view.context, "Bitte zuerst in den Einstellungen das Sprachpaket für die Handschrift laden.", Toast.LENGTH_LONG).show()
                    else recognizedText = text
                }
            })
        }
        EditorHooks.overlays += { ctx -> CoverOverlay(ctx); AudioPanel(ctx); RecognizedOverlay(ctx) }

        SettingsHooks.sections += { s -> HandwritingSettings(s) }
        SettingsHooks.sections += { s -> SecuritySettings(s) }
        SettingsHooks.sections += { s -> BackupSettings(s) }
        SettingsHooks.sections += { _ -> FontSettings() }
    }

    // ------------------------------------------------------------------ Handschrift → Text

    private suspend fun convertToText(items: List<PageItem>): List<PageItem>? {
        val ink = items.filterIsInstance<InkItem>().filter { it.brush != Brush.HIGHLIGHTER }
        if (ink.isEmpty()) return null
        val lang = AppGraph.settings.current().inkLang
        val text = Handwriting.recognize(ink, lang)
        if (text == null) {
            Toast.makeText(AppGraph.repo.context, "Bitte zuerst in den Einstellungen das Sprachpaket für die Handschrift laden.", Toast.LENGTH_LONG).show()
            return items
        }
        if (text.isBlank()) return items
        val b = ink[0].bounds(); ink.forEach { b.union(it.bounds()) }
        val lines = Handwriting.lines(ink).size.coerceAtLeast(1)
        val size = (b.height() / lines * 0.6f).coerceIn(16f, 90f)
        val t = TextItem(Ids.next(), x = b.left, y = b.top, w = b.width().coerceAtLeast(200f), h = b.height(), text = text, size = size, color = ink[0].color)
        return items.filter { it !is InkItem || it.brush == Brush.HIGHLIGHTER } + t
    }

    var recognizedText by mutableStateOf<String?>(null)

    @Composable
    private fun RecognizedOverlay(ctx: EditorContext) {
        val text = recognizedText ?: return
        var t by remember(text) { mutableStateOf(text) }
        AlertDialog(
            onDismissRequest = { recognizedText = null },
            title = { Text("Erkannter Text") },
            text = { OutlinedTextField(t, { t = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp)) },
            confirmButton = {
                TextButton(onClick = {
                    recognizedText = null
                    val (cx, cy) = ctx.view.visibleCenter()
                    ctx.view.addItems(listOf(TextItem(Ids.next(), x = cx - 250f, y = cy, w = 500f, h = 60f, text = t)), true)
                }) { Text("Als Textfeld einfügen") }
            },
            dismissButton = {
                Row {
                    val c = LocalContext.current
                    TextButton(onClick = {
                        val cm = c.getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("InkNote", t))
                        recognizedText = null
                    }) { Text("Kopieren") }
                    TextButton(onClick = { recognizedText = null }) { Text("Schließen") }
                }
            },
        )
    }

    // ------------------------------------------------------------------ Suchindex (Handschrift + Bilder)

    private fun scheduleIndex(docId: String, pageId: String, items: List<PageItem>) {
        indexJobs[pageId]?.cancel()
        indexJobs[pageId] = AppGraph.ioScope.launch {
            delay(2500)
            val s = AppGraph.settings.current()
            if (s.autoRecognize) {
                val ink = items.filterIsInstance<InkItem>().filter { it.brush != Brush.HIGHLIGHTER }.take(3000)
                if (ink.isEmpty()) AppGraph.repo.setSearchText(docId, pageId, 1, "")
                else Handwriting.recognize(ink, s.inkLang)?.let { AppGraph.repo.setSearchText(docId, pageId, 1, it) }
            }
            val imgs = items.filterIsInstance<ImageItem>()
            val parts = ArrayList<String>()
            for (img in imgs) parts += runCatching { ImageOcr.textOf(img.file) }.getOrDefault("")
            val ocr = parts.joinToString("\n").trim()
            AppGraph.repo.setSearchText(docId, pageId, 3, ocr)
            indexJobs.remove(pageId)
        }
    }

    // ------------------------------------------------------------------ Lernmodus

    @Composable
    private fun CoverOverlay(ctx: EditorContext) {
        androidx.compose.runtime.DisposableEffect(ctx.docId) { onDispose { coverActive = false } }
        LaunchedEffect(Unit) { if (coverOnOpen) { coverOnOpen = false; coverActive = true } }
        LaunchedEffect(coverActive) { ctx.view.coverMode = coverActive }
        if (!coverActive) return
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 4.dp, modifier = Modifier.padding(12.dp)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Lernmodus: Tippe auf verdeckte Stellen, um sie aufzudecken.", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { ctx.view.revealAll(true) }) { Text("Alle zeigen") }
                    TextButton(onClick = { ctx.view.revealAll(false) }) { Text("Alle verdecken") }
                    TextButton(onClick = { coverActive = false }) { Text("Beenden") }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Audio

    @Composable
    private fun AudioPanel(ctx: EditorContext) {
        if (!audioPanel) return
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val clips by AppGraph.repo.dao.audioFlow(ctx.docId).collectAsState(emptyList())
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(AudioNotes.recordingSince) { while (AudioNotes.recordingSince > 0) { now = System.currentTimeMillis(); delay(500) } }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) { if (!AudioNotes.start(context, ctx.docId, ctx.page?.id)) Toast.makeText(context, "Aufnahme nicht möglich.", Toast.LENGTH_LONG).show() }
            else Toast.makeText(context, "Ohne Mikrofon-Erlaubnis keine Aufnahme.", Toast.LENGTH_LONG).show()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
            Surface(shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp, color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.navigationBarsPadding().padding(16.dp).widthIn(max = 420.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Audio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { audioPanel = false }) { Icon(Icons.Filled.Close, "Schließen") }
                    }
                    if (AudioNotes.recordingSince > 0) {
                        val sec = (now - AudioNotes.recordingSince) / 1000
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("● Aufnahme läuft  %d:%02d".format(sec / 60, sec % 60), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                            Button(onClick = { scope.launch { AudioNotes.stop() } }) { Icon(Icons.Filled.Stop, null); Text("Stopp") }
                        }
                    } else {
                        Button(onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                if (!AudioNotes.start(context, ctx.docId, ctx.page?.id)) Toast.makeText(context, "Aufnahme nicht möglich.", Toast.LENGTH_LONG).show()
                            } else permission.launch(Manifest.permission.RECORD_AUDIO)
                        }) { Icon(Icons.Filled.Mic, null); Spacer(Modifier.width(6.dp)); Text("Aufnahme starten") }
                    }
                    LazyColumn(Modifier.heightIn(max = 260.dp)) {
                        items(clips, key = { it.id }) { c ->
                            val pos = ctx.pages.indexOfFirst { it.id == c.pageId }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                IconButton(onClick = { if (AudioNotes.playingId == c.id) AudioNotes.stopPlayback() else AudioNotes.play(c) }) {
                                    Icon(if (AudioNotes.playingId == c.id) Icons.Filled.Stop else Icons.Filled.PlayArrow, "Abspielen")
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.bodyMedium)
                                    Text("%d:%02d".format(c.durationMs / 60000, (c.durationMs / 1000) % 60) + if (pos >= 0) " · Seite ${pos + 1}" else "",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (pos >= 0) TextButton(onClick = { ctx.goToPage(pos) }) { Text("Zur Seite") }
                                IconButton(onClick = { scope.launch { AudioNotes.delete(c) } }) { Icon(Icons.Filled.Delete, "Löschen") }
                            }
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Sperre

    @Composable
    private fun DocGate(docId: String, cancel: () -> Unit, content: @Composable () -> Unit) {
        val doc by AppGraph.repo.dao.docFlow(docId).collectAsState(null)
        val d = doc
        var open by remember(docId) { mutableStateOf(docId in unlocked) }
        if (d == null) return
        if (!d.locked || open) { content(); return }
        UnlockScreen(d.title, onCancel = cancel) { unlocked += docId; open = true }
    }

    @Composable
    private fun UnlockScreen(title: String, onCancel: () -> Unit, onOk: () -> Unit) {
        val settings by AppGraph.settings.flow.collectAsState(AppSettings())
        val context = LocalContext.current
        var pin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }
        androidx.activity.compose.BackHandler { onCancel() }
        fun bio() {
            val act = context as? FragmentActivity ?: return
            val prompt = BiometricPrompt(act, ContextCompat.getMainExecutor(context), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            })
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("„$title“ entsperren").setNegativeButtonText("Abbrechen")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK).build())
        }
        val bioOk = settings.biometric && BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        LaunchedEffect(bioOk) { if (bioOk) bio() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(32.dp).widthIn(max = 380.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Filled.Lock, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("„$title“ ist gesperrt", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8); error = false }, label = { Text("PIN") }, singleLine = true, isError = error,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    if (error) Text("Falsche PIN", color = MaterialTheme.colorScheme.error)
                    Button(onClick = { if (hash(pin) == settings.pinHash) onOk() else error = true }, modifier = Modifier.fillMaxWidth()) { Text("Entsperren") }
                    if (bioOk) OutlinedButton(onClick = { bio() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Fingerprint, null); Spacer(Modifier.width(6.dp)); Text("Fingerabdruck / Gesicht") }
                    TextButton(onClick = onCancel) { Text("Abbrechen") }
                }
            }
        }
    }

    @Composable
    private fun LockRequestOverlay() {
        val d = lockRequest ?: return
        val settings by AppGraph.settings.flow.collectAsState(AppSettings())
        val scope = rememberCoroutineScope()
        val ctx = LocalContext.current
        var pin by remember { mutableStateOf("") }
        var pin2 by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }
        val needsSetup = settings.pinHash.isEmpty()
        AlertDialog(
            onDismissRequest = { lockRequest = null },
            title = { Text(if (d.locked) "Sperre aufheben" else "„${d.title}“ sperren") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(when {
                        needsSetup -> "Lege eine PIN (4–8 Ziffern) fest. Sie gilt für alle gesperrten Dokumente."
                        d.locked -> "Gib deine PIN ein."
                        else -> "Das Dokument kann danach nur mit PIN oder Fingerabdruck geöffnet werden."
                    })
                    if (needsSetup || d.locked) OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    if (needsSetup) OutlinedTextField(pin2, { pin2 = it.filter(Char::isDigit).take(8) }, label = { Text("PIN wiederholen") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        needsSetup && (pin.length < 4 || pin != pin2) -> error = "Die PINs stimmen nicht überein oder sind zu kurz."
                        d.locked && hash(pin) != settings.pinHash -> error = "Falsche PIN"
                        else -> scope.launch {
                            if (needsSetup) AppGraph.settings.setPinHash(hash(pin))
                            AppGraph.repo.updateDoc(d.id) { it.copy(locked = !d.locked) }
                            if (d.locked) unlocked += d.id else unlocked -= d.id
                            Toast.makeText(ctx, if (d.locked) "Sperre aufgehoben" else "Gesperrt", Toast.LENGTH_SHORT).show()
                            lockRequest = null
                        }
                    }
                }) { Text(if (d.locked) "Entsperren" else "Sperren") }
            },
            dismissButton = { TextButton(onClick = { lockRequest = null }) { Text("Abbrechen") } },
        )
    }

    // ------------------------------------------------------------------ Einstellungen

    @Composable
    private fun HandwritingSettings(s: AppSettings) {
        val scope = rememberCoroutineScope()
        val ctx = LocalContext.current
        var busy by remember { mutableStateOf(false) }
        var tick by remember { mutableStateOf(0) }
        val ready = produceState<Boolean?>(null, s.inkLang, tick) { value = Handwriting.isReady(s.inkLang) }.value
        SettingsCard("Handschrifterkennung") {
            Text("Wandelt Handschrift in Text um und macht sie durchsuchbar. Läuft auf dem Gerät; das Sprachpaket (ca. 20 MB) wird einmalig von Google geladen.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                Handwriting.languages.forEach { (tag, name) -> FilterChip(s.inkLang == tag, { scope.launch { AppGraph.settings.setInkLang(tag) } }, { Text(name) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(when (ready) { null -> "Prüfe …"; true -> "Sprachpaket ist geladen ✓"; false -> "Sprachpaket fehlt" }, modifier = Modifier.weight(1f))
                if (busy) CircularProgressIndicator(Modifier.size(24.dp))
                else if (ready == false) Button(onClick = {
                    busy = true
                    scope.launch {
                        val ok = Handwriting.download(s.inkLang)
                        busy = false; tick++
                        Toast.makeText(ctx, if (ok) "Sprachpaket geladen" else "Laden fehlgeschlagen – Internet prüfen.", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Laden") }
            }
            SwitchRow("Handschrift automatisch durchsuchbar machen", null, s.autoRecognize) { scope.launch { AppGraph.settings.setAutoRecognize(it) } }
        }
    }

    @Composable
    private fun SecuritySettings(s: AppSettings) {
        val scope = rememberCoroutineScope()
        val ctx = LocalContext.current
        var setPin by remember { mutableStateOf(false) }
        SettingsCard("Sicherheit") {
            Text(if (s.pinHash.isEmpty()) "Keine PIN festgelegt. Dokumente sperrst du über ⋮ → Sperren." else "PIN ist festgelegt.", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                OutlinedButton(onClick = { setPin = true }) { Text(if (s.pinHash.isEmpty()) "PIN festlegen" else "PIN ändern") }
            }
            val canBio = BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
            if (canBio) SwitchRow("Mit Fingerabdruck/Gesicht entsperren", null, s.biometric) { scope.launch { AppGraph.settings.setBiometric(it) } }
        }
        if (setPin) {
            var a by remember { mutableStateOf("") }
            var b by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { setPin = false },
                title = { Text("Neue PIN") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(a, { a = it.filter(Char::isDigit).take(8) }, label = { Text("PIN (4–8 Ziffern)") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                        OutlinedTextField(b, { b = it.filter(Char::isDigit).take(8) }, label = { Text("Wiederholen") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    }
                },
                confirmButton = { TextButton(onClick = { scope.launch { AppGraph.settings.setPinHash(hash(a)) }; setPin = false }, enabled = a.length >= 4 && a == b) { Text("Speichern") } },
                dismissButton = { TextButton(onClick = { setPin = false }) { Text("Abbrechen") } },
            )
        }
    }

    @Composable
    private fun BackupSettings(s: AppSettings) {
        val scope = rememberCoroutineScope()
        val ctx = LocalContext.current
        var busy by remember { mutableStateOf(false) }
        var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
        SettingsCard("Sicherung") {
            SwitchRow("Automatisch täglich sichern", "Die letzten 5 Sicherungen liegen in ${Backup.autoBackupFolder(ctx)}", s.autoBackup) { scope.launch { AppGraph.settings.setAutoBackup(it) } }
            if (s.lastBackup > 0) Text("Letzte automatische Sicherung: ${formatDate(s.lastBackup)}", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Button(onClick = {
                    busy = true
                    scope.launch {
                        val r = runCatching { withContext(AppGraph.io) { Backup.toDownloads(ctx) } }
                        busy = false
                        Toast.makeText(ctx, r.fold({ "Gespeichert: Download/InkNote/$it" }, { "Sicherung fehlgeschlagen: ${it.message}" }), Toast.LENGTH_LONG).show()
                    }
                }, enabled = !busy) { Text(if (busy) "Sichere …" else "Jetzt sichern (Downloads)") }
                OutlinedButton(onClick = { picker.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Wiederherstellen …") }
            }
        }
        restoreUri?.let { uri ->
            ConfirmDialog("Sicherung wiederherstellen?", "Alle aktuellen Notizbücher, Ordner und Einstellungen werden durch die Sicherung ersetzt. Die App startet danach neu.", "Ersetzen",
                onDismiss = { restoreUri = null }) {
                restoreUri = null
                scope.launch {
                    try { withContext(AppGraph.io) { Backup.restore(ctx, uri) } }
                    catch (e: Exception) { Toast.makeText(ctx, "Wiederherstellen fehlgeschlagen: ${e.message}", Toast.LENGTH_LONG).show() }
                }
            }
        }
    }

    @Composable
    private fun FontSettings() {
        val ctx = LocalContext.current
        var fonts by remember { mutableStateOf(Fonts.customFiles()) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                var name = "Schrift.ttf"
                runCatching {
                    ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) name = c.getString(0) }
                }
                if (!name.lowercase().endsWith(".ttf") && !name.lowercase().endsWith(".otf")) {
                    Toast.makeText(ctx, "Bitte eine .ttf- oder .otf-Datei wählen.", Toast.LENGTH_LONG).show()
                } else {
                    val dir = File(AppGraph.repo.root, "fonts").apply { mkdirs() }
                    ctx.contentResolver.openInputStream(uri)?.use { ins -> File(dir, name).outputStream().use { ins.copyTo(it) } }
                    fonts = Fonts.customFiles()
                }
            }
        }
        SettingsCard("Eigene Schriftarten") {
            if (fonts.isEmpty()) Text("Noch keine eigenen Schriften. Importierte Schriften erscheinen im Textwerkzeug.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            fonts.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(f.nameWithoutExtension, modifier = Modifier.weight(1f))
                    IconButton(onClick = { f.delete(); fonts = Fonts.customFiles() }) { Icon(Icons.Filled.Delete, "Entfernen") }
                }
            }
            OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.padding(top = 6.dp)) { Text("Schriftart importieren (.ttf/.otf)") }
        }
    }
}
