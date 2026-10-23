package com.wakeagenda.app.ui.trivia

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.Cyan
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.Pink
import com.wakeagenda.app.ui.theme.Violet

/** Emoji y color de cada categoría, compartidos por Trivial y Estadísticas. */
fun QuestionCategory.emoji(): String = when (this) {
    QuestionCategory.GENERAL -> "🧠"
    QuestionCategory.GEOGRAPHY -> "🗺️"
    QuestionCategory.HISTORY -> "🏛️"
    QuestionCategory.POLITICS -> "🗳️"
    QuestionCategory.GEOPOLITICS -> "🌍"
    QuestionCategory.CURRENT -> "📰"
    QuestionCategory.SCIENCE -> "🔬"
    QuestionCategory.ARTS -> "🎨"
    QuestionCategory.LANGUAGE -> "📖"
    QuestionCategory.SPORTS -> "⚽"
    QuestionCategory.TRIVIA -> "💡"
    QuestionCategory.MATH -> "➕"
    QuestionCategory.LOGIC -> "🧩"
}

@Composable
fun QuestionCategory.accent(): Color = when (this) {
    QuestionCategory.GENERAL -> Blue
    QuestionCategory.GEOGRAPHY -> Cyan
    QuestionCategory.HISTORY -> Amber
    QuestionCategory.POLITICS -> Blue
    QuestionCategory.GEOPOLITICS -> Green
    QuestionCategory.CURRENT -> Pink
    QuestionCategory.SCIENCE -> Violet
    QuestionCategory.ARTS -> Orange
    QuestionCategory.LANGUAGE -> Blue
    QuestionCategory.SPORTS -> Orange
    QuestionCategory.TRIVIA -> Amber
    QuestionCategory.MATH -> Cyan
    QuestionCategory.LOGIC -> Violet
}
