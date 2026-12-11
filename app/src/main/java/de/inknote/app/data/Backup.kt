package de.inknote.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.system.exitProcess

/** Sicherung der gesamten Bibliothek (Dateien + Datenbank + Einstellungen) als ZIP. */
object Backup {
    private fun sources(context: Context): List<Pair<File, String>> {
        val list = ArrayList<Pair<File, String>>()
        val lib = File(context.filesDir, "library")
        lib.walkTopDown().filter { it.isFile && !it.name.endsWith(".tmp") }.forEach { list += it to "library/" + it.relativeTo(lib).invariantSeparatorsPath }
        listOf("inknote.db", "inknote.db-wal", "inknote.db-shm").forEach { n ->
            val f = context.getDatabasePath(n); if (f.exists()) list += f to "db/$n"
        }
        val ds = File(context.filesDir, "datastore")
        ds.walkTopDown().filter { it.isFile }.forEach { list += it to "datastore/" + it.relativeTo(ds).invariantSeparatorsPath }
        return list
    }

    fun write(context: Context, os: OutputStream) {
        runCatching { AppGraph.repo.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close() }
        ZipOutputStream(os.buffered()).use { zip ->
            for ((f, name) in sources(context)) {
                zip.putNextEntry(ZipEntry(name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun fileName() = "InkNote-Backup-" + SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.GERMANY).format(Date()) + ".zip"

    /** Sicherung nach Download/InkNote. */
    fun toDownloads(context: Context): String {
        val name = fileName()
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/InkNote")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Speichern nicht möglich")
        context.contentResolver.openOutputStream(uri)?.use { write(context, it) }
        return name
    }

    /** Automatische lokale Sicherung (höchstens einmal am Tag, die letzten 5 bleiben). */
    suspend fun autoIfDue(context: Context) {
        val s = AppGraph.settings.current()
        if (!s.autoBackup || System.currentTimeMillis() - s.lastBackup < 24 * 3600_000L) return
        if (AppGraph.repo.dao.allDocs().isEmpty()) return
        val dir = context.getExternalFilesDir("backups") ?: File(context.filesDir, "backups")
        dir.mkdirs()
        File(dir, fileName()).outputStream().use { write(context, it) }
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
        AppGraph.settings.setLastBackup(System.currentTimeMillis())
    }

    fun autoBackupFolder(context: Context): String = (context.getExternalFilesDir("backups") ?: File(context.filesDir, "backups")).path

    /** Stellt eine Sicherung wieder her und startet die App neu. Ersetzt alle aktuellen Daten. */
    fun restore(context: Context, uri: Uri) {
        val tmp = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        context.contentResolver.openInputStream(uri)?.use { unzip(it, tmp) } ?: error("Datei nicht lesbar")
        if (!File(tmp, "db/inknote.db").exists()) error("Das ist keine InkNote-Sicherung.")
        AppGraph.repo.db.close()
        File(context.filesDir, "library").deleteRecursively()
        File(tmp, "library").takeIf { it.exists() }?.copyRecursively(File(context.filesDir, "library"), overwrite = true)
        listOf("inknote.db", "inknote.db-wal", "inknote.db-shm").forEach { n ->
            context.getDatabasePath(n).delete()
            File(tmp, "db/$n").takeIf { it.exists() }?.copyTo(context.getDatabasePath(n), overwrite = true)
        }
        File(tmp, "datastore").takeIf { it.exists() }?.copyRecursively(File(context.filesDir, "datastore"), overwrite = true)
        tmp.deleteRecursively()
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        exitProcess(0)
    }

    private fun unzip(ins: InputStream, target: File) {
        val root = target.canonicalPath
        ZipInputStream(ins.buffered()).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val out = File(target, e.name)
                if (!out.canonicalPath.startsWith(root + File.separator)) error("Ungültige Sicherung")
                if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); out.outputStream().use { zip.copyTo(it) } }
                e = zip.nextEntry
            }
        }
    }
}
