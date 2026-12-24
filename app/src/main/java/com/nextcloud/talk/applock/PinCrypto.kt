/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographie dérivée du code PIN.
 *
 * Le PIN n'est jamais stocké. Une clé est dérivée avec PBKDF2-HMAC-SHA256 à partir du PIN et
 * d'un sel aléatoire unique à l'installation. Le secret principal (master secret) est chiffré
 * avec cette clé en AES-GCM. Un mauvais PIN produit une vérification du tag GCM invalide et
 * lève [BadPinException].
 */
object PinCrypto {

    /** Algorithme de dérivation de clé. */
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"

    /** Nombre d'itérations PBKDF2. */
    private const val PBKDF2_ITERATIONS = 100_000

    /** Taille de la clé AES dérivée, en bits. */
    private const val KEY_SIZE_BITS = 256

    /** Algorithme de chiffrement. */
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"

    /** Taille du sel, en octets. */
    private const val SALT_SIZE_BYTES = 16

    /** Taille de l'IV GCM, en octets. */
    private const val IV_SIZE_BYTES = 12

    /** Taille du tag GCM, en bits. */
    private const val GCM_TAG_SIZE_BITS = 128

    private val secureRandom = SecureRandom()

    /**
     * Génère un nouveau sel aléatoire.
     * @return un tableau de [SALT_SIZE_BYTES] octets.
     */
    fun newSalt(): ByteArray = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }

    /**
     * Dérive une clé AES-256 à partir du [pin] et du [salt].
     *
     * Cette opération est coûteuse par design (100 000 itérations) ; elle doit être appelée
     * depuis un contexte asynchrone (coroutine avec un dispatcher IO).
     */
    fun deriveKey(pin: String, salt: ByteArray): SecretKey {
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val spec: KeySpec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_SIZE_BITS)
        return factory.generateSecret(spec).let { SecretKeySpec(it.encoded, "AES") }
    }

    /**
     * Chiffre [secret] avec la clé [key] en AES-GCM.
     *
     * @param secret le secret à chiffrer (généralement 32 octets).
     * @param key la clé AES.
     * @param iv un IV explicite, ou `null` pour en générer un aléatoire.
     * @return un tableau contenant l'IV suivi du ciphertext incluant le tag GCM.
     */
    fun encrypt(secret: ByteArray, key: SecretKey, iv: ByteArray? = null): ByteArray {
        val ivBytes = iv ?: newIv()
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM).apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_SIZE_BITS, ivBytes))
        }
        val cipherText = cipher.doFinal(secret)
        return ivBytes + cipherText
    }

    /**
     * Déchiffre [cipherText] avec la clé [key] en AES-GCM.
     *
     * Le format attendu est : IV (12 octets) || ciphertext + tag GCM.
     *
     * @throws BadPinException si le tag GCM est invalide, ce qui indique un PIN incorrect.
     */
    @Throws(BadPinException::class)
    fun decrypt(cipherText: ByteArray, key: SecretKey): ByteArray {
        require(cipherText.size >= IV_SIZE_BYTES + (GCM_TAG_SIZE_BITS / 8)) {
            "Ciphertext trop court"
        }
        val iv = cipherText.copyOfRange(0, IV_SIZE_BYTES)
        val encrypted = cipherText.copyOfRange(IV_SIZE_BYTES, cipherText.size)
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
        }
        return try {
            cipher.doFinal(encrypted)
        } catch (e: BadPaddingException) {
            throw BadPinException("Code PIN incorrect", e)
        } catch (e: IllegalStateException) {
            throw BadPinException("Code PIN incorrect", e)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw BadPinException("Code PIN incorrect", e)
        }
    }

    private fun newIv(): ByteArray = ByteArray(IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
}

/**
 * Exception levée quand la vérification du tag GCM échoue, c'est-à-dire quand le PIN fourni
 * ne permet pas de déchiffrer le secret principal.
 */
class BadPinException(message: String, cause: Throwable? = null) : Exception(message, cause)
