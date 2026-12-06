package com.ouranos.app.ira

/**
 * Calculs du module IRA (insuffisance rénale aiguë : fonctionnelle ou organique).
 *
 * Unités de saisie :
 * - sang : créatinine en µmol/L ; urée, sodium, potassium, bicarbonate en mmol/L
 * - urine : créatinine en mmol/L ; urée, sodium, potassium en mmol/L
 */
data class IraInputs(
    val pCreat: Double?, val pUree: Double?, val pNa: Double?, val pK: Double?, val pHco3: Double?,
    val uCreat: Double?, val uUree: Double?, val uNa: Double?, val uK: Double?,
)

enum class Verdict { FONCTIONNELLE, ORGANIQUE }

data class IraResult(
    val name: String,
    val formula: String,
    /** Valeur calculée, ou null si une donnée manque (ou division par zéro). */
    val value: Double?,
    val unit: String,
    val threshold: String,
    val verdict: Verdict?,
)

object IraCalc {
    private fun ratio(a: Double?, b: Double?): Double? =
        if (a == null || b == null || b == 0.0) null else a / b

    private fun result(
        name: String, formula: String, value: Double?, unit: String, threshold: String,
        isFunctional: (Double) -> Boolean,
    ) = IraResult(
        name, formula, value, unit, threshold,
        value?.let { if (isFunctional(it)) Verdict.FONCTIONNELLE else Verdict.ORGANIQUE },
    )

    fun compute(i: IraInputs): List<IraResult> {
        // Créatinine plasmatique convertie en mmol/L pour être dans la même unité que l'urine.
        val pCreatMmol = i.pCreat?.div(1000.0)
        val uOverPCreat = ratio(i.uCreat, pCreatMmol)
        return listOf(
            result("Urée / créatinine plasmatique", "Urée (mmol/L) ÷ créatinine (mmol/L)",
                ratio(i.pUree, pCreatMmol), "", "> 100 : fonctionnelle") { it > 100 },
            result("Urée urinaire / plasmatique", "U urée ÷ P urée",
                ratio(i.uUree, i.pUree), "", "> 10 : fonctionnelle") { it > 10 },
            result("Créatinine urinaire / plasmatique", "U créat ÷ P créat",
                uOverPCreat, "", "> 30 : fonctionnelle") { it > 30 },
            result("Na urinaire / K urinaire", "U Na ÷ U K",
                ratio(i.uNa, i.uK), "", "< 1 : fonctionnelle") { it < 1 },
            result("FE Na", "(U Na ÷ P Na) ÷ (U créat ÷ P créat) × 100",
                ratio(ratio(i.uNa, i.pNa), uOverPCreat)?.times(100), "%", "< 1 % : fonctionnelle") { it < 1 },
            result("FE urée", "(U urée ÷ P urée) ÷ (U créat ÷ P créat) × 100",
                ratio(ratio(i.uUree, i.pUree), uOverPCreat)?.times(100), "%", "< 35 % : fonctionnelle") { it < 35 },
            result("Natriurèse", "Sodium urinaire",
                i.uNa, "mmol/L", "< 20 : fonctionnelle") { it < 20 },
        )
    }
}
