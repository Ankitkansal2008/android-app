package com.studysetu.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.ui.components.BATTERY_SETTINGS_FALLBACK_MESSAGE
import com.studysetu.app.ui.components.buildBatteryOptimizationIntents
import com.studysetu.app.ui.components.openBatteryOptimizationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BatteryOptimizationIntentTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun manifest_declaresRequestIgnoreBatteryOptimizationsPermission() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertTrue(
            "Expected REQUEST_IGNORE_BATTERY_OPTIMIZATIONS in manifest",
            permissions.contains("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")
        )
    }

    @Test
    fun buildBatteryOptimizationIntents_onePlusIncludesOplusAndStandardOrder() {
        val candidates = buildBatteryOptimizationIntents(
            packageName = "com.studysetu.app",
            manufacturer = "OnePlus",
            sdkInt = 35
        )
        val labels = candidates.map { it.label }

        assertEquals("ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", labels.first())
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, candidates.first().intent.action)
        assertEquals("package:com.studysetu.app", candidates.first().intent.dataString)

        assertEquals("ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS", labels[1])
        assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, candidates[1].intent.action)

        assertTrue(labels.any { it.startsWith("com.oplus.battery/") })
        assertTrue(labels.none { it.startsWith("com.miui.securitycenter/") })

        assertEquals("ACTION_APPLICATION_DETAILS_SETTINGS", labels.last())
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, candidates.last().intent.action)
        assertEquals("package:com.studysetu.app", candidates.last().intent.dataString)
    }

    @Test
    fun buildBatteryOptimizationIntents_xiaomiIncludesMiuiSecurityCenter() {
        val candidates = buildBatteryOptimizationIntents(
            packageName = "com.studysetu.app",
            manufacturer = "Xiaomi",
            sdkInt = 35
        )
        val labels = candidates.map { it.label }

        assertEquals("ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", labels.first())
        assertTrue(labels.any { it.startsWith("com.miui.securitycenter/") })
        assertTrue(labels.none { it.startsWith("com.oplus.battery/") })
        assertEquals("ACTION_APPLICATION_DETAILS_SETTINGS", labels.last())
    }

    @Test
    fun openBatteryOptimizationSettings_fallsBackToAppInfoWhenEarlierIntentsFail() {
        val attemptedActions = mutableListOf<String>()
        val result = openBatteryOptimizationSettings(
            context = context,
            manufacturer = "OnePlus"
        ) { intent ->
            val key = intent.action ?: intent.component?.flattenToShortString().orEmpty()
            attemptedActions += key
            if (intent.action != Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                throw ActivityNotFoundException("Not available: $key")
            }
        }

        assertTrue(result.opened)
        assertEquals("ACTION_APPLICATION_DETAILS_SETTINGS", result.usedLabel)
        assertTrue(attemptedActions.contains(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS))
        assertTrue(attemptedActions.contains(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        assertTrue(attemptedActions.any { it.contains("com.oplus.battery/") })
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, attemptedActions.last())
    }

    @Test
    fun openBatteryOptimizationSettings_stopsAtFirstSuccessfulOemIntent() {
        val result = openBatteryOptimizationSettings(
            context = context,
            manufacturer = "OnePlus"
        ) { intent ->
            if (intent.component?.packageName != "com.oplus.battery") {
                throw SecurityException("Blocked by OxygenOS")
            }
        }

        assertTrue(result.opened)
        assertTrue(result.usedLabel?.startsWith("com.oplus.battery/") == true)
    }

    @Test
    fun openBatteryOptimizationSettings_returnsFailureWhenAllIntentsFail() {
        val result = openBatteryOptimizationSettings(
            context = context,
            manufacturer = "OnePlus"
        ) {
            throw ActivityNotFoundException("No handler")
        }

        assertFalse(result.opened)
        assertNull(result.usedLabel)
        assertEquals(
            "Battery settings nahi khul sake — Settings me manually App → Battery → Unrestricted karo.",
            BATTERY_SETTINGS_FALLBACK_MESSAGE
        )
    }

    @Test
    fun openBatteryOptimizationSettings_setsNewTaskFlagOnlyForNonActivityContext() {
        var appContextFlags = 0
        openBatteryOptimizationSettings(context = context, manufacturer = "Google") { intent ->
            appContextFlags = intent.flags
        }
        assertTrue((appContextFlags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)

        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        var activityFlags = 0
        openBatteryOptimizationSettings(context = activity, manufacturer = "Google") { intent ->
            activityFlags = intent.flags
        }
        assertFalse((activityFlags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
    }
}
