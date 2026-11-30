package com.notaty.free.ai.nlp

import com.notaty.free.data.local.NotatyDao
import kotlin.math.ln

data class RagCitation(
    val noteId: Long,
    val noteTitle: String,
    val startMs: Long,
    val snippet: String
)

data class RagAnswer(
    val answerText: String,
    val citations: List<RagCitation>,
    val usedLocalLlm: Boolean
)

class LocalRagEngine(
    private val dao: NotatyDao,
    private val llmEngine: LocalLlmEngine
) {
    private data class IndexedChunk(
        val noteId: Long,
        val noteTitle: String,
        val startMs: Long,
        val text: String,
        val tokens: List<String>
    )

    suspend fun ask(question: String, scopeNoteId: Long? = null): RagAnswer {
        val notes = if (scopeNoteId != null) {
            listOfNotNull(dao.getNoteById(scopeNoteId))
        } else {
            dao.getAllNotesSnapshot()
        }

        val chunks = mutableListOf<IndexedChunk>()
        for (note in notes) {
            val segments = dao.getSegmentsSnapshot(note.id)
            if (segments.isNotEmpty()) {
                segments.forEach { seg ->
                    chunks.add(
                        IndexedChunk(
                            noteId = note.id,
                            noteTitle = note.title,
                            startMs = seg.startMs,
                            text = seg.text,
                            tokens = ArabicTextNormalizer.tokenize(seg.text)
                        )
                    )
                }
            } else {
                note.content.split(Regex("\\n+")).filter { it.isNotBlank() }.forEach { para ->
                    chunks.add(
                        IndexedChunk(
                            noteId = note.id,
                            noteTitle = note.title,
                            startMs = 0L,
                            text = para,
                            tokens = ArabicTextNormalizer.tokenize(para)
                        )
                    )
                }
            }
        }

        if (chunks.isEmpty()) {
            return RagAnswer("لا توجد ملاحظات كافية للإجابة بعد.", emptyList(), false)
        }

        val queryTokens = ArabicTextNormalizer.tokenize(question)
        val avgLen = chunks.map { it.tokens.size }.average().coerceAtLeast(1.0)
        val nDocs = chunks.size.toDouble()

        val df = mutableMapOf<String, Int>()
        chunks.forEach { c ->
            c.tokens.distinct().forEach { t -> df[t] = (df[t] ?: 0) + 1 }
        }

        val k1 = 1.5
        val b = 0.75
        val scored = chunks.map { chunk ->
            var score = 0.0
            val tfMap = chunk.tokens.groupingBy { it }.eachCount()
            for (qt in queryTokens) {
                val tf = (tfMap[qt] ?: 0).toDouble()
                if (tf > 0) {
                    val docFreq = (df[qt] ?: 0).toDouble()
                    val idf = ln((nDocs - docFreq + 0.5) / (docFreq + 0.5) + 1.0)
                    val num = tf * (k1 + 1.0)
                    val den = tf + k1 * (1.0 - b + b * (chunk.tokens.size / avgLen))
                    score += idf * (num / den)
                }
            }
            chunk to score
        }.filter { it.second > 0.0 }.sortedByDescending { it.second }.take(4)

        val topChunks = if (scored.isNotEmpty()) scored.map { it.first } else chunks.take(2)
        val citations = topChunks.map {
            RagCitation(it.noteId, it.noteTitle, it.startMs, it.text.take(140))
        }

        val contextBlock = topChunks.mapIndexed { idx, c ->
            "[${idx + 1}] (${c.noteTitle} @ ${formatMs(c.startMs)}): ${c.text}"
        }.joinToString("\n")

        val prompt = """
            Answer the student's question strictly using the lecture excerpts below. Cite sources as [1], [2], etc.
            Question: $question
            
            Excerpts:
            $contextBlock
        """.trimIndent()

        val llmReply = llmEngine.generate(prompt)
        return if (!llmReply.isNullOrBlank()) {
            RagAnswer(llmReply.trim(), citations, usedLocalLlm = true)
        } else {
            val extractiveReply = buildString {
                appendLine("أقرب الفقرات المطابقة من محاضراتك:")
                citations.forEachIndexed { i, c ->
                    appendLine("[${i + 1}] ${c.noteTitle} (${formatMs(c.startMs)}): «${c.snippet}»")
                }
            }
            RagAnswer(extractiveReply.trim(), citations, usedLocalLlm = false)
        }
    }

    private fun formatMs(ms: Long): String {
        val totalSec = ms / 1000
        return "%02d:%02d".format(totalSec / 60, totalSec % 60)
    }
}
