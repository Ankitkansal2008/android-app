package com.studysetu.app.ui.screens.security

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.security.AppLockHelper
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.theme.blueprintBackground

@Composable
fun AppLockScreen(
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val feedback = LocalStudyFeedback.current
    val canBiometric = remember(context, biometricEnabled) {
        biometricEnabled && activity != null && AppLockHelper.canUseBiometric(context)
    }

    var pin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(canBiometric) {
        if (canBiometric && activity != null) {
            AppLockHelper.showBiometricPrompt(
                activity = activity,
                onSuccess = {
                    feedback.playSuccess()
                    onUnlocked()
                },
                onError = { msg -> errorMessage = msg }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .blueprintBackground()
            .imePadding()
            .padding(StudySpacing.lg),
        contentAlignment = Alignment.Center
    ) {
        StudyCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "App locked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "STUDYSETU LOCKED",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Enter your PIN${if (canBiometric) " or use biometric" else ""} to unlock your planner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(StudySpacing.sm))

                OutlinedTextField(
                    value = pin,
                    onValueChange = { raw ->
                        pin = raw.filter { it.isDigit() }.take(AppLockHelper.MAX_PIN_LENGTH)
                        errorMessage = null
                    },
                    label = { Text("PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudyTheme.semanticColors.danger
                    )
                }

                Spacer(Modifier.height(StudySpacing.sm))

                Button(
                    onClick = {
                        if (onVerifyPin(pin)) {
                            feedback.playSuccess()
                            onUnlocked()
                        } else {
                            feedback.playError()
                            errorMessage = "Incorrect PIN. Try again."
                            pin = ""
                        }
                    },
                    enabled = pin.length >= AppLockHelper.MIN_PIN_LENGTH,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Unlock")
                }

                if (canBiometric && activity != null) {
                    OutlinedButton(
                        onClick = {
                            AppLockHelper.showBiometricPrompt(
                                activity = activity,
                                onSuccess = {
                                    feedback.playSuccess()
                                    onUnlocked()
                                },
                                onError = { msg -> errorMessage = msg }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Use biometric")
                    }
                }
            }
        }
    }
}

private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
