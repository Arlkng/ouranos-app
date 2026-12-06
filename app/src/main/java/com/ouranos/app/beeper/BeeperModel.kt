package com.ouranos.app.beeper

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Une série en cours de réglage (les champs sont du texte pour la saisie). */
class SeriesDraft(work: Int = 30, rest: Int = 15, cycles: Int = 5) {
    var workMin by mutableStateOf((work / 60).toString())
    var workSec by mutableStateOf((work % 60).toString())
    var restMin by mutableStateOf((rest / 60).toString())
    var restSec by mutableStateOf((rest % 60).toString())
    var cycles by mutableIntStateOf(cycles)

    val workSeconds get() = toSeconds(workMin, workSec)
    val restSeconds get() = toSeconds(restMin, restSec)
}

fun toSeconds(min: String, sec: String) = (min.toIntOrNull() ?: 0) * 60 + (sec.toIntOrNull() ?: 0)

fun mmss(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** Réglages du Beeper, gardés sur le téléphone. */
object BeeperSettings {
    val series = mutableStateListOf<SeriesDraft>()
    var betweenMin by mutableStateOf("1")
    var betweenSec by mutableStateOf("0")
    private var loaded = false

    val betweenSeconds get() = toSeconds(betweenMin, betweenSec)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.getSharedPreferences("beeper", Context.MODE_PRIVATE)
        val text = prefs.getString("settings", null)
        if (text == null) {
            series += SeriesDraft()
            return
        }
        runCatching {
            val o = JSONObject(text)
            val arr = o.getJSONArray("series")
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                series += SeriesDraft(s.getInt("work"), s.getInt("rest"), s.getInt("cycles"))
            }
            val b = o.optInt("between", 60)
            betweenMin = (b / 60).toString(); betweenSec = (b % 60).toString()
        }.onFailure { if (series.isEmpty()) series += SeriesDraft() }
    }

    fun save(context: Context) {
        val o = JSONObject()
        o.put("series", JSONArray().apply {
            series.forEach { put(JSONObject().put("work", it.workSeconds).put("rest", it.restSeconds).put("cycles", it.cycles)) }
        })
        o.put("between", betweenSeconds)
        context.getSharedPreferences("beeper", Context.MODE_PRIVATE).edit().putString("settings", o.toString()).apply()
    }
}

enum class PhaseKind(val label: String) { WORK("Travail"), REST("Repos"), BETWEEN("Repos entre séries") }

data class Phase(val kind: PhaseKind, val seconds: Int, val series: Int, val seriesCount: Int, val cycle: Int, val cycleCount: Int)

/** Déroulé complet : travail / repos pour chaque cycle, puis repos entre séries. */
fun buildPhases(series: List<SeriesDraft>, betweenSeconds: Int): List<Phase> {
    val valid = series.filter { it.workSeconds > 0 && it.cycles > 0 }
    val out = mutableListOf<Phase>()
    valid.forEachIndexed { si, s ->
        for (c in 1..s.cycles) {
            out += Phase(PhaseKind.WORK, s.workSeconds, si + 1, valid.size, c, s.cycles)
            if (c < s.cycles && s.restSeconds > 0) out += Phase(PhaseKind.REST, s.restSeconds, si + 1, valid.size, c, s.cycles)
        }
        if (si < valid.size - 1 && betweenSeconds > 0) {
            out += Phase(PhaseKind.BETWEEN, betweenSeconds, si + 1, valid.size, s.cycles, s.cycles)
        }
    }
    return out
}

/** Bips doux : onde sinusoïdale avec fondu, joués sans bloquer l'écran. */
object Beep {
    private const val RATE = 44100

    fun play(frequency: Double, durationMs: Int) {
        Thread {
            runCatching {
                val n = RATE * durationMs / 1000
                val fade = min(n / 4, RATE * 15 / 1000)
                val data = ShortArray(n) { i ->
                    val env = when {
                        i < fade -> i.toDouble() / fade
                        i > n - fade -> (n - i).toDouble() / fade
                        else -> 1.0
                    }
                    // Son fondamental + une harmonique légère pour un timbre plus rond.
                    val s = sin(2 * PI * frequency * i / RATE) * 0.8 + sin(4 * PI * frequency * i / RATE) * 0.15
                    (s * env * 0.6 * Short.MAX_VALUE).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(n * 2)
                    .build()
                track.write(data, 0, n)
                track.play()
                Thread.sleep(durationMs.toLong() + 50)
                track.release()
            }
        }.start()
    }

    /** Décompte (3, 2, 1). */
    fun tick() = play(880.0, 140)

    /** Fin d'une phase. */
    fun end() = play(1318.5, 380)
}
