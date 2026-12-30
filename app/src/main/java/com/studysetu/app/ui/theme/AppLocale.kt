package com.studysetu.app.ui.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.studysetu.app.data.preferences.AppLanguage
import java.util.Locale

/**
 * Applies the user's selected Hindi / English locale dynamically to Compose
 * stringResource() lookups without recreating the Activity.
 *
 * Wraps the original Context in a [ContextWrapper] instead of passing the raw
 * [Context.createConfigurationContext] result so Activity-based owners
 * (ActivityResultRegistryOwner, OnBackPressedDispatcherOwner, startActivity)
 * remain intact in the ContextWrapper chain.
 */
@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val locale = remember(language.code) { Locale.forLanguageTag(language.code) }
    val localizedConfig = remember(baseConfig, locale) {
        Configuration(baseConfig).apply {
            setLocale(locale)
        }
    }
    val localizedContext: Context = remember(baseContext, localizedConfig) {
        val configContext = baseContext.createConfigurationContext(localizedConfig)
        LocalizedContextWrapper(baseContext, configContext)
    }
    CompositionLocalProvider(
        LocalConfiguration provides localizedConfig,
        LocalContext provides localizedContext,
        content = content
    )
}

private class LocalizedContextWrapper(
    base: Context,
    private val localizedResourcesContext: Context
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResourcesContext.resources
    override fun getAssets(): AssetManager = localizedResourcesContext.assets
}
