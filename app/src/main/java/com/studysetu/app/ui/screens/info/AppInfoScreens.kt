package com.studysetu.app.ui.screens.info

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.studysetu.app.BuildConfig
import com.studysetu.app.R
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.components.StudyBackTopBar
import com.studysetu.app.ui.components.StudyBadge
import com.studysetu.app.ui.components.StudyCard
import com.studysetu.app.ui.components.StudyLoadingButton
import com.studysetu.app.ui.theme.StudySpacing
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.updates.AppUpdateChecker
import com.studysetu.app.updates.UpdateInfo
import kotlinx.coroutines.launch
import java.util.Locale

data class InfoSection(
    val title: String,
    val body: String
)

data class ReleaseNoteEntry(
    val version: String,
    val dateLabel: String,
    val highlights: List<String>
)

data class FaqEntry(
    val question: String,
    val answer: String
)

@Composable
private fun localizedChangelog(): List<ReleaseNoteEntry> = listOf(
    ReleaseNoteEntry(
        version = "v19.0.0",
        dateLabel = stringResource(R.string.changelog_v19_tag),
        highlights = listOf(
            stringResource(R.string.changelog_v19_h1),
            stringResource(R.string.changelog_v19_h2),
            stringResource(R.string.changelog_v19_h3),
            stringResource(R.string.changelog_v19_h4),
            stringResource(R.string.changelog_v19_h5),
            stringResource(R.string.changelog_v19_h6),
            stringResource(R.string.changelog_v19_h7),
            stringResource(R.string.changelog_v19_h8)
        )
    ),
    ReleaseNoteEntry(
        version = "v18.0.0",
        dateLabel = stringResource(R.string.changelog_v18_tag),
        highlights = listOf(
            stringResource(R.string.changelog_v18_h1),
            stringResource(R.string.changelog_v18_h2),
            stringResource(R.string.changelog_v18_h3),
            stringResource(R.string.changelog_v18_h4),
            stringResource(R.string.changelog_v18_h5),
            stringResource(R.string.changelog_v18_h6)
        )
    ),
    ReleaseNoteEntry(
        version = "v16.0.0",
        dateLabel = stringResource(R.string.changelog_v16_tag),
        highlights = listOf(
            stringResource(R.string.changelog_v16_h1),
            stringResource(R.string.changelog_v16_h2)
        )
    ),
    ReleaseNoteEntry(
        version = "v15.0.0",
        dateLabel = stringResource(R.string.changelog_v15_tag),
        highlights = listOf(
            stringResource(R.string.changelog_v15_h1),
            stringResource(R.string.changelog_v15_h2)
        )
    ),
    ReleaseNoteEntry(
        version = "v14.0.0",
        dateLabel = stringResource(R.string.changelog_v14_tag),
        highlights = listOf(
            stringResource(R.string.changelog_v14_h1)
        )
    )
)

@Composable
private fun localizedFaqItems(): List<FaqEntry> = listOf(
    FaqEntry(
        question = stringResource(R.string.faq_q1),
        answer = stringResource(R.string.faq_a1)
    ),
    FaqEntry(
        question = stringResource(R.string.faq_q2),
        answer = stringResource(R.string.faq_a2)
    ),
    FaqEntry(
        question = stringResource(R.string.faq_q3),
        answer = stringResource(R.string.faq_a3)
    ),
    FaqEntry(
        question = stringResource(R.string.faq_q4),
        answer = stringResource(R.string.faq_a4)
    ),
    FaqEntry(
        question = stringResource(R.string.faq_q5),
        answer = stringResource(R.string.faq_a5)
    ),
    FaqEntry(
        question = stringResource(R.string.faq_q6),
        answer = stringResource(R.string.faq_a6)
    )
)

fun shareStudySetuApp(context: Context, shareText: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.app_name))
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.share_chooser_title))
        )
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val sections = listOf(
        InfoSection(
            title = stringResource(R.string.privacy_s1_title),
            body = stringResource(R.string.privacy_s1_body)
        ),
        InfoSection(
            title = stringResource(R.string.privacy_s2_title),
            body = stringResource(R.string.privacy_s2_body)
        ),
        InfoSection(
            title = stringResource(R.string.privacy_s3_title),
            body = stringResource(R.string.privacy_s3_body)
        ),
        InfoSection(
            title = stringResource(R.string.privacy_s4_title),
            body = stringResource(R.string.privacy_s4_body)
        )
    )
    StaticInfoScreen(
        title = stringResource(R.string.title_privacy),
        subtitle = stringResource(R.string.subtitle_privacy),
        sections = sections,
        onBack = onBack
    )
}

@Composable
fun TermsScreen(onBack: () -> Unit) {
    val sections = listOf(
        InfoSection(
            title = stringResource(R.string.terms_s1_title),
            body = stringResource(R.string.terms_s1_body)
        ),
        InfoSection(
            title = stringResource(R.string.terms_s2_title),
            body = stringResource(R.string.terms_s2_body)
        ),
        InfoSection(
            title = stringResource(R.string.terms_s3_title),
            body = stringResource(R.string.terms_s3_body)
        ),
        InfoSection(
            title = stringResource(R.string.terms_s4_title),
            body = stringResource(R.string.terms_s4_body)
        )
    )
    StaticInfoScreen(
        title = stringResource(R.string.title_terms),
        subtitle = stringResource(R.string.subtitle_terms),
        sections = sections,
        onBack = onBack
    )
}

@Composable
private fun StaticInfoScreen(
    title: String,
    subtitle: String,
    sections: List<InfoSection>,
    onBack: () -> Unit
) {
    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.md)
        ) {
            items(sections) { section ->
                StudyCard {
                    Text(
                        text = section.title.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(StudySpacing.sm))
                    Text(
                        text = section.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            item { Spacer(Modifier.height(StudySpacing.md)) }
        }
    }
}

@Composable
fun AboutScreen(
    availableUpdate: UpdateInfo?,
    onCheckForUpdates: suspend () -> UpdateInfo?,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenHelpFaq: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val feedback = LocalStudyFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val shareText = stringResource(R.string.share_app_text)
    val upToDateMsg = stringResource(R.string.update_up_to_date)

    var checking by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.title_about),
                subtitle = "StudySetu v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.md)
        ) {
            item {
                StudyCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "STUDYSETU",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    R.string.about_version_line,
                                    BuildConfig.VERSION_NAME,
                                    BuildConfig.VERSION_CODE
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(StudySpacing.sm))
                    Text(
                        text = stringResource(R.string.about_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(StudySpacing.md))
                    StudyLoadingButton(
                        isLoading = checking,
                        label = stringResource(R.string.action_check_updates),
                        loadingLabel = stringResource(R.string.update_checking),
                        onClick = {
                            checking = true
                            scope.launch {
                                val info = onCheckForUpdates()
                                checking = false
                                if (info != null) {
                                    feedback.playSuccess()
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.about_new_version_snackbar, info.latestTag)
                                    )
                                } else {
                                    feedback.playTap()
                                    snackbarHostState.showSnackbar(upToDateMsg)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (availableUpdate != null) {
                item {
                    StudyCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        borderColor = MaterialTheme.colorScheme.primary
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.update_banner_title).uppercase(Locale.getDefault()),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.height(StudySpacing.sm))
                        Text(
                            text = stringResource(R.string.update_banner_message, availableUpdate.latestTag),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(StudySpacing.md))
                        Button(
                            onClick = {
                                feedback.playTap()
                                runCatching { uriHandler.openUri(availableUpdate.downloadUrl) }
                            }
                        ) {
                            Text(stringResource(R.string.action_download))
                        }
                    }
                }
            }

            item {
                StudyCard {
                    Text(
                        text = stringResource(R.string.settings_support_title).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(StudySpacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(StudySpacing.sm)
                    ) {
                        OutlinedButton(
                            onClick = {
                                feedback.playTap()
                                runCatching { uriHandler.openUri(AppUpdateChecker.GITHUB_ISSUES_NEW_URL) }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.about_btn_bug),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                feedback.playTap()
                                runCatching { uriHandler.openUri(AppUpdateChecker.GITHUB_REPO_URL) }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.about_btn_rate),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                feedback.playTap()
                                shareStudySetuApp(context, shareText)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = stringResource(R.string.about_btn_share),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item {
                StudyCard {
                    Column(verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                        AboutLinkRow(
                            icon = Icons.Rounded.NewReleases,
                            label = stringResource(R.string.settings_whats_new),
                            onClick = onOpenWhatsNew
                        )
                        AboutLinkRow(
                            icon = Icons.Rounded.CloudSync,
                            label = stringResource(R.string.settings_help_faq),
                            onClick = onOpenHelpFaq
                        )
                        AboutLinkRow(
                            icon = Icons.Rounded.Policy,
                            label = stringResource(R.string.settings_privacy_policy),
                            onClick = onOpenPrivacy
                        )
                        AboutLinkRow(
                            icon = Icons.Rounded.Info,
                            label = stringResource(R.string.settings_terms),
                            onClick = onOpenTerms
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutLinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val feedback = LocalStudyFeedback.current
    OutlinedButton(
        onClick = {
            feedback.playTap()
            onClick()
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(StudySpacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun WhatsNewScreen(
    onBack: () -> Unit,
    entries: List<ReleaseNoteEntry>? = null
) {
    val displayEntries = entries ?: localizedChangelog()
    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.title_whats_new),
                subtitle = stringResource(R.string.subtitle_whats_new, BuildConfig.VERSION_NAME),
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.md)
        ) {
            items(displayEntries, key = { it.version }) { entry ->
                StudyCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = entry.version.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StudyBadge(
                            text = entry.dateLabel,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(StudySpacing.sm))
                    Column(verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)) {
                        entry.highlights.forEach { bullet ->
                            Text(
                                text = "• $bullet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(StudySpacing.md)) }
        }
    }
}

@Composable
fun HelpFaqScreen(
    onBack: () -> Unit,
    items: List<FaqEntry>? = null
) {
    val displayItems = items ?: localizedFaqItems()
    val expanded = remember { mutableStateMapOf<Int, Boolean>().apply { put(0, true) } }
    val feedback = LocalStudyFeedback.current

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.title_help_faq),
                subtitle = stringResource(R.string.subtitle_help_faq),
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(StudySpacing.md),
            verticalArrangement = Arrangement.spacedBy(StudySpacing.sm)
        ) {
            items(displayItems.size) { index ->
                val faq = displayItems[index]
                val isOpen = expanded[index] == true
                StudyCard(
                    onClick = {
                        feedback.playTap()
                        expanded[index] = !isOpen
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = faq.question,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isOpen) {
                                stringResource(R.string.cd_collapse_answer)
                            } else {
                                stringResource(R.string.cd_expand_answer)
                            },
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    AnimatedVisibility(visible = isOpen) {
                        Column {
                            Spacer(Modifier.height(StudySpacing.sm))
                            Text(
                                text = faq.answer,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(StudySpacing.md)) }
        }
    }
}
