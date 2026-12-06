package com.ouranos.app.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ouranos.app.R
import com.ouranos.app.ui.theme.Glow
import com.ouranos.app.ui.theme.SkyBackground

/** Verrouillage de l'appli avec la sécurité du téléphone (empreinte, visage ou code). */
object AppLock {
    /** Le téléphone a-t-il un code, un schéma ou un mot de passe ? Sans cela, impossible de verrouiller. */
    fun deviceIsSecure(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceSecure

    /**
     * Demande l'authentification. Sur Android 10 et plus : fenêtre système (empreinte, visage ou code).
     * Avant : écran de confirmation du code du téléphone, lancé via [fallback].
     */
    fun authenticate(activity: ComponentActivity, fallback: (Intent) -> Unit, onSuccess: () -> Unit) {
        if (!deviceIsSecure(activity)) { onSuccess(); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val builder = BiometricPrompt.Builder(activity)
                .setTitle("Déverrouiller Ouranos")
                .setSubtitle("Empreinte, visage ou code du téléphone")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            builder.build().authenticate(
                CancellationSignal(),
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onSuccess()
                },
            )
        } else {
            val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            @Suppress("DEPRECATION")
            val intent = km.createConfirmDeviceCredentialIntent("Déverrouiller Ouranos", "Code du téléphone")
            if (intent == null) onSuccess() else fallback(intent)
        }
    }
}

/** Écran affiché par-dessus l'appli tant qu'elle est verrouillée. */
@Composable
fun LockScreen(onUnlock: () -> Unit, onLeave: () -> Unit) {
    BackHandler { onLeave() }
    Surface(color = Color.Transparent, modifier = Modifier.fillMaxSize()) {
        SkyBackground {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(180.dp))
                Icon(Icons.Filled.Lock, contentDescription = null, tint = Glow, modifier = Modifier.size(32.dp))
                Spacer(Modifier.height(12.dp))
                Text("Ouranos est verrouillé", style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onUnlock) { Text("Déverrouiller") }
            }
        }
    }
}
