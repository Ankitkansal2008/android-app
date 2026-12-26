package com.studysetu.app

import com.studysetu.app.practice.GeminiPracticeGenerator
import com.studysetu.app.studyplan.GeminiStudyPlanGenerator
import com.studysetu.app.util.PlainTextFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PlainTextFormatterTest {

    @Test
    fun cleanMarkdownAndLatex_stripsMarkdownAndConvertsLatexArrows() {
        val raw = """
            ### **Deadlock** Basics
            * **Mutual Exclusion**: only one process uses `resource_a`
            * *Hold and Wait*: P1 $\rightarrow$ P2 $\Rightarrow$ cycle
            ```c
            int x = 1;
            ```
            Time complexity: ${'$'}O(n \log n)$ and $\frac{a}{b} \leq \sqrt{n}$
            Price stays $100 and $200.
        """.trimIndent()

        val cleaned = PlainTextFormatter.cleanMarkdownAndLatex(raw)

        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("*"))
        assertFalse(cleaned.contains("`"))
        assertFalse(cleaned.contains("###"))
        assertFalse(cleaned.contains("""$\rightarrow$"""))
        assertFalse(cleaned.contains("""\rightarrow"""))
        assertFalse(cleaned.contains("""\Rightarrow"""))
        assertTrue(cleaned.contains("Deadlock Basics"))
        assertTrue(cleaned.contains("• Mutual Exclusion: only one process uses resource_a"))
        assertTrue(cleaned.contains("P1 → P2 ⇒ cycle"))
        assertTrue(cleaned.contains("int x = 1;"))
        assertTrue(cleaned.contains("(a/b) ≤ √(n)"))
        assertTrue(cleaned.contains("Price stays \$100 and \$200."))
    }

    @Test
    fun parsers_cleanQuizExplanationsAndStudyPlanTopics() {
        val quizJson = """
            [
              {
                "question": "What does **LIFO** mean?",
                "options": ["`Last` In First Out", "First $\\rightarrow$ Last", "*Random*", "None"],
                "correctIndex": 0,
                "explanation": "**Stack** pops the *last* pushed item $\\rightarrow$ `top()`."
              }
            ]
        """.trimIndent()
        val quiz = GeminiPracticeGenerator.parseQuizJson(quizJson)
        assertEquals(1, quiz.size)
        assertEquals("What does LIFO mean?", quiz[0].question)
        assertEquals("Last In First Out", quiz[0].options[0])
        assertEquals("First → Last", quiz[0].options[1])
        assertEquals("Random", quiz[0].options[2])
        assertEquals("Stack pops the last pushed item → top().", quiz[0].explanation)

        val planJson = """
            [
              {
                "date": "2026-01-15",
                "subject": "**OS**",
                "topic": "Deadlocks $\\rightarrow$ *Banker's* `algorithm`",
                "minutes": 60
              }
            ]
        """.trimIndent()
        val plan = GeminiStudyPlanGenerator.parseStudyPlanJson(planJson, LocalDate.of(2026, 1, 15))
        assertEquals(1, plan.size)
        assertEquals("OS", plan[0].subjectName)
        assertEquals("Deadlocks → Banker's algorithm", plan[0].topic)
    }

    @Test
    fun plainTextAiRule_mentionsKeyRestrictions() {
        val rule = PlainTextFormatter.PLAIN_TEXT_AI_RULE
        assertTrue(rule.contains("plain text", ignoreCase = true))
        assertTrue(rule.contains("→"))
        assertTrue(rule.contains("backtick", ignoreCase = true))
        assertTrue(rule.contains("LaTeX", ignoreCase = true))
    }
}
