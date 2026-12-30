package com.studysetu.app.data.repository

import androidx.room.withTransaction
import com.studysetu.app.backup.BackupManager
import com.studysetu.app.backup.BackupPayload
import com.studysetu.app.backup.RestoreSummary
import com.studysetu.app.data.local.StudySetuDatabase
import com.studysetu.app.data.local.dao.FlashcardDeckWithCards
import com.studysetu.app.data.local.dao.QuizWithQuestions
import com.studysetu.app.data.local.entity.ArchivedSemesterEntity
import com.studysetu.app.data.local.entity.AttendanceRecordEntity
import com.studysetu.app.data.local.entity.ChatMessageEntity
import com.studysetu.app.data.local.entity.ExamEntity
import com.studysetu.app.data.local.entity.ExamType
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.FlashcardStatus
import com.studysetu.app.data.local.entity.GpaEntryEntity
import com.studysetu.app.data.local.entity.InternalMarkEntity
import com.studysetu.app.data.local.entity.NoteAttachmentEntity
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.data.local.entity.RevisionItemEntity
import com.studysetu.app.data.local.entity.StudyPlanSessionEntity
import com.studysetu.app.data.local.entity.StudySessionEntity
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.local.entity.SubjectNoteEntity
import com.studysetu.app.data.local.entity.SyllabusChapterEntity
import com.studysetu.app.data.local.entity.TaskEntity
import com.studysetu.app.data.local.entity.TimetableEntryEntity
import com.studysetu.app.data.local.model.ExamWithSubject
import com.studysetu.app.data.local.model.OverallAttendanceSummary
import com.studysetu.app.data.local.model.SubjectAttendanceSummary
import com.studysetu.app.data.local.model.TaskWithSubject
import com.studysetu.app.data.local.model.TimetableWithSubject
import com.studysetu.app.data.preferences.ReminderSettings
import com.studysetu.app.data.preferences.StudyPreferences
import com.studysetu.app.importer.ImportSaveSummary
import com.studysetu.app.importer.ImportedClassDraft
import com.studysetu.app.notes.NoteAttachmentStorage
import com.studysetu.app.notifications.ReminderScheduler
import com.studysetu.app.practice.FlashcardDraft
import com.studysetu.app.practice.GeminiPracticeGenerator.toEntity
import com.studysetu.app.practice.QuizQuestionDraft
import com.studysetu.app.sync.AuthResult
import com.studysetu.app.sync.CloudSyncManager
import com.studysetu.app.sync.SyncResult
import com.studysetu.app.sync.SyncState
import com.studysetu.app.sync.SyncTable
import com.studysetu.app.util.ArchivedSubjectSnapshot
import com.studysetu.app.util.MarksCalculator
import com.studysetu.app.util.StudyCalculators
import com.studysetu.app.util.V7Calculators
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.LocalDate

class StudyRepository(
    private val db: StudySetuDatabase,
    private val preferences: StudyPreferences,
    private val reminderScheduler: ReminderScheduler,
    private val onDataChanged: () -> Unit = {},
    private val onAttendanceChanged: (Long?) -> Unit = {},
    val syncManager: CloudSyncManager? = null
) {

    private val subjectDao = db.subjectDao()
    private val timetableDao = db.timetableDao()
    private val attendanceDao = db.attendanceDao()
    private val examDao = db.examDao()
    private val taskDao = db.taskDao()
    private val gpaDao = db.gpaDao()
    private val studyPlanDao = db.studyPlanDao()
    private val studySessionDao = db.studySessionDao()
    private val syllabusDao = db.syllabusDao()
    private val quizDao = db.quizDao()
    private val flashcardDao = db.flashcardDao()
    private val revisionDao = db.revisionDao()
    private val chatDao = db.chatDao()
    private val internalMarkDao = db.internalMarkDao()
    private val archivedSemesterDao = db.archivedSemesterDao()
    private val subjectNoteDao = db.subjectNoteDao()
    private val noteAttachmentDao = db.noteAttachmentDao()

    // Cloud Sync (optional; no-op when not logged in or syncManager is null)
    val syncState: StateFlow<SyncState>? get() = syncManager?.state

    suspend fun signUp(email: String, password: String): AuthResult =
        syncManager?.signUp(email, password)
            ?: AuthResult.Error("Cloud sync is not available in this configuration.")

    suspend fun signIn(email: String, password: String): AuthResult =
        syncManager?.signIn(email, password)
            ?: AuthResult.Error("Cloud sync is not available in this configuration.")

    suspend fun signOut() {
        syncManager?.signOut()
    }

    suspend fun deleteCloudAccount(): Result<Unit> =
        syncManager?.deleteAccount()
            ?: Result.failure(IllegalStateException("Cloud sync is not available in this configuration."))

    suspend fun syncNow(): SyncResult =
        syncManager?.syncNow() ?: SyncResult.Skipped

    fun clearSyncAuthMessages() {
        syncManager?.clearAuthMessages()
    }

    // Preferences
    val overallTargetPercent: StateFlow<Int> = preferences.overallTargetPercent
    val reminderSettings: StateFlow<ReminderSettings> = preferences.reminderSettings
    val customGeminiApiKey: StateFlow<String> = preferences.customGeminiApiKey
    val themeMode: StateFlow<com.studysetu.app.data.preferences.ThemeMode> = preferences.themeMode
    val customPomodoroConfig: StateFlow<com.studysetu.app.util.CustomPomodoroConfig> =
        preferences.customPomodoroConfig
    val revisionIntervals: StateFlow<List<Int>> = preferences.revisionIntervals
    val onboardingCompleted: StateFlow<Boolean> = preferences.onboardingCompleted
    val soundEffectsEnabled: StateFlow<Boolean> = preferences.soundEffectsEnabled
    val hapticsEnabled: StateFlow<Boolean> = preferences.hapticsEnabled
    val appLanguage: StateFlow<com.studysetu.app.data.preferences.AppLanguage> = preferences.appLanguage
    val lastUpdateCheckMillis: StateFlow<Long> = preferences.lastUpdateCheckMillis
    val availableUpdate: StateFlow<com.studysetu.app.updates.UpdateInfo?> = preferences.availableUpdate
    val dismissedUpdateTag: StateFlow<String> = preferences.dismissedUpdateTag
    val lastSeenVersionCode: StateFlow<Int> = preferences.lastSeenVersionCode
    val lastBackupAtMillis: StateFlow<Long> = preferences.lastBackupAtMillis
    val backupSnoozedUntilMillis: StateFlow<Long> = preferences.backupSnoozedUntilMillis

    fun setThemeMode(mode: com.studysetu.app.data.preferences.ThemeMode) {
        preferences.setThemeMode(mode)
    }

    fun setAppLanguage(language: com.studysetu.app.data.preferences.AppLanguage) {
        preferences.setAppLanguage(language)
    }

    fun dismissUpdateTag(tag: String) {
        preferences.dismissUpdateTag(tag)
    }

    fun setLastSeenVersionCode(versionCode: Int) {
        preferences.setLastSeenVersionCode(versionCode)
    }

    fun recordBackupCompleted(millis: Long = System.currentTimeMillis()) {
        preferences.recordBackupCompleted(millis)
    }

    fun ensureBackupClockStarted(nowMillis: Long = System.currentTimeMillis()) {
        preferences.ensureBackupClockStarted(nowMillis)
    }

    fun snoozeBackupReminder(nowMillis: Long = System.currentTimeMillis()) {
        preferences.snoozeBackupReminder(
            nowMillis + com.studysetu.app.updates.AppUpdateChecker.BACKUP_SNOOZE_INTERVAL_MILLIS
        )
    }

    fun simulateBackupOverdue14Days(nowMillis: Long = System.currentTimeMillis()) {
        val overdueMillis =
            nowMillis - com.studysetu.app.updates.AppUpdateChecker.BACKUP_REMINDER_INTERVAL_MILLIS - 60_000L
        preferences.recordBackupCompleted(overdueMillis.coerceAtLeast(1L))
    }

    // v19 Extras: Streak freeze, App Lock & Previous Semester Timetable
    val lastArchivedTimetableJson: StateFlow<String> = preferences.lastArchivedTimetableJson
    val streakFreezeAvailable: StateFlow<Boolean> = preferences.streakFreezeAvailable
    val streakFreezeUsedEpochDay: StateFlow<Long> = preferences.streakFreezeUsedEpochDay
    val appLockEnabled: StateFlow<Boolean> = preferences.appLockEnabled
    val appLockBiometricEnabled: StateFlow<Boolean> = preferences.appLockBiometricEnabled
    val appLockPinHash: StateFlow<String> = preferences.appLockPinHash
    val appLockPinSalt: StateFlow<String> = preferences.appLockPinSalt

    fun setStreakFreezeAvailable(available: Boolean) = preferences.setStreakFreezeAvailable(available)
    fun setStreakFreezeUsedEpochDay(epochDay: Long) = preferences.setStreakFreezeUsedEpochDay(epochDay)
    fun setAppLockPin(pin: String) = preferences.setAppLockPin(pin)
    fun disableAppLock() = preferences.disableAppLock()
    fun setAppLockBiometricEnabled(enabled: Boolean) = preferences.setAppLockBiometricEnabled(enabled)
    fun verifyAppLockPin(candidate: String): Boolean =
        com.studysetu.app.security.AppLockHelper.verifyPin(
            candidatePin = candidate,
            salt = preferences.appLockPinSalt.value,
            expectedHash = preferences.appLockPinHash.value
        )

    suspend fun bulkAddTimetableEntries(
        subjectId: Long,
        days: Collection<Int>,
        startMinutes: Int,
        endMinutes: Int,
        room: String
    ): Int {
        if (days.isEmpty() || endMinutes <= startMinutes) return 0
        var added = 0
        val cleanRoom = room.trim()
        days.distinct().sorted().forEach { day ->
            if (day in 1..6) {
                val id = timetableDao.insert(
                    TimetableEntryEntity(
                        subjectId = subjectId,
                        dayOfWeek = day,
                        startMinutes = startMinutes,
                        endMinutes = endMinutes,
                        room = cleanRoom
                    )
                )
                syncManager?.recordLocalChange(SyncTable.TIMETABLE_ENTRIES, id)
                added++
            }
        }
        if (added > 0) {
            reminderScheduler.rescheduleAllAsync()
            onDataChanged()
        }
        return added
    }

    suspend fun copyPreviousSemesterTimetable(): Int {
        val archived = com.studysetu.app.util.TimetableExtras.decodeTimetableSnapshot(
            preferences.lastArchivedTimetableJson.value
        )
        if (archived.isEmpty()) return 0
        val existingSubjects = subjectDao.getAll().associateBy { it.name.trim().lowercase() }.toMutableMap()
        val existingEntries = timetableDao.getAllWithSubject()
        var copied = 0
        archived.forEach { item ->
            val key = item.subjectName.trim().lowercase()
            var subject = existingSubjects[key]
            if (subject == null) {
                val newId = subjectDao.insert(
                    SubjectEntity(
                        name = item.subjectName.trim(),
                        teacher = "",
                        credits = 3,
                        targetPercentage = preferences.overallTargetPercent.value
                    )
                )
                syncManager?.recordLocalChange(SyncTable.SUBJECTS, newId)
                subject = SubjectEntity(
                    id = newId,
                    name = item.subjectName.trim(),
                    teacher = "",
                    credits = 3,
                    targetPercentage = preferences.overallTargetPercent.value
                )
                existingSubjects[key] = subject
            }
            val alreadyExists = existingEntries.any {
                it.entry.subjectId == subject.id &&
                    it.entry.dayOfWeek == item.dayOfWeek &&
                    it.entry.startMinutes == item.startMinutes &&
                    it.entry.endMinutes == item.endMinutes
            }
            if (!alreadyExists) {
                val id = timetableDao.insert(
                    TimetableEntryEntity(
                        subjectId = subject.id,
                        dayOfWeek = item.dayOfWeek,
                        startMinutes = item.startMinutes,
                        endMinutes = item.endMinutes,
                        room = item.room
                    )
                )
                syncManager?.recordLocalChange(SyncTable.TIMETABLE_ENTRIES, id)
                copied++
            }
        }
        if (copied > 0) {
            reminderScheduler.rescheduleAllAsync()
            onDataChanged()
        }
        return copied
    }

    suspend fun computeGamificationSummary(today: LocalDate = LocalDate.now()): com.studysetu.app.util.GamificationSummary {
        val sessions = studySessionDao.observeAll().first()
        val tasks = taskDao.observeAll().first()
        val chapters = syllabusDao.observeAll().first()
        val quizzes = quizDao.observeAllWithQuestions().first()
        val notes = subjectNoteDao.observeAll().first()
        val attendance = attendanceDao.observeAll().first()

        val usedDay = preferences.streakFreezeUsedEpochDay.value.takeIf { it > 0L }
        val freezeResult = com.studysetu.app.util.GamificationCalculator.calculateStreakWithFreeze(
            sessionEpochDays = sessions.map { it.dateEpochDay },
            today = today,
            freezeAvailable = preferences.streakFreezeAvailable.value,
            freezeUsedEpochDay = usedDay
        )
        if (freezeResult.freezeConsumedToday && freezeResult.freezeUsedEpochDay != null) {
            preferences.setStreakFreezeAvailable(false)
            preferences.setStreakFreezeUsedEpochDay(freezeResult.freezeUsedEpochDay)
        }

        val present = attendance.count { it.isPresent }
        val total = attendance.size
        return com.studysetu.app.util.GamificationCalculator.summarize(
            sessionCount = sessions.size,
            totalFocusMinutes = sessions.sumOf { it.durationMinutes },
            completedTasksCount = tasks.count { it.task.isDone },
            completedChaptersCount = chapters.count { it.isDone },
            quizAttemptsCount = quizzes.count { it.quiz.lastScore != null },
            notesCount = notes.size,
            attendanceMarksCount = total,
            overallAttendancePercent = StudyCalculators.attendancePercentage(present, total),
            streakDays = freezeResult.streakDays,
            freezeAvailable = preferences.streakFreezeAvailable.value,
            freezeActiveForStreak = freezeResult.freezeUsedEpochDay == today.toEpochDay() - 1L
        )
    }

    suspend fun buildWeeklyReportSummary(today: LocalDate = LocalDate.now()): com.studysetu.app.notifications.WeeklyReportSummary {
        val sessions = studySessionDao.observeAll().first()
        val attendance = attendanceDao.observeAll().first()
        return com.studysetu.app.notifications.WeeklyReportHelper.buildSummary(sessions, attendance, today)
    }

    suspend fun checkForUpdates(
        force: Boolean = false,
        currentVersion: String = com.studysetu.app.BuildConfig.VERSION_NAME,
        nowMillis: Long = System.currentTimeMillis()
    ): com.studysetu.app.updates.UpdateInfo? {
        if (!force && !com.studysetu.app.updates.AppUpdateChecker.shouldCheckForUpdates(
                preferences.lastUpdateCheckMillis.value,
                nowMillis
            )
        ) {
            return preferences.availableUpdate.value
        }
        preferences.setLastUpdateCheckMillis(nowMillis)
        val info = com.studysetu.app.updates.AppUpdateChecker.fetchLatestUpdate(currentVersion)
        if (info != null) {
            preferences.setAvailableUpdate(info)
        } else if (force) {
            preferences.setAvailableUpdate(null)
        }
        return info
    }

    fun setOnboardingCompleted(completed: Boolean) {
        preferences.setOnboardingCompleted(completed)
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        preferences.setSoundEffectsEnabled(enabled)
    }

    fun setHapticsEnabled(enabled: Boolean) {
        preferences.setHapticsEnabled(enabled)
    }

    fun setCustomPomodoroConfig(focusMinutes: Int, breakMinutes: Int) {
        preferences.setCustomPomodoroConfig(focusMinutes, breakMinutes)
    }

    fun setRevisionIntervals(intervals: List<Int>) {
        preferences.setRevisionIntervals(intervals)
    }

    fun resetRevisionIntervals() {
        preferences.resetRevisionIntervals()
    }

    fun setOverallTargetPercent(target: Int) {
        preferences.setOverallTargetPercent(target)
        onDataChanged()
        onAttendanceChanged(null)
    }

    fun setGeminiApiKey(apiKey: String) {
        preferences.setGeminiApiKey(apiKey)
    }

    fun clearGeminiApiKey() {
        preferences.clearGeminiApiKey()
    }

    fun getEffectiveGeminiApiKey(): String = preferences.getEffectiveGeminiApiKey()

    fun getGeminiApiKeySource(): com.studysetu.app.settings.ApiKeySource =
        preferences.getGeminiApiKeySource()

    fun resolveAiTarget(): com.studysetu.app.settings.AiTarget = preferences.resolveAiTarget()

    fun isGeminiApiKeyConfigured(): Boolean =
        resolveAiTarget() !is com.studysetu.app.settings.AiTarget.None

    fun updateReminderSettings(settings: ReminderSettings) {
        preferences.updateReminderSettings(settings)
        reminderScheduler.rescheduleAllAsync()
    }

    fun rescheduleReminders() {
        reminderScheduler.rescheduleAllAsync()
    }

    // Subjects
    fun observeSubjects(): Flow<List<SubjectEntity>> = subjectDao.observeAll()

    suspend fun addSubject(name: String, teacher: String, credits: Int): Long {
        val id = subjectDao.insert(
            SubjectEntity(
                name = name.trim(),
                teacher = teacher.trim(),
                credits = credits,
                targetPercentage = overallTargetPercent.value
            )
        )
        syncManager?.recordLocalChange(SyncTable.SUBJECTS, id)
        onDataChanged()
        return id
    }

    suspend fun updateSubject(subject: SubjectEntity) {
        subjectDao.update(
            subject.copy(
                name = subject.name.trim(),
                teacher = subject.teacher.trim()
            )
        )
        syncManager?.recordLocalChange(SyncTable.SUBJECTS, subject.id)
        reminderScheduler.rescheduleAllAsync()
        onDataChanged()
    }

    suspend fun updateSubjectTargetPercentage(subjectId: Long, targetPercent: Int) {
        subjectDao.updateTargetPercentage(subjectId, targetPercent.coerceIn(1, 100))
        syncManager?.recordLocalChange(SyncTable.SUBJECTS, subjectId)
        onDataChanged()
        onAttendanceChanged(subjectId)
    }

    suspend fun deleteSubject(subject: SubjectEntity) {
        val noteIds = subjectNoteDao.observeBySubject(subject.id).first().map { it.id }
        val filePaths = noteIds.flatMap { id -> noteAttachmentDao.getByNote(id).map { it.localPath } }
        subjectDao.delete(subject)
        filePaths.forEach { NoteAttachmentStorage.deleteFileQuietly(it) }
        preferences.clearAttendanceAlertDay(subject.id)
        syncManager?.recordLocalDelete(SyncTable.SUBJECTS, subject.id)
        reminderScheduler.rescheduleAllAsync()
        onDataChanged()
    }

    // Timetable
    fun observeTimetableForDay(dayOfWeek: Int): Flow<List<TimetableWithSubject>> =
        timetableDao.observeByDay(dayOfWeek)

    fun observeAllTimetable(): Flow<List<TimetableWithSubject>> =
        timetableDao.observeAll()

    suspend fun addTimetableEntry(
        subjectId: Long,
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int,
        room: String
    ): Long {
        val id = timetableDao.insert(
            TimetableEntryEntity(
                subjectId = subjectId,
                dayOfWeek = dayOfWeek,
                startMinutes = startMinutes,
                endMinutes = endMinutes,
                room = room.trim()
            )
        )
        syncManager?.recordLocalChange(SyncTable.TIMETABLE_ENTRIES, id)
        reminderScheduler.rescheduleAllAsync()
        onDataChanged()
        return id
    }

    suspend fun updateTimetableEntry(entry: TimetableEntryEntity) {
        timetableDao.update(entry.copy(room = entry.room.trim()))
        syncManager?.recordLocalChange(SyncTable.TIMETABLE_ENTRIES, entry.id)
        reminderScheduler.rescheduleAllAsync()
        onDataChanged()
    }

    suspend fun deleteTimetableEntry(entry: TimetableEntryEntity) {
        timetableDao.delete(entry)
        syncManager?.recordLocalDelete(SyncTable.TIMETABLE_ENTRIES, entry.id)
        reminderScheduler.rescheduleAllAsync()
        onDataChanged()
    }

    /**
     * Atomically saves reviewed timetable drafts. Reuses existing subjects by
     * normalized case/whitespace-insensitive name match (keeping LAB separate from theory),
     * skips blank subjects, deduplicates exact slots, and creates missing subjects cleanly.
     */
    suspend fun saveImportedTimetable(drafts: List<ImportedClassDraft>): ImportSaveSummary {
        val validSelected = com.studysetu.app.importer.GeminiTimetableParser.deduplicateDrafts(
            drafts.filter {
                it.selected && it.isValid &&
                    com.studysetu.app.importer.GeminiTimetableParser.cleanSubjectName(it.subjectName).isNotEmpty()
            }
        )
        if (validSelected.isEmpty()) return ImportSaveSummary(0, 0)

        var createdSubjects = 0
        var savedClasses = 0

        db.withTransaction {
            val subjectsByKey = subjectDao.getAll()
                .associateBy {
                    com.studysetu.app.importer.GeminiTimetableParser.normalizeSubjectKey(it.name)
                }
                .toMutableMap()

            validSelected.forEach { draft ->
                val cleanName = com.studysetu.app.importer.GeminiTimetableParser.cleanSubjectName(draft.subjectName)
                if (cleanName.isEmpty()) return@forEach
                val cleanTeacher = com.studysetu.app.importer.GeminiTimetableParser.cleanSubjectName(draft.teacher)
                val key = com.studysetu.app.importer.GeminiTimetableParser.normalizeSubjectKey(cleanName)
                val existingSubject = subjectsByKey[key]
                val subjectId = if (existingSubject != null) {
                    if (existingSubject.teacher.isBlank() && cleanTeacher.isNotBlank()) {
                        val updated = existingSubject.copy(teacher = cleanTeacher)
                        subjectDao.update(updated)
                        subjectsByKey[key] = updated
                    }
                    existingSubject.id
                } else {
                    val entity = SubjectEntity(
                        name = cleanName,
                        teacher = cleanTeacher,
                        credits = 4,
                        targetPercentage = overallTargetPercent.value
                    )
                    val newId = subjectDao.insert(entity)
                    subjectsByKey[key] = entity.copy(id = newId)
                    createdSubjects++
                    newId
                }

                timetableDao.insert(
                    TimetableEntryEntity(
                        subjectId = subjectId,
                        dayOfWeek = draft.dayOfWeek,
                        startMinutes = draft.startMinutes,
                        endMinutes = draft.endMinutes,
                        room = draft.room.trim()
                    )
                )
                savedClasses++
            }
        }

        reminderScheduler.rescheduleAllAsync()
        syncManager?.scheduleDebouncedSync()
        onDataChanged()
        return ImportSaveSummary(
            savedClassesCount = savedClasses,
            createdSubjectsCount = createdSubjects
        )
    }

    // Attendance
    data class AttendanceMarkResult(
        val recordId: Long,
        val replacedExisting: Boolean,
        val previousIsPresent: Boolean?
    )

    fun observeSubjectAttendanceSummaries(): Flow<List<SubjectAttendanceSummary>> =
        attendanceDao.observeSubjectSummaries()

    fun observeOverallAttendanceSummary(): Flow<OverallAttendanceSummary> =
        attendanceDao.observeSubjectSummaries().map { list ->
            OverallAttendanceSummary(
                presentCount = list.sumOf { it.presentCount },
                totalCount = list.sumOf { it.totalCount }
            )
        }

    fun observeAttendanceForSubject(subjectId: Long): Flow<List<AttendanceRecordEntity>> =
        attendanceDao.observeBySubject(subjectId)

    fun observeAttendanceForDate(date: LocalDate): Flow<List<AttendanceRecordEntity>> =
        attendanceDao.observeByDate(date.toEpochDay())

    suspend fun getAttendanceForSubjectAndDate(subjectId: Long, date: LocalDate): AttendanceRecordEntity? =
        attendanceDao.getBySubjectAndDate(subjectId, date.toEpochDay())

    /**
     * Enforces at most one attendance entry per (subjectId, date) and blocks future dates.
     * Updates the existing entry in place if that date was already marked.
     */
    suspend fun markAttendance(
        subjectId: Long,
        date: LocalDate,
        isPresent: Boolean,
        today: LocalDate = LocalDate.now(),
        suppressAlert: Boolean = false
    ): AttendanceMarkResult {
        val result = db.withTransaction {
            require(!date.isAfter(today)) { "Cannot mark attendance for a future date." }
            val epochDay = date.toEpochDay()
            val existing = attendanceDao.getBySubjectAndDate(subjectId, epochDay)
            if (existing != null) {
                attendanceDao.update(existing.copy(isPresent = isPresent))
                AttendanceMarkResult(
                    recordId = existing.id,
                    replacedExisting = true,
                    previousIsPresent = existing.isPresent
                )
            } else {
                val id = attendanceDao.insert(
                    AttendanceRecordEntity(
                        subjectId = subjectId,
                        dateEpochDay = epochDay,
                        isPresent = isPresent
                    )
                )
                AttendanceMarkResult(
                    recordId = id,
                    replacedExisting = false,
                    previousIsPresent = null
                )
            }
        }
        syncManager?.recordLocalChange(SyncTable.ATTENDANCE_RECORDS, result.recordId)
        onDataChanged()
        if (!suppressAlert) {
            onAttendanceChanged(subjectId)
        }
        return result
    }

    suspend fun restoreAttendanceMark(result: AttendanceMarkResult) {
        db.withTransaction {
            if (result.replacedExisting && result.previousIsPresent != null) {
                val existing = attendanceDao.getById(result.recordId)
                if (existing != null) {
                    attendanceDao.update(existing.copy(isPresent = result.previousIsPresent))
                }
            } else {
                attendanceDao.deleteById(result.recordId)
            }
        }
        if (result.replacedExisting) {
            syncManager?.recordLocalChange(SyncTable.ATTENDANCE_RECORDS, result.recordId)
        } else {
            syncManager?.recordLocalDelete(SyncTable.ATTENDANCE_RECORDS, result.recordId)
        }
        onDataChanged()
    }

    suspend fun updateAttendanceRecord(record: AttendanceRecordEntity) {
        attendanceDao.update(record)
        syncManager?.recordLocalChange(SyncTable.ATTENDANCE_RECORDS, record.id)
        onDataChanged()
        onAttendanceChanged(record.subjectId)
    }

    suspend fun deleteAttendanceRecord(record: AttendanceRecordEntity) {
        attendanceDao.delete(record)
        syncManager?.recordLocalDelete(SyncTable.ATTENDANCE_RECORDS, record.id)
        onDataChanged()
        onAttendanceChanged(record.subjectId)
    }

    suspend fun deleteAttendanceById(id: Long) {
        val existing = attendanceDao.getById(id)
        attendanceDao.deleteById(id)
        syncManager?.recordLocalDelete(SyncTable.ATTENDANCE_RECORDS, id)
        onDataChanged()
        onAttendanceChanged(existing?.subjectId)
    }

    // Exams
    fun observeExams(): Flow<List<ExamWithSubject>> = examDao.observeAll()

    fun observeNextExam(today: LocalDate = LocalDate.now()): Flow<ExamWithSubject?> =
        examDao.observeNextExam(today.toEpochDay())

    suspend fun addExam(subjectId: Long, date: LocalDate, type: ExamType): Long {
        val id = examDao.insert(
            ExamEntity(
                subjectId = subjectId,
                dateEpochDay = date.toEpochDay(),
                type = type
            )
        )
        syncManager?.recordLocalChange(SyncTable.EXAMS, id)
        reminderScheduler.rescheduleAllAsync()
        return id
    }

    suspend fun updateExam(exam: ExamEntity) {
        examDao.update(exam)
        syncManager?.recordLocalChange(SyncTable.EXAMS, exam.id)
        reminderScheduler.rescheduleAllAsync()
    }

    suspend fun deleteExam(exam: ExamEntity) {
        examDao.delete(exam)
        syncManager?.recordLocalDelete(SyncTable.EXAMS, exam.id)
        reminderScheduler.rescheduleAllAsync()
    }

    // Tasks
    fun observeTasks(): Flow<List<TaskWithSubject>> = taskDao.observeAll()

    suspend fun addTask(title: String, subjectId: Long?, dueDate: LocalDate): Long {
        val id = taskDao.insert(
            TaskEntity(
                title = title.trim(),
                subjectId = subjectId,
                dueDateEpochDay = dueDate.toEpochDay(),
                isDone = false,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        syncManager?.recordLocalChange(SyncTable.TASKS, id)
        reminderScheduler.rescheduleAllAsync()
        return id
    }

    suspend fun updateTask(task: TaskEntity) {
        taskDao.update(task.copy(title = task.title.trim()))
        syncManager?.recordLocalChange(SyncTable.TASKS, task.id)
        reminderScheduler.rescheduleAllAsync()
    }

    suspend fun setTaskDone(taskId: Long, isDone: Boolean) {
        taskDao.setDone(taskId, isDone)
        syncManager?.recordLocalChange(SyncTable.TASKS, taskId)
        reminderScheduler.rescheduleAllAsync()
    }

    suspend fun deleteTask(task: TaskEntity) {
        taskDao.delete(task)
        syncManager?.recordLocalDelete(SyncTable.TASKS, task.id)
        reminderScheduler.rescheduleAllAsync()
    }

    // SGPA / CGPA
    fun observeGpaEntries(): Flow<List<GpaEntryEntity>> = gpaDao.observeAll()

    suspend fun addGpaEntry(
        semester: Int,
        subjectName: String,
        credits: Int,
        gradeLabel: String,
        gradePoint: Int
    ): Long {
        val id = gpaDao.insert(
            GpaEntryEntity(
                semester = semester.coerceIn(1, 12),
                subjectName = subjectName.trim(),
                credits = credits.coerceIn(1, 12),
                gradeLabel = gradeLabel,
                gradePoint = gradePoint
            )
        )
        syncManager?.recordLocalChange(SyncTable.GPA_ENTRIES, id)
        return id
    }

    suspend fun updateGpaEntry(entry: GpaEntryEntity) {
        gpaDao.update(
            entry.copy(
                semester = entry.semester.coerceIn(1, 12),
                subjectName = entry.subjectName.trim(),
                credits = entry.credits.coerceIn(1, 12)
            )
        )
        syncManager?.recordLocalChange(SyncTable.GPA_ENTRIES, entry.id)
    }

    suspend fun deleteGpaEntry(entry: GpaEntryEntity) {
        gpaDao.delete(entry)
        syncManager?.recordLocalDelete(SyncTable.GPA_ENTRIES, entry.id)
    }

    suspend fun importSubjectsToSemester(semester: Int): Int {
        val subjects = subjectDao.getAll()
        if (subjects.isEmpty()) return 0
        val entries = subjects.map { subject ->
            GpaEntryEntity(
                semester = semester.coerceIn(1, 12),
                subjectName = subject.name,
                credits = subject.credits.coerceIn(1, 12),
                gradeLabel = "A",
                gradePoint = 8
            )
        }
        gpaDao.insertAll(entries)
        syncManager?.scheduleDebouncedSync()
        return entries.size
    }

    // AI Study Plan
    fun observeStudyPlanSessions(): Flow<List<StudyPlanSessionEntity>> =
        studyPlanDao.observeAll()

    suspend fun replaceStudyPlan(sessions: List<StudyPlanSessionEntity>) {
        db.withTransaction {
            studyPlanDao.clearAll()
            if (sessions.isNotEmpty()) {
                studyPlanDao.insertAll(sessions)
            }
        }
        syncManager?.scheduleDebouncedSync()
    }

    suspend fun setStudyPlanSessionDone(sessionId: Long, isDone: Boolean) {
        studyPlanDao.setDone(sessionId, isDone)
        syncManager?.recordLocalChange(SyncTable.STUDY_PLAN_SESSIONS, sessionId)
    }

    suspend fun deleteStudyPlanSession(session: StudyPlanSessionEntity) {
        studyPlanDao.delete(session)
        syncManager?.recordLocalDelete(SyncTable.STUDY_PLAN_SESSIONS, session.id)
    }

    suspend fun clearStudyPlan() {
        val existingIds = studyPlanDao.observeAll().first().map { it.id }
        studyPlanDao.clearAll()
        existingIds.forEach { syncManager?.recordLocalDelete(SyncTable.STUDY_PLAN_SESSIONS, it) }
    }

    // Pomodoro study sessions & streak
    fun observeStudySessions(): Flow<List<StudySessionEntity>> =
        studySessionDao.observeAll()

    suspend fun logCompletedStudySession(
        subjectId: Long?,
        subjectName: String,
        modeLabel: String,
        durationMinutes: Int,
        date: LocalDate = LocalDate.now()
    ): Long {
        val id = studySessionDao.insert(
            StudySessionEntity(
                subjectId = subjectId,
                subjectName = subjectName.trim().ifEmpty { "General" },
                modeLabel = modeLabel,
                durationMinutes = durationMinutes.coerceAtLeast(1),
                dateEpochDay = date.toEpochDay(),
                completedAtMillis = System.currentTimeMillis()
            )
        )
        syncManager?.recordLocalChange(SyncTable.STUDY_SESSIONS, id)
        return id
    }

    suspend fun deleteStudySession(session: StudySessionEntity) {
        studySessionDao.delete(session)
        syncManager?.recordLocalDelete(SyncTable.STUDY_SESSIONS, session.id)
    }

    // Syllabus / chapter tracker
    fun observeSyllabusChapters(): Flow<List<SyllabusChapterEntity>> =
        syllabusDao.observeAll()

    suspend fun addSyllabusChapter(subjectId: Long, title: String): Long {
        val id = syllabusDao.insert(
            SyllabusChapterEntity(
                subjectId = subjectId,
                title = title.trim(),
                isDone = false,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        syncManager?.recordLocalChange(SyncTable.SYLLABUS_CHAPTERS, id)
        return id
    }

    suspend fun addSyllabusChaptersBulk(subjectId: Long, titles: List<String>): Int {
        val cleaned = titles.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return 0
        val now = System.currentTimeMillis()
        syllabusDao.insertAll(
            cleaned.mapIndexed { idx, title ->
                SyllabusChapterEntity(
                    subjectId = subjectId,
                    title = title,
                    isDone = false,
                    createdAtMillis = now + idx
                )
            }
        )
        syncManager?.scheduleDebouncedSync()
        return cleaned.size
    }

    suspend fun updateSyllabusChapter(chapter: SyllabusChapterEntity) {
        syllabusDao.update(chapter.copy(title = chapter.title.trim()))
        syncManager?.recordLocalChange(SyncTable.SYLLABUS_CHAPTERS, chapter.id)
    }

    suspend fun setSyllabusChapterDone(chapterId: Long, isDone: Boolean) {
        db.withTransaction {
            syllabusDao.setDone(chapterId, isDone)
            if (isDone) {
                val chapter = syllabusDao.getById(chapterId) ?: return@withTransaction
                val subjectName = subjectDao.getAll()
                    .firstOrNull { it.id == chapter.subjectId }
                    ?.name
                    ?: "Subject"
                val existing = revisionDao.getExistingIntervalsForChapter(chapterId).toSet()
                val newItems = V7Calculators.buildRevisionItemsForChapter(
                    chapterId = chapter.id,
                    subjectId = chapter.subjectId,
                    chapterTitle = chapter.title,
                    subjectName = subjectName,
                    completedDate = LocalDate.now(),
                    existingIntervals = existing,
                    intervals = revisionIntervals.value
                )
                if (newItems.isNotEmpty()) {
                    revisionDao.insertAll(newItems)
                }
            }
        }
        syncManager?.recordLocalChange(SyncTable.SYLLABUS_CHAPTERS, chapterId)
    }

    suspend fun deleteSyllabusChapter(chapter: SyllabusChapterEntity) {
        syllabusDao.delete(chapter)
        syncManager?.recordLocalDelete(SyncTable.SYLLABUS_CHAPTERS, chapter.id)
    }

    // AI Quizzes
    fun observeQuizzes(): Flow<List<QuizWithQuestions>> =
        quizDao.observeAllWithQuestions()

    fun observeQuiz(quizId: Long): Flow<QuizWithQuestions?> =
        quizDao.observeByIdWithQuestions(quizId)

    suspend fun saveGeneratedQuiz(
        subjectName: String,
        chapterName: String,
        drafts: List<QuizQuestionDraft>
    ): Long {
        val quizId = db.withTransaction {
            val cleanSubject = subjectName.trim()
            val cleanChapter = chapterName.trim()
            val title = if (cleanChapter.isNotBlank()) "$cleanChapter Quiz" else "$cleanSubject Quiz"
            val id = quizDao.insertQuiz(
                QuizEntity(
                    title = title,
                    subjectName = cleanSubject,
                    chapterName = cleanChapter,
                    totalQuestions = drafts.size,
                    lastScore = null
                )
            )
            quizDao.insertQuestions(drafts.map { it.toEntity(id) })
            id
        }
        syncManager?.recordLocalChange(SyncTable.QUIZZES, quizId)
        return quizId
    }

    suspend fun saveQuizAttempt(
        quizId: Long,
        questions: List<QuizQuestionEntity>,
        selections: Map<Long, Int>
    ): Int {
        val score = db.withTransaction {
            var count = 0
            questions.forEach { q ->
                val picked = selections[q.id]
                if (picked == q.correctIndex) count++
                quizDao.updateQuestionSelection(q.id, picked)
            }
            quizDao.updateQuizScore(quizId, count)
            count
        }
        questions.forEach { syncManager?.recordLocalChange(SyncTable.QUIZ_QUESTIONS, it.id) }
        syncManager?.recordLocalChange(SyncTable.QUIZZES, quizId)
        return score
    }

    suspend fun deleteQuiz(quiz: QuizEntity) {
        quizDao.deleteQuiz(quiz)
        syncManager?.recordLocalDelete(SyncTable.QUIZZES, quiz.id)
    }

    // AI Flashcards
    fun observeFlashcardDecks(): Flow<List<FlashcardDeckWithCards>> =
        flashcardDao.observeAllDecksWithCards()

    fun observeFlashcardDeck(deckId: Long): Flow<FlashcardDeckWithCards?> =
        flashcardDao.observeDeckWithCards(deckId)

    suspend fun saveGeneratedFlashcardDeck(
        subjectName: String,
        sourceLabel: String,
        drafts: List<FlashcardDraft>
    ): Long {
        val deckId = db.withTransaction {
            val cleanSubject = subjectName.trim()
            val cleanSource = sourceLabel.trim()
            val title = when {
                cleanSource.isNotBlank() && cleanSource.length <= 42 -> cleanSource
                cleanSource.isNotBlank() -> cleanSource.take(39).trimEnd() + "…"
                cleanSubject.isNotBlank() -> "$cleanSubject Flashcards"
                else -> "Study Flashcards"
            }
            val id = flashcardDao.insertDeck(
                FlashcardDeckEntity(
                    title = title,
                    subjectName = cleanSubject,
                    sourceLabel = cleanSource.take(80)
                )
            )
            flashcardDao.insertCards(drafts.map { it.toEntity(id) })
            id
        }
        syncManager?.recordLocalChange(SyncTable.FLASHCARD_DECKS, deckId)
        return deckId
    }

    suspend fun setFlashcardStatus(cardId: Long, status: String) {
        flashcardDao.updateCardStatus(cardId, status)
        syncManager?.recordLocalChange(SyncTable.FLASHCARDS, cardId)
    }

    suspend fun resetFlashcardDeck(deckId: Long) {
        flashcardDao.resetDeckStatuses(deckId, FlashcardStatus.UNSEEN)
        syncManager?.scheduleDebouncedSync()
    }

    suspend fun deleteFlashcardDeck(deck: FlashcardDeckEntity) {
        flashcardDao.deleteDeck(deck)
        syncManager?.recordLocalDelete(SyncTable.FLASHCARD_DECKS, deck.id)
    }

    // Analytics helper
    fun observeAllAttendanceRecords(): Flow<List<AttendanceRecordEntity>> =
        attendanceDao.observeAll()

    // Spaced-repetition Revisions
    fun observeRevisions(): Flow<List<RevisionItemEntity>> =
        revisionDao.observeAll()

    suspend fun setRevisionDone(id: Long, isDone: Boolean) {
        revisionDao.setDone(
            id = id,
            isDone = isDone,
            completedAt = if (isDone) System.currentTimeMillis() else null
        )
        syncManager?.recordLocalChange(SyncTable.REVISION_ITEMS, id)
    }

    suspend fun rescheduleRevisionToToday(id: Long, today: LocalDate = LocalDate.now()) {
        revisionDao.reschedule(id, today.toEpochDay())
        syncManager?.recordLocalChange(SyncTable.REVISION_ITEMS, id)
    }

    suspend fun deleteRevision(item: RevisionItemEntity) {
        revisionDao.delete(item)
        syncManager?.recordLocalDelete(SyncTable.REVISION_ITEMS, item.id)
    }

    // AI Doubt Chat (last 100 messages saved locally)
    fun observeChatMessages(): Flow<List<ChatMessageEntity>> =
        chatDao.observeAll()

    suspend fun addChatMessage(role: String, content: String, subjectTag: String = ""): Long {
        val id = chatDao.insert(
            ChatMessageEntity(
                role = role,
                content = content.trim(),
                subjectTag = subjectTag.trim(),
                createdAtMillis = System.currentTimeMillis()
            )
        )
        chatDao.trimToLatest(100)
        syncManager?.recordLocalChange(SyncTable.CHAT_MESSAGES, id)
        return id
    }

    suspend fun clearChatMessages() {
        val existingIds = chatDao.observeAll().first().map { it.id }
        chatDao.clearAll()
        existingIds.forEach { syncManager?.recordLocalDelete(SyncTable.CHAT_MESSAGES, it) }
    }

    // Internal Marks Tracker (v11)
    fun observeInternalMarks(): Flow<List<InternalMarkEntity>> =
        internalMarkDao.observeAll()

    suspend fun upsertInternalMark(
        subjectId: Long,
        test1: Double?,
        test1Max: Double,
        test2: Double?,
        test2Max: Double,
        assignment: Double?,
        assignmentMax: Double
    ): Long {
        val existing = internalMarkDao.getBySubjectId(subjectId)
        val now = System.currentTimeMillis()
        val entity = InternalMarkEntity(
            id = existing?.id ?: 0L,
            subjectId = subjectId,
            test1 = test1,
            test1Max = test1Max,
            test2 = test2,
            test2Max = test2Max,
            assignment = assignment,
            assignmentMax = assignmentMax,
            updatedAtMillis = now
        )
        return internalMarkDao.insert(entity)
    }

    suspend fun deleteInternalMark(mark: InternalMarkEntity) {
        internalMarkDao.delete(mark)
    }

    // Semester Archive (v11)
    fun observeArchivedSemesters(): Flow<List<ArchivedSemesterEntity>> =
        archivedSemesterDao.observeAll()

    /**
     * Snapshots current subjects (with attendance and internal marks) plus GPA entries
     * into an immutable archived semester row, then clears active semester tables so
     * the student starts fresh. Archived semesters remain readable offline.
     */
    suspend fun archiveCurrentSemesterAndStartNew(
        archiveName: String,
        semesterNumber: Int,
        keepGpaHistory: Boolean = true
    ): Long {
        val cleanName = archiveName.trim().ifEmpty { "Semester ${semesterNumber.coerceIn(1, 20)}" }
        val cleanSemNumber = semesterNumber.coerceIn(1, 20)
        val clearedSubjectIds = mutableListOf<Long>()

        val archiveId = db.withTransaction {
            val subjects = subjectDao.getAll()
            clearedSubjectIds.addAll(subjects.map { it.id })
            val currentTimetable = timetableDao.getAllWithSubject()
            if (currentTimetable.isNotEmpty()) {
                preferences.setLastArchivedTimetableJson(
                    com.studysetu.app.util.TimetableExtras.encodeTimetableSnapshot(currentTimetable)
                )
            }
            val attendanceRecords = attendanceDao.observeAll().first().groupBy { it.subjectId }
            val marksBySubject = internalMarkDao.getAll().associateBy { it.subjectId }
            val gpaEntries = gpaDao.observeAll().first()

            val snapshots = subjects.map { subject ->
                val records = attendanceRecords[subject.id].orEmpty()
                val present = records.count { it.isPresent }
                val total = records.size
                val mark = marksBySubject[subject.id]
                val markSummary = MarksCalculator.summarizeSubjectMark(mark)
                ArchivedSubjectSnapshot(
                    name = subject.name,
                    teacher = subject.teacher,
                    credits = subject.credits,
                    targetPercentage = subject.targetPercentage,
                    presentCount = present,
                    totalCount = total,
                    attendancePercent = StudyCalculators.attendancePercentage(present, total),
                    test1 = mark?.test1,
                    test1Max = mark?.test1Max ?: 20.0,
                    test2 = mark?.test2,
                    test2Max = mark?.test2Max ?: 20.0,
                    assignment = mark?.assignment,
                    assignmentMax = mark?.assignmentMax ?: 10.0,
                    marksPercent = markSummary?.percent
                )
            }

            val totalPresent = snapshots.sumOf { it.presentCount }
            val totalClasses = snapshots.sumOf { it.totalCount }
            val overallAttendance = StudyCalculators.attendancePercentage(totalPresent, totalClasses)
            val overallMarks = MarksCalculator.overallAveragePercent(marksBySubject.values.toList())
            val gpaSummary = StudyCalculators.summarizeGpa(gpaEntries)
            val semGpa = gpaSummary.semesters.firstOrNull { it.semester == cleanSemNumber }?.sgpa

            val archive = ArchivedSemesterEntity(
                name = cleanName,
                semesterNumber = cleanSemNumber,
                archivedAtMillis = System.currentTimeMillis(),
                sgpa = semGpa,
                cgpa = gpaSummary.cgpa,
                overallAttendancePercent = overallAttendance,
                overallMarksPercent = overallMarks,
                subjectsJson = MarksCalculator.encodeArchivedSubjects(snapshots),
                gpaEntriesJson = MarksCalculator.encodeGpaEntries(gpaEntries)
            )
            val id = archivedSemesterDao.insert(archive)

            val sqlDb = db.openHelper.writableDatabase
            // Deleting subjects cascades timetable_entries, attendance_records, exams,
            // syllabus_chapters, revision_items, and internal_marks.
            sqlDb.execSQL("DELETE FROM `subjects`")
            sqlDb.execSQL("DELETE FROM `tasks`")
            sqlDb.execSQL("DELETE FROM `study_plan_sessions`")
            sqlDb.execSQL("DELETE FROM `study_sessions`")
            if (!keepGpaHistory) {
                sqlDb.execSQL("DELETE FROM `gpa_entries`")
            }
            id
        }

        clearedSubjectIds.forEach { preferences.clearAttendanceAlertDay(it) }
        reminderScheduler.rescheduleAllAsync()
        syncManager?.scheduleDebouncedSync()
        onDataChanged()
        return archiveId
    }

    suspend fun deleteArchivedSemester(archive: ArchivedSemesterEntity) {
        archivedSemesterDao.delete(archive)
    }

    // Notes per Subject (v12)
    fun observeSubjectNotes(): Flow<List<SubjectNoteEntity>> =
        subjectNoteDao.observeAll()

    fun observeNotesForSubject(subjectId: Long): Flow<List<SubjectNoteEntity>> =
        subjectNoteDao.observeBySubject(subjectId)

    suspend fun addSubjectNote(
        subjectId: Long,
        title: String,
        content: String,
        extractedText: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        return subjectNoteDao.insert(
            SubjectNoteEntity(
                subjectId = subjectId,
                title = title.trim(),
                content = content.trim(),
                extractedText = extractedText.trim(),
                updatedAtMillis = now
            )
        )
    }

    suspend fun getSubjectNoteById(noteId: Long): SubjectNoteEntity? =
        subjectNoteDao.getById(noteId)

    suspend fun updateSubjectNote(note: SubjectNoteEntity) {
        subjectNoteDao.update(
            note.copy(
                title = note.title.trim(),
                content = note.content.trim(),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteSubjectNote(note: SubjectNoteEntity) {
        val attachments = noteAttachmentDao.getByNote(note.id)
        subjectNoteDao.delete(note)
        attachments.forEach { NoteAttachmentStorage.deleteFileQuietly(it.localPath) }
    }

    // Note Attachments (v12.1 / v13)
    fun observeAllNoteAttachments(): Flow<List<NoteAttachmentEntity>> =
        noteAttachmentDao.observeAll()

    fun observeAttachmentsForNote(noteId: Long): Flow<List<NoteAttachmentEntity>> =
        noteAttachmentDao.observeByNote(noteId)

    suspend fun addNoteAttachment(
        noteId: Long,
        displayName: String,
        mimeType: String,
        localPath: String,
        sizeBytes: Long,
        extractedText: String = ""
    ): Long {
        val id = noteAttachmentDao.insert(
            NoteAttachmentEntity(
                noteId = noteId,
                displayName = displayName.trim(),
                mimeType = mimeType,
                localPath = localPath,
                sizeBytes = sizeBytes,
                extractedText = extractedText.trim()
            )
        )
        recomputeNoteExtractedText(noteId)
        return id
    }

    suspend fun deleteNoteAttachment(attachment: NoteAttachmentEntity) {
        noteAttachmentDao.delete(attachment)
        NoteAttachmentStorage.deleteFileQuietly(attachment.localPath)
        recomputeNoteExtractedText(attachment.noteId)
    }

    private suspend fun recomputeNoteExtractedText(noteId: Long) {
        val attachments = noteAttachmentDao.getByNote(noteId)
        val combined = com.studysetu.app.notes.NoteTextExtractor.capText(
            attachments
                .mapNotNull { att ->
                    val body = att.extractedText.trim()
                    if (body.isEmpty()) null
                    else if (attachments.size > 1) "[${att.displayName}]\n$body"
                    else body
                }
                .joinToString("\n\n")
        )
        subjectNoteDao.updateExtractedText(noteId, combined, System.currentTimeMillis())
    }

    // Backup & Restore (v11)
    suspend fun exportBackupJson(): String = BackupManager.exportBackupJson(db)

    suspend fun restoreFromBackup(payload: BackupPayload): RestoreSummary {
        val summary = BackupManager.restoreBackup(db, payload)
        reminderScheduler.rescheduleAllAsync()
        syncManager?.scheduleDebouncedSync()
        onDataChanged()
        return summary
    }

    /**
     * Optional one-tap sample Indian engineering semester data, only run when
     * the user explicitly clicks "Load sample semester".
     */
    suspend fun loadSampleSemester() {
        db.withTransaction {
            if (subjectDao.count() > 0) return@withTransaction

            val today = LocalDate.now()
            val dsaId = subjectDao.insert(
                SubjectEntity(name = "Data Structures & Algorithms", teacher = "Dr. Meera Nair", credits = 4)
            )
            val dbmsId = subjectDao.insert(
                SubjectEntity(name = "Database Management Systems", teacher = "Prof. Rajesh Kulkarni", credits = 4)
            )
            val osId = subjectDao.insert(
                SubjectEntity(name = "Operating Systems", teacher = "Dr. Ananya Sen", credits = 3)
            )
            val cnId = subjectDao.insert(
                SubjectEntity(name = "Computer Networks", teacher = "Prof. Vikram Deshmukh", credits = 3)
            )
            val mathId = subjectDao.insert(
                SubjectEntity(name = "Discrete Mathematics", teacher = "Dr. Sunita Verma", credits = 4)
            )

            // Timetable Mon–Sat
            val schedule = listOf(
                TimetableEntryEntity(subjectId = dsaId, dayOfWeek = DayOfWeek.MONDAY.value, startMinutes = 540, endMinutes = 600, room = "LT-101"),
                TimetableEntryEntity(subjectId = dbmsId, dayOfWeek = DayOfWeek.MONDAY.value, startMinutes = 615, endMinutes = 675, room = "CS-204"),
                TimetableEntryEntity(subjectId = mathId, dayOfWeek = DayOfWeek.MONDAY.value, startMinutes = 720, endMinutes = 780, room = "LT-102"),
                TimetableEntryEntity(subjectId = osId, dayOfWeek = DayOfWeek.TUESDAY.value, startMinutes = 540, endMinutes = 600, room = "CS-201"),
                TimetableEntryEntity(subjectId = cnId, dayOfWeek = DayOfWeek.TUESDAY.value, startMinutes = 615, endMinutes = 675, room = "CS-205"),
                TimetableEntryEntity(subjectId = dsaId, dayOfWeek = DayOfWeek.TUESDAY.value, startMinutes = 840, endMinutes = 960, room = "Lab-3"),
                TimetableEntryEntity(subjectId = mathId, dayOfWeek = DayOfWeek.WEDNESDAY.value, startMinutes = 540, endMinutes = 600, room = "LT-102"),
                TimetableEntryEntity(subjectId = dbmsId, dayOfWeek = DayOfWeek.WEDNESDAY.value, startMinutes = 615, endMinutes = 675, room = "CS-204"),
                TimetableEntryEntity(subjectId = osId, dayOfWeek = DayOfWeek.WEDNESDAY.value, startMinutes = 720, endMinutes = 780, room = "CS-201"),
                TimetableEntryEntity(subjectId = cnId, dayOfWeek = DayOfWeek.THURSDAY.value, startMinutes = 540, endMinutes = 600, room = "CS-205"),
                TimetableEntryEntity(subjectId = dsaId, dayOfWeek = DayOfWeek.THURSDAY.value, startMinutes = 615, endMinutes = 675, room = "LT-101"),
                TimetableEntryEntity(subjectId = dbmsId, dayOfWeek = DayOfWeek.THURSDAY.value, startMinutes = 840, endMinutes = 960, room = "Lab-1"),
                TimetableEntryEntity(subjectId = osId, dayOfWeek = DayOfWeek.FRIDAY.value, startMinutes = 540, endMinutes = 600, room = "CS-201"),
                TimetableEntryEntity(subjectId = mathId, dayOfWeek = DayOfWeek.FRIDAY.value, startMinutes = 615, endMinutes = 675, room = "LT-102"),
                TimetableEntryEntity(subjectId = cnId, dayOfWeek = DayOfWeek.FRIDAY.value, startMinutes = 720, endMinutes = 780, room = "CS-205"),
                TimetableEntryEntity(subjectId = dsaId, dayOfWeek = DayOfWeek.SATURDAY.value, startMinutes = 600, endMinutes = 660, room = "LT-101"),
                TimetableEntryEntity(subjectId = mathId, dayOfWeek = DayOfWeek.SATURDAY.value, startMinutes = 675, endMinutes = 735, room = "LT-102")
            )
            schedule.forEach { timetableDao.insert(it) }

            // Attendance records (mix above and below 75% to demonstrate guidance)
            suspend fun seedAttendance(subjectId: Long, present: Int, absent: Int) {
                repeat(present) { i ->
                    attendanceDao.insert(
                        AttendanceRecordEntity(
                            subjectId = subjectId,
                            dateEpochDay = today.minusDays((i + 1).toLong()).toEpochDay(),
                            isPresent = true
                        )
                    )
                }
                repeat(absent) { i ->
                    attendanceDao.insert(
                        AttendanceRecordEntity(
                            subjectId = subjectId,
                            dateEpochDay = today.minusDays((present + i + 1).toLong()).toEpochDay(),
                            isPresent = false
                        )
                    )
                }
            }
            seedAttendance(dsaId, present = 10, absent = 2)
            seedAttendance(dbmsId, present = 8, absent = 2)
            seedAttendance(osId, present = 6, absent = 3)   // 66.7% - warning state
            seedAttendance(cnId, present = 9, absent = 1)
            seedAttendance(mathId, present = 7, absent = 2)

            // Exams
            examDao.insert(ExamEntity(subjectId = dsaId, dateEpochDay = today.plusDays(6).toEpochDay(), type = ExamType.INTERNAL))
            examDao.insert(ExamEntity(subjectId = dbmsId, dateEpochDay = today.plusDays(11).toEpochDay(), type = ExamType.INTERNAL))
            examDao.insert(ExamEntity(subjectId = osId, dateEpochDay = today.plusDays(34).toEpochDay(), type = ExamType.END_SEM))
            examDao.insert(ExamEntity(subjectId = cnId, dateEpochDay = today.plusDays(38).toEpochDay(), type = ExamType.END_SEM))

            // Tasks
            taskDao.insert(
                TaskEntity(
                    title = "Submit Binary Trees lab record",
                    subjectId = dsaId,
                    dueDateEpochDay = today.minusDays(1).toEpochDay(),
                    isDone = false
                )
            )
            taskDao.insert(
                TaskEntity(
                    title = "Normalization worksheet (1NF–BCNF)",
                    subjectId = dbmsId,
                    dueDateEpochDay = today.toEpochDay(),
                    isDone = false
                )
            )
            taskDao.insert(
                TaskEntity(
                    title = "CPU scheduling numericals set",
                    subjectId = osId,
                    dueDateEpochDay = today.plusDays(2).toEpochDay(),
                    isDone = false
                )
            )
            taskDao.insert(
                TaskEntity(
                    title = "Prepare OSI model revision notes",
                    subjectId = cnId,
                    dueDateEpochDay = today.plusDays(5).toEpochDay(),
                    isDone = false
                )
            )
            taskDao.insert(
                TaskEntity(
                    title = "Verify exam hall ticket details",
                    subjectId = null,
                    dueDateEpochDay = today.minusDays(2).toEpochDay(),
                    isDone = true
                )
            )

            // Sample GPA history (if empty)
            if (gpaDao.count() == 0) {
                gpaDao.insertAll(
                    listOf(
                        GpaEntryEntity(semester = 1, subjectName = "Engineering Mathematics I", credits = 4, gradePoint = 9, gradeLabel = "A+"),
                        GpaEntryEntity(semester = 1, subjectName = "Programming in C", credits = 4, gradePoint = 10, gradeLabel = "O"),
                        GpaEntryEntity(semester = 1, subjectName = "Engineering Physics", credits = 3, gradePoint = 8, gradeLabel = "A"),
                        GpaEntryEntity(semester = 2, subjectName = "Engineering Mathematics II", credits = 4, gradePoint = 9, gradeLabel = "A+"),
                        GpaEntryEntity(semester = 2, subjectName = "Digital Logic Design", credits = 3, gradePoint = 9, gradeLabel = "A+"),
                        GpaEntryEntity(semester = 2, subjectName = "Data Structures", credits = 4, gradePoint = 8, gradeLabel = "A")
                    )
                )
            }

            // Sample syllabus chapters
            if (syllabusDao.count() == 0) {
                val now = System.currentTimeMillis()
                syllabusDao.insertAll(
                    listOf(
                        SyllabusChapterEntity(subjectId = dsaId, title = "Arrays & Linked Lists", isDone = true, createdAtMillis = now + 1),
                        SyllabusChapterEntity(subjectId = dsaId, title = "Stacks & Queues", isDone = true, createdAtMillis = now + 2),
                        SyllabusChapterEntity(subjectId = dsaId, title = "Trees & Binary Search Trees", isDone = false, createdAtMillis = now + 3),
                        SyllabusChapterEntity(subjectId = dsaId, title = "Graphs & Shortest Paths", isDone = false, createdAtMillis = now + 4),
                        SyllabusChapterEntity(subjectId = dbmsId, title = "ER Modeling", isDone = true, createdAtMillis = now + 5),
                        SyllabusChapterEntity(subjectId = dbmsId, title = "Relational Algebra & SQL", isDone = true, createdAtMillis = now + 6),
                        SyllabusChapterEntity(subjectId = dbmsId, title = "Normalization (1NF–BCNF)", isDone = false, createdAtMillis = now + 7),
                        SyllabusChapterEntity(subjectId = osId, title = "Processes & CPU Scheduling", isDone = true, createdAtMillis = now + 8),
                        SyllabusChapterEntity(subjectId = osId, title = "Deadlocks & Synchronization", isDone = false, createdAtMillis = now + 9)
                    )
                )
            }

            // Sample 3-day study streak
            if (studySessionDao.count() == 0) {
                val now = System.currentTimeMillis()
                studySessionDao.insertAll(
                    listOf(
                        StudySessionEntity(subjectId = dsaId, subjectName = "Data Structures & Algorithms", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = today.minusDays(2).toEpochDay(), completedAtMillis = now - 2L * 86_400_000L),
                        StudySessionEntity(subjectId = dbmsId, subjectName = "Database Management Systems", modeLabel = "50/10", durationMinutes = 50, dateEpochDay = today.minusDays(1).toEpochDay(), completedAtMillis = now - 86_400_000L),
                        StudySessionEntity(subjectId = osId, subjectName = "Operating Systems", modeLabel = "25/5", durationMinutes = 25, dateEpochDay = today.toEpochDay(), completedAtMillis = now - 1_800_000L)
                    )
                )
            }
        }
        reminderScheduler.rescheduleAllAsync()
        syncManager?.scheduleDebouncedSync()
        onDataChanged()
    }
}
