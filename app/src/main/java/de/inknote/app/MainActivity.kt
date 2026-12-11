package de.inknote.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.toMutableStateList
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import de.inknote.app.ui.glass
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AppSettings
import de.inknote.app.ui.EditorScreen
import de.inknote.app.ui.InkNoteTheme
import de.inknote.app.ui.LibraryRoot
import de.inknote.app.ui.SearchResults
import kotlinx.coroutines.launch

/** Erweiterungspunkte für Lernbereich, Start-Aufgaben und eingehende Dateien (Ausbaustufen 2 und 3). */
object AppHooks {
    var learn: (@Composable (onOpen: (String, Int) -> Unit) -> Unit)? = null
    val onStart = ArrayList<(MainActivity) -> Unit>()
    val onIntent = ArrayList<(MainActivity, Intent) -> Unit>()
    val overlays = ArrayList<@Composable () -> Unit>()
    /** Sperrbildschirm o. ä.: gibt true zurück, wenn der Inhalt angezeigt werden darf. */
    var gate: (@Composable (content: @Composable () -> Unit) -> Unit)? = null
    /** Prüft vor dem Öffnen eines Dokuments (z. B. PIN-Sperre). */
    var docGate: (@Composable (docId: String, cancel: () -> Unit, content: @Composable () -> Unit) -> Unit)? = null
    var pendingOpen by mutableStateOf<Pair<String, Int>?>(null)
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(applicationContext)
        Extensions.install()
        AppHooks.onStart.forEach { it(this) }
        if (savedInstanceState == null) AppHooks.onIntent.forEach { it(this, intent) }
        // Papierkorb: Einträge älter als 30 Tage endgültig löschen
        AppGraph.ioScope.launch {
            val limit = System.currentTimeMillis() - 30L * 86400000
            val repo = AppGraph.repo
            repo.dao.allDocs().filter { (it.deletedAt ?: Long.MAX_VALUE) < limit }.forEach { repo.deleteDocForever(it.id) }
            repo.dao.allFolders().filter { (it.deletedAt ?: Long.MAX_VALUE) < limit }.forEach { repo.deleteFolderForever(it.id) }
        }
        enableEdgeToEdge()
        // Höchste Bildwiederholrate des Bildschirms anfordern (z. B. 120 Hz) – Schreiben und Scrollen wirken flüssiger
        runCatching {
            @Suppress("DEPRECATION")
            val d = if (android.os.Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
            val cur = d!!.mode
            val best = d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }.maxByOrNull { it.refreshRate }
            if (best != null) window.attributes = window.attributes.also { it.preferredDisplayModeId = best.modeId }
        }
        setContent {
            val settings by AppGraph.settings.flow.collectAsState(AppSettings())
            de.inknote.app.ui.PalmGuard.enabled = settings.palmGuard
            InkNoteTheme(settings.theme, settings.accent) {
                val gate = AppHooks.gate
                if (gate != null) gate { InkNoteApp(settings) } else InkNoteApp(settings)
                AppHooks.overlays.forEach { it() }
            }
        }
    }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        de.inknote.app.ui.PalmGuard.observe(ev, 30f * resources.displayMetrics.density)
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: android.view.MotionEvent): Boolean {
        de.inknote.app.ui.PalmGuard.observe(ev, Float.MAX_VALUE) // Stift schwebt über dem Bildschirm
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppHooks.onIntent.forEach { it(this, intent) }
    }
}

@Composable
fun InkNoteApp(settings: AppSettings) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var openPage by rememberSaveable { mutableIntStateOf(-1) }
    val tabs = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) { mutableStateListOf<String>() }
    val pending = AppHooks.pendingOpen
    LaunchedEffect(pending) {
        if (pending != null) {
            if (pending.first !in tabs) tabs.add(pending.first)
            openId = null; openPage = pending.second; openId = pending.first; AppHooks.pendingOpen = null
        }
    }
    val open: (String, Int) -> Unit = { id, page ->
        if (id !in tabs) { tabs.add(id); while (tabs.size > 6) tabs.removeAt(0) }
        openId = id; openPage = page
    }
    val id = openId
    if (id == null) {
        LibraryRoot(
            settings = settings,
            onOpen = open,
            learnContent = {
                AppHooks.learn?.invoke(open) ?: Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp)) {
                    Text("Lernen", style = MaterialTheme.typography.headlineMedium)
                    Text("Noch nicht verfügbar.", modifier = Modifier.padding(top = 12.dp))
                }
            },
            searchContent = { q, o -> SearchResults(q, o) },
        )
    } else {
        val editor: @Composable () -> Unit = {
            key(id) {
                EditorScreen(docId = id, startPage = openPage, settings = settings, onBack = { openId = null }, topExtra = {
                    DocTabs(tabs, id, onSelect = { openPage = -1; openId = it }, onClose = { t ->
                        tabs.remove(t)
                        if (t == id) openId = tabs.lastOrNull()
                    })
                })
            }
        }
        val gate = AppHooks.docGate
        if (gate != null) gate(id, { openId = null }, editor) else editor()
    }
}

/** Mehrere offene Dokumente als Reiter. */
@Composable
private fun DocTabs(tabs: List<String>, current: String, onSelect: (String) -> Unit, onClose: (String) -> Unit) {
    if (tabs.size < 2) return
    val docs by AppGraph.repo.dao.docsFlow().collectAsState(emptyList())
    Row(Modifier.widthIn(max = 420.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tabs.forEach { t ->
            val title = docs.firstOrNull { it.id == t }?.title ?: "…"
            val on = t == current
            Row(
                Modifier.glass().height(36.dp).clickable { if (!on) onSelect(t) }.padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title, maxLines = 1, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.widthIn(max = 160.dp),
                )
                Box(Modifier.size(28.dp).clip(CircleShape).clickable { onClose(t) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Schließen", Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
