package com.ouranos.app.ui

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Disposition des modules (la forme seulement, les couleurs ne changent pas). */
enum class ModuleLayout(val label: String, val columns: Int, val aspect: Float, val row: Boolean, val iconSize: Int) {
    GRID("Grille", 2, 1f, false, 48),
    COMPACT("Grille compacte", 3, 1f, false, 32),
    LIST("Liste", 1, 4.6f, true, 30),
    CARDS("Grandes cartes", 1, 2.6f, true, 52),
}

enum class TileShape(val label: String, val radius: Int) {
    ROUNDED("Arrondies", 16),
    SQUARE("Carrées", 4),
    SOFT("Très arrondies", 30),
}

data class ModuleStyle(
    val layout: ModuleLayout = ModuleLayout.GRID,
    val shape: TileShape = TileShape.ROUNDED,
    /** Mode sombre : fonds presque noirs au lieu du dégradé bleu-violet. */
    val dark: Boolean = false,
)

val LocalModuleStyle = staticCompositionLocalOf { ModuleStyle() }

/** Options de sécurité. */
data class SecurityPrefs(
    /** Demander l'empreinte, le visage ou le code du téléphone pour ouvrir l'appli. */
    val lock: Boolean = false,
    /** Masquer l'appli dans les apps récentes et bloquer les captures d'écran. */
    val privateScreen: Boolean = false,
)

/** Préférences d'affichage, gardées sur le téléphone. */
object AppPrefs {
    private val _security = MutableStateFlow(SecurityPrefs())
    val security: StateFlow<SecurityPrefs> = _security
    private var prefs: android.content.SharedPreferences? = null
    private val _style = MutableStateFlow(ModuleStyle())
    val style: StateFlow<ModuleStyle> = _style

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs = p
        _style.value = ModuleStyle(
            runCatching { ModuleLayout.valueOf(p.getString("layout", null)!!) }.getOrDefault(ModuleLayout.GRID),
            runCatching { TileShape.valueOf(p.getString("shape", null)!!) }.getOrDefault(TileShape.ROUNDED),
            p.getBoolean("dark", false),
        )
        _security.value = SecurityPrefs(p.getBoolean("lock", false), p.getBoolean("private", false))
    }

    fun setLayout(l: ModuleLayout) { _style.value = _style.value.copy(layout = l); save() }
    fun setShape(s: TileShape) { _style.value = _style.value.copy(shape = s); save() }
    fun setDark(d: Boolean) { _style.value = _style.value.copy(dark = d); save() }
    fun setLock(v: Boolean) { _security.value = _security.value.copy(lock = v); save() }
    fun setPrivateScreen(v: Boolean) { _security.value = _security.value.copy(privateScreen = v); save() }

    private fun save() {
        prefs?.edit()?.putString("layout", _style.value.layout.name)?.putString("shape", _style.value.shape.name)?.putBoolean("dark", _style.value.dark)
            ?.putBoolean("lock", _security.value.lock)?.putBoolean("private", _security.value.privateScreen)?.apply()
    }
}
