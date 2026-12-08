package com.ouranos.app.vault

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/*
 * Cœur chiffré des coffres (sans dépendance Android, testable sur ordinateur).
 *
 * Même principe que le gestionnaire Python :
 *  - les entrées sont chiffrées en AES-256-GCM avec une clé aléatoire (la « clé du coffre ») ;
 *  - cette clé est chiffrée par une clé dérivée du mot de passe du coffre
 *    et, si on le souhaite, par une clé dérivée de la clé de récupération.
 * Différence : la dérivation utilise Argon2id (gagnant de la Password Hashing Competition,
 * premier choix de l'OWASP) au lieu de Scrypt.
 *
 * Format (version 1) :
 *   "OVLT" (4) | version (1) | algorithme (1) = 2 (Argon2id) | mémoire en Kio (4) | passes (1)
 *   | parallélisme (1) | options (1, bit 0 : clé de récupération) | longueur du nom (2) | nom (UTF-8)
 *   | emplacement mot de passe (76) | [emplacement récupération (76)]
 *   | nonce (12) | entrées chiffrées (+ étiquette GCM de 16)
 * Un emplacement = sel (16) | nonce (12) | clé du coffre chiffrée (32 + 16).
 * Tout ce qui précède le nonce final est authentifié : la moindre modification du fichier est détectée.
 */

internal const val SALT_SIZE = 16
internal const val NONCE_SIZE = 12
internal const val TAG_BITS = 128
internal const val KEY_SIZE = 32
internal const val SLOT_SIZE = SALT_SIZE + NONCE_SIZE + KEY_SIZE + TAG_BITS / 8

private val MAGIC = "OVLT".toByteArray(Charsets.US_ASCII)
private const val FORMAT_VERSION = 1
private const val KDF_ARGON2ID = 2
private const val FLAG_RECOVERY = 1
const val MAX_NAME_BYTES = 200

private val PASSWORD_LABEL = "ouranos-vault/master-password".toByteArray()
private val RECOVERY_LABEL = "ouranos-vault/recovery-key".toByteArray()

internal val secureRandom = SecureRandom()

internal fun randomBytes(n: Int) = ByteArray(n).also { secureRandom.nextBytes(it) }

open class VaultException(message: String) : Exception(message)
class WrongSecretException(message: String) : VaultException(message)

/** Paramètres Argon2id : volontairement lents et gourmands en mémoire contre la force brute. */
data class KdfParams(val memoryKiB: Int = 64 * 1024, val iterations: Int = 3, val parallelism: Int = 1) {

    /** Bornes acceptées depuis un fichier : un fichier modifié ne peut pas faire exploser la mémoire. */
    fun isReasonable() = memoryKiB in 8 * 1024..256 * 1024 && iterations in 1..20 && parallelism in 1..8

    fun derive(secret: ByteArray, salt: ByteArray): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(memoryKiB)
            .withIterations(iterations)
            .withParallelism(parallelism)
            .build()
        val out = ByteArray(KEY_SIZE)
        Argon2BytesGenerator().apply { init(params) }.generateBytes(secret, out)
        return out
    }
}

/** Le mot de passe tel qu'il est dérivé : normalisé (NFC) pour qu'un « é » tapé autrement reste le même. */
internal fun secretBytes(password: String): ByteArray =
    Normalizer.normalize(password, Normalizer.Form.NFC).toByteArray(Charsets.UTF_8)

internal fun aesGcm(mode: Int, key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
    cipher.updateAAD(aad)
    return cipher.doFinal(data)
}

/** Déchiffre, ou renvoie null si la clé est mauvaise ou les données modifiées. */
internal fun aesGcmOpen(key: ByteArray, nonce: ByteArray, data: ByteArray, aad: ByteArray): ByteArray? =
    try {
        aesGcm(Cipher.DECRYPT_MODE, key, nonce, data, aad)
    } catch (e: AEADBadTagException) {
        null
    }

/** La clé du coffre, chiffrée par une clé dérivée d'un secret (mot de passe ou clé de récupération). */
class KeySlot(val salt: ByteArray, val nonce: ByteArray, val wrapped: ByteArray) {

    fun unseal(secret: ByteArray, kdf: KdfParams, label: ByteArray): ByteArray? {
        val k = kdf.derive(secret, salt)
        try {
            return aesGcmOpen(k, nonce, wrapped, label)
        } finally {
            k.fill(0)
        }
    }

    fun toBytes() = salt + nonce + wrapped

    companion object {
        fun seal(vaultKey: ByteArray, secret: ByteArray, kdf: KdfParams, label: ByteArray): KeySlot {
            val salt = randomBytes(SALT_SIZE)
            val nonce = randomBytes(NONCE_SIZE)
            val k = kdf.derive(secret, salt)
            try {
                return KeySlot(salt, nonce, aesGcm(Cipher.ENCRYPT_MODE, k, nonce, vaultKey, label))
            } finally {
                k.fill(0)
            }
        }

        fun fromBytes(raw: ByteArray, offset: Int) = KeySlot(
            raw.copyOfRange(offset, offset + SALT_SIZE),
            raw.copyOfRange(offset + SALT_SIZE, offset + SALT_SIZE + NONCE_SIZE),
            raw.copyOfRange(offset + SALT_SIZE + NONCE_SIZE, offset + SLOT_SIZE),
        )
    }
}

/** Un fichier de coffre lu mais pas encore ouvert : seuls le nom et les réglages sont lisibles. */
class SealedVault private constructor(
    val name: String,
    val kdf: KdfParams,
    val passwordSlot: KeySlot,
    val recoverySlot: KeySlot?,
    private val header: ByteArray,
    private val nonce: ByteArray,
    private val ciphertext: ByteArray,
) {
    val hasRecoveryKey get() = recoverySlot != null

    /** Ouvre avec le mot de passe. Lance [WrongSecretException] s'il est faux. */
    fun open(password: String): Pair<VaultSession, ByteArray> {
        val secret = secretBytes(password)
        try {
            val key = passwordSlot.unseal(secret, kdf, PASSWORD_LABEL)
                ?: throw WrongSecretException("Mot de passe incorrect.")
            return finishOpen(key)
        } finally {
            secret.fill(0)
        }
    }

    /** Ouvre avec la clé de récupération. */
    fun openWithRecoveryKey(recoveryKey: String): Pair<VaultSession, ByteArray> {
        val slot = recoverySlot ?: throw VaultException("Ce coffre n'a pas de clé de récupération.")
        val secret = normalizeRecoveryKey(recoveryKey).toByteArray(Charsets.US_ASCII)
        try {
            val key = slot.unseal(secret, kdf, RECOVERY_LABEL)
                ?: throw WrongSecretException("Clé de récupération incorrecte.")
            return finishOpen(key)
        } finally {
            secret.fill(0)
        }
    }

    private fun finishOpen(key: ByteArray): Pair<VaultSession, ByteArray> {
        val plain = aesGcmOpen(key, nonce, ciphertext, header)
        if (plain == null) {
            key.fill(0)
            throw VaultException("Fichier du coffre corrompu.")
        }
        return VaultSession(name, kdf, key, passwordSlot, recoverySlot) to plain
    }

    companion object {
        fun isVaultFile(raw: ByteArray) = raw.size > MAGIC.size && raw.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

        fun parse(raw: ByteArray): SealedVault {
            if (!isVaultFile(raw)) throw VaultException("Ce fichier n'est pas un coffre Ouranos.")
            val fixed = MAGIC.size + 1 + 1 + 4 + 1 + 1 + 1 + 2
            if (raw.size < fixed) throw VaultException("Fichier du coffre corrompu (trop court).")
            val b = ByteBuffer.wrap(raw)
            b.position(MAGIC.size)
            val version = b.get().toInt() and 0xFF
            if (version != FORMAT_VERSION) throw VaultException("Version de coffre non prise en charge : $version.")
            val algo = b.get().toInt() and 0xFF
            val kdf = KdfParams(b.int, b.get().toInt() and 0xFF, b.get().toInt() and 0xFF)
            val flags = b.get().toInt() and 0xFF
            val nameLen = b.short.toInt() and 0xFFFF
            if (algo != KDF_ARGON2ID || !kdf.isReasonable() || flags and FLAG_RECOVERY.inv() != 0 || nameLen > MAX_NAME_BYTES) {
                throw VaultException("Fichier du coffre corrompu (paramètres invalides).")
            }
            val hasRecovery = flags and FLAG_RECOVERY != 0
            val headerSize = fixed + nameLen + SLOT_SIZE * (if (hasRecovery) 2 else 1)
            if (raw.size < headerSize + NONCE_SIZE + TAG_BITS / 8) throw VaultException("Fichier du coffre corrompu (trop court).")
            val name = String(raw, fixed, nameLen, Charsets.UTF_8)
            val slots = fixed + nameLen
            return SealedVault(
                name, kdf,
                KeySlot.fromBytes(raw, slots),
                if (hasRecovery) KeySlot.fromBytes(raw, slots + SLOT_SIZE) else null,
                raw.copyOfRange(0, headerSize),
                raw.copyOfRange(headerSize, headerSize + NONCE_SIZE),
                raw.copyOfRange(headerSize + NONCE_SIZE, raw.size),
            )
        }
    }
}

/**
 * Coffre déverrouillé : garde la clé du coffre en mémoire (jamais le mot de passe).
 * [close] efface la clé ; la session est alors inutilisable.
 */
class VaultSession internal constructor(
    name: String,
    private val kdf: KdfParams,
    private val key: ByteArray,
    private var passwordSlot: KeySlot,
    private var recoverySlot: KeySlot?,
) {
    var name: String = name
        private set
    val hasRecoveryKey get() = recoverySlot != null
    private var closed = false

    /** Chiffre les entrées et renvoie le fichier complet (nouveau nonce à chaque fois). */
    fun seal(plaintext: ByteArray): ByteArray {
        check(!closed) { "Coffre verrouillé" }
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val head = ByteArrayOutputStream()
        head.write(MAGIC)
        head.write(FORMAT_VERSION)
        head.write(KDF_ARGON2ID)
        head.write(ByteBuffer.allocate(4).putInt(kdf.memoryKiB).array())
        head.write(kdf.iterations)
        head.write(kdf.parallelism)
        head.write(if (recoverySlot != null) FLAG_RECOVERY else 0)
        head.write(ByteBuffer.allocate(2).putShort(nameBytes.size.toShort()).array())
        head.write(nameBytes)
        head.write(passwordSlot.toBytes())
        recoverySlot?.let { head.write(it.toBytes()) }
        val header = head.toByteArray()
        val nonce = randomBytes(NONCE_SIZE)
        return header + nonce + aesGcm(Cipher.ENCRYPT_MODE, key, nonce, plaintext, header)
    }

    fun checkPassword(password: String): Boolean {
        val secret = secretBytes(password)
        try {
            return passwordSlot.unseal(secret, kdf, PASSWORD_LABEL)?.also { it.fill(0) } != null
        } finally {
            secret.fill(0)
        }
    }

    /** Rechiffre seulement la clé du coffre : la clé de récupération reste valable. */
    fun changePassword(newPassword: String) {
        check(!closed)
        val secret = secretBytes(newPassword)
        try {
            passwordSlot = KeySlot.seal(key, secret, kdf, PASSWORD_LABEL)
        } finally {
            secret.fill(0)
        }
    }

    /** Crée (ou remplace) la clé de récupération et la renvoie. L'ancienne cesse de fonctionner. */
    fun createRecoveryKey(): String {
        check(!closed)
        val recoveryKey = generateRecoveryKey()
        val secret = normalizeRecoveryKey(recoveryKey).toByteArray(Charsets.US_ASCII)
        try {
            recoverySlot = KeySlot.seal(key, secret, kdf, RECOVERY_LABEL)
        } finally {
            secret.fill(0)
        }
        return recoveryKey
    }

    fun removeRecoveryKey() {
        recoverySlot = null
    }

    fun rename(newName: String) {
        require(validName(newName)) { "Nom invalide" }
        name = newName.trim()
    }

    fun close() {
        key.fill(0)
        closed = true
    }

    companion object {
        fun validName(name: String) = name.isNotBlank() && name.trim().toByteArray(Charsets.UTF_8).size <= MAX_NAME_BYTES

        fun create(name: String, password: String, kdf: KdfParams = KdfParams()): VaultSession {
            require(validName(name)) { "Nom invalide" }
            val key = randomBytes(KEY_SIZE)
            val secret = secretBytes(password)
            try {
                return VaultSession(name.trim(), kdf, key, KeySlot.seal(key, secret, kdf, PASSWORD_LABEL), null)
            } finally {
                secret.fill(0)
            }
        }
    }
}

// --- Clé de récupération ----------------------------------------------------

private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

/** 160 bits aléatoires en base32, par groupes de 4 : ABCD-EFGH-… (même forme que dans le gestionnaire Python). */
fun generateRecoveryKey(): String {
    val bytes = randomBytes(20)
    val sb = StringBuilder()
    var buffer = 0
    var bits = 0
    for (byte in bytes) {
        buffer = (buffer shl 8) or (byte.toInt() and 0xFF)
        bits += 8
        while (bits >= 5) {
            sb.append(BASE32[(buffer shr (bits - 5)) and 31])
            bits -= 5
        }
    }
    bytes.fill(0)
    return sb.chunked(4).joinToString("-")
}

/** Accepte la clé avec ou sans tirets, espaces ou majuscules. */
fun normalizeRecoveryKey(text: String) = text.filterNot { it.isWhitespace() || it == '-' }.uppercase()

// --- Générateur de mots de passe ---------------------------------------------

const val LOWER = "abcdefghijklmnopqrstuvwxyz"
const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
const val DIGITS = "0123456789"
const val SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?/"

data class GeneratorOptions(
    val length: Int = 20,
    val lower: Boolean = true,
    val upper: Boolean = true,
    val digits: Boolean = true,
    val symbols: Boolean = true,
) {
    val classes get() = listOfNotNull(LOWER.takeIf { lower }, UPPER.takeIf { upper }, DIGITS.takeIf { digits }, SYMBOLS.takeIf { symbols })
}

/** Mot de passe tiré avec SecureRandom, contenant au moins un caractère de chaque type choisi. */
fun generatePassword(options: GeneratorOptions = GeneratorOptions()): String {
    val classes = options.classes.ifEmpty { listOf(LOWER) }
    val alphabet = classes.joinToString("")
    val length = options.length.coerceAtLeast(classes.size)
    while (true) {
        val pwd = String(CharArray(length) { alphabet[secureRandom.nextInt(alphabet.length)] })
        if (classes.all { c -> pwd.any { it in c } }) return pwd
    }
}

/** Estimation grossière de l'entropie en bits (taille de l'alphabet utilisé × longueur, pénalité pour les répétitions). */
fun estimateBits(password: String): Double {
    if (password.isEmpty()) return 0.0
    var pool = 0
    if (password.any { it in LOWER }) pool += 26
    if (password.any { it in UPPER }) pool += 26
    if (password.any { it in DIGITS }) pool += 10
    if (password.any { !it.isLetterOrDigit() }) pool += 32
    if (password.any { it.isLetter() && it !in LOWER && it !in UPPER }) pool += 40
    val distinct = password.toSet().size
    val effectiveLength = minOf(password.length.toDouble(), distinct * 1.5)
    return effectiveLength * kotlin.math.log2(pool.coerceAtLeast(2).toDouble())
}
