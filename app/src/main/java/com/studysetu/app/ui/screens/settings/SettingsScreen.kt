package com.studysetu.app.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.R
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.data.preferences.ThemeMode
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.security.AppLockHelper
import com.studysetu.app.settings.ApiKeySource
import com.studysetu.app.settings.ApiKeyTestResult
import com.studysetu.app.settings.GeminiApiKeyHelper
import com.studysetu.app.sync.LastWriteWinsMerger
import com.studysetu.app.sync.SyncState
import com.studysetu.app.sync.SyncStatus
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.screens.info.shareStudySetuApp
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.updates.AppUpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenWhatsNew: () -> Unit = {},
    onOpenHelpFaq: () -> Unit = {},
    showDebugControls: Boolean = com.studysetu.app.BuildConfig.DEBUG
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

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.setBackupBusy(true)
        scope.launch {
            try {
                val json = viewModel.buildBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open selected file for writing.")
                }
                viewModel.recordBackupCompleted()
                viewModel.reportBackupMessage(context.getString(R.string.settings_backup_export_success))
            } catch (e: Exception) {
                viewModel.reportBackupError(
                    context.getString(
                        R.string.settings_backup_export_failed,
                        e.message ?: "could not write file"
                    )
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        viewModel.setBackupBusy(true)
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("Could not read selected file.")
                }
                viewModel.validateAndStageRestore(raw)
            } catch (e: Exception) {
                viewModel.reportBackupError(
                    context.getString(
                        R.string.settings_backup_read_failed,
                        e.message ?: "unknown error"
                    )
                )
            }
        }
    }

    LaunchedEffect(state.savedApiKey) {
        if (!initialized) {
            keyInput = state.savedApiKey
            initialized = true
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier = Modifier.blueprintBackground().imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                StudyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_appearance_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_appearance_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            val modeLabel = when (mode) {
                                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                            }
                            SegmentedButton(
                                selected = state.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size
                                ),
                                label = { Text(modeLabel, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            item {
                val feedback = LocalStudyFeedback.current
                StudyCard {
                    Text(
                        text = stringResource(R.string.settings_sound_haptics_title).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_sound_effects),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.settings_sound_effects_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.soundEffectsEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setSoundEffectsEnabled(enabled)
                                if (enabled) feedback.playSuccess()
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_haptics),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.settings_haptics_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.hapticsEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setHapticsEnabled(enabled)
                                if (enabled) feedback.playTap()
                            }
                        )
                    }
                }
            }

            item {
                val feedback = LocalStudyFeedback.current
                StudyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_language_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_language_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppLanguage.entries.forEachIndexed { index, language ->
                            SegmentedButton(
                                selected = state.appLanguage == language,
                                onClick = {
                                    feedback.playTap()
                                    viewModel.setAppLanguage(language)
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AppLanguage.entries.size
                                ),
                                label = { Text(language.label) }
                            )
                        }
                    }
                }
            }


            item {
                BackupRestoreCard(
                    backupState = state.backupState,
                    showDebugControls = showDebugControls,
                    onExport = {
                        viewModel.clearBackupMessages()
                        val defaultName = "studysetu-backup-${LocalDate.now()}.json"
                        exportLauncher.launch(defaultName)
                    },
                    onImport = {
                        viewModel.clearBackupMessages()
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onSimulateBackupOverdue = {
                        viewModel.simulateBackupOverdue14Days()
                        val msg = context.getString(R.string.settings_debug_simulate_backup_done)
                        viewModel.reportBackupMessage(msg)
                        scope.launch {
                            snackbarHostState.showSnackbar(msg)
                        }
                    }
                )
            }

            item {
                CloudSyncCard(
                    syncState = state.syncState,
                    onSignIn = viewModel::signIn,
                    onSignUp = viewModel::signUp,
                    onSignOut = viewModel::signOut,
                    onSyncNow = viewModel::syncNow,
                    onDeleteAccount = viewModel::deleteCloudAccount,
                    onClearMessages = viewModel::clearSyncAuthMessages
                )
            }

            item {
                StudyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                text = stringResource(R.string.settings_ai_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_ai_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    val (badgeText, badgeBg, badgeFg) = when {
                        state.keySource == ApiKeySource.SAVED -> Triple(
                            stringResource(R.string.ai_badge_saved),
                            semantic.goodContainer,
                            semantic.good
                        )
                        state.aiTarget is com.studysetu.app.settings.AiTarget.Proxy -> Triple(
                            stringResource(R.string.ai_badge_proxy),
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        state.keySource == ApiKeySource.BUILD_CONFIG -> Triple(
                            stringResource(R.string.ai_badge_builtin),
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        else -> Triple(
                            stringResource(R.string.ai_badge_none),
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
                        label = { Text(stringResource(R.string.ai_key_label)) },
                        placeholder = { Text("AIza…") },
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
                                    contentDescription = if (showKey) {
                                        stringResource(R.string.cd_hide_key)
                                    } else {
                                        stringResource(R.string.cd_show_key)
                                    }
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.ai_key_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    TextButton(
                        onClick = {
                            try {
                                uriHandler.openUri(GeminiApiKeyHelper.AI_STUDIO_KEY_URL)
                            } catch (_: Exception) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.ai_open_studio_fallback)
                                    )
                                }
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        Text(stringResource(R.string.ai_open_studio))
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
                                        context.getString(R.string.ai_key_saved_msg)
                                    } else {
                                        context.getString(R.string.ai_key_cleared_msg)
                                    }
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.ai_save_key))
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
                                Text(stringResource(R.string.ai_testing))
                            } else {
                                Text(stringResource(R.string.ai_test_key))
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
                                    snackbarHostState.showSnackbar(context.getString(R.string.ai_key_cleared_msg))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.ai_clear_key))
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.ai_fallback_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            state.testResult?.let { result ->
                item {
                    val (title, detail, bg, fg, icon) = when (result) {
                        ApiKeyTestResult.Valid -> TestBannerStyle(
                            title = stringResource(R.string.ai_test_valid_title),
                            detail = stringResource(R.string.ai_test_valid_detail),
                            bg = semantic.goodContainer,
                            fg = semantic.good,
                            icon = Icons.Rounded.CheckCircle
                        )
                        is ApiKeyTestResult.InvalidKey -> TestBannerStyle(
                            title = if (result.message == GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE) {
                                GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE
                            } else {
                                stringResource(R.string.ai_test_invalid_title)
                            },
                            detail = if (result.message == GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE) {
                                stringResource(R.string.ai_test_invalid_missing_detail)
                            } else {
                                stringResource(R.string.ai_test_invalid_rejected_detail)
                            },
                            bg = semantic.dangerContainer,
                            fg = semantic.danger,
                            icon = Icons.Rounded.ErrorOutline
                        )
                        ApiKeyTestResult.NoInternet -> TestBannerStyle(
                            title = stringResource(R.string.ai_test_no_internet_title),
                            detail = stringResource(R.string.ai_test_no_internet_detail),
                            bg = semantic.warningContainer,
                            fg = semantic.warning,
                            icon = Icons.Rounded.CloudOff
                        )
                        is ApiKeyTestResult.Error -> TestBannerStyle(
                            title = stringResource(R.string.ai_test_error_title),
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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

            item {
                AppLockCard(
                    enabled = state.appLockEnabled,
                    biometricEnabled = state.appLockBiometricEnabled,
                    onSavePin = { pin ->
                        viewModel.setAppLockPin(pin)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.settings_app_lock_saved)
                            )
                        }
                    },
                    onDisableLock = {
                        viewModel.disableAppLock()
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.settings_app_lock_disabled)
                            )
                        }
                    },
                    onBiometricToggle = viewModel::setAppLockBiometricEnabled
                )
            }

            item {
                val feedback = LocalStudyFeedback.current
                SupportAndInfoCard(
                    onReportBug = {
                        feedback.playTap()
                        try {
                            uriHandler.openUri(AppUpdateChecker.GITHUB_ISSUES_NEW_URL)
                        } catch (_: Exception) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Open github.com/Ankitkansal2008/android-app/issues")
                            }
                        }
                    },
                    onRateApp = {
                        feedback.playTap()
                        try {
                            uriHandler.openUri(AppUpdateChecker.GITHUB_REPO_URL)
                        } catch (_: Exception) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Open github.com/Ankitkansal2008/android-app")
                            }
                        }
                    },
                    onShareApp = {
                        feedback.playTap()
                        shareStudySetuApp(context, context.getString(R.string.share_app_text))
                    },
                    onOpenWhatsNew = {
                        feedback.playTap()
                        onOpenWhatsNew()
                    },
                    onOpenHelpFaq = {
                        feedback.playTap()
                        onOpenHelpFaq()
                    },
                    onOpenPrivacy = {
                        feedback.playTap()
                        onOpenPrivacy()
                    },
                    onOpenTerms = {
                        feedback.playTap()
                        onOpenTerms()
                    },
                    onOpenAbout = {
                        feedback.playTap()
                        onOpenAbout()
                    }
                )
            }
        }
    }

    state.backupState.pendingRestore?.let { pending ->
        val summary = pending.summary
        val dateText = remember(summary.exportedAtMillis) {
            if (summary.exportedAtMillis > 0L) {
                Instant.ofEpochMilli(summary.exportedAtMillis)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDateTime()
                    .format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH))
            } else {
                "Unknown date"
            }
        }
        AlertDialog(
            onDismissRequest = viewModel::cancelPendingRestore,
            title = { Text(stringResource(R.string.settings_restore_dialog_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_restore_dialog_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_restore_exported_label, dateText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• ${summary.subjectsCount} subjects, ${summary.timetableCount} classes\n" +
                            "• ${summary.attendanceCount} attendance entries, ${summary.marksCount} marks\n" +
                            "• ${summary.examsCount} exams, ${summary.tasksCount} tasks, ${summary.gpaCount} GPA entries\n" +
                            "• ${summary.archivedSemestersCount} archived semesters\n" +
                            "• Total records: ${summary.totalRecords}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmPendingRestore,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(stringResource(R.string.settings_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelPendingRestore) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private data class TestBannerStyle(
    val title: String,
    val detail: String,
    val bg: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun CloudSyncCard(
    syncState: SyncState,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String) -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit,
    onDeleteAccount: () -> Unit,
    onClearMessages: () -> Unit
) {
    val semantic = StudyTheme.semanticColors
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val isSyncing = syncState.status is SyncStatus.Syncing

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.account_delete_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.account_delete_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.danger,
                        contentColor = Color.White
                    )
                ) {
                    Text(stringResource(R.string.account_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    StudyCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (syncState.isSignedIn) {
                    Icons.Rounded.CloudDone
                } else {
                    Icons.Rounded.CloudSync
                },
                contentDescription = null,
                tint = if (syncState.isSignedIn) {
                    semantic.good
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_sync_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings_sync_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        val (badgeText, badgeBg, badgeFg) = when {
            !syncState.isConfigured -> Triple(
                stringResource(R.string.sync_badge_not_configured),
                semantic.warningContainer,
                semantic.warning
            )
            syncState.isSignedIn && isSyncing -> Triple(
                stringResource(R.string.sync_badge_syncing),
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer
            )
            syncState.isSignedIn && syncState.status is SyncStatus.Offline -> Triple(
                stringResource(R.string.sync_badge_offline_later),
                semantic.warningContainer,
                semantic.warning
            )
            syncState.isSignedIn && syncState.status is SyncStatus.Error -> Triple(
                stringResource(R.string.sync_badge_error),
                semantic.dangerContainer,
                semantic.danger
            )
            syncState.isSignedIn -> Triple(
                stringResource(R.string.sync_badge_signed_in),
                semantic.goodContainer,
                semantic.good
            )
            else -> Triple(
                stringResource(R.string.sync_badge_offline_only),
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        StudyBadge(
            text = badgeText,
            containerColor = badgeBg,
            contentColor = badgeFg
        )

        Spacer(Modifier.height(12.dp))

        val session = syncState.session
        if (session != null) {
            Text(
                text = session.email,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.sync_last_synced,
                    LastWriteWinsMerger.formatLastSynced(syncState.lastSyncedAtMillis)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (syncState.status is SyncStatus.Error) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = syncState.status.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.danger
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSyncNow,
                    enabled = !isSyncing && !syncState.isAuthBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.sync_badge_syncing))
                    } else {
                        Text(stringResource(R.string.sync_now))
                    }
                }
                OutlinedButton(
                    onClick = onSignOut,
                    enabled = !syncState.isAuthBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.sync_sign_out))
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showDeleteAccountDialog = true },
                enabled = !syncState.isAuthBusy && !isSyncing,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = semantic.danger),
                border = androidx.compose.foundation.BorderStroke(1.dp, semantic.danger.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteForever,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.account_delete_button))
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.sync_signed_in_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    if (syncState.authError != null || syncState.authMessage != null) {
                        onClearMessages()
                    }
                },
                label = { Text(stringResource(R.string.sync_email_label)) },
                placeholder = { Text("student@college.ac.in") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    autoCorrectEnabled = false
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    if (syncState.authError != null || syncState.authMessage != null) {
                        onClearMessages()
                    }
                },
                label = { Text(stringResource(R.string.sync_password_label)) },
                placeholder = { Text(stringResource(R.string.sync_password_placeholder)) },
                singleLine = true,
                visualTransformation = if (showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Visibility
                            },
                            contentDescription = if (showPassword) {
                                stringResource(R.string.cd_hide_password)
                            } else {
                                stringResource(R.string.cd_show_password)
                            }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSignIn(email, password) },
                    enabled = syncState.isConfigured && !syncState.isAuthBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    if (syncState.isAuthBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_please_wait))
                    } else {
                        Text(stringResource(R.string.sync_sign_in))
                    }
                }
                FilledTonalButton(
                    onClick = { onSignUp(email, password) },
                    enabled = syncState.isConfigured && !syncState.isAuthBusy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.sync_sign_up))
                }
            }
        }

        syncState.authError?.let { error ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.danger
            )
        }
        syncState.authMessage?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.good
            )
        }
    }
}

@Composable
private fun BackupRestoreCard(
    backupState: BackupUiState,
    showDebugControls: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onSimulateBackupOverdue: () -> Unit
) {
    val semantic = StudyTheme.semanticColors

    StudyCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Backup,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_backup_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings_backup_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onExport,
                enabled = !backupState.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                if (backupState.isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_working))
                } else {
                    Text(stringResource(R.string.settings_backup_export), maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onImport,
                enabled = !backupState.isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.settings_backup_import), maxLines = 1)
            }
        }

        if (showDebugControls) {
            Spacer(Modifier.height(8.dp))
            TextButton(
                onClick = onSimulateBackupOverdue,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_debug_simulate_backup),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        backupState.message?.let { msg ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.good
            )
        }
        backupState.error?.let { err ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.danger
            )
        }
    }
}

@Composable
private fun SupportAndInfoCard(
    onReportBug: () -> Unit,
    onRateApp: () -> Unit,
    onShareApp: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenHelpFaq: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenAbout: () -> Unit
) {
    StudyCard {
        Text(
            text = stringResource(R.string.settings_support_title).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(4.dp))

        SettingsLinkRow(
            icon = Icons.Rounded.BugReport,
            title = stringResource(R.string.settings_report_bug),
            subtitle = stringResource(R.string.settings_report_bug_sub),
            onClick = onReportBug
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.Rounded.RateReview,
            title = stringResource(R.string.settings_rate_app),
            subtitle = stringResource(R.string.settings_rate_app_sub),
            onClick = onRateApp
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.Rounded.Share,
            title = stringResource(R.string.settings_share_app),
            subtitle = stringResource(R.string.settings_share_app_sub),
            onClick = onShareApp
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.Rounded.NewReleases,
            title = stringResource(R.string.settings_whats_new),
            subtitle = stringResource(R.string.settings_whats_new_sub),
            onClick = onOpenWhatsNew
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.AutoMirrored.Rounded.HelpOutline,
            title = stringResource(R.string.settings_help_faq),
            subtitle = stringResource(R.string.settings_help_faq_sub),
            onClick = onOpenHelpFaq
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.Rounded.Description,
            title = stringResource(R.string.settings_privacy_policy),
            onClick = onOpenPrivacy
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.Rounded.Gavel,
            title = stringResource(R.string.settings_terms),
            onClick = onOpenTerms
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsLinkRow(
            icon = Icons.Rounded.Info,
            title = stringResource(R.string.settings_about),
            subtitle = stringResource(R.string.settings_about_sub),
            onClick = onOpenAbout
        )
    }
}

@Composable
private fun SettingsLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AppLockCard(
    enabled: Boolean,
    biometricEnabled: Boolean,
    onSavePin: (String) -> Unit,
    onDisableLock: () -> Unit,
    onBiometricToggle: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val semantic = StudyTheme.semanticColors
    val biometricAvailable = remember(context) { AppLockHelper.canUseBiometric(context) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    StudyCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (enabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_app_lock_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings_app_lock_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        StudyBadge(
            text = stringResource(
                if (enabled) R.string.settings_app_lock_badge_on else R.string.settings_app_lock_badge_off
            ),
            containerColor = if (enabled) semantic.goodContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (enabled) semantic.good else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(12.dp))

        if (!enabled) {
            Button(
                onClick = {
                    pinInput = ""
                    pinError = null
                    showPinDialog = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.settings_app_lock_enable))
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        pinInput = ""
                        pinError = null
                        showPinDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.settings_app_lock_change_pin))
                }
                OutlinedButton(
                    onClick = onDisableLock,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.settings_app_lock_disable))
                }
            }

            if (biometricAvailable) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_app_lock_biometric),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_app_lock_biometric_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = biometricEnabled,
                        onCheckedChange = onBiometricToggle
                    )
                }
            }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(stringResource(R.string.settings_app_lock_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() }.take(AppLockHelper.MAX_PIN_LENGTH)
                            pinInput = filtered
                            pinError = null
                        },
                        label = { Text(stringResource(R.string.settings_app_lock_pin_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            autoCorrectEnabled = false
                        ),
                        isError = pinError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!AppLockHelper.isValidPin(pinInput)) {
                            pinError = context.getString(R.string.settings_app_lock_pin_error)
                            return@Button
                        }
                        onSavePin(pinInput)
                        showPinDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}


