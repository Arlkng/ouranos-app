package com.ouranos.app.repcount

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Category(val id: Long, val name: String)
/** cardio = exercice de course (footing…) : on note la distance et le temps au lieu des répétitions et du poids. */
data class Exercise(val id: Long, val name: String, val categoryId: Long, val cardio: Boolean = false)
data class Routine(val id: Long, val name: String, val exerciseIds: List<Long>)

/** Une série : texte brut pour garder la saisie telle quelle (ex. « 62,5 »). */
data class SetRec(
    val reps: String = "",
    val weight: String = "",
    val comment: String = "",
    /** Course : distance en km et temps (« 28:30 » ou « 1:02:15 »). */
    val distance: String = "",
    val duration: String = "",
) {
    val weightValue: Double? get() = weight.trim().replace(',', '.').toDoubleOrNull()
    val repsValue: Int? get() = reps.trim().toIntOrNull()
    val distanceValue: Double? get() = distance.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val durationSeconds: Int? get() = parseDuration(duration)
    /** Allure en secondes par km. */
    val paceSeconds: Double? get() {
        val d = distanceValue ?: return null
        val t = durationSeconds ?: return null
        return t / d
    }
    val isBlank: Boolean get() = reps.isBlank() && weight.isBlank() && distance.isBlank() && duration.isBlank()
}

/** « 45 » = 45 min ; « 28:30 » = 28 min 30 ; « 1:02:15 » = 1 h 02 min 15. */
fun parseDuration(text: String): Int? {
    val parts = text.trim().split(':', 'h', '\'', '.').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }
    val s = when (parts.size) {
        1 -> parts[0] * 60
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> return null
    }
    return s.takeIf { it > 0 }
}

/** Une course d'une séance : totaux de toutes les séries de l'exercice. */
data class RunPoint(val date: Long, val km: Double, val seconds: Int) {
    val pace: Double get() = seconds / km
}

data class Entry(val exerciseId: Long, val sets: List<SetRec>)

data class Workout(
    val id: Long,
    val name: String,
    val date: Long,
    val finished: Boolean,
    val entries: List<Entry>,
    /** Poids corporel du jour (texte saisi, en kg). */
    val bodyWeight: String = "",
)

/** Mesure de poids corporel saisie dans les statistiques. */
data class BodyEntry(val id: Long, val date: Long, val weight: Double?, val fat: Double?)

/** Mensuration suivie (tour de taille, bras…). Désactivée = masquée, mesures gardées. */
data class MeasureType(val id: Long, val name: String, val active: Boolean = true)

/** Une mesure de mensuration, en cm. */
data class MeasureEntry(val id: Long, val typeId: Long, val date: Long, val value: Double)

/** Ligne de l'historique du poids : mesure saisie (bodyId) ou poids noté dans une séance (workoutId). */
data class WeightRow(val date: Long, val weight: Double?, val fat: Double?, val bodyId: Long?, val workoutId: Long?, val workoutName: String?)

/** Records personnels d'un exercice. repRecords : pour chaque nombre de répétitions, la meilleure charge et sa date. */
data class ExerciseRecord(
    val exercise: Exercise,
    val maxWeight: Double?,
    val maxWeightReps: Int?,
    val maxWeightDate: Long?,
    val best1Rm: Double?,
    val maxReps: Int?,
    val bestSetVolume: Double?,
    val repRecords: Map<Int, Pair<Double, Long>>,
    /** Course : plus longue distance, meilleure allure (s/km), plus longue durée, total, toutes les courses. */
    val runs: List<RunPoint> = emptyList(),
) {
    val longestRun: RunPoint? get() = runs.maxByOrNull { it.km }
    val fastestRun: RunPoint? get() = runs.minByOrNull { it.pace }
    val longestTime: RunPoint? get() = runs.maxByOrNull { it.seconds }
}

/** Mensurations proposées dans la page de choix. */
val PRESET_MEASURES = listOf(
    "Tour de cou", "Épaules", "Poitrine", "Tour de taille", "Hanches",
    "Bras gauche", "Bras droit", "Avant-bras gauche", "Avant-bras droit",
    "Cuisse gauche", "Cuisse droite", "Mollet gauche", "Mollet droit",
)

/** Profil pour le calcul du métabolisme (textes saisis tels quels). sex : "H" ou "F". weight vide = dernier poids connu. */
data class NutritionProfile(
    val sex: String = "",
    val age: String = "",
    val height: String = "",
    val weight: String = "",
    val activity: Int = 1,
)

data class RcData(
    val categories: List<Category> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val body: List<BodyEntry> = emptyList(),
    val measures: List<MeasureType> = emptyList(),
    val measureEntries: List<MeasureEntry> = emptyList(),
    val profile: NutritionProfile = NutritionProfile(),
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
        var migrated = false
        _state.value = runCatching {
            if (f.exists()) {
                val o = JSONObject(f.readText())
                val raw = parseRaw(o)
                migrate(raw, o.optInt("version", 1)).also { migrated = it != raw }
            } else seed()
        }.getOrElse { seed() }
        if (!f.exists() || migrated) save(_state.value)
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
        d.body.maxOfOrNull { it.id } ?: 0L, d.measures.maxOfOrNull { it.id } ?: 0L,
        d.measureEntries.maxOfOrNull { it.id } ?: 0L,
    ).max() + 1

    // ---------- Groupes et exercices ----------

    fun addCategory(name: String): Long {
        var id = 0L
        update { d -> id = nextId(d); d.copy(categories = d.categories + Category(id, name.trim())) }
        return id
    }

    fun addExercise(name: String, categoryId: Long, cardio: Boolean = false): Long {
        var id = 0L
        update { d -> id = nextId(d); d.copy(exercises = d.exercises + Exercise(id, name.trim(), categoryId, cardio)) }
        return id
    }

    /** Renomme un exercice (et peut le changer de groupe). Séances, routines et statistiques le retrouvent par son identifiant. */
    fun editExercise(id: Long, name: String, categoryId: Long, cardio: Boolean) = update { d ->
        d.copy(exercises = d.exercises.map { if (it.id == id) it.copy(name = name.trim(), categoryId = categoryId, cardio = cardio) else it })
    }

    fun renameCategory(id: Long, name: String) = update { d ->
        d.copy(categories = d.categories.map { if (it.id == id) it.copy(name = name.trim()) else it })
    }

    /** Supprime des exercices, et leurs séries dans les séances et routines. */
    fun deleteExercises(ids: Set<Long>) = update { d ->
        d.copy(
            exercises = d.exercises.filterNot { it.id in ids },
            routines = d.routines.map { r -> r.copy(exerciseIds = r.exerciseIds.filterNot { it in ids }) },
            workouts = d.workouts.map { w -> w.copy(entries = w.entries.filterNot { it.exerciseId in ids }) },
        )
    }

    /** Supprime des groupes et tous leurs exercices. */
    fun deleteCategories(ids: Set<Long>) {
        val exIds = _state.value.exercises.filter { it.categoryId in ids }.map { it.id }.toSet()
        deleteExercises(exIds)
        update { d -> d.copy(categories = d.categories.filterNot { it.id in ids }) }
    }

    // ---------- Poids corporel ----------

    fun addBodyEntry(date: Long, weight: Double?, fat: Double?) =
        update { d -> d.copy(body = d.body + BodyEntry(nextId(d), date, weight, fat)) }

    fun deleteBodyEntry(id: Long) = update { d -> d.copy(body = d.body.filterNot { it.id == id }) }

    /** Poids corporel au fil du temps : mesures saisies + poids notés dans les séances. */
    fun weightHistory(): List<WeightPoint> {
        val d = _state.value
        val fromBody = d.body.mapNotNull { b -> b.weight?.let { WeightPoint(b.date, it) } }
        val fromWorkouts = d.workouts.mapNotNull { w -> w.bodyWeight.trim().replace(',', '.').toDoubleOrNull()?.let { WeightPoint(w.date, it) } }
        return (fromBody + fromWorkouts).sortedBy { it.date }
    }

    /** Toutes les pesées, de la plus récente à la plus ancienne. */
    fun weightRows(): List<WeightRow> {
        val d = _state.value
        val fromBody = d.body.map { WeightRow(it.date, it.weight, it.fat, it.id, null, null) }
        val fromWorkouts = d.workouts.mapNotNull { w ->
            w.bodyWeight.trim().replace(',', '.').toDoubleOrNull()?.let { WeightRow(w.date, it, null, null, w.id, w.name.ifBlank { "Séance" }) }
        }
        return (fromBody + fromWorkouts).sortedByDescending { it.date }
    }

    fun fatHistory(): List<WeightPoint> =
        _state.value.body.mapNotNull { b -> b.fat?.let { WeightPoint(b.date, it) } }.sortedBy { it.date }

    // ---------- Mensurations ----------

    /** Active ou masque une mensuration par son nom (la crée au besoin). */
    fun setMeasureTracked(name: String, tracked: Boolean) = update { d ->
        val n = name.trim()
        val existing = d.measures.find { it.name.equals(n, ignoreCase = true) }
        when {
            existing != null -> d.copy(measures = d.measures.map { if (it.id == existing.id) it.copy(active = tracked) else it })
            tracked && n.isNotEmpty() -> d.copy(measures = d.measures + MeasureType(nextId(d), n))
            else -> d
        }
    }

    fun addMeasureEntry(typeId: Long, date: Long, value: Double) =
        update { d -> d.copy(measureEntries = d.measureEntries + MeasureEntry(nextId(d), typeId, date, value)) }

    fun deleteMeasureEntry(id: Long) = update { d -> d.copy(measureEntries = d.measureEntries.filterNot { it.id == id }) }

    fun measureHistory(typeId: Long): List<WeightPoint> = _state.value.measureEntries
        .filter { it.typeId == typeId }.map { WeightPoint(it.date, it.value) }.sortedBy { it.date }

    // ---------- Nutrition ----------

    fun updateProfile(change: (NutritionProfile) -> NutritionProfile) = update { d -> d.copy(profile = change(d.profile)) }

    // ---------- Records personnels ----------

    fun records(): List<ExerciseRecord> {
        val d = _state.value
        return d.exercises.mapNotNull { ex ->
            if (ex.cardio) {
                val runs = runHistory(ex.id)
                return@mapNotNull if (runs.isEmpty()) null else ExerciseRecord(ex, null, null, null, null, null, null, emptyMap(), runs)
            }
            val sets = d.workouts.flatMap { w ->
                w.entries.filter { it.exerciseId == ex.id }.flatMap { e -> e.sets.map { it to w.date } }
            }
            var maxW: Triple<Double, Int?, Long>? = null
            var best1: Double? = null
            var maxReps: Int? = null
            var bestVol: Double? = null
            val reps = mutableMapOf<Int, Pair<Double, Long>>()
            for ((s, date) in sets) {
                val w = s.weightValue
                val r = s.repsValue?.takeIf { it > 0 }
                if (w != null && (maxW == null || w > maxW.first || (w == maxW.first && (r ?: 0) > (maxW.second ?: 0)))) maxW = Triple(w, r, date)
                if (r != null && (maxReps == null || r > maxReps)) maxReps = r
                if (w != null && r != null && w > 0) {
                    val oneRm = if (r == 1) w else w * (1 + r / 30.0)
                    if (best1 == null || oneRm > best1) best1 = oneRm
                    val vol = w * r
                    if (bestVol == null || vol > bestVol) bestVol = vol
                    val cur = reps[r]
                    if (cur == null || w > cur.first) reps[r] = w to date
                }
            }
            if (maxW == null && maxReps == null) null
            else ExerciseRecord(ex, maxW?.first, maxW?.second, maxW?.third, best1, maxReps, bestVol, reps.toSortedMap())
        }
    }

    /** Séries de la dernière séance (hors séance en cours) où l'exercice a été fait. */
    fun lastSets(exerciseId: Long, excludeWorkout: Long): List<SetRec>? = _state.value.workouts
        .filter { it.id != excludeWorkout }
        .sortedByDescending { it.date }
        .firstNotNullOfOrNull { w ->
            w.entries.find { it.exerciseId == exerciseId }?.sets
                ?.filter { !it.isBlank }
                ?.takeIf { it.isNotEmpty() }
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

    /** Courses d'un exercice cardio : une par séance (distances et temps additionnés), de la plus ancienne à la plus récente. */
    fun runHistory(exerciseId: Long): List<RunPoint> = _state.value.workouts
        .mapNotNull { w ->
            val sets = w.entries.filter { it.exerciseId == exerciseId }.flatMap { it.sets }
            val km = sets.mapNotNull { it.distanceValue }.sum()
            val sec = sets.mapNotNull { it.durationSeconds }.sum()
            if (km > 0 && sec > 0) RunPoint(w.date, km, sec) else null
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
            "Cardio" to listOf("Footing", "Rameur", "Vélo", "Tapis de course"),
        )
        var id = 1L
        val cats = mutableListOf<Category>()
        val exs = mutableListOf<Exercise>()
        groups.forEach { (g, list) ->
            val cid = id++
            cats += Category(cid, g)
            list.forEach { exs += Exercise(id++, it, cid, cardio = it == "Footing") }
        }
        return RcData(categories = cats, exercises = exs)
    }

    /** Version 2 : ajoute l'exercice « Footing » (temps et distance) aux données existantes. */
    private fun migrate(d: RcData, version: Int): RcData {
        if (version >= 2 || d.exercises.any { it.cardio }) return d
        var next = d
        val cat = next.categories.find { it.name.equals("Cardio", ignoreCase = true) }
            ?: Category(nextId(next), "Cardio").also { next = next.copy(categories = next.categories + it) }
        val existing = next.exercises.find { it.name.equals("Footing", ignoreCase = true) }
        return if (existing != null) next.copy(exercises = next.exercises.map { if (it.id == existing.id) it.copy(cardio = true) else it })
        else next.copy(exercises = next.exercises + Exercise(nextId(next), "Footing", cat.id, cardio = true))
    }

    // ---------- JSON ----------

    private fun toJson(d: RcData) = JSONObject()
        .put("version", 2)
        .put("categories", JSONArray().apply { d.categories.forEach { put(JSONObject().put("id", it.id).put("name", it.name)) } })
        .put("exercises", JSONArray().apply {
            d.exercises.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("cat", it.categoryId).put("cardio", it.cardio)) }
        })
        .put("routines", JSONArray().apply {
            d.routines.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("ex", JSONArray(it.exerciseIds))) }
        })
        .put("workouts", JSONArray().apply {
            d.workouts.forEach { w ->
                put(
                    JSONObject().put("id", w.id).put("name", w.name).put("date", w.date).put("finished", w.finished)
                        .put("bw", w.bodyWeight)
                        .put("entries", JSONArray().apply {
                            w.entries.forEach { e ->
                                put(JSONObject().put("ex", e.exerciseId).put("sets", JSONArray().apply {
                                    e.sets.forEach { s -> put(JSONObject().put("r", s.reps).put("w", s.weight).put("c", s.comment).put("d", s.distance).put("t", s.duration)) }
                                }))
                            }
                        })
                )
            }
        })
        .put("body", JSONArray().apply {
            d.body.forEach { b ->
                put(JSONObject().put("id", b.id).put("date", b.date).put("w", b.weight ?: JSONObject.NULL).put("f", b.fat ?: JSONObject.NULL))
            }
        })
        .put("profile", JSONObject().put("sex", d.profile.sex).put("age", d.profile.age).put("height", d.profile.height)
            .put("weight", d.profile.weight).put("activity", d.profile.activity))
        .put("measures", JSONArray().apply {
            d.measures.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("active", it.active)) }
        })
        .put("measureEntries", JSONArray().apply {
            d.measureEntries.forEach { put(JSONObject().put("id", it.id).put("type", it.typeId).put("date", it.date).put("v", it.value)) }
        })

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
    private fun JSONArray?.longs(): List<Long> = if (this == null) emptyList() else (0 until length()).map { getLong(it) }

    private fun parseRaw(o: JSONObject) = RcData(
        categories = o.optJSONArray("categories").objects().map { Category(it.getLong("id"), it.getString("name")) },
        exercises = o.optJSONArray("exercises").objects().map { Exercise(it.getLong("id"), it.getString("name"), it.getLong("cat"), it.optBoolean("cardio")) },
        routines = o.optJSONArray("routines").objects().map { Routine(it.getLong("id"), it.getString("name"), it.optJSONArray("ex").longs()) },
        workouts = o.optJSONArray("workouts").objects().map { w ->
            Workout(
                w.getLong("id"), w.optString("name"), w.getLong("date"), w.optBoolean("finished"),
                w.optJSONArray("entries").objects().map { e ->
                    Entry(e.getLong("ex"), e.optJSONArray("sets").objects().map { s -> SetRec(s.optString("r"), s.optString("w"), s.optString("c"), s.optString("d"), s.optString("t")) })
                },
                w.optString("bw"),
            )
        },
        body = o.optJSONArray("body").objects().map { b ->
            BodyEntry(
                b.getLong("id"), b.getLong("date"),
                if (b.isNull("w")) null else b.optDouble("w"),
                if (b.isNull("f")) null else b.optDouble("f"),
            )
        },
        profile = o.optJSONObject("profile")?.let {
            NutritionProfile(it.optString("sex"), it.optString("age"), it.optString("height"), it.optString("weight"), it.optInt("activity", 1))
        } ?: NutritionProfile(),
        measures = o.optJSONArray("measures").objects().map { MeasureType(it.getLong("id"), it.getString("name"), it.optBoolean("active", true)) },
        measureEntries = o.optJSONArray("measureEntries").objects().map {
            MeasureEntry(it.getLong("id"), it.getLong("type"), it.getLong("date"), it.getDouble("v"))
        },
    )
}
