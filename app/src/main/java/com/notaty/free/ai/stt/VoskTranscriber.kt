package com.notaty.free.ai.stt

import com.notaty.free.data.local.TranscriptSegmentEntity
import com.notaty.free.data.local.WordTimestamp
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileInputStream

class VoskTranscriber {

    data class UtteranceResult(
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val words: List<WordTimestamp>
    )

    fun parseVoskResultJson(jsonStr: String, fallbackOffsetMs: Long = 0L): UtteranceResult? {
        val obj = JSONObject(jsonStr)
        val text = obj.optString("text", "").trim()
        if (text.isBlank()) return null

        val resultArr = obj.optJSONArray("result")
        val words = mutableListOf<WordTimestamp>()
        if (resultArr != null) {
            for (i in 0 until resultArr.length()) {
                val wObj = resultArr.getJSONObject(i)
                val word = wObj.optString("word", "")
                val startMs = (wObj.optDouble("start", 0.0) * 1000.0).toLong()
                val endMs = (wObj.optDouble("end", 0.0) * 1000.0).toLong()
                val conf = wObj.optDouble("conf", 1.0).toFloat()
                if (word.isNotBlank()) {
                    words.add(WordTimestamp(word, startMs, endMs, conf))
                }
            }
        }
        val segStart = words.firstOrNull()?.startMs ?: fallbackOffsetMs
        val segEnd = words.lastOrNull()?.endMs ?: (segStart + 2000L)
        return UtteranceResult(text, segStart, segEnd, words)
    }

    fun transcribeWavFile(
        model: Model,
        wavFile: File,
        sampleRate: Float = 16000f
    ): List<UtteranceResult> {
        val results = mutableListOf<UtteranceResult>()
        val recognizer = Recognizer(model, sampleRate).apply {
            setWords(true)
        }

        FileInputStream(wavFile).use { fis ->
            if (wavFile.name.endsWith(".wav", ignoreCase = true)) {
                fis.skip(44L)
            }
            val buffer = ByteArray(4096)
            var bytesRead: Int
            while (fis.read(buffer).also { bytesRead = it } != -1) {
                if (recognizer.acceptWaveForm(buffer, bytesRead)) {
                    parseVoskResultJson(recognizer.result)?.let { results.add(it) }
                }
            }
            parseVoskResultJson(recognizer.finalResult)?.let { results.add(it) }
        }
        recognizer.close()
        return results
    }

    fun toEntities(noteId: Long, utterances: List<UtteranceResult>): List<TranscriptSegmentEntity> {
        return utterances.map { u ->
            val arr = JSONArray()
            u.words.forEach { w ->
                arr.put(JSONObject().apply {
                    put("w", w.word)
                    put("s", w.startMs)
                    put("e", w.endMs)
                    put("c", w.confidence)
                })
            }
            TranscriptSegmentEntity(
                noteId = noteId,
                text = u.text,
                startMs = u.startMs,
                endMs = u.endMs,
                wordsJson = arr.toString()
            )
        }
    }
}
