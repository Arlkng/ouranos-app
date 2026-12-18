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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private val DoseColor = Color(0xFF7FD8A6)
private val WarnColor = Color(0xFFFF9E8A)

/** Saisies de la page principale : gardées tant que l'appli est ouverte, effacées par Reset. */
private object SedationInputs {
    var weight by mutableStateOf("")
    var showIdeal by mutableStateOf(false)
    var height by mutableStateOf("")
    var male by mutableStateOf(true)

    /** Drogue cochée -> indication choisie. */
    val selected = mutableStateMapOf<Long, Long>()

    fun clear() {
        weight = ""; showIdeal = false; height = ""; male = true; selected.clear()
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

@Composable
fun SedationModule(onExit: () -> Unit) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showSettings) { showSettings = false }
    if (showSettings) SedationSettings(onBack = { showSettings = false })
    else SedationMain(onExit = onExit, onSettings = { showSettings = true })
}

// ---------------------------------------------------------------------------
// Page principale : poids puis drogues à cocher.
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SedationMain(onExit: () -> Unit, onSettings: () -> Unit) {
    val data by SedationStore.state.collectAsState()
    var confirmReset by remember { mutableStateOf(false) }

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

            if (data.drugs.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Aucune drogue pour l'instant.", fontWeight = FontWeight.SemiBold)
                        Text("Ajoute tes drogues, leurs indications et leurs posologies avec l'icône ⚙ en haut à droite.")
                        Button(onClick = onSettings) { Text("Ouvrir les paramètres") }
                    }
                }
            } else {
                Text("Drogues", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                data.drugs.forEach { DrugCard(it) }
            }

            val chosen = data.drugs.mapNotNull { drug ->
                val ind = chosenIndication(drug) ?: return@mapNotNull null
                val w = weightFor(drug) ?: return@mapNotNull null
                Triple(drug, ind, w)
            }
            if (chosen.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Doses à préparer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        chosen.forEachIndexed { i, (drug, ind, w) ->
                            val r = computeDose(drug, ind, w.kg)
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp)) else Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(drug.name, style = MaterialTheme.typography.bodyLarge)
                                    Text("${ind.name} · ${formatNumber(w.kg, 1)} kg (${w.label})", style = MaterialTheme.typography.bodySmall)
                                    if (r.capped) Text("Dose max", style = MaterialTheme.typography.bodySmall, color = WarnColor)
                                }
                                Text(
                                    "${formatDose(r.dose)} ${ind.unit.label}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = DoseColor,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset") }
            Text("Aide au calcul : vérifie toujours la dose avant l'injection.", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            text = { Text("Effacer le poids et les drogues cochées ?") },
            confirmButton = { TextButton(onClick = { SedationInputs.clear(); confirmReset = false }) { Text("Effacer") } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } },
        )
    }
}

/** Indication retenue pour une drogue cochée (la première si celle choisie a été supprimée). */
private fun chosenIndication(drug: Drug): Indication? {
    val id = SedationInputs.selected[drug.id] ?: return null
    return drug.indications.firstOrNull { it.id == id } ?: drug.indications.firstOrNull()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrugCard(drug: Drug) {
    val ind = chosenIndication(drug)
    val w = weightFor(drug)
    val checked = SedationInputs.selected.containsKey(drug.id)
    var showInfo by remember { mutableStateOf(false) }
    val toggle: () -> Unit = {
        if (checked) {
            SedationInputs.selected.remove(drug.id)
        } else {
            SedationInputs.selected[drug.id] = drug.indications.firstOrNull()?.id ?: -1L
        }
    }
    val result = if (ind != null && w != null) computeDose(drug, ind, w.kg) else null
    Card(
        Modifier.fillMaxWidth().clickable { toggle() },
        colors = if (checked) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { toggle() })
                Text(drug.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                if (drug.info.isNotBlank()) {
                    IconButton(onClick = { showInfo = true }) {
                        Icon(Icons.Outlined.Info, contentDescription = "Concentration des ampoules")
                    }
                }
                Spacer(Modifier.weight(1f))
                if (checked && ind != null && result != null) {
                    Text(
                        "${formatDose(result.dose)} ${ind.unit.label}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (result.capped) WarnColor else DoseColor,
                    )
                }
            }
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    drug.indications.isEmpty() ->
                        Text("Aucune indication : ajoute-la dans les paramètres.", style = MaterialTheme.typography.bodySmall)
                    checked && drug.indications.size > 1 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        drug.indications.forEach { i ->
                            FilterChip(
                                selected = i.id == ind?.id,
                                onClick = { SedationInputs.selected[drug.id] = i.id },
                                label = { Text("${i.name} · ${formatNumber(i.dosePerKg)} ${i.unit.label}/kg") },
                            )
                        }
                    }
                    !checked -> Text(
                        drug.indications.joinToString(" · ") { "${it.name} ${formatNumber(it.dosePerKg)} ${it.unit.label}/kg" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (checked && ind != null) {
                    val prefix = if (drug.indications.size == 1) "${ind.name} · " else ""
                    val perKg = "${formatNumber(ind.dosePerKg)} ${ind.unit.label}/kg"
                    if (w == null) {
                        Text(
                            prefix + perKg + " · saisis le ${if (drug.useIdeal) "poids idéal" else "poids"} pour calculer la dose",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarnColor,
                        )
                    } else {
                        Text("$prefix$perKg × ${formatNumber(w.kg, 1)} kg (${w.label})", style = MaterialTheme.typography.bodySmall)
                        if (w.fallback) {
                            Text(
                                if (drug.useIdeal) "Taille non saisie : poids réel utilisé à la place du poids idéal."
                                else "Poids réel non saisi : poids idéal utilisé à la place.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarnColor,
                            )
                        }
                    }
                    if (result != null && result.capped) {
                        Text(
                            "Dose max atteinte (calcul : ${formatDose(result.raw)} ${ind.unit.label})",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarnColor,
                        )
                    }
                }
            }
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(drug.name) },
            text = { Text(drug.info) },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Fermer") } },
        )
    }
}

// ---------------------------------------------------------------------------
// Paramètres : ajouter ou retirer des drogues, des indications, régler les posologies.
// ---------------------------------------------------------------------------

private sealed interface SettingsDialog {
    data object NewDrug : SettingsDialog
    data class EditDrug(val drug: Drug) : SettingsDialog
    data class DeleteDrug(val drug: Drug) : SettingsDialog
    data class AddIndication(val drug: Drug) : SettingsDialog
    data class EditIndication(val drug: Drug, val ind: Indication) : SettingsDialog
    data class DeleteIndication(val drug: Drug, val ind: Indication) : SettingsDialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SedationSettings(onBack: () -> Unit) {
    val data by SedationStore.state.collectAsState()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Drogues et posologies") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (data.drugs.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ajoute une drogue avec le bouton ci-dessous, ou pars d'une liste de départ que tu ajusteras.")
                        OutlinedButton(onClick = { SedationStore.addStarterList() }) { Text("Ajouter une liste de départ") }
                        Text(
                            "Étomidate, kétamine, propofol, midazolam, sufentanil, succinylcholine, rocuronium : posologies adultes usuelles, à vérifier avant usage.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            data.drugs.forEach { drug ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(drug.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(onClick = { dialog = SettingsDialog.EditDrug(drug) }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Modifier la fiche")
                            }
                            IconButton(onClick = { dialog = SettingsDialog.DeleteDrug(drug) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Supprimer la drogue")
                            }
                        }
                        DrugSummary(drug, onEdit = { dialog = SettingsDialog.EditDrug(drug) })
                        drug.indications.forEach { ind ->
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            IndicationRow(
                                ind,
                                onEdit = { dialog = SettingsDialog.EditIndication(drug, ind) },
                                onDelete = { dialog = SettingsDialog.DeleteIndication(drug, ind) },
                                onDose = { SedationStore.setDose(drug.id, ind.id, it) },
                            )
                        }
                        TextButton(onClick = { dialog = SettingsDialog.AddIndication(drug) }) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Ajouter une indication")
                        }
                    }
                }
            }
            Button(onClick = { dialog = SettingsDialog.NewDrug }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ajouter une drogue")
            }
            Text(
                "Le crayon ouvre la fiche de la drogue : nom, concentration des ampoules, dose max et poids de calcul. " +
                    "Touche le nom d'une indication ou sa posologie pour la modifier ; − et + la changent par petits pas.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    when (val d = dialog) {
        null -> Unit
        SettingsDialog.NewDrug -> IndicationDialog(
            title = "Nouvelle drogue",
            askDrugName = true,
            initial = null,
            onDismiss = { dialog = null },
            onConfirm = { drugName, name, dose, unit -> SedationStore.addDrug(drugName, name, dose, unit); dialog = null },
        )
        is SettingsDialog.EditDrug -> DrugDialog(d.drug, onDismiss = { dialog = null })
        is SettingsDialog.DeleteDrug -> ConfirmDialog(
            text = "Supprimer ${d.drug.name} et toutes ses indications ?",
            onDismiss = { dialog = null },
            onConfirm = { SedationStore.deleteDrug(d.drug.id); SedationInputs.selected.remove(d.drug.id); dialog = null },
        )
        is SettingsDialog.AddIndication -> IndicationDialog(
            title = "Indication · ${d.drug.name}",
            askDrugName = false,
            initial = null,
            onDismiss = { dialog = null },
            onConfirm = { _, name, dose, unit -> SedationStore.addIndication(d.drug.id, name, dose, unit); dialog = null },
        )
        is SettingsDialog.EditIndication -> IndicationDialog(
            title = "Indication · ${d.drug.name}",
            askDrugName = false,
            initial = d.ind,
            onDismiss = { dialog = null },
            onConfirm = { _, name, dose, unit -> SedationStore.editIndication(d.drug.id, d.ind.id, name, dose, unit); dialog = null },
        )
        is SettingsDialog.DeleteIndication -> ConfirmDialog(
            text = "Supprimer l'indication « ${d.ind.name} » de ${d.drug.name} ?",
            onDismiss = { dialog = null },
            onConfirm = { SedationStore.deleteIndication(d.drug.id, d.ind.id); dialog = null },
        )
    }
}

@Composable
private fun IndicationRow(ind: Indication, onEdit: () -> Unit, onDelete: () -> Unit, onDose: (Double) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(ind.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).clickable(onClick = onEdit))
        val down = roundDose(ind.dosePerKg - doseStep(ind.dosePerKg, up = false))
        FilledTonalIconButton(onClick = { onDose(down) }, enabled = down > 0) {
            Icon(Icons.Filled.Remove, contentDescription = "Diminuer")
        }
        Text(
            "${formatNumber(ind.dosePerKg)} ${ind.unit.label}/kg",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(onClick = onEdit).padding(horizontal = 4.dp),
        )
        FilledTonalIconButton(onClick = { onDose(roundDose(ind.dosePerKg + doseStep(ind.dosePerKg, up = true))) }) {
            Icon(Icons.Filled.Add, contentDescription = "Augmenter")
        }
        IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer l'indication") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IndicationDialog(
    title: String,
    askDrugName: Boolean,
    initial: Indication?,
    onDismiss: () -> Unit,
    onConfirm: (drugName: String, name: String, dose: Double, unit: DoseUnit) -> Unit,
) {
    var drugName by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var dose by remember { mutableStateOf(initial?.let { formatNumber(it.dosePerKg) } ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: DoseUnit.MG) }
    val doseValue = parseNumber(dose)?.takeIf { it > 0 }
    val valid = doseValue != null && name.isNotBlank() && (!askDrugName || drugName.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Indication") },
                    placeholder = { Text("Induction, sédation procédurale…") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dose,
                    onValueChange = { dose = numberFilter(it) },
                    label = { Text("Posologie") },
                    suffix = { Text("${unit.label}/kg") },
                    singleLine = true,
                    isError = dose.isNotBlank() && doseValue == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoseUnit.entries.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text("${u.label}/kg") })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onConfirm(drugName, name, doseValue!!, unit) }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

/** Résumé de la fiche sous le nom de la drogue, dans les paramètres. */
@Composable
private fun DrugSummary(drug: Drug, onEdit: () -> Unit) {
    val lines = listOfNotNull(
        "Calcul sur le ${if (drug.useIdeal) "poids idéal" else "poids réel"}",
        drug.maxDose?.let { "Dose max : ${formatNumber(it)} ${drug.maxUnit.label}" },
        drug.info.takeIf { it.isNotBlank() }?.let { "ⓘ $it" },
    )
    Text(
        lines.joinToString("\n"),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(bottom = 4.dp),
    )
}

/** Fiche de la drogue : nom, concentration des ampoules, dose max et poids de calcul. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DrugDialog(drug: Drug, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(drug.name) }
    var info by remember { mutableStateOf(drug.info) }
    var max by remember { mutableStateOf(drug.maxDose?.let { formatNumber(it) } ?: "") }
    var maxUnit by remember { mutableStateOf(drug.maxUnit) }
    var useIdeal by remember { mutableStateOf(drug.useIdeal) }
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
                    label = { Text("Dose max (facultatif)") },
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
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                SedationStore.editDrug(drug.id, name, info, if (max.isBlank()) null else maxValue, maxUnit, useIdeal)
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
