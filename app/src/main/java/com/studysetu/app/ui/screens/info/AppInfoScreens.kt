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

val studySetuChangelog: List<ReleaseNoteEntry> = listOf(
    ReleaseNoteEntry(
        version = "v18.0.0",
        dateLabel = "ESSENTIALS",
        highlights = listOf(
            "Daily in-app GitHub release update check with download banner",
            "Privacy Policy, Terms of Use, About, What's New & Help / FAQ screens",
            "Delete cloud account option in Settings (local data stays safe)",
            "Hindi / English live language toggle in Settings",
            "Report a bug (GitHub Issues), Rate / Share app, accessibility polish",
            "14-day JSON backup reminder banner"
        )
    ),
    ReleaseNoteEntry(
        version = "v17.0.0",
        dateLabel = "POLISH",
        highlights = listOf(
            "4-slide first-launch onboarding with notification explanation",
            "Synthesised sound effects & haptics toggleable in Settings",
            "Shimmer skeletons, AI generation banners, smooth motion & pull-to-refresh",
            "Blueprint adaptive icon, splash screen & long-press app shortcuts"
        )
    ),
    ReleaseNoteEntry(
        version = "v16.0.0",
        dateLabel = "BLUEPRINT",
        highlights = listOf(
            "Light & dark Blueprint drafting grid (60dp cells, 1dp lines)",
            "4dp crisp corners, 1dp borders, Barlow Condensed headings & monospace labels"
        )
    ),
    ReleaseNoteEntry(
        version = "v15.0.0",
        dateLabel = "DESIGN SYSTEM",
        highlights = listOf(
            "Unified 8/16/24dp spacing scale, Material Rounded icons only",
            "Loading, empty & error states across all list screens"
        )
    ),
    ReleaseNoteEntry(
        version = "v14.0.0",
        dateLabel = "SHARE & SEARCH",
        highlights = listOf(
            "Weekly timetable PNG export, Google Calendar .ics sync & global offline search"
        )
    )
)

val studySetuFaqItems: List<FaqEntry> = listOf(
    FaqEntry(
        question = "Does StudySetu work offline without login?",
        answer = "Yes. Subjects, timetable, attendance, exams, tasks, notes, marks, GPA, Pomodoro sessions, quizzes, flashcards, revisions, and saved chats are all stored locally in Room on your device. No account is needed."
    ),
    FaqEntry(
        question = "How does the Attendance Skip Calculator work?",
        answer = "Set your target percentage (default 75%) overall or per subject. When you are above target, StudySetu computes how many consecutive classes you can skip without dropping below target. When below target, it shows how many classes you must attend in a row to recover."
    ),
    FaqEntry(
        question = "How do AI features work & what is the daily limit?",
        answer = "AI features use Gemini only when you tap an AI action. If you paste your own free Google AI Studio key in Settings, requests go directly to Gemini. Otherwise, requests go via the Cloudflare Worker proxy (25 free requests per device per UTC day)."
    ),
    FaqEntry(
        question = "What happens when I delete my Supabase account?",
        answer = "Deleting your cloud account removes your synced rows from Supabase and signs you out. All local data on your phone stays completely safe."
    ),
    FaqEntry(
        question = "How do I back up and restore my data?",
        answer = "Open Settings → Backup & Restore → Export JSON to save a full backup file. Use Import JSON to validate and restore it later. StudySetu reminds you gently if it has been 14+ days since your last export."
    ),
    FaqEntry(
        question = "Why are reminders delayed on some phones?",
        answer = "Some Android skins pause background alarms to save battery. Keep notification permission enabled and allow unrestricted battery usage in Android App Info if alerts arrive late."
    )
)

fun shareStudySetuApp(context: Context, shareText: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "StudySetu")
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share StudySetu"))
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val sections = remember {
        listOf(
            InfoSection(
                title = "Data stored on your device",
                body = "StudySetu stores your subjects, timetable, attendance records, exams, tasks, notes, attached files, extracted document text, internal marks, SGPA/CGPA entries, Pomodoro sessions, syllabus chapters, quizzes, flashcards, revisions, and AI doubt chat history locally in Room and app-private storage. By default, nothing leaves your phone."
            ),
            InfoSection(
                title = "Optional Supabase cloud sync",
                body = "Account login is optional. If you sign in with email and password in Settings, the same study records are synced to your private Supabase database rows linked to your user_id. Every table enforces Row Level Security so only your authenticated account can read or write your rows. You can sign out or delete your cloud account anytime."
            ),
            InfoSection(
                title = "AI requests via Gemini",
                body = "When you explicitly trigger an AI action (timetable import, study plan, quiz, flashcards, note tutor, or doubt chat), the relevant prompt or selected note/image pages are sent to the Google Gemini API. If you save your own API key in Settings, requests go directly to Gemini; otherwise, they go through the StudySetu Cloudflare Worker proxy, which tracks only a daily request count per anonymous device ID (25/day limit) without logging prompts or keys."
            ),
            InfoSection(
                title = "No ads or tracking",
                body = "StudySetu contains zero ads, zero third-party analytics SDKs, and zero background tracking. Update checks contact only GitHub's public releases API once per day to compare the latest release tag with your installed version."
            )
        )
    }
    StaticInfoScreen(
        title = stringResource(R.string.title_privacy),
        subtitle = "Offline-first · Zero ads · Updated Dec 2026",
        sections = sections,
        onBack = onBack
    )
}

@Composable
fun TermsScreen(onBack: () -> Unit) {
    val sections = remember {
        listOf(
            InfoSection(
                title = "Using StudySetu",
                body = "StudySetu is provided as a free offline-first study planner for students. You are responsible for verifying exam dates, attendance requirements, and grades against your official college records."
            ),
            InfoSection(
                title = "AI-generated content",
                body = "Timetable imports, study plans, quizzes, flashcards, and doubt answers generated by Gemini may occasionally contain errors. Always review previews before saving and cross-check academic explanations with your textbook or faculty."
            ),
            InfoSection(
                title = "Your data & backups",
                body = "You retain full ownership of everything you add to StudySetu. We recommend exporting regular JSON backups from Settings, especially before uninstalling or switching phones."
            ),
            InfoSection(
                title = "Optional cloud services",
                body = "Cloud sync (Supabase) and the free AI proxy (Cloudflare Worker) are provided on a best-effort basis and may enforce daily limits or experience downtime. Core offline features continue working regardless."
            )
        )
    }
    StaticInfoScreen(
        title = stringResource(R.string.title_terms),
        subtitle = "StudySetu usage terms",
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
                                text = "VERSION ${BuildConfig.VERSION_NAME} · BUILD ${BuildConfig.VERSION_CODE}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(Modifier.height(StudySpacing.sm))
                    Text(
                        text = "Offline-first study planner built for Indian college students with Blueprint design, attendance math, timetable tools, Pomodoro timer, notes, and optional Gemini AI & Supabase sync.",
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
                                    snackbarHostState.showSnackbar("New version available: ${info.latestTag}")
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
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Bug", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                feedback.playTap()
                                runCatching { uriHandler.openUri(AppUpdateChecker.GITHUB_REPO_URL) }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Rate", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                feedback.playTap()
                                shareStudySetuApp(context, shareText)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Share", style = MaterialTheme.typography.labelLarge)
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
    entries: List<ReleaseNoteEntry> = studySetuChangelog
) {
    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.title_whats_new),
                subtitle = "Current: v${BuildConfig.VERSION_NAME}",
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
            items(entries, key = { it.version }) { entry ->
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
    items: List<FaqEntry> = studySetuFaqItems
) {
    val expanded = remember { mutableStateMapOf<Int, Boolean>().apply { put(0, true) } }
    val feedback = LocalStudyFeedback.current

    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        topBar = {
            StudyBackTopBar(
                title = stringResource(R.string.title_help_faq),
                subtitle = "Common questions & tips",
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
            items(items.size) { index ->
                val faq = items[index]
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
                            contentDescription = if (isOpen) "Collapse answer" else "Expand answer",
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
