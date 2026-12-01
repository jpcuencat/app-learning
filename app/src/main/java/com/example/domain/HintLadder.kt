package com.example.domain

import com.example.model.ConversationTurn

/**
 * Progressive hints: each level reveals more, and costs a little more, instead of an
 * all-or-nothing hint that always costs a star.
 *  1 · Palabras clave (no penalty)
 *  2 · Inicio de la frase (-5 XP)
 *  3 · Frase completa con audio (-10 XP)
 */
object HintLadder {
    const val MAX_LEVEL = 3

    fun keywordsHint(turn: ConversationTurn): String {
        val keys = turn.criteria.requiredAnyKeywords.take(3)
        return if (keys.isEmpty()) turn.taskInstructionEs else keys.joinToString(" · ")
    }

    /** First ~half of the model phrase (at least 2 words), followed by an ellipsis. */
    fun openingHint(turn: ConversationTurn): String {
        val words = turn.modelExampleEn.trim().split(Regex("\\s+"))
        if (words.size <= 2) return words.first() + " …"
        val take = (words.size / 2).coerceAtLeast(2)
        return words.take(take).joinToString(" ") + " …"
    }

    fun labelEs(level: Int): String = when (level) {
        1 -> "Palabras clave"
        2 -> "Cómo empezar"
        else -> "Frase completa"
    }

    fun costLabelEs(level: Int): String = when (level) {
        1 -> "gratis"
        2 -> "−5 XP"
        else -> "−10 XP"
    }

    fun xpPenalty(level: Int): Int = when {
        level >= 3 -> 10
        level == 2 -> 5
        else -> 0
    }

    /**
     * 3★: no mistakes and at most keyword hints. 2★: ≤1 mistake and never the full phrase.
     * 1★ otherwise (completing always earns at least one star).
     */
    fun stars(mistakes: Int, maxHintLevel: Int): Int = when {
        mistakes == 0 && maxHintLevel <= 1 -> 3
        mistakes <= 1 && maxHintLevel <= 2 -> 2
        else -> 1
    }
}
