package com.ouranos.app.vault

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ouranos.app.ui.readLimited
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Longueur minimale du mot de passe d'un coffre. */
const val MIN_PASSWORD_LENGTH = 12

/** Entropie minimale estimée (bits) pour accepter le mot de passe d'un coffre. */
const val MIN_PASSWORD_BITS = 60.0

private val frenchOrder = java.text.Collator.getInstance(java.util.Locale.FRENCH).apply { strength = java.text.Collator.PRIMARY }

// --- Éléments communs --------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VaultTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
        },
        actions = { actions() },
    )
}

/** Champ de mot de passe masqué, avec bouton pour l'afficher. */
@Composable
fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    monospace: Boolean = false,
    trailingExtra: @Composable () -> Unit = {},
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        // Clavier « mot de passe » : pas de suggestions ni d'apprentissage des mots tapés.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }, onGo = { onDone() }),
        textStyle = if (monospace) MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyLarge,
        trailingIcon = {
            Row {
                trailingExtra()
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (visible) "Masquer" else "Afficher")
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

private data class Strength(val label: String, val color: Color, val fraction: Float)

private fun strengthOf(password: String): Strength {
    val bits = estimateBits(password)
    return when {
        bits < 40 -> Strength("Très faible", Color(0xFFE53935), 0.15f)
        bits < MIN_PASSWORD_BITS -> Strength("Faible", Color(0xFFFF7043), 0.35f)
        bits < 80 -> Strength("Correct", Color(0xFFFFCA28), 0.6f)
        bits < 100 -> Strength("Fort", Color(0xFF66BB6A), 0.8f)
        else -> Strength("Très fort", Color(0xFF26A69A), 1f)
    }
}

@Composable
private fun StrengthBar(password: String) {
    if (password.isEmpty()) return
    val s = strengthOf(password)
    Column(Modifier.fillMaxWidth()) {
        LinearProgressIndicator(progress = { s.fraction }, color = s.color, modifier = Modifier.fillMaxWidth().height(6.dp))
        Text("Solidité : ${s.label}", color = s.color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Règles pour un nouveau mot de passe de coffre ; renvoie le problème, ou null s'il est accepté. */
fun newPasswordProblem(password: String, confirm: String): String? = when {
    password.length < MIN_PASSWORD_LENGTH -> "Au moins $MIN_PASSWORD_LENGTH caractères."
    estimateBits(password) < MIN_PASSWORD_BITS -> "Trop prévisible : mélange majuscules, chiffres, symboles, ou utilise une phrase de plusieurs mots."
    confirm != password -> "Les deux mots de passe ne correspondent pas."
    else -> null
}

/** Nouveau mot de passe + confirmation + jauge de solidité. */
@Composable
private fun NewPasswordFields(password: String, onPassword: (String) -> Unit, confirm: String, onConfirm: (String) -> Unit, onDone: () -> Unit) {
    SecretField(password, onPassword, "Mot de passe du coffre")
    StrengthBar(password)
    SecretField(confirm, onConfirm, "Confirmer le mot de passe", imeAction = ImeAction.Done, onDone = onDone)
    if (password.isNotEmpty()) {
        newPasswordProblem(password, confirm)?.let {
            if (confirm.isNotEmpty() || it != "Les deux mots de passe ne correspondent pas.") {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Working(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        Text(text)
    }
}

private fun Throwable.userMessage() = when (this) {
    is OutOfMemoryError -> "Pas assez de mémoire pour cette opération."
    is VaultException -> message ?: "Erreur"
    else -> message ?: "Erreur inattendue"
}

// --- Liste des coffres ---------------------------------------------------------

@Composable
fun VaultListScreen(onBack: () -> Unit, onOpen: (VaultInfo) -> Unit, onCreate: () -> Unit, picker: PickerFlag) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vaults by VaultStore.vaults.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VaultInfo?>(null) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        picker.active = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val msg = try {
                val bytes = withContext(Dispatchers.IO) { readLimited(context, uri, 20L * 1024 * 1024) }
                if (!SealedVault.isVaultFile(bytes)) {
                    "Ce fichier n'est pas un coffre Ouranos exporté. Pour un coffre.vault du gestionnaire Python, ouvre un coffre puis « Importer depuis Python »."
                } else {
                    val name = withContext(Dispatchers.IO) { VaultStore.importExported(bytes) }
                    "Coffre « $name » ajouté. Il s'ouvre avec son mot de passe d'origine."
                }
            } catch (e: Exception) {
                e.userMessage()
            }
            snackbar.showSnackbar(msg)
        }
    }

    Scaffold(
        topBar = {
            VaultTopBar("Coffres", onBack) {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Importer un coffre exporté") }, onClick = {
                        menu = false
                        picker.active = true
                        importLauncher.launch(arrayOf("*/*"))
                    })
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onCreate, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Nouveau coffre") })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (vaults.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Shield, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Aucun coffre pour l'instant", style = MaterialTheme.typography.titleMedium)
                            Text("Crée autant de coffres que tu veux (perso, travail, banque…), chacun avec son propre mot de passe.")
                        }
                    }
                }
            }
            items(vaults, key = { it.id }) { v ->
                Card(
                    Modifier.fillMaxWidth().clickable { if (v.error == null) onOpen(v) else deleting = v },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (v.error == null) Icons.Filled.Lock else Icons.Filled.Warning, null,
                            tint = if (v.error == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(v.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                v.error ?: if (v.hasRecoveryKey) "Clé de récupération créée" else "Sans clé de récupération",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (v.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Chiffrement AES-256-GCM, mot de passe dérivé par Argon2id, fichiers liés à la puce sécurisée du téléphone. " +
                        "Verrouillage dès que tu quittes le module, que l'appli passe en arrière-plan ou après ${AUTO_LOCK_MS / 60_000} min sans toucher l'écran.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }

    deleting?.let { v ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Coffre illisible") },
            text = { Text("${v.error}\n\nSupprimer ce fichier du téléphone ? Son contenu sera perdu, sauf si tu l'as exporté.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch(Dispatchers.IO) { VaultStore.delete(v.id) }
                }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Annuler") } },
        )
    }
}

// --- Création ------------------------------------------------------------------

@Composable
fun CreateVaultScreen(onBack: () -> Unit, onCreated: (OpenVault, String?) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var withRecovery by remember { mutableStateOf(true) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = VaultSession.validName(name) && newPasswordProblem(password, confirm) == null

    fun create() {
        if (!valid || working) return
        working = true
        error = null
        scope.launch {
            try {
                val (vault, key) = withContext(Dispatchers.Default) {
                    val session = VaultSession.create(name, password)
                    val key = if (withRecovery) session.createRecoveryKey() else null
                    val v = OpenVault(newId(), session, emptyList())
                    v.persist()
                    v to key
                }
                password = ""
                confirm = ""
                onCreated(vault, key)
            } catch (e: Throwable) {
                error = e.userMessage()
                working = false
            }
        }
    }

    Scaffold(topBar = { VaultTopBar("Nouveau coffre", onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(name, { name = it.take(60) }, label = { Text("Nom du coffre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text(
                "Ce mot de passe ne peut pas être retrouvé : sans lui (ni clé de récupération), le coffre est perdu. " +
                    "Une phrase de 4 ou 5 mots au hasard est à la fois solide et facile à retenir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NewPasswordFields(password, { password = it }, confirm, { confirm = it }, onDone = ::create)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { withRecovery = !withRecovery }) {
                Checkbox(withRecovery, { withRecovery = it })
                Text("Créer une clé de récupération en cas d'oubli (recommandé)")
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (working) Working("Chiffrement du coffre…")
            else Button(onClick = ::create, enabled = valid, modifier = Modifier.fillMaxWidth()) { Text("Créer le coffre") }
        }
    }
}

// --- Déverrouillage --------------------------------------------------------------

@Composable
fun UnlockScreen(info: VaultInfo, onBack: () -> Unit, onUnlocked: (OpenVault, Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var secret by remember { mutableStateOf("") }
    var useRecovery by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var waitMs by remember { mutableLongStateOf(VaultStore.waitMs(info.id)) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(waitMs > 0) {
        while (waitMs > 0) {
            delay(1000)
            waitMs = VaultStore.waitMs(info.id)
        }
    }
    LaunchedEffect(useRecovery) { runCatching { focus.requestFocus() } }

    fun unlock() {
        if (secret.isEmpty() || working || waitMs > 0) return
        working = true
        error = null
        val typed = secret
        scope.launch {
            try {
                val vault = withContext(Dispatchers.Default) {
                    val sealed = VaultStore.load(info.id)
                    val (session, plain) = if (useRecovery) sealed.openWithRecoveryKey(typed) else sealed.open(typed)
                    try {
                        OpenVault(info.id, session, EntriesJson.decode(plain))
                    } catch (e: Exception) {
                        session.close()
                        throw VaultException("Contenu du coffre illisible.")
                    } finally {
                        plain.fill(0)
                    }
                }
                VaultStore.recordSuccess(info.id)
                secret = ""
                onUnlocked(vault, useRecovery)
            } catch (e: WrongSecretException) {
                VaultStore.recordFailure(info.id)
                val n = VaultStore.failures(info.id)
                error = e.message + if (n >= 3) " ($n essais ratés : attente imposée avant le suivant.)" else ""
                waitMs = VaultStore.waitMs(info.id)
                secret = ""
                working = false
            } catch (e: Throwable) {
                error = e.userMessage()
                working = false
            }
        }
    }

    Scaffold(topBar = { VaultTopBar(info.name, onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Lock, null, Modifier.size(56.dp).padding(top = 8.dp), tint = MaterialTheme.colorScheme.primary)
            Text(if (useRecovery) "Saisis ta clé de récupération" else "Coffre verrouillé", style = MaterialTheme.typography.titleMedium)
            SecretField(
                secret, { secret = it }, if (useRecovery) "Clé de récupération" else "Mot de passe",
                modifier = Modifier.focusRequester(focus), imeAction = ImeAction.Go, onDone = ::unlock, monospace = useRecovery,
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
            when {
                working -> Working("Déverrouillage…")
                waitMs > 0 -> Text("Nouvel essai possible dans ${(waitMs + 999) / 1000} s", color = MaterialTheme.colorScheme.error)
                else -> Button(onClick = ::unlock, enabled = secret.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Déverrouiller") }
            }
            if (info.hasRecoveryKey) {
                TextButton(onClick = { useRecovery = !useRecovery; secret = ""; error = null }) {
                    Text(if (useRecovery) "Utiliser le mot de passe" else "Mot de passe oublié ? Utiliser la clé de récupération")
                }
            }
        }
    }
}

/** Après ouverture avec la clé de récupération : nouveau mot de passe, puis nouvelle clé (l'ancienne a servi). */
@Composable
fun ForcedNewPasswordScreen(vault: OpenVault, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        if (newPasswordProblem(password, confirm) != null || working) return
        working = true
        scope.launch {
            try {
                val key = withContext(Dispatchers.Default) {
                    vault.session.changePassword(password)
                    vault.session.createRecoveryKey().also { vault.persist() }
                }
                vault.hasRecoveryKey = true
                onDone(key)
            } catch (e: Throwable) {
                error = e.userMessage()
                working = false
            }
        }
    }

    Scaffold(topBar = { VaultTopBar("Nouveau mot de passe", onCancel) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Clé acceptée. Choisis un nouveau mot de passe pour « ${vault.name} ». Une nouvelle clé de récupération remplacera celle que tu viens d'utiliser.")
            NewPasswordFields(password, { password = it }, confirm, { confirm = it }, onDone = ::save)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (working) Working("Chiffrement…")
            else Button(onClick = ::save, enabled = newPasswordProblem(password, confirm) == null, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer") }
        }
    }
}

@Composable
fun RecoveryKeyScreen(key: String, onDone: () -> Unit) {
    var noted by remember { mutableStateOf(false) }
    Scaffold(topBar = { VaultTopBar("Clé de récupération", null) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(Icons.Filled.Key, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Text(
                    key.split("-").chunked(4).joinToString("\n") { it.joinToString("-") },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
            Text("Note-la sur papier et range-la en lieu sûr, hors du téléphone. Elle ouvre ce coffre si tu oublies son mot de passe.")
            Text(
                "Elle ne sera plus jamais affichée. Ne la photographie pas et ne la copie pas dans une note : quelqu'un qui la trouve peut ouvrir le coffre.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { noted = !noted }) {
                Checkbox(noted, { noted = it })
                Text("Je l'ai notée en lieu sûr")
            }
            Button(onClick = onDone, enabled = noted, modifier = Modifier.fillMaxWidth()) { Text("Continuer") }
        }
    }
}

// --- Contenu d'un coffre ------------------------------------------------------------

@Composable
fun EntriesScreen(
    vault: OpenVault,
    picker: PickerFlag,
    onLock: () -> Unit,
    onOpenEntry: (String?) -> Unit,
    onNewRecoveryKey: (String) -> Unit,
    onDeleted: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var pythonFile by remember { mutableStateOf<ByteArray?>(null) }

    fun say(msg: String) = scope.launch { snackbar.showSnackbar(msg) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        picker.active = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val bytes = VaultStore.exportBytes(vault.id)
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                }
                say("Coffre exporté. Le fichier s'ouvre seulement avec le mot de passe du coffre.")
            } catch (e: Exception) {
                say(e.userMessage())
            }
        }
    }
    val pythonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        picker.active = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                pythonFile = withContext(Dispatchers.IO) { readLimited(context, uri, 20L * 1024 * 1024) }
                dialog = "python"
            } catch (e: Exception) {
                say(e.userMessage())
            }
        }
    }

    val shown = remember(query, vault.entries.toList()) {
        val q = query.trim()
        vault.entries
            .filter { q.isEmpty() || it.title.contains(q, true) || it.username.contains(q, true) || it.url.contains(q, true) }
            .sortedWith(compareBy(frenchOrder) { it.title })
    }

    Scaffold(
        topBar = {
            VaultTopBar(vault.name, onLock) {
                IconButton(onClick = onLock) { Icon(Icons.Filled.Lock, contentDescription = "Verrouiller") }
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Plus") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf(
                        "Générateur de mot de passe" to "generator",
                        "Changer le mot de passe du coffre" to "password",
                        (if (vault.hasRecoveryKey) "Nouvelle clé de récupération" else "Créer une clé de récupération") to "recovery",
                        "Renommer le coffre" to "rename",
                        "Importer depuis le gestionnaire Python" to "python-pick",
                        "Exporter (sauvegarde)" to "export",
                        "Supprimer le coffre" to "delete",
                    ).forEach { (label, action) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = {
                            menu = false
                            when (action) {
                                "export" -> {
                                    picker.active = true
                                    exportLauncher.launch("${vault.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "_")}.coffre")
                                }
                                "python-pick" -> {
                                    picker.active = true
                                    pythonLauncher.launch(arrayOf("*/*"))
                                }
                                else -> dialog = action
                            }
                        })
                    }
                }
            }
        },
        floatingActionButton = { FloatingActionButton(onClick = { onOpenEntry(null) }) { Icon(Icons.Filled.Add, contentDescription = "Nouvelle entrée") } },
        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it) } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text("Rechercher") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (vault.entries.isEmpty()) {
                Text(
                    "Coffre vide. Appuie sur + pour ajouter un identifiant.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { it.id }) { e ->
                    Card(Modifier.fillMaxWidth().clickable { onOpenEntry(e.id) }) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.title.ifBlank { "(sans titre)" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (e.username.isNotEmpty()) {
                                    Text(e.username, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (e.password.isNotEmpty()) {
                                IconButton(onClick = {
                                    SecureClipboard.copy(context, "Mot de passe", e.password)
                                    say("Mot de passe copié (effacé dans ${SecureClipboard.CLEAR_SECONDS} s)")
                                }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copier le mot de passe") }
                            }
                        }
                    }
                }
            }
        }
    }

    when (dialog) {
        "generator" -> GeneratorDialog(onDismiss = { dialog = null }, onUse = null)
        "password" -> ChangePasswordDialog(vault, onDismiss = { dialog = null }, onDone = { dialog = null; say("Mot de passe du coffre changé.") })
        "recovery" -> ConfirmWithPasswordDialog(
            vault = vault,
            title = if (vault.hasRecoveryKey) "Nouvelle clé de récupération" else "Créer une clé de récupération",
            text = if (vault.hasRecoveryKey) "L'ancienne clé ne fonctionnera plus." else "Elle permet d'ouvrir le coffre en cas d'oubli du mot de passe.",
            confirmLabel = "Créer",
            onDismiss = { dialog = null },
            action = { vault.session.createRecoveryKey().also { vault.persist() } },
            onDone = { key ->
                dialog = null
                vault.hasRecoveryKey = true
                onNewRecoveryKey(key)
            },
        )
        "rename" -> RenameDialog(vault, onDismiss = { dialog = null })
        "delete" -> ConfirmWithPasswordDialog(
            vault = vault,
            title = "Supprimer « ${vault.name} » ?",
            text = "Toutes ses entrées seront effacées de ce téléphone. Impossible d'annuler.",
            confirmLabel = "Supprimer",
            danger = true,
            onDismiss = { dialog = null },
            action = { withContext(Dispatchers.IO) { VaultStore.delete(vault.id) } },
            onDone = {
                dialog = null
                onDeleted()
            },
        )
        "python" -> pythonFile?.let { raw ->
            PythonImportDialog(vault, raw, onDismiss = { dialog = null; pythonFile = null }, onDone = { n ->
                dialog = null
                pythonFile = null
                say("$n entrée(s) importée(s).")
            })
        }
    }
}

/** Demande le mot de passe actuel avant une action sensible. */
@Composable
private fun <T> ConfirmWithPasswordDialog(
    vault: OpenVault,
    title: String,
    text: String,
    confirmLabel: String,
    danger: Boolean = false,
    onDismiss: () -> Unit,
    action: suspend () -> T,
    onDone: (T) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun go() {
        if (password.isEmpty() || working) return
        working = true
        error = null
        scope.launch {
            try {
                val ok = withContext(Dispatchers.Default) { vault.session.checkPassword(password) }
                if (!ok) {
                    error = "Mot de passe incorrect."
                    working = false
                    return@launch
                }
                onDone(withContext(Dispatchers.Default) { action() })
            } catch (e: Throwable) {
                error = e.userMessage()
                working = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text)
                SecretField(password, { password = it }, "Mot de passe actuel du coffre", imeAction = ImeAction.Done, onDone = ::go)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (working) Working("Vérification…")
            }
        },
        confirmButton = {
            TextButton(onClick = ::go, enabled = password.isNotEmpty() && !working) {
                Text(confirmLabel, color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text("Annuler") } },
    )
}

@Composable
private fun ChangePasswordDialog(vault: OpenVault, onDismiss: () -> Unit, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = current.isNotEmpty() && newPasswordProblem(password, confirm) == null

    fun go() {
        if (!valid || working) return
        working = true
        error = null
        scope.launch {
            try {
                val ok = withContext(Dispatchers.Default) {
                    vault.session.checkPassword(current) && run {
                        vault.session.changePassword(password)
                        vault.persist()
                        true
                    }
                }
                if (ok) onDone() else {
                    error = "Mot de passe actuel incorrect."
                    working = false
                }
            } catch (e: Throwable) {
                error = e.userMessage()
                working = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Changer le mot de passe") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SecretField(current, { current = it }, "Mot de passe actuel")
                NewPasswordFields(password, { password = it }, confirm, { confirm = it }, onDone = ::go)
                if (vault.hasRecoveryKey) Text("Ta clé de récupération reste valable.", style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (working) Working("Chiffrement…")
            }
        },
        confirmButton = { TextButton(onClick = ::go, enabled = valid && !working) { Text("Changer") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text("Annuler") } },
    )
}

@Composable
private fun RenameDialog(vault: OpenVault, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(vault.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renommer le coffre") },
        text = { OutlinedTextField(name, { name = it.take(60) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(enabled = VaultSession.validName(name), onClick = {
                vault.session.rename(name)
                vault.name = vault.session.name
                scope.launch { runCatching { vault.persist() } }
                onDismiss()
            }) { Text("Renommer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun PythonImportDialog(vault: OpenVault, raw: ByteArray, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun go() {
        if (password.isEmpty() || working) return
        working = true
        error = null
        scope.launch {
            try {
                val imported = withContext(Dispatchers.Default) {
                    val plain = PythonVault.decrypt(raw, password)
                    try {
                        EntriesJson.decodePython(plain)
                    } catch (e: Exception) {
                        throw VaultException("Contenu du coffre Python illisible.")
                    } finally {
                        plain.fill(0)
                    }
                }
                // Même site déjà présent (sans tenir compte des majuscules) : l'entrée importée le remplace.
                imported.forEach { e ->
                    val i = vault.entries.indexOfFirst { it.title.equals(e.title, ignoreCase = true) }
                    if (i >= 0) vault.entries[i] = e.copy(id = vault.entries[i].id, url = vault.entries[i].url, notes = vault.entries[i].notes)
                    else vault.entries += e
                }
                vault.persist()
                raw.fill(0)
                onDone(imported.size)
            } catch (e: Throwable) {
                error = e.userMessage()
                working = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("Importer depuis Python") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Mot de passe maître du fichier coffre.vault. Les sites déjà présents dans ce coffre seront remplacés.")
                SecretField(password, { password = it }, "Mot de passe maître Python", imeAction = ImeAction.Done, onDone = ::go)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (working) Working("Déchiffrement…")
            }
        },
        confirmButton = { TextButton(onClick = ::go, enabled = password.isNotEmpty() && !working) { Text("Importer") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text("Annuler") } },
    )
}

// --- Générateur ---------------------------------------------------------------------

@Composable
fun GeneratorDialog(onDismiss: () -> Unit, onUse: ((String) -> Unit)?) {
    val context = LocalContext.current
    var options by remember { mutableStateOf(GeneratorOptions()) }
    var value by remember { mutableStateOf(generatePassword(options)) }
    var copied by remember { mutableStateOf(false) }
    fun regen(o: GeneratorOptions = options) {
        options = o
        value = generatePassword(o)
        copied = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Générateur") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Card(Modifier.fillMaxWidth()) {
                    Text(value, fontFamily = FontFamily.Monospace, fontSize = 18.sp, modifier = Modifier.padding(12.dp))
                }
                StrengthBar(value)
                Text("Longueur : ${options.length}")
                Slider(
                    value = options.length.toFloat(),
                    onValueChange = { regen(options.copy(length = it.toInt())) },
                    valueRange = 8f..64f,
                )
                ToggleRow("Minuscules", options.lower) { regen(options.copy(lower = it)) }
                ToggleRow("Majuscules", options.upper) { regen(options.copy(upper = it)) }
                ToggleRow("Chiffres", options.digits) { regen(options.copy(digits = it)) }
                ToggleRow("Symboles", options.symbols) { regen(options.copy(symbols = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { regen() }) { Icon(Icons.Filled.Casino, null); Spacer(Modifier.width(6.dp)); Text("Autre") }
                    OutlinedButton(onClick = {
                        SecureClipboard.copy(context, "Mot de passe", value)
                        copied = true
                    }) { Icon(Icons.Filled.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text(if (copied) "Copié" else "Copier") }
                }
            }
        },
        confirmButton = {
            if (onUse != null) TextButton(onClick = { onUse(value) }) { Text("Utiliser") }
            else TextButton(onClick = onDismiss) { Text("Fermer") }
        },
        dismissButton = { if (onUse != null) TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

// --- Une entrée ---------------------------------------------------------------------------

@Composable
fun EntryScreen(vault: OpenVault, entryId: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val original = remember(entryId) { vault.entries.firstOrNull { it.id == entryId } }
    var title by remember { mutableStateOf(original?.title ?: "") }
    var username by remember { mutableStateOf(original?.username ?: "") }
    var password by remember { mutableStateOf(original?.password ?: "") }
    var url by remember { mutableStateOf(original?.url ?: "") }
    var notes by remember { mutableStateOf(original?.notes ?: "") }
    var generator by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val changed = original == null && (title + username + password + url + notes).isNotEmpty() ||
        original != null && (title != original.title || username != original.username || password != original.password || url != original.url || notes != original.notes)

    fun save() {
        if (title.isBlank()) {
            error = "Donne un nom à cette entrée (site, appli…)."
            return
        }
        val entry = VaultEntry(original?.id ?: newId(), title.trim(), username.trim(), password, url.trim(), notes)
        val i = vault.entries.indexOfFirst { it.id == entry.id }
        if (i >= 0) vault.entries[i] = entry else vault.entries += entry
        scope.launch {
            try {
                vault.persist()
                onClose()
            } catch (e: Throwable) {
                error = e.userMessage()
            }
        }
    }

    fun leave() {
        if (changed) confirmLeave = true else onClose()
    }
    BackHandler { leave() }

    fun copy(label: String, text: String) {
        SecureClipboard.copy(context, label, text)
        scope.launch { snackbar.showSnackbar("$label copié (effacé dans ${SecureClipboard.CLEAR_SECONDS} s)") }
    }

    Scaffold(
        topBar = {
            VaultTopBar(if (original == null) "Nouvelle entrée" else original.title, ::leave) {
                if (original != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer") }
                IconButton(onClick = ::save) { Icon(Icons.Filled.Check, contentDescription = "Enregistrer") }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(title, { title = it; error = null }, label = { Text("Site ou service") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                username, { username = it }, label = { Text("Identifiant") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false),
                trailingIcon = {
                    if (username.isNotEmpty()) IconButton(onClick = { copy("Identifiant", username) }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copier l'identifiant") }
                },
            )
            SecretField(password, { password = it }, "Mot de passe", monospace = true, trailingExtra = {
                IconButton(onClick = { generator = true }) { Icon(Icons.Filled.Casino, contentDescription = "Générer") }
                if (password.isNotEmpty()) IconButton(onClick = { copy("Mot de passe", password) }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copier le mot de passe") }
            })
            StrengthBar(password)
            OutlinedTextField(
                url, { url = it }, label = { Text("Adresse (facultatif)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            )
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes (facultatif)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (original != null) {
                Text(
                    "Modifié le " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(original.updatedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.height(24.dp))
        }
    }

    if (generator) GeneratorDialog(onDismiss = { generator = false }, onUse = { password = it; generator = false })
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer « ${original?.title} » ?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vault.entries.removeAll { it.id == original?.id }
                    scope.launch {
                        runCatching { vault.persist() }.onFailure { error = it.userMessage() }
                        onClose()
                    }
                }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annuler") } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Enregistrer les modifications ?") },
            confirmButton = { TextButton(onClick = { confirmLeave = false; save() }) { Text("Enregistrer") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false; onClose() }) { Text("Abandonner") } },
        )
    }
}
