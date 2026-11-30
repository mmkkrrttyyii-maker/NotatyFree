package com.notaty.free.ai.nlp

object ArabicTextNormalizer {
    private val diacriticsRegex = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val stopWords = setOf(
        "في", "من", "على", "إلى", "عن", "مع", "هذا", "هذه", "ذلك", "تلك",
        "التي", "الذي", "الذين", "أن", "إن", "كان", "كانت", "يكون", "هو", "هي",
        "هم", "نحن", "أنت", "ما", "لا", "لم", "لن", "قد", "ثم", "أو", "و", "ف",
        "the", "is", "are", "was", "were", "in", "on", "at", "to", "for", "of",
        "and", "or", "a", "an", "that", "this", "it", "as", "by", "with"
    )

    fun normalize(text: String): String {
        return text
            .replace(diacriticsRegex, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .lowercase()
            .trim()
    }

    fun tokenize(text: String): List<String> {
        return normalize(text)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length > 1 && it !in stopWords }
            .map { token ->
                if (token.startsWith("ال") && token.length > 4) token.substring(2) else token
            }
    }
}
