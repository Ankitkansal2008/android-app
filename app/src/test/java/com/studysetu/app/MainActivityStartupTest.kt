package com.studysetu.app

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.updates.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h915dp-xxhdpi")
class MainActivityStartupTest {

    private lateinit var app: StudySetuApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.preferences.setOnboardingCompleted(false)
        app.preferences.setAppLanguage(AppLanguage.ENGLISH)
        app.preferences.setLastUpdateCheckMillis(System.currentTimeMillis())
        app.preferences.setAvailableUpdate(null)
        app.preferences.dismissUpdateTag("")
        app.preferences.setLastSeenVersionCode(0)
        app.preferences.recordBackupCompleted(System.currentTimeMillis())
    }

    @Test
    fun launchMainActivity_freshInstall_onboardingDoesNotCrash() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertNotNull(activity.window?.decorView)
                assertTrue(activity is ActivityResultRegistryOwner)
            }
        }
    }

    @Test
    fun launchMainActivity_returningUser_englishAndBannersDoNotCrash() {
        app.preferences.setOnboardingCompleted(true)
        app.preferences.setAppLanguage(AppLanguage.ENGLISH)
        app.preferences.setLastSeenVersionCode(BuildConfig.VERSION_CODE - 1)
        app.preferences.setAvailableUpdate(UpdateInfo("v18.1.0", "https://example.com/app.apk", "Notes"))
        app.preferences.recordBackupCompleted(1_000L)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertNotNull(activity.window?.decorView)
                assertTrue(activity is ContextWrapper)
            }
        }
    }

    @Test
    fun launchMainActivity_returningUser_hindiDoesNotCrash() {
        app.preferences.setOnboardingCompleted(true)
        app.preferences.setAppLanguage(AppLanguage.HINDI)
        app.preferences.setLastSeenVersionCode(BuildConfig.VERSION_CODE)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            assertEquals(Lifecycle.State.RESUMED, scenario.state)
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                assertNotNull(activity.window?.decorView)
            }
        }
    }
}
