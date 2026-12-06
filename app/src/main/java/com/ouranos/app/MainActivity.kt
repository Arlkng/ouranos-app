package com.ouranos.app

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ouranos.app.flashcards.FlashcardStore
import com.ouranos.app.notes.NotesStore
import com.ouranos.app.ui.AppLock
import com.ouranos.app.ui.AppPrefs
import com.ouranos.app.ui.LockScreen
import com.ouranos.app.ui.ModulesLayoutStore
import com.ouranos.app.ui.OuranosApp
import com.ouranos.app.ui.RecentModules
import com.ouranos.app.ui.theme.OuranosTheme

class MainActivity : ComponentActivity() {
    /** Vrai tant que l'utilisateur ne s'est pas authentifié (si le verrouillage est activé). */
    private var locked by mutableStateOf(false)
    private var prompting = false
    private var stoppedAt = 0L

    private val credentialLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        prompting = false
        if (result.resultCode == RESULT_OK) locked = false
    }

    private fun unlock() {
        if (prompting) return
        prompting = true
        AppLock.authenticate(
            this,
            fallback = { intent -> credentialLauncher.launch(intent) },
            onSuccess = { prompting = false; locked = false },
        )
        // La fenêtre système peut être annulée sans rappel : on autorise une nouvelle demande peu après.
        window.decorView.postDelayed({ if (locked) prompting = false }, 1500)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FlashcardStore.init(this)
        com.ouranos.app.flashcards.FlashNotif.ensureScheduled(this)
        NotesStore.init(this)
        RecentModules.init(this)
        AppPrefs.init(this)
        ModulesLayoutStore.init(this, allModules.map { it.id })
        locked = AppPrefs.security.value.lock && AppLock.deviceIsSecure(this)
        enableEdgeToEdge()
        setContent {
            val security by AppPrefs.security.collectAsState()
            // Écran privé : rien dans les apps récentes, pas de capture d'écran.
            LaunchedEffect(security.privateScreen) {
                if (security.privateScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            OuranosTheme {
                Box {
                    OuranosApp()
                    if (locked) {
                        LaunchedEffect(Unit) { unlock() }
                        LockScreen(onUnlock = { prompting = false; unlock() }, onLeave = { moveTaskToBack(true) })
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!prompting) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Reverrouille après 30 secondes passées hors de l'appli.
        if (AppPrefs.security.value.lock && stoppedAt > 0 && !prompting &&
            SystemClock.elapsedRealtime() - stoppedAt > 30_000 && AppLock.deviceIsSecure(this)
        ) {
            locked = true
        }
        stoppedAt = 0
    }
}
