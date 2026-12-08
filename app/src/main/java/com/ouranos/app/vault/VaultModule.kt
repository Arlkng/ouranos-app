package com.ouranos.app.vault

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ouranos.app.ui.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Verrouillage automatique après ce délai sans toucher l'écran. */
const val AUTO_LOCK_MS = 3 * 60_000L

/** Un coffre déverrouillé : la session (clé en mémoire) et les entrées déchiffrées. */
class OpenVault(val id: String, val session: VaultSession, entries: List<VaultEntry>) {
    val entries = mutableStateListOf<VaultEntry>().apply { addAll(entries) }
    var name by mutableStateOf(session.name)
    var hasRecoveryKey by mutableStateOf(session.hasRecoveryKey)

    /** Chiffre et enregistre (hors du fil principal). */
    suspend fun persist() = withContext(Dispatchers.Default) {
        VaultStore.save(id, session.seal(EntriesJson.encode(entries.toList())))
    }

    fun close() {
        session.close()
        entries.clear()
    }
}

/** Écrans du module. */
sealed interface VaultScreen {
    data object List : VaultScreen
    data object Create : VaultScreen
    data class Unlock(val info: VaultInfo) : VaultScreen
    /** Après ouverture par la clé de récupération : nouveau mot de passe obligatoire. */
    data object ForcedNewPassword : VaultScreen
    data class ShowRecoveryKey(val key: String) : VaultScreen
    data object Entries : VaultScreen
    data class Entry(val id: String?) : VaultScreen
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Module « Coffres » : plusieurs coffres à mots de passe, chacun avec son propre mot de passe.
 * Rien n'est gardé déverrouillé en dehors de ce module : on le quitte, l'appli passe en arrière-plan
 * ou l'écran reste sans contact pendant [AUTO_LOCK_MS] : le coffre se referme et sa clé est effacée.
 */
@Composable
fun VaultModule(onExit: () -> Unit) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf<VaultScreen>(VaultScreen.List) }
    var open by remember { mutableStateOf<OpenVault?>(null) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Vrai pendant qu'un sélecteur de fichiers Android est ouvert (il met l'appli en pause sans qu'on la quitte).
    val picker = remember { PickerFlag() }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            VaultStore.init(context)
            VaultStore.refresh()
        }
    }

    fun lock() {
        open?.close()
        open = null
        SecureClipboard.clear(context)
        // La clé de récupération affichée reste à l'écran le temps de la noter ; tout le reste se referme.
        if (screen is VaultScreen.Entries || screen is VaultScreen.Entry || screen is VaultScreen.ForcedNewPassword) {
            screen = VaultScreen.List
        }
    }

    // Écran protégé : pas de capture d'écran, contenu masqué dans les apps récentes.
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!AppPrefs.security.value.privateScreen) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            lock()
        }
    }

    // Appli en arrière-plan : on verrouille aussitôt.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !picker.active) lock()
            if (event == Lifecycle.Event.ON_START) lastTouch = System.currentTimeMillis()
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    // Inactivité.
    LaunchedEffect(lastTouch, open) {
        if (open == null) return@LaunchedEffect
        delay(AUTO_LOCK_MS)
        if (!picker.active) lock()
    }

    val back: () -> Unit = {
        when (val s = screen) {
            VaultScreen.List -> onExit()
            VaultScreen.Create, is VaultScreen.Unlock -> screen = VaultScreen.List
            VaultScreen.Entries -> lock()
            is VaultScreen.Entry -> screen = VaultScreen.Entries
            // Ces étapes doivent aller au bout : le retour ne les saute pas.
            VaultScreen.ForcedNewPassword, is VaultScreen.ShowRecoveryKey -> Unit
        }
    }
    BackHandler(enabled = screen !is VaultScreen.Entry) { back() }

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    lastTouch = System.currentTimeMillis()
                }
            }
        },
    ) {
        when (val s = screen) {
            VaultScreen.List -> VaultListScreen(
                onBack = onExit,
                onOpen = { screen = VaultScreen.Unlock(it) },
                onCreate = { screen = VaultScreen.Create },
                picker = picker,
            )
            VaultScreen.Create -> CreateVaultScreen(
                onBack = back,
                onCreated = { v, recoveryKey ->
                    open = v
                    screen = recoveryKey?.let { VaultScreen.ShowRecoveryKey(it) } ?: VaultScreen.Entries
                },
            )
            is VaultScreen.Unlock -> UnlockScreen(
                info = s.info,
                onBack = back,
                onUnlocked = { v, viaRecovery ->
                    open = v
                    screen = if (viaRecovery) VaultScreen.ForcedNewPassword else VaultScreen.Entries
                },
            )
            VaultScreen.ForcedNewPassword -> open?.let { v ->
                ForcedNewPasswordScreen(v, onDone = { newKey -> screen = VaultScreen.ShowRecoveryKey(newKey) }, onCancel = { lock() })
            }
            is VaultScreen.ShowRecoveryKey -> RecoveryKeyScreen(s.key, onDone = { screen = if (open != null) VaultScreen.Entries else VaultScreen.List })
            VaultScreen.Entries -> open?.let { v ->
                EntriesScreen(
                    vault = v,
                    picker = picker,
                    onLock = { lock() },
                    onOpenEntry = { screen = VaultScreen.Entry(it) },
                    onNewRecoveryKey = { screen = VaultScreen.ShowRecoveryKey(it) },
                    onDeleted = {
                        v.close()
                        open = null
                        screen = VaultScreen.List
                    },
                )
            }
            is VaultScreen.Entry -> open?.let { v ->
                EntryScreen(vault = v, entryId = s.id, onClose = { screen = VaultScreen.Entries })
            }
        }
    }
}

class PickerFlag {
    var active = false
}
