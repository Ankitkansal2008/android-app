package com.studysetu.app

import com.studysetu.app.data.local.entity.QuizQuestionEntity
import com.studysetu.app.practice.GeminiPracticeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiPracticeGeneratorTest {

    @Test
    fun parseQuizJson_parsesFiveMcqsWithNestedOptionsAndClampsIndex() {
        val raw = """
            ```json
            [
              {
                "question": "Which data structure uses LIFO order?",
                "options": ["Queue", "Stack", "Heap", "Graph"],
                "correctIndex": 1,
                "explanation": "Stack inserts and removes elements from the same end (Last In, First Out)."
              },
              {
                "question": "What is the time complexity of binary search?",
                "options": ["O(1)", "O(n)", "O(log n)", "O(n log n)"],
                "correctIndex": 2,
                "explanation": "Each comparison halves the search space."
              },
              {
                "question": "Invalid question with only 2 options",
                "options": ["Yes", "No"],
                "correctIndex": 0,
                "explanation": "Should be skipped."
              },
              {
                "question": "Which normal form removes transitive dependencies?",
                "options": ["1NF", "2NF", "3NF", "UNF"],
                "correctIndex": 99,
                "explanation": ""
              }
            ]
            ```
        """.trimIndent()

        val parsed = GeminiPracticeGenerator.parseQuizJson(raw)
        assertEquals(3, parsed.size)

        assertEquals("Which data structure uses LIFO order?", parsed[0].question)
        assertEquals(listOf("Queue", "Stack", "Heap", "Graph"), parsed[0].options)
        assertEquals(1, parsed[0].correctIndex)
        assertTrue(parsed[0].explanation.contains("Last In, First Out"))

        assertEquals(2, parsed[1].correctIndex)

        // Out-of-bounds index clamped to 3; blank explanation gets default fallback
        assertEquals(3, parsed[2].correctIndex)
        assertTrue(parsed[2].explanation.isNotBlank())
    }

    @Test
    fun parseFlashcardsJson_parsesValidCardsAndSkipsBlanks() {
        val raw = """
            [
              {"front": "ACID", "back": "Atomicity, Consistency, Isolation, Durability."},
              {"front": "Deadlock conditions", "back": "Mutual exclusion, Hold & wait, No preemption, Circular wait."},
              {"front": "", "back": "Should be ignored"},
              {"front": "Missing back", "back": "   "}
            ]
        """.trimIndent()

        val cards = GeminiPracticeGenerator.parseFlashcardsJson(raw)
        assertEquals(2, cards.size)
        assertEquals("ACID", cards[0].front)
        assertTrue(cards[0].back.contains("Atomicity"))
        assertEquals("Deadlock conditions", cards[1].front)
    }

    @Test
    fun parseJsonStringArray_handlesEscapedQuotesAndWhitespace() {
        val options = GeminiPracticeGenerator.parseJsonStringArray(
            """[ "Option \"A\"" , "B, with comma" , "Line\nC" , "D" ]"""
        )
        assertEquals(4, options.size)
        assertEquals("Option \"A\"", options[0])
        assertEquals("B, with comma", options[1])
        assertEquals("Line\nC", options[2])
        assertEquals("D", options[3])
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseQuizJson_throwsWhenNoArrayPresent() {
        GeminiPracticeGenerator.parseQuizJson("No JSON here!")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseFlashcardsJson_throwsWhenNoArrayPresent() {
        GeminiPracticeGenerator.parseFlashcardsJson("Plain text output")
    }

    @Test
    fun calculateQuizScore_countsExactMatches() {
        val q1 = QuizQuestionEntity(id = 10, quizId = 1, question = "Q1", optionA = "a", optionB = "b", optionC = "c", optionD = "d", correctIndex = 0, explanation = "e")
        val q2 = QuizQuestionEntity(id = 11, quizId = 1, question = "Q2", optionA = "a", optionB = "b", optionC = "c", optionD = "d", correctIndex = 2, explanation = "e")
        val q3 = QuizQuestionEntity(id = 12, quizId = 1, question = "Q3", optionA = "a", optionB = "b", optionC = "c", optionD = "d", correctIndex = 3, explanation = "e")

        val score = GeminiPracticeGenerator.calculateQuizScore(
            questions = listOf(q1, q2, q3),
            selections = mapOf(10L to 0, 11L to 1, 12L to 3)
        )
        assertEquals(2, score)
    }
}
