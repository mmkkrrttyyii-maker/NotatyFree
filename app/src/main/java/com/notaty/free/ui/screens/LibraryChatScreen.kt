package com.notaty.free.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notaty.free.NotatyApp
import com.notaty.free.ai.nlp.RagCitation
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryChatScreen(
    app: NotatyApp,
    isArabic: Boolean,
    onJumpToCitation: (Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var answerText by remember { mutableStateOf("") }
    var citations by remember { mutableStateOf(emptyList<RagCitation>()) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(if (isArabic) "محادثة المكتبة (100% أوفلاين)" else "Chat With Library") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(if (isArabic) "اسأل أي سؤال عبر جميع محاضراتك..." else "Ask across all your notes...") }
            )
            Button(onClick = {
                scope.launch {
                    val res = app.ragEngine.ask(query, scopeNoteId = null)
                    answerText = res.answerText
                    citations = res.citations
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (isArabic) "بحث وإجابة مع المصادر" else "Ask & Cite")
            }

            if (answerText.isNotBlank()) {
                Text(answerText, style = MaterialTheme.typography.bodyLarge)
            }
            citations.forEach { cit ->
                OutlinedButton(onClick = { onJumpToCitation(cit.noteId, cit.startMs) }, modifier = Modifier.fillMaxWidth()) {
                    val sec = cit.startMs / 1000
                    Text("${cit.noteTitle} • [%02d:%02d]".format(sec / 60, sec % 60))
                }
            }
        }
    }
}
