/*
 * Nextcloud Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.chat.ui.model

import androidx.compose.ui.graphics.Color

/**
 * Colors identifying the agents posting into a conversation, matched on the actor id the chat API reports for
 * the author of a message. Any other bot gets [OtherBot].
 */
object AgentColors {
    private val Thor = Color(0xFFFFC800)
    private val Jarvis = Color(0xFFE63C3C)
    private val Architecte = Color(0xFF3C82FF)
    private val OtherBot = Color(0xFF9E9E9E)

    private val botActorTypes = setOf("bots", "bot")

    private val byActorId = mapOf(
        "thor" to Thor,
        "jarvis" to Jarvis,
        "openclaw" to Jarvis,
        "architecte" to Architecte,
        "architect" to Architecte
    )

    /**
     * The accent color of the author of a message, or null when the author is not a bot - human messages keep the
     * colors of the server theme.
     */
    fun forMessage(actorType: String?, actorId: String?): Color? {
        if (actorType !in botActorTypes && actorType != null) return null
        val normalizedId = actorId?.lowercase()?.substringBefore('@')?.trim()
        return byActorId[normalizedId] ?: if (actorType in botActorTypes) OtherBot else null
    }
}
