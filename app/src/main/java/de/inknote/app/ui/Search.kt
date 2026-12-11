package de.inknote.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.inknote.app.data.AppGraph
import de.inknote.app.data.DocKind
import de.inknote.app.data.SearchEntry
import kotlinx.coroutines.delay

private val SOURCE_LABEL = mapOf(0 to "Text", 1 to "Handschrift", 2 to "PDF", 3 to "Bild")

/** Suche über Titel, Ordner, getippten Text, Handschrift, PDF-Text und Bildtext. Ergebnisse öffnen die passende Seite. */
@Composable
fun SearchResults(query: String, onOpen: (String, Int) -> Unit) {
    val repo = AppGraph.repo
    val docs by repo.dao.docsFlow().collectAsState(emptyList())
    val folders by repo.dao.foldersFlow().collectAsState(emptyList())
    var type by remember { mutableIntStateOf(-1) }
    var favOnly by remember { mutableStateOf(false) }
    var period by remember { mutableIntStateOf(0) }
    var folder by remember { mutableStateOf<String?>(null) }
    val hits = produceState<List<Pair<SearchEntry, Int>>>(emptyList(), query) {
        delay(200)
        val entries = repo.dao.search(query)
        value = entries.mapNotNull { e -> repo.dao.page(e.pageId)?.let { e to it.position } }
    }.value
    val now = System.currentTimeMillis()
    val docOk = { id: String ->
        val d = docs.firstOrNull { it.id == id }
        d != null && (type < 0 || (type == 1 && d.kind == DocKind.PDF) || (type == 0 && d.kind != DocKind.PDF)) &&
            (!favOnly || d.favorite) && (folder == null || d.folderId == folder) &&
            when (period) { 1 -> now - d.modified < 7L * 86400000; 2 -> now - d.modified < 30L * 86400000; else -> true }
    }
    val titleHits = docs.filter { it.title.contains(query, true) && docOk(it.id) }
    val folderHits = folders.filter { it.name.contains(query, true) }
    val contentHits = hits.filter { docOk(it.first.docId) && docs.firstOrNull { d -> d.id == it.first.docId }?.locked != true }

    Column {
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(type == 0, { type = if (type == 0) -1 else 0 }, { Text("Notizbücher") }) }
            item { FilterChip(type == 1, { type = if (type == 1) -1 else 1 }, { Text("PDFs") }) }
            item { FilterChip(favOnly, { favOnly = !favOnly }, { Text("Favoriten") }) }
            item { FilterChip(period == 1, { period = if (period == 1) 0 else 1 }, { Text("Letzte 7 Tage") }) }
            item { FilterChip(period == 2, { period = if (period == 2) 0 else 2 }, { Text("Letzte 30 Tage") }) }
            items(folders) { f -> FilterChip(folder == f.id, { folder = if (folder == f.id) null else f.id }, { Text("Ordner: ${f.name}") }) }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (titleHits.isEmpty() && folderHits.isEmpty() && contentHits.isEmpty()) item { Text("Keine Treffer für „$query“.", modifier = Modifier.padding(top = 30.dp)) }
            if (folderHits.isNotEmpty()) item { SectionLabel("Ordner") }
            items(folderHits, key = { "f" + it.id }) { f -> ResultRow(f.name, "Ordner", null) {} }
            if (titleHits.isNotEmpty()) item { SectionLabel("Titel") }
            items(titleHits, key = { "t" + it.id }) { d -> ResultRow(d.title, "${d.pageCount} Seiten · ${formatDate(d.modified)}", null) { onOpen(d.id, 0) } }
            if (contentHits.isNotEmpty()) item { SectionLabel("Inhalt") }
            items(contentHits, key = { "c" + it.first.rowId }) { (e, pos) ->
                val d = docs.firstOrNull { it.id == e.docId }
                ResultRow(d?.title ?: "", "Seite ${pos + 1} · ${SOURCE_LABEL[e.source]}", snippet(e.content, query)) { onOpen(e.docId, pos) }
            }
        }
    }
}

private fun snippet(text: String, q: String): String {
    val i = text.indexOf(q, ignoreCase = true)
    if (i < 0) return text.take(120)
    val start = (i - 50).coerceAtLeast(0)
    val end = (i + q.length + 70).coerceAtMost(text.length)
    return (if (start > 0) "…" else "") + text.substring(start, end).replace('\n', ' ') + (if (end < text.length) "…" else "")
}

@Composable
private fun ResultRow(title: String, sub: String, snippet: String?, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (snippet != null) { Spacer(Modifier.height(4.dp)); Text(snippet, style = MaterialTheme.typography.bodySmall, maxLines = 2) }
        }
    }
}
