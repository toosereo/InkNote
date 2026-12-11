package de.inknote.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.inknote.app.model.Brush
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Ein gespeicherter Lieblingsstift. */
data class PenPreset(val brush: Brush, val color: Int, val width: Float, val opacity: Float) {
    fun encode() = "${brush.ordinal},$color,$width,$opacity"

    companion object {
        fun decode(s: String): PenPreset? = runCatching {
            val p = s.split(",")
            PenPreset(Brush.entries[p[0].toInt()], p[1].toInt(), p[2].toFloat(), p[3].toFloat())
        }.getOrNull()
    }
}

data class AppSettings(
    /** 0 = wie System, 1 = hell, 2 = dunkel */
    val theme: Int = 0,
    val accent: Int = 0,
    val gridView: Boolean = true,
    /** 0 = zuletzt geändert, 1 = Name, 2 = erstellt */
    val sort: Int = 0,
    val stylusOnly: Boolean = false,
    val recentColors: List<Int> = emptyList(),
    val palette: List<Int> = emptyList(),
    val penFavorites: List<PenPreset> = emptyList(),
    val defaultTemplate: Int = 1,
    val autoBackup: Boolean = true,
    val lastBackup: Long = 0,
    val pinHash: String = "",
    val biometric: Boolean = false,
    val twoFingerUndo: Boolean = true,
    val palmGuard: Boolean = true,
    val scribbleErase: Boolean = true,
    val inkLang: String = "de-DE",
    val autoRecognize: Boolean = true,
)

class Settings(private val context: Context) {
    private object K {
        val theme = intPreferencesKey("theme")
        val accent = intPreferencesKey("accent")
        val grid = booleanPreferencesKey("grid")
        val sort = intPreferencesKey("sort")
        val stylusOnly = booleanPreferencesKey("stylusOnly")
        val recent = stringPreferencesKey("recentColors")
        val palette = stringPreferencesKey("palette")
        val penFavs = stringPreferencesKey("penFavs")
        val template = intPreferencesKey("defaultTemplate")
        val autoBackup = booleanPreferencesKey("autoBackup")
        val lastBackup = longPreferencesKey("lastBackup")
        val pin = stringPreferencesKey("pinHash")
        val bio = booleanPreferencesKey("biometric")
        val twoFinger = booleanPreferencesKey("twoFingerUndo")
        val palm = booleanPreferencesKey("palmGuard")
        val scribble = booleanPreferencesKey("scribbleErase")
        val inkLang = stringPreferencesKey("inkLang")
        val autoRec = booleanPreferencesKey("autoRecognize")
    }

    val flow: Flow<AppSettings> = context.store.data.map { p ->
        AppSettings(
            theme = p[K.theme] ?: 0,
            accent = p[K.accent] ?: 0,
            gridView = p[K.grid] ?: true,
            sort = p[K.sort] ?: 0,
            stylusOnly = p[K.stylusOnly] ?: false,
            recentColors = ints(p[K.recent]),
            palette = ints(p[K.palette]),
            penFavorites = (p[K.penFavs] ?: "").split(";").filter { it.isNotBlank() }.mapNotNull { PenPreset.decode(it) },
            defaultTemplate = p[K.template] ?: 1,
            autoBackup = p[K.autoBackup] ?: true,
            lastBackup = p[K.lastBackup] ?: 0,
            pinHash = p[K.pin] ?: "",
            biometric = p[K.bio] ?: false,
            twoFingerUndo = p[K.twoFinger] ?: true,
            palmGuard = p[K.palm] ?: true,
            scribbleErase = p[K.scribble] ?: true,
            inkLang = p[K.inkLang] ?: "de-DE",
            autoRecognize = p[K.autoRec] ?: true,
        )
    }

    suspend fun current(): AppSettings = flow.first()

    private fun ints(s: String?) = (s ?: "").split(",").mapNotNull { it.toIntOrNull() }

    suspend fun setTheme(v: Int) = context.store.edit { it[K.theme] = v }
    suspend fun setAccent(v: Int) = context.store.edit { it[K.accent] = v }
    suspend fun setGrid(v: Boolean) = context.store.edit { it[K.grid] = v }
    suspend fun setSort(v: Int) = context.store.edit { it[K.sort] = v }
    suspend fun setStylusOnly(v: Boolean) = context.store.edit { it[K.stylusOnly] = v }
    suspend fun setDefaultTemplate(v: Int) = context.store.edit { it[K.template] = v }
    suspend fun setAutoBackup(v: Boolean) = context.store.edit { it[K.autoBackup] = v }
    suspend fun setLastBackup(v: Long) = context.store.edit { it[K.lastBackup] = v }
    suspend fun setPinHash(v: String) = context.store.edit { it[K.pin] = v }
    suspend fun setBiometric(v: Boolean) = context.store.edit { it[K.bio] = v }
    suspend fun setTwoFingerUndo(v: Boolean) = context.store.edit { it[K.twoFinger] = v }
    suspend fun setPalmGuard(v: Boolean) = context.store.edit { it[K.palm] = v }
    suspend fun setScribbleErase(v: Boolean) = context.store.edit { it[K.scribble] = v }
    suspend fun setInkLang(v: String) = context.store.edit { it[K.inkLang] = v }
    suspend fun setAutoRecognize(v: Boolean) = context.store.edit { it[K.autoRec] = v }

    suspend fun addRecentColor(c: Int) = context.store.edit {
        val list = (listOf(c) + ints(it[K.recent]).filter { x -> x != c }).take(10)
        it[K.recent] = list.joinToString(",")
    }

    suspend fun setPalette(colors: List<Int>) = context.store.edit { it[K.palette] = colors.joinToString(",") }

    suspend fun setPenFavorites(list: List<PenPreset>) = context.store.edit { it[K.penFavs] = list.joinToString(";") { p -> p.encode() } }
}
