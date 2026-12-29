package com.studysetu.app.ui.navigation

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Destinations(val route: String, val label: String) {
    data object Home : Destinations("home", "Home")
    data object Timetable : Destinations("timetable", "Timetable")
    data object Attendance : Destinations("attendance", "Attendance")
    data object Study : Destinations("study", "Study")
    data object Tasks : Destinations("tasks", "Tasks")
    data object Subjects : Destinations("subjects", "Subjects")
    data object Exams : Destinations("exams", "Exams")
    data object Gpa : Destinations("gpa", "SGPA / CGPA")
    data object Reminders : Destinations("reminders", "Reminders")
    data object TimetableImport : Destinations("timetable_import", "Import timetable")
    data object StudyPlan : Destinations("study_plan", "Study Plan")
    data object Revisions : Destinations("revisions", "Revisions")
    data object Analytics : Destinations("analytics", "Analytics")
    data object DoubtChat : Destinations("doubt_chat", "AI Doubt Chat")
    data object Marks : Destinations("marks", "Internal Marks")
    data object SemesterArchive : Destinations("semester_archive", "Semester Archive")
    data object Notes : Destinations("notes", "Notes")
    data object GlobalSearch : Destinations("global_search", "Search")
    data object Settings : Destinations("settings", "Settings")

    data object Practice : Destinations(
        "practice?tab={tab}&subject={subject}&chapter={chapter}",
        "Quiz & Flashcards"
    ) {
        fun createRoute(
            tab: String = "quizzes",
            subject: String = "",
            chapter: String = ""
        ): String {
            return "practice?tab=${Uri.encode(tab)}&subject=${Uri.encode(subject)}&chapter=${Uri.encode(chapter)}"
        }
    }

    data object QuizPlay : Destinations("quiz_play/{quizId}", "Quiz") {
        fun createRoute(quizId: Long): String = "quiz_play/$quizId"
    }

    data object FlashcardStudy : Destinations("flashcard_study/{deckId}", "Flashcards") {
        fun createRoute(deckId: Long): String = "flashcard_study/$deckId"
    }

    data object NoteTeach : Destinations("note_teach/{noteId}", "AI Teach") {
        fun createRoute(noteId: Long): String = "note_teach/$noteId"
    }
}

data class BottomNavItem(
    val destination: Destinations,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

val bottomNavItems = listOf(
    BottomNavItem(
        destination = Destinations.Home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    BottomNavItem(
        destination = Destinations.Timetable,
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth
    ),
    BottomNavItem(
        destination = Destinations.Attendance,
        selectedIcon = Icons.Rounded.CheckCircle,
        unselectedIcon = Icons.Outlined.CheckCircle
    ),
    BottomNavItem(
        destination = Destinations.Study,
        selectedIcon = Icons.Rounded.Timer,
        unselectedIcon = Icons.Outlined.Timer
    ),
    BottomNavItem(
        destination = Destinations.Tasks,
        selectedIcon = Icons.Rounded.TaskAlt,
        unselectedIcon = Icons.Outlined.TaskAlt
    )
)
