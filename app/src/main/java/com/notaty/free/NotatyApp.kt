package com.notaty.free

import android.app.Application
import com.notaty.free.ai.import.OcrEngine
import com.notaty.free.ai.import.PdfExtractor
import com.notaty.free.ai.import.YouTubeTranscriptExtractor
import com.notaty.free.ai.nlp.HybridNoteAnalyzer
import com.notaty.free.ai.nlp.LocalLlmEngine
import com.notaty.free.ai.nlp.LocalRagEngine
import com.notaty.free.ai.stt.VoskModelManager
import com.notaty.free.ai.stt.VoskTranscriber
import com.notaty.free.ai.study.StudyGenerator
import com.notaty.free.data.local.NotatyDatabase
import com.notaty.free.data.repo.BackupManager
import com.notaty.free.data.repo.ExportManager
import com.notaty.free.reminders.ReminderScheduler

class NotatyApp : Application() {
    lateinit var database: NotatyDatabase
    lateinit var voskModelManager: VoskModelManager
    lateinit var voskTranscriber: VoskTranscriber
    lateinit var llmEngine: LocalLlmEngine
    lateinit var analyzer: HybridNoteAnalyzer
    lateinit var ragEngine: LocalRagEngine
    lateinit var pdfExtractor: PdfExtractor
    lateinit var ocrEngine: OcrEngine
    lateinit var youtubeExtractor: YouTubeTranscriptExtractor
    lateinit var studyGenerator: StudyGenerator
    lateinit var reminderScheduler: ReminderScheduler
    lateinit var exportManager: ExportManager
    lateinit var backupManager: BackupManager

    override fun onCreate() {
        super.onCreate()
        database = NotatyDatabase.getInstance(this)
        voskModelManager = VoskModelManager(this)
        voskTranscriber = VoskTranscriber()
        llmEngine = LocalLlmEngine(this)
        analyzer = HybridNoteAnalyzer(llmEngine)
        ragEngine = LocalRagEngine(database.dao(), llmEngine)
        pdfExtractor = PdfExtractor(this)
        ocrEngine = OcrEngine(this)
        youtubeExtractor = YouTubeTranscriptExtractor(this)
        studyGenerator = StudyGenerator()
        reminderScheduler = ReminderScheduler(this)
        exportManager = ExportManager(this)
        backupManager = BackupManager(this, database.dao())
    }
}
