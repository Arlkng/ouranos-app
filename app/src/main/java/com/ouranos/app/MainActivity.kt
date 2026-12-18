package com.ouranos.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.ouranos.app.flashcards.FlashNotif
import com.ouranos.app.flashcards.FlashcardStore
import com.ouranos.app.notes.NotesStore
import com.ouranos.app.ui.AppPrefs
import com.ouranos.app.ui.ModulesLayoutStore
import com.ouranos.app.ui.OuranosApp
import com.ouranos.app.ui.RecentModules
import com.ouranos.app.ui.theme.OuranosTheme
import com.ouranos.app.vault.VaultStore
import com.ouranos.app.sedation.SedationStore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FlashcardStore.init(this)
        FlashNotif.ensureScheduled(this)
        NotesStore.init(this)
        RecentModules.init(this)
        AppPrefs.init(this)
        VaultStore.init(this)
        SedationStore.init(this)
        ModulesLayoutStore.init(this, allModules.map { it.id })
        enableEdgeToEdge()
        setContent {
            val security by AppPrefs.security.collectAsState()
            // Écran privé : rien dans les apps récentes, pas de capture d'écran.
            LaunchedEffect(security.privateScreen) {
                if (security.privateScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            OuranosTheme { OuranosApp() }
        }
    }
}
