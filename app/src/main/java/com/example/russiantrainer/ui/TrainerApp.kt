package com.example.russiantrainer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.russiantrainer.R
import com.example.russiantrainer.domain.GameQuestion
import com.example.russiantrainer.domain.SessionResultSummary
import com.example.russiantrainer.domain.WordProgressSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun TrainerApp(viewModel: TrainerViewModel) {
    val screenState by viewModel.screenState.collectAsState()
    val dashboardState by viewModel.dashboardState.collectAsState()
    val libraryState by viewModel.libraryState.collectAsState()

    Scaffold { padding ->
        when (val state = screenState) {
            ScreenState.Home -> HomeScreen(
                modifier = Modifier.padding(padding),
                dashboardState = dashboardState,
                onStart = viewModel::startRound,
                onOpenLibrary = viewModel::openLibrary,
                onSelectBlock = viewModel::selectBlock,
                onToggleLanguage = viewModel::toggleLanguage,
                onResetProgress = viewModel::resetAllLocalProgress
            )

            ScreenState.Library -> LibraryScreen(
                modifier = Modifier.padding(padding),
                state = libraryState,
                onBack = viewModel::returnHome,
                onSearchQueryChanged = viewModel::updateLibrarySearchQuery,
                onFilterChanged = viewModel::setLibraryFilter,
                onResetWord = viewModel::resetWordToPractice
            )

            is ScreenState.Playing -> RoundScreen(
                modifier = Modifier.padding(padding),
                state = state.roundState,
                onAnswer = viewModel::submitAnswer,
                onNext = viewModel::moveNext,
                onBack = viewModel::returnHome
            )

            is ScreenState.Results -> ResultsScreen(
                modifier = Modifier.padding(padding),
                state = state,
                onToggleWord = viewModel::toggleLearnedWord,
                onConfirm = viewModel::confirmLearnedWords,
                onPlayAgain = viewModel::startRound,
                onBack = viewModel::returnHome
            )
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    dashboardState: DashboardState,
    onStart: () -> Unit,
    onOpenLibrary: () -> Unit,
    onSelectBlock: (VocabularyBlock) -> Unit,
    onToggleLanguage: () -> Unit,
    onResetProgress: () -> Unit
) {
    val hasAnyWords = dashboardState.learnedCount + dashboardState.activeCount > 0

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 24.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onToggleLanguage) {
                    androidx.compose.material3.Icon(Icons.Rounded.Language, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.language_toggle))
                }
            }
        }
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.hero_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.hero_subtitle),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = stringResource(R.string.current_block_label) + ": " + stringResource(dashboardState.currentBlock.titleResId),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(
                            R.string.block_source_range_label,
                            dashboardState.currentBlock.sourceRange.first,
                            dashboardState.currentBlock.sourceRange.last
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ElevatedButton(onClick = onStart, enabled = hasAnyWords) {
                            Text(stringResource(R.string.start_game))
                        }
                        OutlinedButton(onClick = onOpenLibrary) {
                            Text(stringResource(R.string.open_word_library))
                        }
                    }
                }
            }
        }
        item {
            BlockSelectorCard(
                currentBlock = dashboardState.currentBlock,
                onSelectBlock = onSelectBlock
            )
        }
        item {
            LocalOnlyCard()
        }
        item {
            StatsCard(
                learnedCount = dashboardState.learnedCount,
                activeCount = dashboardState.activeCount,
                playedRoundsCount = dashboardState.playedRoundsCount,
                roundSize = dashboardState.roundSize
            )
        }
        if (dashboardState.recentSessions.isNotEmpty()) {
            item {
                SessionHistoryCard(sessions = dashboardState.recentSessions)
            }
        }
        item {
            OutlinedButton(
                onClick = onResetProgress,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.reset_local_progress))
            }
        }
        if (!dashboardState.isLoading) {
            val emptyMessageRes = when {
                !hasAnyWords -> R.string.empty_unseeded_block
                dashboardState.activeCount == 0 -> R.string.empty_word_pool
                else -> null
            }
            if (emptyMessageRes != null) {
                item {
                    Card {
                        Text(
                            text = stringResource(emptyMessageRes),
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockSelectorCard(
    currentBlock: VocabularyBlock,
    onSelectBlock: (VocabularyBlock) -> Unit
) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.block_selector_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.block_selector_body),
                style = MaterialTheme.typography.bodyMedium
            )
            VocabularyBlock.entries.forEach { block ->
                FilterChip(
                    selected = currentBlock == block,
                    onClick = { onSelectBlock(block) },
                    label = {
                        Text(
                            stringResource(
                                R.string.block_chip_label,
                                stringResource(block.titleResId),
                                block.sourceRange.first,
                                block.sourceRange.last
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun LocalOnlyCard() {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.local_only_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.local_only_body),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun StatsCard(learnedCount: Int, activeCount: Int, playedRoundsCount: Int, roundSize: Int) {
    val total = max(learnedCount + activeCount, 1)
    val progress = learnedCount.toFloat() / total.toFloat()
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.current_progress), style = MaterialTheme.typography.titleLarge)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.words_mastered) + ": $learnedCount")
                Text(stringResource(R.string.words_left) + ": $activeCount")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.round_length) + ": $roundSize")
                Text(stringResource(R.string.played_rounds_count, playedRoundsCount))
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(sessions: List<SessionResultSummary>) {
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.recent_rounds_title),
                style = MaterialTheme.typography.titleLarge
            )
            sessions.forEach { session ->
                val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                val accuracy = if (session.totalQuestions == 0) 0 else (session.correctAnswers * 100 / session.totalQuestions)
                Surface(
                    tonalElevation = 2.dp,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(formatter.format(Date(session.playedAtEpochMillis)), fontWeight = FontWeight.SemiBold)
                        Text(
                            text = stringResource(
                                R.string.session_history_score,
                                session.correctAnswers,
                                session.totalQuestions,
                                accuracy
                            )
                        )
                        Text(
                            text = stringResource(
                                R.string.session_history_learned,
                                session.learnedWordsCount
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    modifier: Modifier = Modifier,
    state: LibraryState,
    onBack: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onFilterChanged: (LibraryFilter) -> Unit,
    onResetWord: (Long) -> Unit
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 24.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = stringResource(R.string.word_library_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back_home))
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.current_block_label) + ": " + stringResource(state.currentBlock.titleResId),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.word_library_search)) }
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.filter == LibraryFilter.ALL,
                    onClick = { onFilterChanged(LibraryFilter.ALL) },
                    label = { Text(stringResource(R.string.filter_all_words)) }
                )
                FilterChip(
                    selected = state.filter == LibraryFilter.LEARNING,
                    onClick = { onFilterChanged(LibraryFilter.LEARNING) },
                    label = { Text(stringResource(R.string.filter_learning_words)) }
                )
                FilterChip(
                    selected = state.filter == LibraryFilter.LEARNED,
                    onClick = { onFilterChanged(LibraryFilter.LEARNED) },
                    label = { Text(stringResource(R.string.filter_learned_words)) }
                )
            }
        }
        if (state.words.isEmpty()) {
            val emptyMessageRes = if (
                state.searchQuery.isBlank() &&
                state.filter == LibraryFilter.ALL
            ) {
                R.string.empty_unseeded_block
            } else {
                R.string.word_library_empty
            }
            item {
                Card {
                    Text(
                        text = stringResource(emptyMessageRes),
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.words, key = { it.id }) { word ->
                WordLibraryCard(word = word, onResetWord = onResetWord)
            }
        }
    }
}

@Composable
private fun WordLibraryCard(word: WordProgressSummary, onResetWord: (Long) -> Unit) {
    val accuracy = if (word.timesShown == 0) 0 else (word.timesCorrect * 100 / word.timesShown)
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(word.russian, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(word.english, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (word.isLearned) stringResource(R.string.word_status_learned) else stringResource(R.string.word_status_learning),
                color = if (word.isLearned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            )
            Text(stringResource(R.string.word_library_streak, word.correctStreak))
            Text(stringResource(R.string.word_library_stats, word.timesCorrect, word.timesShown, accuracy))
            if (word.isLearned) {
                OutlinedButton(onClick = { onResetWord(word.id) }) {
                    Text(stringResource(R.string.return_word_to_practice))
                }
            }
        }
    }
}

@Composable
private fun RoundScreen(
    modifier: Modifier = Modifier,
    state: RoundState,
    onAnswer: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val question = state.currentQuestion ?: return
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 24.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = stringResource(R.string.round_progress, state.currentIndex + 1, state.questions.size),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back_home))
                }
            }
        }
        item {
            Card {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(question.russian, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.streak_badge, question.streakBeforeAnswer))
                }
            }
        }
        items(question.options) { option ->
            val isSelected = state.selectedOption == option
            val isCorrectOption = option == question.correctEnglish
            val background = when {
                state.selectedOption == null -> MaterialTheme.colorScheme.surfaceVariant
                isCorrectOption -> MaterialTheme.colorScheme.primaryContainer
                isSelected -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            Button(
                onClick = { onAnswer(option) },
                enabled = state.selectedOption == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = background,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = option,
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                        color = Color.Unspecified
                    )
                }
            }
        }
        if (state.selectedOption != null) {
            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (state.isCurrentAnswerCorrect == true) stringResource(R.string.correct_answer) else stringResource(R.string.wrong_answer),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (state.isCurrentAnswerCorrect != true) {
                            Text(stringResource(R.string.correct_translation, question.correctEnglish))
                        }
                        ElevatedButton(onClick = onNext) {
                            Text(stringResource(R.string.next_word))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsScreen(
    modifier: Modifier = Modifier,
    state: ScreenState.Results,
    onToggleWord: (Long, Boolean) -> Unit,
    onConfirm: () -> Unit,
    onPlayAgain: () -> Unit,
    onBack: () -> Unit
) {
    val accuracy = if (state.summary.totalQuestions == 0) 0 else (state.summary.correctAnswers * 100 / state.summary.totalQuestions)
    val encouragementRes = when {
        accuracy >= 95 -> R.string.encouragement_top
        accuracy >= 80 -> R.string.encouragement_high
        accuracy >= 60 -> R.string.encouragement_mid
        else -> R.string.encouragement_low
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 24.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.round_results),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            Card {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.game_finished), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.score_line, state.summary.correctAnswers, state.summary.totalQuestions))
                    Text(stringResource(R.string.accuracy_line, accuracy))
                    Text(stringResource(R.string.newly_mastered_count, state.summary.newlyLearnedWordIds.size))
                    Text(stringResource(encouragementRes))
                }
            }
        }
        if (state.learnedWords.isNotEmpty()) {
            item {
                Card {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.review_mastered_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(stringResource(R.string.review_mastered_body))
                        state.learnedWords.forEach { word ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(word.russian, fontWeight = FontWeight.SemiBold)
                                    Text(word.correctEnglish)
                                }
                                Checkbox(
                                    checked = word.wordId in state.selectedLearnedWordIds,
                                    onCheckedChange = { checked -> onToggleWord(word.wordId, checked) }
                                )
                            }
                        }
                        ElevatedButton(onClick = onConfirm, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.confirm_mastered))
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ElevatedButton(onClick = onPlayAgain) {
                    Text(stringResource(R.string.play_again))
                }
                OutlinedButton(onClick = onBack) {
                    Text(stringResource(R.string.back_home))
                }
            }
        }
    }
}
