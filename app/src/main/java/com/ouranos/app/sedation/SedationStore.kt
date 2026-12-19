package com.ouranos.app.sedation

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.roundToLong

/** Unité de la posologie : la dose totale est dans la même unité, sans le « /kg ». */
enum class DoseUnit(val label: String) {
    MG("mg"), UG("µg"), UI("UI");

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: MG
    }
}

/**
 * Une indication d'une drogue (par exemple « Induction » ou « Entretien de sédation ») et sa posologie par kilo,
 * en bolus ou par heure ([perHour]) pour l'entretien.
 */
data class Indication(
    val id: Long,
    val name: String,
    /** Posologie par kilo ; c'est la dose minimale quand une dose maximale est donnée. */
    val dosePerKg: Double,
    val unit: DoseUnit,
    val perHour: Boolean = false,
    /** Dose maximale par kilo, facultative : la posologie devient une fourchette. */
    val maxPerKg: Double? = null,
) {
    /** « 0,3 mg/kg » ou « 1 – 4 mg/kg/h ». */
    val posoText: String
        get() = (if (maxPerKg != null) "${formatNumber(dosePerKg)} – ${formatNumber(maxPerKg)}" else formatNumber(dosePerKg)) + " $posoLabel"

    /** « mg/kg » ou « mg/kg/h ». */
    val posoLabel: String get() = "${unit.label}/kg" + if (perHour) "/h" else ""
    /** « mg » ou « mg/h ». */
    val doseLabel: String get() = unit.label + if (perHour) "/h" else ""
}

/** Indications toujours proposées ; « Autre » permet d'en écrire une, gardée ensuite dans la liste. */
val PRESET_INDICATIONS = listOf("Induction", "Entretien de sédation", "Sédation procédurale")
const val OTHER_INDICATION = "Autre"
const val MAINTENANCE_INDICATION = "Entretien de sédation"

/**
 * Fiche d'une drogue : ses indications, un texte libre sur les ampoules (affiché par le « i »),
 * une dose maximale facultative et le poids sur lequel la doser.
 */
data class Drug(
    val id: Long,
    val name: String,
    val indications: List<Indication>,
    val info: String = "",
    val maxDose: Double? = null,
    val maxUnit: DoseUnit = DoseUnit.MG,
    val useIdeal: Boolean = false,
    val remarks: String = "",
)

/**
 * Dose calculée pour une drogue : [dose] (minimale) et [high] (maximale, si fourchette) sont plafonnées
 * à la dose max d'un bolus ; [raw] et [highRaw] sont les calculs bruts.
 */
data class DoseResult(val dose: Double, val raw: Double, val high: Double?, val highRaw: Double?, val capped: Boolean) {
    /** « 21 » ou « 70 – 280 ». */
    val text: String get() = if (high != null && high > dose) "${formatDose(dose)} – ${formatDose(high)}" else formatDose(dose)
    /** Calcul brut, affiché quand la dose est plafonnée. */
    val rawText: String get() = if (highRaw != null) "${formatDose(raw)} – ${formatDose(highRaw)}" else formatDose(raw)
}

/** Conversion entre unités (mg et µg seulement) ; null si impossible. */
fun convertDose(v: Double, from: DoseUnit, to: DoseUnit): Double? = when {
    from == to -> v
    from == DoseUnit.MG && to == DoseUnit.UG -> v * 1000
    from == DoseUnit.UG && to == DoseUnit.MG -> v / 1000
    else -> null
}

fun computeDose(drug: Drug, ind: Indication, weightKg: Double): DoseResult {
    val raw = ind.dosePerKg * weightKg
    val highRaw = ind.maxPerKg?.let { it * weightKg }
    // La dose max s'applique aux bolus, pas aux débits par heure.
    val max = if (ind.perHour) null else drug.maxDose?.let { convertDose(it, drug.maxUnit, ind.unit) }
    fun cap(v: Double) = if (max != null && v > max) max else v
    val capped = max != null && (raw > max || (highRaw != null && highRaw > max))
    return DoseResult(cap(raw), raw, highRaw?.let(::cap), highRaw, capped)
}

data class SedationData(
    val drugs: List<Drug> = emptyList(),
    /** Indications écrites avec « Autre », proposées ensuite dans la liste. */
    val customIndications: List<String> = emptyList(),
) {
    /** Liste proposée au choix d'une indication : pré-remplies, puis personnalisées, puis « Autre ». */
    val indicationChoices: List<String> get() = PRESET_INDICATIONS + customIndications
}

/** Liste de départ proposée quand la liste est vide : posologies adultes usuelles, à vérifier et ajuster. */
private val STARTER: List<Pair<String, List<Triple<String, Double, DoseUnit>>>> = listOf(
    "Étomidate" to listOf(Triple("Induction", 0.3, DoseUnit.MG)),
    "Kétamine" to listOf(
        Triple("Induction", 2.0, DoseUnit.MG),
        Triple("Sédation procédurale", 1.0, DoseUnit.MG),
    ),
    "Propofol" to listOf(
        Triple("Induction", 2.0, DoseUnit.MG),
        Triple("Sédation procédurale", 1.0, DoseUnit.MG),
    ),
    "Midazolam" to listOf(Triple("Sédation procédurale", 0.05, DoseUnit.MG)),
    "Sufentanil" to listOf(Triple("Induction", 0.2, DoseUnit.UG)),
    "Succinylcholine" to listOf(Triple("Induction", 1.0, DoseUnit.MG)),
    "Rocuronium" to listOf(Triple("Induction", 1.2, DoseUnit.MG)),
)

/**
 * Les drogues et leurs posologies sont stockées dans un fichier JSON sur le téléphone.
 * Rien ne part sur Internet.
 */
object SedationStore {
    const val FILE_NAME = "sedations.json"

    private var file: File? = null
    private val _state = MutableStateFlow(SedationData())
    val state: StateFlow<SedationData> = _state

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, FILE_NAME)
        file = f
        _state.value = runCatching { if (f.exists()) parse(f.readText()) else SedationData() }
            .getOrElse { SedationData() }
    }

    @Synchronized
    private fun update(change: (SedationData) -> SedationData) {
        val next = change(_state.value)
        _state.value = next
        file?.let { f ->
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(serialize(next))
            tmp.renameTo(f)
        }
    }

    private fun nextId(d: SedationData): Long =
        maxOf(d.drugs.maxOfOrNull { it.id } ?: 0L, d.drugs.flatMap { it.indications }.maxOfOrNull { it.id } ?: 0L) + 1

    private fun changeDrug(drugId: Long, change: (Drug) -> Drug) =
        update { d -> d.copy(drugs = d.drugs.map { if (it.id == drugId) change(it) else it }) }

    /** Ajoute une indication écrite avec « Autre » à la liste proposée. */
    private fun withCustom(d: SedationData, name: String): SedationData {
        val n = name.trim()
        val known = d.indicationChoices.any { it.equals(n, ignoreCase = true) } || n.equals(OTHER_INDICATION, ignoreCase = true)
        return if (n.isEmpty() || known) d else d.copy(customIndications = d.customIndications + n)
    }

    /** Retire de la liste proposée les indications personnalisées données. */
    private fun withoutCustom(d: SedationData, names: Collection<String>): SedationData =
        d.copy(customIndications = d.customIndications.filterNot { c -> names.any { it.equals(c, ignoreCase = true) } })

    /** Crée une drogue avec sa première indication ; renvoie son id. */
    fun addDrug(name: String, indication: String, dosePerKg: Double, maxPerKg: Double?, unit: DoseUnit, perHour: Boolean): Long {
        var id = 0L
        update { d0 ->
            val d = withCustom(d0, indication)
            id = nextId(d)
            d.copy(drugs = d.drugs + Drug(id, name.trim(), listOf(Indication(id + 1, indication.trim(), roundDose(dosePerKg), unit, perHour, maxPerKg?.let(::roundDose)))))
        }
        return id
    }

    fun editDrug(drugId: Long, name: String, info: String, maxDose: Double?, maxUnit: DoseUnit, useIdeal: Boolean, remarks: String) =
        changeDrug(drugId) {
            it.copy(
                name = name.trim(), info = info.trim(), maxDose = maxDose?.let(::roundDose), maxUnit = maxUnit,
                useIdeal = useIdeal, remarks = remarks.trim(),
            )
        }

    fun deleteDrug(drugId: Long) = update { d ->
        val names = d.drugs.firstOrNull { it.id == drugId }?.indications?.map { it.name }.orEmpty()
        withoutCustom(d, names).copy(drugs = d.drugs.filterNot { it.id == drugId })
    }

    fun addIndication(drugId: Long, name: String, dosePerKg: Double, maxPerKg: Double?, unit: DoseUnit, perHour: Boolean) = update { d0 ->
        val d = withCustom(d0, name)
        val id = nextId(d)
        d.copy(drugs = d.drugs.map {
            if (it.id == drugId) it.copy(indications = it.indications + Indication(id, name.trim(), roundDose(dosePerKg), unit, perHour, maxPerKg?.let(::roundDose))) else it
        })
    }

    fun editIndication(
        drugId: Long, indicationId: Long, name: String, dosePerKg: Double, maxPerKg: Double?, unit: DoseUnit, perHour: Boolean,
    ) = update { d0 ->
        val d = withCustom(d0, name)
        d.copy(drugs = d.drugs.map { drug ->
            if (drug.id != drugId) drug
            else drug.copy(indications = drug.indications.map {
                if (it.id == indicationId) it.copy(
                    name = name.trim(), dosePerKg = roundDose(dosePerKg), unit = unit, perHour = perHour,
                    maxPerKg = maxPerKg?.let(::roundDose),
                ) else it
            })
        })
    }

    fun setDose(drugId: Long, indicationId: Long, dosePerKg: Double) = changeDrug(drugId) { drug ->
        drug.copy(indications = drug.indications.map { if (it.id == indicationId) it.copy(dosePerKg = roundDose(dosePerKg)) else it })
    }

    fun setMaxDose(drugId: Long, indicationId: Long, maxPerKg: Double) = changeDrug(drugId) { drug ->
        drug.copy(indications = drug.indications.map { if (it.id == indicationId) it.copy(maxPerKg = roundDose(maxPerKg)) else it })
    }

    /** Supprimer une indication écrite avec « Autre » la retire aussi de la liste proposée. */
    fun deleteIndication(drugId: Long, indicationId: Long) = update { d ->
        val name = d.drugs.firstOrNull { it.id == drugId }?.indications?.firstOrNull { it.id == indicationId }?.name
        val next = d.copy(drugs = d.drugs.map { drug ->
            if (drug.id == drugId) drug.copy(indications = drug.indications.filterNot { it.id == indicationId }) else drug
        })
        if (name != null) withoutCustom(next, listOf(name)) else next
    }

    fun addStarterList() = update { d ->
        var id = nextId(d)
        val added = STARTER.map { (name, inds) ->
            val drugId = id++
            Drug(drugId, name, inds.map { (n, dose, unit) -> Indication(id++, n, dose, unit) })
        }
        d.copy(drugs = d.drugs + added)
    }

    private fun serialize(d: SedationData): String = JSONObject().apply {
        put("version", 1)
        put("drugs", JSONArray().apply {
            d.drugs.forEach { drug ->
                val o = JSONObject().put("id", drug.id).put("name", drug.name).put("indications", JSONArray().apply {
                    drug.indications.forEach {
                        val i = JSONObject().put("id", it.id).put("name", it.name).put("dose", it.dosePerKg)
                            .put("unit", it.unit.name).put("perHour", it.perHour)
                        it.maxPerKg?.let { m -> i.put("doseMax", m) }
                        put(i)
                    }
                })
                o.put("info", drug.info).put("maxUnit", drug.maxUnit.name).put("useIdeal", drug.useIdeal).put("remarks", drug.remarks)
                drug.maxDose?.let { o.put("maxDose", it) }
                put(o)
            }
        })
        put("customIndications", JSONArray(d.customIndications))
    }.toString()

    private fun parse(text: String): SedationData {
        val root = JSONObject(text)
        val drugs = root.optJSONArray("drugs") ?: JSONArray()
        val custom = root.optJSONArray("customIndications") ?: JSONArray()
        return SedationData((0 until drugs.length()).map { drugs.getJSONObject(it) }.map { o ->
            val inds = o.optJSONArray("indications") ?: JSONArray()
            Drug(
                o.getLong("id"),
                o.getString("name"),
                (0 until inds.length()).map { inds.getJSONObject(it) }.map {
                    Indication(
                        it.getLong("id"), it.getString("name"), it.getDouble("dose"), DoseUnit.of(it.optString("unit")),
                        it.optBoolean("perHour", false),
                        if (it.has("doseMax")) it.getDouble("doseMax") else null,
                    )
                },
                info = o.optString("info", ""),
                maxDose = if (o.has("maxDose")) o.getDouble("maxDose") else null,
                maxUnit = DoseUnit.of(o.optString("maxUnit")),
                useIdeal = o.optBoolean("useIdeal", false),
                remarks = o.optString("remarks", ""),
            )
        }, (0 until custom.length()).map { custom.getString(it) })
    }
}

/** Arrondi à 3 décimales, pour éviter les 0,30000000004 après plusieurs appuis sur + ou −. */
fun roundDose(v: Double): Double = (v * 1000).roundToLong() / 1000.0

/** Pas des boutons + et − : plus fin pour les petites posologies. */
fun doseStep(v: Double, up: Boolean): Double {
    val ref = if (up) v else v - 1e-9
    return when {
        ref < 0.1 -> 0.01
        ref < 1.0 -> 0.05
        ref < 5.0 -> 0.1
        ref < 20.0 -> 0.5
        else -> 1.0
    }
}

/** Nombre à la française, sans zéros inutiles (0,3 ; 1,25 ; 70). */
fun formatNumber(v: Double, maxDecimals: Int = 3): String {
    val s = String.format(Locale.FRENCH, "%.${maxDecimals}f", v)
    return if (s.contains(',')) s.trimEnd('0').trimEnd(',') else s
}

/** Dose totale arrondie selon sa taille : 140 mg, 21 mg, 3,5 mg, 0,35 mg. */
fun formatDose(v: Double): String = when {
    v >= 100 -> formatNumber(v, 0)
    v >= 10 -> formatNumber(v, 1)
    v >= 1 -> formatNumber(v, 2)
    else -> formatNumber(v, 3)
}

/** Lit un nombre saisi avec une virgule ou un point. */
fun parseNumber(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

/** Poids idéal théorique (formule de Devine), en kg, à partir de la taille en cm. */
fun idealWeight(heightCm: Double, male: Boolean): Double =
    (if (male) 50.0 else 45.5) + 0.91 * (heightCm - 152.4)
