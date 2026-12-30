package com.studysetu.app.ui

import android.content.Context
import android.content.res.XmlResourceParser
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.R
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.feedback.FeedbackTone
import com.studysetu.app.feedback.StudyFeedbackManager
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.components.BatteryOptimizationPromptCard
import com.studysetu.app.ui.components.StudyAiLoadingBanner
import com.studysetu.app.ui.components.StudyLoadingButton
import com.studysetu.app.ui.components.StudySkeletonList
import com.studysetu.app.ui.screens.onboarding.OnboardingScreen
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
import com.studysetu.app.ui.theme.StudySetuTheme
import kotlinx.coroutines.Job
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class V17PolishTest {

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
    fun preferences_persistOnboardingSoundHapticsAndBatteryFlags() {
        assertFalse(prefs.onboardingCompleted.value)
        assertTrue(prefs.soundEffectsEnabled.value)
        assertTrue(prefs.hapticsEnabled.value)
        assertFalse(prefs.batteryPromptDismissed.value)

        prefs.setOnboardingCompleted(true)
        prefs.setSoundEffectsEnabled(false)
        prefs.setHapticsEnabled(false)
        prefs.setBatteryPromptDismissed(true)

        val reloaded = StudyPreferences(context)
        assertTrue(reloaded.onboardingCompleted.value)
        assertFalse(reloaded.soundEffectsEnabled.value)
        assertFalse(reloaded.hapticsEnabled.value)
        assertTrue(reloaded.batteryPromptDismissed.value)
    }

    @Test
    fun feedbackSynthesizer_producesBoundedNonEmptyPcmWaveforms() {
        for (tone in FeedbackTone.entries) {
            val samples = StudyFeedbackManager.synthesizePcm16(tone)
            assertTrue("Expected samples for $tone", samples.isNotEmpty())
            assertTrue("Expected non-silent waveform for $tone", samples.any { it != 0.toShort() })
        }
        val tapSamples = StudyFeedbackManager.synthesizePcm16(FeedbackTone.TAP)
        val successSamples = StudyFeedbackManager.synthesizePcm16(FeedbackTone.SUCCESS)
        assertTrue(successSamples.size > tapSamples.size)
    }

    @Test
    fun onboarding_skipShowsNotificationExplanationAndCompletes() {
        var finished = false
        var grantedResult: Boolean? = null

        composeRule.setContent {
            StudySetuTheme {
                OnboardingScreen(
                    onFinished = { granted ->
                        finished = true
                        grantedResult = granted
                    }
                )
            }
        }
        pump(4)
        composeRule.onNodeWithText("PLAN YOUR SEMESTER OFFLINE").assertIsDisplayed()
        composeRule.onNodeWithText("Skip").performClick()
        pump(12)
        composeRule.onNodeWithText("NEVER MISS A CLASS").assertIsDisplayed()
        composeRule.onNodeWithText("Not now").performClick()
        pump(4)

        assertTrue(finished)
        assertEquals(false, grantedResult)
    }

    @Test
    fun loadingComponents_renderSkeletonAiBannerAndDisabledButton() {
        composeRule.setContent {
            StudySetuTheme {
                StudySkeletonList(count = 2, label = "Loading classes…")
                StudyAiLoadingBanner(label = "Generating quiz…")
                StudyLoadingButton(
                    isLoading = true,
                    label = "Generate",
                    loadingLabel = "Working…",
                    onClick = {}
                )
            }
        }
        pump(2)
        composeRule.onNodeWithText("Loading classes…").assertIsDisplayed()
        composeRule.onNodeWithText("GENERATING QUIZ…").assertIsDisplayed()
        composeRule.onNodeWithText("Working…").assertIsDisplayed()
        composeRule.onNodeWithText("Working…").assertIsNotEnabled()
    }

    @Test
    fun batteryPromptCard_invokesOpenAndDismissCallbacks() {
        var opened = false
        var dismissed = false
        composeRule.setContent {
            StudySetuTheme {
                BatteryOptimizationPromptCard(
                    onOpenSettings = { opened = true },
                    onDismiss = { dismissed = true }
                )
            }
        }
        pump(2)
        composeRule.onNodeWithText("KEEP REMINDERS RELIABLE").assertIsDisplayed()
        composeRule.onNodeWithText("Open settings").performClick()
        composeRule.onNodeWithText("Not now").performClick()
        assertTrue(opened)
        assertTrue(dismissed)
    }

    @Test
    fun settingsScreen_displaysSoundAndHapticsSection() {
        val vm = track(SettingsViewModel(repository))
        composeRule.setContent {
            StudySetuTheme {
                SettingsScreen(viewModel = vm, onBack = {})
            }
        }
        pump(4)
        composeRule.onNodeWithText("SOUND & HAPTICS").assertIsDisplayed()
        composeRule.onNodeWithText("Sound effects").assertIsDisplayed()
        composeRule.onNodeWithText("Haptics & vibration").assertIsDisplayed()
    }

    @Test
    fun shortcutsXml_containsAddTaskAttendanceAndStudyTimer() {
        val parser: XmlResourceParser = context.resources.getXml(R.xml.shortcuts)
        val ids = mutableListOf<String>()
        var event = parser.eventType
        while (event != XmlResourceParser.END_DOCUMENT) {
            if (event == XmlResourceParser.START_TAG && parser.name == "shortcut") {
                val id = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "shortcutId")
                if (id != null) ids += id
            }
            event = parser.next()
        }
        parser.close()
        assertEquals(listOf("add_task", "mark_attendance", "study_timer"), ids)
    }
}
