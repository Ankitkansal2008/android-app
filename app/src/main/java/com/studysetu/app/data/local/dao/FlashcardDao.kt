package com.studysetu.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.studysetu.app.data.local.entity.FlashcardDeckEntity
import com.studysetu.app.data.local.entity.FlashcardEntity
import com.studysetu.app.data.local.entity.FlashcardStatus
import kotlinx.coroutines.flow.Flow

data class FlashcardDeckWithCards(
    @Embedded val deck: FlashcardDeckEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "deckId"
    )
    val cards: List<FlashcardEntity>
) {
    val totalCount: Int get() = cards.size
    val knownCount: Int get() = cards.count { it.status == FlashcardStatus.KNOWN }
    val againCount: Int get() = cards.count { it.status == FlashcardStatus.AGAIN }
}

@Dao
interface FlashcardDao {
    @Transaction
    @Query("SELECT * FROM flashcard_decks ORDER BY createdAtMillis DESC")
    fun observeAllDecksWithCards(): Flow<List<FlashcardDeckWithCards>>

    @Transaction
    @Query("SELECT * FROM flashcard_decks WHERE id = :deckId LIMIT 1")
    fun observeDeckWithCards(deckId: Long): Flow<FlashcardDeckWithCards?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeck(deck: FlashcardDeckEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCards(cards: List<FlashcardEntity>)

    @Query("UPDATE flashcards SET status = :status WHERE id = :cardId")
    suspend fun updateCardStatus(cardId: Long, status: String)

    @Query("UPDATE flashcards SET status = :status WHERE deckId = :deckId")
    suspend fun resetDeckStatuses(deckId: Long, status: String = FlashcardStatus.UNSEEN)

    @Delete
    suspend fun deleteDeck(deck: FlashcardDeckEntity)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun deleteCardById(id: Long)
}
