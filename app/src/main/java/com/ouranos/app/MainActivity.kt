package com.ouranos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ouranos.app.flashcards.FlashcardStore
import com.ouranos.app.notes.NotesStore
import com.ouranos.app.ui.ModulesLayoutStore
import com.ouranos.app.ui.OuranosApp
import com.ouranos.app.ui.theme.OuranosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FlashcardStore.init(this)
        NotesStore.init(this)
        com.ouranos.app.ui.RecentModules.init(this)
        com.ouranos.app.ui.AppPrefs.init(this)
        ModulesLayoutStore.init(this, allModules.map { it.id })
        enableEdgeToEdge()
        setContent {
            OuranosTheme {
                OuranosApp()
            }
        }
    }
}
