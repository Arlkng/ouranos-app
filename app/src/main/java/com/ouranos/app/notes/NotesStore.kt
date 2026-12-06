package com.ouranos.app.notes

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Un effet de style appliqué à une portion du texte [start, end). */
data class StyleRange(val type: String, val start: Int, val end: Int, val value: Double = 0.0)

data class Note(
    val id: Long,
    val title: String,
    val text: String,
    val styles: List<StyleRange>,
    val folderId: Long?,
    val favorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

data class Folder(val id: Long, val name: String, val color: Long)

enum class NoteSort(val label: String) { MODIFIED("Modifiées récemment"), CREATED("Créées récemment"), TITLE("Titre (A à Z)") }

data class NotesData(
    val notes: List<Note> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val sort: NoteSort = NoteSort.MODIFIED,
    val grid: Boolean = true,
)

val FolderColors = listOf(
    0xFFFFC857, 0xFFFF8A65, 0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF9575CD,
    0xFF64B5F6, 0xFF4DD0E1, 0xFF4DB6AC, 0xFF81C784, 0xFFDCE775, 0xFFB0BEC5,
)

/** Toutes les notes, stockées dans un fichier sur le téléphone. */
object NotesStore {
    private var file: File? = null
    private val _state = MutableStateFlow(NotesData())
    val state: StateFlow<NotesData> = _state

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "notes.json")
        file = f
        _state.value = runCatching { if (f.exists()) parseData(JSONObject(f.readText())) else NotesData() }.getOrElse { NotesData() }
    }

    @Synchronized
    private fun update(change: (NotesData) -> NotesData) {
        val next = change(_state.value)
        if (next == _state.value) return
        _state.value = next
        file?.let { f ->
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(dataToJson(next).toString())
            tmp.renameTo(f)
        }
    }

    private fun nextId(d: NotesData) =
        maxOf(d.notes.maxOfOrNull { it.id } ?: 0L, d.folders.maxOfOrNull { it.id } ?: 0L) + 1

    /** Crée ou met à jour une note ; renvoie son identifiant. */
    @Synchronized
    fun saveNote(id: Long?, title: String, text: String, styles: List<StyleRange>, folderId: Long?, favorite: Boolean): Long {
        val now = System.currentTimeMillis()
        var resultId = id ?: -1L
        update { d ->
            val existing = d.notes.find { it.id == id }
            if (existing == null) {
                resultId = nextId(d)
                d.copy(notes = d.notes + Note(resultId, title, text, styles, folderId, favorite, now, now))
            } else {
                val changed = existing.title != title || existing.text != text || existing.styles != styles
                d.copy(notes = d.notes.map {
                    if (it.id == id) it.copy(
                        title = title, text = text, styles = styles, folderId = folderId, favorite = favorite,
                        updatedAt = if (changed) now else it.updatedAt,
                    ) else it
                })
            }
        }
        return resultId
    }

    fun deleteNotes(ids: Set<Long>) = update { d -> d.copy(notes = d.notes.filterNot { it.id in ids }) }

    fun setFavorite(ids: Set<Long>, favorite: Boolean) =
        update { d -> d.copy(notes = d.notes.map { if (it.id in ids) it.copy(favorite = favorite) else it }) }

    fun moveNotes(ids: Set<Long>, folderId: Long?) =
        update { d -> d.copy(notes = d.notes.map { if (it.id in ids) it.copy(folderId = folderId) else it }) }

    fun addFolder(name: String, color: Long): Long {
        var id = 0L
        update { d -> id = nextId(d); d.copy(folders = d.folders + Folder(id, name.trim(), color)) }
        return id
    }

    fun editFolder(id: Long, name: String, color: Long) =
        update { d -> d.copy(folders = d.folders.map { if (it.id == id) it.copy(name = name.trim(), color = color) else it }) }

    /** Supprime le dossier ; ses notes restent, sans dossier. */
    fun deleteFolder(id: Long) = update { d ->
        d.copy(
            folders = d.folders.filterNot { it.id == id },
            notes = d.notes.map { if (it.folderId == id) it.copy(folderId = null) else it },
        )
    }

    fun setSort(sort: NoteSort) = update { it.copy(sort = sort) }
    fun setGrid(grid: Boolean) = update { it.copy(grid = grid) }

    // ---------- Export / import ----------

    /** Fichier d'export : les notes choisies et leurs dossiers. */
    fun exportJson(ids: Set<Long>?): String {
        val d = _state.value
        val notes = if (ids == null) d.notes else d.notes.filter { it.id in ids }
        val folderIds = notes.mapNotNull { it.folderId }.toSet()
        return JSONObject()
            .put("format", "ouranos-notes")
            .put("version", 1)
            .put("folders", JSONArray().apply { d.folders.filter { it.id in folderIds }.forEach { put(folderToJson(it)) } })
            .put("notes", JSONArray().apply { notes.forEach { put(noteToJson(it)) } })
            .toString(2)
    }

    /** Importe un fichier d'export Ouranos (renvoie le nombre de notes ajoutées) ou null si ce n'en est pas un. */
    fun importJson(text: String): Int? {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (o.optString("format") != "ouranos-notes") return null
        val folders = o.optJSONArray("folders") ?: JSONArray()
        val notes = o.optJSONArray("notes") ?: JSONArray()
        var count = 0
        update { d0 ->
            var d = d0
            val folderMap = mutableMapOf<Long, Long>()
            for (i in 0 until folders.length()) {
                val f = folderFromJson(folders.getJSONObject(i))
                val same = d.folders.find { it.name.equals(f.name, ignoreCase = true) }
                folderMap[f.id] = same?.id ?: nextId(d).also { nid -> d = d.copy(folders = d.folders + f.copy(id = nid)) }
            }
            for (i in 0 until notes.length()) {
                val n = noteFromJson(notes.getJSONObject(i))
                d = d.copy(notes = d.notes + n.copy(id = nextId(d), folderId = n.folderId?.let { folderMap[it] }))
                count++
            }
            d
        }
        return count
    }

    /** Importe un texte simple : la première ligne devient le titre si le nom du fichier est absent. */
    fun importPlainText(name: String?, text: String, folderId: Long?) {
        val title = name?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: text.lineSequence().firstOrNull().orEmpty().take(60)
        saveNote(null, title, text, emptyList(), folderId, false)
    }

    // ---------- JSON ----------

    private fun styleToJson(s: StyleRange) =
        JSONObject().put("t", s.type).put("s", s.start).put("e", s.end).put("v", s.value)

    private fun noteToJson(n: Note) = JSONObject()
        .put("id", n.id).put("title", n.title).put("text", n.text)
        .put("styles", JSONArray().apply { n.styles.forEach { put(styleToJson(it)) } })
        .put("folderId", n.folderId ?: JSONObject.NULL)
        .put("favorite", n.favorite).put("createdAt", n.createdAt).put("updatedAt", n.updatedAt)

    private fun noteFromJson(o: JSONObject): Note {
        val st = o.optJSONArray("styles") ?: JSONArray()
        val now = System.currentTimeMillis()
        return Note(
            id = o.optLong("id"),
            title = o.optString("title"),
            text = o.optString("text"),
            styles = (0 until st.length()).map { st.getJSONObject(it) }
                .map { StyleRange(it.getString("t"), it.getInt("s"), it.getInt("e"), it.optDouble("v", 0.0)) },
            folderId = if (o.isNull("folderId")) null else o.optLong("folderId"),
            favorite = o.optBoolean("favorite"),
            createdAt = o.optLong("createdAt", now),
            updatedAt = o.optLong("updatedAt", now),
        )
    }

    private fun folderToJson(f: Folder) = JSONObject().put("id", f.id).put("name", f.name).put("color", f.color)
    private fun folderFromJson(o: JSONObject) = Folder(o.getLong("id"), o.getString("name"), o.optLong("color", FolderColors[0]))

    private fun dataToJson(d: NotesData) = JSONObject()
        .put("version", 1)
        .put("sort", d.sort.name).put("grid", d.grid)
        .put("folders", JSONArray().apply { d.folders.forEach { put(folderToJson(it)) } })
        .put("notes", JSONArray().apply { d.notes.forEach { put(noteToJson(it)) } })

    private fun parseData(o: JSONObject): NotesData {
        val folders = o.optJSONArray("folders") ?: JSONArray()
        val notes = o.optJSONArray("notes") ?: JSONArray()
        return NotesData(
            notes = (0 until notes.length()).map { noteFromJson(notes.getJSONObject(it)) },
            folders = (0 until folders.length()).map { folderFromJson(folders.getJSONObject(it)) },
            sort = runCatching { NoteSort.valueOf(o.optString("sort")) }.getOrDefault(NoteSort.MODIFIED),
            grid = o.optBoolean("grid", true),
        )
    }
}
