package de.inknote.app.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

object DocKind {
    const val NOTEBOOK = 0
    const val PDF = 1
    const val NOTE = 2
}

@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey val id: String,
    val parentId: String?,
    val name: String,
    val created: Long,
    val deletedAt: Long? = null,
    /** 0 = Standard (Akzentfarbe), sonst ARGB-Farbe. */
    @ColumnInfo(defaultValue = "0") val color: Int = 0,
    /** Index in FOLDER_ICONS (0 = Ordner). */
    @ColumnInfo(defaultValue = "0") val icon: Int = 0,
)

@Entity(tableName = "documents", indices = [Index("folderId")])
data class Doc(
    @PrimaryKey val id: String,
    val folderId: String?,
    val title: String,
    val kind: Int,
    val coverStyle: Int,
    val coverColor: Int,
    val coverImage: String? = null,
    val favorite: Boolean = false,
    val created: Long,
    val modified: Long,
    val opened: Long = 0,
    val deletedAt: Long? = null,
    val pageCount: Int = 0,
    /** Dateiname der Original-PDF im Dokumentordner (nur bei PDFs). */
    val pdfFile: String? = null,
    val locked: Boolean = false,
)

@Entity(tableName = "pages", indices = [Index("docId")])
data class PageInfo(
    @PrimaryKey val id: String,
    val docId: String,
    val position: Int,
    val width: Float,
    val height: Float,
    val template: Int,
    val paperColor: Int,
    val lineColor: Int,
    val spacing: Float,
    val margin: Float,
    /** Seite der Original-PDF als Hintergrund, -1 = keine. */
    val pdfIndex: Int = -1,
    /** PDF-Datei für den Hintergrund (kann bei zusammengeführten PDFs je Seite verschieden sein). */
    val pdfFile: String? = null,
    val customBg: String? = null,
    val rotation: Int = 0,
    val favorite: Boolean = false,
    val modified: Long = 0,
)

@Entity(tableName = "search", indices = [Index("docId"), Index("pageId")])
data class SearchEntry(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val docId: String,
    val pageId: String,
    /** 0 = getippter Text, 1 = Handschrift, 2 = PDF-Text, 3 = Bild (OCR) */
    val source: Int,
    val content: String,
)

@Entity(tableName = "decks")
data class Deck(
    @PrimaryKey val id: String,
    val name: String,
    val created: Long,
)

@Entity(tableName = "cards", indices = [Index("deckId")])
data class Card(
    @PrimaryKey val id: String,
    val deckId: String,
    /** 0 = Vorder-/Rückseite, 1 = Multiple Choice, 2 = Vokabel (Antwort eintippen) */
    val type: Int,
    val front: String,
    val back: String,
    /** Falsche Antworten für Multiple Choice, durch Zeilenumbruch getrennt. */
    val options: String = "",
    val frontImage: String? = null,
    val frontInk: String? = null,
    val backInk: String? = null,
    val box: Int = 1,
    val due: Long = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    val created: Long,
)

@Entity(tableName = "audio", indices = [Index("docId")])
data class AudioClip(
    @PrimaryKey val id: String,
    val docId: String,
    val pageId: String?,
    val file: String,
    val name: String,
    val durationMs: Long,
    val created: Long,
)

@Dao
interface LibraryDao {
    // Ordner
    @Query("SELECT * FROM folders WHERE deletedAt IS NULL ORDER BY name COLLATE NOCASE")
    fun foldersFlow(): Flow<List<Folder>>

    @Query("SELECT * FROM folders WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun trashedFoldersFlow(): Flow<List<Folder>>

    @Query("SELECT * FROM folders")
    suspend fun allFolders(): List<Folder>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun folder(id: String): Folder?

    @Upsert
    suspend fun upsertFolder(f: Folder)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolder(id: String)

    // Dokumente
    @Query("SELECT * FROM documents WHERE deletedAt IS NULL")
    fun docsFlow(): Flow<List<Doc>>

    @Query("SELECT * FROM documents WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun trashedDocsFlow(): Flow<List<Doc>>

    @Query("SELECT * FROM documents")
    suspend fun allDocs(): List<Doc>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun doc(id: String): Doc?

    @Query("SELECT * FROM documents WHERE id = :id")
    fun docFlow(id: String): Flow<Doc?>

    @Upsert
    suspend fun upsertDoc(d: Doc)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDoc(id: String)

    // Seiten
    @Query("SELECT * FROM pages WHERE docId = :docId ORDER BY position")
    suspend fun pages(docId: String): List<PageInfo>

    @Query("SELECT * FROM pages WHERE docId = :docId ORDER BY position")
    fun pagesFlow(docId: String): Flow<List<PageInfo>>

    @Query("SELECT * FROM pages WHERE id = :id")
    suspend fun page(id: String): PageInfo?

    @Upsert
    suspend fun upsertPages(p: List<PageInfo>)

    @Query("DELETE FROM pages WHERE id IN (:ids)")
    suspend fun deletePages(ids: List<String>)

    @Query("DELETE FROM pages WHERE docId = :docId")
    suspend fun deletePagesOf(docId: String)

    // Suche
    @Query("DELETE FROM search WHERE pageId = :pageId AND source = :source")
    suspend fun clearSearch(pageId: String, source: Int)

    @Query("DELETE FROM search WHERE docId = :docId")
    suspend fun clearSearchOfDoc(docId: String)

    @Insert
    suspend fun insertSearch(e: List<SearchEntry>)

    @Query("SELECT * FROM search WHERE content LIKE '%' || :q || '%' LIMIT 300")
    suspend fun search(q: String): List<SearchEntry>

    @Query("SELECT * FROM search WHERE docId = :docId")
    suspend fun searchOfDoc(docId: String): List<SearchEntry>

    // Karteikarten
    @Query("SELECT * FROM decks ORDER BY name COLLATE NOCASE")
    fun decksFlow(): Flow<List<Deck>>

    @Upsert
    suspend fun upsertDeck(d: Deck)

    @Query("DELETE FROM decks WHERE id = :id")
    suspend fun deleteDeck(id: String)

    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY created")
    fun cardsFlow(deckId: String): Flow<List<Card>>

    @Query("SELECT * FROM cards")
    fun allCardsFlow(): Flow<List<Card>>

    @Query("SELECT * FROM cards WHERE deckId = :deckId")
    suspend fun cards(deckId: String): List<Card>

    @Upsert
    suspend fun upsertCard(c: Card)

    @Upsert
    suspend fun upsertCards(c: List<Card>)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteCard(id: String)

    @Query("DELETE FROM cards WHERE deckId = :deckId")
    suspend fun deleteCardsOf(deckId: String)

    // Audio
    @Query("SELECT * FROM audio WHERE docId = :docId ORDER BY created")
    fun audioFlow(docId: String): Flow<List<AudioClip>>

    @Upsert
    suspend fun upsertAudio(a: AudioClip)

    @Query("DELETE FROM audio WHERE id = :id")
    suspend fun deleteAudio(id: String)

    @Query("SELECT * FROM audio WHERE docId = :docId")
    suspend fun audioOf(docId: String): List<AudioClip>
}

@Database(
    entities = [Folder::class, Doc::class, PageInfo::class, SearchEntry::class, Deck::class, Card::class, AudioClip::class],
    version = 2,
    exportSchema = true,
)
abstract class InkDb : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        fun create(context: Context): InkDb =
            Room.databaseBuilder(context, InkDb::class.java, "inknote.db").addMigrations(MIGRATION_1_2).build()

        /** v2: Ordner bekommen Farbe und Symbol. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE folders ADD COLUMN color INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE folders ADD COLUMN icon INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
