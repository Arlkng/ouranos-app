package com.ouranos.app.flashcards

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

private val frequencies = listOf(15, 30, 60, 120, 180, 240, 360)
private fun freqLabel(m: Int) = if (m < 60) "$m min" else "${m / 60} h"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotifSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { FlashNotif.load(context) }
    val s by FlashNotif.settings.collectAsState()
    val data by FlashcardStore.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun save(n: NotifSettings) = FlashNotif.save(context, n)
    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) save(s.copy(enabled = true))
        else toast("Autorise les notifications d'Ouranos dans les réglages du téléphone.")
    }
    fun enable() {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (granted) save(s.copy(enabled = true)) else permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cartes en notification") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Recevoir des cartes", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Notifications silencieuses : ni son ni vibration. Le recto s'affiche, « Voir la réponse » montre le verso puis les boutons d'espacement.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = s.enabled, onCheckedChange = { if (it) enable() else save(s.copy(enabled = false)) })
            }
            HorizontalDivider()

            Text("Une carte toutes les", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                frequencies.forEach { m ->
                    FilterChip(selected = s.everyMin == m, onClick = { save(s.copy(everyMin = m)) }, label = { Text(freqLabel(m)) })
                }
            }

            Text("Plage horaire", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                HourStepper("De", s.startHour) { save(s.copy(startHour = it)) }
                Spacer(Modifier.width(16.dp))
                HourStepper("à", s.endHour) { save(s.copy(endHour = it)) }
            }
            Text(
                "En dehors de cette plage, aucune carte n'est envoyée. Android peut décaler l'envoi de quelques minutes pour économiser la batterie.",
                style = MaterialTheme.typography.bodySmall,
            )
            HorizontalDivider()

            Text("Paquets concernés", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = s.deckIds.isEmpty(), onCheckedChange = { save(s.copy(deckIds = emptySet())) })
                Text("Tous les paquets")
            }
            data.decks.forEach { deck ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = deck.id in s.deckIds,
                        onCheckedChange = { on ->
                            save(s.copy(deckIds = if (on) s.deckIds + deck.id else s.deckIds - deck.id))
                        },
                    )
                    Text(deck.name)
                }
            }
            HorizontalDivider()

            Text("Boutons dans la notification (3 au maximum)", style = MaterialTheme.typography.titleSmall)
            Text(
                if (s.buttons.isEmpty()) "Aucun choisi : le plus court, celui du milieu et le plus long sont proposés."
                else "Touche un bouton pour le retirer ou l'ajouter.",
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                data.intervals.forEach { interval ->
                    val on = interval.minutes in s.buttons
                    FilterChip(
                        selected = on,
                        enabled = on || s.buttons.size < 3,
                        onClick = {
                            val next = if (on) s.buttons - interval.minutes else s.buttons + interval.minutes
                            save(s.copy(buttons = next.sorted()))
                        },
                        label = { Text(interval.label) },
                    )
                }
            }
            HorizontalDivider()

            Button(
                onClick = {
                    val granted = Build.VERSION.SDK_INT < 33 ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    if (!granted) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else if (!FlashNotif.showFront(context)) toast("Aucune carte à réviser pour l'instant (ou notifications bloquées).")
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Envoyer une carte maintenant") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HourStepper(label: String, hour: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label)
        IconButton(onClick = { onChange((hour + 23) % 24) }) { Icon(Icons.Filled.Remove, "Moins") }
        Text("${hour} h", style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange((hour + 1) % 24) }) { Icon(Icons.Filled.Add, "Plus") }
    }
}
