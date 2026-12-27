package com.studysetu.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.preferences.ThemeMode
import com.studysetu.app.settings.ApiKeySource
import com.studysetu.app.settings.ApiKeyTestResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.theme.StudyTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val semantic = StudyTheme.semanticColors

    var keyInput by remember { mutableStateOf(state.savedApiKey) }
    var initialized by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(state.savedApiKey) {
        if (!initialized) {
            keyInput = state.savedApiKey
            initialized = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = "Settings",
                subtitle = "Appearance, Gemini API key & preferences",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                StudyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Appearance",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Follow device theme or pick Light / Dark mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = state.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size
                                ),
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }

            item {
                StudyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isAnyKeyConfigured) Icons.Rounded.Key else Icons.Rounded.KeyOff,
                            contentDescription = null,
                            tint = if (state.isAnyKeyConfigured) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                semantic.warning
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gemini AI",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Used for timetable import, study plans, quizzes, flashcards & doubt chat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val (badgeText, badgeBg, badgeFg) = when {
                        state.keySource == ApiKeySource.SAVED -> Triple(
                            "Using saved key",
                            semantic.goodContainer,
                            semantic.good
                        )
                        state.aiTarget is com.studysetu.app.settings.AiTarget.Proxy -> Triple(
                            "Using free AI proxy (25/day)",
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        state.keySource == ApiKeySource.BUILD_CONFIG -> Triple(
                            "Using built-in key",
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        else -> Triple(
                            "No API key set",
                            semantic.warningContainer,
                            semantic.warning
                        )
                    }
                    StudyBadge(
                        text = badgeText,
                        containerColor = badgeBg,
                        contentColor = badgeFg
                    )

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = {
                            keyInput = it
                            if (state.testResult != null) viewModel.clearTestResult()
                        },
                        label = { Text("Gemini API key") },
                        placeholder = { Text("Paste your key here") },
                        singleLine = true,
                        visualTransformation = if (showKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        trailingIcon = {
                            IconButton(onClick = { showKey = !showKey }) {
                                Icon(
                                    imageVector = if (showKey) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = if (showKey) "Hide key" else "Show key"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = "Get a free key from Google AI Studio (aistudio.google.com/apikey). Your key stays stored only on this device and is never logged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    TextButton(
                        onClick = {
                            try {
                                uriHandler.openUri(GeminiApiKeyHelper.AI_STUDIO_KEY_URL)
                            } catch (_: Exception) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Open aistudio.google.com/apikey in your browser")
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        Text("Open Google AI Studio")
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val trimmed = keyInput.trim()
                                keyInput = trimmed
                                viewModel.saveApiKey(trimmed)
                                scope.launch {
                                    val msg = if (trimmed.isNotEmpty()) {
                                        "API key saved locally"
                                    } else {
                                        "Saved key cleared"
                                    }
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save key")
                        }

                        FilledTonalButton(
                            onClick = { viewModel.testApiKey(context, keyInput) },
                            enabled = !state.isTestingKey,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isTestingKey) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Testing…")
                            } else {
                                Text("Test key")
                            }
                        }
                    }

                    if (state.hasSavedKey) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                keyInput = ""
                                viewModel.clearSavedApiKey()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Saved key cleared")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Clear saved key")
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "If left empty, StudySetu falls back to the built-in key when included in the build.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            state.testResult?.let { result ->
                item {
                    val (title, detail, bg, fg, icon) = when (result) {
                        ApiKeyTestResult.Valid -> TestBannerStyle(
                            title = "Key works",
                            detail = "Gemini accepted this API key.",
                            bg = semantic.goodContainer,
                            fg = semantic.good,
                            icon = Icons.Rounded.CheckCircle
                        )
                        is ApiKeyTestResult.InvalidKey -> TestBannerStyle(
                            title = if (result.message == GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE) {
                                GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE
                            } else {
                                "Invalid key"
                            },
                            detail = if (result.message == GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE) {
                                "Paste a valid Gemini API key from Google AI Studio and try again."
                            } else {
                                "Gemini rejected this key. Double-check it in Google AI Studio."
                            },
                            bg = semantic.dangerContainer,
                            fg = semantic.danger,
                            icon = Icons.Rounded.ErrorOutline
                        )
                        ApiKeyTestResult.NoInternet -> TestBannerStyle(
                            title = "No internet connection",
                            detail = "Connect to the internet to test your Gemini API key.",
                            bg = semantic.warningContainer,
                            fg = semantic.warning,
                            icon = Icons.Rounded.CloudOff
                        )
                        is ApiKeyTestResult.Error -> TestBannerStyle(
                            title = "Could not verify key",
                            detail = result.message,
                            bg = semantic.warningContainer,
                            fg = semantic.warning,
                            icon = Icons.Rounded.ErrorOutline
                        )
                    }

                    StudyCard(
                        containerColor = bg.copy(alpha = 0.72f),
                        borderColor = fg.copy(alpha = 0.35f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = fg
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TestBannerStyle(
    val title: String,
    val detail: String,
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
