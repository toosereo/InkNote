package de.inknote.app.audio

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AudioClip
import de.inknote.app.data.newId
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Audioaufnahme und -wiedergabe zu Notizen (Dateien bleiben auf dem Gerät). */
object AudioNotes {
    private var recorder: MediaRecorder? = null
    private var recFile: File? = null
    private var recDoc: String? = null
    private var recPage: String? = null
    private var player: MediaPlayer? = null

    var recordingSince by mutableLongStateOf(0L)
        private set
    var playingId by mutableStateOf<String?>(null)
        private set

    val isRecording get() = recorder != null

    fun start(context: Context, docId: String, pageId: String?): Boolean {
        if (recorder != null) return false
        stopPlayback()
        val f = File(AppGraph.repo.audioDir, newId() + ".m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(96000)
            r.setOutputFile(f.path)
            r.prepare()
            r.start()
            recorder = r; recFile = f; recDoc = docId; recPage = pageId
            recordingSince = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            r.release(); f.delete(); false
        }
    }

    suspend fun stop() {
        val r = recorder ?: return
        val f = recFile ?: return
        val duration = System.currentTimeMillis() - recordingSince
        runCatching { r.stop() }
        r.release()
        recorder = null
        recordingSince = 0L
        if (!f.exists() || f.length() == 0L) { f.delete(); return }
        val name = "Aufnahme " + SimpleDateFormat("d. MMM, HH:mm", Locale.GERMANY).format(Date())
        AppGraph.repo.dao.upsertAudio(AudioClip(newId(), recDoc!!, recPage, f.name, name, duration, System.currentTimeMillis()))
    }

    fun play(clip: AudioClip) {
        stopPlayback()
        val p = MediaPlayer()
        try {
            p.setDataSource(File(AppGraph.repo.audioDir, clip.file).path)
            p.setOnCompletionListener { stopPlayback() }
            p.prepare(); p.start()
            player = p; playingId = clip.id
        } catch (e: Exception) { p.release() }
    }

    fun stopPlayback() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null; playingId = null
    }

    suspend fun delete(clip: AudioClip) {
        if (playingId == clip.id) stopPlayback()
        File(AppGraph.repo.audioDir, clip.file).delete()
        AppGraph.repo.dao.deleteAudio(clip.id)
    }
}
