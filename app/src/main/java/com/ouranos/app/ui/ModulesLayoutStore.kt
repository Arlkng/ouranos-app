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

data class GroupItem(val id: Long, val name: String, val moduleIds: List<String>) : LayoutItem {
    override val key: String get() = "g:$id"
}

data class ModulesLayout(
    val items: List<LayoutItem> = emptyList(),
    /** Noms personnalisés des modules (id du module -> nom choisi). */
    val names: Map<String, String> = emptyMap(),
    /** Couleurs de fond personnalisées (clé de la tuile -> couleur ARGB). */
    val colors: Map<String, Long> = emptyMap(),
)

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
        val loaded = runCatching { if (f.exists()) parse(f.readText()) else ModulesLayout() }.getOrElse { ModulesLayout() }
        _state.value = sync(loaded, moduleIds)
    }

    /** Ajoute les nouveaux modules et retire ceux qui n'existent plus. */
    private fun sync(l: ModulesLayout, moduleIds: List<String>): ModulesLayout {
        val known = moduleIds.toSet()
        val items = l.items.mapNotNull { item ->
            when (item) {
                is ModuleItem -> item.takeIf { it.moduleId in known }
                is GroupItem -> {
                    val ids = item.moduleIds.filter { it in known }.distinct()
                    when (ids.size) {
                        0 -> null
                        1 -> ModuleItem(ids[0])
                        else -> item.copy(moduleIds = ids)
                    }
                }
            }
        }.toMutableList()
        val placed = items.flatMap { if (it is GroupItem) it.moduleIds else listOf((it as ModuleItem).moduleId) }.toSet()
        moduleIds.filterNot { it in placed }.forEach { items += ModuleItem(it) }
        return l.copy(items = items, names = l.names.filterKeys { it in known })
    }

    @Synchronized
    private fun update(change: (ModulesLayout) -> ModulesLayout) {
        val changed = change(_state.value)
        val groupKeys = changed.items.filterIsInstance<GroupItem>().map { it.key }.toSet()
        val next = changed.copy(colors = changed.colors.filterKeys { it.startsWith("m:") || it in groupKeys })
        if (next == _state.value) return
        _state.value = next
        file?.let { f ->
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(serialize(next))
            tmp.renameTo(f)
        }
    }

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
     * Lâcher un élément sur un autre :
     * module sur module = nouveau groupe ; module sur groupe = ajout au groupe ;
     * groupe sur un élément = le groupe prend cette place.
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
            else -> {
                items.remove(drag)
                items.add(items.indexOf(target).coerceAtLeast(0), drag)
            }
        }
        l.copy(items = items)
    }

    private fun newGroupName(items: List<LayoutItem>): String {
        val names = items.filterIsInstance<GroupItem>().map { it.name }.toSet()
        if ("Groupe" !in names) return "Groupe"
        var n = 2
        while ("Groupe $n" in names) n++
        return "Groupe $n"
    }

    /** Sort un module de son groupe ; il se place juste après le groupe. Un groupe d'un seul module disparaît. */
    fun removeFromGroup(groupId: Long, moduleId: String) = update { l ->
        val items = l.items.toMutableList()
        val gi = items.indexOfFirst { it is GroupItem && it.id == groupId }
        if (gi < 0) return@update l
        val group = items[gi] as GroupItem
        val rest = group.moduleIds - moduleId
        items[gi] = if (rest.size == 1) ModuleItem(rest[0]) else group.copy(moduleIds = rest)
        items.add(gi + 1, ModuleItem(moduleId))
        l.copy(items = items)
    }

    /** Défait un groupe : ses modules reprennent sa place. */
    fun ungroup(groupId: Long) = update { l ->
        l.copy(items = l.items.flatMap { item ->
            if (item is GroupItem && item.id == groupId) item.moduleIds.map { ModuleItem(it) } else listOf(item)
        })
    }

    private fun serialize(l: ModulesLayout): String = JSONObject().apply {
        put("version", 1)
        put("items", JSONArray().apply {
            l.items.forEach { item ->
                put(
                    when (item) {
                        is ModuleItem -> JSONObject().put("type", "module").put("id", item.moduleId)
                        is GroupItem -> JSONObject().put("type", "group").put("id", item.id).put("name", item.name)
                            .put("modules", JSONArray(item.moduleIds))
                    }
                )
            }
        })
        put("names", JSONObject(l.names))
        put("colors", JSONObject().apply { l.colors.forEach { (k, v) -> put(k, v) } })
    }.toString()

    private fun parse(text: String): ModulesLayout {
        val o = JSONObject(text)
        val arr = o.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }.map { j ->
            if (j.getString("type") == "group") {
                val m = j.getJSONArray("modules")
                GroupItem(j.getLong("id"), j.getString("name"), (0 until m.length()).map { m.getString(it) })
            } else ModuleItem(j.getString("id"))
        }
        val n = o.optJSONObject("names") ?: JSONObject()
        val c = o.optJSONObject("colors") ?: JSONObject()
        return ModulesLayout(
            items,
            n.keys().asSequence().associateWith { n.getString(it) },
            c.keys().asSequence().associateWith { c.getLong(it) },
        )
    }
}
