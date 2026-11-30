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
import com.notaty.free.ai.study.Sm2Rating
import com.notaty.free.ai.study.Sm2Scheduler
import com.notaty.free.ui.components.InteractiveMindMap
import kotlinx.coroutines.launch
import org.json.JSONArray

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(app: NotatyApp, noteId: Long, isArabic: Boolean, onBack: () -> Unit) {
    val dao = app.database.dao()
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }

    val flashcards by dao.observeFlashcards(noteId).collectAsState(initial = emptyList())
    val quizQuestions by dao.observeQuiz(noteId).collectAsState(initial = emptyList())
    val mindMapNodes by dao.observeMindMap(noteId).collectAsState(initial = emptyList())

    Scaffold(
        topBar = { TopAppBar(title = { Text(if (isArabic) "أدوات الدراسة (100% أوفلاين)" else "Offline Study Suite") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(if (isArabic) "البطاقات (SM-2)" else "Flashcards") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(if (isArabic) "اختبار" else "Quiz") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(if (isArabic) "الخريطة الذهنية" else "Mind Map") })
            }

            when (tab) {
                0 -> {
                    val dueCards = flashcards.filter { it.nextReviewEpochMs <= System.currentTimeMillis() }
                    var flipped by remember { mutableStateOf(false) }
                    val card = dueCards.firstOrNull()

                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (card == null) {
                            Text(if (isArabic) "أحسنت! لا توجد بطاقات مستحقة للمراجعة الآن." else "All due flashcards reviewed!")
                        } else {
                            Card(
                                onClick = { flipped = !flipped },
                                modifier = Modifier.fillMaxWidth().height(220.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(20.dp)) {
                                    Text(
                                        text = if (flipped) card.back else card.front,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Sm2Rating.entries.forEach { rating ->
                                    Button(onClick = {
                                        scope.launch {
                                            dao.updateFlashcard(Sm2Scheduler.review(card, rating))
                                            flipped = false
                                        }
                                    }) { Text(rating.name) }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val selectedAnswers = remember { mutableStateMapOf<Long, Int>() }
                    var submitted by remember { mutableStateOf(false) }

                    Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        quizQuestions.forEachIndexed { idx, q ->
                            val opts = JSONArray(q.optionsJson)
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${idx + 1}. ${q.question}", fontWeight = FontWeight.Bold)
                                    for (o in 0 until opts.length()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(
                                                selected = selectedAnswers[q.id] == o,
                                                onClick = { if (!submitted) selectedAnswers[q.id] = o }
                                            )
                                            Text(opts.getString(o))
                                        }
                                    }
                                    if (submitted && selectedAnswers[q.id] != q.correctIndex) {
                                        Text(
                                            text = "التصحيح: ${q.explanation}",
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                        if (quizQuestions.isNotEmpty()) {
                            Button(onClick = { submitted = true }, modifier = Modifier.fillMaxWidth()) {
                                val score = quizQuestions.count { selectedAnswers[it.id] == it.correctIndex }
                                Text(if (submitted) "النتيجة: $score / ${quizQuestions.size}" else "تصحيح الاختبار")
                            }
                        }
                    }
                }
                2 -> {
                    InteractiveMindMap(
                        nodes = mindMapNodes,
                        onNodeMoved = { id, x, y ->
                            scope.launch { dao.updateMindMapNodePosition(id, x, y) }
                        }
                    )
                }
            }
        }
    }
}
