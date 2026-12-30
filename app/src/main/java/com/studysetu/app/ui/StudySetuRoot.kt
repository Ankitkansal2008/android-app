package com.studysetu.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.studysetu.app.BuildConfig
import com.studysetu.app.R
import com.studysetu.app.data.preferences.AppLanguage
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.feedback.LocalStudyFeedback
import com.studysetu.app.ui.components.StudyShortcutActions
import com.studysetu.app.ui.navigation.Destinations
import com.studysetu.app.ui.navigation.bottomNavItems
import com.studysetu.app.ui.screens.info.AboutScreen
import com.studysetu.app.ui.screens.info.HelpFaqScreen
import com.studysetu.app.ui.screens.info.PrivacyPolicyScreen
import com.studysetu.app.ui.screens.info.TermsScreen
import com.studysetu.app.ui.screens.info.WhatsNewScreen
import com.studysetu.app.ui.theme.ProvideAppLanguage
import com.studysetu.app.ui.theme.StudyBlueprint
import com.studysetu.app.ui.theme.blueprintBackground
import com.studysetu.app.updates.AppUpdateChecker
import java.util.Locale
import com.studysetu.app.ui.screens.analytics.AnalyticsScreen
import com.studysetu.app.ui.screens.analytics.AnalyticsViewModel
import com.studysetu.app.ui.screens.archive.SemesterArchiveScreen
import com.studysetu.app.ui.screens.archive.SemesterArchiveViewModel
import com.studysetu.app.ui.screens.attendance.AttendanceScreen
import com.studysetu.app.ui.screens.attendance.AttendanceViewModel
import com.studysetu.app.ui.screens.chat.DoubtChatScreen
import com.studysetu.app.ui.screens.chat.DoubtChatViewModel
import com.studysetu.app.ui.screens.exams.ExamsScreen
import com.studysetu.app.ui.screens.exams.ExamsViewModel
import com.studysetu.app.ui.screens.gpa.GpaScreen
import com.studysetu.app.ui.screens.gpa.GpaViewModel
import com.studysetu.app.ui.screens.home.HomeScreen
import com.studysetu.app.ui.screens.home.HomeViewModel
import com.studysetu.app.ui.screens.marks.MarksScreen
import com.studysetu.app.ui.screens.marks.MarksViewModel
import com.studysetu.app.ui.screens.notes.NoteTeachScreen
import com.studysetu.app.ui.screens.notes.NoteTeachViewModel
import com.studysetu.app.ui.screens.notes.NotesScreen
import com.studysetu.app.ui.screens.notes.NotesViewModel
import com.studysetu.app.ui.screens.practice.FlashcardStudyScreen
import com.studysetu.app.ui.screens.practice.PracticeHubScreen
import com.studysetu.app.ui.screens.practice.PracticeTab
import com.studysetu.app.ui.screens.practice.PracticeViewModel
import com.studysetu.app.ui.screens.practice.QuizPlayScreen
import com.studysetu.app.ui.screens.reminders.RemindersScreen
import com.studysetu.app.ui.screens.reminders.RemindersViewModel
import com.studysetu.app.ui.screens.revisions.RevisionsScreen
import com.studysetu.app.ui.screens.revisions.RevisionsViewModel
import com.studysetu.app.ui.screens.search.GlobalSearchScreen
import com.studysetu.app.ui.screens.search.GlobalSearchViewModel
import com.studysetu.app.ui.screens.settings.SettingsScreen
import com.studysetu.app.ui.screens.settings.SettingsViewModel
import com.studysetu.app.ui.screens.study.StudyScreen
import com.studysetu.app.ui.screens.study.StudyTabMode
import com.studysetu.app.ui.screens.study.StudyViewModel
import com.studysetu.app.ui.screens.studyplan.StudyPlanScreen
import com.studysetu.app.ui.screens.studyplan.StudyPlanViewModel
import com.studysetu.app.ui.screens.subjects.SubjectsScreen
import com.studysetu.app.ui.screens.subjects.SubjectsViewModel
import com.studysetu.app.ui.screens.tasks.TasksScreen
import com.studysetu.app.ui.screens.tasks.TasksViewModel
import com.studysetu.app.ui.screens.timetable.TimetableImportScreen
import com.studysetu.app.ui.screens.timetable.TimetableImportViewModel
import com.studysetu.app.ui.screens.timetable.TimetableScreen
import com.studysetu.app.ui.screens.timetable.TimetableViewModel

class StudyViewModelFactory<T : ViewModel>(
    private val creator: () -> T
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
}

@Composable
fun StudySetuRoot(
    repository: StudyRepository,
    shortcutAction: String? = null,
    onShortcutConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val feedback = LocalStudyFeedback.current
    val appLanguage by repository.appLanguage.collectAsState()

    var openAddTaskRequest by remember { mutableStateOf(false) }

    // Kept at root scope so an active Pomodoro timer keeps ticking when switching tabs
    val sharedStudyVm: StudyViewModel = viewModel(
        factory = StudyViewModelFactory { StudyViewModel(repository) }
    )
    // Shared across Practice hub, Quiz player, and Flashcard flip screens
    val sharedPracticeVm: PracticeViewModel = viewModel(
        factory = StudyViewModelFactory { PracticeViewModel(repository) }
    )

    val showBottomBar = currentRoute in bottomNavItems.map { it.destination.route }

    fun navigateTopLevel(destination: Destinations) {
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            StudyShortcutActions.ACTION_ADD_TASK -> {
                openAddTaskRequest = true
                navigateTopLevel(Destinations.Tasks)
                onShortcutConsumed()
            }
            StudyShortcutActions.ACTION_MARK_ATTENDANCE -> {
                navigateTopLevel(Destinations.Attendance)
                onShortcutConsumed()
            }
            StudyShortcutActions.ACTION_STUDY_TIMER -> {
                sharedStudyVm.setTabMode(StudyTabMode.TIMER)
                navigateTopLevel(Destinations.Study)
                onShortcutConsumed()
            }
            null -> Unit
            else -> onShortcutConsumed()
        }
    }

    fun navigateSecondary(destination: Destinations) {
        navController.navigate(destination.route) {
            launchSingleTop = true
        }
    }

    fun openPractice(tab: String = "quizzes", subject: String = "", chapter: String = "") {
        navController.navigate(Destinations.Practice.createRoute(tab, subject, chapter)) {
            launchSingleTop = true
        }
    }

    ProvideAppLanguage(language = AppLanguage.ENGLISH) {
    Scaffold(
        modifier = Modifier.blueprintBackground(),
        containerColor = Color.Transparent,
        bottomBar = {
            if (showBottomBar) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        thickness = StudyBlueprint.borderWidth,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        bottomNavItems.forEach { item ->
                            val selected = currentRoute == item.destination.route
                            val navLabel = when (item.destination) {
                                Destinations.Home -> stringResource(R.string.nav_home)
                                Destinations.Timetable -> stringResource(R.string.nav_timetable)
                                Destinations.Attendance -> stringResource(R.string.nav_attendance)
                                Destinations.Study -> stringResource(R.string.nav_study)
                                Destinations.Tasks -> stringResource(R.string.nav_tasks)
                                else -> item.destination.label
                            }
                            NavigationBarItem(
                                selected = selected,
                                alwaysShowLabel = true,
                                onClick = {
                                    feedback.playTap()
                                    navigateTopLevel(item.destination)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = navLabel
                                    )
                                },
                                label = {
                                    Text(
                                        text = navLabel.uppercase(Locale.getDefault()),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = androidx.compose.ui.unit.TextUnit(
                                                9.5f,
                                                androidx.compose.ui.unit.TextUnitType.Sp
                                            ),
                                            letterSpacing = androidx.compose.ui.unit.TextUnit(
                                                0f,
                                                androidx.compose.ui.unit.TextUnitType.Sp
                                            )
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destinations.Home.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                fadeIn(animationSpec = tween(220)) +
                    slideInHorizontally(animationSpec = tween(220)) { it / 16 }
            },
            exitTransition = {
                fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(200)) +
                    slideInHorizontally(animationSpec = tween(200)) { -it / 16 }
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(180)) +
                    slideOutHorizontally(animationSpec = tween(180)) { it / 16 }
            }
        ) {
            composable(Destinations.Home.route) {
                val vm: HomeViewModel = viewModel(
                    factory = StudyViewModelFactory { HomeViewModel(repository) }
                )
                val availableUpdate by repository.availableUpdate.collectAsState()
                val dismissedUpdateTag by repository.dismissedUpdateTag.collectAsState()
                val lastSeenVersionCode by repository.lastSeenVersionCode.collectAsState()
                val lastBackupAtMillis by repository.lastBackupAtMillis.collectAsState()
                val backupSnoozedUntilMillis by repository.backupSnoozedUntilMillis.collectAsState()
                val homeState by vm.uiState.collectAsState()
                val now = System.currentTimeMillis()
                val visibleUpdate = availableUpdate?.takeIf { it.latestTag != dismissedUpdateTag }
                val showWhatsNew = lastSeenVersionCode in 1 until BuildConfig.VERSION_CODE
                val showBackupReminder = AppUpdateChecker.isBackupReminderDue(
                    lastBackupMillis = lastBackupAtMillis,
                    hasData = homeState.hasSubjects,
                    snoozedUntilMillis = backupSnoozedUntilMillis,
                    nowMillis = now
                )
                HomeScreen(
                    viewModel = vm,
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenExams = { navigateSecondary(Destinations.Exams) },
                    onOpenGpa = { navigateSecondary(Destinations.Gpa) },
                    onOpenReminders = { navigateSecondary(Destinations.Reminders) },
                    onOpenStudyPlan = { navigateSecondary(Destinations.StudyPlan) },
                    onOpenPractice = { openPractice() },
                    onOpenRevisions = { navigateSecondary(Destinations.Revisions) },
                    onOpenAnalytics = { navigateSecondary(Destinations.Analytics) },
                    onOpenDoubtChat = { navigateSecondary(Destinations.DoubtChat) },
                    onOpenMarks = { navigateSecondary(Destinations.Marks) },
                    onOpenSemesterArchive = { navigateSecondary(Destinations.SemesterArchive) },
                    onOpenNotes = { navigateSecondary(Destinations.Notes) },
                    onOpenGlobalSearch = { navigateSecondary(Destinations.GlobalSearch) },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) },
                    onOpenAchievements = { navigateSecondary(Destinations.Achievements) },
                    onOpenTimetable = { navigateTopLevel(Destinations.Timetable) },
                    onOpenAttendance = { navigateTopLevel(Destinations.Attendance) },
                    onOpenStudy = { navigateTopLevel(Destinations.Study) },
                    onOpenTasks = { navigateTopLevel(Destinations.Tasks) },
                    availableUpdate = visibleUpdate,
                    onDismissUpdate = { tag -> repository.dismissUpdateTag(tag) },
                    showWhatsNewBanner = showWhatsNew,
                    onOpenWhatsNew = {
                        repository.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                        navigateSecondary(Destinations.WhatsNew)
                    },
                    onDismissWhatsNew = {
                        repository.setLastSeenVersionCode(BuildConfig.VERSION_CODE)
                    },
                    showBackupReminder = showBackupReminder,
                    onSnoozeBackupReminder = { repository.snoozeBackupReminder() }
                )
            }

            composable(Destinations.Timetable.route) { entry ->
                val vm: TimetableViewModel = viewModel(
                    factory = StudyViewModelFactory { TimetableViewModel(repository) }
                )
                val importMsg by entry.savedStateHandle
                    .getStateFlow<String?>("import_message", null)
                    .collectAsState()
                TimetableScreen(
                    viewModel = vm,
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenExams = { navigateSecondary(Destinations.Exams) },
                    onOpenGpa = { navigateSecondary(Destinations.Gpa) },
                    onOpenReminders = { navigateSecondary(Destinations.Reminders) },
                    onOpenStudyPlan = { navigateSecondary(Destinations.StudyPlan) },
                    onOpenPractice = { openPractice() },
                    onOpenRevisions = { navigateSecondary(Destinations.Revisions) },
                    onOpenAnalytics = { navigateSecondary(Destinations.Analytics) },
                    onOpenDoubtChat = { navigateSecondary(Destinations.DoubtChat) },
                    onOpenMarks = { navigateSecondary(Destinations.Marks) },
                    onOpenSemesterArchive = { navigateSecondary(Destinations.SemesterArchive) },
                    onOpenNotes = { navigateSecondary(Destinations.Notes) },
                    onOpenGlobalSearch = { navigateSecondary(Destinations.GlobalSearch) },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) },
                    onImportTimetable = { navigateSecondary(Destinations.TimetableImport) },
                    importMessage = importMsg,
                    onImportMessageConsumed = {
                        entry.savedStateHandle["import_message"] = null
                    }
                )
            }

            composable(Destinations.TimetableImport.route) {
                val vm: TimetableImportViewModel = viewModel(
                    factory = StudyViewModelFactory { TimetableImportViewModel(repository) }
                )
                TimetableImportScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onSaved = { savedClasses, createdSubjects ->
                        val msg = buildString {
                            append("Imported $savedClasses ${if (savedClasses == 1) "class" else "classes"}")
                            if (createdSubjects > 0) {
                                append(" ($createdSubjects new ${if (createdSubjects == 1) "subject" else "subjects"})")
                            }
                        }
                        navController.previousBackStackEntry?.savedStateHandle?.set("import_message", msg)
                        navController.popBackStack()
                    },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(Destinations.Attendance.route) {
                val vm: AttendanceViewModel = viewModel(
                    factory = StudyViewModelFactory { AttendanceViewModel(repository) }
                )
                AttendanceScreen(
                    viewModel = vm,
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenExams = { navigateSecondary(Destinations.Exams) },
                    onOpenGpa = { navigateSecondary(Destinations.Gpa) },
                    onOpenReminders = { navigateSecondary(Destinations.Reminders) },
                    onOpenStudyPlan = { navigateSecondary(Destinations.StudyPlan) },
                    onOpenPractice = { openPractice() },
                    onOpenRevisions = { navigateSecondary(Destinations.Revisions) },
                    onOpenAnalytics = { navigateSecondary(Destinations.Analytics) },
                    onOpenDoubtChat = { navigateSecondary(Destinations.DoubtChat) },
                    onOpenMarks = { navigateSecondary(Destinations.Marks) },
                    onOpenSemesterArchive = { navigateSecondary(Destinations.SemesterArchive) },
                    onOpenNotes = { navigateSecondary(Destinations.Notes) },
                    onOpenGlobalSearch = { navigateSecondary(Destinations.GlobalSearch) },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(Destinations.Study.route) {
                StudyScreen(
                    viewModel = sharedStudyVm,
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenExams = { navigateSecondary(Destinations.Exams) },
                    onOpenGpa = { navigateSecondary(Destinations.Gpa) },
                    onOpenReminders = { navigateSecondary(Destinations.Reminders) },
                    onOpenStudyPlan = { navigateSecondary(Destinations.StudyPlan) },
                    onOpenPractice = { tab, subject, chapter -> openPractice(tab, subject, chapter) },
                    onOpenRevisions = { navigateSecondary(Destinations.Revisions) },
                    onOpenAnalytics = { navigateSecondary(Destinations.Analytics) },
                    onOpenDoubtChat = { navigateSecondary(Destinations.DoubtChat) },
                    onOpenMarks = { navigateSecondary(Destinations.Marks) },
                    onOpenSemesterArchive = { navigateSecondary(Destinations.SemesterArchive) },
                    onOpenNotes = { navigateSecondary(Destinations.Notes) },
                    onOpenGlobalSearch = { navigateSecondary(Destinations.GlobalSearch) },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(Destinations.Tasks.route) {
                val vm: TasksViewModel = viewModel(
                    factory = StudyViewModelFactory { TasksViewModel(repository) }
                )
                TasksScreen(
                    viewModel = vm,
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenExams = { navigateSecondary(Destinations.Exams) },
                    onOpenGpa = { navigateSecondary(Destinations.Gpa) },
                    onOpenReminders = { navigateSecondary(Destinations.Reminders) },
                    onOpenStudyPlan = { navigateSecondary(Destinations.StudyPlan) },
                    onOpenPractice = { openPractice() },
                    onOpenRevisions = { navigateSecondary(Destinations.Revisions) },
                    onOpenAnalytics = { navigateSecondary(Destinations.Analytics) },
                    onOpenDoubtChat = { navigateSecondary(Destinations.DoubtChat) },
                    onOpenMarks = { navigateSecondary(Destinations.Marks) },
                    onOpenSemesterArchive = { navigateSecondary(Destinations.SemesterArchive) },
                    onOpenNotes = { navigateSecondary(Destinations.Notes) },
                    onOpenGlobalSearch = { navigateSecondary(Destinations.GlobalSearch) },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) },
                    openAddDialogRequest = openAddTaskRequest,
                    onAddDialogRequestConsumed = { openAddTaskRequest = false }
                )
            }

            composable(Destinations.Subjects.route) {
                val vm: SubjectsViewModel = viewModel(
                    factory = StudyViewModelFactory { SubjectsViewModel(repository) }
                )
                SubjectsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Destinations.Exams.route) {
                val vm: ExamsViewModel = viewModel(
                    factory = StudyViewModelFactory { ExamsViewModel(repository) }
                )
                ExamsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) }
                )
            }

            composable(Destinations.Gpa.route) {
                val vm: GpaViewModel = viewModel(
                    factory = StudyViewModelFactory { GpaViewModel(repository) }
                )
                GpaScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Destinations.Reminders.route) {
                val vm: RemindersViewModel = viewModel(
                    factory = StudyViewModelFactory { RemindersViewModel(repository) }
                )
                ProvideAppLanguage(language = appLanguage) {
                    RemindersScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(Destinations.StudyPlan.route) {
                val vm: StudyPlanViewModel = viewModel(
                    factory = StudyViewModelFactory { StudyPlanViewModel(repository) }
                )
                StudyPlanScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(
                route = Destinations.Practice.route,
                arguments = listOf(
                    navArgument("tab") { type = NavType.StringType; defaultValue = "quizzes" },
                    navArgument("subject") { type = NavType.StringType; defaultValue = "" },
                    navArgument("chapter") { type = NavType.StringType; defaultValue = "" }
                )
            ) { entry ->
                val tabArg = entry.arguments?.getString("tab").orEmpty()
                val subjectArg = entry.arguments?.getString("subject").orEmpty()
                val chapterArg = entry.arguments?.getString("chapter").orEmpty()
                val initialTab = if (tabArg.equals("flashcards", ignoreCase = true)) {
                    PracticeTab.FLASHCARDS
                } else {
                    PracticeTab.QUIZZES
                }

                PracticeHubScreen(
                    viewModel = sharedPracticeVm,
                    initialTab = initialTab,
                    initialSubject = subjectArg,
                    initialChapter = chapterArg,
                    onBack = { navController.popBackStack() },
                    onOpenQuiz = { quizId ->
                        navController.navigate(Destinations.QuizPlay.createRoute(quizId))
                    },
                    onOpenDeck = { deckId ->
                        navController.navigate(Destinations.FlashcardStudy.createRoute(deckId))
                    },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(
                route = Destinations.QuizPlay.route,
                arguments = listOf(navArgument("quizId") { type = NavType.LongType })
            ) { entry ->
                val quizId = entry.arguments?.getLong("quizId") ?: -1L
                QuizPlayScreen(
                    quizId = quizId,
                    viewModel = sharedPracticeVm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Destinations.FlashcardStudy.route,
                arguments = listOf(navArgument("deckId") { type = NavType.LongType })
            ) { entry ->
                val deckId = entry.arguments?.getLong("deckId") ?: -1L
                FlashcardStudyScreen(
                    deckId = deckId,
                    viewModel = sharedPracticeVm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Destinations.Revisions.route) {
                val vm: RevisionsViewModel = viewModel(
                    factory = StudyViewModelFactory { RevisionsViewModel(repository) }
                )
                RevisionsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSyllabus = {
                        sharedStudyVm.setTabMode(StudyTabMode.SYLLABUS)
                        navigateTopLevel(Destinations.Study)
                    }
                )
            }

            composable(Destinations.Analytics.route) {
                val vm: AnalyticsViewModel = viewModel(
                    factory = StudyViewModelFactory { AnalyticsViewModel(repository) }
                )
                AnalyticsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Destinations.DoubtChat.route) {
                val vm: DoubtChatViewModel = viewModel(
                    factory = StudyViewModelFactory { DoubtChatViewModel(repository) }
                )
                DoubtChatScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(Destinations.Marks.route) {
                val vm: MarksViewModel = viewModel(
                    factory = StudyViewModelFactory { MarksViewModel(repository) }
                )
                MarksScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) }
                )
            }

            composable(Destinations.SemesterArchive.route) {
                val vm: SemesterArchiveViewModel = viewModel(
                    factory = StudyViewModelFactory { SemesterArchiveViewModel(repository) }
                )
                SemesterArchiveScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Destinations.Notes.route) {
                val vm: NotesViewModel = viewModel(
                    factory = StudyViewModelFactory { NotesViewModel(repository) }
                )
                NotesScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenQuiz = { quizId ->
                        navController.navigate(Destinations.QuizPlay.createRoute(quizId))
                    },
                    onOpenDeck = { deckId ->
                        navController.navigate(Destinations.FlashcardStudy.createRoute(deckId))
                    },
                    onOpenNoteTeach = { noteId ->
                        navController.navigate(Destinations.NoteTeach.createRoute(noteId))
                    },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(
                route = Destinations.NoteTeach.route,
                arguments = listOf(navArgument("noteId") { type = NavType.LongType })
            ) { entry ->
                val noteId = entry.arguments?.getLong("noteId") ?: -1L
                val vm: NoteTeachViewModel = viewModel(
                    factory = StudyViewModelFactory { NoteTeachViewModel(noteId, repository) }
                )
                NoteTeachScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenQuiz = { quizId ->
                        navController.navigate(Destinations.QuizPlay.createRoute(quizId))
                    },
                    onOpenDeck = { deckId ->
                        navController.navigate(Destinations.FlashcardStudy.createRoute(deckId))
                    },
                    onOpenSettings = { navigateSecondary(Destinations.Settings) }
                )
            }

            composable(Destinations.GlobalSearch.route) {
                val vm: GlobalSearchViewModel = viewModel(
                    factory = StudyViewModelFactory { GlobalSearchViewModel(repository) }
                )
                GlobalSearchScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSubjects = { navigateSecondary(Destinations.Subjects) },
                    onOpenTasks = { navigateTopLevel(Destinations.Tasks) },
                    onOpenNotes = { navigateSecondary(Destinations.Notes) },
                    onOpenExams = { navigateSecondary(Destinations.Exams) }
                )
            }

            composable(Destinations.Settings.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = StudyViewModelFactory { SettingsViewModel(repository) }
                )
                ProvideAppLanguage(language = appLanguage) {
                    SettingsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenPrivacy = { navigateSecondary(Destinations.PrivacyPolicy) },
                        onOpenTerms = { navigateSecondary(Destinations.Terms) },
                        onOpenAbout = { navigateSecondary(Destinations.About) },
                        onOpenWhatsNew = { navigateSecondary(Destinations.WhatsNew) },
                        onOpenHelpFaq = { navigateSecondary(Destinations.HelpFaq) }
                    )
                }
            }

            composable(Destinations.PrivacyPolicy.route) {
                ProvideAppLanguage(language = appLanguage) {
                    PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                }
            }

            composable(Destinations.Terms.route) {
                ProvideAppLanguage(language = appLanguage) {
                    TermsScreen(onBack = { navController.popBackStack() })
                }
            }

            composable(Destinations.About.route) {
                val availableUpdate by repository.availableUpdate.collectAsState()
                ProvideAppLanguage(language = appLanguage) {
                    AboutScreen(
                        availableUpdate = availableUpdate,
                        onCheckForUpdates = { repository.checkForUpdates(force = true) },
                        onOpenPrivacy = { navigateSecondary(Destinations.PrivacyPolicy) },
                        onOpenTerms = { navigateSecondary(Destinations.Terms) },
                        onOpenWhatsNew = { navigateSecondary(Destinations.WhatsNew) },
                        onOpenHelpFaq = { navigateSecondary(Destinations.HelpFaq) },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(Destinations.WhatsNew.route) {
                ProvideAppLanguage(language = appLanguage) {
                    WhatsNewScreen(onBack = { navController.popBackStack() })
                }
            }

            composable(Destinations.HelpFaq.route) {
                ProvideAppLanguage(language = appLanguage) {
                    HelpFaqScreen(onBack = { navController.popBackStack() })
                }
            }

            composable(Destinations.Achievements.route) {
                com.studysetu.app.ui.screens.achievements.AchievementsScreen(
                    repository = repository,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
    }
}
