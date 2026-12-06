package com.ouranos.app.conversion

import java.math.BigDecimal
import java.math.MathContext

class MeasureUnit(val label: String, val toBase: (Double) -> Double, val fromBase: (Double) -> Double)

private fun linear(label: String, factor: Double) = MeasureUnit(label, { it * factor }, { it / factor })

class Category(val name: String, val units: List<MeasureUnit>)

val categories = listOf(
    Category("Longueur", listOf(
        linear("km", 1000.0), linear("m", 1.0), linear("cm", 0.01), linear("mm", 0.001), linear("µm", 1e-6),
        linear("mile", 1609.344), linear("yard", 0.9144), linear("pied", 0.3048), linear("pouce", 0.0254),
    )),
    Category("Masse", listOf(
        linear("t", 1000.0), linear("kg", 1.0), linear("g", 1e-3), linear("mg", 1e-6), linear("µg", 1e-9),
        linear("livre", 0.45359237), linear("once", 0.028349523125),
    )),
    Category("Volume", listOf(
        linear("m³", 1000.0), linear("L", 1.0), linear("dL", 0.1), linear("cL", 0.01), linear("mL", 1e-3),
        linear("µL", 1e-6), linear("gallon US", 3.785411784),
    )),
    Category("Surface", listOf(
        linear("km²", 1e6), linear("ha", 1e4), linear("m²", 1.0), linear("cm²", 1e-4), linear("mm²", 1e-6),
    )),
    Category("Température", listOf(
        MeasureUnit("°C", { it }, { it }),
        MeasureUnit("°F", { (it - 32) * 5 / 9 }, { it * 9 / 5 + 32 }),
        MeasureUnit("K", { it - 273.15 }, { it + 273.15 }),
    )),
    Category("Temps", listOf(
        linear("s", 1.0), linear("min", 60.0), linear("h", 3600.0), linear("jour", 86400.0), linear("semaine", 604800.0),
    )),
    Category("Vitesse", listOf(
        linear("m/s", 1.0), linear("km/h", 1 / 3.6), linear("mph", 0.44704), linear("nœud", 1852.0 / 3600),
    )),
    Category("Pression", listOf(
        linear("Pa", 1.0), linear("kPa", 1000.0), linear("bar", 1e5), linear("atm", 101325.0),
        linear("mmHg", 133.322387415), linear("cmH₂O", 98.0665),
    )),
    Category("Énergie", listOf(
        linear("J", 1.0), linear("kJ", 1000.0), linear("cal", 4.184), linear("kcal", 4184.0),
        linear("Wh", 3600.0), linear("kWh", 3.6e6),
    )),
)

fun convert(value: Double, from: MeasureUnit, to: MeasureUnit): Double = to.fromBase(from.toBase(value))

/** Nombre lisible : 6 chiffres significatifs, virgule décimale, sans zéros inutiles. */
fun pretty(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return "—"
    if (v == 0.0) return "0"
    val bd = BigDecimal(v).round(MathContext(6)).stripTrailingZeros()
    val s = if (bd.abs() >= BigDecimal("1e12") || bd.abs() < BigDecimal("1e-6")) bd.toString() else bd.toPlainString()
    return s.replace('.', ',')
}

fun parse(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()
