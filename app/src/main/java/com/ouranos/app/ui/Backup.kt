package com.ouranos.app.ui

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime

/** Une partie de l'appli que l'on peut sauvegarder séparément. */
data class BackupPart(val id: String, val label: String, val files: List<String>, val prefs: List<String>)

/**
 * Sauvegarde locale : toutes les données choisies sont réunies dans un seul fichier JSON
 * que l'utilisateur enregistre où il veut (téléphone, carte SD, clé USB…).
 */
object Backup {
    const val FORMAT = "ouranos-backup"
    const val MAX_FILE = 30L * 1024 * 1024

    val parts = listOf(
        BackupPart("flashcards", "Flashcards (paquets, cartes, réglages des notifications)", listOf("flashcards.json"), listOf("flash_notif")),
        BackupPart("notes", "Notes", listOf("notes.json"), emptyList()),
        BackupPart("repcount", "RepCount (séances, routines, poids, mensurations, nutrition)", listOf("repcount.json"), emptyList()),
        BackupPart("beeper", "Beeper (séries)", emptyList(), listOf("beeper")),
        BackupPart("sedations", "Sédations (drogues et posologies)", listOf("sedations.json"), emptyList()),
        BackupPart("app", "Organisation des modules et préférences", listOf("modules_layout.json"), listOf("app_prefs", "recent_modules")),
    )

    fun create(context: Context, ids: Set<String>): String {
        val modules = JSONObject()
        parts.filter { it.id in ids }.forEach { part ->
            val files = JSONObject()
            part.files.forEach { name ->
                val f = File(context.filesDir, name)
                if (f.exists()) files.put(name, f.readText())
            }
            val prefs = JSONObject()
            part.prefs.forEach { name ->
                val values = JSONObject()
                context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                    val typed = when (v) {
                        is Boolean -> JSONObject().put("t", "b").put("v", v)
                        is Int -> JSONObject().put("t", "i").put("v", v)
                        is Long -> JSONObject().put("t", "l").put("v", v)
                        is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                        is String -> JSONObject().put("t", "s").put("v", v)
                        is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                        else -> null
                    }
                    if (typed != null) values.put(k, typed)
                }
                prefs.put(name, values)
            }
            modules.put(part.id, JSONObject().put("files", files).put("prefs", prefs))
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
            .put("createdAt", LocalDateTime.now().withNano(0).toString())
            .put("modules", modules)
            .toString()
    }

    /** Lit un fichier de sauvegarde ; renvoie null s'il n'en est pas un. */
    fun parse(text: String): JSONObject? = runCatching {
        JSONObject(text).takeIf { it.optString("format") == FORMAT && it.has("modules") }
    }.getOrNull()

    /** Parties présentes dans une sauvegarde. */
    fun partsIn(backup: JSONObject): List<BackupPart> {
        val m = backup.getJSONObject("modules")
        return parts.filter { m.has(it.id) }
    }

    /** Remplace les données des parties choisies, puis redémarre l'appli. */
    fun restore(context: Context, backup: JSONObject, ids: Set<String>) {
        val modules = backup.getJSONObject("modules")
        parts.filter { it.id in ids && modules.has(it.id) }.forEach { part ->
            val m = modules.getJSONObject(part.id)
            val files = m.optJSONObject("files") ?: JSONObject()
            part.files.forEach { name ->
                val f = File(context.filesDir, name)
                if (files.has(name)) {
                    val tmp = File(context.filesDir, "$name.tmp")
                    tmp.writeText(files.getString(name))
                    tmp.renameTo(f)
                } else f.delete()
            }
            val prefs = m.optJSONObject("prefs") ?: JSONObject()
            part.prefs.forEach { name ->
                val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                prefs.optJSONObject(name)?.let { values ->
                    values.keys().forEach { k ->
                        val o = values.getJSONObject(k)
                        when (o.optString("t")) {
                            "b" -> e.putBoolean(k, o.getBoolean("v"))
                            "i" -> e.putInt(k, o.getInt("v"))
                            "l" -> e.putLong(k, o.getLong("v"))
                            "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                            "s" -> e.putString(k, o.getString("v"))
                            "ss" -> {
                                val a = o.getJSONArray("v")
                                e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                            }
                        }
                    }
                }
                e.commit()
            }
        }
        restart(context)
    }

    /** Les données sont chargées au démarrage : on relance l'appli pour qu'elle les relise. */
    private fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        context.startActivity(Intent.makeRestartActivityTask(launch.component))
        Runtime.getRuntime().exit(0)
    }
}
