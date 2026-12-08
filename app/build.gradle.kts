plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ouranos.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ouranos.app"
        minSdk = 26
        targetSdk = 35
        // Le numéro de version augmente à chaque compilation GitHub, pour que les mises à jour s'installent.
        // +100 : le dépôt ouranos-app repart de 1, alors que l'ancien dépôt était déjà à 0.1.36.
        val numero = (System.getenv("GITHUB_RUN_NUMBER") ?: "0").toInt() + 100
        versionCode = numero
        versionName = "0.1.$numero"
    }

    signingConfigs {
        create("perso") {
            // Clé de signature fixe : chaque nouvelle version remplace l'ancienne sans désinstaller.
            // Le fichier n'est jamais dans le dépôt : GitHub Actions le recrée depuis le secret OURANOS_KEYSTORE_BASE64.
            storeFile = rootProject.file("signing/ouranos.jks")
            storePassword = System.getenv("OURANOS_KEYSTORE_PASSWORD")
            keyAlias = "ouranos"
            keyPassword = System.getenv("OURANOS_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("perso")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Argon2id (dérivation des mots de passe des coffres) et Scrypt (import des coffres Python).
    implementation("org.bouncycastle:bcprov-jdk18on:1.79")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
