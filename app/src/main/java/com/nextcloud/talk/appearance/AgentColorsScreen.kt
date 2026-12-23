/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.appearance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nextcloud.talk.chat.ui.model.AgentColors
import kotlinx.coroutines.launch

/**
 * Écran `Apparence → Couleurs des agents`.
 *
 * Liste les agents détectés dans les conversations, affiche leur couleur actuelle
 * (personnalisée ou par défaut) et permet de la remplacer ou de la réinitialiser.
 *
 * Aucune valeur n'est imposée : vider le champ et appuyer sur « Réinitialiser »
 * rend la main aux valeurs par défaut de [AgentColors].
 */
@Composable
fun AgentColorsScreen(
    agents: List<String>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = remember(context) { AppearancePreferences(context) }
    val scope = rememberCoroutineScope()

    val overrides by preferences.agentColors().collectAsState(initial = emptyMap())
    var editing by remember { mutableStateOf<String?>(null) }

    LazyColumn(modifier = modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Couleurs des agents", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "Ces couleurs restent sur cet appareil. Rien n'est envoyé au serveur.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
        }

        items(agents, key = { it }) { agent ->
            val customHex = overrides[agent]
            val color = AgentColors.forMessage("bots", agent, overrides)
                ?: AgentColors.defaultFor(agent)
                ?: Color.Gray

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .background(color, CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(agent, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when {
                                    customHex != null -> "Personnalisée : $customHex"
                                    else -> "Par défaut"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = { editing = if (editing == agent) null else agent }) {
                            Text("Changer")
                        }
                        if (customHex != null) {
                            TextButton(onClick = {
                                scope.launch { preferences.clearAgentColor(agent) }
                            }) {
                                Text("Réinitialiser")
                            }
                        }
                    }

                    if (editing == agent) {
                        Spacer(Modifier.height(8.dp))
                        ColorEntry(
                            initial = customHex ?: AgentColors.toHex(color),
                            onValidate = { hex ->
                                AgentColors.parseHexColor(hex)?.let {
                                    scope.launch {
                                        preferences.setAgentColor(agent, hex)
                                        editing = null
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { scope.launch { preferences.clearAllAgentColors() } }) {
                Text("Tout réinitialiser")
            }
        }
    }
}

/** Saisie d'une couleur hexadécimale avec validation visuelle. */
@Composable
private fun ColorEntry(initial: String, onValidate: (String) -> Unit) {
    var value by remember(initial) { mutableStateOf(initial.removePrefix("#")) }
    val parsed = AgentColors.parseHexColor(value)

    Column {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it.filter { c -> c.isLetterOrDigit() }.take(8) },
            singleLine = true,
            isError = parsed == null,
            label = { Text("Couleur hexadécimale") },
            supportingText = {
                Text(if (parsed == null) "Format attendu : RRGGBB ou AARRGGBB" else "Aperçu à droite")
            },
            trailingIcon = {
                Box(
                    Modifier
                        .size(24.dp)
                        .background(parsed ?: Color.Transparent, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
            },
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Done)
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { if (parsed != null) onValidate(value) },
            enabled = parsed != null
        ) {
            Text("Appliquer")
        }
    }
}

/**
 * Boite de dialogue contenant l'ecran de personnalisation des couleurs.
 * Toute la logique d'affichage et de stockage reste dans [AgentColorsScreen].
 */
@Composable
fun AgentColorsDialog(onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxSize(0.95f)
        ) {
            AgentColorsScreen(
                agents = DefaultAgents.all,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
