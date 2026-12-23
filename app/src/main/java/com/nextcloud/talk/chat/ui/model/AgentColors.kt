/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.chat.ui.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nextcloud.talk.appearance.AppearancePreferences

/**
 * Couleurs identifiant les agents qui parlent dans une conversation.
 *
 * Les valeurs ci-dessous ne sont que des **défauts** : l'utilisateur peut les remplacer
 * à tout moment depuis `Paramètres → Apparence → Couleurs des agents`, et un agent IA
 * peut proposer un deep link `newtalk://appearance/color?...` pour les changer.
 *
 * La résolution se fait en deux temps : on consulte d'abord les préférences locales
 * (via [AppearancePreferences]) ; si l'agent n'a pas de couleur personnalisée, on
 * retombe sur la table par défaut ci-dessous.
 */
object AgentColors {
    private val Thor = Color(0xFFFFC800)
    private val Jarvis = Color(0xFFE63C3C)
    private val Architecte = Color(0xFF3C82FF)
    private val OtherBot = Color(0xFF9E9E9E)

    private val botActorTypes = setOf("bots", "bot")

    /** Couleurs par défaut, utilisées tant que l'utilisateur n'a rien personnalisé. */
    private val defaultsByActorId = mapOf(
        "thor" to Thor,
        "jarvis" to Jarvis,
        "openclaw" to Jarvis,
        "architecte" to Architecte,
        "architect" to Architecte
    )

    /**
     * Couleur de l'auteur d'un message.
     *
     * @param actorType type d'acteur renvoyé par l'API Talk (`users`, `bots`, …)
     * @param actorId identifiant de l'auteur
     * @param overrides couleurs personnalisées lues depuis les préférences
     * @return la couleur d'accent, ou null pour un message humain
     */
    fun forMessage(
        actorType: String?,
        actorId: String?,
        overrides: Map<String, String> = emptyMap()
    ): Color? {
        val normalizedId = actorId?.lowercase()?.substringBefore('@')?.trim()

        // 1. Couleur choisie par l'utilisateur, prioritaire.
        if (normalizedId != null) {
            overrides[normalizedId]?.let { hex ->
                parseHexColor(hex)?.let { return it }
            }
        }

        // 2. Pas de personnalisation : valeur par défaut.
        if (actorType !in botActorTypes && actorType != null) return null
        return defaultsByActorId[normalizedId] ?: if (actorType in botActorTypes) OtherBot else null
    }

    /** Convertit `#RRGGBB` ou `#AARRGGBB` en [Color], ou null si le format est invalide. */
    fun parseHexColor(value: String): Color? {
        val cleaned = value.trim().removePrefix("#")
        val argb = when (cleaned.length) {
            6 -> "FF$cleaned"
            8 -> cleaned
            else -> return null
        }
        return argb.toLongOrNull(16)?.let { Color(it) }
    }

    /** Représentation hexadécimale `#AARRGGBB` d'une couleur, pour l'écran de réglages. */
    fun toHex(value: Color): String =
        "#%08X".format(value.toArgb())

    /** Couleur par défaut d'un agent, utile pour le bouton « réinitialiser ». */
    fun defaultFor(actorId: String?): Color? =
        actorId?.lowercase()?.substringBefore('@')?.trim()?.let { defaultsByActorId[it] }
}
