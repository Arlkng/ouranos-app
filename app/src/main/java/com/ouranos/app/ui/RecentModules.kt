package com.ouranos.app.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Les 3 derniers modules ouverts, du plus récent au plus ancien. */
object RecentModules {
    private const val MAX = 3
    private var prefs: android.content.SharedPreferences? = null
    private val _ids = MutableStateFlow<List<String>>(emptyList())
    val ids: StateFlow<List<String>> = _ids

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("recent_modules", Context.MODE_PRIVATE)
        prefs = p
        _ids.value = p.getString("ids", "").orEmpty().split(',').filter { it.isNotBlank() }
    }

    fun opened(id: String) {
        val next = (listOf(id) + _ids.value.filterNot { it == id }).take(MAX)
        _ids.value = next
        prefs?.edit()?.putString("ids", next.joinToString(","))?.apply()
    }
}
