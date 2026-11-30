package com.notaty.free.ai.study

import com.notaty.free.data.local.FlashcardEntity
import kotlin.math.roundToInt

enum class Sm2Rating(val quality: Int) {
    AGAIN(1),
    HARD(3),
    GOOD(4),
    EASY(5)
}

object Sm2Scheduler {
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun review(card: FlashcardEntity, rating: Sm2Rating, nowMs: Long = System.currentTimeMillis()): FlashcardEntity {
        val q = rating.quality
        var reps = card.repetitions
        var interval = card.intervalDays
        var ef = card.easeFactor

        if (q < 3) {
            reps = 0
            interval = 1
        } else {
            interval = when (reps) {
                0 -> 1
                1 -> 6
                else -> (interval * ef).roundToInt().coerceAtLeast(1)
            }
            if (rating == Sm2Rating.HARD) interval = (interval * 0.8).roundToInt().coerceAtLeast(1)
            if (rating == Sm2Rating.EASY) interval = (interval * 1.3).roundToInt().coerceAtLeast(2)
            reps += 1
        }

        ef = (ef + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02))).coerceAtLeast(1.3)
        return card.copy(
            repetitions = reps,
            intervalDays = interval,
            easeFactor = ef,
            nextReviewEpochMs = nowMs + interval * DAY_MS
        )
    }
}
