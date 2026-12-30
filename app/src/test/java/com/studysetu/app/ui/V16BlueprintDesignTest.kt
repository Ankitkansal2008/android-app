package com.studysetu.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.R
import com.studysetu.app.ui.components.SectionHeader
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.theme.BarlowCondensedFamily
import com.studysetu.app.ui.theme.StudyBlueprint
import com.studysetu.app.ui.theme.StudyRadius
import com.studysetu.app.ui.theme.StudySetuShapes
import com.studysetu.app.ui.theme.StudySetuTheme
import com.studysetu.app.ui.theme.StudySetuTypography
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.StudyTheme
import com.studysetu.app.ui.theme.blueprintBackground
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "h1600dp-xhdpi")
class V16BlueprintDesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun lightBlueprintTokens_matchSpecification() {
        var bg = Color.Unspecified
        var surface = Color.Unspecified
        var border = Color.Unspecified
        var text = Color.Unspecified
        var secondary = Color.Unspecified
        var accent = Color.Unspecified
        var onAccent = Color.Unspecified
        var grid = Color.Unspecified

        composeRule.setContent {
            StudySetuTheme(darkTheme = false) {
                bg = MaterialTheme.colorScheme.background
                surface = MaterialTheme.colorScheme.surface
                border = MaterialTheme.colorScheme.outline
                text = MaterialTheme.colorScheme.onBackground
                secondary = MaterialTheme.colorScheme.onSurfaceVariant
                accent = MaterialTheme.colorScheme.primary
                onAccent = MaterialTheme.colorScheme.onPrimary
                grid = StudyTheme.gridLineColor
            }
        }
        composeRule.waitForIdle()

        assertEquals(Color(0xFFF2F6FB), bg)
        assertEquals(Color(0xFFFFFFFF), surface)
        assertEquals(Color(0xFFB7C8E2), border)
        assertEquals(Color(0xFF0A204A), text)
        assertEquals(Color(0xFF51648A), secondary)
        assertEquals(Color(0xFF1F6FEB), accent)
        assertEquals(Color(0xFFFFFFFF), onAccent)
        assertEquals(Color(0xFFDCE6F4), grid)
    }

    @Test
    fun darkBlueprintTokens_matchSpecification() {
        var bg = Color.Unspecified
        var surface = Color.Unspecified
        var border = Color.Unspecified
        var text = Color.Unspecified
        var secondary = Color.Unspecified
        var accent = Color.Unspecified
        var onAccent = Color.Unspecified
        var grid = Color.Unspecified

        composeRule.setContent {
            StudySetuTheme(darkTheme = true) {
                bg = MaterialTheme.colorScheme.background
                surface = MaterialTheme.colorScheme.surface
                border = MaterialTheme.colorScheme.outline
                text = MaterialTheme.colorScheme.onBackground
                secondary = MaterialTheme.colorScheme.onSurfaceVariant
                accent = MaterialTheme.colorScheme.primary
                onAccent = MaterialTheme.colorScheme.onPrimary
                grid = StudyTheme.gridLineColor
            }
        }
        composeRule.waitForIdle()

        assertEquals(Color(0xFF0A204A), bg)
        assertEquals(Color(0xFF0E2A5C), surface)
        assertEquals(Color(0xFF2C4E8E), border)
        assertEquals(Color(0xFFE8F0FF), text)
        assertEquals(Color(0xFF9FB7D8), secondary)
        assertEquals(Color(0xFF6FD3FF), accent)
        assertEquals(Color(0xFF062038), onAccent)
        assertEquals(Color(0xFF143773), grid)
    }

    @Test
    fun shapesSpacingAndGrid_matchBlueprintConstants() {
        assertEquals(4.dp, StudyRadius.card)
        assertEquals(4.dp, StudyRadius.control)
        assertEquals(4.dp, StudyRadius.badge)
        assertEquals(4.dp, StudyRadius.media)
        assertEquals(4.dp, StudyRadius.dialog)
        assertEquals(RoundedCornerShape(4.dp), StudySetuShapes.small)
        assertEquals(RoundedCornerShape(4.dp), StudySetuShapes.medium)
        assertEquals(RoundedCornerShape(4.dp), StudySetuShapes.large)

        assertEquals(60.dp, StudyBlueprint.gridCellSize)
        assertEquals(1.dp, StudyBlueprint.gridLineWidth)
        assertEquals(1.dp, StudyBlueprint.borderWidth)

        assertEquals(8.dp, StudySpacing.sm)
        assertEquals(16.dp, StudySpacing.md)
        assertEquals(24.dp, StudySpacing.lg)
    }

    @Test
    fun typography_usesBarlowCondensedHeadingsAndMonospaceLabels() {
        assertEquals(BarlowCondensedFamily, StudySetuTypography.displaySmall.fontFamily)
        assertEquals(FontWeight.Bold, StudySetuTypography.displaySmall.fontWeight)
        assertEquals(BarlowCondensedFamily, StudySetuTypography.headlineSmall.fontFamily)
        assertEquals(BarlowCondensedFamily, StudySetuTypography.titleLarge.fontFamily)
        assertEquals(BarlowCondensedFamily, StudySetuTypography.titleMedium.fontFamily)

        assertEquals(FontFamily.Monospace, StudySetuTypography.labelLarge.fontFamily)
        assertEquals(FontFamily.Monospace, StudySetuTypography.labelMedium.fontFamily)
        assertEquals(FontFamily.Monospace, StudySetuTypography.labelSmall.fontFamily)
    }

    @Test
    fun blueprintHeadersAndGrid_renderUppercaseText() {
        composeRule.setContent {
            StudySetuTheme(darkTheme = true) {
                Box(modifier = Modifier.size(360.dp).blueprintBackground()) {
                    StudyBackTopBar(
                        title = "Timetable",
                        subtitle = "Mon – Sat",
                        onBack = {}
                    )
                    SectionHeader(title = "Today's Classes")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TIMETABLE").assertIsDisplayed()
        composeRule.onNodeWithText("TODAY'S CLASSES").assertIsDisplayed()
    }

    @Test
    fun widgetColors_matchBlueprintLightAndDarkPalettes() {
        assertEquals(Color(0xFFFFFFFF).toArgb(), ContextCompat.getColor(context, R.color.widget_bg))
        assertEquals(Color(0xFFB7C8E2).toArgb(), ContextCompat.getColor(context, R.color.widget_border))
        assertEquals(Color(0xFF0A204A).toArgb(), ContextCompat.getColor(context, R.color.widget_text_primary))
        assertEquals(Color(0xFF51648A).toArgb(), ContextCompat.getColor(context, R.color.widget_text_secondary))
        assertEquals(Color(0xFF1F6FEB).toArgb(), ContextCompat.getColor(context, R.color.widget_accent))

        val nightConfig = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val nightCtx = context.createConfigurationContext(nightConfig)
        assertEquals(Color(0xFF0E2A5C).toArgb(), ContextCompat.getColor(nightCtx, R.color.widget_bg))
        assertEquals(Color(0xFF2C4E8E).toArgb(), ContextCompat.getColor(nightCtx, R.color.widget_border))
        assertEquals(Color(0xFFE8F0FF).toArgb(), ContextCompat.getColor(nightCtx, R.color.widget_text_primary))
        assertEquals(Color(0xFF9FB7D8).toArgb(), ContextCompat.getColor(nightCtx, R.color.widget_text_secondary))
        assertEquals(Color(0xFF6FD3FF).toArgb(), ContextCompat.getColor(nightCtx, R.color.widget_accent))
    }
}
