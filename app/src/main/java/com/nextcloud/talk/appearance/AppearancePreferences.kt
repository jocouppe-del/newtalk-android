/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.appearance

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream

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

    /**
     * Enregistre le chemin d'un fond d'écran. L'appelant est responsable du fichier ; pour
     * importer une image choisie par l'utilisateur, préférer [setWallpaperFromUri].
     */
    suspend fun setWallpaperPath(path: String) {
        context.appearanceStore.edit { it[WALLPAPER_PATH] = path }
    }

    /**
     * Copie l'image désignée par [uri] dans le stockage privé de l'app et enregistre son chemin.
     *
     * L'URI provient de `ActivityResultContracts.PickVisualMedia`, qui donne un accès en lecture
     * ponctuel : aucune permission de stockage n'est nécessaire. L'ancien fond d'écran est
     * supprimé une fois le nouveau écrit.
     *
     * @return le chemin absolu du fichier copié, sous [wallpaperDirectory].
     * @throws IllegalArgumentException si [uri] ne désigne pas une image de moins de [MAX_WALLPAPER_BYTES].
     * @throws IOException si la lecture de [uri] ou l'écriture du fichier échoue.
     */
    suspend fun setWallpaperFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        val directory = wallpaperDirectory()
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Impossible de créer ${directory.path}")
        }
        cleanTemporaryFiles(directory)
        val extension = extensionFor(uri)
        val target = File(directory, "$WALLPAPER_FILE_NAME.$extension")
        val previousPath = wallpaperPath().first()

        copyUriToFile(uri, target)
        try {
            setWallpaperPath(target.absolutePath)
        } catch (e: IOException) {
            target.delete()
            throw e
        }
        if (previousPath != null && previousPath != target.absolutePath) {
            deleteWallpaperFile(previousPath)
        }
        target.absolutePath
    }

    /**
     * Efface le fond d'écran : la préférence **et** le fichier sur disque.
     * Ne supprime que les fichiers situés dans [wallpaperDirectory], pour ne jamais toucher ailleurs.
     */
    suspend fun clearWallpaper() = withContext(Dispatchers.IO) {
        val previousPath = wallpaperPath().first()
        context.appearanceStore.edit { it.remove(WALLPAPER_PATH) }
        previousPath?.let { deleteWallpaperFile(it) }
        Unit
    }

    private fun wallpaperDirectory() = File(context.filesDir, WALLPAPER_DIRECTORY)

    private fun deleteWallpaperFile(path: String) {
        val file = File(path)
        val directory = wallpaperDirectory()
        val inWallpaperDirectory = file.canonicalPath.run {
            startsWith(directory.canonicalPath + File.separator)
        }
        if (!inWallpaperDirectory) {
            Log.w(TAG, "Fond d'écran hors du répertoire dédié, non supprimé : $path")
            return
        }
        if (file.exists() && !file.delete()) {
            Log.w(TAG, "Impossible de supprimer l'ancien fond d'écran : $path")
        }
    }

    /**
     * Détermine l'extension à partir du type MIME déclaré par [uri].
     * Rejette tout ce qui n'est pas une image ; retombe sur l'extension du chemin si le type est inconnu.
     */
    private fun extensionFor(uri: Uri): String {
        val mimeType = context.contentResolver.getType(uri)
        if (mimeType != null) {
            return WALLPAPER_EXTENSIONS[mimeType]
                ?: throw IllegalArgumentException("Format non pris en charge : $mimeType")
        }
        val fromPath = uri.lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it in WALLPAPER_EXTENSIONS.values }
        return fromPath ?: throw IllegalArgumentException("Format non pris en charge : type inconnu")
    }

    /**
     * Copie [uri] vers [target] en refusant un contenu de plus de [MAX_WALLPAPER_BYTES].
     * En cas d'erreur, le fichier partiellement écrit est supprimé.
     */
    private fun copyUriToFile(uri: Uri, target: File) {
        val temporary = File(target.parentFile, "$WALLPAPER_FILE_NAME.tmp")
        try {
            val written = context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Flux illisible : $uri" }
                writeLimited(input, temporary)
            }
            if (!temporary.renameTo(target)) {
                throw IOException("Impossible de déplacer le fond d'écran vers ${target.path}")
            }
            Log.d(TAG, "Fond d'écran enregistré ($written octets) dans ${target.path}")
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    /** @return le nombre d'octets écrits. */
    private fun writeLimited(input: InputStream, file: File): Long {
        var total = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        file.outputStream().use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > MAX_WALLPAPER_BYTES) {
                    throw IllegalArgumentException(
                        "Image trop volumineuse (maximum ${MAX_WALLPAPER_BYTES / (1024 * 1024)} Mo)",
                    )
                }
                output.write(buffer, 0, read)
            }
            output.flush()
        }
        if (total == 0L) throw IllegalArgumentException("Image vide : ${file.name}")
        return total
    }

    /** Supprime les fichiers temporaires laissés par une copie interrompue. */
    private fun cleanTemporaryFiles(directory: File) {
        directory.listFiles { file -> file.name.startsWith("$WALLPAPER_FILE_NAME.tmp") }
            ?.forEach { it.delete() }
    }

    private fun agentColorKey(actorId: String) =
        stringPreferencesKey(AGENT_COLOR_PREFIX + actorId.lowercase().substringBefore('@').trim())

    private fun normalizeHex(value: String): String {
        val cleaned = value.trim().removePrefix("#")
        require(cleaned.length == 6 || cleaned.length == 8) { "Couleur invalide : $value" }
        return "#" + cleaned.uppercase()
    }

    companion object {
        private const val TAG = "AppearancePreferences"
        private const val AGENT_COLOR_PREFIX = "agent_color_"
        private const val WALLPAPER_DIRECTORY = "wallpaper"
        private const val WALLPAPER_FILE_NAME = "wallpaper"
        private const val MAX_WALLPAPER_BYTES = 8L * 1024 * 1024

        /** Types MIME acceptés pour un fond d'écran, avec l'extension de fichier correspondante. */
        private val WALLPAPER_EXTENSIONS = mapOf(
            "image/jpeg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "image/heic" to "heic",
            "image/heif" to "heif",
            "image/avif" to "avif",
        )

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
