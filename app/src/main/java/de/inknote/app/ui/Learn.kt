@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package de.inknote.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import de.inknote.app.data.AppGraph
import de.inknote.app.data.Card
import de.inknote.app.data.Deck
import de.inknote.app.data.PageCodec
import de.inknote.app.data.newId
import de.inknote.app.ink.CanvasSink
import de.inknote.app.ink.InkCanvasView
import de.inknote.app.ink.Renderer
import de.inknote.app.model.PageStyle
import de.inknote.app.model.Template
import de.inknote.app.model.Tool
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Lernmaterial-Seiten werden als Karten mit type 3 in einem eigenen Stapel geführt. */
const val PAGES_DECK = "__lernmaterial__"
private val INTERVAL_DAYS = listOf(0, 0, 1, 3, 7, 21)
private val TYPE_LABEL = listOf("Karte", "Multiple Choice", "Vokabel")

fun nextDue(box: Int): Long = System.currentTimeMillis() + INTERVAL_DAYS[box.coerceIn(1, 5)] * 86400000L

@Composable
fun LearnScreen(onOpen: (String, Int) -> Unit) {
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    val decks by repo.dao.decksFlow().collectAsState(emptyList())
    val allCards by repo.dao.allCardsFlow().collectAsState(emptyList())
    val docs by repo.dao.docsFlow().collectAsState(emptyList())
    var tab by remember { mutableIntStateOf(0) }
    var editDeck by remember { mutableStateOf<Deck?>(null) }
    var study by remember { mutableStateOf<Deck?>(null) }
    var newDeck by remember { mutableStateOf(false) }
    var renameDeck by remember { mutableStateOf<Deck?>(null) }
    var deleteDeck by remember { mutableStateOf<Deck?>(null) }

    editDeck?.let { d -> DeckEditor(d) { editDeck = null }; return }
    study?.let { d -> StudySession(d) { study = null }; return }

    val realDecks = decks.filter { it.id != PAGES_DECK }
    val now = System.currentTimeMillis()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (tab == 0) ExtendedFloatingActionButton(onClick = { newDeck = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Neuer Stapel") },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).statusBarsPadding().padding(horizontal = 20.dp)) {
            Text("Lernen", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
            SingleChoiceSegmentedButtonRow(Modifier.padding(vertical = 12.dp).widthIn(max = 520.dp).fillMaxWidth()) {
                SegmentedButton(tab == 0, { tab = 0 }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Karteikarten") }
                SegmentedButton(tab == 1, { tab = 1 }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Lernmaterial") }
            }
            if (tab == 0) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
                    if (realDecks.isEmpty()) item {
                        Text("Lege einen Stapel an und füge Karten hinzu: normale Karten, Multiple-Choice-Fragen oder Vokabeln. " +
                            "Beim Lernen kommen Karten, die du weißt, seltener dran (Wiederholung in 1, 3, 7 und 21 Tagen).",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 20.dp))
                    }
                    items(realDecks, key = { it.id }) { d ->
                        val cards = allCards.filter { it.deckId == d.id }
                        val due = cards.count { it.due <= now }
                        val total = cards.size
                        val learned = cards.count { it.box >= 4 }
                        val answers = cards.sumOf { it.correct + it.wrong }
                        val rate = if (answers > 0) cards.sumOf { it.correct } * 100 / answers else 0
                        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(d.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { renameDeck = d }) { Text("Umbenennen") }
                                    IconButton(onClick = { deleteDeck = d }) { Icon(Icons.Filled.Delete, "Löschen") }
                                }
                                Text("$total Karten · $due fällig · $learned sicher gelernt" + if (answers > 0) " · $rate % richtig" else "",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (total > 0) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                                        (1..5).forEach { b ->
                                            val n = cards.count { it.box == b }
                                            if (n > 0) Box(Modifier.weight(n.toFloat()).fillMaxSize().background(boxColor(b)))
                                        }
                                    }
                                    Text("Fächer 1 → 5 (grün = sicher)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = { study = d }, enabled = total > 0) { Text(if (due > 0) "Lernen ($due fällig)" else "Alle wiederholen") }
                                    OutlinedButton(onClick = { editDeck = d }) { Text("Karten bearbeiten") }
                                }
                            }
                        }
                    }
                }
            } else {
                val marked = allCards.filter { it.deckId == PAGES_DECK }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 60.dp)) {
                    item {
                        Text("Markiere Seiten im Editor über ⋮ → „Seite als Lernmaterial“. Beim Öffnen von hier sind alle Textmarker-Stellen verdeckt – " +
                            "tippe darauf, um die Antwort aufzudecken.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (marked.isEmpty()) item { Text("Noch keine Seiten markiert.", modifier = Modifier.padding(top = 20.dp)) }
                    items(marked, key = { it.id }) { c ->
                        val d = docs.firstOrNull { it.id == c.front }
                        val pos = produceState(-1, c.back) { value = AppGraph.repo.dao.page(c.back)?.position ?: -1 }.value
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clickable(enabled = d != null && pos >= 0) {
                            Stage3.coverOnOpen = true
                            onOpen(c.front, pos)
                        }) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(d?.title ?: "(gelöscht)", style = MaterialTheme.typography.bodyLarge)
                                    Text(if (pos >= 0) "Seite ${pos + 1} · zum Abfragen öffnen" else "Seite nicht mehr vorhanden", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { scope.launch { repo.dao.deleteCard(c.id) } }) { Icon(Icons.Filled.Delete, "Entfernen") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (newDeck) TextInputDialog("Neuer Stapel", "", "Erstellen", { newDeck = false }) { n ->
        newDeck = false; scope.launch { repo.dao.upsertDeck(Deck(newId(), n.ifBlank { "Stapel" }, System.currentTimeMillis())) }
    }
    renameDeck?.let { d -> TextInputDialog("Stapel umbenennen", d.name, "Speichern", { renameDeck = null }) { n -> renameDeck = null; scope.launch { repo.dao.upsertDeck(d.copy(name = n.ifBlank { d.name })) } } }
    deleteDeck?.let { d -> ConfirmDialog("„${d.name}“ löschen?", "Alle Karten des Stapels werden gelöscht.", "Löschen", onDismiss = { deleteDeck = null }) {
        deleteDeck = null; scope.launch { repo.dao.deleteCardsOf(d.id); repo.dao.deleteDeck(d.id) }
    } }
}

private fun boxColor(b: Int) = listOf(Color(0xFFE57373), Color(0xFFFFB74D), Color(0xFFFFE082), Color(0xFFAED581), Color(0xFF66BB6A))[b - 1]

// ------------------------------------------------------------------ Karten bearbeiten

@Composable
private fun DeckEditor(deck: Deck, onBack: () -> Unit) {
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    val cards by repo.dao.cardsFlow(deck.id).collectAsState(emptyList())
    var edit by remember { mutableStateOf<Card?>(null) }
    var scan by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { onBack() }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text(deck.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { scan = true }) { Icon(Icons.Filled.DocumentScanner, null); Spacer(Modifier.width(6.dp)); Text("Vokabeln scannen") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { edit = Card(newId(), deck.id, 0, "", "", created = System.currentTimeMillis()) }) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Karte") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            if (cards.isEmpty()) item {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Noch keine Karten.", style = MaterialTheme.typography.titleMedium)
                    Text("Tipp: Fotografiere eine ganze Vokabelseite – daraus werden automatisch Karten.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { scan = true }) { Icon(Icons.Filled.DocumentScanner, null); Spacer(Modifier.width(8.dp)); Text("Vokabeln scannen") }
                }
            }
            items(cards, key = { it.id }) { c ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clickable { edit = c }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.front.ifBlank { if (c.frontInk != null) "(Handschrift)" else "(leer)" }, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${TYPE_LABEL[c.type]} · Fach ${c.box} · Antwort: ${c.back.ifBlank { "(Handschrift)" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { scope.launch { repo.dao.deleteCard(c.id) } }) { Icon(Icons.Filled.Delete, "Löschen") }
                    }
                }
            }
        }
    }
    edit?.let { c -> CardEditorDialog(c, onDismiss = { edit = null }) { saved -> edit = null; scope.launch { repo.dao.upsertCard(saved) } } }
    if (scan) VocabScanDialog(deck.id, cards.map { it.front.lowercase().replace(Regex("[^\\p{L}\\p{N}]"), "") }.toSet()) { scan = false }
}

@Composable
private fun CardEditorDialog(card: Card, onDismiss: () -> Unit, onSave: (Card) -> Unit) {
    var c by remember { mutableStateOf(card) }
    var inkSide by remember { mutableStateOf<Int?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val r = withContext(AppGraph.io) { importImageFile(ctx, uri) }
            if (r != null) c = c.copy(frontImage = r.first)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(24.dp).widthIn(max = 640.dp),
        title = { Text("Karte") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TYPE_LABEL.forEachIndexed { i, l -> SegmentedButton(c.type == i, { c = c.copy(type = i) }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) } }
                }
                OutlinedTextField(c.front, { c = c.copy(front = it) }, label = { Text(if (c.type == 0) "Vorderseite" else if (c.type == 1) "Frage" else "Wort") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(c.back, { c = c.copy(back = it) }, label = { Text(if (c.type == 0) "Rückseite" else if (c.type == 1) "Richtige Antwort" else "Übersetzung") }, modifier = Modifier.fillMaxWidth())
                if (c.type == 1) OutlinedTextField(c.options, { c = c.copy(options = it) }, label = { Text("Falsche Antworten (eine pro Zeile)") }, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Filled.Image, null); Spacer(Modifier.width(6.dp)); Text(if (c.frontImage != null) "Bild ändern" else "Bild")
                    }
                    if (c.frontImage != null) TextButton(onClick = { c = c.copy(frontImage = null) }) { Text("Bild entfernen") }
                    if (c.type == 0) {
                        OutlinedButton(onClick = { inkSide = 0 }) { Icon(Icons.Filled.Draw, null); Spacer(Modifier.width(6.dp)); Text("Vorderseite schreiben") }
                        OutlinedButton(onClick = { inkSide = 1 }) { Icon(Icons.Filled.Draw, null); Spacer(Modifier.width(6.dp)); Text("Rückseite schreiben") }
                    }
                }
                c.frontImage?.let { ImagePreview(it) }
                c.frontInk?.let { Text("Vorderseite:", style = MaterialTheme.typography.labelMedium); InkPreview(it) }
                c.backInk?.let { Text("Rückseite:", style = MaterialTheme.typography.labelMedium); InkPreview(it) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(c) }, enabled = c.front.isNotBlank() || c.frontInk != null || c.frontImage != null) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
    inkSide?.let { side ->
        val existing = if (side == 0) c.frontInk else c.backInk
        InkPadDialog(existing, onDismiss = { inkSide = null }) { file ->
            c = if (side == 0) c.copy(frontInk = file) else c.copy(backInk = file); inkSide = null
        }
    }
}

@Composable
private fun ImagePreview(file: String) {
    val bmp = loadBitmap(File(AppGraph.repo.imagesDir, file), 900)
    if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
}

@Composable
private fun InkPreview(file: String) {
    val bmp = produceState<ImageBitmap?>(null, file) {
        value = withContext(AppGraph.io) {
            val f = File(AppGraph.repo.inkDir, file)
            if (!f.exists()) return@withContext null
            val items = f.inputStream().buffered().use { PageCodec.read(it) }
            val b = Bitmap.createBitmap(900, 540, Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(b); cv.scale(0.9f, 0.9f)
            val sink = CanvasSink(cv)
            Renderer.drawPaper(sink, PageStyle(Template.BLANK), 1000f, 600f)
            Renderer.drawItems(sink, items)
            b.asImageBitmap()
        }
    }.value
    if (bmp != null) Image(bmp, null, Modifier.fillMaxWidth().aspectRatio(1000f / 600f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
}

/** Kleine Schreibfläche für Karteikarten. */
@Composable
private fun InkPadDialog(existing: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = remember {
        InkCanvasView(ctx).apply {
            tool = Tool.PEN; penColor = 0xFF1B1B1F.toInt(); penWidth = 3.2f
            val items = existing?.let { f -> File(AppGraph.repo.inkDir, f).takeIf { it.exists() }?.inputStream()?.buffered()?.use { PageCodec.read(it) } } ?: emptyList()
            setPage("cardpad", 1000f, 600f, PageStyle(Template.GRID), items, null, false)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(16.dp).widthIn(max = 900.dp),
        title = { Text("Mit dem Stift schreiben") },
        text = {
            Column {
                Row {
                    TextButton(onClick = { view.tool = Tool.PEN }) { Text("Stift") }
                    TextButton(onClick = { view.tool = Tool.ERASER }) { Text("Radierer") }
                    TextButton(onClick = { view.undo() }) { Text("Rückgängig") }
                }
                AndroidView({ view }, Modifier.fillMaxWidth().aspectRatio(1000f / 640f))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val items = view.currentItems()
                scope.launch {
                    val name = existing ?: (newId() + ".page")
                    withContext(AppGraph.io) { File(AppGraph.repo.inkDir, name).outputStream().buffered().use { PageCodec.write(items, it) } }
                    onSave(name)
                }
            }) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ------------------------------------------------------------------ Abfragen

@Composable
private fun StudySession(deck: Deck, onBack: () -> Unit) {
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    val queue = produceState<List<Card>?>(null, deck.id) {
        val all = repo.dao.cards(deck.id)
        val now = System.currentTimeMillis()
        val due = all.filter { it.due <= now }.shuffled()
        value = (due.ifEmpty { all.shuffled() })
    }.value
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<String?>(null) }
    var right by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableIntStateOf(0) }
    val retry = remember { ArrayList<Card>() }
    androidx.activity.compose.BackHandler { onBack() }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text(deck.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("✓ $right   ✗ $wrong", style = MaterialTheme.typography.titleMedium)
        }
        if (queue == null) return@Column
        val list = queue + retry
        if (index >= list.size) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("Geschafft!", style = MaterialTheme.typography.headlineMedium)
                Text("$right richtig, $wrong falsch.", modifier = Modifier.padding(8.dp))
                Button(onClick = onBack) { Text("Fertig") }
            }
            return@Column
        }
        val card = list[index]
        LinearProgressIndicator(progress = { index.toFloat() / list.size }, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))

        fun grade(ok: Boolean) {
            if (ok) right++ else wrong++
            val updated = if (ok) card.copy(box = (card.box + 1).coerceAtMost(5), correct = card.correct + 1)
            else card.copy(box = 1, wrong = card.wrong + 1)
            val withDue = updated.copy(due = nextDue(updated.box))
            scope.launch { repo.dao.upsertCard(withDue) }
            if (!ok && retry.none { it.id == card.id }) retry.add(withDue)
            index++; revealed = false; answer = ""; chosen = null
        }

        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(TYPE_LABEL[card.type], style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (card.front.isNotBlank()) Text(card.front, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                card.frontImage?.let { ImagePreview(it) }
                card.frontInk?.let { InkPreview(it) }
                when (card.type) {
                    1 -> {
                        val options = remember(card.id) { (card.options.lines().filter { it.isNotBlank() } + card.back).shuffled() }
                        options.forEach { o ->
                            val color = when {
                                chosen == null -> MaterialTheme.colorScheme.surface
                                o == card.back -> Color(0xFFB9E4BE)
                                o == chosen -> Color(0xFFF4C1C1)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Surface(shape = RoundedCornerShape(14.dp), color = color, modifier = Modifier.fillMaxWidth().clickable(enabled = chosen == null) { chosen = o; revealed = true }) {
                                Text(o, modifier = Modifier.padding(16.dp), color = if (chosen != null && (o == card.back || o == chosen)) Color(0xFF1F1E24) else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    2 -> {
                        OutlinedTextField(answer, { answer = it }, label = { Text("Deine Antwort") }, singleLine = true, enabled = !revealed, modifier = Modifier.fillMaxWidth())
                        if (!revealed) Button(onClick = { revealed = true }) { Text("Prüfen") }
                        if (revealed) {
                            val ok = answer.trim().equals(card.back.trim(), ignoreCase = true)
                            Text(if (ok) "Richtig!" else "Richtig wäre: ${card.back}", style = MaterialTheme.typography.titleMedium, color = if (ok) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error)
                        }
                    }
                    else -> {
                        if (!revealed) Button(onClick = { revealed = true }) { Text("Antwort zeigen") }
                        else {
                            if (card.back.isNotBlank()) Text(card.back, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                            card.backInk?.let { InkPreview(it) }
                        }
                    }
                }
            }
        }
        if (revealed) {
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val auto = when (card.type) { 1 -> chosen == card.back; 2 -> answer.trim().equals(card.back.trim(), true); else -> null }
                if (auto != null) Button(onClick = { grade(auto) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Weiter") }
                else {
                    OutlinedButton(onClick = { grade(false) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Nicht gewusst") }
                    Button(onClick = { grade(true) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Gewusst") }
                }
            }
        }
    }
}
