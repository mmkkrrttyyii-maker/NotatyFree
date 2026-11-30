package com.notaty.free.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.notaty.free.data.local.NoteEntity
import com.notaty.free.data.local.ReminderEntity
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    app: NotatyApp,
    isArabic: Boolean,
    onToggleLanguage: () -> Unit,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onStartRecording: () -> Unit,
    onOpenLibraryChat: () -> Unit,
    onOpenModels: () -> Unit
) {
    val dao = app.database.dao()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var showYoutubeDialog by remember { mutableStateOf(false) }
    var showTextNoteDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val folders by dao.observeFolders().collectAsState(initial = emptyList())
    val notes by remember(searchQuery, selectedFolderId) {
        when {
            searchQuery.isNotBlank() -> dao.searchNotesFts("${searchQuery.trim()}*")
            selectedFolderId != null -> dao.observeNotesByFolder(selectedFolderId!!)
            else -> dao.observeAllNotes()
        }
    }.collectAsState(initial = emptyList())

    suspend fun createAndAnalyzeNote(
        title: String,
        content: String,
        sourceType: String,
        lang: String = "ar",
        audioPath: String? = null
    ): Long {
        val insights = app.analyzer.organizeNote(content, lang)
        val kpJson = JSONArray(insights.keyPoints).toString()
        val tasksJson = JSONArray(insights.tasks).toString()
        val defsJson = JSONArray().apply {
            insights.definitions.forEach { (t, d) ->
                put(JSONObject().apply { put("term", t); put("definition", d) })
            }
        }.toString()

        val id = dao.insertNote(
            NoteEntity(
                title = title,
                content = content,
                sourceType = sourceType,
                language = lang,
                audioFilePath = audioPath,
                summary = insights.summary,
                keyPointsJson = kpJson,
                tasksJson = tasksJson,
                definitionsJson = defsJson
            )
        )
        dao.insertFlashcards(app.studyGenerator.generateFlashcards(id, insights))
        dao.insertQuizQuestions(app.studyGenerator.generateQuiz(id, insights))
        dao.insertMindMapNodes(app.studyGenerator.generateMindMap(id, title, insights))

        app.reminderScheduler.parseVoiceCommandDelayMs(content)?.let { (remTitle, triggerMs) ->
            val remId = dao.insertReminder(
                ReminderEntity(noteId = id, title = remTitle.take(80), triggerAtMs = triggerMs)
            )
            app.reminderScheduler.scheduleExact(remId, remTitle.take(80), triggerMs)
        }
        return id
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                statusBanner = if (isArabic) "جاري استخراج نص PDF محلياً..." else "Extracting PDF offline..."
                val text = app.pdfExtractor.extractText(it)
                if (text.isNotBlank()) {
                    val id = createAndAnalyzeNote("مستند PDF مستورد", text, "PDF")
                    statusBanner = null
                    onOpenNote(id)
                } else {
                    statusBanner = if (isArabic) "لم يتم العثور على نص في ملف PDF" else "No text found in PDF"
                }
            }
        }
    }

    val ocrLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                statusBanner = if (isArabic) "جاري قراءة النص من الصورة (Tesseract OCR)..." else "Running offline OCR..."
                try {
                    val text = app.ocrEngine.recognizeImage(it)
                    if (text.isNotBlank()) {
                        val id = createAndAnalyzeNote("صورة سبورة / شريحة", text, "OCR")
                        statusBanner = null
                        onOpenNote(id)
                    } else {
                        statusBanner = if (isArabic) "تعذر استخراج نص واضح" else "No clear text recognized"
                    }
                } catch (e: Exception) {
                    statusBanner = e.message
                }
            }
        }
    }

    val audioImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            scope.launch {
                statusBanner = if (isArabic) "جاري تفريغ الملف الصوتي محلياً..." else "Transcribing audio offline..."
                val dest = File(context.filesDir, "recordings/imp_${System.currentTimeMillis()}.wav").apply {
                    parentFile?.mkdirs()
                }
                context.contentResolver.openInputStream(it)?.use { inp ->
                    FileOutputStream(dest).use { out -> inp.copyTo(out) }
                }
                val modelPath = app.voskModelManager.getInstalledModelPath(if (isArabic) "ar" else "en", false)
                if (modelPath != null) {
                    val model = app.voskModelManager.loadModel(modelPath)
                    val utterances = app.voskTranscriber.transcribeWavFile(model, dest)
                    model.close()
                    val fullText = utterances.joinToString(" ") { u -> u.text }
                    val id = createAndAnalyzeNote("تسجيل مستورد", fullText, "AUDIO_IMPORT", audioPath = dest.absolutePath)
                    dao.insertSegments(app.voskTranscriber.toEntities(id, utterances))
                    statusBanner = null
                    onOpenNote(id)
                } else {
                    statusBanner = if (isArabic) "يرجى تنزيل نموذج الصوت أولاً من الإعدادات" else "Download speech model first"
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (isArabic) "ملاحظاتي المجانية" else "Notaty Free", fontWeight = FontWeight.Bold)
                        Text(
                            if (isArabic) "100% أوفلاين • مجاني بالكامل" else "100% Offline • Completely Free",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenLibraryChat) { Icon(Icons.Default.Forum, contentDescription = "Chat") }
                    IconButton(onClick = onToggleTheme) { Icon(Icons.Default.DarkMode, contentDescription = "Theme") }
                    TextButton(onClick = onToggleLanguage) { Text(if (isArabic) "EN" else "عربي") }
                    IconButton(onClick = onOpenModels) { Icon(Icons.Default.Settings, contentDescription = "Models") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onStartRecording,
                icon = { Icon(Icons.Default.Mic, contentDescription = null) },
                text = { Text(if (isArabic) "تسجيل محاضرة" else "Record Lecture") }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp).fillMaxSize()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(if (isArabic) "بحث فوري في جميع المحاضرات..." else "Full-text offline search...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )

            Spacer(Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AssistChip(
                        onClick = { showTextNoteDialog = true },
                        label = { Text(if (isArabic) "ملاحظة نصية" else "Text Note") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) }
                    )
                }
                item {
                    AssistChip(
                        onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                        label = { Text("PDF") },
                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, null) }
                    )
                }
                item {
                    AssistChip(
                        onClick = { ocrLauncher.launch("image/*") },
                        label = { Text(if (isArabic) "صورة / سبورة (OCR)" else "Slide OCR") },
                        leadingIcon = { Icon(Icons.Default.Image, null) }
                    )
                }
                item {
                    AssistChip(
                        onClick = { audioImportLauncher.launch("audio/*") },
                        label = { Text(if (isArabic) "استيراد صوت" else "Import Audio") },
                        leadingIcon = { Icon(Icons.Default.AudioFile, null) }
                    )
                }
                item {
                    val online = app.youtubeExtractor.isOnline()
                    AssistChip(
                        onClick = { if (online) showYoutubeDialog = true },
                        enabled = online,
                        label = { Text(if (isArabic) "يوتيوب (يتطلب إنترنت فقط)" else "YouTube (Online Only)") },
                        leadingIcon = { Icon(Icons.Default.VideoLibrary, null) }
                    )
                }
            }

            if (statusBanner != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(statusBanner!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            if (folders.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFolderId == null,
                            onClick = { selectedFolderId = null },
                            label = { Text(if (isArabic) "الكل" else "All") }
                        )
                    }
                    items(folders) { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = folder.id },
                            label = { Text(folder.name) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                items(notes, key = { it.id }) { note ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenNote(note.id) },
                        elevation = CardDefaults.cardElevation(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(note.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Badge { Text(note.sourceType) }
                            }
                            if (note.summary.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(note.summary, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTextNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextNoteDialog = false },
            title = { Text(if (isArabic) "ملاحظة جديدة" else "New Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(if (isArabic) "العنوان" else "Title") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text(if (isArabic) "المحتوى (يدعم Markdown و LaTeX)" else "Content") }, minLines = 4)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (body.isNotBlank()) {
                        scope.launch {
                            val id = createAndAnalyzeNote(title.ifBlank { "ملاحظة دراسية" }, body, "TEXT")
                            showTextNoteDialog = false
                            onOpenNote(id)
                        }
                    }
                }) { Text(if (isArabic) "حفظ وتحليل" else "Save & Analyze") }
            }
        )
    }

    if (showYoutubeDialog) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showYoutubeDialog = false },
            title = { Text(if (isArabic) "استيراد من يوتيوب (Online Only)" else "YouTube Import (Online Only)") },
            text = {
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("https://youtube.com/watch?v=...") })
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        showYoutubeDialog = false
                        statusBanner = if (isArabic) "جاري جلب نص المحاضرة من يوتيوب..." else "Fetching YouTube captions..."
                        val res = app.youtubeExtractor.fetchCaptions(url)
                        res.onSuccess { (ytTitle, transcript) ->
                            val id = createAndAnalyzeNote(ytTitle, transcript, "YOUTUBE")
                            statusBanner = null
                            onOpenNote(id)
                        }.onFailure {
                            statusBanner = it.message
                        }
                    }
                }) { Text(if (isArabic) "استيراد" else "Import") }
            }
        )
    }
}
