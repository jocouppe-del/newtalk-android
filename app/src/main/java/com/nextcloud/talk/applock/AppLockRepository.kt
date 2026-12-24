/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.SecureRandom
import javax.crypto.SecretKey

/**
 * Persistance du verrouillage de l'application.
 *
 * Les données sont stockées dans un DataStore dédié nommé "app_lock", séparé des préférences
 * générales de l'application. Sont conservés : le mode de verrouillage, le sel PBKDF2,
 * le secret principal chiffré par le PIN, le secret principal chiffré par biométrie (le cas
 * échéant), le délai d'inactivité avant re-verrouillage, et le timestamp du dernier
 * déverrouillage.
 */
class AppLockRepository(private val context: Context) {

    private val pinCrypto = PinCrypto
    private val biometricCrypto = BiometricCrypto()

    /** Mode de verrouillage actuel. */
    fun mode(): Flow<AppLockMode> =
        context.appLockStore.data.map { prefs ->
            AppLockMode.fromName(prefs[MODE])
        }

    /** Enregistre le mode de verrouillage. */
    suspend fun setMode(mode: AppLockMode) {
        context.appLockStore.edit { it[MODE] = mode.name }
    }

    /** `true` si un mode autre que [AppLockMode.NONE] est actif. */
    suspend fun isConfigured(): Boolean = mode().first() != AppLockMode.NONE

    /**
     * Configure le verrouillage avec un nouveau [pin].
     *
     * Un sel aléatoire et un secret principal de 32 octets sont générés. Le secret est chiffré
     * avec la clé dérivée du PIN. Si [withBiometric] est vrai, il est aussi chiffré avec la clé
     * biométrique du KeyStore.
     *
     * Cette méthode efface l'ancienne configuration s'il en existait une.
     *
     * @throws BiometricKeyInvalidatedException si la création ou l'utilisation de la clé
     * biométrique échoue (l'appelant doit alors revenir au flux de configuration PIN).
     */
    @Throws(BiometricKeyInvalidatedException::class)
    suspend fun setupPin(pin: String, withBiometric: Boolean) {
        val salt = pinCrypto.newSalt()
        val masterSecret = newMasterSecret()

        val pinKey = pinCrypto.deriveKey(pin, salt)
        val pinEncrypted = pinCrypto.encrypt(masterSecret, pinKey)

        var bioEncrypted: ByteArray? = null
        if (withBiometric) {
            if (!biometricCrypto.hasKey()) {
                biometricCrypto.generateKey()
            }
            bioEncrypted = biometricCrypto.encrypt(masterSecret)
        } else {
            biometricCrypto.deleteKey()
        }

        context.appLockStore.edit { prefs ->
            prefs[SALT] = salt.encodeBase64()
            prefs[PIN_ENCRYPTED] = pinEncrypted.encodeBase64()
            if (bioEncrypted != null) {
                prefs[BIOMETRIC_ENCRYPTED] = bioEncrypted.encodeBase64()
            } else {
                prefs.remove(BIOMETRIC_ENCRYPTED)
            }
        }
    }

    /**
     * Vérifie le [pin] en tentant de déchiffrer le secret principal.
     *
     * @return `true` si le PIN est correct, `false` sinon.
     */
    suspend fun verifyPin(pin: String): Boolean {
        val prefs = context.appLockStore.data.first()
        val salt = prefs[SALT]?.decodeBase64() ?: return false
        val pinEncrypted = prefs[PIN_ENCRYPTED]?.decodeBase64() ?: return false
        val pinKey = pinCrypto.deriveKey(pin, salt)
        return try {
            pinCrypto.decrypt(pinEncrypted, pinKey)
            true
        } catch (_: BadPinException) {
            false
        }
    }

    /**
     * Déchiffre le secret principal avec la clé biométrique.
     *
     * @return le secret principal, ou `null` si aucun chiffré biométrique n'est stocké.
     * @throws BiometricKeyInvalidatedException si la clé biométrique a été invalidée.
     */
    @Throws(BiometricKeyInvalidatedException::class)
    suspend fun decryptWithBiometric(): ByteArray? {
        val prefs = context.appLockStore.data.first()
        val bioEncrypted = prefs[BIOMETRIC_ENCRYPTED]?.decodeBase64() ?: return null
        return biometricCrypto.decrypt(bioEncrypted)
    }

    /** Enregistre le timestamp actuel comme dernier déverrouillage. */
    suspend fun setLastUnlockNow() {
        context.appLockStore.edit { it[LAST_UNLOCK_TIMESTAMP] = System.currentTimeMillis() }
    }

    /** Timestamp (ms depuis l'epoch) du dernier déverrouillage, ou `0L` si absent. */
    fun lastUnlockTimestamp(): Flow<Long> =
        context.appLockStore.data.map { prefs -> prefs[LAST_UNLOCK_TIMESTAMP] ?: 0L }

    /** Délais d'inactivité avant re-verrouillage, en secondes. */
    fun timeoutSeconds(): Flow<Int> =
        context.appLockStore.data.map { prefs -> prefs[TIMEOUT_SECONDS] ?: DEFAULT_TIMEOUT_SECONDS }

    /** Enregistre le délai d'inactivité, en secondes. */
    suspend fun setTimeoutSeconds(seconds: Int) {
        context.appLockStore.edit { it[TIMEOUT_SECONDS] = seconds }
    }

    /** Efface l'intégralité de la configuration du verrouillage. */
    suspend fun clearAll() {
        biometricCrypto.deleteKey()
        context.appLockStore.edit { it.clear() }
    }

    private fun newMasterSecret(): ByteArray =
        ByteArray(MASTER_SECRET_SIZE).also { SecureRandom().nextBytes(it) }

    private fun ByteArray.encodeBase64(): String = Base64.encodeToString(this, Base64.DEFAULT)

    private fun String.decodeBase64(): ByteArray = Base64.decode(this, Base64.DEFAULT)

    companion object {
        private const val MASTER_SECRET_SIZE = 32
        private const val DEFAULT_TIMEOUT_SECONDS = 30

        private val MODE = stringPreferencesKey("app_lock_mode")
        private val SALT = stringPreferencesKey("app_lock_salt")
        private val PIN_ENCRYPTED = stringPreferencesKey("app_lock_pin_encrypted")
        private val BIOMETRIC_ENCRYPTED = stringPreferencesKey("app_lock_biometric_encrypted")
        private val TIMEOUT_SECONDS = intPreferencesKey("app_lock_timeout_seconds")
        private val LAST_UNLOCK_TIMESTAMP = longPreferencesKey("app_lock_last_unlock_timestamp")

        private val Context.appLockStore: DataStore<Preferences> by preferencesDataStore(name = "app_lock")
    }
}
