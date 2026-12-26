package com.studysetu.app

import com.studysetu.app.importer.GeminiTimetableParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiTimetableParserTest {

    @Test
    fun parseTimetableJson_parsesStrictArrayAndSorts() {
        val raw = """
            [
              {"day":"Wed","subject":"Operating Systems","startTime":"14:00","endTime":"15:00","room":"Room-201"},
              {"day":"Mon","subject":"Data Structures","startTime":"09:00","endTime":"10:00","room":"Room-101"},
              {"day":"Mon","subject":"DBMS","startTime":"10:15","endTime":"11:15","room":""}
            ]
        """.trimIndent()

        val result = GeminiTimetableParser.parseTimetableJson(raw)
        assertEquals(3, result.size)
        assertEquals("Data Structures", result[0].subjectName)
        assertEquals(1, result[0].dayOfWeek)
        assertEquals(9 * 60, result[0].startMinutes)
        assertEquals(10 * 60, result[0].endMinutes)
        assertEquals("Room-101", result[0].room)

        assertEquals("DBMS", result[1].subjectName)
        assertEquals("", result[1].room)

        assertEquals("Operating Systems", result[2].subjectName)
        assertEquals(3, result[2].dayOfWeek)
        assertEquals(14 * 60, result[2].startMinutes)
    }

    @Test
    fun parseTimetableJson_stripsCodeFencesAndHandlesAmPmAndNullRoom() {
        val raw = """
            ```json
            [
              {"day":"Tuesday","subject":"Networks","startTime":"2:30 PM","endTime":"4:00 PM","room":"null"},
              {"day":"Sun","subject":"Ignored Sunday","startTime":"10:00","endTime":"11:00","room":"X"}
            ]
            ```
        """.trimIndent()

        val result = GeminiTimetableParser.parseTimetableJson(raw)
        assertEquals(1, result.size)
        assertEquals(2, result[0].dayOfWeek)
        assertEquals(14 * 60 + 30, result[0].startMinutes)
        assertEquals(16 * 60, result[0].endMinutes)
        assertEquals("", result[0].room)
        assertTrue(result[0].isValid)
    }

    @Test
    fun parseTimetableJson_infersOneHourIfEndTimeInvalid() {
        val raw = """
            [{"day":"Fri","subject":"Maths","startTime":"11:00","endTime":"10:00","room":"Room-102"}]
        """.trimIndent()

        val result = GeminiTimetableParser.parseTimetableJson(raw)
        assertEquals(1, result.size)
        assertEquals(11 * 60, result[0].startMinutes)
        assertEquals(12 * 60, result[0].endMinutes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseTimetableJson_throwsWhenNoArrayPresent() {
        GeminiTimetableParser.parseTimetableJson("Sorry, I cannot help with that.")
    }

    @Test
    fun parseDayAndTimeHelpers_handleEdgeCases() {
        assertEquals(1, GeminiTimetableParser.parseDayOfWeek("monday"))
        assertEquals(4, GeminiTimetableParser.parseDayOfWeek("Thurs"))
        assertEquals(6, GeminiTimetableParser.parseDayOfWeek("SAT"))
        assertNull(GeminiTimetableParser.parseDayOfWeek("Sunday"))

        assertEquals(0, GeminiTimetableParser.parseTimeToMinutes("12:00 AM"))
        assertEquals(12 * 60, GeminiTimetableParser.parseTimeToMinutes("12:00 PM"))
        assertEquals(15 * 60 + 45, GeminiTimetableParser.parseTimeToMinutes("15:45"))
        assertEquals(9 * 60, GeminiTimetableParser.parseTimeToMinutes("9 AM"))
        assertNull(GeminiTimetableParser.parseTimeToMinutes("25:00"))
        assertNull(GeminiTimetableParser.parseTimeToMinutes("invalid"))
    }

    @Test
    fun parseTimetableJson_validatesSampleTimetableAndKeepsLabsSeparate() {
        val knownSubjects = listOf(
            "Subject 1",
            "Subject 2",
            "Subject 2 Lab",
            "Subject 3",
            "Subject 3 Lab",
            "Subject 4",
            "Subject 5"
        )
        val raw = """
            [
              {"day":"Mon","subject":"Subject 1","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Mon","subject":"subject 2 lab","startTime":"10:30","endTime":"11:30","room":""},
              {"day":"Mon","subject":"Subject 2 Lab","startTime":"11:30","endTime":"12:30","room":""},
              {"day":"Mon","subject":"Subject  3","startTime":"13:30","endTime":"14:30","room":""},

              {"day":"Tue","subject":"Subject 2","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Tue","subject":"Subject 4","startTime":"10:30","endTime":"11:30","room":""},
              {"day":"Tue","subject":"Subject 3 Lab","startTime":"13:30","endTime":"14:30","room":""},

              {"day":"Wed","subject":"Subject 3","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Wed","subject":"Subject 1","startTime":"13:30","endTime":"14:30","room":""},
              {"day":"Wed","subject":"<empty>","startTime":"14:30","endTime":"15:30","room":""},

              {"day":"Thu","subject":"Subject 2","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Thu","subject":"Subject 5","startTime":"13:30","endTime":"14:30","room":""},

              {"day":"Fri","subject":"Subject 4","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Fri","subject":"Subject 3 Lab","startTime":"13:30","endTime":"14:30","room":""},
              {"day":"Fri","subject":"   ","startTime":"14:30","endTime":"15:30","room":""}
            ]
        """.trimIndent()

        val drafts = GeminiTimetableParser.parseTimetableJson(raw, knownSubjects)
        val expected = mapOf(1 to 4, 2 to 3, 3 to 2, 4 to 2, 5 to 2, 6 to 0)
        val validation = GeminiTimetableParser.validateImportedDrafts(drafts, expected)

        assertEquals(expected, validation.dayCounts)
        assertTrue(validation.mismatches.isEmpty())
        assertTrue(validation.blankSubjectDraftIds.isEmpty())
        assertTrue(validation.duplicateSlotDraftIds.isEmpty())
        assertEquals(13, drafts.size)

        // Ensure labs stayed distinct from theory and whitespace/casing resolved canonically
        val uniqueSubjectKeys = drafts.map { GeminiTimetableParser.normalizeSubjectKey(it.subjectName) }.toSet()
        assertEquals(7, uniqueSubjectKeys.size)
        assertTrue(drafts.any { it.dayOfWeek == 1 && it.startMinutes == 10 * 60 + 30 && it.subjectName == "Subject 2 Lab" })
        assertTrue(drafts.any { it.dayOfWeek == 2 && it.startMinutes == 13 * 60 + 30 && it.subjectName == "Subject 3 Lab" })
        assertTrue(drafts.any { it.dayOfWeek == 3 && it.startMinutes == 13 * 60 + 30 && it.subjectName == "Subject 1" })
        assertTrue(drafts.none { it.dayOfWeek == 3 && it.startMinutes == 14 * 60 + 30 })
        assertTrue(drafts.any { it.dayOfWeek == 4 && it.startMinutes == 13 * 60 + 30 && it.subjectName == "Subject 5" })
    }

    @Test
    fun parseTimetableJson_deduplicatesIdenticalRowsAndSkipsEmptyTokens() {
        val raw = """
            [
              {"day":"Mon","subject":"Subject 1","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Mon","subject":"subject 1","startTime":"09:30","endTime":"10:30","room":"R-102"},
              {"day":"Mon","subject":"Lunch","startTime":"12:30","endTime":"13:30","room":""},
              {"day":"Tue","subject":"-","startTime":"14:30","endTime":"15:30","room":""},
              {"day":"Wed","subject":"","startTime":"14:30","endTime":"15:30","room":""}
            ]
        """.trimIndent()

        val result = GeminiTimetableParser.parseTimetableJson(raw)
        assertEquals(1, result.size)
        assertEquals("R-102", result[0].room)
    }

    @Test
    fun validateImportedDrafts_flagsMismatchedDayCountDuplicateSlotAndBlankSubject() {
        val drafts = listOf(
            com.studysetu.app.importer.ImportedClassDraft(1, 3, "Subject 1", 13 * 60 + 30, 14 * 60 + 30, ""),
            com.studysetu.app.importer.ImportedClassDraft(2, 3, "Subject 2", 13 * 60 + 30, 14 * 60 + 30, ""),
            com.studysetu.app.importer.ImportedClassDraft(3, 3, "   ", 14 * 60 + 30, 15 * 60 + 30, "")
        )
        val expected = mapOf(1 to 0, 2 to 0, 3 to 1, 4 to 0, 5 to 0, 6 to 0)
        val validation = GeminiTimetableParser.validateImportedDrafts(drafts, expected)

        assertTrue(validation.hasIssues)
        assertEquals(setOf(1L, 2L), validation.duplicateSlotDraftIds)
        assertEquals(setOf(3L), validation.blankSubjectDraftIds)
        assertEquals(1, validation.mismatches.size)
        assertEquals(3, validation.mismatches[0].dayOfWeek)
        assertEquals(1, validation.mismatches[0].expected)
        assertEquals(2, validation.mismatches[0].actual)
    }

    @Test
    fun resolveCanonicalSubjectName_neverMergesLabAndTheory() {
        val known = listOf("Subject 2", "Subject 2 Lab", "Subject 3", "Subject 3 Lab")
        assertEquals("Subject 2 Lab", GeminiTimetableParser.resolveCanonicalSubjectName("subject 2 lab", known))
        assertEquals("Subject 2", GeminiTimetableParser.resolveCanonicalSubjectName("subject 2", known))
        assertEquals("Subject 3 Lab", GeminiTimetableParser.resolveCanonicalSubjectName("Subject  3  LAB", known))
        assertEquals("SUB2 LAB", GeminiTimetableParser.resolveCanonicalSubjectName("SUB2 LAB", known))
        assertEquals("", GeminiTimetableParser.resolveCanonicalSubjectName("   ", known))
    }

    @Test
    fun parseTeacherLegend_andResolveFacultyCodes() {
        val legendText = """
            TA = Prof. Teacher A, TB = Dr. Teacher B, TC = Ms. Teacher C, TD = Mr. Teacher D
            TE - Dr. Teacher E | TF: Ms. Teacher F | TG = Prof. Teacher G | TH = Dr. Teacher H
        """.trimIndent()

        val legend = GeminiTimetableParser.parseTeacherLegend(legendText)
        assertEquals(8, legend.size)
        assertEquals("Prof. Teacher A", legend["TA"])
        assertEquals("Dr. Teacher B", legend["TB"])
        assertEquals("Ms. Teacher C", legend["TC"])
        assertEquals("Mr. Teacher D", legend["TD"])
        assertEquals("Dr. Teacher E", legend["TE"])
        assertEquals("Ms. Teacher F", legend["TF"])
        assertEquals("Prof. Teacher G", legend["TG"])
        assertEquals("Dr. Teacher H", legend["TH"])

        val raw = """
            [
              {"day":"Mon","subject":"Subject 1","startTime":"09:30","endTime":"10:30","room":"","teacherCode":"TA","teacher":""},
              {"day":"Mon","subject":"Subject 2 Lab","startTime":"10:30","endTime":"11:30","room":"","teacherCode":"TB","teacher":""},
              {"day":"Mon","subject":"Subject 3","startTime":"13:30","endTime":"14:30","room":"","teacherCode":"TC","teacher":""},
              {"day":"Mon","subject":"Subject 4","startTime":"14:30","endTime":"15:30","room":"","teacherCode":"","teacher":"TD"},
              {"day":"Tue","subject":"Subject 5","startTime":"10:30","endTime":"11:30","room":"","teacherCode":"TE","teacher":""},
              {"day":"Tue","subject":"Subject 6","startTime":"14:30","endTime":"15:30","room":"","teacherCode":"TF","teacher":""},
              {"day":"Thu","subject":"Subject 7","startTime":"13:30","endTime":"14:30","room":"","teacherCode":"TG","teacher":""},
              {"day":"Fri","subject":"Subject 3 Lab","startTime":"13:30","endTime":"14:30","room":"","teacherCode":"TH","teacher":""}
            ]
        """.trimIndent()

        val drafts = GeminiTimetableParser.parseTimetableJson(raw, teacherLegend = legend)
        val bySubject = drafts.associateBy { it.subjectName }
        assertEquals("Prof. Teacher A", bySubject["Subject 1"]?.teacher)
        assertEquals("TA", bySubject["Subject 1"]?.teacherCode)
        assertEquals("Dr. Teacher B", bySubject["Subject 2 Lab"]?.teacher)
        assertEquals("Ms. Teacher C", bySubject["Subject 3"]?.teacher)
        assertEquals("Mr. Teacher D", bySubject["Subject 4"]?.teacher)
        assertEquals("Dr. Teacher E", bySubject["Subject 5"]?.teacher)
        assertEquals("Ms. Teacher F", bySubject["Subject 6"]?.teacher)
        assertEquals("Prof. Teacher G", bySubject["Subject 7"]?.teacher)
        assertEquals("Dr. Teacher H", bySubject["Subject 3 Lab"]?.teacher)
    }

    @Test
    fun validateImportedDrafts_catchesShiftedImportCounts() {
        val shiftedRaw = """
            [
              {"day":"Mon","subject":"Subject 1","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Mon","subject":"Subject 2 Lab","startTime":"10:30","endTime":"11:30","room":""},
              {"day":"Mon","subject":"Subject 2 Lab","startTime":"11:30","endTime":"12:30","room":""},
              {"day":"Mon","subject":"Subject 3","startTime":"13:30","endTime":"14:30","room":""},
              {"day":"Tue","subject":"Subject 2","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Tue","subject":"Subject 4","startTime":"10:30","endTime":"11:30","room":""},
              {"day":"Wed","subject":"Subject 3","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Wed","subject":"Subject 1","startTime":"10:30","endTime":"11:30","room":""},
              {"day":"Wed","subject":"Subject 5","startTime":"13:30","endTime":"14:30","room":""},
              {"day":"Thu","subject":"Subject 2","startTime":"09:30","endTime":"10:30","room":""},
              {"day":"Fri","subject":"Subject 4","startTime":"09:30","endTime":"10:30","room":""}
            ]
        """.trimIndent()

        val drafts = GeminiTimetableParser.parseTimetableJson(shiftedRaw)
        assertEquals(11, drafts.size)
        val expected = mapOf(1 to 4, 2 to 3, 3 to 2, 4 to 2, 5 to 2, 6 to 0)
        val validation = GeminiTimetableParser.validateImportedDrafts(drafts, expected)
        assertTrue(validation.hasIssues)
        assertEquals(setOf(2, 3, 4, 5), validation.mismatches.map { it.dayOfWeek }.toSet())
    }
}
