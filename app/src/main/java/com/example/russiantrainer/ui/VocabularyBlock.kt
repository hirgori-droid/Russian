package com.example.russiantrainer.ui

import androidx.annotation.StringRes
import com.example.russiantrainer.R

enum class VocabularyBlock(
    val id: String,
    val targetSize: Int,
    val sourceRange: IntRange,
    @StringRes val titleResId: Int
) {
    BEGINNER_1000(
        id = "beginner_1000",
        targetSize = 1000,
        sourceRange = 1..1000,
        titleResId = R.string.block_beginner_1000_title
    ),
    CORE_3000(
        id = "core_3000",
        targetSize = 3000,
        sourceRange = 1001..4000,
        titleResId = R.string.block_core_3000_title
    ),
    EXTENDED_6000(
        id = "extended_6000",
        targetSize = 6000,
        sourceRange = 4001..10000,
        titleResId = R.string.block_extended_6000_title
    );

    companion object {
        fun fromId(id: String?): VocabularyBlock {
            return entries.firstOrNull { it.id == id } ?: BEGINNER_1000
        }
    }
}
