/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

/**
 * Mode de verrouillage de l'application.
 *
 * Le mode détermine quelles méthodes d'authentification sont disponibles pour déverrouiller
 * l'interface de New Talk. Il est persisté dans [AppLockRepository].
 */
enum class AppLockMode {
    /** Le verrouillage est désactivé. */
    NONE,

    /** Déverrouillage uniquement par code PIN propre à l'application. */
    PIN,

    /** Déverrouillage par code PIN ou par biométrie (empreinte / visage). */
    PIN_AND_BIOMETRIC,

    ;

    companion object {
        /** Restitue un mode à partir de sa représentation textuelle, [NONE] par défaut. */
        fun fromName(name: String?): AppLockMode =
            entries.find { it.name == name } ?: NONE
    }
}
