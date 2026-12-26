package com.studysetu.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatRole
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.FlashcardStatus
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.importer.ImportedClassDraft
import com.studysetu.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomDaosTest {

    private lateinit var context: Context
    private lateinit var db: StudySetuDatabase
    private lateinit var repository: StudyRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, StudySetuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = StudyPreferences(context)
        val scheduler = ReminderScheduler(context, db, prefs)
        repository = StudyRepository(db, prefs, scheduler)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun subjectDao_crudAndTargetUpdate() = runTest {
        val dao = db.subjectDao()
        assertEquals(0, dao.count())

        val id = dao.insert(SubjectEntity(name = "Subject 1", teacher = "Prof. Teacher A", credits = 4))
        assertEquals(1, dao.count())

        dao.updateTargetPercentage(id, 85)
        var list = dao.observeAll().first()
        assertEquals(85, list.first().targetPercentage)

        dao.update(list.first().copy(name = "Discrete Maths", credits = 3))
        list = dao.getAll()
        assertEquals("Discrete Maths", list.first().name)
        assertEquals(3, list.first().credits)

        dao.delete(list.first())
        assertEquals(0, dao.count())
    }

    @Test
    fun timetableDao_crudAndSubjectJoin() = runTest {
        val subjectId = db.subjectDao().insert(SubjectEntity(name = "Subject 1 Lab", teacher = "Dr. Teacher B", credits = 2))
        val dao = db.timetableDao()

        val entryId = dao.insert(
            TimetableEntryEntity(
                subjectId = subjectId,
                dayOfWeek = 1,
                startMinutes = 10 * 60 + 30,
                endMinutes = 11 * 60 + 30,
                room = "Lab-2"
            )
        )

        val mon = dao.observeByDay(1).first()
        assertEquals(1, mon.size)
        assertEquals("Subject 1 Lab", mon[0].subjectName)
        assertEquals("Dr. Teacher B", mon[0].teacherName)

        val single = dao.getByIdWithSubject(entryId)
        assertNotNull(single)
        assertEquals("Lab-2", single?.entry?.room)

        dao.update(single!!.entry.copy(room = "Lab-3"))
        assertEquals("Lab-3", dao.getByIdWithSubject(entryId)?.entry?.room)

        dao.delete(single.entry)
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun attendanceDao_summaryUniqueDateAndDelete() = runTest {
        val subjectId = db.subjectDao().insert(SubjectEntity(name = "Subject 1", teacher = "", credits = 4))
        val dao = db.attendanceDao()
        val day1 = LocalDate.of(2026, 1, 14).toEpochDay()
        val day2 = LocalDate.of(2026, 1, 15).toEpochDay()

        dao.insert(AttendanceRecordEntity(subjectId = subjectId, dateEpochDay = day1, isPresent = true))
        val secondId = dao.insert(AttendanceRecordEntity(subjectId = subjectId, dateEpochDay = day2, isPresent = false))
        // Replacing same (subjectId, dateEpochDay) keeps row count at 2 (unique index)
        dao.insert(AttendanceRecordEntity(subjectId = subjectId, dateEpochDay = day2, isPresent = true))

        val records = dao.observeBySubject(subjectId).first()
        assertEquals(2, records.size)
        assertEquals(2, dao.observeSubjectSummaries().first().first().presentCount)
        assertEquals(2, dao.observeSubjectSummaries().first().first().totalCount)
        assertEquals(1, dao.observeByDate(day2).first().size)
        assertNotNull(dao.getBySubjectAndDate(subjectId, day2))

        val byId = dao.getBySubjectAndDate(subjectId, day2)!!
        dao.update(byId.copy(isPresent = false))
        assertFalse(dao.getById(byId.id)!!.isPresent)

        dao.deleteById(byId.id)
        assertEquals(1, dao.observeAll().first().size)
        assertNull(dao.getById(secondId))
    }

    @Test
    fun examDao_crudAndObserveNextExamSkipsPast() = runTest {
        val subjectId = db.subjectDao().insert(SubjectEntity(name = "OS", teacher = "", credits = 4))
        val dao = db.examDao()
        val today = LocalDate.of(2026, 1, 15)

        dao.insert(ExamEntity(subjectId = subjectId, dateEpochDay = today.minusDays(3).toEpochDay(), type = ExamType.INTERNAL))
        val nextId = dao.insert(ExamEntity(subjectId = subjectId, dateEpochDay = today.plusDays(4).toEpochDay(), type = ExamType.END_SEM))

        val next = dao.observeNextExam(today.toEpochDay()).first()
        assertNotNull(next)
        assertEquals(nextId, next?.exam?.id)
        assertEquals(1, dao.getUpcomingWithSubject(today.toEpochDay()).size)
        assertEquals(2, dao.observeAll().first().size)

        dao.update(next!!.exam.copy(type = ExamType.INTERNAL))
        assertEquals(ExamType.INTERNAL, dao.getByIdWithSubject(nextId)?.exam?.type)

        dao.delete(next.exam)
        assertNull(dao.observeNextExam(today.toEpochDay()).first())
    }

    @Test
    fun taskDao_crudSetDoneAndPending() = runTest {
        val subjectId = db.subjectDao().insert(SubjectEntity(name = "CN", teacher = "", credits = 3))
        val dao = db.taskDao()
        val today = LocalDate.of(2026, 1, 15)

        val taskId = dao.insert(
            TaskEntity(
                title = "Lab File",
                subjectId = subjectId,
                dueDateEpochDay = today.plusDays(1).toEpochDay(),
                isDone = false
            )
        )
        assertEquals(1, dao.getPendingWithSubject(today.toEpochDay()).size)

        dao.setDone(taskId, true)
        assertTrue(dao.getPendingWithSubject(today.toEpochDay()).isEmpty())
        assertTrue(dao.getByIdWithSubject(taskId)!!.task.isDone)

        val entity = dao.getByIdWithSubject(taskId)!!.task
        dao.update(entity.copy(title = "Final Lab File"))
        assertEquals("Final Lab File", dao.observeAll().first().first().task.title)

        dao.delete(entity)
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun gpaDao_crudAndBulkInsert() = runTest {
        val dao = db.gpaDao()
        val id = dao.insert(GpaEntryEntity(semester = 1, subjectName = "Maths", credits = 4, gradeLabel = "O", gradePoint = 10))
        dao.insertAll(
            listOf(
                GpaEntryEntity(semester = 1, subjectName = "Physics", credits = 3, gradeLabel = "A+", gradePoint = 9),
                GpaEntryEntity(semester = 2, subjectName = "DSA", credits = 4, gradeLabel = "A", gradePoint = 8)
            )
        )
        assertEquals(3, dao.count())
        assertEquals(2, dao.observeBySemester(1).first().size)

        val first = dao.observeAll().first().first { it.id == id }
        dao.update(first.copy(gradeLabel = "A+", gradePoint = 9))
        assertEquals(9, dao.observeAll().first().first { it.id == id }.gradePoint)

        dao.delete(first)
        assertEquals(2, dao.count())
    }

    @Test
    fun studyPlanDao_crudAndClearAll() = runTest {
        val dao = db.studyPlanDao()
        val day = LocalDate.of(2026, 1, 15).toEpochDay()
        dao.insertAll(
            listOf(
                StudyPlanSessionEntity(dateEpochDay = day, subjectName = "OS", topic = "Deadlocks", minutes = 60),
                StudyPlanSessionEntity(dateEpochDay = day + 1, subjectName = "DBMS", topic = "Normalization", minutes = 45)
            )
        )
        var list = dao.observeAll().first()
        assertEquals(2, list.size)

        dao.setDone(list[0].id, true)
        list = dao.observeAll().first()
        assertTrue(list[0].isDone)

        dao.delete(list[1])
        assertEquals(1, dao.observeAll().first().size)

        dao.clearAll()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun studySessionDao_crudAndObserveByDate() = runTest {
        val dao = db.studySessionDao()
        val day = LocalDate.of(2026, 1, 15).toEpochDay()
        dao.insert(StudySessionEntity(subjectId = null, subjectName = "OS", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = day))
        dao.insertAll(
            listOf(
                StudySessionEntity(subjectId = null, subjectName = "DSA", modeLabel = "50/10", durationMinutes = 50, dateEpochDay = day - 1)
            )
        )
        assertEquals(2, dao.count())
        assertEquals(1, dao.observeByDate(day).first().size)

        val first = dao.observeAll().first().first()
        dao.delete(first)
        assertEquals(1, dao.count())
    }

    @Test
    fun syllabusDao_crudAndGetById() = runTest {
        val subjectId = db.subjectDao().insert(SubjectEntity(name = "OS", teacher = "", credits = 4))
        val dao = db.syllabusDao()
        val id = dao.insert(SyllabusChapterEntity(subjectId = subjectId, title = "Unit 1"))
        dao.insertAll(listOf(SyllabusChapterEntity(subjectId = subjectId, title = "Unit 2")))
        assertEquals(2, dao.count())

        dao.setDone(id, true)
        assertTrue(dao.getById(id)!!.isDone)

        dao.update(dao.getById(id)!!.copy(title = "Unit 1 - Processes"))
        assertEquals("Unit 1 - Processes", dao.getById(id)!!.title)

        dao.delete(dao.getById(id)!!)
        assertEquals(1, dao.count())
    }

    @Test
    fun quizDao_insertScoreSelectionAndCascadeDelete() = runTest {
        val dao = db.quizDao()
        val quizId = dao.insertQuiz(QuizEntity(title = "OS Quiz", subjectName = "OS", chapterName = "Unit 1", totalQuestions = 1))
        dao.insertQuestions(
            listOf(
                QuizQuestionEntity(
                    quizId = quizId,
                    question = "What is LIFO?",
                    optionA = "Stack",
                    optionB = "Queue",
                    optionC = "Tree",
                    optionD = "Graph",
                    correctIndex = 0,
                    explanation = "Stack uses Last In, First Out."
                )
            )
        )
        val loaded = dao.observeByIdWithQuestions(quizId).first()
        assertNotNull(loaded)
        assertEquals(1, loaded!!.questions.size)

        dao.updateQuestionSelection(loaded.questions[0].id, 0)
        dao.updateQuizScore(quizId, 1)
        val after = dao.observeAllWithQuestions().first().first()
        assertEquals(1, after.quiz.lastScore)
        assertEquals(0, after.questions[0].lastSelectedIndex)

        dao.deleteQuiz(after.quiz)
        assertTrue(dao.observeAllWithQuestions().first().isEmpty())
    }

    @Test
    fun flashcardDao_insertStatusResetAndCascadeDelete() = runTest {
        val dao = db.flashcardDao()
        val deckId = dao.insertDeck(FlashcardDeckEntity(title = "OS Cards", subjectName = "OS", sourceLabel = "Notes"))
        dao.insertCards(
            listOf(
                FlashcardEntity(deckId = deckId, front = "Q1", back = "A1"),
                FlashcardEntity(deckId = deckId, front = "Q2", back = "A2")
            )
        )
        var deck = dao.observeDeckWithCards(deckId).first()!!
        assertEquals(2, deck.totalCount)

        dao.updateCardStatus(deck.cards[0].id, FlashcardStatus.KNOWN)
        dao.updateCardStatus(deck.cards[1].id, FlashcardStatus.AGAIN)
        deck = dao.observeAllDecksWithCards().first().first()
        assertEquals(1, deck.knownCount)
        assertEquals(1, deck.againCount)

        dao.resetDeckStatuses(deckId)
        deck = dao.observeDeckWithCards(deckId).first()!!
        assertEquals(0, deck.knownCount)
        assertEquals(0, deck.againCount)

        dao.deleteDeck(deck.deck)
        assertTrue(dao.observeAllDecksWithCards().first().isEmpty())
    }

    @Test
    fun revisionDao_crudRescheduleAndIntervals() = runTest {
        val subjectId = db.subjectDao().insert(SubjectEntity(name = "OS", teacher = "", credits = 4))
        val chapterId = db.syllabusDao().insert(SyllabusChapterEntity(subjectId = subjectId, title = "Deadlocks"))
        val dao = db.revisionDao()
        val today = LocalDate.of(2026, 1, 15).toEpochDay()

        dao.insertAll(
            listOf(
                RevisionItemEntity(
                    chapterId = chapterId,
                    subjectId = subjectId,
                    chapterTitle = "Deadlocks",
                    subjectName = "OS",
                    intervalDays = 1,
                    dueDateEpochDay = today - 1,
                    isDone = false,
                    completedAtMillis = null
                )
            )
        )
        assertEquals(listOf(1), dao.getExistingIntervalsForChapter(chapterId))

        val item = dao.observeAll().first().first()
        dao.reschedule(item.id, today)
        assertEquals(today, dao.observeAll().first().first().dueDateEpochDay)

        dao.setDone(item.id, true, 1234L)
        assertTrue(dao.observeAll().first().first().isDone)

        dao.delete(dao.observeAll().first().first())
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun chatDao_insertTrimAndClear() = runTest {
        val dao = db.chatDao()
        for (i in 1..5) {
            dao.insert(
                com.studysetu.app.data.local.entity.ChatMessageEntity(
                    role = if (i % 2 == 1) ChatRole.USER else ChatRole.MODEL,
                    content = "Message $i",
                    createdAtMillis = i.toLong()
                )
            )
        }
        dao.trimToLatest(3)
        val remaining = dao.observeAll().first()
        assertEquals(listOf("Message 3", "Message 4", "Message 5"), remaining.map { it.content })

        dao.clearAll()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun repository_saveImportedTimetableBackfillsTeacherAndAvoidsDuplicates() = runTest {
        val existingId = repository.addSubject("Subject 1", "", 4)
        val summary = repository.saveImportedTimetable(
            listOf(
                ImportedClassDraft(1, 1, "subject 1", 9 * 60 + 30, 10 * 60 + 30, "", teacher = "Prof. Teacher A", teacherCode = "TA"),
                ImportedClassDraft(2, 1, "Subject 1 Lab", 10 * 60 + 30, 11 * 60 + 30, "", teacher = "Dr. Teacher B", teacherCode = "TB"),
                ImportedClassDraft(3, 1, "   ", 11 * 60 + 30, 12 * 60 + 30, "")
            )
        )
        assertEquals(2, summary.savedClassesCount)
        assertEquals(1, summary.createdSubjectsCount)

        val subjects = db.subjectDao().getAll().associateBy { it.name }
        assertEquals(existingId, subjects["Subject 1"]?.id)
        assertEquals("Prof. Teacher A", subjects["Subject 1"]?.teacher)
        assertEquals("Dr. Teacher B", subjects["Subject 1 Lab"]?.teacher)
    }

    @Test
    fun repository_attendanceUpsertUndoAndFutureBlock() = runTest {
        val subjectId = repository.addSubject("OS", "", 4)
        val today = LocalDate.of(2026, 1, 15)

        val first = repository.markAttendance(subjectId, today, isPresent = true, today = today)
        assertFalse(first.replacedExisting)

        val second = repository.markAttendance(subjectId, today, isPresent = false, today = today)
        assertTrue(second.replacedExisting)
        assertEquals(first.recordId, second.recordId)
        assertEquals(true, second.previousIsPresent)
        assertEquals(1, db.attendanceDao().observeBySubject(subjectId).first().size)

        repository.restoreAttendanceMark(second)
        assertTrue(db.attendanceDao().getById(first.recordId)!!.isPresent)

        var threw = false
        try {
            repository.markAttendance(subjectId, today.plusDays(1), isPresent = true, today = today)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun repository_setSyllabusChapterDoneSchedulesSpacedRevisionsOnce() = runTest {
        val subjectId = repository.addSubject("OS", "", 4)
        val chapterId = repository.addSyllabusChapter(subjectId, "Deadlocks")

        repository.setSyllabusChapterDone(chapterId, true)
        assertEquals(listOf(1, 3, 7, 15), db.revisionDao().getExistingIntervalsForChapter(chapterId).sorted())

        // Unchecking and re-checking must NOT duplicate intervals
        repository.setSyllabusChapterDone(chapterId, false)
        repository.setSyllabusChapterDone(chapterId, true)
        assertEquals(4, db.revisionDao().observeAll().first().size)
    }
}
