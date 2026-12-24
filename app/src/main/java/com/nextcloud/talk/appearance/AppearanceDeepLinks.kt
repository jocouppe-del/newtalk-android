/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.appearance

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Gère les deep links d'apparence : `newtalk://appearance/...`
 *
 * Ces liens permettent à un agent IA de proposer une modification de l'apparence
 * dans le chat. L'utilisateur tape le lien, l'app applique. Aucune exposition
 * réseau, et c'est toujours l'humain qui valide.
 *
 * Formats acceptés :
 *   newtalk://appearance/color?agent=thor&value=FFC800
 *   newtalk://appearance/reset?agent=thor
 *   newtalk://appearance/reset-all
 *   newtalk://appearance/wallpaper/reset
 */
object AppearanceDeepLinks {

    const val SCHEME = "newtalk"
    const val HOST = "appearance"

    /** Construit le lien qu'un agent peut renvoyer dans un message. */
    fun colorLink(agent: String, argbHex: String): String =
        "$SCHEME://$HOST/color?agent=${Uri.encode(agent)}&value=${Uri.encode(argbHex.removePrefix("#"))}"

    fun resetAgentLink(agent: String): String =
        "$SCHEME://$HOST/reset?agent=${Uri.encode(agent)}"

    fun resetAllLink(): String = "$SCHEME://$HOST/reset-all"

    fun resetWallpaperLink(): String = "$SCHEME://$HOST/wallpaper/reset"

    /**
     * Traite un intent entrant. Renvoie `true` si le lien a été reconnu comme un
     * lien d'apparence (l'appelant peut alors ne pas poursuivre le routage normal).
     */
    fun handle(context: Context, intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        if (data.scheme != SCHEME || data.host != HOST) return false

        val preferences = AppearancePreferences(context)
        val path = data.path.orEmpty()

        CoroutineScope(Dispatchers.IO).launch {
            when {
                path == "/color" -> {
                    val agent = data.getQueryParameter("agent")
                    val value = data.getQueryParameter("value")
                    if (!agent.isNullOrBlank() && !value.isNullOrBlank()) {
                        preferences.setAgentColor(agent, value)
                    }
                }

                path == "/reset" -> {
                    data.getQueryParameter("agent")?.takeIf { it.isNotBlank() }?.let {
                        preferences.clearAgentColor(it)
                    }
                }

                path == "/reset-all" -> preferences.clearAllAgentColors()

                path == "/wallpaper/reset" -> preferences.clearWallpaper()
            }
        }
        return true
    }
}
