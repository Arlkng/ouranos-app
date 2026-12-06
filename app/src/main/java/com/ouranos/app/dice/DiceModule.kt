package com.ouranos.app.dice

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Un dé : bornes saisies et dernier résultat. */
private class Die(min: String = "1", max: String = "6") {
    var min by mutableStateOf(min)
    var max by mutableStateOf(max)
    var value by mutableStateOf<Long?>(null)
    val bounds: Pair<Long, Long>?
        get() {
            val a = min.trim().toLongOrNull() ?: return null
            val b = max.trim().toLongOrNull() ?: return null
            return minOf(a, b) to maxOf(a, b)
        }
}

/** Les dés restent tant que l'appli est ouverte. */
private object DiceMemory {
    val dice = mutableStateListOf(Die())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiceModule(onExit: () -> Unit) {
    val dice = DiceMemory.dice
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var rolling by remember { mutableStateOf(false) }
    val spin = remember { Animatable(0f) }

    fun roll() {
        if (rolling) return
        rolling = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            launch { spin.snapTo(0f); spin.animateTo(720f, tween(700)) }
            // Les chiffres défilent un instant avant de s'arrêter, comme un vrai lancer.
            repeat(10) {
                dice.forEach { d -> d.bounds?.let { (a, b) -> d.value = Random.nextLong(a, b + 1) } }
                delay(60)
            }
            dice.forEach { d -> d.value = d.bounds?.let { (a, b) -> Random.nextLong(a, b + 1) } }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            rolling = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Dé") },
                navigationIcon = { IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour") } },
                actions = { IconButton(onClick = { dice += Die() }) { Icon(Icons.Filled.Add, contentDescription = "Ajouter un dé") } },
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp)) {
                val values = dice.mapNotNull { it.value }
                if (dice.size > 1 && values.size == dice.size && !rolling) {
                    Text(
                        "Total : ${values.sum()}",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
                    )
                }
                Button(
                    onClick = { roll() },
                    enabled = dice.isNotEmpty() && dice.all { it.bounds != null },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) { Text(if (dice.size > 1) "Lancer les ${dice.size} dés" else "Lancer", style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) { padding ->
        if (dice.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Appuie sur + pour ajouter un dé", textAlign = TextAlign.Center)
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(dice, key = { _, d -> System.identityHashCode(d) }) { i, d ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Face du dé avec le résultat
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(84.dp).rotate(if (rolling) spin.value else 0f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val text = d.value?.toString() ?: "?"
                                Text(
                                    text,
                                    fontSize = if (text.length <= 3) 36.sp else if (text.length <= 5) 24.sp else 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Dé ${i + 1}", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val numbers = KeyboardOptions(keyboardType = KeyboardType.Number)
                                fun clean(v: String) = v.filterIndexed { k, c -> c.isDigit() || (k == 0 && c == '-') }.take(9)
                                OutlinedTextField(
                                    value = d.min, onValueChange = { d.min = clean(it); d.value = null },
                                    label = { Text("De") }, singleLine = true, keyboardOptions = numbers,
                                    isError = d.min.isNotBlank() && d.min.toLongOrNull() == null,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                OutlinedTextField(
                                    value = d.max, onValueChange = { d.max = clean(it); d.value = null },
                                    label = { Text("À") }, singleLine = true, keyboardOptions = numbers,
                                    isError = d.max.isNotBlank() && d.max.toLongOrNull() == null,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        IconButton(onClick = { dice.remove(d) }) { Icon(Icons.Filled.Delete, contentDescription = "Retirer ce dé") }
                    }
                }
            }
        }
    }
}
