package com.notaty.free.ui.screens

import android.content.*
import android.os.IBinder
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.notaty.free.NotatyApp
import com.notaty.free.ai.stt.RecordingForegroundService
import com.notaty.free.data.local.NoteEntity
import com.notaty.free.data.local.ReminderEntity
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecorderScreen(
    app: NotatyApp,
    isArabic: Boolean,
    onFinishedNote: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedLang by remember { mutableStateOf(if (isArabic) "ar" else "en") }
    var preferAccurate by remember { mutableStateOf(false) }
    var service by remember { mutableStateOf<RecordingForegroundService?>(null) }

    val connection = remember {
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = (binder as RecordingForegroundService.LocalBinder).getService()
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
            }
        }
    }

    DisposableEffect(Unit) {
        val intent = Intent(context, RecordingForegroundService::class.java)
        context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        onDispose {
            try { context.unbindService(connection) } catch (_: Exception) {}
        }
    }

    val isRecording by service?.isRecording?.collectAsState() ?: remember { mutableStateOf(false) }
    val partialText by service?.partialText?.collectAsState() ?: remember { mutableStateOf("") }
    val utterances by service?.utterances?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val elapsedMs by service?.elapsedMs?.collectAsState() ?: remember { mutableStateOf(0L) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(if (isArabic) "مسجل المحاضرات الذكي" else "Lecture Recorder") })
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isRecording) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selectedLang == "ar", onClick = { selectedLang = "ar" }, label = { Text("العربية") })
                    FilterChip(selected = selectedLang == "en", onClick = { selectedLang = "en" }, label = { Text("English") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !preferAccurate, onClick = { preferAccurate = false }, label = { Text(if (isArabic) "نموذج صغير سريع" else "Small Model") })
                    FilterChip(selected = preferAccurate, onClick = { preferAccurate = true }, label = { Text(if (isArabic) "نموذج عالي الدقة" else "Accurate Model") })
                }

                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = {
                        val modelPath = app.voskModelManager.getInstalledModelPath(selectedLang, preferAccurate)
                        val startIntent = Intent(context, RecordingForegroundService::class.java).apply {
                            putExtra(RecordingForegroundService.EXTRA_MODEL_PATH, modelPath)
                        }
                        ContextCompat.startForegroundService(context, startIntent)
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Text(if (isArabic) "بدء التسجيل والتفريغ الفوري" else "Start Recording")
                }
            } else {
                val sec = elapsedMs / 1000
                Text(
                    text = "%02d:%02d".format(sec / 60, sec % 60),
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(if (isArabic) "يعمل في الخلفية حتى عند إغلاق الشاشة" else "Recording continues with screen off")

                Spacer(Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 2.dp
                ) {
                    Column(modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState())) {
                        Text(utterances.joinToString(" ") { it.text })
                        if (partialText.isNotBlank()) {
                            Text(partialText, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        val finalUtterances = utterances
                        val audioFile = service?.currentOutputFile
                        service?.stopRecording()

                        scope.launch {
                            val fullTranscript = finalUtterances.joinToString(" ") { it.text }.ifBlank {
                                if (isArabic) "تسجيل صوتي بدون نص مفرغ (يرجى تثبيت نموذج Vosk)" else "Audio recording (install Vosk model for offline STT)"
                            }
                            val insights = app.analyzer.organizeNote(fullTranscript, selectedLang)
                            val defsJson = JSONArray().apply {
                                insights.definitions.forEach { (t, d) ->
                                    put(JSONObject().apply { put("term", t); put("definition", d) })
                                }
                            }.toString()

                            val dao = app.database.dao()
                            val noteId = dao.insertNote(
                                NoteEntity(
                                    title = if (isArabic) "محاضرة مسجلة" else "Recorded Lecture",
                                    content = fullTranscript,
                                    sourceType = "VOICE",
                                    language = selectedLang,
                                    audioFilePath = audioFile?.absolutePath,
                                    durationMs = elapsedMs,
                                    summary = insights.summary,
                                    keyPointsJson = JSONArray(insights.keyPoints).toString(),
                                    tasksJson = JSONArray(insights.tasks).toString(),
                                    definitionsJson = defsJson
                                )
                            )
                            dao.insertSegments(app.voskTranscriber.toEntities(noteId, finalUtterances))
                            dao.insertFlashcards(app.studyGenerator.generateFlashcards(noteId, insights))
                            dao.insertQuizQuestions(app.studyGenerator.generateQuiz(noteId, insights))
                            dao.insertMindMapNodes(app.studyGenerator.generateMindMap(noteId, "محاضرة مسجلة", insights))

                            app.reminderScheduler.parseVoiceCommandDelayMs(fullTranscript)?.let { (remTitle, triggerMs) ->
                                val remId = dao.insertReminder(ReminderEntity(noteId = noteId, title = remTitle.take(80), triggerAtMs = triggerMs))
                                app.reminderScheduler.scheduleExact(remId, remTitle.take(80), triggerMs)
                            }
                            onFinishedNote(noteId)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Icon(Icons.Default.Stop, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isArabic) "إيقاف وحفظ وتنظيم المحاضرة" else "Stop & Organize Note")
                }
            }
        }
    }
}
