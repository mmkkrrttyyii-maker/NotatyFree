package com.notaty.free.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface NotatyDao {
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folderId = :folderId ORDER BY updatedAt DESC")
    fun observeNotesByFolder(folderId: Long): Flow<List<NoteEntity>>

    @Query("""
        SELECT notes.* FROM notes
        JOIN notes_fts ON notes.id = notes_fts.rowid
        WHERE notes_fts MATCH :ftsQuery
        ORDER BY notes.updatedAt DESC
    """)
    fun searchNotesFts(ftsQuery: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :noteId")
    suspend fun getNoteById(noteId: Long): NoteEntity?

    @Query("SELECT * FROM notes WHERE id = :noteId")
    fun observeNoteById(noteId: Long): Flow<NoteEntity?>

    @Query("SELECT * FROM notes")
    suspend fun getAllNotesSnapshot(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("SELECT * FROM transcript_segments WHERE noteId = :noteId ORDER BY startMs ASC")
    fun observeSegments(noteId: Long): Flow<List<TranscriptSegmentEntity>>

    @Query("SELECT * FROM transcript_segments WHERE noteId = :noteId ORDER BY startMs ASC")
    suspend fun getSegmentsSnapshot(noteId: Long): List<TranscriptSegmentEntity>

    @Query("SELECT * FROM transcript_segments")
    suspend fun getAllSegmentsSnapshot(): List<TranscriptSegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<TranscriptSegmentEntity>)

    @Query("SELECT * FROM flashcards WHERE noteId = :noteId")
    fun observeFlashcards(noteId: Long): Flow<List<FlashcardEntity>>

    @Query("DELETE FROM flashcards WHERE noteId = :noteId")
    suspend fun deleteFlashcardsForNote(noteId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFlashcards(cards: List<FlashcardEntity>)

    @Update
    suspend fun updateFlashcard(card: FlashcardEntity)

    @Query("SELECT * FROM quiz_questions WHERE noteId = :noteId")
    fun observeQuiz(noteId: Long): Flow<List<QuizQuestionEntity>>

    @Query("DELETE FROM quiz_questions WHERE noteId = :noteId")
    suspend fun deleteQuizForNote(noteId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuizQuestions(questions: List<QuizQuestionEntity>)

    @Query("SELECT * FROM mind_map_nodes WHERE noteId = :noteId")
    fun observeMindMap(noteId: Long): Flow<List<MindMapNodeEntity>>

    @Query("DELETE FROM mind_map_nodes WHERE noteId = :noteId")
    suspend fun deleteMindMapForNote(noteId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMindMapNodes(nodes: List<MindMapNodeEntity>)

    @Query("UPDATE mind_map_nodes SET x = :x, y = :y WHERE id = :nodeId")
    suspend fun updateMindMapNodePosition(nodeId: Long, x: Float, y: Float)

    @Query("SELECT * FROM reminders WHERE isCompleted = 0 ORDER BY triggerAtMs ASC")
    fun observeActiveReminders(): Flow<List<ReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReminder(reminder: ReminderEntity): Long
}
