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

/** Une indication d'une drogue (par exemple « Induction » ou « Sédation procédurale ») et sa posologie par kilo. */
data class Indication(val id: Long, val name: String, val dosePerKg: Double, val unit: DoseUnit)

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
)

/** Dose calculée pour une drogue : [dose] est plafonnée à la dose max, [raw] est le calcul brut. */
data class DoseResult(val dose: Double, val raw: Double, val capped: Boolean)

/** Conversion entre unités (mg et µg seulement) ; null si impossible. */
fun convertDose(v: Double, from: DoseUnit, to: DoseUnit): Double? = when {
    from == to -> v
    from == DoseUnit.MG && to == DoseUnit.UG -> v * 1000
    from == DoseUnit.UG && to == DoseUnit.MG -> v / 1000
    else -> null
}

fun computeDose(drug: Drug, ind: Indication, weightKg: Double): DoseResult {
    val raw = ind.dosePerKg * weightKg
    val max = drug.maxDose?.let { convertDose(it, drug.maxUnit, ind.unit) }
    return if (max != null && raw > max) DoseResult(max, raw, true) else DoseResult(raw, raw, false)
}

data class SedationData(val drugs: List<Drug> = emptyList())

/** Liste de départ proposée quand la liste est vide : posologies adultes usuelles, à vérifier et ajuster. */
private val STARTER: List<Pair<String, List<Triple<String, Double, DoseUnit>>>> = listOf(
    "Étomidate" to listOf(Triple("Induction séquence rapide", 0.3, DoseUnit.MG)),
    "Kétamine" to listOf(
        Triple("Induction séquence rapide", 2.0, DoseUnit.MG),
        Triple("Sédation procédurale", 1.0, DoseUnit.MG),
    ),
    "Propofol" to listOf(
        Triple("Induction", 2.0, DoseUnit.MG),
        Triple("Sédation procédurale", 1.0, DoseUnit.MG),
    ),
    "Midazolam" to listOf(Triple("Sédation procédurale", 0.05, DoseUnit.MG)),
    "Sufentanil" to listOf(Triple("Induction", 0.2, DoseUnit.UG)),
    "Succinylcholine" to listOf(Triple("Curarisation séquence rapide", 1.0, DoseUnit.MG)),
    "Rocuronium" to listOf(Triple("Curarisation séquence rapide", 1.2, DoseUnit.MG)),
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

    fun addDrug(name: String, indication: String, dosePerKg: Double, unit: DoseUnit) = update { d ->
        val id = nextId(d)
        d.copy(drugs = d.drugs + Drug(id, name.trim(), listOf(Indication(id + 1, indication.trim(), roundDose(dosePerKg), unit))))
    }

    fun editDrug(drugId: Long, name: String, info: String, maxDose: Double?, maxUnit: DoseUnit, useIdeal: Boolean) =
        changeDrug(drugId) {
            it.copy(name = name.trim(), info = info.trim(), maxDose = maxDose?.let(::roundDose), maxUnit = maxUnit, useIdeal = useIdeal)
        }

    fun deleteDrug(drugId: Long) = update { d -> d.copy(drugs = d.drugs.filterNot { it.id == drugId }) }

    fun addIndication(drugId: Long, name: String, dosePerKg: Double, unit: DoseUnit) = update { d ->
        val id = nextId(d)
        d.copy(drugs = d.drugs.map {
            if (it.id == drugId) it.copy(indications = it.indications + Indication(id, name.trim(), roundDose(dosePerKg), unit)) else it
        })
    }

    fun editIndication(drugId: Long, indicationId: Long, name: String, dosePerKg: Double, unit: DoseUnit) = changeDrug(drugId) { drug ->
        drug.copy(indications = drug.indications.map {
            if (it.id == indicationId) it.copy(name = name.trim(), dosePerKg = roundDose(dosePerKg), unit = unit) else it
        })
    }

    fun setDose(drugId: Long, indicationId: Long, dosePerKg: Double) = changeDrug(drugId) { drug ->
        drug.copy(indications = drug.indications.map { if (it.id == indicationId) it.copy(dosePerKg = roundDose(dosePerKg)) else it })
    }

    fun deleteIndication(drugId: Long, indicationId: Long) = changeDrug(drugId) { drug ->
        drug.copy(indications = drug.indications.filterNot { it.id == indicationId })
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
                        put(JSONObject().put("id", it.id).put("name", it.name).put("dose", it.dosePerKg).put("unit", it.unit.name))
                    }
                })
                o.put("info", drug.info).put("maxUnit", drug.maxUnit.name).put("useIdeal", drug.useIdeal)
                drug.maxDose?.let { o.put("maxDose", it) }
                put(o)
            }
        })
    }.toString()

    private fun parse(text: String): SedationData {
        val drugs = JSONObject(text).optJSONArray("drugs") ?: JSONArray()
        return SedationData((0 until drugs.length()).map { drugs.getJSONObject(it) }.map { o ->
            val inds = o.optJSONArray("indications") ?: JSONArray()
            Drug(
                o.getLong("id"),
                o.getString("name"),
                (0 until inds.length()).map { inds.getJSONObject(it) }.map {
                    Indication(it.getLong("id"), it.getString("name"), it.getDouble("dose"), DoseUnit.of(it.optString("unit")))
                },
                info = o.optString("info", ""),
                maxDose = if (o.has("maxDose")) o.getDouble("maxDose") else null,
                maxUnit = DoseUnit.of(o.optString("maxUnit")),
                useIdeal = o.optBoolean("useIdeal", false),
            )
        })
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
