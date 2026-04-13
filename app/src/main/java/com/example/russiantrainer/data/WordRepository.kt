package com.example.russiantrainer.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.example.russiantrainer.domain.GameQuestion
import com.example.russiantrainer.domain.RoundSummary
import com.example.russiantrainer.domain.SessionResultSummary
import com.example.russiantrainer.domain.WordProgressSummary
import com.example.russiantrainer.ui.VocabularyBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.random.Random

class WordRepository private constructor(
    private val context: Context,
    private val database: AppDatabase,
    private val random: Random = Random.Default
) {
    private val dao = database.wordDao()

    companion object {
        const val BEGINNER_BLOCK_ID = "beginner_1000"

        @Volatile
        private var instance: WordRepository? = null

        fun getInstance(context: Context): WordRepository {
            return instance ?: synchronized(this) {
                instance ?: WordRepository(
                    context = context.applicationContext,
                    database = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        "russian_trainer.db"
                    ).fallbackToDestructiveMigration().build()
                ).also { instance = it }
            }
        }
    }

    fun observeLearnedCount(blockId: String = BEGINNER_BLOCK_ID): Flow<Int> = dao.observeLearnedCount(blockId)
    fun observeActiveCount(blockId: String = BEGINNER_BLOCK_ID): Flow<Int> = dao.observeActiveCount(blockId)
    fun observePlayedRoundsCount(): Flow<Int> = dao.observePlayedRoundsCount()
    fun observeRecentSessionResults(limit: Int = 5): Flow<List<SessionResultSummary>> =
        dao.observeRecentSessionResults(limit).map { items ->
            items.map { item ->
                SessionResultSummary(
                    id = item.id,
                    playedAtEpochMillis = item.playedAtEpochMillis,
                    totalQuestions = item.totalQuestions,
                    correctAnswers = item.correctAnswers,
                    learnedWordsCount = item.learnedWordsCount
                )
            }
        }

    fun observeWordLibrary(blockId: String = BEGINNER_BLOCK_ID): Flow<List<WordProgressSummary>> =
        dao.observeAllWords(blockId).map { words ->
            words.map { word ->
                WordProgressSummary(
                    id = word.id,
                    russian = word.russian,
                    english = word.english,
                    correctStreak = word.correctStreak,
                    isLearned = word.isLearned,
                    timesShown = word.timesShown,
                    timesCorrect = word.timesCorrect
                )
            }
        }

    suspend fun seedIfNeeded() = withContext(Dispatchers.IO) {
        val blockEntries = loadSeedWords().groupBy { it.blockId }
        if (blockEntries.isEmpty()) return@withContext

        database.withTransaction {
            blockEntries.forEach { (blockId, words) ->
                val existingCount = dao.countByBlock(blockId)
                val shouldReplaceBlock = when {
                    existingCount == 0 -> true
                    existingCount != words.size -> true
                    else -> hasBlockContentChanged(blockId, words)
                }

                if (shouldReplaceBlock) {
                    dao.deleteWordsByBlock(blockId)
                    dao.insertAll(words)
                }
            }
        }
    }

    private suspend fun hasBlockContentChanged(blockId: String, words: List<WordEntity>): Boolean {
        val storedPairs = dao.getAllWordsForBlock(blockId)
            .map { it.russian to it.english }
            .sortedWith(compareBy({ it.first }, { it.second }))
        val seedPairs = words
            .map { it.russian to it.english }
            .sortedWith(compareBy({ it.first }, { it.second }))
        return storedPairs != seedPairs
    }

    private fun loadSeedWords(): List<WordEntity> {
        return context.assets.open("words_seed.csv")
            .bufferedReader()
            .useLines { lines ->
                lines.drop(1).mapNotNull { line ->
                    val parts = line.split(';', limit = 3)
                    if (parts.size < 3) {
                        null
                    } else {
                        WordEntity(
                            blockId = parts[0].trim(),
                            russian = parts[1].trim(),
                            english = parts[2].trim()
                        )
                    }
                }.toList()
            }
    }

    suspend fun buildRound(blockId: String = BEGINNER_BLOCK_ID, roundSize: Int = 30): List<GameQuestion> = withContext(Dispatchers.IO) {
        val expectedPoolSize = VocabularyBlock.fromId(blockId).targetSize.coerceAtLeast(30)
        val candidates = dao.getActiveWords(blockId, roundSize.coerceAtLeast(30))
        if (candidates.isEmpty()) return@withContext emptyList()

        val allWordsInBlock = dao.getAllWordsForBlock(blockId).take(expectedPoolSize)
        val allTranslations = allWordsInBlock.map { it.english }.distinct()

        candidates.shuffled(random).take(roundSize).mapNotNull { word ->
            val incorrect = allTranslations
                .asSequence()
                .filter { it != word.english }
                .shuffled(random)
                .take(5)
                .toList()

            if (incorrect.size < 5) {
                return@mapNotNull null
            }

            GameQuestion(
                wordId = word.id,
                russian = word.russian,
                correctEnglish = word.english,
                options = (incorrect + word.english).shuffled(random),
                streakBeforeAnswer = word.correctStreak
            )
        }
    }

    suspend fun recordAnswer(question: GameQuestion, isCorrect: Boolean): Boolean = withContext(Dispatchers.IO) {
        val word = dao.getById(question.wordId)
        val nextStreak = if (isCorrect) word.correctStreak + 1 else 0
        val learnedNow = isCorrect && nextStreak >= 5 && !word.isLearned
        dao.updateWord(
            word.copy(
                correctStreak = nextStreak,
                timesShown = word.timesShown + 1,
                timesCorrect = word.timesCorrect + if (isCorrect) 1 else 0,
                isLearned = word.isLearned || nextStreak >= 5
            )
        )
        learnedNow
    }

    suspend fun confirmRound(summary: RoundSummary, keepLearnedIds: List<Long>) = withContext(Dispatchers.IO) {
        val idsToReset = summary.newlyLearnedWordIds.filterNot { it in keepLearnedIds }
        if (idsToReset.isNotEmpty()) {
            dao.resetWordsToPractice(idsToReset)
        }
        dao.insertSessionResult(
            SessionResultEntity(
                playedAtEpochMillis = System.currentTimeMillis(),
                totalQuestions = summary.totalQuestions,
                correctAnswers = summary.correctAnswers,
                learnedWordsCount = keepLearnedIds.size
            )
        )
    }

    suspend fun resetAllLocalProgress() = withContext(Dispatchers.IO) {
        dao.resetAllWordProgress()
        dao.clearSessionHistory()
    }

    suspend fun resetWordToPractice(wordId: Long) = withContext(Dispatchers.IO) {
        dao.resetWordsToPractice(listOf(wordId))
    }
}
