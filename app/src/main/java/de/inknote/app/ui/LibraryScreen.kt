@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package de.inknote.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AppSettings
import de.inknote.app.data.Doc
import de.inknote.app.data.DocKind
import de.inknote.app.data.Folder
import de.inknote.app.data.newId
import de.inknote.app.ink.Thumbs
import de.inknote.app.model.PageStyle
import de.inknote.app.model.Template
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class Section(val label: String, val icon: ImageVector) {
    HOME("Start", Icons.Filled.Home),
    NOTEBOOKS("Notizbücher", Icons.AutoMirrored.Filled.MenuBook),
    FOLDERS("Ordner", Icons.Filled.Folder),
    PDFS("PDFs", Icons.Filled.PictureAsPdf),
    FAVORITES("Favoriten", Icons.Filled.Star),
    RECENT("Zuletzt", Icons.Filled.History),
    LEARN("Lernen", Icons.Filled.School),
    TRASH("Papierkorb", Icons.Filled.Delete),
    SETTINGS("Einstellungen", Icons.Filled.Settings),
}

/** Aktionen, die Stufe 2/3 einhängen (Import, Export, Sperre, Suche). */
object LibraryHooks {
    var importPdf: ((folderId: String?) -> Unit)? = null
    var importImage: ((folderId: String?) -> Unit)? = null
    var exportDoc: ((Doc) -> Unit)? = null
    var toggleLock: ((Doc) -> Unit)? = null
}

@Composable
fun LibraryRoot(settings: AppSettings, onOpen: (String, Int) -> Unit, learnContent: @Composable () -> Unit, searchContent: @Composable (String, (String, Int) -> Unit) -> Unit) {
    var section by rememberSaveable { mutableStateOf(Section.HOME) }
    var moreOpen by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val wide = maxWidth >= 600.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                GlassSidebar(section) { section = it }
                Box(Modifier.weight(1f)) { SectionContent(section, settings, onOpen, learnContent, searchContent) }
            }
        } else {
            val main = listOf(Section.HOME, Section.NOTEBOOKS, Section.FOLDERS, Section.PDFS)
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        main.forEach { s -> NavigationBarItem(selected = section == s, onClick = { section = s }, icon = { Icon(s.icon, null) }, label = { Text(s.label, maxLines = 1) }) }
                        NavigationBarItem(selected = section !in main, onClick = { moreOpen = true }, icon = { Icon(Icons.Filled.Menu, null) }, label = { Text("Mehr") })
                    }
                },
            ) { pad ->
                Box(Modifier.padding(bottom = pad.calculateBottomPadding())) { SectionContent(section, settings, onOpen, learnContent, searchContent) }
            }
            DropdownMenu(expanded = moreOpen, onDismissRequest = { moreOpen = false }) {
                Section.entries.filter { it !in main }.forEach { s ->
                    DropdownMenuItem(text = { Text(s.label) }, leadingIcon = { Icon(s.icon, null) }, onClick = { section = s; moreOpen = false })
                }
            }
        }
    }
}

/** Schwebende Glas-Seitenleiste im Apple-Stil. */
@Composable
private fun GlassSidebar(section: Section, onSelect: (Section) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.statusBarsPadding().navigationBarsPadding().padding(start = 14.dp, top = 10.dp, bottom = 14.dp, end = 4.dp)
            .width(248.dp).fillMaxHeight().glass(RoundedCornerShape(30.dp), 8).padding(horizontal = 10.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("InkNote", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, bottom = 14.dp))
        @Composable
        fun Item(s: Section) {
            val on = s == section
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp))
                    .background(if (on) cs.primary.copy(alpha = 0.13f) else Color.Transparent)
                    .clickable { onSelect(s) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(s.icon, null, tint = if (on) cs.primary else cs.onSurface, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(14.dp))
                Text(s.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = if (on) cs.primary else cs.onSurface)
            }
        }
        Section.entries.filter { it != Section.SETTINGS }.forEach { Item(it) }
        Spacer(Modifier.weight(1f))
        Item(Section.SETTINGS)
    }
}

@Composable
private fun SectionContent(section: Section, settings: AppSettings, onOpen: (String, Int) -> Unit, learnContent: @Composable () -> Unit, searchContent: @Composable (String, (String, Int) -> Unit) -> Unit) {
    when (section) {
        Section.SETTINGS -> SettingsScreen(settings)
        Section.LEARN -> learnContent()
        Section.TRASH -> TrashScreen()
        else -> DocumentsScreen(section, settings, onOpen, searchContent)
    }
}

private fun sortDocs(list: List<Doc>, sort: Int) = when (sort) {
    1 -> list.sortedBy { it.title.lowercase(Locale.GERMANY) }
    2 -> list.sortedByDescending { it.created }
    else -> list.sortedByDescending { it.modified }
}

fun formatDate(ms: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.GERMANY).format(Date(ms))

@Composable
private fun DocumentsScreen(section: Section, settings: AppSettings, onOpen: (String, Int) -> Unit, searchContent: @Composable (String, (String, Int) -> Unit) -> Unit) {
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    val allDocs by repo.dao.docsFlow().collectAsState(emptyList())
    val folders by repo.dao.foldersFlow().collectAsState(emptyList())
    var folderId by rememberSaveable(section) { mutableStateOf<String?>(null) }
    var query by rememberSaveable(section) { mutableStateOf("") }
    var searching by rememberSaveable(section) { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf<Int?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var fabMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val actions = rememberDocActions(folders)
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600

    val inFolders = section == Section.FOLDERS
    val currentFolder = folders.firstOrNull { it.id == folderId }
    val docs = sortDocs(
        when (section) {
            Section.NOTEBOOKS -> allDocs.filter { it.kind != DocKind.PDF }
            Section.PDFS -> allDocs.filter { it.kind == DocKind.PDF }
            Section.FAVORITES -> allDocs.filter { it.favorite }
            Section.RECENT -> allDocs.filter { it.opened > 0 }
            Section.FOLDERS -> allDocs.filter { it.folderId == folderId }
            else -> allDocs
        },
        settings.sort,
    ).let { if (section == Section.RECENT) it.sortedByDescending { d -> d.opened }.take(40) else it }
    val subFolders = if (inFolders) folders.filter { it.parentId == folderId } else emptyList()
    val q = query.trim()
    val shownDocs = if (q.isEmpty()) docs else docs.filter { it.title.contains(q, ignoreCase = true) }
    val shownFolders = if (q.isEmpty()) subFolders else folders.filter { it.name.contains(q, ignoreCase = true) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).statusBarsPadding().padding(top = 10.dp)) {
            @Composable
            fun SearchPill(mod: Modifier) {
                Row(
                    mod.glass().height(44.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Suchen", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        androidx.compose.foundation.text.BasicTextField(
                            query, { query = it; searching = it.isNotEmpty() }, singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) Box(Modifier.size(28.dp).clip(CircleShape).clickable { query = ""; searching = false }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, "Suche leeren", modifier = Modifier.size(16.dp))
                    }
                }
            }
            // Kopfzeile: großer Titel, Suchfeld, Sortieren, Ansicht, „Neu“
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(section.label, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!compact) SearchPill(Modifier.width(280.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.glass()) {
                    GlassIcon(Icons.AutoMirrored.Filled.Sort, "Sortieren") { sortMenu = true }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, shape = RoundedCornerShape(20.dp)) {
                        listOf("Zuletzt geändert", "Name", "Erstellungsdatum").forEachIndexed { i, l ->
                            DropdownMenuItem(text = { Text(l, fontWeight = if (settings.sort == i) FontWeight.Bold else FontWeight.Normal) }, onClick = {
                                sortMenu = false; scope.launch { AppGraph.settings.setSort(i) }
                            })
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.glass()) {
                    GlassIcon(if (settings.gridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, "Ansicht") { scope.launch { AppGraph.settings.setGrid(!settings.gridView) } }
                }
                if (section != Section.RECENT && section != Section.FAVORITES) {
                    Spacer(Modifier.width(10.dp))
                    Box {
                        Row(
                            Modifier.height(44.dp).shadow(8.dp, CircleShape, spotColor = MaterialTheme.colorScheme.primary).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary).clickable { fabMenu = true }.padding(start = 14.dp, end = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Neu", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimary)
                        }
                DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }, shape = RoundedCornerShape(20.dp)) {
                    DropdownMenuItem(text = { Text("Notizbuch") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) }, onClick = { fabMenu = false; showCreate = DocKind.NOTEBOOK })
                    DropdownMenuItem(text = { Text("Schnelle Notiz") }, leadingIcon = { Icon(Icons.Filled.EditNote, null) }, onClick = {
                        fabMenu = false
                        scope.launch {
                            val d = repo.createQuickNote(folderId.takeIf { inFolders }, PageStyle(Template.of(settings.defaultTemplate)))
                            onOpen(d.id, 0)
                        }
                    })
                    DropdownMenuItem(text = { Text("Ordner") }, leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) }, onClick = { fabMenu = false; newFolder = true })
                    LibraryHooks.importPdf?.let { f ->
                        DropdownMenuItem(text = { Text("PDF importieren") }, leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) }, onClick = { fabMenu = false; f(folderId.takeIf { inFolders }) })
                    }
                    LibraryHooks.importImage?.let { f ->
                        DropdownMenuItem(text = { Text("Bild importieren") }, leadingIcon = { Icon(Icons.Filled.Image, null) }, onClick = { fabMenu = false; f(folderId.takeIf { inFolders }) })
                    }
                }
                    }
                }
            }
            if (compact) SearchPill(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp))
            if (inFolders && q.isEmpty()) Breadcrumb(folders, folderId, onStyle = { actions.styleFolder = it }) { folderId = it }

            if (q.length >= 2) {
                Box(Modifier.weight(1f)) { searchContent(q, onOpen) }
                return@Column
            }

            val recent = if (section == Section.HOME && q.isEmpty()) allDocs.filter { it.opened > 0 }.sortedByDescending { it.opened }.take(10) else emptyList()
            val empty = shownDocs.isEmpty() && shownFolders.isEmpty()
            LazyVerticalGrid(
                columns = if (settings.gridView) GridCells.Adaptive(160.dp) else GridCells.Fixed(1),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalArrangement = Arrangement.spacedBy(if (settings.gridView) 24.dp else 4.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (section == Section.HOME && q.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        QuickActions(
                            onNotebook = { showCreate = DocKind.NOTEBOOK },
                            onNote = { scope.launch { val d = repo.createQuickNote(null, PageStyle(Template.of(settings.defaultTemplate))); onOpen(d.id, 0) } },
                            onFolder = { newFolder = true },
                        )
                    }
                    if (recent.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                SectionLabel("Zuletzt geöffnet")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    items(recent, key = { it.id }) { d -> Box(Modifier.width(118.dp)) { DocGridCard(d, compact = true, onOpen = { onOpen(d.id, -1) }, menu = { actions.Menu(d, it) }) } }
                                }
                                SectionLabel("Alle Dokumente")
                            }
                        }
                    }
                }
                if (empty) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when {
                                    q.isNotEmpty() -> "Nichts gefunden"
                                    section == Section.FAVORITES -> "Noch keine Favoriten"
                                    section == Section.RECENT -> "Noch nichts geöffnet"
                                    section == Section.PDFS -> "Noch keine PDFs"
                                    inFolders -> "Dieser Ordner ist leer"
                                    else -> "Noch keine Dokumente"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                if (section == Section.FAVORITES) "Markiere Dokumente über ⋮ als Favorit." else "Tippe auf „Neu“, um etwas anzulegen.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
                items(shownFolders, key = { "f" + it.id }) { f ->
                    FolderCard(f, allDocs.count { it.folderId == f.id } + folders.count { it.parentId == f.id }, settings.gridView, onOpen = { folderId = f.id; query = "" }, menu = { actions.FolderMenu(f, it) })
                }
                items(shownDocs, key = { it.id }) { d ->
                    if (settings.gridView) DocGridCard(d, onOpen = { onOpen(d.id, -1) }, menu = { actions.Menu(d, it) })
                    else DocListRow(d, folders, onOpen = { onOpen(d.id, -1) }, menu = { actions.Menu(d, it) })
                }
            }
        }
    }

    showCreate?.let { kind ->
        CreateNotebookDialog(
            defaultTemplate = settings.defaultTemplate,
            onDismiss = { showCreate = null },
            onCreate = { title, style, color, image, page, landscape ->
                showCreate = null
                scope.launch {
                    val d = repo.createNotebook(title, folderId.takeIf { inFolders }, style, color, image, page, landscape, kind)
                    onOpen(d.id, 0)
                }
            },
        )
    }
    if (newFolder) {
        val ctx3 = androidx.compose.ui.platform.LocalContext.current
        FolderStyleDialog(null, onDismiss = { newFolder = false }) { name, c, i, img ->
            newFolder = false
            scope.launch {
                val f = repo.createFolder(name, folderId.takeIf { inFolders })
                val ok = img == null || kotlinx.coroutines.withContext(AppGraph.io) { saveFolderImage(ctx3, img, f.id) }
                if (c != 0 || i != 0) repo.styleFolder(f.id, c, if (ok) i else 0)
            }
        }
    }
    actions.Dialogs()
}

@Composable
private fun Breadcrumb(folders: List<Folder>, current: String?, onStyle: (Folder) -> Unit, onGo: (String?) -> Unit) {
    val path = ArrayList<Folder>()
    var c = folders.firstOrNull { it.id == current }
    while (c != null) { path.add(0, c); c = folders.firstOrNull { it.id == c!!.parentId } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onGo(null) }) { Text("Alle Ordner") }
        path.forEach { f ->
            Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { onGo(f.id) }) { Text(f.name, maxLines = 1) }
        }
        path.lastOrNull()?.let { f ->
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { onStyle(f) }) {
                Icon(Icons.Filled.Palette, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Farbe & Symbol")
            }
        }
    }
}

@Composable
private fun QuickActions(onNotebook: () -> Unit, onNote: () -> Unit, onFolder: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        QuickAction(Icons.AutoMirrored.Filled.MenuBook, "Neues Notizbuch", onNotebook)
        QuickAction(Icons.Filled.EditNote, "Schnelle Notiz", onNote)
        QuickAction(Icons.Filled.CreateNewFolder, "Neuer Ordner", onFolder)
        LibraryHooks.importPdf?.let { f -> QuickAction(Icons.Filled.PictureAsPdf, "PDF importieren") { f(null) } }
        LibraryHooks.importImage?.let { f -> QuickAction(Icons.Filled.Image, "Bild importieren") { f(null) } }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.height(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun DocThumb(d: Doc, modifier: Modifier, showTitle: Boolean = true) {
    if (d.locked && d.kind == DocKind.PDF) {
        Box(modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Lock, "Gesperrt", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else if (d.kind == DocKind.PDF && d.coverImage == null) {
        val bmp = produceState<ImageBitmap?>(null, d.id, d.modified) {
            value = withContext(AppGraph.io) {
                AppGraph.repo.dao.pages(d.id).firstOrNull()?.let { Thumbs.render(it, 320).asImageBitmap() }
            }
        }.value
        Box(modifier.shadow(6.dp, RoundedCornerShape(14.dp), spotColor = Color.Black.copy(alpha = 0.18f)).clip(RoundedCornerShape(14.dp)).background(Color.White)) {
            if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Icon(Icons.Filled.PictureAsPdf, null, tint = Color(0xFFD2604A), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp))
        }
    } else {
        CoverArt(d.coverStyle, d.coverColor, d.coverImage, d.title, modifier, showTitle)
    }
}

@Composable
private fun DocGridCard(d: Doc, compact: Boolean = false, onOpen: () -> Unit, menu: @Composable (MutableMenuState) -> Unit) {
    val m = remember { MutableMenuState() }
    Column {
        Box(Modifier.fillMaxWidth().aspectRatio(0.72f).combinedClickable(onClick = onOpen, onLongClick = { m.open = true })) {
            DocThumb(d, Modifier.fillMaxSize(), showTitle = !compact)
            if (d.locked) Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(18.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!compact) Text("${d.pageCount} ${if (d.pageCount == 1) "Seite" else "Seiten"} · ${formatDate(d.modified)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (d.favorite) Icon(Icons.Filled.Star, null, tint = Color(0xFFE0A63A), modifier = Modifier.size(16.dp))
            Box {
                IconButton(onClick = { m.open = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, "Optionen") }
                menu(m)
            }
        }
    }
}

@Composable
private fun DocListRow(d: Doc, folders: List<Folder>, onOpen: () -> Unit, menu: @Composable (MutableMenuState) -> Unit) {
    val m = remember { MutableMenuState() }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = onOpen, onLongClick = { m.open = true }).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DocThumb(d, Modifier.width(44.dp).height(60.dp), showTitle = false)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val folder = folders.firstOrNull { it.id == d.folderId }?.name
            Text(
                listOfNotNull("${d.pageCount} ${if (d.pageCount == 1) "Seite" else "Seiten"}", formatDate(d.modified), folder).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (d.favorite) Icon(Icons.Filled.Star, null, tint = Color(0xFFE0A63A), modifier = Modifier.size(18.dp))
        Box {
            IconButton(onClick = { m.open = true }) { Icon(Icons.Filled.MoreVert, "Optionen") }
            menu(m)
        }
    }
}

@Composable
private fun FolderCard(f: Folder, count: Int, grid: Boolean, onOpen: () -> Unit, menu: @Composable (MutableMenuState) -> Unit) {
    val m = remember { MutableMenuState() }
    if (grid) {
        Column {
            FolderTile(
                f,
                Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(20.dp)).combinedClickable(onClick = onOpen, onLongClick = { m.open = true }),
                64,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(f.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$count Einträge", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box { IconButton(onClick = { m.open = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, "Optionen") }; menu(m) }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = onOpen, onLongClick = { m.open = true }).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FolderTile(f, Modifier.width(44.dp).height(44.dp), 24)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.bodyLarge)
                Text("$count Einträge", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box { IconButton(onClick = { m.open = true }) { Icon(Icons.Filled.MoreVert, "Optionen") }; menu(m) }
        }
    }
}

class MutableMenuState { var open by mutableStateOf(false) }

/** Menüs und Dialoge für Dokument- und Ordner-Aktionen. */
class DocActions {
    var folders: List<Folder> = emptyList()
    var rename by mutableStateOf<Doc?>(null)
    var renameFolder by mutableStateOf<Folder?>(null)
    var styleFolder by mutableStateOf<Folder?>(null)
    var move by mutableStateOf<Doc?>(null)
    var copy by mutableStateOf<Doc?>(null)
    var moveFolder by mutableStateOf<Folder?>(null)
    var cover by mutableStateOf<Doc?>(null)

    @Composable
    fun Menu(d: Doc, m: MutableMenuState) {
        val scope = rememberCoroutineScope()
        val repo = AppGraph.repo
        DropdownMenu(expanded = m.open, onDismissRequest = { m.open = false }) {
            DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { m.open = false; rename = d })
            DropdownMenuItem(text = { Text(if (d.favorite) "Kein Favorit mehr" else "Als Favorit") }, leadingIcon = { Icon(if (d.favorite) Icons.Filled.StarBorder else Icons.Filled.Star, null) }, onClick = {
                m.open = false; scope.launch { repo.updateDoc(d.id) { it.copy(favorite = !it.favorite) } }
            })
            if (d.kind != DocKind.PDF || d.coverImage != null) DropdownMenuItem(text = { Text("Cover ändern") }, onClick = { m.open = false; cover = d })
            DropdownMenuItem(text = { Text("Duplizieren") }, onClick = { m.open = false; scope.launch { repo.duplicateDoc(d.id) } })
            DropdownMenuItem(text = { Text("Verschieben …") }, onClick = { m.open = false; move = d })
            DropdownMenuItem(text = { Text("Kopieren nach …") }, onClick = { m.open = false; copy = d })
            LibraryHooks.exportDoc?.let { f -> DropdownMenuItem(text = { Text("Exportieren / Teilen …") }, onClick = { m.open = false; f(d) }) }
            LibraryHooks.toggleLock?.let { f -> DropdownMenuItem(text = { Text(if (d.locked) "Sperre aufheben" else "Sperren") }, onClick = { m.open = false; f(d) }) }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("In den Papierkorb", color = MaterialTheme.colorScheme.error) }, onClick = { m.open = false; scope.launch { repo.trashDoc(d.id) } })
        }
    }

    @Composable
    fun FolderMenu(f: Folder, m: MutableMenuState) {
        val scope = rememberCoroutineScope()
        DropdownMenu(expanded = m.open, onDismissRequest = { m.open = false }) {
            DropdownMenuItem(text = { Text("Farbe & Symbol …") }, leadingIcon = { Icon(Icons.Filled.Palette, null) }, onClick = { m.open = false; styleFolder = f })
            DropdownMenuItem(text = { Text("Umbenennen") }, onClick = { m.open = false; renameFolder = f })
            DropdownMenuItem(text = { Text("Verschieben …") }, onClick = { m.open = false; moveFolder = f })
            DropdownMenuItem(text = { Text("In den Papierkorb", color = MaterialTheme.colorScheme.error) }, onClick = { m.open = false; scope.launch { AppGraph.repo.trashFolder(f.id) } })
        }
    }

    @Composable
    fun Dialogs() {
        val scope = rememberCoroutineScope()
        val repo = AppGraph.repo
        val ctx = LocalContext.current
        rename?.let { d ->
            TextInputDialog("Umbenennen", d.title, "Speichern", { rename = null }) { t -> rename = null; scope.launch { repo.updateDoc(d.id) { it.copy(title = t.ifBlank { it.title }) } } }
        }
        styleFolder?.let { f ->
            val ctx2 = androidx.compose.ui.platform.LocalContext.current
            FolderStyleDialog(f, onDismiss = { styleFolder = null }) { name, c, i, img ->
                styleFolder = null
                scope.launch {
                    val ok = img == null || kotlinx.coroutines.withContext(AppGraph.io) { saveFolderImage(ctx2, img, f.id) }
                    if (name != f.name) repo.renameFolder(f.id, name)
                    repo.styleFolder(f.id, c, if (ok) i else f.icon)
                }
            }
        }
        renameFolder?.let { f ->
            TextInputDialog("Ordner umbenennen", f.name, "Speichern", { renameFolder = null }) { t -> renameFolder = null; scope.launch { repo.renameFolder(f.id, t) } }
        }
        move?.let { d ->
            FolderPickerDialog("Verschieben nach", folders, onDismiss = { move = null }) { target -> move = null; scope.launch { repo.updateDoc(d.id) { it.copy(folderId = target) } } }
        }
        copy?.let { d ->
            FolderPickerDialog("Kopieren nach", folders, onDismiss = { copy = null }) { target -> copy = null; scope.launch { repo.duplicateDoc(d.id, target, "") } }
        }
        moveFolder?.let { f ->
            FolderPickerDialog("Ordner verschieben nach", folders, exclude = f.id, onDismiss = { moveFolder = null }) { target ->
                moveFolder = null
                scope.launch {
                    if (!repo.moveFolder(f.id, target)) android.widget.Toast.makeText(ctx, "Ein Ordner kann nicht in sich selbst verschoben werden.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        cover?.let { d ->
            CoverDialog(d.coverStyle, d.coverColor, d.coverImage, onDismiss = { cover = null }) { s, c, img ->
                cover = null; scope.launch { repo.updateDoc(d.id) { it.copy(coverStyle = s, coverColor = c, coverImage = img) } }
            }
        }
    }
}

@Composable
fun rememberDocActions(folders: List<Folder>): DocActions {
    val a = remember { DocActions() }
    a.folders = folders
    return a
}

// ------------------------------------------------------------------ Notizbuch anlegen / Cover

@Composable
fun CoverPicker(style: Int, color: Int, image: String?, onChange: (Int, Int, String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(AppGraph.io) {
                val n = newId() + ".jpg"
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { ins -> File(AppGraph.repo.coversDir, n).outputStream().use { ins.copyTo(it) } }
                    n
                }.getOrNull()
            }
            if (name != null) onChange(style, color, name)
        }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(COVER_STYLES.indices.toList()) { i ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CoverArt(i, color, null, "", Modifier.width(58.dp).height(80.dp).clickable { onChange(i, color, null) }, showTitle = false)
                Text(COVER_STYLES[i], style = MaterialTheme.typography.labelSmall, fontWeight = if (image == null && i == style) FontWeight.Bold else FontWeight.Normal)
            }
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.width(58.dp).height(80.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    if (image != null) CoverArt(0, color, image, "", Modifier.fillMaxSize(), false) else Icon(Icons.Filled.Image, null)
                }
                Text("Eigenes Bild", style = MaterialTheme.typography.labelSmall, fontWeight = if (image != null) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        COVER_COLORS.forEach { c -> ColorDot(Color(c), c == color, 28) { onChange(style, c, image) } }
    }
}

@Composable
private fun CoverDialog(style: Int, color: Int, image: String?, onDismiss: () -> Unit, onSave: (Int, Int, String?) -> Unit) {
    var s by remember { mutableIntStateOf(style) }
    var c by remember { mutableIntStateOf(color) }
    var img by remember { mutableStateOf(image) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cover") },
        text = { Column { CoverPicker(s, c, img) { a, b, i -> s = a; c = b; img = i } } },
        confirmButton = { TextButton(onClick = { onSave(s, c, img) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
fun CreateNotebookDialog(
    defaultTemplate: Int,
    onDismiss: () -> Unit,
    onCreate: (title: String, coverStyle: Int, coverColor: Int, coverImage: String?, style: PageStyle, landscape: Boolean) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var coverStyle by remember { mutableIntStateOf(0) }
    var coverColor by remember { mutableIntStateOf(COVER_COLORS[0]) }
    var coverImage by remember { mutableStateOf<String?>(null) }
    var template by remember { mutableStateOf(Template.of(defaultTemplate)) }
    var landscape by remember { mutableStateOf(false) }
    var paper by remember { mutableIntStateOf(de.inknote.app.model.PAPER_COLORS[0]) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neues Notizbuch") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text("Titel") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SectionLabel("Cover")
                CoverPicker(coverStyle, coverColor, coverImage) { s, c, i -> coverStyle = s; coverColor = c; coverImage = i }
                SectionLabel("Papier")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(!landscape, { landscape = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Hochformat") }
                    SegmentedButton(landscape, { landscape = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Querformat") }
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Template.builtIn) { t ->
                        TemplatePreview(PageStyle(t, paper), landscape, t == template, t.label) { template = t }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    de.inknote.app.model.PAPER_COLORS.forEach { c -> ColorDot(Color(c), c == paper, 26) { paper = c } }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val lc = if (paper == de.inknote.app.model.PAPER_COLORS[5] || paper == de.inknote.app.model.PAPER_COLORS[6]) de.inknote.app.model.LINE_COLORS[5] else de.inknote.app.model.LINE_COLORS[0]
                onCreate(title.trim(), coverStyle, coverColor, coverImage, PageStyle(template, paper, lc), landscape)
            }) { Text("Erstellen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

// ------------------------------------------------------------------ Papierkorb

@Composable
private fun TrashScreen() {
    val repo = AppGraph.repo
    val scope = rememberCoroutineScope()
    val docs by repo.dao.trashedDocsFlow().collectAsState(emptyList())
    val folders by repo.dao.trashedFoldersFlow().collectAsState(emptyList())
    var confirmEmpty by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Any?>(null) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Papierkorb", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (docs.isNotEmpty() || folders.isNotEmpty()) TextButton(onClick = { confirmEmpty = true }) { Text("Leeren", color = MaterialTheme.colorScheme.error) }
        }
        Text(
            "Gelöschte Dokumente bleiben 30 Tage hier und lassen sich wiederherstellen.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp),
        )
        androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (docs.isEmpty() && folders.isEmpty()) item { Text("Der Papierkorb ist leer.", modifier = Modifier.padding(top = 40.dp)) }
            items(folders, key = { "f" + it.id }) { f ->
                TrashRow(Icons.Filled.Folder, f.name, "Ordner · gelöscht am ${formatDate(f.deletedAt ?: 0)}", onRestore = { scope.launch { repo.restoreFolder(f.id) } }, onDelete = { confirmDelete = f })
            }
            items(docs, key = { it.id }) { d ->
                TrashRow(if (d.kind == DocKind.PDF) Icons.Filled.PictureAsPdf else Icons.AutoMirrored.Filled.MenuBook, d.title, "${d.pageCount} Seiten · gelöscht am ${formatDate(d.deletedAt ?: 0)}",
                    onRestore = { scope.launch { repo.restoreDoc(d.id) } }, onDelete = { confirmDelete = d })
            }
        }
    }
    if (confirmEmpty) ConfirmDialog("Papierkorb leeren?", "Alle ${docs.size + folders.size} Einträge werden endgültig gelöscht. Das kann nicht rückgängig gemacht werden.", "Endgültig löschen",
        onDismiss = { confirmEmpty = false }) { confirmEmpty = false; scope.launch { repo.emptyTrash(docs, folders) } }
    confirmDelete?.let { x ->
        val name = if (x is Doc) x.title else (x as Folder).name
        ConfirmDialog("„$name“ endgültig löschen?", "Das kann nicht rückgängig gemacht werden.", "Endgültig löschen", onDismiss = { confirmDelete = null }) {
            confirmDelete = null
            scope.launch { if (x is Doc) repo.deleteDocForever(x.id) else repo.deleteFolderForever((x as Folder).id) }
        }
    }
}

@Composable
private fun TrashRow(icon: ImageVector, title: String, sub: String, onRestore: () -> Unit, onDelete: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRestore) { Icon(Icons.Filled.Restore, "Wiederherstellen") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.DeleteForever, "Endgültig löschen", tint = MaterialTheme.colorScheme.error) }
        }
    }
}
