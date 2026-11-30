package com.notaty.free.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notaty.free.NotatyApp
import com.notaty.free.ai.stt.SttModelOption
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsSettingsScreen(app: NotatyApp, isArabic: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text(if (isArabic) "نماذج الذكاء الاصطناعي والنسخ الاحتياطي" else "Offline Models & Backup") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (isArabic) "نماذج التفريغ الصوتي (Vosk - تُحمّل مرة واحدة وتعمل للأبد أوفلاين)" else "Vosk Speech Models", fontWeight = FontWeight.Bold)

            SttModelOption.entries.forEach { opt ->
                val installed = remember(status) { app.voskModelManager.isModelInstalled(opt) }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isArabic) opt.displayNameAr else opt.displayNameEn, fontWeight = FontWeight.Bold)
                            Text(opt.sizeLabel, style = MaterialTheme.typography.bodySmall)
                        }
                        if (installed) {
                            Text("✓ مثبت", color = MaterialTheme.colorScheme.primary)
                        } else {
                            Button(onClick = {
                                scope.launch {
                                    status = "Downloading ${opt.id}..."
                                    app.voskModelManager.downloadAndExtractModel(opt) { progress = it }
                                    status = "Installed ${opt.id}"
                                }
                            }) { Text(if (isArabic) "تنزيل" else "Download") }
                        }
                    }
                }
            }

            HorizontalDivider()
            Text(if (isArabic) "بيانات Tesseract OCR (العربية + الإنجليزية)" else "Tesseract OCR Data", fontWeight = FontWeight.Bold)
            Button(onClick = {
                scope.launch {
                    status = "Downloading Tesseract ara+eng..."
                    app.ocrEngine.downloadArabicAndEnglishData { progress = it }
                    status = "OCR Ready"
                }
            }) { Text(if (isArabic) "تنزيل ملفات OCR (ara+eng)" else "Download OCR Data") }

            HorizontalDivider()
            Text(
                if (isArabic) "نموذج Gemma المحلي (اختياري): ضع ملف model.task داخل مجلد files/llm_models وسيعمل تلقائياً. بدونه يعمل محرك TextRank أوفلاين بالكامل."
                else "Optional Local Gemma LLM: Place a MediaPipe .task model in files/llm_models; otherwise TextRank runs 100% offline.",
                style = MaterialTheme.typography.bodySmall
            )

            if (status.isNotBlank()) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(status)
            }
        }
    }
}
