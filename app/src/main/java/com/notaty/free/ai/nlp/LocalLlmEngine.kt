package com.notaty.free.ai.nlp

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LocalLlmEngine(private val context: Context) {

    private var llmInference: LlmInference? = null
    private var loadedModelPath: String? = null

    fun getAvailableLlmFile(): File? {
        val dir = File(context.filesDir, "llm_models")
        if (!dir.exists()) return null
        return dir.listFiles()?.firstOrNull {
            it.extension.equals("task", true) ||
            it.extension.equals("bin", true) ||
            it.extension.equals("litertlm", true)
        }
    }

    suspend fun generate(prompt: String): String? = withContext(Dispatchers.IO) {
        val modelFile = getAvailableLlmFile() ?: return@withContext null
        try {
            if (llmInference == null || loadedModelPath != modelFile.absolutePath) {
                llmInference?.close()
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(1024)
                    .setTopK(40)
                    .setTemperature(0.3f)
                    .build()
                llmInference = LlmInference.createFromOptions(context, options)
                loadedModelPath = modelFile.absolutePath
            }
            llmInference?.generateResponse(prompt)
        } catch (_: Exception) {
            null
        }
    }
}
