package com.studysetu.app.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.info.AboutScreen
import com.studysetu.app.ui.screens.info.HelpFaqScreen
import com.studysetu.app.ui.screens.info.PrivacyPolicyScreen
import com.studysetu.app.ui.screens.info.TermsScreen
import com.studysetu.app.ui.screens.info.WhatsNewScreen
import com.studysetu.app.ui.screens.reminders.RemindersScreen
import com.studysetu.app.ui.screens.reminders.RemindersViewModel
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
import com.studysetu.app.ui.screens.timetable.TimetableScreen
import com.studysetu.app.ui.screens.timetable.TimetableViewModel
import com.studysetu.app.ui.theme.ProvideAppLanguage
import com.studysetu.app.ui.theme.StudySetuTheme
import com.studysetu.app.updates.AppUpdateChecker
import kotlinx.coroutines.Job
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h2000dp-xhdpi")
class HindiLocalizationTest {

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

    private fun pump(frames: Int = 8) {
        repeat(frames) {
            ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeByFrame()
        }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun settingsScreen_inHindi_translatesStringsAndShowsDebugSimulateButton() {
        prefs.setAppLanguage(AppLanguage.HINDI)
        val vm = track(SettingsViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    SettingsScreen(
                        viewModel = vm,
                        onBack = {},
                        showDebugControls = true
                    )
                }
            }
        }
        pump()
        composeRule.onNodeWithText("सेटिंग्स").assertIsDisplayed()
        composeRule.onNodeWithText("रूप-रंग, भाषा, बैकअप, सिंक और AI कुंजी").assertIsDisplayed()
        composeRule.onNodeWithText("रूप-रंग").assertIsDisplayed()
        composeRule.onNodeWithText("सिस्टम").assertIsDisplayed()
        composeRule.onNodeWithText("लाइट").assertIsDisplayed()
        composeRule.onNodeWithText("डार्क").assertIsDisplayed()
        composeRule.onNodeWithText("बैकअप और रीस्टोर").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("14-दिन का बैकअप रिमाइंडर टेस्ट करें").performScrollTo().performClick()
        pump()

        val lastBackup = prefs.lastBackupAtMillis.value
        assertTrue(
            "Expected lastBackupAtMillis to be at least 14 days old",
            AppUpdateChecker.isBackupReminderDue(
                lastBackupMillis = lastBackup,
                hasData = true,
                snoozedUntilMillis = prefs.backupSnoozedUntilMillis.value,
                nowMillis = System.currentTimeMillis()
            )
        )

        composeRule.onNodeWithText("Appearance, language, backup, sync & AI key").assertDoesNotExist()
        composeRule.onNodeWithText("Backup & Restore").assertDoesNotExist()
        composeRule.onNodeWithText("Export JSON").assertDoesNotExist()
    }

    @Test
    fun settingsScreen_releaseMode_hidesSimulateBackupButton() {
        val vm = track(SettingsViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                StudySetuTheme {
                    SettingsScreen(
                        viewModel = vm,
                        onBack = {},
                        showDebugControls = false
                    )
                }
            }
        }
        pump()
        composeRule.onNodeWithText("Simulate 14-day backup reminder").assertDoesNotExist()
    }

    @Test
    fun aboutScreen_inHindi_translatesAllStringsAndButtonsFit() {
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    AboutScreen(
                        availableUpdate = null,
                        onCheckForUpdates = { null },
                        onOpenPrivacy = {},
                        onOpenTerms = {},
                        onOpenWhatsNew = {},
                        onOpenHelpFaq = {},
                        onBack = {}
                    )
                }
            }
        }
        pump()
        composeRule.onNodeWithText("परिचय").assertIsDisplayed()
        composeRule.onNodeWithText("अपडेट जाँचें").assertIsDisplayed()
        composeRule.onNodeWithText("सहायता और जानकारी").assertIsDisplayed()
        composeRule.onNodeWithText("भारतीय कॉलेज छात्रों के लिए", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("बग").assertIsDisplayed()
        composeRule.onNodeWithText("रेट").assertIsDisplayed()
        composeRule.onNodeWithText("शेयर").assertIsDisplayed()

        composeRule.onNodeWithText("SUPPORT & INFO").assertDoesNotExist()
        composeRule.onNodeWithText("Check for updates").assertDoesNotExist()
        composeRule.onNodeWithText("Rate").assertDoesNotExist()
        composeRule.onNodeWithText("Share").assertDoesNotExist()
    }

    @Test
    fun privacyTermsWhatsNewAndFaq_inHindi_haveNoEnglishBodyStrings() {
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    PrivacyPolicyScreen(onBack = {})
                }
            }
        }
        pump()
        composeRule.onNodeWithText("गोपनीयता नीति").assertIsDisplayed()
        composeRule.onNodeWithText("आपके डिवाइस पर संग्रहीत डेटा").assertIsDisplayed()
        composeRule.onNodeWithText("DATA STORED ON YOUR DEVICE").assertDoesNotExist()
    }

    @Test
    fun termsScreen_inHindi_translated() {
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    TermsScreen(onBack = {})
                }
            }
        }
        pump()
        composeRule.onNodeWithText("उपयोग की शर्तें").assertIsDisplayed()
        composeRule.onNodeWithText("STUDYSETU का उपयोग").assertIsDisplayed()
        composeRule.onNodeWithText("USING STUDYSETU").assertDoesNotExist()
    }

    @Test
    fun whatsNewAndFaq_inHindi_translated() {
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    WhatsNewScreen(onBack = {})
                }
            }
        }
        pump()
        composeRule.onNodeWithText("नया क्या है").assertIsDisplayed()
        composeRule.onNodeWithText("V19.0.0").assertIsDisplayed()
        composeRule.onNodeWithText("अतिरिक्त").assertIsDisplayed()
        composeRule.onNodeWithText("EXTRAS").assertDoesNotExist()
        composeRule.onNodeWithText("V17.0.0").assertDoesNotExist()
        composeRule.onNodeWithText("आवश्यक").assertIsDisplayed()
        composeRule.onNodeWithText("ESSENTIALS").assertDoesNotExist()
    }

    @Test
    fun helpFaq_inHindi_translated() {
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    HelpFaqScreen(onBack = {})
                }
            }
        }
        pump()
        composeRule.onNodeWithText("सहायता और प्रश्न").assertIsDisplayed()
        composeRule.onNodeWithText("क्या StudySetu बिना लॉगिन के ऑफ़लाइन चलता है?").assertIsDisplayed()
        composeRule.onNodeWithText("Does StudySetu work offline without login?").assertDoesNotExist()
    }

    @Test
    fun remindersScreen_inHindi_translated() {
        val vm = track(RemindersViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    RemindersScreen(viewModel = vm, onBack = {})
                }
            }
        }
        pump()
        composeRule.onNodeWithText("रिमाइंडर").assertIsDisplayed()
        composeRule.onNodeWithText("क्लास शुरू होने से पहले").assertIsDisplayed()
        composeRule.onNodeWithText("कम उपस्थिति अलर्ट").assertIsDisplayed()
        composeRule.onNodeWithText("Before class starts").assertDoesNotExist()
    }

    @Test
    fun homeAndBottomNav_stayInEnglishEvenWhenHindiSelected() {
        prefs.setAppLanguage(AppLanguage.HINDI)
        composeRule.setContent {
            StudySetuTheme {
                StudySetuRoot(repository = repository)
            }
        }
        pump(12)
        composeRule.onNodeWithText("HOME").assertIsDisplayed()
        composeRule.onAllNodesWithText("TIMETABLE")[0].assertIsDisplayed()
        composeRule.onNodeWithText("ATTENDANCE").assertIsDisplayed()
        composeRule.onAllNodesWithText("STUDY")[0].assertIsDisplayed()
        composeRule.onNodeWithText("TASKS").assertIsDisplayed()
        composeRule.onNodeWithText("TODAY'S CLASSES").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("DUE TASKS").performScrollTo().assertIsDisplayed()

        // Must NOT show Hindi outside Settings
        composeRule.onNodeWithText("होम").assertDoesNotExist()
        composeRule.onNodeWithText("टाइमटेबल").assertDoesNotExist()
        composeRule.onNodeWithText("उपस्थिति").assertDoesNotExist()
        composeRule.onNodeWithText("अध्ययन").assertDoesNotExist()
        composeRule.onNodeWithText("कार्य").assertDoesNotExist()
    }

    @Test
    fun timetableScreen_staysInEnglishEvenUnderHindiContext() {
        val vm = track(TimetableViewModel(repository))
        composeRule.setContent {
            ProvideAppLanguage(AppLanguage.HINDI) {
                StudySetuTheme {
                    TimetableScreen(
                        viewModel = vm,
                        onOpenSubjects = {},
                        onOpenExams = {},
                        onOpenGpa = {},
                        onOpenReminders = {},
                        onOpenStudyPlan = {},
                        onImportTimetable = {}
                    )
                }
            }
        }
        pump(12)
        composeRule.onNodeWithText("TIMETABLE").assertIsDisplayed()
        composeRule.onNodeWithText("Day").assertIsDisplayed()
        composeRule.onNodeWithText("Week").assertIsDisplayed()
        composeRule.onNodeWithText("Mon").assertIsDisplayed()
        composeRule.onNodeWithText("टाइमटेबल").assertDoesNotExist()
        composeRule.onNodeWithText("सोम").assertDoesNotExist()
    }
}
