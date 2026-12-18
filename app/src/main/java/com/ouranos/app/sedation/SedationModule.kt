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
    var useIdeal by mutableStateOf(false)
    var weight by mutableStateOf("")
    var height by mutableStateOf("")
    var male by mutableStateOf(true)

    /** Drogue cochée -> indication choisie. */
    val selected = mutableStateMapOf<Long, Long>()

    fun clear() {
        useIdeal = false; weight = ""; height = ""; male = true; selected.clear()
    }

    /** Poids retenu pour le calcul, ou null s'il manque ou n'est pas plausible. */
    fun weightKg(): Double? {
        val w = if (useIdeal) parseNumber(height)?.takeIf { it in 100.0..250.0 }?.let { idealWeight(it, male) }
        else parseNumber(weight)
        return w?.takeIf { it > 0 && it <= 400 }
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
    val weight = SedationInputs.weightKg()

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
            WeightCard(weight)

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
                data.drugs.forEach { DrugCard(it, weight) }
            }

            val chosen = data.drugs.mapNotNull { drug ->
                val ind = chosenIndication(drug) ?: return@mapNotNull null
                drug to ind
            }
            if (chosen.isNotEmpty() && weight != null) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Doses à préparer · ${formatNumber(weight, 1)} kg", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        chosen.forEachIndexed { i, (drug, ind) ->
                            if (i > 0) HorizontalDivider(Modifier.padding(vertical = 8.dp)) else Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(drug.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(ind.name, style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    "${formatDose(ind.dosePerKg * weight)} ${ind.unit.label}",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightCard(weight: Double?) {
    val inputs = SedationInputs
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Poids du patient", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !inputs.useIdeal, onClick = { inputs.useIdeal = false }, label = { Text("Poids réel") })
                FilterChip(selected = inputs.useIdeal, onClick = { inputs.useIdeal = true }, label = { Text("Poids idéal") })
            }
            if (!inputs.useIdeal) {
                OutlinedTextField(
                    value = inputs.weight,
                    onValueChange = { inputs.weight = numberFilter(it) },
                    label = { Text("Poids") },
                    suffix = { Text("kg") },
                    singleLine = true,
                    isError = inputs.weight.isNotBlank() && weight == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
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
                    isError = inputs.height.isNotBlank() && weight == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (weight != null) {
                    Text("Poids idéal : ${formatNumber(weight, 1)} kg", fontWeight = FontWeight.Bold, color = DoseColor)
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
private fun DrugCard(drug: Drug, weight: Double?) {
    val ind = chosenIndication(drug)
    val checked = SedationInputs.selected.containsKey(drug.id)
    val toggle: () -> Unit = {
        if (checked) {
            SedationInputs.selected.remove(drug.id)
        } else {
            SedationInputs.selected[drug.id] = drug.indications.firstOrNull()?.id ?: -1L
        }
    }
    Card(
        Modifier.fillMaxWidth().clickable { toggle() },
        colors = if (checked) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { toggle() })
                Text(drug.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (checked && ind != null && weight != null) {
                    Text(
                        "${formatDose(ind.dosePerKg * weight)} ${ind.unit.label}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = DoseColor,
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
                    val detail = if (weight != null) "${formatNumber(ind.dosePerKg)} ${ind.unit.label}/kg × ${formatNumber(weight, 1)} kg"
                    else "${formatNumber(ind.dosePerKg)} ${ind.unit.label}/kg · saisis le poids pour calculer la dose"
                    Text(
                        (if (drug.indications.size == 1) "${ind.name} · " else "") + detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (weight == null) WarnColor else Color.Unspecified,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Paramètres : ajouter ou retirer des drogues, des indications, régler les posologies.
// ---------------------------------------------------------------------------

private sealed interface SettingsDialog {
    data object NewDrug : SettingsDialog
    data class RenameDrug(val drug: Drug) : SettingsDialog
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
                            IconButton(onClick = { dialog = SettingsDialog.RenameDrug(drug) }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Renommer")
                            }
                            IconButton(onClick = { dialog = SettingsDialog.DeleteDrug(drug) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Supprimer la drogue")
                            }
                        }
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
                "Touche le nom d'une indication ou sa posologie pour la modifier. Les boutons − et + changent la posologie par petits pas.",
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
        is SettingsDialog.RenameDrug -> NameDialog(
            title = "Renommer la drogue",
            initial = d.drug.name,
            onDismiss = { dialog = null },
            onConfirm = { SedationStore.renameDrug(d.drug.id, it); dialog = null },
        )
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

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text("Enregistrer") } },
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
