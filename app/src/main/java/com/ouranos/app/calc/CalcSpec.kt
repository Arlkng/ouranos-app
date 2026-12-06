package com.ouranos.app.calc

import java.util.Locale

/** Un champ de saisie. [option] : le champ n'apparaît que si cette option est cochée. */
data class CalcField(
    val key: String,
    val label: String,
    val unit: String,
    val optional: Boolean = false,
    val option: String? = null,
)

data class CalcSection(val title: String, val fields: List<CalcField>)

/** Case à cocher en haut de la page (ex. type de correction). */
data class CalcOption(val key: String, val label: String)

enum class Tone { NORMAL, HIGH, LOW, INFO }

data class CalcLine(val label: String, val value: String, val detail: String? = null, val tone: Tone = Tone.INFO)

sealed interface CalcOutcome {
    data class Ok(val lines: List<CalcLine>) : CalcOutcome
    data class Missing(val message: String) : CalcOutcome
}

data class CalcSpec(
    val title: String,
    val sections: List<CalcSection>,
    val options: List<CalcOption> = emptyList(),
    val optionsTitle: String = "",
    val defaultOptions: Set<String> = emptySet(),
    /** Une seule option à la fois (sinon plusieurs possibles). */
    val singleOption: Boolean = false,
    val note: String? = null,
    val compute: (v: Values, selected: Set<String>) -> CalcOutcome,
)

/** Accès aux valeurs saisies (virgule ou point acceptés). */
class Values(private val raw: Map<String, String>) {
    operator fun get(key: String): Double? = raw[key]?.trim()?.replace(',', '.')?.toDoubleOrNull()
}

fun fmt(v: Double, decimals: Int = 1): String = String.format(Locale.FRENCH, "%.${decimals}f", v)

fun toneFor(v: Double, low: Double, high: Double) = when {
    v < low -> Tone.LOW
    v > high -> Tone.HIGH
    else -> Tone.NORMAL
}

/** Message listant les champs obligatoires manquants. */
fun missing(v: Values, vararg fields: CalcField): CalcOutcome.Missing? {
    val absent = fields.filter { v[it.key] == null }
    return if (absent.isEmpty()) null
    else CalcOutcome.Missing("À renseigner : " + absent.joinToString(", ") { it.label.lowercase(Locale.FRENCH) })
}
