package com.studysetu.app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.backup.BackupManager
import com.studysetu.app.backup.BackupValidationResult
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.ui.screens.notes.NotesViewModel
import com.studysetu.app.ui.screens.study.StudyViewModel
import com.studysetu.app.util.CustomPomodoroConfig
import com.studysetu.app.util.PomodoroMode
import com.studysetu.app.util.PomodoroPhase
import com.studysetu.app.util.V7Calculators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class V12FeaturesTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val activeViewModels = mutableListOf<ViewModel>()
    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var prefs: StudyPreferences
    private lateinit var repository: StudyRepository

    private fun <T : ViewModel> track(vm: T): T = vm.also { activeViewModels += it }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("studysetu_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = StudyPreferences(context)
        val scheduler = ReminderScheduler(context, db, prefs)
        repository = StudyRepository(db, prefs, scheduler)
    }

    @After
    fun tearDown() {
        runBlocking {
            activeViewModels.forEach { vm ->
                vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            }
            activeViewModels.clear()
        }
        Dispatchers.resetMain()
        db.close()
    }

    @Test
    fun revisionIntervalParser_handlesValidAndRejectsInvalidInputs() {
        assertEquals(listOf(1, 3, 7, 15), V7Calculators.parseRevisionIntervals("1, 3, 7, 15"))
        assertEquals(listOf(2, 5, 10), V7Calculators.parseRevisionIntervals("10 / 2  5, 2"))
        assertEquals("2 / 5 / 10 days", V7Calculators.formatRevisionIntervals(listOf(2, 5, 10)))

        assertNull(V7Calculators.parseRevisionIntervals(""))
        assertNull(V7Calculators.parseRevisionIntervals("0, 3, 7"))
        assertNull(V7Calculators.parseRevisionIntervals("1, 400"))
        assertNull(V7Calculators.parseRevisionIntervals("1, abc, 5"))
        assertNull(V7Calculators.parseRevisionIntervals("1,2,3,4,5,6,7,8,9"))
    }

    @Test
    fun customRevisionIntervals_driveScheduledRevisionCards() = runTest {
        val subjId = repository.addSubject("DBMS", "Teacher A", 4)
        val chId = repository.addSyllabusChapter(subjId, "Indexing")

        repository.setRevisionIntervals(listOf(2, 5, 12))
        assertEquals(listOf(2, 5, 12), repository.revisionIntervals.value)

        // Persisted across new StudyPreferences instance
        val reloaded = StudyPreferences(context)
        assertEquals(listOf(2, 5, 12), reloaded.revisionIntervals.value)

        repository.setSyllabusChapterDone(chId, true)
        val revisions = repository.observeRevisions().first().sortedBy { it.intervalDays }
        assertEquals(listOf(2, 5, 12), revisions.map { it.intervalDays })
        val today = LocalDate.now()
        assertEquals(today.plusDays(2).toEpochDay(), revisions[0].dueDateEpochDay)
        assertEquals(today.plusDays(5).toEpochDay(), revisions[1].dueDateEpochDay)
        assertEquals(today.plusDays(12).toEpochDay(), revisions[2].dueDateEpochDay)

        repository.resetRevisionIntervals()
        assertEquals(listOf(1, 3, 7, 15), repository.revisionIntervals.value)
    }

    @Test
    fun customPomodoroDurations_persistAndUpdateTimerState() = runBlocking {
        val clamped = CustomPomodoroConfig.validated(250, 0)
        assertEquals(CustomPomodoroConfig.MAX_FOCUS_MINUTES, clamped.focusMinutes)
        assertEquals(CustomPomodoroConfig.MIN_BREAK_MINUTES, clamped.breakMinutes)

        val vm = track(StudyViewModel(repository))
        vm.saveCustomDurations(35, 7)

        assertEquals(35, repository.customPomodoroConfig.value.focusMinutes)
        assertEquals(7, repository.customPomodoroConfig.value.breakMinutes)

        val reloaded = StudyPreferences(context)
        assertEquals(35, reloaded.customPomodoroConfig.value.focusMinutes)
        assertEquals(7, reloaded.customPomodoroConfig.value.breakMinutes)

        // Verify fresh VM picks up saved custom duration when switching to CUSTOM
        val vm2 = track(StudyViewModel(repository))
        vm2.selectMode(PomodoroMode.CUSTOM)
        val focusState = withTimeout(5_000) {
            vm2.uiState.first { it.timer.mode == PomodoroMode.CUSTOM }
        }
        assertEquals(35 * 60, focusState.timer.totalSeconds)
        vm2.skipPhase()
        val breakState = withTimeout(5_000) {
            vm2.uiState.first { it.timer.phase == PomodoroPhase.BREAK }
        }
        assertEquals(7 * 60, breakState.timer.totalSeconds)
    }

    @Test
    fun subjectNotes_crudCascadeAndBackupRoundTrip() = runBlocking {
        val s1 = repository.addSubject("Algorithms", "Teacher A", 4)
        val s2 = repository.addSubject("Networks", "Teacher B", 3)

        val n1 = repository.addSubjectNote(s1, "Sorting", "QuickSort average O(n log n)")
        repository.addSubjectNote(s2, "TCP", "Three-way handshake SYN, SYN-ACK, ACK")

        val all = repository.observeSubjectNotes().first()
        assertEquals(2, all.size)

        val note1 = all.first { it.id == n1 }
        repository.updateSubjectNote(note1.copy(content = "MergeSort worst O(n log n)"))
        assertTrue(
            repository.observeNotesForSubject(s1).first()[0].content.contains("MergeSort")
        )

        // Export & restore includes subject_notes
        val json = repository.exportBackupJson()
        val validation = BackupManager.validateBackupJson(json)
        assertTrue(validation is BackupValidationResult.Valid)
        val valid = validation as BackupValidationResult.Valid
        assertEquals(2, valid.summary.notesCount)

        // Deleting s2 cascades its note
        val subjects = repository.observeSubjects().first()
        repository.deleteSubject(subjects.first { it.id == s2 })
        assertEquals(1, repository.observeSubjectNotes().first().size)

        // Restore brings both notes back
        repository.restoreFromBackup(valid.payload)
        assertEquals(2, repository.observeSubjectNotes().first().size)

        // Verify NotesViewModel filters by search query inside note body
        val notesVm = track(NotesViewModel(repository))
        notesVm.updateSearchQuery("handshake")
        val filtered = withTimeout(5_000) {
            notesVm.uiState.first { it.searchQuery == "handshake" && it.notes.size == 1 }
        }
        assertEquals("TCP", filtered.notes[0].note.title)
    }

    @Test
    fun backupValidation_rejectsBrokenSubjectNoteReference() = runTest {
        val badJson = """{"app":"StudySetu","schemaVersion":1,"data":{"subjects":[{"id":1,"name":"OS"}],"subject_notes":[{"id":1,"subjectId":999,"title":"Bad","content":"X"}]}}"""
        val res = BackupManager.validateBackupJson(badJson)
        assertTrue(res is BackupValidationResult.Invalid)
        assertTrue((res as BackupValidationResult.Invalid).reason.contains("Broken reference", ignoreCase = true))
    }
}
