package com.studysetu.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.data.preferences.ThemeMode
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.feedback.StudyFeedbackManager
import com.studysetu.app.ui.StudySetuRoot
import com.studysetu.app.ui.screens.onboarding.OnboardingScreen
import com.studysetu.app.ui.screens.security.AppLockScreen
import com.studysetu.app.ui.theme.ProvideAppLanguage
import com.studysetu.app.ui.theme.StudySetuTheme

class MainActivity : ComponentActivity() {
    private var pendingShortcutAction by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingShortcutAction = intent?.action

        val app = application as StudySetuApp
        val repository = app.repository

        setContent {
            val themeMode by repository.themeMode.collectAsStateWithLifecycle()
            val onboardingCompleted by repository.onboardingCompleted.collectAsStateWithLifecycle()
            val soundEnabled by repository.soundEffectsEnabled.collectAsStateWithLifecycle()
            val hapticsEnabled by repository.hapticsEnabled.collectAsStateWithLifecycle()
            val appLockEnabled by repository.appLockEnabled.collectAsStateWithLifecycle()
            val biometricEnabled by repository.appLockBiometricEnabled.collectAsStateWithLifecycle()
            var isUnlocked by remember { mutableStateOf(!repository.appLockEnabled.value) }

            LaunchedEffect(appLockEnabled) {
                if (!appLockEnabled) isUnlocked = true
            }

            LaunchedEffect(Unit) {
                repository.ensureBackupClockStarted()
                repository.checkForUpdates(force = false)
            }

            val feedbackManager = remember(this) {
                StudyFeedbackManager(
                    context = applicationContext,
                    isSoundEnabled = { repository.soundEffectsEnabled.value },
                    isHapticsEnabled = { repository.hapticsEnabled.value }
                )
            }
            @Suppress("UNUSED_EXPRESSION")
            soundEnabled
            @Suppress("UNUSED_EXPRESSION")
            hapticsEnabled

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }
            ProvideAppLanguage(language = AppLanguage.ENGLISH) {
                CompositionLocalProvider(LocalStudyFeedback provides feedbackManager) {
                    StudySetuTheme(darkTheme = darkTheme) {
                        if (appLockEnabled && !isUnlocked) {
                            AppLockScreen(
                                biometricEnabled = biometricEnabled,
                                onVerifyPin = repository::verifyAppLockPin,
                                onUnlocked = { isUnlocked = true }
                            )
                        } else if (!onboardingCompleted) {
                            OnboardingScreen(
                                onFinished = { granted ->
                                    repository.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                                    repository.setOnboardingCompleted(true)
                                    if (granted) {
                                        app.reminderScheduler.rescheduleAllAsync()
                                    }
                                }
                            )
                        } else {
                            StudySetuRoot(
                                repository = repository,
                                shortcutAction = pendingShortcutAction,
                                onShortcutConsumed = { pendingShortcutAction = null }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingShortcutAction = intent.action
    }
}
