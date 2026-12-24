/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricPrompt
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cryptographie biométrique utilisant le KeyStore matériel de l'appareil.
 *
 * Une clé AES-GCM est créée dans l'AndroidKeyStore avec [setUserAuthenticationRequired(true)]
 * et [setUserAuthenticationValidityDurationSeconds(0)], ce qui impose une authentification
 * biométrique à chaque utilisation. Si l'utilisateur ajoute ou supprime une empreinte,
 * la clé devient invalide : elle est alors supprimée et un état de réinitialisation est signalé.
 */
class BiometricCrypto {

    private val keyStore: KeyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }

    /**
     * Indique si la clé biométrique existe actuellement dans le KeyStore.
     * Une clé existante ne garantit pas qu'elle soit encore valide.
     */
    fun hasKey(): Boolean = keyStore.containsAlias(KEY_ALIAS)

    /**
     * Supprime la clé biométrique du KeyStore si elle existe.
     */
    fun deleteKey() {
        if (keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
        }
    }

    /**
     * Génère une nouvelle clé biométrique.
     *
     * @throws IllegalStateException si la création échoue (par exemple l'appareil n'est pas
     * sécurisé par un écran de verrouillage).
     */
    fun generateKey() {
        val keyGenerator = KeyGenerator.getInstance(KEY_ALGORITHM, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationValidityDurationSeconds(0)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        keyGenerator.generateKey()
    }

    /**
     * Retourne un [Cipher] initialisé en mode chiffrement avec la clé biométrique.
     *
     * @throws BiometricKeyInvalidatedException si la clé a été invalidée (empreinte modifiée).
     */
    @Throws(BiometricKeyInvalidatedException::class)
    fun getEncryptCipher(): Cipher = createCipher(Cipher.ENCRYPT_MODE)

    /**
     * Retourne un [Cipher] initialisé en mode déchiffrement avec la clé biométrique et l'[iv].
     *
     * @throws BiometricKeyInvalidatedException si la clé a été invalidée.
     */
    @Throws(BiometricKeyInvalidatedException::class)
    fun getDecryptCipher(iv: ByteArray): Cipher = createCipher(Cipher.DECRYPT_MODE, iv)

    /**
     * Chiffre [secret] avec la clé biométrique.
     *
     * @return l'IV suivi du ciphertext incluant le tag GCM.
     * @throws BiometricKeyInvalidatedException si la clé doit être recréée.
     */
    @Throws(BiometricKeyInvalidatedException::class)
    fun encrypt(secret: ByteArray): ByteArray {
        val cipher = getEncryptCipher()
        val iv = cipher.iv
        val cipherText = cipher.doFinal(secret)
        return iv + cipherText
    }

    /**
     * Déchiffre [cipherText] avec la clé biométrique.
     *
     * Le format attendu est : IV (12 octets) || ciphertext + tag GCM.
     *
     * @throws BiometricKeyInvalidatedException si la clé doit être recréée.
     */
    @Throws(BiometricKeyInvalidatedException::class)
    fun decrypt(cipherText: ByteArray): ByteArray {
        require(cipherText.size >= IV_SIZE_BYTES + (GCM_TAG_SIZE_BITS / 8)) {
            "Ciphertext biométrique trop court"
        }
        val iv = cipherText.copyOfRange(0, IV_SIZE_BYTES)
        val encrypted = cipherText.copyOfRange(IV_SIZE_BYTES, cipherText.size)
        val cipher = getDecryptCipher(iv)
        return cipher.doFinal(encrypted)
    }

    /**
     * Construit un [BiometricPrompt.CryptoObject] prêt pour l'authentification biométrique
     * en mode chiffrement.
     */
    fun getCryptoObject(): BiometricPrompt.CryptoObject {
        val cipher = getEncryptCipher()
        return BiometricPrompt.CryptoObject(cipher)
    }

    @Throws(BiometricKeyInvalidatedException::class)
    private fun createCipher(opMode: Int, iv: ByteArray? = null): Cipher {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        val key = try {
            keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                ?: throw IllegalStateException("Clé biométrique introuvable")
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKey()
            throw BiometricKeyInvalidatedException("La clé biométrique a été invalidée", e)
        }
        try {
            if (opMode == Cipher.DECRYPT_MODE && iv != null) {
                cipher.init(opMode, key, GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
            } else {
                cipher.init(opMode, key)
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKey()
            throw BiometricKeyInvalidatedException("La clé biométrique a été invalidée", e)
        }
        return cipher
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "app_lock_biometric_key"
        private const val KEY_ALGORITHM = "AES"
        private const val KEY_SIZE_BITS = 256
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE_BYTES = 12
        private const val GCM_TAG_SIZE_BITS = 128
    }
}

/**
 * Exception levée quand la clé biométrique du KeyStore a été invalidée (ajout/suppression
 * d'empreinte, changement de code de l'appareil, etc.). L'appelant doit supprimer le
 * chiffré biométrique et forcer l'utilisateur à se ré-authentifier avec son PIN, puis
 * ré-enregistrer la biométrie.
 */
class BiometricKeyInvalidatedException(message: String, cause: Throwable? = null) :
    Exception(message, cause)
