package com.example.russiantrainer.ui

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.russiantrainer.data.WordRepository
import com.example.russiantrainer.domain.GameQuestion
import com.example.russiantrainer.domain.RoundSummary
import com.example.russiantrainer.domain.SessionResultSummary
import com.example.russiantrainer.domain.WordProgressSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardState(
    val currentBlock: VocabularyBlock = VocabularyBlock.BEGINNER_1000,
    val learnedCount: Int = 0,
    val activeCount: Int = 0,
    val playedRoundsCount: Int = 0,
    val roundSize: Int = 30,
    val isLoading: Boolean = true,
    val recentSessions: List<SessionResultSummary> = emptyList()
)

enum class LibraryFilter {
    ALL,
    LEARNING,
    LEARNED
}

data class LibraryState(
    val currentBlock: VocabularyBlock = VocabularyBlock.BEGINNER_1000,
    val words: List<WordProgressSummary> = emptyList(),
    val searchQuery: String = "",
    val filter: LibraryFilter = LibraryFilter.ALL
)

data class RoundState(
    val questions: List<GameQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOption: String? = null,
    val isCurrentAnswerCorrect: Boolean? = null,
    val learnedThisRound: Set<Long> = emptySet(),
    val correctAnswers: Int = 0
) {
    val currentQuestion: GameQuestion? = questions.getOrNull(currentIndex)
}

sealed interface ScreenState {
    data object Home : ScreenState
    data object Library : ScreenState
    data class Playing(val roundState: RoundState) : ScreenState
    data class Results(
        val summary: RoundSummary,
        val learnedWords: List<GameQuestion>,
        val selectedLearnedWordIds: Set<Long>
    ) : ScreenState
}

class TrainerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = WordRepository.getInstance(application)
    private val prefs = application.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _screenState = MutableStateFlow<ScreenState>(ScreenState.Home)
    val screenState: StateFlow<ScreenState> = _screenState.asStateFlow()

    private val _language = MutableStateFlow(loadLanguage())
    private val _selectedBlock = MutableStateFlow(loadBlock())
    private val _librarySearchQuery = MutableStateFlow("")
    private val _libraryFilter = MutableStateFlow(LibraryFilter.ALL)
    private val _isSeeding = MutableStateFlow(true)

    private val learnedCountFlow = _selectedBlock.flatMapLatest { block ->
        repository.observeLearnedCount(block.id)
    }

    private val activeCountFlow = _selectedBlock.flatMapLatest { block ->
        repository.observeActiveCount(block.id)
    }

    private val libraryWordsFlow = _selectedBlock.flatMapLatest { block ->
        repository.observeWordLibrary(block.id)
    }

    val dashboardState: StateFlow<DashboardState> = combine(
        _selectedBlock,
        learnedCountFlow,
        activeCountFlow,
        repository.observePlayedRoundsCount(),
        repository.observeRecentSessionResults(),
        _isSeeding
    ) { block, learned, active, rounds, recentSessions, isSeeding ->
        DashboardState(
            currentBlock = block,
            learnedCount = learned,
            activeCount = active,
            playedRoundsCount = rounds,
            roundSize = 30,
            isLoading = isSeeding,
            recentSessions = recentSessions
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardState()
    )

    val libraryState: StateFlow<LibraryState> = combine(
        _selectedBlock,
        _librarySearchQuery,
        _libraryFilter,
        libraryWordsFlow
    ) { block, query, filter, words ->
        val normalizedQuery = query.trim().lowercase()
        val filteredWords = words
            .asSequence()
            .filter { word ->
                when (filter) {
                    LibraryFilter.ALL -> true
                    LibraryFilter.LEARNING -> !word.isLearned
                    LibraryFilter.LEARNED -> word.isLearned
                }
            }
            .filter { word ->
                normalizedQuery.isBlank() ||
                    word.russian.lowercase().contains(normalizedQuery) ||
                    word.english.lowercase().contains(normalizedQuery)
            }
            .toList()

        LibraryState(
            currentBlock = block,
            words = filteredWords,
            searchQuery = query,
            filter = filter
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryState()
    )

    init {
        applyLanguage(_language.value)
        viewModelScope.launch {
            try {
                repository.seedIfNeeded()
            } finally {
                _isSeeding.value = false
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_language.value == AppLanguage.RU) AppLanguage.EN else AppLanguage.RU
        _language.value = next
        prefs.edit().putString("language", next.tag).apply()
        applyLanguage(next)
    }

    fun selectBlock(block: VocabularyBlock) {
        _selectedBlock.value = block
        prefs.edit().putString("vocabulary_block", block.id).apply()
        _librarySearchQuery.value = ""
        _libraryFilter.value = LibraryFilter.ALL
        _screenState.value = ScreenState.Home
    }

    fun startRound() {
        viewModelScope.launch {
            val questions = repository.buildRound(blockId = _selectedBlock.value.id, roundSize = 30)
            if (questions.isNotEmpty()) {
                _screenState.value = ScreenState.Playing(RoundState(questions = questions))
            }
        }
    }

    fun openLibrary() {
        _screenState.value = ScreenState.Library
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun updateLibrarySearchQuery(query: String) {
        _librarySearchQuery.value = query
    }

    fun submitAnswer(option: String) {
        val current = _screenState.value as? ScreenState.Playing ?: return
        val question = current.roundState.currentQuestion ?: return
        if (current.roundState.selectedOption != null) return

        val isCorrect = option == question.correctEnglish
        viewModelScope.launch {
            val learnedNow = repository.recordAnswer(question, isCorrect)
            _screenState.value = ScreenState.Playing(
                current.roundState.copy(
                    selectedOption = option,
                    isCurrentAnswerCorrect = isCorrect,
                    correctAnswers = current.roundState.correctAnswers + if (isCorrect) 1 else 0,
                    learnedThisRound = current.roundState.learnedThisRound + if (learnedNow) setOf(question.wordId) else emptySet()
                )
            )
        }
    }

    fun moveNext() {
        val current = _screenState.value as? ScreenState.Playing ?: return
        val roundState = current.roundState
        if (roundState.selectedOption == null) return

        val nextIndex = roundState.currentIndex + 1
        if (nextIndex >= roundState.questions.size) {
            val learnedQuestions = roundState.questions.filter { it.wordId in roundState.learnedThisRound }
            val summary = RoundSummary(
                totalQuestions = roundState.questions.size,
                correctAnswers = roundState.correctAnswers,
                newlyLearnedWordIds = roundState.learnedThisRound.toList()
            )
            _screenState.value = ScreenState.Results(
                summary = summary,
                learnedWords = learnedQuestions,
                selectedLearnedWordIds = learnedQuestions.map { it.wordId }.toSet()
            )
        } else {
            _screenState.value = ScreenState.Playing(
                roundState.copy(
                    currentIndex = nextIndex,
                    selectedOption = null,
                    isCurrentAnswerCorrect = null
                )
            )
        }
    }

    fun toggleLearnedWord(wordId: Long, checked: Boolean) {
        val current = _screenState.value as? ScreenState.Results ?: return
        val updated = current.selectedLearnedWordIds.toMutableSet().apply {
            if (checked) add(wordId) else remove(wordId)
        }
        _screenState.value = current.copy(selectedLearnedWordIds = updated)
    }

    fun confirmLearnedWords() {
        val current = _screenState.value as? ScreenState.Results ?: return
        viewModelScope.launch {
            repository.confirmRound(current.summary, current.selectedLearnedWordIds.toList())
            _screenState.value = ScreenState.Home
        }
    }

    fun returnHome() {
        _screenState.value = ScreenState.Home
    }

    fun resetAllLocalProgress() {
        viewModelScope.launch {
            repository.resetAllLocalProgress()
            _screenState.value = ScreenState.Home
        }
    }

    fun resetWordToPractice(wordId: Long) {
        viewModelScope.launch {
            repository.resetWordToPractice(wordId)
        }
    }

    private fun loadLanguage(): AppLanguage {
        return when (prefs.getString("language", AppLanguage.RU.tag)) {
            AppLanguage.EN.tag -> AppLanguage.EN
            else -> AppLanguage.RU
        }
    }

    private fun loadBlock(): VocabularyBlock {
        return VocabularyBlock.fromId(prefs.getString("vocabulary_block", VocabularyBlock.BEGINNER_1000.id))
    }

    private fun applyLanguage(language: AppLanguage) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
    }
}
