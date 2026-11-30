package com.notaty.free.ai.nlp

import kotlin.math.ln
import kotlin.math.sqrt

data class StructuredNoteInsights(
    val summary: String,
    val keyPoints: List<String>,
    val tasks: List<String>,
    val definitions: List<Pair<String, String>>
)

class ArabicEnglishTextRank {

    fun analyze(text: String): StructuredNoteInsights {
        val sentences = splitSentences(text)
        if (sentences.isEmpty()) {
            return StructuredNoteInsights("", emptyList(), emptyList(), emptyList())
        }

        val tokenized = sentences.map { ArabicTextNormalizer.tokenize(it) }
        val n = sentences.size
        val scores = DoubleArray(n) { 1.0 }

        val sim = Array(n) { DoubleArray(n) }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val s = sentenceSimilarity(tokenized[i], tokenized[j])
                sim[i][j] = s
                sim[j][i] = s
            }
        }

        val d = 0.85
        repeat(15) {
            val nextScores = DoubleArray(n)
            for (i in 0 until n) {
                var sum = 0.0
                for (j in 0 until n) {
                    if (i != j && sim[j][i] > 0) {
                        val outSum = sim[j].sum().coerceAtLeast(1e-6)
                        sum += (sim[j][i] / outSum) * scores[j]
                    }
                }
                nextScores[i] = (1.0 - d) + d * sum
            }
            nextScores.copyInto(scores)
        }

        val rankedIndices = scores.indices.sortedByDescending { scores[it] }
        val summaryCount = (n / 3).coerceIn(1, 3)
        val summary = rankedIndices.take(summaryCount).sorted().joinToString(" ") { sentences[it] }
        val keyPoints = rankedIndices.take((n / 2).coerceIn(2, 6)).sorted().map { sentences[it] }

        val taskCues = listOf("يجب", "مطلوب", "واجب", "امتحان", "موعد", "تذكر", "مهم", "todo", "task", "exam", "deadline", "must", "should", "remember")
        val tasks = sentences.filter { s ->
            val lower = s.lowercase()
            taskCues.any { cue -> lower.contains(cue) }
        }.distinct().take(6)

        val definitions = extractDefinitions(sentences)
        return StructuredNoteInsights(summary, keyPoints, tasks, definitions)
    }

    private fun extractDefinitions(sentences: List<String>): List<Pair<String, String>> {
        val defs = mutableListOf<Pair<String, String>>()
        val patterns = listOf(
            Regex("^(.{2,35})\\s+(?:هو|هي|يعرف بأنه|تعرف بأنها|يمثل)\\s+(.{8,})$"),
            Regex("^(.{2,35})\\s*[:\\-–]\\s*(.{8,})$"),
            Regex("^(.{2,35})\\s+(?:is defined as|refers to|means|is a|is an)\\s+(.{8,})$", RegexOption.IGNORE_CASE)
        )
        for (s in sentences) {
            for (p in patterns) {
                val m = p.find(s.trim())
                if (m != null) {
                    defs.add(m.groupValues[1].trim() to m.groupValues[2].trim())
                    break
                }
            }
        }
        return defs.distinctBy { it.first }.take(8)
    }

    private fun sentenceSimilarity(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val setA = a.toSet()
        val setB = b.toSet()
        val common = setA.intersect(setB).size.toDouble()
        if (common == 0.0) return 0.0
        val denom = ln(a.size + 1.0) + ln(b.size + 1.0)
        return if (denom > 0) common / denom else common / sqrt((a.size * b.size).toDouble())
    }

    private fun splitSentences(text: String): List<String> {
        return text.split(Regex("(?<=[.!؟?\\n])\\s+"))
            .map { it.trim() }
            .filter { it.length >= 12 }
    }
}
