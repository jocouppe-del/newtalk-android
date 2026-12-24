/*
 * New Talk - Android Client
 *
 * SPDX-FileCopyrightText: 2026 New Talk contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.nextcloud.talk.applock

import android.os.Bundle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nextcloud.talk.R
import com.nextcloud.talk.application.NextcloudTalkApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activité plein écran de déverrouillage de l'application.
 *
 * Affiche un pavé numérique, un indicateur visuel du PIN, une option biométrique si le mode
 * le permet, ainsi qu'un mécanisme de verrouillage exponentiel après 5 tentatives infructueuses.
 * Le bouton "PIN oublié" délègue la réinitialisation au [AppLockManager].
 */
class AppLockActivity : AppCompatActivity() {

    private lateinit var repository: AppLockRepository
    private lateinit var manager: AppLockManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = AppLockRepository(this)
        manager = AppLockManager(this, repository)

        onBackPressedDispatcher.addCallback(this) {
            moveTaskToBack(true)
        }

        setContent {
            AppLockScreen()
        }
    }

    @Composable
    private fun AppLockScreen() {
        val scope = rememberCoroutineScope()
        var pin by rememberSaveable { mutableStateOf("") }
        var failedAttempts by rememberSaveable { mutableStateOf(0) }
        var lockoutUntil by rememberSaveable { mutableStateOf(0L) }
        var errorMessage by remember { mutableStateOf<String?>(null) }
        var biometricPrompted by rememberSaveable { mutableStateOf(false) }
        var showForgotDialog by rememberSaveable { mutableStateOf(false) }

        val mode by repository.mode().collectAsState(initial = AppLockMode.NONE)
        val biometricAvailable = remember { manager.isBiometricAvailable(this@AppLockActivity) }

        val remainingLockout by produceState(initialValue = 0L, key1 = lockoutUntil) {
            while (true) {
                value = (lockoutUntil - System.currentTimeMillis()).coerceAtLeast(0L)
                if (value == 0L) break
                delay(1000)
            }
        }
        val isLockedOut = remainingLockout > 0L

        val biometricPrompt = rememberBiometricPrompt(
            onSuccess = {
                scope.launch(Dispatchers.IO) {
                    manager.unlock()
                    NextcloudTalkApplication.isLocked = false
                    NextcloudTalkApplication.pendingLockCheck = false
                    withContext(Dispatchers.Main) { finish() }
                }
            },
            onError = { code, text ->
                if (code != BiometricPrompt.ERROR_USER_CANCELED && code != BiometricPrompt.ERROR_CANCELED) {
                    errorMessage = text.toString()
                }
            }
        )

        LaunchedEffect(mode, biometricPrompted) {
            if (!biometricPrompted && mode == AppLockMode.PIN_AND_BIOMETRIC && biometricAvailable) {
                biometricPrompted = true
                showBiometricPrompt(biometricPrompt)
            }
        }

        LaunchedEffect(mode) {
            if (mode == AppLockMode.NONE) {
                finish()
            }
        }

        LaunchedEffect(pin) {
            if (isLockedOut || pin.length < MIN_PIN_LENGTH) return@LaunchedEffect
            delay(VERIFY_DEBOUNCE_MS)
            if (pin.length < MIN_PIN_LENGTH) return@LaunchedEffect

            val currentPin = pin
            val ok = withContext(Dispatchers.IO) { repository.verifyPin(currentPin) }

            if (ok) {
                failedAttempts = 0
                lockoutUntil = 0L
                errorMessage = null
                manager.unlock()
                NextcloudTalkApplication.isLocked = false
                NextcloudTalkApplication.pendingLockCheck = false
                finish()
            } else {
                val newAttempts = failedAttempts + 1
                failedAttempts = newAttempts
                pin = ""
                val delayMs = lockoutDelayFor(newAttempts)
                if (delayMs > 0L) {
                    lockoutUntil = System.currentTimeMillis() + delayMs
                    errorMessage = "Trop de tentatives. Réessayez dans ${formatDuration(delayMs)}."
                } else {
                    errorMessage = "Code PIN incorrect"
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
                    title = "Déverrouiller New Talk",
                    subtitle = "Saisissez votre code PIN"
                )

                PinDots(pinLength = pin.length)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    errorMessage?.let {
                        Text(
                            text = it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (isLockedOut) {
                        Text(
                            text = "Réessayez dans ${formatDuration(remainingLockout)}",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                PinPad(
                    enabled = !isLockedOut,
                    showBiometric = mode == AppLockMode.PIN_AND_BIOMETRIC && biometricAvailable,
                    onDigit = { if (pin.length < MAX_PIN_LENGTH) pin += it },
                    onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) },
                    onBiometric = { showBiometricPrompt(biometricPrompt) }
                )

                TextButton(
                    onClick = { showForgotDialog = true },
                    enabled = !isLockedOut
                ) {
                    Text("PIN oublié ?")
                }
            }
        }

        if (showForgotDialog) {
            AlertDialog(
                onDismissRequest = { showForgotDialog = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showForgotDialog = false
                            scope.launch(Dispatchers.IO) {
                                manager.forgotPin()
                                withContext(Dispatchers.Main) { finish() }
                            }
                        }
                    ) {
                        Text("Continuer")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showForgotDialog = false }) {
                        Text(stringResource(R.string.nc_cancel))
                    }
                },
                title = { Text("PIN oublié") },
                text = {
                    Text(
                        "La protection par code PIN va être supprimée. " +
                            "Vous pourrez la reconfigurer pour sécuriser à nouveau l'application."
                    )
                }
            )
        }
    }

    @Composable
    private fun rememberBiometricPrompt(
        onSuccess: () -> Unit,
        onError: (Int, CharSequence) -> Unit
    ): BiometricPrompt {
        val activity = this
        return remember {
            val executor = ContextCompat.getMainExecutor(activity)
            BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        onError(errorCode, errString)
                    }

                    override fun onAuthenticationFailed() {}
                }
            )
        }
    }

    private fun showBiometricPrompt(prompt: BiometricPrompt) {
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Déverrouillage biométrique")
            .setSubtitle("Utilisez votre empreinte ou votre visage")
            .setNegativeButtonText(getString(R.string.nc_cancel))
            .build()

        try {
            val cryptoObject = BiometricCrypto().getCryptoObject()
            prompt.authenticate(promptInfo, cryptoObject)
        } catch (_: Exception) {
            prompt.authenticate(promptInfo)
        }
    }

    private fun lockoutDelayFor(attempts: Int): Long = when {
        attempts < 5 -> 0L
        attempts == 5 -> 30_000L
        attempts == 6 -> 120_000L
        else -> 300_000L
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1_000).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return if (minutes > 0) {
            "$minutes min $seconds s"
        } else {
            "$seconds s"
        }
    }

    companion object {
        private const val MIN_PIN_LENGTH = 6
        private const val MAX_PIN_LENGTH = 12
        private const val VERIFY_DEBOUNCE_MS = 300L
    }
}
