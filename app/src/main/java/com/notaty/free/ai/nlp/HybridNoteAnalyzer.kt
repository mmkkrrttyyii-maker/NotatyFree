package com.notaty.free.ai.nlp

import org.json.JSONArray
import org.json.JSONObject

class HybridNoteAnalyzer(
    private val llmEngine: LocalLlmEngine,
    private val textRankFallback: ArabicEnglishTextRank = ArabicEnglishTextRank()
) {
    suspend fun organizeNote(content: String, lang: String): StructuredNoteInsights {
        val truncated = content.take(6000)
        val prompt = """
            Analyze the following student lecture note and return ONLY valid JSON in ${if (lang == "ar") "Arabic" else "English"} with keys:
            "summary": string,
            "key_points": array of strings,
            "tasks": array of strings,
            "definitions": array of {"term": string, "definition": string}.
            
            NOTE:
            $truncated
        """.trimIndent()

        val llmRaw = llmEngine.generate(prompt)
        if (!llmRaw.isNullOrBlank()) {
            parseJsonInsights(llmRaw)?.let { return it }
        }
        return textRankFallback.analyze(content)
    }

    private fun parseJsonInsights(raw: String): StructuredNoteInsights? {
        return try {
            val jsonStart = raw.indexOf('{')
            val jsonEnd = raw.lastIndexOf('}')
            if (jsonStart == -1 || jsonEnd <= jsonStart) return null
            val obj = JSONObject(raw.substring(jsonStart, jsonEnd + 1))
            val summary = obj.optString("summary", "")
            val kpArr = obj.optJSONArray("key_points") ?: JSONArray()
            val keyPoints = (0 until kpArr.length()).map { kpArr.getString(it) }
            val taskArr = obj.optJSONArray("tasks") ?: JSONArray()
            val tasks = (0 until taskArr.length()).map { taskArr.getString(it) }
            val defArr = obj.optJSONArray("definitions") ?: JSONArray()
            val defs = (0 until defArr.length()).map {
                val d = defArr.getJSONObject(it)
                d.optString("term") to d.optString("definition")
            }
            StructuredNoteInsights(summary, keyPoints, tasks, defs)
        } catch (_: Exception) {
            null
        }
    }
}
