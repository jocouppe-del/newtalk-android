/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nextcloud.talk.application.NextcloudTalkApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activité de configuration initiale du code PIN.
 *
 * Le flux se déroule en trois étapes :
 * 1. saisie d'un code PIN d'au moins 6 chiffres et qui n'est pas une suite évidente ;
 * 2. confirmation du même code PIN ;
 * 3. choix du mode : PIN seul ou PIN + biométrie (si l'appareil le permet).
 */
class PinSetupActivity : AppCompatActivity() {

    private lateinit var repository: AppLockRepository
    private lateinit var manager: AppLockManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = AppLockRepository(this)
        manager = AppLockManager(this, repository)

        setContent {
            PinSetupScreen()
        }
    }

    @Composable
    private fun PinSetupScreen() {
        val scope = rememberCoroutineScope()
        var step by rememberSaveable { mutableStateOf(SetupStep.ENTER) }
        var pin by rememberSaveable { mutableStateOf("") }
        var firstPin by rememberSaveable { mutableStateOf("") }
        var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
        var selectedMode by rememberSaveable { mutableStateOf(AppLockMode.PIN) }
        val biometricAvailable = remember { manager.isBiometricAvailable(this@PinSetupActivity) }

        BackHandler {
            when (step) {
                SetupStep.CONFIRM -> {
                    pin = ""
                    errorMessage = null
                    step = SetupStep.ENTER
                }

                SetupStep.MODE -> {
                    pin = ""
                    errorMessage = null
                    step = SetupStep.CONFIRM
                }

                else -> finish()
            }
        }

        LaunchedEffect(pin, step) {
            if (step == SetupStep.ENTER && pin.length >= MIN_PIN_LENGTH) {
                delay(VERIFY_DEBOUNCE_MS)
                if (step != SetupStep.ENTER || pin.length < MIN_PIN_LENGTH) return@LaunchedEffect

                when {
                    pin.length < MIN_PIN_LENGTH -> {
                        errorMessage = "Le code PIN doit contenir au moins 6 chiffres"
                        pin = ""
                    }

                    isWeakPin(pin) -> {
                        errorMessage = "Ce code PIN est trop simple"
                        pin = ""
                    }

                    else -> {
                        firstPin = pin
                        pin = ""
                        errorMessage = null
                        step = SetupStep.CONFIRM
                    }
                }
            } else if (step == SetupStep.CONFIRM && pin.length == firstPin.length && firstPin.isNotEmpty()) {
                delay(VERIFY_DEBOUNCE_MS)
                if (step != SetupStep.CONFIRM) return@LaunchedEffect

                if (pin == firstPin) {
                    errorMessage = null
                    step = SetupStep.MODE
                } else {
                    errorMessage = "Les codes ne correspondent pas"
                    pin = ""
                    step = SetupStep.ENTER
                }
            }
        }

        fun completeSetup() {
            scope.launch(Dispatchers.IO) {
                try {
                    repository.setupPin(firstPin, selectedMode == AppLockMode.PIN_AND_BIOMETRIC)
                    repository.setMode(selectedMode)
                    manager.unlock()
                    NextcloudTalkApplication.isLocked = false
                    NextcloudTalkApplication.pendingLockCheck = false
                    withContext(Dispatchers.Main) {
                        setResult(RESULT_OK)
                        finish()
                    }
                } catch (e: BiometricKeyInvalidatedException) {
                    repository.setupPin(firstPin, false)
                    repository.setMode(AppLockMode.PIN)
                    manager.unlock()
                    NextcloudTalkApplication.isLocked = false
                    NextcloudTalkApplication.pendingLockCheck = false
                    withContext(Dispatchers.Main) {
                        setResult(RESULT_OK)
                        finish()
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                LockHeader(
                    title = when (step) {
                        SetupStep.ENTER -> "Choisissez un code PIN"
                        SetupStep.CONFIRM -> "Confirmez le code PIN"
                        SetupStep.MODE -> "Méthode de déverrouillage"
                    },
                    subtitle = when (step) {
                        SetupStep.ENTER -> "6 chiffres minimum, pas de suite évidente"
                        SetupStep.CONFIRM -> "Saisissez à nouveau le même code"
                        SetupStep.MODE -> "Choisissez comment déverrouiller l'application"
                    }
                )

                if (step != SetupStep.MODE) {
                    PinDots(pinLength = pin.length)

                    errorMessage?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    PinPad(
                        enabled = true,
                        onDigit = { if (pin.length < MAX_PIN_LENGTH) pin += it },
                        onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) }
                    )
                } else {
                    ModeSelection(
                        selectedMode = selectedMode,
                        biometricAvailable = biometricAvailable,
                        onModeSelected = { selectedMode = it },
                        onConfirm = { completeSetup() }
                    )
                }
            }
        }
    }

    @Composable
    private fun ModeSelection(
        selectedMode: AppLockMode,
        biometricAvailable: Boolean,
        onModeSelected: (AppLockMode) -> Unit,
        onConfirm: () -> Unit
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ModeCard(
                selected = selectedMode == AppLockMode.PIN,
                title = "Code PIN uniquement",
                subtitle = "Déverrouiller avec le code PIN à chaque ouverture",
                onClick = { onModeSelected(AppLockMode.PIN) }
            )

            if (biometricAvailable) {
                ModeCard(
                    selected = selectedMode == AppLockMode.PIN_AND_BIOMETRIC,
                    title = "Code PIN + biométrie",
                    subtitle = "Déverrouiller avec le code PIN ou l'empreinte / le visage",
                    onClick = { onModeSelected(AppLockMode.PIN_AND_BIOMETRIC) }
                )
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Activer le verrou")
            }
        }
    }

    @Composable
    private fun ModeCard(
        selected: Boolean,
        title: String,
        subtitle: String,
        onClick: () -> Unit
    ) {
        val containerColor = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
        val contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
        val subtitleColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

        OutlinedCard(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.outlinedCardColors(containerColor = containerColor),
            border = if (selected) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                CardDefaults.outlinedCardBorder()
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor
                )
            }
        }
    }

    private enum class SetupStep {
        ENTER,
        CONFIRM,
        MODE
    }

    companion object {
        private const val MIN_PIN_LENGTH = 6
        private const val MAX_PIN_LENGTH = 12
        private const val VERIFY_DEBOUNCE_MS = 300L

        private fun isWeakPin(pin: String): Boolean {
            if (pin.length < MIN_PIN_LENGTH) return true
            if (pin.toSet().size == 1) return true
            if (pin == "123456" || pin == "000000") return true

            val ascending = (0 until pin.length - 1).all { index ->
                pin[index + 1].code == pin[index].code + 1
            }
            val descending = (0 until pin.length - 1).all { index ->
                pin[index + 1].code == pin[index].code - 1
            }
            return ascending || descending
        }
    }
}
