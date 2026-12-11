@file:OptIn(ExperimentalLayoutApi::class)

package de.inknote.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import de.inknote.app.data.AppGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.inknote.app.data.Folder

/** Symbole für Ordner (Index wird in der Datenbank gespeichert – Reihenfolge nicht ändern, nur hinten anfügen). */
val FOLDER_ICONS: List<Pair<ImageVector, String>> = listOf(
    Icons.Rounded.Folder to "Ordner",
    Icons.Rounded.School to "Schule",
    Icons.Rounded.Calculate to "Mathe",
    Icons.Rounded.Translate to "Sprachen",
    Icons.Rounded.AutoStories to "Deutsch",
    Icons.Rounded.Science to "Chemie",
    Icons.Rounded.Biotech to "Biologie",
    Icons.Rounded.Bolt to "Physik",
    Icons.Rounded.Public to "Erdkunde",
    Icons.Rounded.AccountBalance to "Geschichte",
    Icons.Rounded.Palette to "Kunst",
    Icons.Rounded.MusicNote to "Musik",
    Icons.Rounded.SportsSoccer to "Sport",
    Icons.Rounded.Code to "Informatik",
    Icons.Rounded.Psychology to "Psychologie",
    Icons.Rounded.Eco to "Natur",
    Icons.Rounded.Work to "Arbeit",
    Icons.Rounded.Home to "Zuhause",
    Icons.Rounded.Lightbulb to "Ideen",
    Icons.Rounded.Favorite to "Herz",
    Icons.Rounded.Star to "Stern",
    Icons.Rounded.Flag to "Ziele",
    Icons.Rounded.Event to "Termine",
    Icons.Rounded.Archive to "Archiv",
)

/** Ordnerfarben (0 = Akzentfarbe). */
val FOLDER_COLORS = listOf(
    0, 0xFF0A64D6.toInt(), 0xFF5E5CE6.toInt(), 0xFFAF52DE.toInt(), 0xFFE0457B.toInt(), 0xFFE5484D.toInt(),
    0xFFF2811D.toInt(), 0xFFE6B000.toInt(), 0xFF34A853.toInt(), 0xFF1FA39A.toInt(), 0xFF32ADE6.toInt(), 0xFF8E8E93.toInt(), 0xFF3A3A40.toInt(),
)

@Composable
fun folderColor(f: Folder): Color = if (f.color == 0) MaterialTheme.colorScheme.primary else Color(f.color)

fun folderIcon(f: Folder): ImageVector = FOLDER_ICONS.getOrElse(f.icon) { FOLDER_ICONS[0] }.first

/** Symbol-Wert für „eigenes Bild“. */
const val FOLDER_ICON_IMAGE = -1

fun folderImageFile(id: String) = File(AppGraph.repo.coversDir, "folder_$id.png")

/** Kopiert ein Bild als quadratisches Ordnersymbol (max. 512 px). */
fun saveFolderImage(context: Context, uri: Uri, id: String): Boolean = runCatching {
    val bmp = decodeUri(context, uri, 1024) ?: return false
    val side = minOf(bmp.width, bmp.height)
    val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
    val out = if (side > 512) Bitmap.createScaledBitmap(sq, 512, 512, true) else sq
    folderImageFile(id).outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    true
}.getOrDefault(false)

private fun decodeUri(context: Context, uri: Uri, max: Int): Bitmap? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (maxOf(o.outWidth, o.outHeight) / sample > max) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Ordner-Kachel: getönte Fläche mit Symbol – oder das eigene Bild. */
@Composable
fun FolderTile(color: Color, icon: ImageVector, modifier: Modifier, iconSize: Int = 56, image: ImageBitmap? = null) {
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(icon, null, tint = color, modifier = Modifier.size(iconSize.dp))
    }
}

@Composable
fun FolderTile(f: Folder, modifier: Modifier, iconSize: Int = 56) {
    val img = if (f.icon == FOLDER_ICON_IMAGE) loadBitmap(folderImageFile(f.id), 512) else null
    FolderTile(folderColor(f), folderIcon(f), modifier, iconSize, img)
}

/**
 * Ordner anlegen oder gestalten: Name, Farbe, Symbol oder eigenes Bild.
 * [onSave] bekommt Name, Farbe, Symbol und ggf. ein neu gewähltes Bild.
 */
@Composable
fun FolderStyleDialog(
    f: Folder?, onDismiss: () -> Unit,
    onSave: (name: String, color: Int, icon: Int, image: Uri?) -> Unit,
) {
    var name by remember { mutableStateOf(f?.name ?: "") }
    var color by remember { mutableIntStateOf(f?.color ?: 0) }
    var icon by remember { mutableIntStateOf(f?.icon ?: 0) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { picked = uri; icon = FOLDER_ICON_IMAGE }
    }
    val pickedBmp = produceState<ImageBitmap?>(null, picked) {
        value = picked?.let { u -> withContext(Dispatchers.IO) { runCatching { decodeUri(context, u, 512)?.asImageBitmap() }.getOrNull() } }
    }.value
    val savedBmp = if (f != null && f.icon == FOLDER_ICON_IMAGE) loadBitmap(folderImageFile(f.id), 512) else null
    val accent = MaterialTheme.colorScheme.primary
    val shown = if (color == 0) accent else Color(color)
    val img = if (icon == FOLDER_ICON_IMAGE) (pickedBmp ?: savedBmp) else null
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (f == null) "Neuer Ordner" else "Ordner gestalten", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FolderTile(shown, FOLDER_ICONS.getOrElse(icon) { FOLDER_ICONS[0] }.first, Modifier.size(64.dp), 34, img)
                    Spacer(Modifier.width(14.dp))
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f))
                }
                Text("Farbe", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FOLDER_COLORS.forEach { c -> ColorDot(if (c == 0) accent else Color(c), color == c, 34) { color = c } }
                }
                Text("Symbol", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FOLDER_ICONS.forEachIndexed { i, (v, label) ->
                        val on = i == icon
                        Box(
                            Modifier.size(46.dp).clip(CircleShape)
                                .background(if (on) shown.copy(alpha = 0.18f) else Color.Transparent)
                                .border(if (on) 2.dp else 0.dp, if (on) shown else Color.Transparent, CircleShape)
                                .clickable { icon = i },
                            contentAlignment = Alignment.Center,
                        ) { Icon(v, label, tint = if (on) shown else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp)) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Eigenes Bild als Symbol")
                    }
                    if (icon == FOLDER_ICON_IMAGE) TextButton(onClick = { icon = 0; picked = null }) { Text("Bild entfernen") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim().ifBlank { f?.name ?: "Neuer Ordner" }, color, icon, picked) }) { Text(if (f == null) "Erstellen" else "Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
