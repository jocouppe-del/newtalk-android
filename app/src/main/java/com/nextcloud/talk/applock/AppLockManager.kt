/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

import android.content.Context
import androidx.biometric.BiometricManager
import kotlinx.coroutines.flow.first

/**
 * Point d'entrée de la logique de verrouillage de l'application.
 *
 * Le manager combine la configuration persistée ([AppLockRepository]) avec un flag de session
 * ([isLocked]) pour décider si l'interface doit être verrouillée. Le timestamp du dernier
 * déverrouillage est persisté afin que le verrou survive au kill du processus.
 */
class AppLockManager(
    private val context: Context,
    private val repository: AppLockRepository,
) {

    private var isLocked: Boolean = false

    /** `true` si un mode de verrouillage est actif (PIN ou PIN + biométrie). */
    suspend fun isEnabled(): Boolean = repository.isConfigured()

    /**
     * Indique si la biométrie est disponible et utilisable sur cet appareil.
     *
     * Cette méthode teste la disponibilité matérielle/logicielle uniquement ; elle ne tient pas
     * compte du mode actuel. Pour savoir si la biométrie est effectivement activée, combinez
     * avec `mode() == AppLockMode.PIN_AND_BIOMETRIC`.
     */
    fun isBiometricAvailable(context: Context): Boolean {
        val biometricManager = BiometricManager.from(context)
        return biometricManager.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    /**
     * Détermine si l'écran de verrouillage doit être affiché.
     *
     * La décision repose sur :
     * - le mode de verrouillage ([AppLockMode.NONE] → jamais verrouillé),
     * - le flag de session [lockNow] (verrouillage manuel),
     * - le temps écoulé depuis le dernier déverrouillage par rapport au timeout choisi.
     *
     * @param context le contexte utilisé pour lire la configuration (en pratique identique au
     * contexte fourni au constructeur ; conservé pour respecter l'API demandée).
     */
    suspend fun shouldLock(context: Context): Boolean {
        val mode = repository.mode().first()
        if (mode == AppLockMode.NONE) {
            return false
        }
        if (isLocked) {
            return true
        }
        val timeoutSeconds = repository.timeoutSeconds().first()
        if (timeoutSeconds <= 0) {
            return true
        }
        val lastUnlock = repository.lastUnlockTimestamp().first()
        val elapsedMs = System.currentTimeMillis() - lastUnlock
        return elapsedMs > timeoutSeconds * 1_000L
    }

    /**
     * Verrouille immédiatement l'application pour la session en cours.
     *
     * Le prochain appel à [shouldLock] retournera `true` tant que [unlock] n'aura pas été appelé.
     */
    fun lockNow() {
        isLocked = true
    }

    /**
     * Déverrouille l'application et met à jour le timestamp du dernier déverrouillage.
     *
     * Cette méthode doit être appelée après une authentification PIN ou biométrique réussie.
     */
    suspend fun unlock() {
        isLocked = false
        repository.setLastUnlockNow()
    }

    /**
     * Traite la situation "PIN oublié".
     *
     * Efface l'intégralité de la configuration du verrouillage et verrouille immédiatement
     * l'application. L'appelant doit ensuite rediriger l'utilisateur vers un flux de
     * récupération (réauthentification avec les credentials de l'appareil ou réinitialisation
     * complète des données locales).
     */
    suspend fun forgotPin() {
        repository.clearAll()
        lockNow()
    }

    companion object {
        private const val AUTHENTICATORS = BiometricManager.Authenticators.BIOMETRIC_WEAK
    }
}
