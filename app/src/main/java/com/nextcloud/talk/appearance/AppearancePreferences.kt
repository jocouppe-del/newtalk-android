/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.appearance

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Préférences d'apparence, stockées **localement sur l'appareil** (aucun envoi au serveur).
 *
 * Deux familles de réglages :
 *  - la couleur d'accent par agent, clé `agent_color_<actorId>` (valeur hexadécimale ARGB) ;
 *  - le chemin du fond d'écran de conversation, copié dans le stockage privé de l'app.
 *
 * Toutes les valeurs sont modifiables depuis les paramètres de l'application et par un
 * deep link `newtalk://appearance/...` qu'un agent IA peut proposer dans le chat.
 */
class AppearancePreferences(private val context: Context) {

    /** Couleur d'accent d'un agent, ou null s'il n'a pas de valeur personnalisée. */
    fun agentColor(actorId: String): Flow<String?> =
        context.appearanceStore.data.map { prefs ->
            prefs[agentColorKey(actorId)]
        }

    /** Toutes les couleurs personnalisées, indexées par actorId. */
    fun agentColors(): Flow<Map<String, String>> =
        context.appearanceStore.data.map { prefs ->
            prefs.asMap()
                .filterKeys { it.name.startsWith(AGENT_COLOR_PREFIX) }
                .mapKeys { (key, _) -> key.name.removePrefix(AGENT_COLOR_PREFIX) }
                .mapValues { (_, value) -> value as String }
        }

    suspend fun setAgentColor(actorId: String, argbHex: String) {
        context.appearanceStore.edit { it[agentColorKey(actorId)] = normalizeHex(argbHex) }
    }

    suspend fun clearAgentColor(actorId: String) {
        context.appearanceStore.edit { it.remove(agentColorKey(actorId)) }
    }

    suspend fun clearAllAgentColors() {
        context.appearanceStore.edit { prefs ->
            prefs.asMap().keys
                .filter { it.name.startsWith(AGENT_COLOR_PREFIX) }
                .forEach { prefs.remove(it) }
        }
    }

    /** Chemin absolu du fond d'écran, ou null si aucun fond n'est défini. */
    fun wallpaperPath(): Flow<String?> =
        context.appearanceStore.data.map { prefs ->
            prefs[WALLPAPER_PATH]
        }

    suspend fun setWallpaperPath(path: String) {
        context.appearanceStore.edit { it[WALLPAPER_PATH] = path }
    }

    suspend fun clearWallpaper() {
        context.appearanceStore.edit { it.remove(WALLPAPER_PATH) }
    }

    private fun agentColorKey(actorId: String) =
        stringPreferencesKey(AGENT_COLOR_PREFIX + actorId.lowercase().substringBefore('@').trim())

    private fun normalizeHex(value: String): String {
        val cleaned = value.trim().removePrefix("#")
        require(cleaned.length == 6 || cleaned.length == 8) { "Couleur invalide : $value" }
        return "#" + cleaned.uppercase()
    }

    companion object {
        private const val AGENT_COLOR_PREFIX = "agent_color_"
        private val WALLPAPER_PATH = stringPreferencesKey("wallpaper_path")

        private val Context.appearanceStore: DataStore<Preferences> by
            preferencesDataStore(name = "newtalk_appearance")
    }
}

/**
 * Agents connus de l'installation, proposes par defaut dans l'ecran de reglages.
 * L'utilisateur peut en ajouter d'autres : la liste des couleurs personnalisees
 * fait foi au moment du rendu.
 */
object DefaultAgents {
    val all = listOf("thor", "jarvis", "architecte", "veilleur", "mozart", "prof", "chef-cuistot", "vocal")
}
