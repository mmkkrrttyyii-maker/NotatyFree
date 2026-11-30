package com.notaty.free.ai.stt

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.vosk.Model
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.zip.ZipInputStream

enum class SttModelOption(
    val id: String,
    val langCode: String,
    val displayNameAr: String,
    val displayNameEn: String,
    val sizeLabel: String,
    val downloadUrl: String
) {
    AR_SMALL(
        "vosk-model-ar-mgb2-0.4", "ar",
        "العربية - صغير وسريع (MGB2)", "Arabic - Small & Fast", "318 MB",
        "https://alphacephei.com/vosk/models/vosk-model-ar-mgb2-0.4.zip"
    ),
    AR_ACCURATE(
        "vosk-model-ar-0.22-linto-1.1.0", "ar",
        "العربية - دقة عالية للمحاضرات", "Arabic - High Accuracy", "1.3 GB",
        "https://alphacephei.com/vosk/models/vosk-model-ar-0.22-linto-1.1.0.zip"
    ),
    EN_SMALL(
        "vosk-model-small-en-us-0.15", "en",
        "الإنجليزية - صغير (40 MB)", "English - Small", "40 MB",
        "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    ),
    EN_ACCURATE(
        "vosk-model-en-us-0.22", "en",
        "الإنجليزية - دقة عالية", "English - Accurate", "1.8 GB",
        "https://alphacephei.com/vosk/models/vosk-model-en-us-0.22.zip"
    )
}

class VoskModelManager(private val context: Context) {

    private val modelsRoot = File(context.filesDir, "vosk_models").apply { mkdirs() }

    fun isModelInstalled(option: SttModelOption): Boolean {
        val dir = File(modelsRoot, option.id)
        return dir.exists() && dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
    }

    fun getInstalledModelPath(langCode: String, preferAccurate: Boolean): String? {
        val candidates = SttModelOption.entries.filter { it.langCode == langCode }
        val preferred = if (preferAccurate) candidates.lastOrNull() else candidates.firstOrNull()
        if (preferred != null && isModelInstalled(preferred)) {
            return File(modelsRoot, preferred.id).absolutePath
        }
        return candidates.firstOrNull { isModelInstalled(it) }?.let {
            File(modelsRoot, it.id).absolutePath
        }
    }

    fun loadModel(modelPath: String): Model = Model(modelPath)

    suspend fun downloadAndExtractModel(
        option: SttModelOption,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val tempZip = File(context.cacheDir, "${option.id}.zip")
        val connection = URL(option.downloadUrl).openConnection().apply {
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        val totalBytes = connection.contentLengthLong.coerceAtLeast(1L)
        var downloaded = 0L

        BufferedInputStream(connection.getInputStream()).use { input ->
            FileOutputStream(tempZip).use { output ->
                val buffer = ByteArray(16 * 1024)
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                    downloaded += read
                    onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                }
            }
        }

        ZipInputStream(tempZip.inputStream().buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val outFile = File(modelsRoot, entry.name)
                if (!outFile.canonicalPath.startsWith(modelsRoot.canonicalPath)) {
                    throw SecurityException("Zip Slip detected")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { zip.copyTo(it) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        tempZip.delete()
    }
}
