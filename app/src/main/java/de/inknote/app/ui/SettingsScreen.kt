@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package de.inknote.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.inknote.app.data.AppGraph
import de.inknote.app.data.AppSettings
import de.inknote.app.model.PageStyle
import de.inknote.app.model.Template
import kotlinx.coroutines.launch

/** Zusätzliche Einstellungs-Blöcke aus späteren Ausbaustufen (Sicherheit, Backup, Schriften). */
object SettingsHooks {
    val sections = ArrayList<@Composable (AppSettings) -> Unit>()
}

@Composable
fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.padding(top = 6.dp))
            content()
        }
    }
}

@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun SettingsScreen(s: AppSettings) {
    val scope = rememberCoroutineScope()
    val st = AppGraph.settings
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Einstellungen", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SettingsCard("Darstellung") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf("Wie System", "Hell", "Dunkel").forEachIndexed { i, l ->
                        SegmentedButton(s.theme == i, { scope.launch { st.setTheme(i) } }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) }
                    }
                }
                SectionLabel("Akzentfarbe")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ACCENTS.forEachIndexed { i, a ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            ColorDot(a.light, s.accent == i, 36) { scope.launch { st.setAccent(i) } }
                            Text(a.name, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            SettingsCard("Schreiben") {
                SwitchRow("Nur Stift zeichnet", "Finger verschieben und zoomen nur. Wird automatisch aktiv, sobald ein Stift erkannt wird.", s.stylusOnly) { scope.launch { st.setStylusOnly(it) } }
                SwitchRow("Zwei-Finger-Tippen macht rückgängig", null, s.twoFingerUndo) { scope.launch { st.setTwoFingerUndo(it) } }
                SwitchRow("Durchkritzeln löscht", "Mit dem Stift hin und her über etwas kritzeln – das Darunterliegende wird gelöscht (Rückgängig holt es zurück).", s.scribbleErase) { scope.launch { st.setScribbleErase(it) } }
                SwitchRow("Handballen-Schutz", "Solange der Stift in der Nähe ist, reagieren Knöpfe und Regler nicht auf Finger oder die Hand.", s.palmGuard) { scope.launch { st.setPalmGuard(it) } }
                Text(
                    "Tipp: Stift am Ende eines Strichs kurz still halten macht ihn zur geraden Linie.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                )
            }
            SettingsCard("Meine Handschrift") {
                var setup by remember { mutableStateOf(false) }
                Text(
                    "Zeichne jeden Buchstaben bis zu 3-mal. Danach kannst du im Editor über „Mehr → Text in Handschrift“ getippten Text in deine eigene Schrift umwandeln.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.Button(onClick = { setup = true }, modifier = Modifier.padding(top = 8.dp)) { Text("Buchstaben zeichnen") }
                if (setup) HandFontSetup(onClose = { setup = false })
            }
            SettingsCard("Standard-Papier für neue Notizen") {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Template.builtIn.size) { i ->
                        val t = Template.builtIn[i]
                        TemplatePreview(PageStyle(t), false, s.defaultTemplate == t.ordinal, t.label) { scope.launch { st.setDefaultTemplate(t.ordinal) } }
                    }
                }
            }
            SettingsHooks.sections.forEach { it(s) }
            SettingsCard("KI-Funktionen") {
                Text(
                    "Zusammenfassen, Erklären, Rechtschreibung, Strukturieren sowie Lernkarten und Quizfragen automatisch erzeugen sind noch nicht verfügbar. " +
                        "Dafür bräuchte InkNote einen Server mit einem Sprachmodell. Alles andere funktioniert komplett offline.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingsCard("Über InkNote") {
                Text("Version 0.4 · Alle Daten bleiben auf diesem Gerät.", style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.padding(bottom = 40.dp))
        }
    }
}
