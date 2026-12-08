package com.ouranos.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Badge
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ouranos.app.allModules

/** Page des versions de l'appli sur GitHub : on y télécharge la dernière version, avec les nouveaux modules. */
const val RELEASES_URL = "https://github.com/Arlkng/ouranos-app/releases/latest"

private val frenchOrder = java.text.Collator.getInstance(java.util.Locale.FRENCH).apply { strength = java.text.Collator.PRIMARY }

/**
 * Bibliothèque ouverte par le bouton + de la page Modules : tous les modules de cette version de l'appli,
 * à ajouter ou retirer de ce téléphone.
 */
@Composable
fun ModuleLibraryDialog(layout: ModulesLayout, onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    // Les modules « nouveaux » à l'ouverture le restent tant que la bibliothèque est ouverte.
    val fresh = remember { allModules.map { it.id }.filterNot { it in layout.known }.toSet() }
    DisposableEffect(Unit) { onDispose { ModulesLayoutStore.markSeen(allModules.map { it.id }) } }
    val installed = layout.installedIds
    val sorted = remember {
        allModules.sortedWith(compareBy<com.ouranos.app.AppModule> { it.id !in fresh }.thenBy(frenchOrder) { it.title })
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(vertical = 16.dp)) {
                Text(
                    "Bibliothèque de modules",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Text(
                    "Choisis les modules à afficher sur ce téléphone.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                Spacer(Modifier.size(8.dp))
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(sorted, key = { it.id }) { m ->
                        val added = m.id in installed
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(m.icon, contentDescription = null, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        layout.names[m.id] ?: m.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (m.id in fresh) Badge { Text("Nouveau") }
                                }
                                Text(m.description, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                            Spacer(Modifier.width(8.dp))
                            if (added) {
                                OutlinedButton(onClick = { ModulesLayoutStore.removeModule(m.id) }) { Text("Retirer") }
                            } else {
                                FilledTonalButton(onClick = { ModulesLayoutStore.addModule(m.id) }) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ajouter")
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                TextButton(onClick = { uri.openUri(RELEASES_URL) }, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Nouveaux modules : dernière version sur GitHub")
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Fermer") }
                }
            }
        }
    }
}
