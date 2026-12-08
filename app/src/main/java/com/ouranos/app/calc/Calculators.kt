package com.ouranos.app.calc

// ---------- Trou anionique plasmatique ----------
private val taNa = CalcField("na", "Sodium", "mmol/L")
private val taCl = CalcField("cl", "Chlore", "mmol/L")
private val taHco3 = CalcField("hco3", "Bicarbonate", "mmol/L")
private val taK = CalcField("k", "Potassium (facultatif)", "mmol/L", optional = true)
private val taAlb = CalcField("alb", "Albumine (facultatif)", "g/L", optional = true)

val TrouAnioniquePlasmatique = CalcSpec(
    title = "Trou anionique plasmatique",
    sections = listOf(CalcSection("Ionogramme sanguin", listOf(taNa, taCl, taHco3, taK, taAlb))),
    note = "TA = Na − (Cl + HCO₃), normale 12 ± 4 mmol/L. Avec K : 16 ± 4 mmol/L. " +
        "Correction par l'albumine : TA + 0,25 × (40 − albumine).",
) { v, _ ->
    missing(v, taNa, taCl, taHco3)?.let { return@CalcSpec it }
    val ta = v["na"]!! - (v["cl"]!! + v["hco3"]!!)
    val lines = mutableListOf(
        CalcLine("Trou anionique", "${fmt(ta)} mmol/L", "Normale 8 à 16 mmol/L", toneFor(ta, 8.0, 16.0)),
    )
    v["k"]?.let { k ->
        val taK = ta + k
        lines += CalcLine("Trou anionique avec K", "${fmt(taK)} mmol/L", "Normale 12 à 20 mmol/L", toneFor(taK, 12.0, 20.0))
    }
    v["alb"]?.let { alb ->
        val corr = ta + 0.25 * (40 - alb)
        lines += CalcLine("Trou anionique corrigé (albumine)", "${fmt(corr)} mmol/L", "Normale 8 à 16 mmol/L", toneFor(corr, 8.0, 16.0))
    }
    val ref = lines.last().tone
    lines += CalcLine(
        "Interprétation", when (ref) {
            Tone.HIGH -> "Trou anionique augmenté"
            Tone.LOW -> "Trou anionique bas"
            else -> "Trou anionique normal"
        },
        if (ref == Tone.HIGH) "Évoque une acidose métabolique avec anions indosés (lactates, cétose, toxiques, insuffisance rénale)"
        else if (ref == Tone.NORMAL) "En cas d'acidose métabolique : acidose hyperchlorémique" else "Penser à une hypoalbuminémie",
        ref,
    )
    CalcOutcome.Ok(lines)
}

// ---------- Trou anionique urinaire ----------
private val tauNa = CalcField("una", "Sodium urinaire", "mmol/L")
private val tauK = CalcField("uk", "Potassium urinaire", "mmol/L")
private val tauCl = CalcField("ucl", "Chlore urinaire", "mmol/L")

val TrouAnioniqueUrinaire = CalcSpec(
    title = "Trou anionique urinaire",
    sections = listOf(CalcSection("Ionogramme urinaire", listOf(tauNa, tauK, tauCl))),
    note = "TAU = (Na + K) − Cl urinaires. À interpréter en cas d'acidose métabolique à trou anionique plasmatique normal.",
) { v, _ ->
    missing(v, tauNa, tauK, tauCl)?.let { return@CalcSpec it }
    val tau = v["una"]!! + v["uk"]!! - v["ucl"]!!
    CalcOutcome.Ok(
        listOf(
            CalcLine("Trou anionique urinaire", "${fmt(tau)} mmol/L", tone = if (tau < 0) Tone.NORMAL else Tone.HIGH),
            CalcLine(
                "Interprétation",
                if (tau < 0) "Négatif : excrétion d'ammonium conservée" else "Positif ou nul : excrétion d'ammonium insuffisante",
                if (tau < 0) "Évoque une origine extrarénale (pertes digestives de bicarbonates, ex. diarrhée)"
                else "Évoque une origine rénale (acidose tubulaire)",
                if (tau < 0) Tone.NORMAL else Tone.HIGH,
            ),
        )
    )
}

// ---------- Natrémie corrigée ----------
private val ncNa = CalcField("na", "Sodium mesuré", "mmol/L")
private val ncProt = CalcField("prot", "Protides", "g/L", option = "prot")
private val ncGly = CalcField("gly", "Glycémie", "mmol/L", option = "gly")
private val ncTg = CalcField("tg", "Triglycérides", "mmol/L", option = "tg")

val NatremieCorrigee = CalcSpec(
    title = "Natrémie corrigée",
    optionsTitle = "Corriger par",
    options = listOf(CalcOption("prot", "Protides"), CalcOption("gly", "Glycémie"), CalcOption("tg", "Triglycérides")),
    defaultOptions = setOf("gly"),
    sections = listOf(CalcSection("Valeurs", listOf(ncNa, ncProt, ncGly, ncTg))),
    note = "Protides : Na × 93 ÷ (99,1 − 0,073 × protides). " +
        "Glycémie : Na + 1,6 × (glycémie − 5,5) ÷ 5,5 (Katz ; Hillier utilise 2,4). " +
        "Triglycérides : Na + 0,002 × TG en mg/dL (TG mmol/L × 88,5).",
) { v, selected ->
    if (selected.isEmpty()) return@CalcSpec CalcOutcome.Missing("Choisis au moins une correction")
    val needed = buildList {
        add(ncNa)
        if ("prot" in selected) add(ncProt)
        if ("gly" in selected) add(ncGly)
        if ("tg" in selected) add(ncTg)
    }
    missing(v, *needed.toTypedArray())?.let { return@CalcSpec it }
    val na = v["na"]!!
    val lines = mutableListOf<CalcLine>()
    if ("prot" in selected) {
        val water = 99.1 - 0.073 * v["prot"]!!
        val c = na * 93.0 / water
        lines += CalcLine("Corrigée par les protides", "${fmt(c)} mmol/L", "Eau plasmatique estimée ${fmt(water)} %", toneFor(c, 135.0, 145.0))
    }
    if ("gly" in selected) {
        val excess = v["gly"]!! - 5.5
        val katz = na + 1.6 * excess / 5.5
        val hillier = na + 2.4 * excess / 5.5
        lines += CalcLine("Corrigée par la glycémie (Katz)", "${fmt(katz)} mmol/L", "Hillier : ${fmt(hillier)} mmol/L", toneFor(katz, 135.0, 145.0))
    }
    if ("tg" in selected) {
        val c = na + 0.002 * v["tg"]!! * 88.5
        lines += CalcLine("Corrigée par les triglycérides", "${fmt(c)} mmol/L", null, toneFor(c, 135.0, 145.0))
    }
    lines += CalcLine("Normes", "135 à 145 mmol/L")
    CalcOutcome.Ok(lines)
}

// ---------- Calcémie corrigée ----------
private val ccCa = CalcField("ca", "Calcium total", "mmol/L")
private val ccAlb = CalcField("alb", "Albumine", "g/L", option = "alb")
private val ccProt = CalcField("prot", "Protides", "g/L", option = "prot")

val CalcemieCorrigee = CalcSpec(
    title = "Calcémie corrigée",
    optionsTitle = "Corriger par",
    options = listOf(CalcOption("alb", "Albumine"), CalcOption("prot", "Protides")),
    defaultOptions = setOf("alb"),
    singleOption = true,
    sections = listOf(CalcSection("Valeurs", listOf(ccCa, ccAlb, ccProt))),
    note = "Albumine : Ca + 0,025 × (40 − albumine). Protides : Ca ÷ (0,55 + protides ÷ 160).",
) { v, selected ->
    val byAlb = "alb" in selected
    missing(v, ccCa, if (byAlb) ccAlb else ccProt)?.let { return@CalcSpec it }
    val ca = v["ca"]!!
    val c = if (byAlb) ca + 0.025 * (40 - v["alb"]!!) else ca / (0.55 + v["prot"]!! / 160.0)
    val tone = toneFor(c, 2.20, 2.60)
    CalcOutcome.Ok(
        listOf(
            CalcLine("Calcémie corrigée", "${fmt(c, 2)} mmol/L", "Normale 2,20 à 2,60 mmol/L", tone),
            CalcLine(
                "Interprétation",
                when (tone) { Tone.LOW -> "Hypocalcémie"; Tone.HIGH -> "Hypercalcémie"; else -> "Calcémie normale" },
                tone = tone,
            ),
        )
    )
}

// ---------- Pression artérielle moyenne ----------
private val pas = CalcField("pas", "Pression systolique (PAS)", "mmHg")
private val pad = CalcField("pad", "Pression diastolique (PAD)", "mmHg")

val PressionArterielleMoyenne = CalcSpec(
    title = "Pression artérielle moyenne",
    sections = listOf(CalcSection("Pression artérielle", listOf(pas, pad))),
    note = "PAM = (PAS + 2 × PAD) ÷ 3. Objectif habituel ≥ 65 mmHg.",
) { v, _ ->
    missing(v, pas, pad)?.let { return@CalcSpec it }
    val pam = (v["pas"]!! + 2 * v["pad"]!!) / 3
    val tone = toneFor(pam, 65.0, 105.0)
    CalcOutcome.Ok(
        listOf(
            CalcLine("PAM", "${fmt(pam, 0)} mmHg", "Habituellement 70 à 105 mmHg", tone),
            CalcLine(
                "Interprétation",
                when (tone) { Tone.LOW -> "PAM basse (< 65 mmHg)"; Tone.HIGH -> "PAM élevée"; else -> "PAM dans les valeurs habituelles" },
                tone = tone,
            ),
        )
    )
}

// ---------- PSE d'héparine non fractionnée (HNF) ----------
private val hnfUi = CalcField("ui", "Héparine dans la seringue", "UI")
private val hnfVol = CalcField("vol", "Volume total de la seringue", "mL")
private val hnfDose = CalcField("dose", "Posologie journalière", "UI/24 h")

val PseHeparine = CalcSpec(
    title = "PSE d'HNF",
    sections = listOf(
        CalcSection("Composition de la seringue", listOf(hnfUi, hnfVol)),
        CalcSection("Prescription", listOf(hnfDose)),
    ),
    note = "Concentration = UI ÷ volume. Débit (mL/h) = posologie (UI/24 h) ÷ 24 ÷ concentration. " +
        "Exemple : 25 000 UI dans 50 mL (500 UI/mL) pour 20 000 UI/24 h → 1,7 mL/h.",
) { v, _ ->
    missing(v, hnfUi, hnfVol, hnfDose)?.let { return@CalcSpec it }
    val ui = v["ui"]!!
    val vol = v["vol"]!!
    val dose = v["dose"]!!
    if (ui <= 0 || vol <= 0 || dose <= 0) return@CalcSpec CalcOutcome.Missing("Les valeurs doivent être supérieures à 0")
    val conc = ui / vol
    val uiH = dose / 24.0
    val debit = uiH / conc
    val dureeH = vol / debit
    val heures = dureeH.toInt()
    val minutes = Math.round((dureeH - heures) * 60).toInt()
    val duree = if (minutes == 60) "${heures + 1} h 00" else "$heures h ${minutes.toString().padStart(2, '0')}"
    CalcOutcome.Ok(
        listOf(
            CalcLine("Vitesse du PSE", "${fmt(debit, 1)} mL/h", "Valeur exacte : ${fmt(debit, 2)} mL/h", Tone.NORMAL),
            CalcLine("Concentration", "${fmt(conc, 0)} UI/mL"),
            CalcLine("Dose horaire", "${fmt(uiH, 0)} UI/h"),
            CalcLine("Durée de la seringue", duree, "Volume ${fmt(vol, 0)} mL à ${fmt(debit, 1)} mL/h"),
        )
    )
}
