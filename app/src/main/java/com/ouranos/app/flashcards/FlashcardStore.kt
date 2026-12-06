package com.ouranos.app.flashcards

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Deck(val id: Long, val name: String)

data class Card(
    val id: Long,
    val deckId: Long,
    val front: String,
    val back: String,
    /** Moment (en millisecondes) à partir duquel la carte est à réviser. */
    val dueAt: Long,
)

/** Un bouton d'espacement, exprimé en minutes. */
data class Interval(val minutes: Long) {
    val label: String
        get() = when {
            minutes % (30L * 24 * 60) == 0L -> "${minutes / (30L * 24 * 60)} mois"
            minutes % (7L * 24 * 60) == 0L -> "${minutes / (7L * 24 * 60)} sem"
            minutes % (24L * 60) == 0L -> "${minutes / (24L * 60)} j"
            minutes % 60 == 0L -> "${minutes / 60} h"
            else -> "$minutes min"
        }
}

data class FlashcardData(
    val decks: List<Deck> = emptyList(),
    val cards: List<Card> = emptyList(),
    val intervals: List<Interval> = DEFAULT_INTERVALS,
) {
    fun cardsOf(deckId: Long) = cards.filter { it.deckId == deckId }
    fun dueCards(deckId: Long?, now: Long = System.currentTimeMillis()) =
        cards.filter { (deckId == null || it.deckId == deckId) && it.dueAt <= now }.sortedBy { it.dueAt }
}

val DEFAULT_INTERVALS = listOf(1L, 10L, 24L * 60, 3L * 24 * 60, 7L * 24 * 60, 30L * 24 * 60).map { Interval(it) }

/**
 * Toutes les fiches sont stockées dans un fichier JSON sur le téléphone.
 * Rien ne part sur Internet.
 */
object FlashcardStore {
    private var file: File? = null
    private val _state = MutableStateFlow(FlashcardData())
    val state: StateFlow<FlashcardData> = _state

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "flashcards.json")
        file = f
        _state.value = runCatching { if (f.exists()) parse(f.readText()) else FlashcardData() }
            .getOrElse { FlashcardData() }
    }

    @Synchronized
    private fun update(change: (FlashcardData) -> FlashcardData) {
        val next = change(_state.value)
        _state.value = next
        file?.let { f ->
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(serialize(next))
            tmp.renameTo(f)
        }
    }

    private fun nextId(data: FlashcardData) =
        maxOf(data.decks.maxOfOrNull { it.id } ?: 0L, data.cards.maxOfOrNull { it.id } ?: 0L) + 1

    fun addDeck(name: String) = update { it.copy(decks = it.decks + Deck(nextId(it), name.trim())) }

    fun renameDeck(id: Long, name: String) =
        update { d -> d.copy(decks = d.decks.map { if (it.id == id) it.copy(name = name.trim()) else it }) }

    fun deleteDeck(id: Long) =
        update { d -> d.copy(decks = d.decks.filterNot { it.id == id }, cards = d.cards.filterNot { it.deckId == id }) }

    fun addCard(deckId: Long, front: String, back: String) = update {
        it.copy(cards = it.cards + Card(nextId(it), deckId, front.trim(), back.trim(), System.currentTimeMillis()))
    }

    /** Crée un paquet avec ses cartes (import Excel). Renvoie l'id du paquet. */
    fun importDeck(name: String, pairs: List<Pair<String, String>>): Long {
        var deckId = 0L
        update { d ->
            deckId = nextId(d)
            val now = System.currentTimeMillis()
            val cards = pairs.mapIndexed { i, (f, b) -> Card(deckId + 1 + i, deckId, f.trim(), b.trim(), now) }
            d.copy(decks = d.decks + Deck(deckId, name.trim()), cards = d.cards + cards)
        }
        return deckId
    }

    /** Ajoute des cartes à un paquet existant (import Excel). */
    fun addCards(deckId: Long, pairs: List<Pair<String, String>>) = update { d ->
        val start = nextId(d)
        val now = System.currentTimeMillis()
        d.copy(cards = d.cards + pairs.mapIndexed { i, (f, b) -> Card(start + i, deckId, f.trim(), b.trim(), now) })
    }

    fun editCard(id: Long, front: String, back: String) = update { d ->
        d.copy(cards = d.cards.map { if (it.id == id) it.copy(front = front.trim(), back = back.trim()) else it })
    }

    fun deleteCard(id: Long) = update { d -> d.copy(cards = d.cards.filterNot { it.id == id }) }

    /** Repousse la carte au moment indiqué. */
    fun reschedule(id: Long, dueAt: Long) =
        update { d -> d.copy(cards = d.cards.map { if (it.id == id) it.copy(dueAt = dueAt) else it }) }

    fun setIntervals(intervals: List<Interval>) =
        update { it.copy(intervals = intervals.distinct().sortedBy { i -> i.minutes }) }

    private fun serialize(d: FlashcardData): String = JSONObject().apply {
        put("version", 2)
        put("decks", JSONArray().apply {
            d.decks.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) }
        })
        put("cards", JSONArray().apply {
            d.cards.forEach {
                put(
                    JSONObject().put("id", it.id).put("deckId", it.deckId).put("front", it.front)
                        .put("back", it.back).put("dueAt", it.dueAt)
                )
            }
        })
        put("intervals", JSONArray().apply { d.intervals.forEach { put(it.minutes) } })
    }.toString()

    private fun parse(text: String): FlashcardData {
        val o = JSONObject(text)
        val decks = o.optJSONArray("decks") ?: JSONArray()
        val cards = o.optJSONArray("cards") ?: JSONArray()
        val intervals = o.optJSONArray("intervals")
        return FlashcardData(
            decks = (0 until decks.length()).map { decks.getJSONObject(it) }
                .map { Deck(it.getLong("id"), it.getString("name")) },
            cards = (0 until cards.length()).map { cards.getJSONObject(it) }.map {
                Card(it.getLong("id"), it.getLong("deckId"), it.getString("front"), it.getString("back"), it.getLong("dueAt"))
            },
            intervals = if (intervals == null || intervals.length() == 0) DEFAULT_INTERVALS
            else (0 until intervals.length()).map { Interval(intervals.getLong(it)) }.let { list ->
                // Version 2 : ajout du bouton « 1 min » aux réglages existants.
                if (o.optInt("version", 1) < 2) (list + Interval(1L)).distinct().sortedBy { it.minutes } else list
            },
        )
    }
}
