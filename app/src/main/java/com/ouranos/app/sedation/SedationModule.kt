package com.ouranos.app.sedation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val DoseColor = Color(0xFF7FD8A6)
private val WarnColor = Color(0xFFFF9E8A)

private val frenchOrder = java.text.Collator.getInstance(java.util.Locale.FRENCH).apply { strength = java.text.Collator.PRIMARY }

private fun sortedDrugs(drugs: List<Drug>) = drugs.sortedWith(compareBy<Drug, String>(frenchOrder) { it.name })

/** Une drogue ajoutée sur la page principale, avec l'indication choisie. */
private data class Pick(val drugId: Long, val indicationId: Long)

/** Saisies de la page principale : gardées tant que l'appli est ouverte, effacées par Reset. */
private object SedationInputs {
    var weight by mutableStateOf("")
    var showIdeal by mutableStateOf(false)
    var height by mutableStateOf("")
    var male by mutableStateOf(true)
    val picks = mutableStateListOf<Pick>()

    fun clear() {
        weight = ""; showIdeal = false; height = ""; male = true; picks.clear()
    }

    fun realKg(): Double? = parseNumber(weight)?.takeIf { it > 0 && it <= 400 }

    fun idealKg(): Double? = if (!showIdeal) null
    else parseNumber(height)?.takeIf { it in 100.0..250.0 }?.let { idealWeight(it, male) }?.takeIf { it > 0 }
}

/** Poids utilisé pour une drogue ; [fallback] quand celui de sa fiche manque et que l'autre le remplace. */
private data class UsedWeight(val kg: Double, val label: String, val fallback: Boolean)

private fun weightFor(drug: Drug): UsedWeight? {
    val real = SedationInputs.realKg()
    val ideal = SedationInputs.idealKg()
    return if (drug.useIdeal) {
        ideal?.let { UsedWeight(it, "poids idéal", false) } ?: real?.let { UsedWeight(it, "poids réel", true) }
    } else {
        real?.let { UsedWeight(it, "poids réel", false) } ?: ideal?.let { UsedWeight(it, "poids idéal", true) }
    }
}

private fun numberFilter(v: String) = v.filter { it.isDigit() || it == ',' || it == '.' }.take(7)

private sealed interface Screen {
    data object Main : Screen
    data object Settings : Screen
    data class Sheet(val drugId: Long) : Screen
}

@Composable
fun SedationModule(onExit: () -> Unit) {
    var screen by remember { mutableStateOf<Screen>(Screen.Main) }
    BackHandler(enabled = screen != Screen.Main) {
        screen = if (screen is Screen.Sheet) Screen.Settings else Screen.Main
    }
    when (val s = screen) {
        Screen.Main -> SedationMain(onExit = onExit, onSettings = { screen = Screen.Settings })
        Screen.Settings -> SedationSettings(
            onBack = { screen = Screen.Main },
            onOpen = { screen = Screen.Sheet(it) },
        )
        is Screen.Sheet -> DrugSheet(s.drugId, onBack = { screen = Screen.Settings })
    }
}

// ---------------------------------------------------------------------------
// Page principale : poids, puis drogues ajoutées une à une.
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SedationMain(onExit: () -> Unit, onSettings: () -> Unit) {
    val data by SedationStore.state.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sédations") },
                navigationIcon = {
                    IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Paramètres") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WeightCard()

            SedationInputs.picks.toList().forEach { pick ->
                val drug = data.drugs.firstOrNull { it.id == pick.drugId } ?: return@forEach
                val ind = drug.indications.firstOrNull { it.id == pick.indicationId } ?: return@forEach
                PickCard(drug, ind, onRemove = { SedationInputs.picks.remove(pick) })
            }

            if (data.drugs.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Aucune drogue pour l'instant.", fontWeight = FontWeight.SemiBold)
                        Text("Crée tes drogues, leurs indications et leurs posologies avec l'icône ⚙ en haut à droite.")
                        Button(onClick = onSettings) { Text("Ouvrir les paramètres") }
                    }
                }
            } else {
                Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Ajouter une drogue")
                }
            }

            OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset") }
            Text("Aide au calcul : vérifie toujours la dose avant l'injection.", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (adding) {
        AddPickDialog(
            drugs = sortedDrugs(data.drugs),
            onDismiss = { adding = false },
            onPick = { drug, ind ->
                val pick = Pick(drug.id, ind.id)
                if (pick !in SedationInputs.picks) SedationInputs.picks.add(pick)
                adding = false
            },
        )
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = { Text("Effacer le poids et les drogues ajoutées ?") },
            confirmButton = { TextButton(onClick = { SedationInputs.clear(); confirmReset = false }) { Text("Effacer") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
        )
    }
}

@Composable
private fun WeightCard() {
    val inputs = SedationInputs
    val real = inputs.realKg()
    val ideal = inputs.idealKg()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Poids du patient", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = inputs.weight,
                onValueChange = { inputs.weight = numberFilter(it) },
                label = { Text("Poids réel") },
                suffix = { Text("kg") },
                singleLine = true,
                isError = inputs.weight.isNotBlank() && real == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().clickable { inputs.showIdeal = !inputs.showIdeal },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = inputs.showIdeal, onCheckedChange = { inputs.showIdeal = it })
                Text("Calculer le poids idéal")
            }
            if (inputs.showIdeal) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = inputs.male, onClick = { inputs.male = true }, label = { Text("Homme") })
                    FilterChip(selected = !inputs.male, onClick = { inputs.male = false }, label = { Text("Femme") })
                }
                OutlinedTextField(
                    value = inputs.height,
                    onValueChange = { inputs.height = numberFilter(it) },
                    label = { Text("Taille") },
                    suffix = { Text("cm") },
                    singleLine = true,
                    isError = inputs.height.isNotBlank() && ideal == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (ideal != null) {
                    Text("Poids idéal : ${formatNumber(ideal, 1)} kg", fontWeight = FontWeight.Bold, color = DoseColor)
                }
                Text(
                    "Formule de Devine : ${if (inputs.male) "50" else "45,5"} + 0,91 × (taille − 152,4)",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** Carte d'une drogue ajoutée : indication, dose calculée, avertissements. */
@Composable
private fun PickCard(drug: Drug, ind: Indication, onRemove: () -> Unit) {
    val w = weightFor(drug)
    val result = w?.let { computeDose(drug, ind, it.kg) }
    var showInfo by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            // Titre centré, avec le « i » à gauche et la croix à droite.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (drug.info.isNotBlank() || drug.remarks.isNotBlank()) {
                    IconButton(onClick = { showInfo = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Informations sur la drogue")
                    }
                } else {
                    Spacer(Modifier.width(48.dp))
                }
                Text(
                    drug.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Retirer") }
            }
            if (result != null) {
                Text(
                    "${result.text} ${ind.doseLabel}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (result.capped) WarnColor else DoseColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(ind.name, style = MaterialTheme.typography.bodyMedium)
                val perKg = ind.posoText
                if (w == null) {
                    Text(
                        "$perKg · saisis le ${if (drug.useIdeal) "poids idéal" else "poids"} pour calculer la dose",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarnColor,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Text("$perKg × ${formatNumber(w.kg, 1)} kg (${w.label})", style = MaterialTheme.typography.bodySmall)
                    if (w.fallback) {
                        Text(
                            if (drug.useIdeal) "Taille non saisie : poids réel utilisé à la place du poids idéal."
                            else "Poids réel non saisi : poids idéal utilisé à la place.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarnColor,
                        textAlign = TextAlign.Center,
                        )
                    }
                }
                if (result != null && result.capped) {
                    Text(
                        "Plafond du bolus atteint (calcul : ${result.rawText} ${ind.doseLabel})",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarnColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(drug.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (drug.info.isNotBlank()) InfoBlock("Concentration des ampoules", drug.info)
                    if (drug.remarks.isNotBlank()) InfoBlock("Remarques", drug.remarks)
                }
            },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Fermer") } },
        )
    }
}

@Composable
private fun InfoBlock(title: String, text: String) {
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(text)
    }
}

/** Choix d'une drogue dans la liste, puis de son indication. */
@Composable
private fun AddPickDialog(drugs: List<Drug>, onDismiss: () -> Unit, onPick: (Drug, Indication) -> Unit) {
    var chosen by remember { mutableStateOf<Drug?>(null) }
    val drug = chosen
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(drug?.name ?: "Choisir une drogue") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (drug == null) {
                    drugs.forEachIndexed { i, d ->
                        if (i > 0) HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (d.indications.size == 1) onPick(d, d.indications.first()) else chosen = d
                            }.padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(d.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                } else if (drug.indications.isEmpty()) {
                    Text("Aucune indication pour cette drogue : ajoute-la dans sa fiche, depuis l'icône ⚙.")
                } else {
                    Text("Choisis l'indication", style = MaterialTheme.typography.bodySmall)
                    drug.indications.forEachIndexed { i, ind ->
                        if (i > 0) HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth().clickable { onPick(drug, ind) }.padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(ind.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(ind.posoText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            if (drug != null) TextButton(onClick = { chosen = null }) { Text("Retour") }
            else TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

// ---------------------------------------------------------------------------
// Paramètres : liste des drogues, puis la fiche de chacune.
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SedationSettings(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val data by SedationStore.state.collectAsState()
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Drogues") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (data.drugs.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Crée une drogue avec le bouton ci-dessous, ou pars d'une liste de départ que tu ajusteras.")
                        OutlinedButton(onClick = { SedationStore.addStarterList() }) { Text("Ajouter une liste de départ") }
                        Text(
                            "Étomidate, kétamine, propofol, midazolam, sufentanil, succinylcholine, rocuronium : posologies adultes usuelles, à vérifier avant usage.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            sortedDrugs(data.drugs).forEach { drug ->
                Card(Modifier.fillMaxWidth().clickable { onOpen(drug.id) }) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(drug.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Ouvrir la fiche")
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Créer une drogue")
            }
        }
    }

    if (creating) {
        IndicationDialog(
            title = "Nouvelle drogue",
            choices = data.indicationChoices,
            askDrugName = true,
            initial = null,
            onDismiss = { creating = false },
            onConfirm = { drugName, name, dose, maxDose, unit, perHour ->
                val id = SedationStore.addDrug(drugName, name, dose, maxDose, unit, perHour)
                creating = false
                onOpen(id)
            },
        )
    }
}

private sealed interface SheetDialog {
    data object EditDrug : SheetDialog
    data object DeleteDrug : SheetDialog
    data object AddIndication : SheetDialog
    data class EditIndication(val ind: Indication) : SheetDialog
    data class DeleteIndication(val ind: Indication) : SheetDialog
}

/** Fiche d'une drogue : résumé de toutes ses informations, modifiables. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrugSheet(drugId: Long, onBack: () -> Unit) {
    val data by SedationStore.state.collectAsState()
    val drug = data.drugs.firstOrNull { it.id == drugId }
    LaunchedEffect(drug == null) { if (drug == null) onBack() }
    if (drug == null) return
    var dialog by remember { mutableStateOf<SheetDialog?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(drug.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
                actions = {
                    IconButton(onClick = { dialog = SheetDialog.EditDrug }) { Icon(Icons.Filled.Edit, contentDescription = "Modifier la fiche") }
                    IconButton(onClick = { dialog = SheetDialog.DeleteDrug }) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer la drogue") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
                    Text("Indications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (drug.indications.isEmpty()) {
                        Text("Aucune indication.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    drug.indications.forEachIndexed { i, ind ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        IndicationRow(
                            ind,
                            onEdit = { dialog = SheetDialog.EditIndication(ind) },
                            onDelete = { dialog = SheetDialog.DeleteIndication(ind) },
                            onDose = { SedationStore.setDose(drug.id, ind.id, it) },
                            onMaxDose = { SedationStore.setMaxDose(drug.id, ind.id, it) },
                        )
                    }
                    TextButton(onClick = { dialog = SheetDialog.AddIndication }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Ajouter une indication")
                    }
                }
            }

            Card(Modifier.fillMaxWidth().clickable { dialog = SheetDialog.EditDrug }) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Fiche", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    SheetLine("Concentration des ampoules", drug.info.ifBlank { "—" })
                    SheetLine("Plafond d'un bolus", drug.maxDose?.let { "${formatNumber(it)} ${drug.maxUnit.label}" } ?: "—")
                    SheetLine("Poids de calcul", if (drug.useIdeal) "Poids idéal" else "Poids réel")
                    SheetLine("Remarques", drug.remarks.ifBlank { "—" })
                    TextButton(onClick = { dialog = SheetDialog.EditDrug }) {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Modifier la fiche")
                    }
                }
            }
            Text(
                "Touche le nom d'une indication ou sa posologie pour la modifier ; − et + la changent par petits pas.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    when (val d = dialog) {
        null -> Unit
        SheetDialog.EditDrug -> DrugDialog(drug, onDismiss = { dialog = null })
        SheetDialog.DeleteDrug -> ConfirmDialog(
            text = "Supprimer ${drug.name} et toute sa fiche ?",
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                SedationInputs.picks.removeAll { it.drugId == drug.id }
                SedationStore.deleteDrug(drug.id)
            },
        )
        SheetDialog.AddIndication -> IndicationDialog(
            title = "Indication · ${drug.name}",
            choices = data.indicationChoices,
            askDrugName = false,
            initial = null,
            onDismiss = { dialog = null },
            onConfirm = { _, name, dose, maxDose, unit, perHour ->
                SedationStore.addIndication(drug.id, name, dose, maxDose, unit, perHour); dialog = null
            },
        )
        is SheetDialog.EditIndication -> IndicationDialog(
            title = "Indication · ${drug.name}",
            choices = data.indicationChoices,
            askDrugName = false,
            initial = d.ind,
            onDismiss = { dialog = null },
            onConfirm = { _, name, dose, maxDose, unit, perHour ->
                SedationStore.editIndication(drug.id, d.ind.id, name, dose, maxDose, unit, perHour); dialog = null
            },
        )
        is SheetDialog.DeleteIndication -> ConfirmDialog(
            text = "Supprimer l'indication « ${d.ind.name} » de ${drug.name} ?",
            onDismiss = { dialog = null },
            onConfirm = {
                SedationInputs.picks.removeAll { it.drugId == drug.id && it.indicationId == d.ind.id }
                SedationStore.deleteIndication(drug.id, d.ind.id); dialog = null
            },
        )
    }
}

@Composable
private fun SheetLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun IndicationRow(
    ind: Indication,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDose: (Double) -> Unit,
    onMaxDose: (Double) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ind.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).clickable(onClick = onEdit))
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer l'indication") }
        }
        val max = ind.maxPerKg
        // Avec une fourchette, la dose minimale ne dépasse pas la maximale, et inversement.
        DoseStepper(
            label = if (max != null) "Min" else null,
            value = ind.dosePerKg,
            unitLabel = ind.posoLabel,
            upper = max,
            lower = null,
            onEdit = onEdit,
            onChange = onDose,
        )
        if (max != null) {
            DoseStepper(
                label = "Max",
                value = max,
                unitLabel = ind.posoLabel,
                upper = null,
                lower = ind.dosePerKg,
                onEdit = onEdit,
                onChange = onMaxDose,
            )
        }
    }
}

@Composable
private fun DoseStepper(
    label: String?,
    value: Double,
    unitLabel: String,
    upper: Double?,
    lower: Double?,
    onEdit: () -> Unit,
    onChange: (Double) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(40.dp))
        val down = roundDose(value - doseStep(value, up = false))
        val up = roundDose(value + doseStep(value, up = true))
        FilledTonalIconButton(onClick = { onChange(down) }, enabled = down > 0 && (lower == null || down >= lower)) {
            Icon(Icons.Filled.Remove, contentDescription = "Diminuer")
        }
        Text(
            "${formatNumber(value)} $unitLabel",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(onClick = onEdit).padding(horizontal = 12.dp),
        )
        FilledTonalIconButton(onClick = { onChange(up) }, enabled = upper == null || up <= upper) {
            Icon(Icons.Filled.Add, contentDescription = "Augmenter")
        }
    }
}

/** Unités proposées pour une posologie : bolus par kilo, ou débit par kilo et par heure. */
private val POSO_UNITS: List<Pair<DoseUnit, Boolean>> =
    listOf(DoseUnit.MG to false, DoseUnit.UG to false, DoseUnit.UI to false, DoseUnit.MG to true, DoseUnit.UG to true, DoseUnit.UI to true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IndicationDialog(
    title: String,
    choices: List<String>,
    askDrugName: Boolean,
    initial: Indication?,
    onDismiss: () -> Unit,
    onConfirm: (drugName: String, name: String, dose: Double, maxDose: Double?, unit: DoseUnit, perHour: Boolean) -> Unit,
) {
    val initialChoice = initial?.name?.let { n -> choices.firstOrNull { it.equals(n, ignoreCase = true) } ?: OTHER_INDICATION }
    var drugName by remember { mutableStateOf("") }
    var choice by remember { mutableStateOf(initialChoice) }
    var other by remember { mutableStateOf(if (initialChoice == OTHER_INDICATION) initial?.name ?: "" else "") }
    var dose by remember { mutableStateOf(initial?.let { formatNumber(it.dosePerKg) } ?: "") }
    var maxDose by remember { mutableStateOf(initial?.maxPerKg?.let { formatNumber(it) } ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: DoseUnit.MG) }
    var perHour by remember { mutableStateOf(initial?.perHour ?: false) }
    val name = if (choice == OTHER_INDICATION) other.trim() else choice.orEmpty()
    val doseValue = parseNumber(dose)?.takeIf { it > 0 }
    val maxValue = parseNumber(maxDose)?.takeIf { it > 0 && (doseValue == null || it > doseValue) }
    val maxOk = maxDose.isBlank() || maxValue != null
    val valid = doseValue != null && maxOk && name.isNotBlank() && (!askDrugName || drugName.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (askDrugName) {
                    OutlinedTextField(
                        value = drugName,
                        onValueChange = { drugName = it.take(40) },
                        label = { Text("Nom de la drogue") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text("Indication", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (choices + OTHER_INDICATION).forEach { c ->
                        FilterChip(
                            selected = choice == c,
                            onClick = {
                                choice = c
                                if (c != OTHER_INDICATION) perHour = c == MAINTENANCE_INDICATION
                            },
                            label = { Text(c) },
                        )
                    }
                }
                if (choice == OTHER_INDICATION) {
                    OutlinedTextField(
                        value = other,
                        onValueChange = { other = it.take(40) },
                        label = { Text("Ton indication") },
                        supportingText = { Text("Elle sera ensuite proposée dans la liste.") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = numberFilter(it) },
                    label = { Text("Dose minimale") },
                    suffix = { Text("${unit.label}/kg" + if (perHour) "/h" else "") },
                    supportingText = { Text("Seule dose si tu ne remplis pas la dose maximale.") },
                    singleLine = true,
                    isError = dose.isNotBlank() && doseValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = maxDose,
                    onValueChange = { maxDose = numberFilter(it) },
                    label = { Text("Dose maximale (facultative)") },
                    suffix = { Text("${unit.label}/kg" + if (perHour) "/h" else "") },
                    supportingText = { if (!maxOk) Text("Doit être supérieure à la dose minimale.") },
                    singleLine = true,
                    isError = !maxOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    POSO_UNITS.forEach { (u, h) ->
                        FilterChip(
                            selected = unit == u && perHour == h,
                            onClick = { unit = u; perHour = h },
                            label = { Text("${u.label}/kg" + if (h) "/h" else "") },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(drugName, name, doseValue!!, maxValue, unit, perHour) }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Modification de la fiche : nom, concentration des ampoules, dose max, poids de calcul et remarques. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrugDialog(drug: Drug, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(drug.name) }
    var info by remember { mutableStateOf(drug.info) }
    var max by remember { mutableStateOf(drug.maxDose?.let { formatNumber(it) } ?: "") }
    var maxUnit by remember { mutableStateOf(drug.maxUnit) }
    var useIdeal by remember { mutableStateOf(drug.useIdeal) }
    var remarks by remember { mutableStateOf(drug.remarks) }
    val maxValue = parseNumber(max)?.takeIf { it > 0 }
    val valid = name.isNotBlank() && (max.isBlank() || maxValue != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Fiche de la drogue") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Nom") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = info,
                    onValueChange = { info = it.take(300) },
                    label = { Text("Concentration des ampoules (i)") },
                    placeholder = { Text("Ex. 200 mg / 20 mL, soit 10 mg/mL") },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = max,
                    onValueChange = { max = numberFilter(it) },
                    label = { Text("Plafond d'un bolus (facultatif)") },
                    suffix = { Text(maxUnit.label) },
                    singleLine = true,
                    isError = max.isNotBlank() && maxValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoseUnit.entries.forEach { u ->
                        FilterChip(selected = maxUnit == u, onClick = { maxUnit = u }, label = { Text(u.label) })
                    }
                }
                Text("Poids de calcul", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().clickable { useIdeal = false }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = !useIdeal, onCheckedChange = { useIdeal = false })
                    Text("Poids réel")
                }
                Row(Modifier.fillMaxWidth().clickable { useIdeal = true }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useIdeal, onCheckedChange = { useIdeal = true })
                    Text("Poids idéal")
                }
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it.take(1000) },
                    label = { Text("Remarques") },
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                SedationStore.editDrug(drug.id, name, info, if (max.isBlank()) null else maxValue, maxUnit, useIdeal, remarks)
                onDismiss()
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun ConfirmDialog(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Supprimer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}
