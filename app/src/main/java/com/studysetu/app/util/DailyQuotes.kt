package com.studysetu.app.util

import java.time.LocalDate
import kotlin.math.abs

data class DailyQuote(
    val text: String,
    val author: String
)

object DailyQuotes {
    val allQuotes: List<DailyQuote> = listOf(
        DailyQuote("Success is the sum of small efforts, repeated day in and day out.", "Robert Collier"),
        DailyQuote("Don't watch the clock; do what it does. Keep going.", "Sam Levenson"),
        DailyQuote("The secret of getting ahead is getting started.", "Mark Twain"),
        DailyQuote("Discipline beats motivation on the days you feel tired.", "StudySetu"),
        DailyQuote("Focus on progress, not perfection.", "StudySetu"),
        DailyQuote("It always seems impossible until it's done.", "Nelson Mandela"),
        DailyQuote("One focused hour beats five distracted ones.", "StudySetu"),
        DailyQuote("Future you will thank you for studying today.", "StudySetu"),
        DailyQuote("Hard work beats talent when talent doesn't work hard.", "Tim Notke"),
        DailyQuote("Start where you are. Use what you have. Do what you can.", "Arthur Ashe"),
        DailyQuote("Consistency turns average effort into extraordinary results.", "StudySetu"),
        DailyQuote("Show up for your goals even on slow days.", "StudySetu"),
        DailyQuote("Education is the passport to the future.", "Malcolm X"),
        DailyQuote("A river cuts through rock not because of its power, but because of its persistence.", "Jim Watkins"),
        DailyQuote("Push yourself, because no one else is going to do it for you.", "StudySetu"),
        DailyQuote("Learn a little every day; exams become revision, not panic.", "StudySetu"),
        DailyQuote("Your only competition is who you were yesterday.", "StudySetu"),
        DailyQuote("Dream big, start small, stay consistent.", "StudySetu"),
        DailyQuote("The expert in anything was once a beginner.", "Helen Hayes"),
        DailyQuote("Quality notes today save sleepless nights tomorrow.", "StudySetu"),
        DailyQuote("Believe you can and you're halfway there.", "Theodore Roosevelt"),
        DailyQuote("Fall seven times, stand up eight.", "Japanese Proverb"),
        DailyQuote("Small daily improvements over time lead to stunning results.", "Robin Sharma"),
        DailyQuote("Doubts kill more dreams than failure ever will.", "Suzy Kassem"),
        DailyQuote("Take a deep breath, finish one topic, then the next.", "StudySetu"),
        DailyQuote("Master the basics and the hard problems open up.", "StudySetu"),
        DailyQuote("Action is the foundational key to all success.", "Pablo Picasso"),
        DailyQuote("Strive for progress every single lecture.", "StudySetu"),
        DailyQuote("Read to understand, not just to finish the page.", "StudySetu"),
        DailyQuote("Mistakes are proof that you are trying.", "StudySetu"),
        DailyQuote("Build habits that make exam week feel calm.", "StudySetu"),
        DailyQuote("You don't need to be perfect today — just keep the streak alive.", "StudySetu")
    )

    fun quoteForDay(date: LocalDate = LocalDate.now()): DailyQuote {
        val index = abs(date.toEpochDay().toInt()) % allQuotes.size
        return allQuotes[index]
    }
}
