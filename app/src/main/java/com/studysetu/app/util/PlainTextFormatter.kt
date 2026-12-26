package com.studysetu.app.util

/**
 * Shared plain-text rule and sanitizer for all Gemini AI outputs (Doubt Chat, Quiz explanations,
 * Flashcards, and Study Plan) so raw markdown/LaTeX markers never appear in the UI.
 */
object PlainTextFormatter {

    const val PLAIN_TEXT_AI_RULE =
        "Reply in plain text only — no markdown, no ** or *, no backticks (`), no # headings, and no LaTeX (no $...$ or \\commands). Use simple numbered lines (1., 2., 3.) and the arrow character → instead of \$\\rightarrow\$."

    private val latexReplacements = listOf(
        """\\leftrightarrow""" to "↔",
        """\\Leftrightarrow""" to "⇔",
        """\\rightarrow""" to "→",
        """\\Rightarrow""" to "⇒",
        """\\leftarrow""" to "←",
        """\\Leftarrow""" to "⇐",
        """\\to(?![A-Za-z])""" to "→",
        """\\neq(?![A-Za-z])""" to "≠",
        """\\ne(?![A-Za-z])""" to "≠",
        """\\leq(?![A-Za-z])""" to "≤",
        """\\le(?![A-Za-z])""" to "≤",
        """\\geq(?![A-Za-z])""" to "≥",
        """\\ge(?![A-Za-z])""" to "≥",
        """\\approx(?![A-Za-z])""" to "≈",
        """\\times(?![A-Za-z])""" to "×",
        """\\div(?![A-Za-z])""" to "÷",
        """\\pm(?![A-Za-z])""" to "±",
        """\\infty(?![A-Za-z])""" to "∞",
        """\\cdot(?![A-Za-z])""" to "·",
        """\\sum(?![A-Za-z])""" to "∑"
    ).map { (pattern, replacement) -> Regex(pattern) to replacement }

    private val latexFracRegex = Regex("""\\frac\{([^{}]*)\}\{([^{}]*)\}""")
    private val latexSqrtRegex = Regex("""\\sqrt\{([^{}]*)\}""")
    private val latexTextWrapperRegex = Regex("""\\(?:text|mathrm|mathbf|mathit)\{([^{}]*)\}""")
    private val blockMathRegex = Regex("""\$\$([\s\S]*?)\$\$""")
    private val inlineMathRegex = Regex("""\$(?!\s)([^$\n]*?)(?<!\s)\$""")
    private val codeFenceLineRegex = Regex("""^```[A-Za-z0-9_+-]*\s*$""")
    private val headingPrefixRegex = Regex("""^#{1,6}\s+""")
    private val starBulletPrefixRegex = Regex("""^(\s*)\*\s+""")
    private val boldUnderscoreRegex = Regex("""__([^_\n]+)__""")
    private val multiBlankLinesRegex = Regex("""\n{3,}""")

    fun cleanMarkdownAndLatex(raw: String): String {
        if (raw.isEmpty()) return raw

        var text = raw.replace("\r\n", "\n").replace("\r", "\n")

        // Unwrap display and inline LaTeX delimiters while leaving currency like "$100" intact
        text = blockMathRegex.replace(text) { it.groupValues[1].trim() }
        text = inlineMathRegex.replace(text) { match ->
            val inner = match.groupValues[1]
            if (inner.all { it.isDigit() || it == ',' || it == '.' }) {
                match.value
            } else {
                inner
            }
        }

        // Convert common LaTeX wrappers, fractions, roots, and symbols
        text = latexTextWrapperRegex.replace(text) { it.groupValues[1] }
        text = latexFracRegex.replace(text) { "(${it.groupValues[1]}/${it.groupValues[2]})" }
        text = latexSqrtRegex.replace(text) { "√(${it.groupValues[1]})" }
        latexReplacements.forEach { (regex, replacement) ->
            text = regex.replace(text, replacement)
        }

        // Clean line-level markdown markers (code fences, headings, star bullets)
        val cleanedLines = text.split('\n').mapNotNull { line ->
            if (codeFenceLineRegex.matches(line.trim())) {
                return@mapNotNull null
            }
            var l = headingPrefixRegex.replace(line, "")
            l = starBulletPrefixRegex.replace(l) { "${it.groupValues[1]}• " }
            l = l.replace("**", "")
            l = l.replace("*", "")
            l = l.replace("`", "")
            l = boldUnderscoreRegex.replace(l) { it.groupValues[1] }
            l.trimEnd()
        }

        return multiBlankLinesRegex
            .replace(cleanedLines.joinToString("\n"), "\n\n")
            .trim()
    }
}
