package com.studysetu.app.ui.screens.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.util.AttendanceTrendPoint
import com.studysetu.app.util.OverallSyllabusProgress
import com.studysetu.app.util.QuizScoreBar
import com.studysetu.app.util.StudyToolsCalculators
import com.studysetu.app.util.SubjectStudyBar
import com.studysetu.app.util.SubjectSyllabusProgress
import com.studysetu.app.util.V7Calculators
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class AnalyticsUiState(
    val overallTargetPercent: Int = 75,
    val totalFocusMinutes: Int = 0,
    val studyBySubject: List<SubjectStudyBar> = emptyList(),
    val attendanceTrend: List<AttendanceTrendPoint> = emptyList(),
    val latestAttendancePercent: Float? = null,
    val syllabusBySubject: List<SubjectSyllabusProgress> = emptyList(),
    val overallSyllabus: OverallSyllabusProgress = OverallSyllabusProgress(0, 0),
    val quizScores: List<QuizScoreBar> = emptyList(),
    val avgQuizPercent: Float? = null
)

class AnalyticsViewModel(repository: StudyRepository) : ViewModel() {

    private val academicFlow = combine(
        repository.observeSubjects(),
        repository.observeSyllabusChapters(),
        repository.observeAllAttendanceRecords(),
        repository.overallTargetPercent
    ) { subjects, chapters, attendanceRecords, target ->
        AcademicBundle(subjects, chapters, attendanceRecords, target)
    }

    val uiState: StateFlow<AnalyticsUiState> = combine(
        academicFlow,
        repository.observeStudySessions(),
        repository.observeQuizzes()
    ) { academic, sessions, quizzes ->
        val (perSubjectSyllabus, overallSyllabus) = StudyToolsCalculators.summarizeSyllabus(
            academic.subjects,
            academic.chapters
        )
        val trend = V7Calculators.attendanceTrendPoints(academic.attendanceRecords)
        val scoreBars = V7Calculators.quizScoreBars(quizzes)

        AnalyticsUiState(
            overallTargetPercent = academic.target,
            totalFocusMinutes = sessions.sumOf { it.durationMinutes },
            studyBySubject = V7Calculators.studyMinutesBySubject(sessions),
            attendanceTrend = trend,
            latestAttendancePercent = trend.lastOrNull()?.cumulativePercent,
            syllabusBySubject = perSubjectSyllabus,
            overallSyllabus = overallSyllabus,
            quizScores = scoreBars,
            avgQuizPercent = V7Calculators.averageQuizPercent(scoreBars)
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AnalyticsUiState()
    )

    private data class AcademicBundle(
        val subjects: List<com.studysetu.app.data.local.entity.SubjectEntity>,
        val chapters: List<com.studysetu.app.data.local.entity.SyllabusChapterEntity>,
        val attendanceRecords: List<com.studysetu.app.data.local.entity.AttendanceRecordEntity>,
        val target: Int
    )
}
