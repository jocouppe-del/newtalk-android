/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.appearance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.launch

/**
 * Écran `Apparence → Fond d'écran`.
 *
 * Propose les fonds fournis avec l'application, permet d'en choisir un, de
 * prendre une image de sa galerie, et de tout retirer. Le fond choisi est
 * stocké sur l'appareil (aucun envoi au serveur) et dessiné avec un recadrage
 * centré, donc il tient en portrait comme en paysage.
 */
@Composable
fun WallpaperScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = remember(context) { AppearancePreferences(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var importing by remember { mutableStateOf(false) }

    // Sélecteur système : l'image choisie est copiée dans les fichiers privés de l'app.
    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                try {
                    preferences.setWallpaperFromUri(uri)
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar(
                        "Impossible d'utiliser cette image : ${e.message ?: "format non pris en charge"}"
                    )
                } finally {
                    importing = false
                }
            }
        }
    }

    val currentPath by preferences.wallpaperPath().collectAsState(initial = null)
    val currentBuiltIn = remember(currentPath) { BuiltInWallpaper.fromKey(currentPath) }
    val currentFile = remember(currentPath) {
        currentPath?.takeIf { it.startsWith("/") }?.let { File(it) }?.takeIf { it.exists() }
    }

    Box(modifier.fillMaxSize()) {
    LazyColumn(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Fond d'écran", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Le fond reste sur cet appareil. Rien n'est envoyé au serveur.",
                style = MaterialTheme.typography.bodySmall
            )
        }

        item {
            Text("Fond actuel", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            WallpaperPreview(currentBuiltIn = currentBuiltIn, currentFile = currentFile)
        }

        item {
            Text("Fonds New Talk", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(BuiltInWallpaper.entries.toList(), key = { it.key }) { wallpaper ->
                    BuiltInThumb(
                        wallpaper = wallpaper,
                        selected = currentBuiltIn == wallpaper,
                        onClick = {
                            scope.launch { preferences.setWallpaperPath(wallpaper.key) }
                        }
                    )
                }
            }
        }

        item {
            Text("Vos images", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Choisissez n'importe quelle photo de votre galerie (JPEG, PNG, WebP, HEIC, AVIF ; 8 Mo max).",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = !importing,
                    onClick = {
                        pickImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Text(if (importing) "Import en cours…" else "Choisir une image")
                }
                if (currentPath != null) {
                    TextButton(onClick = { scope.launch { preferences.clearWallpaper() } }) {
                        Text("Retirer le fond")
                    }
                }
            }
        }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
    )
    }
}

@Composable
private fun WallpaperPreview(currentBuiltIn: BuiltInWallpaper?, currentFile: File?) {
    Card(Modifier.fillMaxWidth()) {
        when {
            currentBuiltIn != null -> androidx.compose.foundation.Image(
                painter = painterResource(currentBuiltIn.resId),
                contentDescription = currentBuiltIn.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
            )

            currentFile != null -> coil.compose.AsyncImage(
                model = currentFile,
                contentDescription = "Fond d'écran choisi",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
            )

            else -> Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Aucun fond — thème de l'application",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun BuiltInThumb(
    wallpaper: BuiltInWallpaper,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        colors = CardDefaults.cardColors(),
        modifier = Modifier
            .fillMaxWidth(0.32f)
            .clickable(onClick = onClick)
    ) {
        Column {
            androidx.compose.foundation.Image(
                painter = painterResource(wallpaper.resId),
                contentDescription = wallpaper.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .aspectRatio(0.75f)
            )
            Text(
                wallpaper.label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(6.dp)
            )
        }
    }
}
