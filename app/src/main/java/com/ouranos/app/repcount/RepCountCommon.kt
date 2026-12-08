package com.ouranos.app.repcount

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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

/** Graphique de la charge maximale d'un exercice au fil des séances. */
@Composable
fun WeightChartDialog(exerciseId: Long, onDismiss: () -> Unit) {
    val data by RepCountStore.state.collectAsState()
    val name = data.exercise(exerciseId)?.name ?: "Exercice"
    val points = remember(data) { RepCountStore.history(exerciseId) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = { WeightChart(points) },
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
