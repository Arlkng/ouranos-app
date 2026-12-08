package com.ouranos.app.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Un élément de la page Modules : un module seul, ou un groupe de modules. */
sealed interface LayoutItem {
    val key: String
}

data class ModuleItem(val moduleId: String) : LayoutItem {
    override val key: String get() = "m:$moduleId"
}

/** Un groupe ; [parentId] non nul = rangé dans un autre groupe. */
data class GroupItem(val id: Long, val name: String, val moduleIds: List<String>, val parentId: Long? = null) : LayoutItem {
    override val key: String get() = "g:$id"
}

data class ModulesLayout(
    val items: List<LayoutItem> = emptyList(),
    /** Noms personnalisés des modules (id du module -> nom choisi). */
    val names: Map<String, String> = emptyMap(),
    /** Couleurs de fond personnalisées (clé de la tuile -> couleur ARGB). */
    val colors: Map<String, Long> = emptyMap(),
    /** Modules que ce téléphone a déjà vus dans la bibliothèque ; les autres sont marqués « Nouveau ». */
    val known: Set<String> = emptySet(),
) {
    /** Modules ajoutés sur ce téléphone (sur la page principale ou dans un groupe). */
    val installedIds: Set<String>
        get() = items.flatMap { if (it is GroupItem) it.moduleIds else listOf((it as ModuleItem).moduleId) }.toSet()
    val groups: List<GroupItem> get() = items.filterIsInstance<GroupItem>()
    fun group(id: Long?) = groups.firstOrNull { it.id == id }
    /** Éléments affichés sur la page principale. */
    val topItems: List<LayoutItem> get() = items.filter { it !is GroupItem || it.parentId == null }
    fun subGroups(id: Long) = groups.filter { it.parentId == id }
    /** Tous les modules d'un groupe, y compris ceux de ses sous-groupes. */
    fun allModulesOf(id: Long, seen: Set<Long> = emptySet()): List<String> {
        if (id in seen) return emptyList()
        val g = group(id) ?: return emptyList()
        return g.moduleIds + subGroups(id).flatMap { allModulesOf(it.id, seen + id) }
    }
    /** Vrai si [id] est [ancestor] ou rangé (même indirectement) dans [ancestor]. */
    fun isInside(id: Long, ancestor: Long): Boolean {
        var cur: Long? = id
        val seen = mutableSetOf<Long>()
        while (cur != null && seen.add(cur)) {
            if (cur == ancestor) return true
            cur = group(cur)?.parentId
        }
        return false
    }
}

/** Organisation de la page Modules (groupes, ordre, noms), enregistrée sur le téléphone. */
object ModulesLayoutStore {
    private var file: File? = null
    private val _state = MutableStateFlow(ModulesLayout())
    val state: StateFlow<ModulesLayout> = _state

    @Synchronized
    fun init(context: Context, moduleIds: List<String>) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "modules_layout.json")
        file = f
        val text = runCatching { if (f.exists()) f.readText() else null }.getOrNull()
        val parsed = text?.let { runCatching { parse(it) }.getOrNull() }
        _state.value = when {
            // Première installation : aucun module, on les ajoute avec le bouton +.
            text == null -> ModulesLayout(known = moduleIds.toSet())
            // Fichier illisible : on repart de zéro mais en gardant tous les modules visibles.
            parsed == null -> sync(ModulesLayout(), moduleIds, addMissing = true).copy(known = moduleIds.toSet())
            // Ancienne version de l'appli (avant la bibliothèque) : tous les modules restent affichés.
            !parsed.second -> sync(parsed.first, moduleIds, addMissing = true).copy(known = moduleIds.toSet())
            else -> sync(parsed.first, moduleIds, addMissing = false)
        }
        if (text == null || parsed == null || !parsed.second) save(f, _state.value)
    }

    /**
     * Retire les modules qui n'existent plus. Avec [addMissing], ajoute aussi sur la page principale
     * les modules qui n'y sont pas encore (comportement d'avant la bibliothèque).
     */
    private fun sync(l: ModulesLayout, moduleIds: List<String>, addMissing: Boolean): ModulesLayout {
        val known = moduleIds.toSet()
        val items = l.items.mapNotNull { item ->
            when (item) {
                is ModuleItem -> item.takeIf { it.moduleId in known }
                is GroupItem -> item.copy(moduleIds = item.moduleIds.filter { it in known }.distinct())
            }
        }.toMutableList()
        val placed = items.flatMap { if (it is GroupItem) it.moduleIds else listOf((it as ModuleItem).moduleId) }.toSet()
        if (addMissing) moduleIds.filterNot { it in placed }.forEach { items += ModuleItem(it) }
        return normalize(l.copy(items = items, names = l.names.filterKeys { it in known }, known = l.known.filter { it in known }.toSet()))
    }

    /**
     * Range les groupes : un parent disparu ou une boucle renvoie le groupe sur la page principale,
     * un groupe vide disparaît, un groupe d'un seul module (sans sous-groupe) redevient ce module.
     */
    private fun normalize(l: ModulesLayout): ModulesLayout {
        var items = l.items
        while (true) {
            val cur = ModulesLayout(items)
            val ids = cur.groups.map { it.id }.toSet()
            // Parents invalides ou boucles
            var fixed = items.map { item ->
                if (item is GroupItem && item.parentId != null &&
                    (item.parentId !in ids || cur.isInside(item.parentId, item.id))
                ) item.copy(parentId = null) else item
            }
            val c2 = ModulesLayout(fixed)
            val small = c2.groups.firstOrNull { g -> c2.subGroups(g.id).isEmpty() && g.moduleIds.size <= 1 }
                ?: return l.copy(items = fixed)
            fixed = fixed.filterNot { it.key == small.key }
            val lone = small.moduleIds.firstOrNull()
            if (lone != null) fixed = placeModule(fixed, lone, small.parentId)
            items = fixed
        }
    }

    /** Ajoute un module (déjà retiré ailleurs) dans un groupe, ou sur la page principale si [groupId] est null. */
    private fun placeModule(items: List<LayoutItem>, moduleId: String, groupId: Long?): List<LayoutItem> =
        if (groupId == null) items + ModuleItem(moduleId)
        else items.map { if (it is GroupItem && it.id == groupId) it.copy(moduleIds = it.moduleIds + moduleId) else it }

    private fun withoutModule(items: List<LayoutItem>, moduleId: String): List<LayoutItem> =
        items.mapNotNull {
            when (it) {
                is ModuleItem -> it.takeIf { m -> m.moduleId != moduleId }
                is GroupItem -> it.copy(moduleIds = it.moduleIds - moduleId)
            }
        }

    @Synchronized
    private fun update(change: (ModulesLayout) -> ModulesLayout) {
        val changed = change(_state.value).let { normalize(it) }
        val groupKeys = changed.items.filterIsInstance<GroupItem>().map { it.key }.toSet()
        val next = changed.copy(colors = changed.colors.filterKeys { it.startsWith("m:") || it in groupKeys })
        if (next == _state.value) return
        _state.value = next
        file?.let { save(it, next) }
    }

    private fun save(f: File, l: ModulesLayout) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(serialize(l))
        tmp.renameTo(f)
    }

    /** Ajoute un module depuis la bibliothèque, sur la page principale. */
    fun addModule(moduleId: String) = update { l ->
        if (moduleId in l.installedIds) l
        else l.copy(items = l.items + ModuleItem(moduleId), known = l.known + moduleId)
    }

    /** Retire un module de ce téléphone (ses données sont gardées si on le remet plus tard). */
    fun removeModule(moduleId: String) = update { l ->
        l.copy(items = withoutModule(l.items, moduleId), colors = l.colors - "m:$moduleId")
    }

    /** Les modules affichés dans la bibliothèque ne sont plus « nouveaux ». */
    fun markSeen(moduleIds: Collection<String>) = update { l -> l.copy(known = l.known + moduleIds) }

    fun renameModule(moduleId: String, name: String) = update {
        val n = name.trim()
        it.copy(names = if (n.isEmpty()) it.names - moduleId else it.names + (moduleId to n))
    }

    /** Change la couleur de fond d'une tuile ; null = couleur par défaut. */
    fun setColor(key: String, argb: Long?) = update {
        it.copy(colors = if (argb == null) it.colors - key else it.colors + (key to argb))
    }

    fun renameGroup(groupId: Long, name: String) = update { l ->
        val n = name.trim().ifEmpty { "Groupe" }
        l.copy(items = l.items.map { if (it is GroupItem && it.id == groupId) it.copy(name = n) else it })
    }

    /**
     * Lâcher un élément sur un autre (page principale) :
     * module sur module = nouveau groupe ; module sur groupe = ajout au groupe ;
     * groupe sur groupe = le groupe est rangé dans l'autre.
     */
    fun dropOn(dragKey: String, targetKey: String) = update { l ->
        if (dragKey == targetKey) return@update l
        val items = l.items.toMutableList()
        val drag = items.firstOrNull { it.key == dragKey } ?: return@update l
        val target = items.firstOrNull { it.key == targetKey } ?: return@update l
        val ti = items.indexOf(target)
        when {
            drag is ModuleItem && target is ModuleItem -> {
                val id = (items.filterIsInstance<GroupItem>().maxOfOrNull { it.id } ?: 0L) + 1
                items[ti] = GroupItem(id, newGroupName(items), listOf(target.moduleId, drag.moduleId))
                items.remove(drag)
            }
            drag is ModuleItem && target is GroupItem -> {
                items[ti] = target.copy(moduleIds = target.moduleIds + drag.moduleId)
                items.remove(drag)
            }
            drag is GroupItem && target is GroupItem -> {
                if (l.isInside(target.id, drag.id)) return@update l
                items[items.indexOf(drag)] = drag.copy(parentId = target.id)
            }
            else -> return@update l
        }
        l.copy(items = items)
    }

    /** Déplace un module dans un groupe (null = page principale). */
    fun moveModule(moduleId: String, toGroup: Long?) = update { l ->
        l.copy(items = placeModule(withoutModule(l.items, moduleId), moduleId, toGroup))
    }

    /** Range un groupe dans un autre (null = page principale). Impossible de le ranger dans lui-même. */
    fun moveGroup(groupId: Long, toParent: Long?) = update { l ->
        if (toParent != null && l.isInside(toParent, groupId)) return@update l
        l.copy(items = l.items.map { if (it is GroupItem && it.id == groupId) it.copy(parentId = toParent) else it })
    }

    private fun newGroupName(items: List<LayoutItem>): String {
        val names = items.filterIsInstance<GroupItem>().map { it.name }.toSet()
        if ("Groupe" !in names) return "Groupe"
        var n = 2
        while ("Groupe $n" in names) n++
        return "Groupe $n"
    }

    /** Sort un module de son groupe : il remonte d'un niveau. */
    fun removeFromGroup(groupId: Long, moduleId: String) = update { l ->
        val parent = l.group(groupId)?.parentId
        l.copy(items = placeModule(withoutModule(l.items, moduleId), moduleId, parent))
    }

    /** Défait un groupe : ses modules et sous-groupes remontent d'un niveau. */
    fun ungroup(groupId: Long) = update { l ->
        val g = l.group(groupId) ?: return@update l
        var items = l.items.filterNot { it.key == g.key }.map {
            if (it is GroupItem && it.parentId == groupId) it.copy(parentId = g.parentId) else it
        }
        g.moduleIds.forEach { items = placeModule(items, it, g.parentId) }
        l.copy(items = items)
    }

    private fun serialize(l: ModulesLayout): String = JSONObject().apply {
        put("version", 2)
        put("items", JSONArray().apply {
            l.items.forEach { item ->
                put(
                    when (item) {
                        is ModuleItem -> JSONObject().put("type", "module").put("id", item.moduleId)
                        is GroupItem -> JSONObject().put("type", "group").put("id", item.id).put("name", item.name)
                            .put("modules", JSONArray(item.moduleIds))
                            .apply { item.parentId?.let { put("parent", it) } }
                    }
                )
            }
        })
        put("names", JSONObject(l.names))
        put("colors", JSONObject().apply { l.colors.forEach { (k, v) -> put(k, v) } })
        put("known", JSONArray(l.known.toList()))
    }.toString()

    /** Renvoie l'organisation lue, et vrai si le fichier vient d'une version qui a la bibliothèque. */
    private fun parse(text: String): Pair<ModulesLayout, Boolean> {
        val o = JSONObject(text)
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }.map { j ->
            if (j.getString("type") == "group") {
                val m = j.getJSONArray("modules")
                GroupItem(
                    j.getLong("id"), j.getString("name"), (0 until m.length()).map { m.getString(it) },
                    if (j.has("parent")) j.getLong("parent") else null,
                )
            } else ModuleItem(j.getString("id"))
        }
        val n = o.optJSONObject("names") ?: JSONObject()
        val c = o.optJSONObject("colors") ?: JSONObject()
        val k = o.optJSONArray("known")
        return ModulesLayout(
            items,
            n.keys().asSequence().associateWith { n.getString(it) },
            c.keys().asSequence().associateWith { c.getLong(it) },
            k?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(),
        ) to (k != null)
    }
}
