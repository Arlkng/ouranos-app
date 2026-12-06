package com.ouranos.app.beeper

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.ceil

private val WorkColor = SportGreen
private val RestColor = SportMint
private val BetweenColor = SportLime

@Composable
fun BeeperModule(onExit: () -> Unit) {
    val context = LocalContext.current
    remember { BeeperSettings.load(context); true }
    var chrono by rememberSaveable { mutableStateOf(false) }
    BeeperTheme {
        if (chrono) {
            BackHandler { chrono = false }
            ChronoScreen(onCancel = { chrono = false })
        } else {
            SetupScreen(onExit = onExit, onGo = { BeeperSettings.save(context); chrono = true })
        }
    }
}

// ---------- Réglage des séries ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(onExit: () -> Unit, onGo: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(Unit) { onDispose { BeeperSettings.save(context) } }
    val series = BeeperSettings.series
    val phases = buildPhases(series, BeeperSettings.betweenSeconds)
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("Beeper") },
                navigationIcon = { IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = {
                    IconButton(onClick = { series += SeriesDraft() }) { Icon(Icons.Filled.Add, contentDescription = "Ajouter une série") }
                },
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)) {
                Text(
                    if (phases.isEmpty()) "Ajoute une série avec un temps de travail"
                    else "Durée totale : ${mmss(phases.sumOf { it.seconds })}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onGo, enabled = phases.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Aller au chrono")
                }
            }
        },
    ) { padding ->
        if (series.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Appuie sur + en haut à droite pour ajouter une série", textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(series, key = { _, s -> System.identityHashCode(s) }) { i, s ->
                SeriesCard(i + 1, s, onDelete = { series.remove(s) })
            }
            if (series.size > 1) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Repos entre les séries", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Mets 0:00 si tu n'en veux pas.", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                            MinSecInput(
                                BeeperSettings.betweenMin, BeeperSettings.betweenSec,
                                { BeeperSettings.betweenMin = it }, { BeeperSettings.betweenSec = it },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesCard(number: Int, s: SeriesDraft, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Série $number", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Supprimer la série") }
            }
            Text("Travail", style = MaterialTheme.typography.labelLarge, color = WorkColor)
            MinSecInput(s.workMin, s.workSec, { s.workMin = it }, { s.workSec = it })
            Text("Récupération", style = MaterialTheme.typography.labelLarge, color = RestColor)
            MinSecInput(s.restMin, s.restSec, { s.restMin = it }, { s.restSec = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cycles", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                FilledTonalIconButton(onClick = { if (s.cycles > 1) s.cycles-- }) { Icon(Icons.Filled.Remove, contentDescription = "Moins") }
                Text("${s.cycles}", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.width(56.dp), textAlign = TextAlign.Center)
                FilledTonalIconButton(onClick = { if (s.cycles < 99) s.cycles++ }) { Icon(Icons.Filled.Add, contentDescription = "Plus") }
            }
        }
    }
}

@Composable
private fun MinSecInput(min: String, sec: String, onMin: (String) -> Unit, onSec: (String) -> Unit) {
    val keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = min, onValueChange = { v -> onMin(v.filter { it.isDigit() }.take(3)) },
            suffix = { Text("min") }, singleLine = true, keyboardOptions = keyboard, modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        OutlinedTextField(
            value = sec,
            onValueChange = { v -> onSec(v.filter { it.isDigit() }.take(2).let { t -> if ((t.toIntOrNull() ?: 0) > 59) "59" else t }) },
            suffix = { Text("s") }, singleLine = true, keyboardOptions = keyboard, modifier = Modifier.weight(1f),
        )
    }
}

// ---------- Chrono ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChronoScreen(onCancel: () -> Unit) {
    val phases = remember { buildPhases(BeeperSettings.series, BeeperSettings.betweenSeconds) }
    val totalMs = remember { phases.sumOf { it.seconds } * 1000L }
    var started by rememberSaveable { mutableStateOf(false) }
    var running by rememberSaveable { mutableStateOf(false) }
    var elapsedMs by rememberSaveable { mutableLongStateOf(0L) }
    var lastBeepKey by remember { mutableIntStateOf(-1) }

    // L'écran reste allumé pendant le chrono.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Phase en cours et temps restant.
    var acc = 0L
    var index = phases.size
    for ((i, p) in phases.withIndex()) {
        if (elapsedMs < acc + p.seconds * 1000L) { index = i; break }
        acc += p.seconds * 1000L
    }
    val finished = index >= phases.size
    val phase = phases.getOrNull(index)
    val phaseRemainingMs = phase?.let { acc + it.seconds * 1000L - elapsedMs } ?: 0L
    val totalRemainingMs = (totalMs - elapsedMs).coerceAtLeast(0)

    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = System.nanoTime()
        while (running) {
            delay(50)
            val now = System.nanoTime()
            val before = elapsedMs
            elapsedMs = (elapsedMs + (now - last) / 1_000_000).coerceAtMost(totalMs)
            last = now
            // Bips : 3, 2, 1 secondes avant la fin de chaque phase, puis un bip de fin.
            var a = 0L
            for ((i, p) in phases.withIndex()) {
                val end = a + p.seconds * 1000L
                if (before < end && elapsedMs >= end) {
                    Beep.end(); lastBeepKey = i * 10
                } else if (elapsedMs in a until end) {
                    val remSec = ceil((end - elapsedMs) / 1000.0).toInt()
                    val key = i * 10 + remSec
                    if (remSec in 1..3 && p.seconds > remSec && key != lastBeepKey && before < end - remSec * 1000L) {
                        Beep.tick(); lastBeepKey = key
                    }
                }
                a = end
            }
            if (elapsedMs >= totalMs) running = false
        }
    }

    val color = when (phase?.kind) {
        PhaseKind.WORK -> WorkColor
        PhaseKind.REST -> RestColor
        PhaseKind.BETWEEN -> BetweenColor
        null -> WorkColor
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("Beeper · Chrono") },
                navigationIcon = { IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(0.9f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                val progress = if (phase == null) 1f else 1f - phaseRemainingMs.toFloat() / (phase.seconds * 1000f)
                val track = MaterialTheme.colorScheme.surfaceVariant
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = size.minDimension * 0.05f, cap = StrokeCap.Round)
                    val inset = stroke.width / 2
                    val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke.width, size.height - stroke.width)
                    val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                    drawArc(track, 0f, 360f, false, topLeft, arcSize, style = stroke)
                    drawArc(color, -90f, 360f * progress, false, topLeft, arcSize, style = stroke)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (finished) {
                        Text("Terminé !", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = WorkColor)
                    } else {
                        Text(phase!!.kind.label, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.SemiBold)
                        Text(
                            mmss(ceil(phaseRemainingMs / 1000.0).toInt()),
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                        )
                        Text("Série ${phase.series}/${phase.seriesCount}", style = MaterialTheme.typography.titleMedium, color = color)
                        Text("Cycle ${phase.cycle}/${phase.cycleCount}", style = MaterialTheme.typography.titleMedium, color = color)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Total restant ${mmss(ceil(totalRemainingMs / 1000.0).toInt())}",
                            style = MaterialTheme.typography.bodyLarge,
                            color = color,
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    finished -> Button(onClick = onCancel, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Terminer") }
                    !started -> Button(
                        onClick = { started = true; running = true },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) { Text("Démarrer", style = MaterialTheme.typography.titleMedium) }
                    running -> Button(onClick = { running = false }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Pause", style = MaterialTheme.typography.titleMedium)
                    }
                    else -> Button(onClick = { running = true }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Reprendre", style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (!finished) {
                    OutlinedButton(onClick = { running = false; onCancel() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Annuler")
                    }
                }
            }
        }
    }
}
