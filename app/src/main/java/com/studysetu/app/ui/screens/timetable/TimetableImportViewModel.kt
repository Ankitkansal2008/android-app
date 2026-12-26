package com.studysetu.app.ui.screens.timetable

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studysetu.app.data.local.entity.SubjectEntity
import com.studysetu.app.data.repository.StudyRepository
import com.studysetu.app.importer.GeminiParseResult
import com.studysetu.app.importer.GeminiTimetableParser
import com.studysetu.app.importer.ImportSaveSummary
import com.studysetu.app.importer.ImportedClassDraft
import com.studysetu.app.importer.TimetableTextExtractor
import com.studysetu.app.importer.TimetableImportValidation
import com.studysetu.app.settings.AiTarget
import com.studysetu.app.settings.GeminiApiKeyHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class ImportStep {
    data object Idle : ImportStep()
    data class ExtractingText(val sourceLabel: String) : ImportStep()
    data object ParsingWithGemini : ImportStep()
    data object Preview : ImportStep()
    data class Error(
        val title: String,
        val message: String,
        val canRetryParsing: Boolean,
        val showSettingsAction: Boolean = false
    ) : ImportStep()
    data object Saving : ImportStep()
}

data class TimetableImportUiState(
    val step: ImportStep = ImportStep.Idle,
    val isApiKeyConfigured: Boolean = false,
    val extractedText: String = "",
    val drafts: List<ImportedClassDraft> = emptyList(),
    val existingSubjects: List<SubjectEntity> = emptyList(),
    val expectedDayCounts: Map<Int, Int>? = null
) {
    val validation: TimetableImportValidation
        get() = GeminiTimetableParser.validateImportedDrafts(drafts, expectedDayCounts)

    val selectedDraftsCount: Int
        get() = drafts.count { it.selected && it.isValid }

    val newSubjectsCount: Int
        get() {
            val existingKeys = existingSubjects
                .map { GeminiTimetableParser.normalizeSubjectKey(it.name) }
                .filter { it.isNotEmpty() }
                .toSet()
            return drafts
                .filter { it.selected && it.isValid }
                .map { GeminiTimetableParser.normalizeSubjectKey(it.subjectName) }
                .filter { it.isNotEmpty() && it !in existingKeys }
                .distinct()
                .size
        }

    fun isNewSubject(subjectName: String): Boolean {
        val key = GeminiTimetableParser.normalizeSubjectKey(subjectName)
        if (key.isEmpty()) return false
        return existingSubjects.none { GeminiTimetableParser.normalizeSubjectKey(it.name) == key }
    }
}

class TimetableImportViewModel(
    private val repository: StudyRepository
) : ViewModel() {

    private val step = MutableStateFlow<ImportStep>(ImportStep.Idle)
    private val extractedText = MutableStateFlow("")
    private var extractedImagesBase64: List<String> = emptyList()
    private val drafts = MutableStateFlow<List<ImportedClassDraft>>(emptyList())
    private val expectedDayCounts = MutableStateFlow<Map<Int, Int>?>(null)
    private var nextDraftId = 10_000L

    private val subjectsAndKeyFlow = combine(
        repository.observeSubjects(),
        repository.customGeminiApiKey
    ) { subjects, savedKey ->
        subjects to (GeminiApiKeyHelper.resolveAiTarget(savedKey) !is AiTarget.None)
    }

    val uiState: StateFlow<TimetableImportUiState> = combine(
        step,
        extractedText,
        drafts,
        subjectsAndKeyFlow,
        expectedDayCounts
    ) { currentStep, text, draftList, (subjects, keyConfigured), expected ->
        TimetableImportUiState(
            step = currentStep,
            isApiKeyConfigured = keyConfigured,
            extractedText = text,
            drafts = draftList,
            existingSubjects = subjects,
            expectedDayCounts = expected
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TimetableImportUiState(
            isApiKeyConfigured = repository.isGeminiApiKeyConfigured()
        )
    )

    fun processFile(context: Context, uri: Uri, sourceLabel: String) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            drafts.value = emptyList()
            extractedText.value = ""
            extractedImagesBase64 = emptyList()
            step.value = ImportStep.ExtractingText(sourceLabel)

            val extraction = try {
                TimetableTextExtractor.extractWithImages(appContext, uri)
            } catch (e: Exception) {
                step.value = ImportStep.Error(
                    title = "Could not read file",
                    message = e.localizedMessage
                        ?: "Unable to extract text from the selected file. Try a clearer photo or add classes manually.",
                    canRetryParsing = false
                )
                return@launch
            }

            extractedText.value = extraction.ocrText
            extractedImagesBase64 = extraction.imageBase64List
            if (extraction.ocrText.isBlank() && extraction.imageBase64List.isEmpty()) {
                step.value = ImportStep.Error(
                    title = "No text detected",
                    message = "ML Kit could not find readable text in this file. Try a brighter, sharper photo or add your timetable manually.",
                    canRetryParsing = false
                )
                return@launch
            }

            parseExtractedTextWithGemini(appContext, extraction.ocrText, extraction.imageBase64List)
        }
    }

    fun retryGeminiParsing(context: Context) {
        val text = extractedText.value
        val images = extractedImagesBase64
        if (text.isBlank() && images.isEmpty()) {
            step.value = ImportStep.Idle
            return
        }
        viewModelScope.launch {
            parseExtractedTextWithGemini(context.applicationContext, text, images)
        }
    }

    private suspend fun parseExtractedTextWithGemini(
        context: Context,
        text: String,
        imagesBase64: List<String>
    ) {
        val target = repository.resolveAiTarget()
        if (target is AiTarget.None) {
            step.value = ImportStep.Error(
                title = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                message = "Open Settings to paste a free Gemini API key for AI timetable parsing. Meanwhile, you can add your classes manually.",
                canRetryParsing = false,
                showSettingsAction = true
            )
            return
        }

        step.value = ImportStep.ParsingWithGemini
        val knownSubjects = uiState.value.existingSubjects
            .map { GeminiTimetableParser.cleanSubjectName(it.name) }
            .filter { it.isNotEmpty() }
            .distinctBy { GeminiTimetableParser.normalizeSubjectKey(it) }

        when (
            val result = GeminiTimetableParser.parseWithGemini(
                context = context,
                extractedText = text,
                knownSubjects = knownSubjects,
                pageImagesBase64 = imagesBase64,
                target = target
            )
        ) {
            is GeminiParseResult.Success -> {
                val indexed = result.drafts.mapIndexed { idx, draft ->
                    draft.copy(draftId = (idx + 1).toLong())
                }
                nextDraftId = (indexed.size + 100).toLong()
                drafts.value = indexed
                step.value = ImportStep.Preview
            }

            GeminiParseResult.MissingApiKey -> {
                step.value = ImportStep.Error(
                    title = GeminiApiKeyHelper.MISSING_API_KEY_MESSAGE,
                    message = "Open Settings to paste a free Gemini API key for AI timetable parsing. You can also add classes manually.",
                    canRetryParsing = false,
                    showSettingsAction = true
                )
            }

            GeminiParseResult.DailyLimit -> {
                step.value = ImportStep.Error(
                    title = "Free daily limit reached",
                    message = GeminiApiKeyHelper.DAILY_LIMIT_MESSAGE,
                    canRetryParsing = false,
                    showSettingsAction = true
                )
            }

            GeminiParseResult.NoInternet -> {
                step.value = ImportStep.Error(
                    title = "No internet connection",
                    message = "Text was extracted on device, but connecting to Gemini requires internet. Reconnect and tap Retry, or add your timetable manually.",
                    canRetryParsing = true
                )
            }

            GeminiParseResult.EmptyText -> {
                step.value = ImportStep.Error(
                    title = "No text detected",
                    message = "Try a clearer photo or PDF of your timetable, or add classes manually.",
                    canRetryParsing = false
                )
            }

            is GeminiParseResult.ApiError -> {
                step.value = ImportStep.Error(
                    title = "Could not parse with Gemini",
                    message = "${result.message} You can retry or add your timetable manually.",
                    canRetryParsing = true
                )
            }

            is GeminiParseResult.ParseError -> {
                step.value = ImportStep.Error(
                    title = "Unexpected AI response",
                    message = "${result.message} You can retry or add classes manually.",
                    canRetryParsing = true
                )
            }
        }
    }

    fun setExpectedDayCounts(counts: Map<Int, Int>?) {
        expectedDayCounts.value = counts
    }

    fun toggleDraftSelected(draftId: Long, selected: Boolean) {
        drafts.value = drafts.value.map {
            if (it.draftId == draftId) it.copy(selected = selected) else it
        }
    }

    fun saveDraftEdit(
        editingDraftId: Long?,
        dayOfWeek: Int,
        subjectName: String,
        startMinutes: Int,
        endMinutes: Int,
        room: String,
        teacher: String = ""
    ) {
        val cleanName = GeminiTimetableParser.cleanSubjectName(subjectName)
        if (cleanName.isEmpty()) return

        val canonicalName = GeminiTimetableParser.resolveCanonicalSubjectName(
            cleanName,
            uiState.value.existingSubjects.map { it.name }
        )
        val cleanTeacher = GeminiTimetableParser.cleanSubjectName(teacher)

        val current = drafts.value.toMutableList()
        if (editingDraftId == null) {
            current.add(
                ImportedClassDraft(
                    draftId = nextDraftId++,
                    dayOfWeek = dayOfWeek,
                    subjectName = canonicalName,
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    room = room.trim(),
                    teacher = cleanTeacher,
                    selected = true
                )
            )
        } else {
            val idx = current.indexOfFirst { it.draftId == editingDraftId }
            if (idx >= 0) {
                current[idx] = current[idx].copy(
                    dayOfWeek = dayOfWeek,
                    subjectName = canonicalName,
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                    room = room.trim(),
                    teacher = cleanTeacher,
                    selected = true
                )
            }
        }
        drafts.value = GeminiTimetableParser.deduplicateDrafts(current).sortedWith(
            compareBy({ it.dayOfWeek }, { it.startMinutes }, { it.subjectName })
        )
    }

    fun deleteDraft(draftId: Long) {
        drafts.value = drafts.value.filterNot { it.draftId == draftId }
    }

    fun saveAllSelected(onComplete: (ImportSaveSummary) -> Unit) {
        val toSave = GeminiTimetableParser.deduplicateDrafts(
            drafts.value.filter {
                it.selected && it.isValid && GeminiTimetableParser.cleanSubjectName(it.subjectName).isNotEmpty()
            }
        )
        if (toSave.isEmpty()) return

        step.value = ImportStep.Saving
        viewModelScope.launch {
            val summary = repository.saveImportedTimetable(toSave)
            onComplete(summary)
        }
    }

    fun reset() {
        drafts.value = emptyList()
        extractedText.value = ""
        extractedImagesBase64 = emptyList()
        expectedDayCounts.value = null
        step.value = ImportStep.Idle
    }
}
