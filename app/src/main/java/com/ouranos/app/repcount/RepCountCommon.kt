package com.ouranos.app.repcount

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val shortDate: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yy", Locale.FRENCH)
val longDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)

fun Long.zoned() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

fun kg(v: Double): String =
    if (v == Math.floor(v)) "%.0f kg".format(Locale.FRENCH, v) else "%.1f kg".format(Locale.FRENCH, v)

fun km(v: Double): String =
    if (v == Math.floor(v)) "%.0f km".format(Locale.FRENCH, v) else "%.2f km".format(Locale.FRENCH, v).replace(Regex("0 km$"), " km")

/** 1 h 02 min 15 → « 1:02:15 » ; 28 min 30 → « 28:30 ». */
fun duration(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Allure en secondes par km → « 5'29/km ». */
fun pace(secondsPerKm: Double): String {
    val t = Math.round(secondsPerKm).toInt()
    return "%d'%02d/km".format(t / 60, t % 60)
}

/** Graphique d'un exercice : charge maximale par séance, ou distance et allure pour une course. */
@Composable
fun WeightChartDialog(exerciseId: Long, onDismiss: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val ex = data.exercise(exerciseId)
    val name = ex?.name ?: "Exercice"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            if (ex?.cardio == true) RunCharts(RepCountStore.runHistory(exerciseId))
            else WeightChart(remember(data) { RepCountStore.history(exerciseId) })
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } },
    )
}

@Composable
fun WeightChart(points: List<WeightPoint>, modifier: Modifier = Modifier) = LineChart(
    points = points,
    title = "Charge maximale par séance",
    empty = "Pas encore de poids enregistré pour cet exercice.",
    format = ::kg,
    footer = { "Record : ${kg(it.maxOf { p -> p.weight })} · Dernière : ${kg(it.last().weight)} · ${it.size} séance${if (it.size > 1) "s" else ""}" },
    modifier = modifier,
)

fun cm(v: Double): String =
    if (v == Math.floor(v)) "%.0f cm".format(Locale.FRENCH, v) else "%.1f cm".format(Locale.FRENCH, v)

/** Distance puis allure de chaque course. */
@Composable
fun RunCharts(runs: List<RunPoint>, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        LineChart(
            points = runs.map { WeightPoint(it.date, it.km) }, title = "Distance par course (km)",
            empty = "Pas encore de course enregistrée : note la distance et le temps dans une séance.",
            format = ::km,
            footer = { p -> "Plus longue : ${km(p.maxOf { it.weight })} · Total : ${km(p.sumOf { it.weight })} · ${p.size} course${if (p.size > 1) "s" else ""}" },
        )
        if (runs.isNotEmpty()) {
            androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
            LineChart(
                points = runs.map { WeightPoint(it.date, it.pace) }, title = "Allure (min/km, plus bas = plus rapide)",
                empty = "", format = ::pace,
                footer = { p -> "Meilleure : ${pace(p.minOf { it.weight })} · Dernière : ${pace(p.last().weight)}" },
            )
        }
    }
}

fun pct(v: Double): String = "%.1f %%".format(Locale.FRENCH, v)

/** Courbe simple : valeurs dans le temps. */
@Composable
fun LineChart(
    points: List<WeightPoint>,
    title: String,
    empty: String,
    format: (Double) -> String,
    footer: (List<WeightPoint>) -> String,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) {
        Text(empty, modifier = modifier)
        return
    }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val min = points.minOf { it.weight }
    val max = points.maxOf { it.weight }
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.height(180.dp).padding(end = 8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text(format(max), style = MaterialTheme.typography.labelSmall)
                if (max != min) Text(format((max + min) / 2), style = MaterialTheme.typography.labelSmall)
                if (max != min) Text(format(min), style = MaterialTheme.typography.labelSmall)
            }
            Box(Modifier.weight(1f).height(180.dp)) {
                Canvas(Modifier.fillMaxWidth().height(180.dp)) {
                    val pad = 8.dp.toPx()
                    val w = size.width - 2 * pad
                    val h = size.height - 2 * pad
                    for (i in 0..4) {
                        val y = pad + h * i / 4
                        drawLine(grid, Offset(pad, y), Offset(size.width - pad, y), strokeWidth = 1f)
                    }
                    val range = (max - min).takeIf { it > 0 } ?: 1.0
                    // Abscisse : le temps réel entre les mesures (pas seulement leur ordre).
                    val t0 = points.first().date
                    val span = (points.last().date - t0).toFloat()
                    val pts = points.mapIndexed { i, p ->
                        val x = when {
                            points.size == 1 -> pad + w / 2
                            span <= 0f -> pad + w * i / (points.size - 1)
                            else -> pad + w * ((p.date - t0) / span)
                        }
                        val y = if (max == min) pad + h / 2 else pad + h * (1 - ((p.weight - min) / range)).toFloat()
                        Offset(x, y)
                    }
                    val path = Path().apply { pts.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                    drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                    pts.forEach { drawCircle(line, radius = 4.dp.toPx(), center = it) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(shortDate.format(points.first().date.zoned()), style = MaterialTheme.typography.labelSmall)
            if (points.size > 1) Text(shortDate.format(points.last().date.zoned()), style = MaterialTheme.typography.labelSmall)
        }
        Text(
            footer(points),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
