package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.studysetu.app.data.local.entity.QuizEntity
import com.studysetu.app.data.local.entity.QuizQuestionEntity
import kotlinx.coroutines.flow.Flow

data class QuizWithQuestions(
    @Embedded val quiz: QuizEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "quizId"
    )
    val questions: List<QuizQuestionEntity>
)

@Dao
interface QuizDao {
    @Transaction
    @Query("SELECT * FROM quizzes ORDER BY createdAtMillis DESC")
    fun observeAllWithQuestions(): Flow<List<QuizWithQuestions>>

    @Transaction
    @Query("SELECT * FROM quizzes WHERE id = :quizId LIMIT 1")
    fun observeByIdWithQuestions(quizId: Long): Flow<QuizWithQuestions?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: QuizEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(questions: List<QuizQuestionEntity>)

    @Query("UPDATE quizzes SET lastScore = :score WHERE id = :quizId")
    suspend fun updateQuizScore(quizId: Long, score: Int)

    @Query("UPDATE quiz_questions SET lastSelectedIndex = :selectedIndex WHERE id = :questionId")
    suspend fun updateQuestionSelection(questionId: Long, selectedIndex: Int?)

    @Delete
    suspend fun deleteQuiz(quiz: QuizEntity)

    @Query("DELETE FROM quiz_questions WHERE id = :id")
    suspend fun deleteQuestionById(id: Long)
}
