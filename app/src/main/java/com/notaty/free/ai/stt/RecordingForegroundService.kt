package com.notaty.free.ai.stt

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RecordingForegroundService : Service() {

    inner class LocalBinder : Binder() {
        fun getService(): RecordingForegroundService = this@RecordingForegroundService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private var voskModel: Model? = null
    private var recognizer: Recognizer? = null
    private val transcriber = VoskTranscriber()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText

    private val _utterances = MutableStateFlow<List<VoskTranscriber.UtteranceResult>>(emptyList())
    val utterances: StateFlow<List<VoskTranscriber.UtteranceResult>> = _utterances

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs

    var currentOutputFile: File? = null
        private set

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRecording()
            return START_NOT_STICKY
        }
        val modelPath = intent?.getStringExtra(EXTRA_MODEL_PATH)
        startForegroundNotification()
        startRecording(modelPath)
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "notaty_recording_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "تسجيل المحاضرات / Lecture Recording",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("ملاحظاتي المجانية • جاري التسجيل")
            .setContentText("التسجيل والتفريغ الصوتي مستمر حتى عند إغلاق الشاشة")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(101, notification)
        }
    }

    @SuppressLint("MissingPermission")
    fun startRecording(modelPath: String?) {
        if (_isRecording.value) return
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recordingsDir = File(filesDir, "recordings").apply { mkdirs() }
        val wavFile = File(recordingsDir, "lec_${System.currentTimeMillis()}.wav")
        currentOutputFile = wavFile

        _utterances.value = emptyList()
        _partialText.value = ""
        _elapsedMs.value = 0L
        _isRecording.value = true

        recordingJob = serviceScope.launch {
            if (!modelPath.isNullOrBlank() && File(modelPath).exists()) {
                voskModel = Model(modelPath)
                recognizer = Recognizer(voskModel, sampleRate.toFloat()).apply { setWords(true) }
            }

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )

            RandomAccessFile(wavFile, "rw").use { raf ->
                writeWavHeader(raf, sampleRate, 1, 16)
                var totalAudioBytes = 0L
                val startTime = System.currentTimeMillis()
                val buffer = ByteArray(4096)

                audioRecord?.startRecording()
                while (isActive && _isRecording.value) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (read > 0) {
                        raf.write(buffer, 0, read)
                        totalAudioBytes += read
                        _elapsedMs.value = System.currentTimeMillis() - startTime

                        recognizer?.let { rec ->
                            if (rec.acceptWaveForm(buffer, read)) {
                                transcriber.parseVoskResultJson(rec.result)?.let { u ->
                                    _utterances.value = _utterances.value + u
                                    _partialText.value = ""
                                }
                            } else {
                                val partial = JSONObject(rec.partialResult).optString("partial", "")
                                _partialText.value = partial
                            }
                        }
                    }
                }

                recognizer?.let { rec ->
                    transcriber.parseVoskResultJson(rec.finalResult)?.let { u ->
                        _utterances.value = _utterances.value + u
                    }
                    rec.close()
                }
                voskModel?.close()
                recognizer = null
                voskModel = null

                updateWavSizes(raf, totalAudioBytes)
            }
        }
    }

    fun stopRecording() {
        _isRecording.value = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun writeWavHeader(raf: RandomAccessFile, sampleRate: Int, channels: Int, bitsPerSample: Int) {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(0)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * bitsPerSample / 8).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray())
            putInt(0)
        }
        raf.write(header.array())
    }

    private fun updateWavSizes(raf: RandomAccessFile, totalAudioBytes: Long) {
        raf.seek(4)
        raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt((36 + totalAudioBytes).toInt()).array())
        raf.seek(40)
        raf.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(totalAudioBytes.toInt()).array())
    }

    override fun onDestroy() {
        _isRecording.value = false
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.notaty.free.ACTION_STOP_RECORDING"
        const val EXTRA_MODEL_PATH = "extra_model_path"
    }
}
