package com.studysetu.app.ui

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.R
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.home.HomeScreen
import com.studysetu.app.ui.screens.home.HomeViewModel
import com.studysetu.app.ui.screens.info.AboutScreen
import com.studysetu.app.ui.screens.info.HelpFaqScreen
import com.studysetu.app.ui.screens.info.PrivacyPolicyScreen
import com.studysetu.app.ui.screens.info.TermsScreen
import com.studysetu.app.ui.screens.info.WhatsNewScreen
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
import com.studysetu.app.ui.theme.ProvideAppLanguage
import com.studysetu.app.ui.theme.StudySetuTheme
import com.studysetu.app.updates.AppUpdateChecker
import com.studysetu.app.updates.UpdateInfo
import kotlinx.coroutines.Job
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h2000dp-xhdpi")
class V18EssentialsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var prefs: StudyPreferences
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository
    private val activeViewModels = mutableListOf<ViewModel>()

    private fun <T : ViewModel> track(vm: T): T = vm.also { activeViewModels += it }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        prefs = StudyPreferences(context)
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val scheduler = ReminderScheduler(context, db, prefs)
        repository = StudyRepository(db, prefs, scheduler)
        composeRule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() {
        activeViewModels.forEach { it.viewModelScope.coroutineContext[Job]?.cancel() }
        activeViewModels.clear()
        ShadowLooper.idleMainLooper()
        db.close()
    }

    private fun pump(frames: Int = 6) {
        repeat(frames) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeByFrame()
        }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun updateChecker_isNewerVersion_handlesSemverAndPrefix() {
        assertTrue(AppUpdateChecker.isNewerVersion("v18.1.0", "18.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v19.0.0", "18.5.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("18.0.1", "18.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v18.0.0", "18.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v17.9.9", "18.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("", "18.0.0"))
    }

    @Test
    fun updateChecker_parseLatestReleaseJson_prefersApkAssetAndFallsBackToHtmlUrl() {
        val withApk = """
            {
              "tag_name": "v18.2.0",
              "html_url": "https://github.com/Ankitkansal2008/android-app/releases/tag/v18.2.0",
              "body": "Bug fixes",
              "assets": [
                { "name": "notes.txt", "browser_download_url": "https://example.com/notes.txt" },
                { "name": "StudySetu-v18.2.0.apk", "browser_download_url": "https://example.com/app.apk" }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseLatestReleaseJson(withApk, "18.0.0")
        assertNotNull(parsed)
        assertEquals("v18.2.0", parsed!!.latestTag)
        assertEquals("https://example.com/app.apk", parsed.downloadUrl)
        assertEquals("Bug fixes", parsed.releaseNotes)

        val withoutApk = """
            {
              "tag_name": "v18.3.0",
              "html_url": "https://github.com/Ankitkansal2008/android-app/releases/tag/v18.3.0",
              "assets": []
            }
        """.trimIndent()
        val fallback = AppUpdateChecker.parseLatestReleaseJson(withoutApk, "18.0.0")
        assertEquals(
            "https://github.com/Ankitkansal2008/android-app/releases/tag/v18.3.0",
            fallback!!.downloadUrl
        )

        val older = """{ "tag_name": "v17.0.0", "html_url": "https://example.com" }"""
        assertNull(AppUpdateChecker.parseLatestReleaseJson(older, "18.0.0"))
    }

    @Test
    fun updateChecker_checkIntervalAndBackupReminderGates() {
        val t0 = 1_000_000_000L
        assertTrue(AppUpdateChecker.shouldCheckForUpdates(0L, t0))
        assertFalse(AppUpdateChecker.shouldCheckForUpdates(t0, t0 + 1000L))
        assertTrue(
            AppUpdateChecker.shouldCheckForUpdates(
                t0,
                t0 + AppUpdateChecker.UPDATE_CHECK_INTERVAL_MILLIS
            )
        )

        val day14 = AppUpdateChecker.BACKUP_REMINDER_INTERVAL_MILLIS
        assertFalse(AppUpdateChecker.isBackupReminderDue(t0, hasData = false, snoozedUntilMillis = 0L, nowMillis = t0 + day14))
        assertFalse(AppUpdateChecker.isBackupReminderDue(0L, hasData = true, snoozedUntilMillis = 0L, nowMillis = t0 + day14))
        assertFalse(AppUpdateChecker.isBackupReminderDue(t0, hasData = true, snoozedUntilMillis = 0L, nowMillis = t0 + day14 - 1L))
        assertTrue(AppUpdateChecker.isBackupReminderDue(t0, hasData = true, snoozedUntilMillis = 0L, nowMillis = t0 + day14))
        assertFalse(
            AppUpdateChecker.isBackupReminderDue(
                t0,
                hasData = true,
                snoozedUntilMillis = t0 + day14 + 10_000L,
                nowMillis = t0 + day14
            )
        )
    }

    @Test
    fun preferences_persistV18UpdateBackupAndLanguageState() {
        prefs.setAppLanguage(AppLanguage.HINDI)
        prefs.setLastUpdateCheckMillis(12345L)
        prefs.setAvailableUpdate(UpdateInfo("v18.1.0", "https://example.com/a.apk", "Fixes"))
        prefs.dismissUpdateTag("v18.0.9")
        prefs.setLastSeenVersionCode(21)
        prefs.recordBackupCompleted(55555L)
        prefs.snoozeBackupReminder(99999L)

        val reloaded = StudyPreferences(context)
        assertEquals(AppLanguage.HINDI, reloaded.appLanguage.value)
        assertEquals(12345L, reloaded.lastUpdateCheckMillis.value)
        assertEquals("v18.1.0", reloaded.availableUpdate.value?.latestTag)
        assertEquals("https://example.com/a.apk", reloaded.availableUpdate.value?.downloadUrl)
        assertEquals("v18.0.9", reloaded.dismissedUpdateTag.value)
        assertEquals(21, reloaded.lastSeenVersionCode.value)
        assertEquals(55555L, reloaded.lastBackupAtMillis.value)
        assertEquals(99999L, reloaded.backupSnoozedUntilMillis.value)
    }

    @Test
    fun provideAppLanguage_switchesSettingsToHindiWhileNavStaysEnglish() {
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                Text(stringResource(R.string.settings_title))
                Text(stringResource(R.string.nav_home))
                Text(stringResource(R.string.nav_attendance))
            }
        }
        pump()
        composeRule.onNodeWithText("सेटिंग्स").assertIsDisplayed()
        composeRule.onNodeWithText("Home").assertIsDisplayed()
        composeRule.onNodeWithText("Attendance").assertIsDisplayed()
    }

    @Test
    fun privacyTermsWhatsNewAndHelpFaqScreens_renderAndExpandFaq() {
        composeRule.setContent {
            StudySetuTheme {
                PrivacyPolicyScreen(onBack = {})
            }
        }
        pump()
        composeRule.onNodeWithText("PRIVACY POLICY", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("DATA STORED ON YOUR DEVICE", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("OPTIONAL SUPABASE CLOUD SYNC", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("AI REQUESTS VIA GEMINI", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun termsScreen_rendersCoreSections() {
        composeRule.setContent {
            StudySetuTheme {
                TermsScreen(onBack = {})
            }
        }
        pump()
        composeRule.onNodeWithText("TERMS OF USE", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("AI-GENERATED CONTENT", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun aboutAndWhatsNewScreens_renderVersionAndChangelog() {
        composeRule.setContent {
            StudySetuTheme {
                AboutScreen(
                    availableUpdate = UpdateInfo("v19.0.0", "https://example.com/v19.apk", "New"),
                    onCheckForUpdates = { null },
                    onOpenPrivacy = {},
                    onOpenTerms = {},
                    onOpenWhatsNew = {},
                    onOpenHelpFaq = {},
                    onBack = {}
                )
            }
        }
        pump()
        composeRule.onNodeWithText("ABOUT", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("Check for updates").assertIsDisplayed()
        composeRule.onNodeWithText("NEW VERSION AVAILABLE", ignoreCase = true).assertIsDisplayed()
    }

    @Test
    fun whatsNewScreen_showsV19ChangelogAndRemovesV17() {
        composeRule.setContent {
            StudySetuTheme {
                WhatsNewScreen(onBack = {})
            }
        }
        pump()
        composeRule.onNodeWithText("V19.0.0").assertIsDisplayed()
        composeRule.onNodeWithText("V18.0.0").assertIsDisplayed()
        composeRule.onNodeWithText("V17.0.0").assertDoesNotExist()
    }

    @Test
    fun helpFaqScreen_togglesFaqItem() {
        composeRule.setContent {
            StudySetuTheme {
                HelpFaqScreen(onBack = {})
            }
        }
        pump()
        composeRule.onNodeWithText("How does the Attendance Skip Calculator work?").performClick()
        pump(12)
        composeRule.onNodeWithText("how many consecutive classes you can skip", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun settingsScreen_switchesLanguageAndShowsSupportLinks() {
        val vm = track(SettingsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SettingsScreen(
                    viewModel = vm,
                    onBack = {},
                    onOpenPrivacy = {},
                    onOpenTerms = {},
                    onOpenAbout = {},
                    onOpenWhatsNew = {},
                    onOpenHelpFaq = {}
                )
            }
        }
        pump()
        composeRule.onNodeWithText("Language").assertIsDisplayed()
        composeRule.onNodeWithText("हिन्दी").performClick()
        pump()
        assertEquals(AppLanguage.HINDI, prefs.appLanguage.value)
        composeRule.onNode(hasScrollAction()).performTouchInput { swipeUp(startY = bottom * 0.9f, endY = top + 100f) }
        pump(6)
        composeRule.onNodeWithText("Report a bug / Feedback").assertIsDisplayed()
        composeRule.onNodeWithText("Privacy Policy").assertIsDisplayed()
        composeRule.onNodeWithText("Terms of Use").assertIsDisplayed()
        composeRule.onNodeWithText("About StudySetu").assertIsDisplayed()
    }

    @Test
    fun homeScreen_showsUpdateWhatsNewAndBackupReminderBanners() {
        val vm = track(HomeViewModel(repository))
        var dismissedTag: String? = null
        var whatsNewOpened = false
        var backupSnoozed = false

        composeRule.setContent {
            StudySetuTheme {
                HomeScreen(
                    viewModel = vm,
                    onOpenSubjects = {},
                    onOpenExams = {},
                    onOpenGpa = {},
                    onOpenReminders = {},
                    onOpenStudyPlan = {},
                    onOpenPractice = {},
                    onOpenTimetable = {},
                    onOpenAttendance = {},
                    onOpenStudy = {},
                    onOpenTasks = {},
                    availableUpdate = UpdateInfo("v18.1.0", "https://example.com/v18.1.apk", "New"),
                    onDismissUpdate = { dismissedTag = it },
                    showWhatsNewBanner = true,
                    onOpenWhatsNew = { whatsNewOpened = true },
                    showBackupReminder = true,
                    onSnoozeBackupReminder = { backupSnoozed = true }
                )
            }
        }
        pump(10)
        composeRule.onNodeWithText("NEW VERSION AVAILABLE", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("BACKUP REMINDER", ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("Open").performClick()
        pump()
        assertTrue(whatsNewOpened)
        composeRule.onNodeWithText("Remind later").performClick()
        pump()
        assertTrue(backupSnoozed)
        assertNull(dismissedTag)
    }
}
