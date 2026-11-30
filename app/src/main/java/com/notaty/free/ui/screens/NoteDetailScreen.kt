package com.notaty.free.ui.screens

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notaty.free.NotatyApp
import com.notaty.free.ui.components.RichNoteRenderer
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailScreen(
    app: NotatyApp,
    noteId: Long,
    isArabic: Boolean,
    onOpenStudy: () -> Unit,
    onBack: () -> Unit
) {
    val dao = app.database.dao()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val note by dao.observeNoteById(noteId).collectAsState(initial = null)
    val segments by dao.observeSegments(noteId).collectAsState(initial = emptyList())
    var selectedTab by remember { mutableIntStateOf(0) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(note?.audioFilePath) {
        val path = note?.audioFilePath
        if (!path.isNullOrBlank() && File(path).exists()) {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener { isPlaying = false }
            }
        }
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(note?.title ?: "") },
                actions = {
                    IconButton(onClick = onOpenStudy) {
                        Icon(Icons.Default.School, contentDescription = "Study Tools")
                    }
                    IconButton(onClick = {
                        note?.let { n ->
                            val pdfFile = app.exportManager.exportToPdf(n)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_TEXT, "${n.title}\n\n${n.summary}\n\n${n.content} (${pdfFile.name})")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Export Note"))
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Export")
                    }
                }
            )
        }
    ) { padding ->
        val currentNote = note ?: return@Scaffold
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (mediaPlayer != null) {
                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        IconButton(onClick = {
                            mediaPlayer?.let { mp ->
                                if (mp.isPlaying) {
                                    mp.pause()
                                    isPlaying = false
                                } else {
                                    mp.start()
                                    isPlaying = true
                                }
                            }
                        }) {
                            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                        }
                        Text(
                            if (isArabic) "اضغط على أي جملة في النص للانتقال إلى لحظتها في الصوت" else "Tap any sentence to jump to that audio timestamp",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(if (isArabic) "التنظيم الذكي" else "Smart Summary") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(if (isArabic) "النص الكامل" else "Full Transcript") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(if (isArabic) "اسأل الملاحظة" else "Ask Note") })
            }

            when (selectedTab) {
                0 -> {
                    Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (isArabic) "الملخص" else "Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(currentNote.summary.ifBlank { currentNote.content.take(250) })

                        val kp = JSONArray(currentNote.keyPointsJson)
                        if (kp.length() > 0) {
                            Text(if (isArabic) "النقاط الرئيسية" else "Key Points", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            for (i in 0 until kp.length()) Text("• ${kp.getString(i)}")
                        }

                        val tasks = JSONArray(currentNote.tasksJson)
                        if (tasks.length() > 0) {
                            Text(if (isArabic) "المهام والقرارات" else "Tasks & Decisions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            for (i in 0 until tasks.length()) Text("☑ ${tasks.getString(i)}")
                        }

                        val defs = JSONArray(currentNote.definitionsJson)
                        if (defs.length() > 0) {
                            Text(if (isArabic) "التعاريف والمصطلحات" else "Definitions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            for (i in 0 until defs.length()) {
                                val d = defs.getJSONObject(i)
                                Text("▪ ${d.optString("term")}: ${d.optString("definition")}")
                            }
                        }

                        Button(onClick = onOpenStudy, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isArabic) "فتح أدوات الدراسة (بطاقات SM-2 + اختبار + خريطة ذهنية)" else "Open Study Tools")
                        }
                    }
                }
                1 -> {
                    Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (segments.isNotEmpty()) {
                            segments.forEach { seg ->
                                val sec = seg.startMs / 1000
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        mediaPlayer?.let { mp ->
                                            mp.seekTo(seg.startMs.toInt())
                                            mp.start()
                                            isPlaying = true
                                        }
                                    }
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("[%02d:%02d]".format(sec / 60, sec % 60), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                        Text(seg.text)
                                    }
                                }
                            }
                        } else {
                            RichNoteRenderer(markdownText = currentNote.content)
                        }
                    }
                }
                2 -> {
                    var q by remember { mutableStateOf("") }
                    var answer by remember { mutableStateOf("") }
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = q,
                            onValueChange = { q = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(if (isArabic) "اسأل حول هذه المحاضرة (أوفلاين)..." else "Ask about this note...") }
                        )
                        Button(onClick = {
                            scope.launch {
                                val res = app.ragEngine.ask(q, scopeNoteId = noteId)
                                answer = res.answerText
                            }
                        }) { Text(if (isArabic) "إجابة" else "Ask") }
                        if (answer.isNotBlank()) {
                            Text(answer, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }
    }
}
