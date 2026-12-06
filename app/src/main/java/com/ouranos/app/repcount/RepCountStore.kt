package com.ouranos.app.repcount

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Category(val id: Long, val name: String)
data class Exercise(val id: Long, val name: String, val categoryId: Long)
data class Routine(val id: Long, val name: String, val exerciseIds: List<Long>)

/** Une série : texte brut pour garder la saisie telle quelle (ex. « 62,5 »). */
data class SetRec(val reps: String = "", val weight: String = "", val comment: String = "") {
    val weightValue: Double? get() = weight.trim().replace(',', '.').toDoubleOrNull()
    val repsValue: Int? get() = reps.trim().toIntOrNull()
}

data class Entry(val exerciseId: Long, val sets: List<SetRec>)

data class Workout(
    val id: Long,
    val name: String,
    val date: Long,
    val finished: Boolean,
    val entries: List<Entry>,
)

data class RcData(
    val categories: List<Category> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val workouts: List<Workout> = emptyList(),
) {
    fun exercise(id: Long) = exercises.find { it.id == id }
    fun category(id: Long) = categories.find { it.id == id }
}

/** Point du graphique : date de la séance et charge maximale soulevée. */
data class WeightPoint(val date: Long, val weight: Double)

object RepCountStore {
    private var file: File? = null
    private val _state = MutableStateFlow(RcData())
    val state: StateFlow<RcData> = _state

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "repcount.json")
        file = f
        _state.value = runCatching { if (f.exists()) parse(JSONObject(f.readText())) else seed() }.getOrElse { seed() }
        if (!f.exists()) save(_state.value)
    }

    private fun save(d: RcData) {
        file?.let { f ->
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(toJson(d).toString())
            tmp.renameTo(f)
        }
    }

    @Synchronized
    private fun update(change: (RcData) -> RcData) {
        val next = change(_state.value)
        if (next == _state.value) return
        _state.value = next
        save(next)
    }

    private fun nextId(d: RcData) = listOf(
        d.categories.maxOfOrNull { it.id } ?: 0L, d.exercises.maxOfOrNull { it.id } ?: 0L,
        d.routines.maxOfOrNull { it.id } ?: 0L, d.workouts.maxOfOrNull { it.id } ?: 0L,
    ).max() + 1

    // ---------- Groupes et exercices ----------

    fun addCategory(name: String): Long {
        var id = 0L
        update { d -> id = nextId(d); d.copy(categories = d.categories + Category(id, name.trim())) }
        return id
    }

    fun addExercise(name: String, categoryId: Long): Long {
        var id = 0L
        update { d -> id = nextId(d); d.copy(exercises = d.exercises + Exercise(id, name.trim(), categoryId)) }
        return id
    }

    // ---------- Séances ----------

    fun newWorkout(): Long {
        var id = 0L
        update { d -> id = nextId(d); d.copy(workouts = d.workouts + Workout(id, "", System.currentTimeMillis(), false, emptyList())) }
        return id
    }

    fun updateWorkout(id: Long, change: (Workout) -> Workout) =
        update { d -> d.copy(workouts = d.workouts.map { if (it.id == id) change(it) else it }) }

    fun deleteWorkout(id: Long) = update { d -> d.copy(workouts = d.workouts.filterNot { it.id == id }) }

    /** Ajoute des exercices à une séance (chacun avec une première série vide). */
    fun addExercisesToWorkout(id: Long, exerciseIds: List<Long>) = updateWorkout(id) { w ->
        val present = w.entries.map { it.exerciseId }.toSet()
        w.copy(entries = w.entries + exerciseIds.filterNot { it in present }.map { Entry(it, listOf(SetRec())) })
    }

    // ---------- Routines ----------

    fun saveRoutine(id: Long?, name: String, exerciseIds: List<Long>): Long {
        var rid = id ?: 0L
        update { d ->
            if (id == null || d.routines.none { it.id == id }) {
                rid = nextId(d)
                d.copy(routines = d.routines + Routine(rid, name.trim(), exerciseIds))
            } else d.copy(routines = d.routines.map { if (it.id == id) it.copy(name = name.trim(), exerciseIds = exerciseIds) else it })
        }
        return rid
    }

    fun deleteRoutine(id: Long) = update { d -> d.copy(routines = d.routines.filterNot { it.id == id }) }

    fun addExercisesToRoutine(id: Long, exerciseIds: List<Long>) = update { d ->
        d.copy(routines = d.routines.map { r -> if (r.id == id) r.copy(exerciseIds = (r.exerciseIds + exerciseIds).distinct()) else r })
    }

    // ---------- Statistiques ----------

    /** Charge maximale par séance pour un exercice, du plus ancien au plus récent. */
    fun history(exerciseId: Long): List<WeightPoint> = _state.value.workouts
        .mapNotNull { w ->
            val max = w.entries.filter { it.exerciseId == exerciseId }.flatMap { it.sets }.mapNotNull { it.weightValue }.maxOrNull()
            max?.let { WeightPoint(w.date, it) }
        }
        .sortedBy { it.date }

    // ---------- Données de départ ----------

    private fun seed(): RcData {
        val groups = listOf(
            "Pectoraux" to listOf("Développé couché", "Développé incliné", "Écarté haltères", "Pompes"),
            "Dos" to listOf("Tractions", "Rowing barre", "Tirage vertical", "Soulevé de terre"),
            "Jambes" to listOf("Squat", "Presse à cuisses", "Fentes", "Leg curl", "Mollets debout"),
            "Épaules" to listOf("Développé militaire", "Élévations latérales", "Oiseau"),
            "Biceps" to listOf("Curl barre", "Curl haltères", "Curl marteau"),
            "Triceps" to listOf("Dips", "Extension poulie", "Barre au front"),
            "Abdos" to listOf("Crunch", "Gainage", "Relevé de jambes"),
            "Cardio" to listOf("Rameur", "Vélo", "Tapis de course"),
        )
        var id = 1L
        val cats = mutableListOf<Category>()
        val exs = mutableListOf<Exercise>()
        groups.forEach { (g, list) ->
            val cid = id++
            cats += Category(cid, g)
            list.forEach { exs += Exercise(id++, it, cid) }
        }
        return RcData(categories = cats, exercises = exs)
    }

    // ---------- JSON ----------

    private fun toJson(d: RcData) = JSONObject()
        .put("version", 1)
        .put("categories", JSONArray().apply { d.categories.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) } })
        .put("exercises", JSONArray().apply {
            d.exercises.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("cat", it.categoryId)) }
        })
        .put("routines", JSONArray().apply {
            d.routines.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("ex", JSONArray(it.exerciseIds))) }
        })
        .put("workouts", JSONArray().apply {
            d.workouts.forEach { w ->
                put(
                    JSONObject().put("id", w.id).put("name", w.name).put("date", w.date).put("finished", w.finished)
                        .put("entries", JSONArray().apply {
                            w.entries.forEach { e ->
                                put(JSONObject().put("ex", e.exerciseId).put("sets", JSONArray().apply {
                                    e.sets.forEach { s -> put(JSONObject().put("r", s.reps).put("w", s.weight).put("c", s.comment)) }
                                }))
                            }
                        })
                )
            }
        })

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
    private fun JSONArray?.longs(): List<Long> = if (this == null) emptyList() else (0 until length()).map { getLong(it) }

    private fun parse(o: JSONObject) = RcData(
        categories = o.optJSONArray("categories").objects().map { Category(it.getLong("id"), it.getString("name")) },
        exercises = o.optJSONArray("exercises").objects().map { Exercise(it.getLong("id"), it.getString("name"), it.getLong("cat")) },
        routines = o.optJSONArray("routines").objects().map { Routine(it.getLong("id"), it.getString("name"), it.optJSONArray("ex").longs()) },
        workouts = o.optJSONArray("workouts").objects().map { w ->
            Workout(
                w.getLong("id"), w.optString("name"), w.getLong("date"), w.optBoolean("finished"),
                w.optJSONArray("entries").objects().map { e ->
                    Entry(e.getLong("ex"), e.optJSONArray("sets").objects().map { s -> SetRec(s.optString("r"), s.optString("w"), s.optString("c")) })
                },
            )
        },
    )
}
