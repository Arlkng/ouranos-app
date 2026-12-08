package com.ouranos.app.vault

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Une entrée du coffre. */
data class VaultEntry(
    val id: String,
    val title: String,
    val username: String = "",
    val password: String = "",
    val url: String = "",
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

internal object EntriesJson {
    fun encode(entries: List<VaultEntry>): ByteArray {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().put("id", e.id).put("title", e.title).put("username", e.username).put("password", e.password)
                    .put("url", e.url).put("notes", e.notes).put("updatedAt", e.updatedAt),
            )
        }
        return JSONObject().put("v", 1).put("entries", arr).toString().toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): List<VaultEntry> {
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        val arr = o.optJSONArray("entries") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val e = arr.getJSONObject(i)
            VaultEntry(
                e.optString("id").ifEmpty { newId() }, e.optString("title"), e.optString("username"), e.optString("password"),
                e.optString("url"), e.optString("notes"), e.optLong("updatedAt", 0L),
            )
        }
    }

    /** Entrées d'un coffre du gestionnaire Python : {"site": {"user", "password"}}. */
    fun decodePython(bytes: ByteArray): List<VaultEntry> {
        val o = JSONObject(String(bytes, Charsets.UTF_8))
        return o.keys().asSequence().map { site ->
            val e = o.optJSONObject(site) ?: JSONObject()
            VaultEntry(newId(), site, e.optString("user"), e.optString("password"))
        }.toList()
    }
}

internal fun newId(): String = randomBytes(12).joinToString("") { "%02x".format(it) }

/** Un coffre tel qu'il apparaît dans la liste, avant déverrouillage. */
data class VaultInfo(val id: String, val name: String, val hasRecoveryKey: Boolean, val error: String? = null)

/**
 * Deuxième couche de chiffrement, liée au téléphone : une clé AES-256 créée dans le Keystore Android
 * (puce sécurisée StrongBox si le téléphone en a une). Elle ne peut jamais être extraite :
 * un fichier de coffre copié hors du téléphone est inutilisable, même avec le bon mot de passe,
 * et on ne peut pas y tenter des milliards de mots de passe sur un ordinateur.
 * Pour changer de téléphone : « Exporter » donne le coffre protégé seulement par son mot de passe.
 */
private object DeviceKey {
    private const val ALIAS = "ouranos_coffres_v1"
    private val MAGIC = "OVDK".toByteArray(Charsets.US_ASCII)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        fun generate(strongBox: Boolean): SecretKey {
            val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .apply { if (strongBox && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
                .build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(spec) }.generateKey()
        }
        return try {
            generate(strongBox = true)
        } catch (e: Exception) {
            // Pas de puce StrongBox (ou refus du fabricant) : Keystore matériel classique (TEE).
            generate(strongBox = false)
        }
    }

    // Le Keystore (surtout StrongBox) est lent : il ne chiffre qu'une petite clé aléatoire,
    // qui chiffre à son tour le coffre.
    // Fichier : "OVDK" (4) | version (1) | iv Keystore (12) | clé chiffrée (32 + 16) | nonce (12) | coffre chiffré
    private const val HEAD = 5
    private const val WRAPPED = NONCE_SIZE + KEY_SIZE + 16

    fun wrap(id: String, inner: ByteArray): ByteArray {
        val aad = MAGIC + id.toByteArray()
        val dataKey = randomBytes(KEY_SIZE)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.updateAAD(aad)
            val wrappedKey = cipher.doFinal(dataKey)
            check(cipher.iv.size == NONCE_SIZE && wrappedKey.size == KEY_SIZE + 16)
            val nonce = randomBytes(NONCE_SIZE)
            return MAGIC + byteArrayOf(1) + cipher.iv + wrappedKey + nonce + aesGcm(Cipher.ENCRYPT_MODE, dataKey, nonce, inner, aad)
        } finally {
            dataKey.fill(0)
        }
    }

    fun unwrap(id: String, raw: ByteArray): ByteArray {
        if (raw.size < HEAD + WRAPPED + NONCE_SIZE + 16 || !raw.copyOfRange(0, 4).contentEquals(MAGIC) || raw[4] != 1.toByte()) {
            throw VaultException("Fichier du coffre corrompu.")
        }
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val k = ks.getKey(ALIAS, null) as? SecretKey
            ?: throw VaultException("Ce coffre a été chiffré sur un autre téléphone. Importe plutôt son fichier exporté.")
        val aad = MAGIC + id.toByteArray()
        val dataKey = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(TAG_BITS, raw, HEAD, NONCE_SIZE))
            cipher.updateAAD(aad)
            cipher.doFinal(raw, HEAD + NONCE_SIZE, KEY_SIZE + 16)
        } catch (e: Exception) {
            throw VaultException("Fichier du coffre corrompu ou venant d'un autre téléphone.")
        }
        try {
            val p = HEAD + WRAPPED
            return aesGcmOpen(dataKey, raw.copyOfRange(p, p + NONCE_SIZE), raw.copyOfRange(p + NONCE_SIZE, raw.size), aad)
                ?: throw VaultException("Fichier du coffre corrompu.")
        } finally {
            dataKey.fill(0)
        }
    }
}

/** Les coffres enregistrés sur le téléphone (dossier privé de l'appli : coffres/). */
object VaultStore {
    private lateinit var dir: File
    private lateinit var guardPrefs: android.content.SharedPreferences
    private val _vaults = MutableStateFlow<List<VaultInfo>>(emptyList())
    val vaults: StateFlow<List<VaultInfo>> = _vaults

    fun init(context: Context) {
        if (::dir.isInitialized) return
        dir = File(context.filesDir, "coffres").apply { mkdirs() }
        guardPrefs = context.applicationContext.getSharedPreferences("coffres_essais", Context.MODE_PRIVATE)
    }

    private fun file(id: String) = File(dir, "$id.coffre")
    private fun backup(id: String) = File(dir, "$id.coffre.bak")

    /** Relit la liste (à appeler hors du fil principal : le Keystore peut être lent). */
    fun refresh() {
        val list = dir.listFiles { f -> f.name.endsWith(".coffre") }.orEmpty().map { f ->
            val id = f.name.removeSuffix(".coffre")
            try {
                val sealed = SealedVault.parse(DeviceKey.unwrap(id, f.readBytes()))
                VaultInfo(id, sealed.name, sealed.hasRecoveryKey)
            } catch (e: Exception) {
                VaultInfo(id, "Coffre illisible", false, e.message ?: "Erreur de lecture")
            }
        }
        _vaults.value = list.sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.FRENCH)) { it.name })
    }

    fun load(id: String): SealedVault = SealedVault.parse(DeviceKey.unwrap(id, file(id).readBytes()))

    /** Écriture atomique ; la version précédente est gardée dans .bak. */
    fun save(id: String, inner: ByteArray) {
        val data = DeviceKey.wrap(id, inner)
        val tmp = File(dir, "$id.coffre.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(data)
            out.fd.sync()
        }
        val f = file(id)
        if (f.exists()) f.copyTo(backup(id), overwrite = true)
        if (!tmp.renameTo(f)) throw VaultException("Impossible d'enregistrer le coffre.")
        refresh()
    }

    fun delete(id: String) {
        // Écrase le contenu avant de supprimer (la mémoire flash peut en garder une copie, mais
        // sans la clé du téléphone elle est illisible).
        listOf(file(id), backup(id)).forEach { f ->
            if (f.exists()) runCatching { f.writeBytes(ByteArray(f.length().toInt())) }
            f.delete()
        }
        guardPrefs.edit().remove("$id.n").remove("$id.t").apply()
        refresh()
    }

    /** Le coffre protégé seulement par son mot de passe, pour le sauvegarder ou changer de téléphone. */
    fun exportBytes(id: String): ByteArray = DeviceKey.unwrap(id, file(id).readBytes())

    /** Ajoute un coffre exporté. Renvoie son nom. */
    fun importExported(raw: ByteArray): String {
        val sealed = SealedVault.parse(raw)
        save(newId(), raw)
        return sealed.name
    }

    // --- Limitation des essais -------------------------------------------------

    /** Millisecondes à attendre avant le prochain essai (0 si on peut essayer). */
    fun waitMs(id: String): Long {
        val n = guardPrefs.getInt("$id.n", 0)
        if (n < 3) return 0
        val delay = (30_000L shl minOf(n - 3, 5)).coerceAtMost(15 * 60_000L)
        val since = System.currentTimeMillis() - guardPrefs.getLong("$id.t", 0)
        return (delay - since).coerceAtLeast(0)
    }

    fun failures(id: String) = guardPrefs.getInt("$id.n", 0)

    fun recordFailure(id: String) {
        guardPrefs.edit().putInt("$id.n", failures(id) + 1).putLong("$id.t", System.currentTimeMillis()).apply()
    }

    fun recordSuccess(id: String) {
        guardPrefs.edit().remove("$id.n").remove("$id.t").apply()
    }
}

/** Presse-papiers : contenu marqué « sensible » (masqué dans l'aperçu d'Android 13+) et effacé après 30 s. */
object SecureClipboard {
    const val CLEAR_SECONDS = 30
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    fun copy(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(label, text)
        clip.description.extras = PersistableBundle().apply {
            putBoolean(if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true)
        }
        cm.setPrimaryClip(clip)
        pending?.let(handler::removeCallbacks)
        val app = context.applicationContext
        pending = Runnable { clear(app) }.also { handler.postDelayed(it, CLEAR_SECONDS * 1000L) }
    }

    /** Efface le presse-papiers si un secret y a été copié et n'a pas encore été effacé. */
    fun clear(context: Context) {
        val p = pending ?: return
        handler.removeCallbacks(p)
        pending = null
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }
}
