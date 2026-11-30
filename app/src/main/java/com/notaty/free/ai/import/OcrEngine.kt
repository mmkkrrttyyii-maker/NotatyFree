package com.notaty.free.ai.import

import android.content.Context
import android.graphics.*
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

class OcrEngine(private val context: Context) {

    private val tessRoot = File(context.filesDir, "tesseract").apply { mkdirs() }
    private val tessDataDir = File(tessRoot, "tessdata").apply { mkdirs() }

    fun isTrainedDataReady(): Boolean {
        return File(tessDataDir, "ara.traineddata").exists() &&
               File(tessDataDir, "eng.traineddata").exists()
    }

    suspend fun downloadArabicAndEnglishData(onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val files = listOf(
            "ara.traineddata" to "https://github.com/tesseract-ocr/tessdata_fast/raw/main/ara.traineddata",
            "eng.traineddata" to "https://github.com/tesseract-ocr/tessdata_fast/raw/main/eng.traineddata"
        )
        files.forEachIndexed { idx, (name, urlStr) ->
            val target = File(tessDataDir, name)
            if (!target.exists()) {
                URL(urlStr).openStream().use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            }
            onProgress((idx + 1) / files.size.toFloat())
        }
    }

    suspend fun recognizeImage(uri: Uri): String = withContext(Dispatchers.IO) {
        if (!isTrainedDataReady()) {
            throw IllegalStateException("Tesseract ara+eng traineddata not installed yet.")
        }
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it)
        } ?: return@withContext ""

        val preprocessed = preprocessForWhiteboard(rawBitmap)
        val tess = TessBaseAPI()
        return@withContext try {
            if (!tess.init(tessRoot.absolutePath, "ara+eng")) {
                ""
            } else {
                tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                tess.setImage(preprocessed)
                tess.utF8Text?.trim() ?: ""
            }
        } finally {
            tess.recycle()
            if (preprocessed != rawBitmap) preprocessed.recycle()
            rawBitmap.recycle()
        }
    }

    private fun preprocessForWhiteboard(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.4f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }
}
