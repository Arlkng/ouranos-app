package com.ouranos.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Medication
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import com.ouranos.app.flashcards.FlashcardsModule
import com.ouranos.app.calc.CalcScreen
import com.ouranos.app.calc.CalcSpec
import com.ouranos.app.calc.CalcemieCorrigee
import com.ouranos.app.calc.NatremieCorrigee
import com.ouranos.app.calc.PressionArterielleMoyenne
import com.ouranos.app.calc.PseHeparine
import com.ouranos.app.calc.TrouAnioniquePlasmatique
import com.ouranos.app.calc.TrouAnioniqueUrinaire
import com.ouranos.app.beeper.BeeperModule
import com.ouranos.app.dice.DiceModule
import com.ouranos.app.repcount.RepCountModule
import com.ouranos.app.conversion.ConversionModule
import com.ouranos.app.ira.IraModule
import com.ouranos.app.vault.VaultModule
import com.ouranos.app.sedation.SedationModule

/**
 * Un module = une tuile sur l'écran d'accueil.
 * Pour ajouter un module plus tard, il suffit d'ajouter une entrée à [allModules].
 */
data class AppModule(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val screen: @Composable (onBack: () -> Unit) -> Unit,
)

val allModules: List<AppModule> = listOf(
    AppModule(
        id = "flashcards",
        title = "Flashcards",
        description = "Réviser ses fiches",
        icon = Icons.Filled.Style,
        screen = { onBack -> FlashcardsModule(onExit = onBack) },
    ),
    AppModule(
        id = "ira",
        title = "IRA",
        description = "Fonctionnelle ou organique",
        icon = Icons.Filled.WaterDrop,
        screen = { onBack -> IraModule(onExit = onBack) },
    ),
    calcModule("trou-anionique-plasmatique", "Trou anionique plasmatique", "Na − (Cl + HCO₃)", Icons.Filled.Functions, TrouAnioniquePlasmatique),
    calcModule("trou-anionique-urinaire", "Trou anionique urinaire", "(Na + K) − Cl urinaires", Icons.Filled.Science, TrouAnioniqueUrinaire),
    calcModule("natremie-corrigee", "Natrémie corrigée", "Protides, glycémie, triglycérides", Icons.Filled.Grain, NatremieCorrigee),
    calcModule("calcemie-corrigee", "Calcémie corrigée", "Albumine ou protides", Icons.Filled.Biotech, CalcemieCorrigee),
    AppModule("beeper", "Beeper", "Chrono travail / repos", Icons.Filled.Timer, screen = { onBack -> BeeperModule(onExit = onBack) }),
    AppModule("repcount", "RepCount", "Journal d'entraînement", Icons.Filled.FitnessCenter, screen = { onBack -> RepCountModule(onExit = onBack) }),
    AppModule("de", "Dé", "Nombre au hasard entre 2 valeurs", Icons.Filled.Casino, screen = { onBack -> DiceModule(onExit = onBack) }),
    AppModule("conversion", "Conversion", "Glycémie et unités usuelles", Icons.Filled.SwapHoriz, screen = { onBack -> ConversionModule(onExit = onBack) }),
    calcModule("pam", "PAM", "Pression artérielle moyenne", Icons.Filled.MonitorHeart, PressionArterielleMoyenne),
    calcModule("pse-hnf", "PSE d'HNF", "Vitesse en mL/h de l'héparine", Icons.Filled.Vaccines, PseHeparine),
    AppModule("coffres", "Coffres", "Mots de passe chiffrés", Icons.Filled.Shield, screen = { onBack -> VaultModule(onExit = onBack) }),
    AppModule("sedations", "Sédations", "Doses d'induction et de sédation", Icons.Filled.Medication, screen = { onBack -> SedationModule(onExit = onBack) }),
)

private fun calcModule(id: String, title: String, description: String, icon: ImageVector, spec: CalcSpec) =
    AppModule(id, title, description, icon, screen = { onBack -> CalcScreen(spec, onExit = onBack) })
