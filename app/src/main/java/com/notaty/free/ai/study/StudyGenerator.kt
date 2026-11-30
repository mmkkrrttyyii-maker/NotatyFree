package com.notaty.free.ai.study

import com.notaty.free.ai.nlp.StructuredNoteInsights
import com.notaty.free.data.local.FlashcardEntity
import com.notaty.free.data.local.MindMapNodeEntity
import com.notaty.free.data.local.QuizQuestionEntity
import org.json.JSONArray
import kotlin.math.cos
import kotlin.math.sin

class StudyGenerator {

    fun generateFlashcards(noteId: Long, insights: StructuredNoteInsights): List<FlashcardEntity> {
        val cards = mutableListOf<FlashcardEntity>()
        insights.definitions.forEach { (term, def) ->
            cards.add(FlashcardEntity(noteId = noteId, front = "ما المقصود بـ: $term ؟", back = def))
        }
        insights.keyPoints.forEachIndexed { idx, point ->
            val words = point.split(" ")
            if (words.size >= 6) {
                val pivot = words.size / 2
                val prompt = words.take(pivot).joinToString(" ") + " ...... ؟"
                val answer = words.drop(pivot).joinToString(" ")
                cards.add(FlashcardEntity(noteId = noteId, front = "أكمل الفكرة (${idx + 1}): $prompt", back = answer))
            }
        }
        return cards.take(15)
    }

    fun generateQuiz(noteId: Long, insights: StructuredNoteInsights): List<QuizQuestionEntity> {
        val questions = mutableListOf<QuizQuestionEntity>()
        val defs = insights.definitions
        if (defs.size >= 2) {
            defs.forEachIndexed { index, (term, correctDef) ->
                val distractors = defs.filterIndexed { i, _ -> i != index }
                    .map { it.second }
                    .shuffled()
                    .take(3)
                    .toMutableList()
                while (distractors.size < 3) {
                    distractors.add("خيار غير مرتبط بالمفهوم المذكور في المحاضرة")
                }
                val options = (distractors + correctDef).shuffled()
                val correctIdx = options.indexOf(correctDef)
                questions.add(
                    QuizQuestionEntity(
                        noteId = noteId,
                        question = "اختر التعريف الصحيح لمفهوم «$term»:",
                        optionsJson = JSONArray(options).toString(),
                        correctIndex = correctIdx,
                        explanation = "$term: $correctDef"
                    )
                )
            }
        }
        insights.keyPoints.take(4).forEachIndexed { idx, kp ->
            val opts = listOf(
                kp,
                "هذا المفهوم غير مذكور إطلاقاً في سياق المحاضرة",
                "يناقض هذا الطرح القاعدة الأساسية في الدرس",
                "يُطبق هذا الشرط فقط في الحالات الاستثنائية الملغاة"
            ).shuffled()
            questions.add(
                QuizQuestionEntity(
                    noteId = noteId,
                    question = "أي من العبارات التالية وردت كنقطة رئيسية (${idx + 1}) في المحاضرة؟",
                    optionsJson = JSONArray(opts).toString(),
                    correctIndex = opts.indexOf(kp),
                    explanation = kp
                )
            )
        }
        return questions.take(10)
    }

    fun generateMindMap(noteId: Long, title: String, insights: StructuredNoteInsights): List<MindMapNodeEntity> {
        val nodes = mutableListOf<MindMapNodeEntity>()
        nodes.add(MindMapNodeEntity(noteId = noteId, nodeKey = "root", parentKey = null, label = title.take(36), x = 0f, y = 0f))

        val branches = mutableListOf<Pair<String, List<String>>>()
        if (insights.keyPoints.isNotEmpty()) branches.add("النقاط الرئيسية" to insights.keyPoints.take(4))
        if (insights.definitions.isNotEmpty()) branches.add("المصطلحات" to insights.definitions.take(4).map { it.first })
        if (insights.tasks.isNotEmpty()) branches.add("المهام والامتحانات" to insights.tasks.take(3))

        branches.forEachIndexed { bIdx, (branchLabel, leaves) ->
            val angle = (2.0 * Math.PI * bIdx) / branches.size.coerceAtLeast(1)
            val bx = (cos(angle) * 280.0).toFloat()
            val by = (sin(angle) * 280.0).toFloat()
            val bKey = "branch_$bIdx"
            nodes.add(MindMapNodeEntity(noteId = noteId, nodeKey = bKey, parentKey = "root", label = branchLabel, x = bx, y = by))

            leaves.forEachIndexed { lIdx, leaf ->
                val spread = angle + (lIdx - leaves.size / 2.0) * 0.45
                val lx = bx + (cos(spread) * 220.0).toFloat()
                val ly = by + (sin(spread) * 220.0).toFloat()
                nodes.add(
                    MindMapNodeEntity(
                        noteId = noteId,
                        nodeKey = "${bKey}_leaf_$lIdx",
                        parentKey = bKey,
                        label = leaf.take(34),
                        x = lx,
                        y = ly
                    )
                )
            }
        }
        return nodes
    }
}
