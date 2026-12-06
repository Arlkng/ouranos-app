package com.ouranos.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Switch
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ouranos.app.allModules
import com.ouranos.app.ui.theme.Glow
import com.ouranos.app.ui.theme.SkyBackground

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreferencesScreen(onBack: () -> Unit) {
    val style by AppPrefs.style.collectAsState()
    val security by AppPrefs.security.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var noScreenLock by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (noScreenLock) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { noScreenLock = false },
            text = { Text("Ton téléphone n'a pas de code, de schéma ou de mot de passe. Configure-en un dans les réglages Android pour pouvoir verrouiller Ouranos.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { noScreenLock = false }) { Text("OK") } },
        )
    }
    val layout by ModulesLayoutStore.state.collectAsState()
    SkyBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    title = { Text("Préférences") },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                )
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Apparence", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Glow)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().clickable { AppPrefs.setDark(!style.dark) },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DarkMode, contentDescription = null, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Mode sombre", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text("Fonds presque noirs à la place du dégradé bleu-violet", style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCD9FF))
                        }
                        Switch(checked = style.dark, onCheckedChange = { AppPrefs.setDark(it) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Sécurité", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Glow)
                SwitchCard(
                    icon = Icons.Filled.Fingerprint,
                    title = "Verrouiller l'appli",
                    subtitle = "Empreinte, visage ou code du téléphone à l'ouverture et après 30 s d'absence",
                    checked = security.lock,
                    onChange = { on ->
                        if (on && !AppLock.deviceIsSecure(context)) noScreenLock = true else AppPrefs.setLock(on)
                    },
                )
                SwitchCard(
                    icon = Icons.Filled.VisibilityOff,
                    title = "Écran privé",
                    subtitle = "Masque le contenu dans les apps récentes et bloque les captures d'écran",
                    checked = security.privateScreen,
                    onChange = { AppPrefs.setPrivateScreen(it) },
                )
                Spacer(Modifier.height(8.dp))
                Text("Sauvegarde", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Glow)
                BackupSection()
                Spacer(Modifier.height(8.dp))
                Text("Présentation des modules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Glow)
                ModuleLayout.entries.forEach { l ->
                    val icon = when (l) {
                        ModuleLayout.GRID -> Icons.Filled.GridView
                        ModuleLayout.COMPACT -> Icons.Filled.ViewModule
                        ModuleLayout.LIST -> Icons.AutoMirrored.Filled.ViewList
                        ModuleLayout.CARDS -> Icons.Filled.ViewAgenda
                    }
                    val description = when (l) {
                        ModuleLayout.GRID -> "2 grandes tuiles par ligne"
                        ModuleLayout.COMPACT -> "3 petites tuiles par ligne"
                        ModuleLayout.LIST -> "Une ligne fine par module"
                        ModuleLayout.CARDS -> "Une large carte par module"
                    }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.fillMaxWidth().clickable { AppPrefs.setLayout(l) },
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = style.layout == l, onClick = { AppPrefs.setLayout(l) })
                            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.size(12.dp))
                            Column {
                                Text(l.label, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(description, style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCD9FF))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Forme des tuiles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Glow)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TileShape.entries.forEach { s ->
                        FilterChip(selected = style.shape == s, onClick = { AppPrefs.setShape(s) }, label = { Text(s.label) })
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Aperçu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Glow)
                // Aperçu avec les vrais modules, leurs noms et leurs couleurs.
                CompositionLocalProvider(LocalModuleStyle provides style) {
                    val sample = allModules.take(if (style.layout.columns == 1) 3 else style.layout.columns * 2)
                    sample.chunked(style.layout.columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { m ->
                                val bg = layout.colors["m:${m.id}"]?.let { Color(it.toInt()) } ?: TileGray
                                val fg = if (bg.luminance() > 0.45f) Color(0xFF15183F) else Color.White
                                Column(Modifier.weight(1f)) {
                                    TileCard(false, bg, onClick = {}) {
                                        TileLabel(layout.names[m.id] ?: m.title) {
                                            Icon(m.icon, contentDescription = null, tint = fg, modifier = Modifier.size(style.layout.iconSize.dp))
                                        }
                                    }
                                }
                            }
                            repeat(style.layout.columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Text(
                    "La présentation ne change que la forme des modules : leurs couleurs et leur contenu restent les mêmes.",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCD9FF),
                )
            }
        }
    }
}

@Composable
private fun BackupSection() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var choosingExport by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var restoring by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<org.json.JSONObject?>(null) }
    var exportIds by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(Backup.parts.map { it.id }.toSet()) }
    var message by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }

    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            runCatching {
                val text = Backup.create(context, exportIds)
                context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
            }.onSuccess { message = "Sauvegarde enregistrée." }.onFailure { message = "La sauvegarde a échoué." }
        }
    }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri: android.net.Uri? ->
        if (uri != null) {
            val backup = runCatching { Backup.parse(String(readLimited(context, uri, Backup.MAX_FILE), Charsets.UTF_8)) }.getOrNull()
            if (backup == null || Backup.partsIn(backup).isEmpty()) message = "Ce fichier n'est pas une sauvegarde Ouranos."
            else restoring = backup
        }
    }

    SwitchlessCard(
        icon = Icons.Filled.Save,
        title = "Créer une sauvegarde",
        subtitle = "Enregistre tout ou une partie des modules dans un fichier sur le téléphone",
        onClick = { choosingExport = true },
    )
    SwitchlessCard(
        icon = Icons.Filled.Restore,
        title = "Restaurer une sauvegarde",
        subtitle = "Remplace les données des modules choisis par celles du fichier",
        onClick = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
    )
    Text(
        "Le fichier n'est pas chiffré : range-le dans un endroit sûr.",
        style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCD9FF),
    )

    if (choosingExport) {
        PartsDialog(
            title = "Créer une sauvegarde",
            info = "Choisis les modules à sauvegarder.",
            parts = Backup.parts,
            confirm = "Enregistrer",
            onDismiss = { choosingExport = false },
        ) { ids ->
            choosingExport = false
            exportIds = ids
            val suffix = if (ids.size == Backup.parts.size) "complete" else ids.joinToString("-")
            exportLauncher.launch("ouranos-sauvegarde-$suffix-${java.time.LocalDate.now()}.json")
        }
    }
    restoring?.let { backup ->
        PartsDialog(
            title = "Restaurer",
            info = "Sauvegarde du ${backup.optString("createdAt").replace('T', ' ').take(16)}. " +
                "Les données actuelles des modules cochés seront remplacées, puis l'appli redémarrera.",
            parts = Backup.partsIn(backup),
            confirm = "Restaurer",
            onDismiss = { restoring = null },
        ) { ids ->
            restoring = null
            runCatching { Backup.restore(context, backup, ids) }.onFailure { message = "La restauration a échoué." }
        }
    }
    message?.let {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(it) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun PartsDialog(
    title: String,
    info: String,
    parts: List<BackupPart>,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var chosen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(parts.map { it.id }.toSet()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(info, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                    chosen = if (chosen.size == parts.size) emptySet() else parts.map { it.id }.toSet()
                }) {
                    androidx.compose.material3.Checkbox(checked = chosen.size == parts.size, onCheckedChange = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Tout", fontWeight = FontWeight.SemiBold)
                }
                parts.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        chosen = if (p.id in chosen) chosen - p.id else chosen + p.id
                    }) {
                        androidx.compose.material3.Checkbox(checked = p.id in chosen, onCheckedChange = null)
                        Spacer(Modifier.size(8.dp))
                        Text(p.label)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = chosen.isNotEmpty(), onClick = { onConfirm(chosen) }) { Text(confirm) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun SwitchlessCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCD9FF))
            }
        }
    }
}

@Composable
private fun SwitchCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f), contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) },
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFDCD9FF))
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}
