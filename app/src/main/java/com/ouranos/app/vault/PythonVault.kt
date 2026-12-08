package com.ouranos.app.vault

import org.bouncycastle.crypto.generators.SCrypt
import java.nio.ByteBuffer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Lecture des coffres du gestionnaire Python (coffre.vault), pour en importer les entrées.
 * Formats pris en charge : version 1 (sel + jeton Fernet), 2 (AES-GCM) et 3 (clé de coffre + emplacements).
 * Renvoie le JSON déchiffré : {"site": {"user": "...", "password": "..."}, ...}.
 */
object PythonVault {
    private val MAGIC = "PSWM".toByteArray(Charsets.US_ASCII)
    private const val HEADER_V2 = 8
    private const val HEADER_V3 = 9
    private val PASSWORD_SLOT = "master-password".toByteArray()

    private fun scrypt(password: String, salt: ByteArray, log2n: Int, r: Int, p: Int): ByteArray {
        if (log2n !in 14..22 || r !in 1..32 || p !in 1..16) throw VaultException("Fichier corrompu (paramètres invalides).")
        // Pas de normalisation ici : le script Python encode le mot de passe tel quel.
        return SCrypt.generate(password.toByteArray(Charsets.UTF_8), salt, 1 shl log2n, r, p, 32)
    }

    fun decrypt(raw: ByteArray, password: String): ByteArray {
        val version = if (raw.size > MAGIC.size && raw.copyOfRange(0, 4).contentEquals(MAGIC)) raw[4].toInt() and 0xFF else 1
        return when (version) {
            1 -> readV1(raw, password)
            2 -> readV2(raw, password)
            3 -> readV3(raw, password)
            else -> throw VaultException("Version de coffre Python non prise en charge : $version.")
        }
    }

    private fun readV1(raw: ByteArray, password: String): ByteArray {
        if (raw.size <= SALT_SIZE) throw VaultException("Fichier corrompu (trop court).")
        val key = scrypt(password, raw.copyOfRange(0, SALT_SIZE), 15, 8, 1)
        val token = try {
            Base64.getUrlDecoder().decode(String(raw, SALT_SIZE, raw.size - SALT_SIZE, Charsets.US_ASCII).trim())
        } catch (e: IllegalArgumentException) {
            throw VaultException("Ce fichier n'est pas un coffre du gestionnaire Python.")
        }
        // Fernet : 0x80 | horodatage (8) | IV (16) | texte chiffré AES-128-CBC | HMAC-SHA256 (32)
        if (token.size < 1 + 8 + 16 + 16 + 32 || token[0] != 0x80.toByte()) throw VaultException("Ce fichier n'est pas un coffre du gestionnaire Python.")
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, 0, 16, "HmacSHA256")) }
        val expected = mac.doFinal(token.copyOfRange(0, token.size - 32))
        if (!java.security.MessageDigest.isEqual(expected, token.copyOfRange(token.size - 32, token.size))) {
            throw WrongSecretException("Mot de passe maître incorrect ou fichier corrompu.")
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, 16, 16, "AES"), IvParameterSpec(token, 9, 16))
        return cipher.doFinal(token, 25, token.size - 25 - 32).also { key.fill(0) }
    }

    private fun readV2(raw: ByteArray, password: String): ByteArray {
        val headerSize = HEADER_V2 + SALT_SIZE
        if (raw.size < headerSize + NONCE_SIZE + 16) throw VaultException("Fichier corrompu (trop court).")
        val b = ByteBuffer.wrap(raw, 5, 3)
        val key = scrypt(password, raw.copyOfRange(HEADER_V2, headerSize), b.get().toInt() and 0xFF, b.get().toInt() and 0xFF, b.get().toInt() and 0xFF)
        return aesGcmOpen(key, raw.copyOfRange(headerSize, headerSize + NONCE_SIZE), raw.copyOfRange(headerSize + NONCE_SIZE, raw.size), raw.copyOfRange(0, headerSize))
            .also { key.fill(0) }
            ?: throw WrongSecretException("Mot de passe maître incorrect ou fichier corrompu.")
    }

    private fun readV3(raw: ByteArray, password: String): ByteArray {
        if (raw.size < HEADER_V3) throw VaultException("Fichier corrompu (trop court).")
        val log2n = raw[5].toInt() and 0xFF
        val r = raw[6].toInt() and 0xFF
        val p = raw[7].toInt() and 0xFF
        val hasRecovery = raw[8].toInt() and 0xFF
        if (hasRecovery !in 0..1) throw VaultException("Fichier corrompu (paramètres invalides).")
        val headerSize = HEADER_V3 + SLOT_SIZE * (1 + hasRecovery)
        if (raw.size < headerSize + NONCE_SIZE + 16) throw VaultException("Fichier corrompu (trop court).")
        val slot = KeySlot.fromBytes(raw, HEADER_V3)
        val k = scrypt(password, slot.salt, log2n, r, p)
        val vaultKey = aesGcmOpen(k, slot.nonce, slot.wrapped, PASSWORD_SLOT).also { k.fill(0) }
            ?: throw WrongSecretException("Mot de passe maître incorrect.")
        return aesGcmOpen(vaultKey, raw.copyOfRange(headerSize, headerSize + NONCE_SIZE), raw.copyOfRange(headerSize + NONCE_SIZE, raw.size), raw.copyOfRange(0, headerSize))
            .also { vaultKey.fill(0) }
            ?: throw VaultException("Fichier corrompu.")
    }
}
