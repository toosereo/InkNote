package de.inknote.app.data

import android.content.Context
import de.inknote.app.model.PAGE_H
import de.inknote.app.model.PAGE_W
import de.inknote.app.model.PageItem
import de.inknote.app.model.PageStyle
import de.inknote.app.model.TextItem
import de.inknote.app.model.Template
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/** Zentrale Objekte der App. */
object AppGraph {
    lateinit var repo: LibraryRepo
        private set
    lateinit var settings: Settings
        private set

    /** Ein Datei-Thread: Laden und Speichern von Seiten passiert garantiert in Reihenfolge. */
    val io = Executors.newSingleThreadExecutor { r -> Thread(r, "inknote-io") }.asCoroutineDispatcher()
    val ioScope = CoroutineScope(SupervisorJob() + io)

    fun init(context: Context) {
        if (!::repo.isInitialized) {
            val app = context.applicationContext
            repo = LibraryRepo(app, InkDb.create(app))
            settings = Settings(app)
        }
    }
}

fun newId(): String = UUID.randomUUID().toString().replace("-", "").substring(0, 16)

/**
 * Bibliothek: Ordner, Dokumente, Seiten und Dateien.
 *
 * Dateien im App-Speicher:
 *   library/pages/<pageId>.page   Objekte einer Seite
 *   library/images/<name>         eingefügte Bilder (von allen Dokumenten gemeinsam genutzt)
 *   library/pdfs/<name>.pdf       importierte PDFs
 *   library/templates/<name>      eigene Papiervorlagen
 *   library/covers/<name>         eigene Cover-Bilder
 *   library/audio/<name>.m4a      Audioaufnahmen
 */
class LibraryRepo(val context: Context, val db: InkDb) {
    val dao = db.dao()
    val root = File(context.filesDir, "library").apply { mkdirs() }
    val pagesDir = File(root, "pages").apply { mkdirs() }
    val imagesDir = File(root, "images").apply { mkdirs() }
    val pdfDir = File(root, "pdfs").apply { mkdirs() }
    val templatesDir = File(root, "templates").apply { mkdirs() }
    val coversDir = File(root, "covers").apply { mkdirs() }
    val audioDir = File(root, "audio").apply { mkdirs() }
    val inkDir = File(root, "cardink").apply { mkdirs() }

    // ------------------------------------------------------------ Ordner

    suspend fun createFolder(name: String, parentId: String?): Folder {
        val f = Folder(newId(), parentId, name.ifBlank { "Neuer Ordner" }, System.currentTimeMillis())
        dao.upsertFolder(f)
        return f
    }

    suspend fun styleFolder(id: String, color: Int, icon: Int) {
        dao.folder(id)?.let { dao.upsertFolder(it.copy(color = color, icon = icon)) }
    }

    suspend fun renameFolder(id: String, name: String) {
        dao.folder(id)?.let { dao.upsertFolder(it.copy(name = name.ifBlank { it.name })) }
    }

    /** Verschiebt einen Ordner. Verhindert, dass ein Ordner in sich selbst landet. */
    suspend fun moveFolder(id: String, parentId: String?): Boolean {
        val all = dao.allFolders().associateBy { it.id }
        var p = parentId
        while (p != null) {
            if (p == id) return false
            p = all[p]?.parentId
        }
        dao.folder(id)?.let { dao.upsertFolder(it.copy(parentId = parentId)) }
        return true
    }

    suspend fun trashFolder(id: String) {
        dao.folder(id)?.let { dao.upsertFolder(it.copy(deletedAt = System.currentTimeMillis())) }
    }

    suspend fun restoreFolder(id: String) {
        val f = dao.folder(id) ?: return
        val parentOk = f.parentId == null || dao.folder(f.parentId)?.deletedAt == null
        dao.upsertFolder(f.copy(deletedAt = null, parentId = if (parentOk) f.parentId else null))
    }

    suspend fun deleteFolderForever(id: String) {
        val folders = dao.allFolders()
        val docs = dao.allDocs()
        fun collect(fid: String): List<String> = listOf(fid) + folders.filter { it.parentId == fid }.flatMap { collect(it.id) }
        val ids = collect(id).toSet()
        docs.filter { it.folderId in ids }.forEach { deleteDocForever(it.id) }
        ids.forEach { dao.deleteFolder(it) }
    }

    // ------------------------------------------------------------ Dokumente

    suspend fun createNotebook(
        title: String,
        folderId: String?,
        coverStyle: Int,
        coverColor: Int,
        coverImage: String?,
        style: PageStyle,
        landscape: Boolean,
        kind: Int = DocKind.NOTEBOOK,
    ): Doc {
        val now = System.currentTimeMillis()
        val doc = Doc(newId(), folderId, title.ifBlank { "Unbenannt" }, kind, coverStyle, coverColor, coverImage, created = now, modified = now, opened = now, pageCount = 1)
        dao.upsertDoc(doc)
        dao.upsertPages(listOf(newPageInfo(doc.id, 0, style, landscape)))
        return doc
    }

    suspend fun createQuickNote(folderId: String?, style: PageStyle): Doc {
        val stamp = SimpleDateFormat("d. MMM, HH:mm", Locale.GERMANY).format(Date())
        return createNotebook("Notiz $stamp", folderId, 0, 0xFF8E8AB8.toInt(), null, style, false, DocKind.NOTE)
    }

    fun newPageInfo(docId: String, position: Int, style: PageStyle, landscape: Boolean) = PageInfo(
        id = newId(), docId = docId, position = position,
        width = if (landscape) PAGE_H else PAGE_W, height = if (landscape) PAGE_W else PAGE_H,
        template = style.template.ordinal, paperColor = style.paperColor, lineColor = style.lineColor,
        spacing = style.spacing, margin = style.margin, customBg = style.customBg,
        modified = System.currentTimeMillis(),
    )

    suspend fun updateDoc(id: String, change: (Doc) -> Doc) {
        dao.doc(id)?.let { dao.upsertDoc(change(it)) }
    }

    suspend fun markOpened(id: String) = updateDoc(id) { it.copy(opened = System.currentTimeMillis()) }

    suspend fun trashDoc(id: String) = updateDoc(id) { it.copy(deletedAt = System.currentTimeMillis()) }

    suspend fun restoreDoc(id: String) {
        val d = dao.doc(id) ?: return
        val folderOk = d.folderId == null || dao.folder(d.folderId)?.deletedAt == null
        dao.upsertDoc(d.copy(deletedAt = null, folderId = if (folderOk) d.folderId else null))
    }

    suspend fun deleteDocForever(id: String) {
        dao.pages(id).forEach { File(pagesDir, "${it.id}.page").delete() }
        dao.audioOf(id).forEach { File(audioDir, it.file).delete(); dao.deleteAudio(it.id) }
        dao.deletePagesOf(id)
        dao.clearSearchOfDoc(id)
        dao.deleteDoc(id)
    }

    suspend fun emptyTrash(docs: List<Doc>, folders: List<Folder>) {
        docs.forEach { deleteDocForever(it.id) }
        folders.forEach { deleteFolderForever(it.id) }
    }

    /** Kopiert ein Dokument mit allen Seiten. */
    suspend fun duplicateDoc(id: String, folderId: String? = null, titleSuffix: String = " (Kopie)"): Doc? {
        val d = dao.doc(id) ?: return null
        val now = System.currentTimeMillis()
        val copy = d.copy(id = newId(), title = d.title + titleSuffix, folderId = folderId ?: d.folderId, created = now, modified = now, opened = 0, favorite = false)
        dao.upsertDoc(copy)
        val pages = dao.pages(id)
        val map = HashMap<String, String>()
        val newPages = pages.map { p ->
            val np = p.copy(id = newId(), docId = copy.id)
            map[p.id] = np.id
            File(pagesDir, "${p.id}.page").takeIf { it.exists() }?.copyTo(File(pagesDir, "${np.id}.page"), overwrite = true)
            np
        }
        dao.upsertPages(newPages)
        val search = dao.searchOfDoc(id).mapNotNull { e -> map[e.pageId]?.let { e.copy(rowId = 0, docId = copy.id, pageId = it) } }
        if (search.isNotEmpty()) dao.insertSearch(search)
        return copy
    }

    // ------------------------------------------------------------ Seiten

    fun loadItems(pageId: String): List<PageItem> {
        val f = File(pagesDir, "$pageId.page")
        if (!f.exists()) return emptyList()
        return try {
            BufferedInputStream(f.inputStream()).use { PageCodec.read(it) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Speichert Objekte einer Seite absturzsicher (erst .tmp, dann umbenennen) und aktualisiert den Suchindex. */
    suspend fun saveItems(docId: String, pageId: String, items: List<PageItem>) {
        val f = File(pagesDir, "$pageId.page")
        val tmp = File(pagesDir, "$pageId.page.tmp")
        BufferedOutputStream(tmp.outputStream()).use { PageCodec.write(items, it) }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        val now = System.currentTimeMillis()
        dao.page(pageId)?.let { dao.upsertPages(listOf(it.copy(modified = now))) }
        updateDoc(docId) { it.copy(modified = now) }
        val text = items.filterIsInstance<TextItem>().joinToString("\n") { it.text }.trim()
        dao.clearSearch(pageId, 0)
        if (text.isNotEmpty()) dao.insertSearch(listOf(SearchEntry(docId = docId, pageId = pageId, source = 0, content = text)))
    }

    suspend fun setSearchText(docId: String, pageId: String, source: Int, text: String) {
        dao.clearSearch(pageId, source)
        if (text.isNotBlank()) dao.insertSearch(listOf(SearchEntry(docId = docId, pageId = pageId, source = source, content = text)))
    }

    private suspend fun renumber(docId: String, pages: List<PageInfo>) {
        dao.upsertPages(pages.mapIndexed { i, p -> p.copy(position = i) })
        updateDoc(docId) { it.copy(pageCount = pages.size, modified = System.currentTimeMillis()) }
    }

    suspend fun insertPage(docId: String, index: Int, style: PageStyle, landscape: Boolean): PageInfo {
        val pages = dao.pages(docId).toMutableList()
        val p = newPageInfo(docId, index, style, landscape)
        pages.add(index.coerceIn(0, pages.size), p)
        renumber(docId, pages)
        return p
    }

    suspend fun insertPages(docId: String, index: Int, newPages: List<PageInfo>) {
        val pages = dao.pages(docId).toMutableList()
        pages.addAll(index.coerceIn(0, pages.size), newPages.map { it.copy(docId = docId) })
        renumber(docId, pages)
    }

    suspend fun deletePages(docId: String, ids: Collection<String>) {
        val pages = dao.pages(docId)
        if (pages.size - ids.size < 1) return
        dao.deletePages(ids.toList())
        ids.forEach { File(pagesDir, "$it.page").delete(); dao.clearSearch(it, 0); dao.clearSearch(it, 1); dao.clearSearch(it, 2); dao.clearSearch(it, 3) }
        renumber(docId, pages.filter { it.id !in ids })
    }

    /** Dupliziert Seiten direkt hinter der letzten ausgewählten Seite. */
    suspend fun duplicatePages(docId: String, ids: Collection<String>) {
        val pages = dao.pages(docId).toMutableList()
        val sel = pages.filter { it.id in ids }
        if (sel.isEmpty()) return
        val insertAt = pages.indexOfLast { it.id in ids } + 1
        val copies = sel.map { p -> copyPageFile(p, docId) }
        pages.addAll(insertAt, copies)
        renumber(docId, pages)
    }

    /** Kopiert Seiten in ein anderes (oder dasselbe) Dokument ans Ende. */
    suspend fun copyPagesTo(sourceIds: List<String>, targetDocId: String) {
        val src = sourceIds.mapNotNull { dao.page(it) }
        val target = dao.pages(targetDocId).toMutableList()
        target.addAll(src.map { copyPageFile(it, targetDocId) })
        renumber(targetDocId, target)
    }

    private fun copyPageFile(p: PageInfo, docId: String): PageInfo {
        val np = p.copy(id = newId(), docId = docId, favorite = false, modified = System.currentTimeMillis())
        File(pagesDir, "${p.id}.page").takeIf { it.exists() }?.copyTo(File(pagesDir, "${np.id}.page"), overwrite = true)
        return np
    }

    suspend fun reorderPages(docId: String, orderedIds: List<String>) {
        val byId = dao.pages(docId).associateBy { it.id }
        renumber(docId, orderedIds.mapNotNull { byId[it] })
    }

    suspend fun updatePage(p: PageInfo) {
        dao.upsertPages(listOf(p.copy(modified = System.currentTimeMillis())))
        updateDoc(p.docId) { it.copy(modified = System.currentTimeMillis()) }
    }

    fun styleOf(p: PageInfo) = PageStyle(Template.of(p.template), p.paperColor, p.lineColor, p.spacing, p.margin, p.customBg)
}
