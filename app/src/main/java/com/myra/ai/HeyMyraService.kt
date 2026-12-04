package com.myra.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

class HeyMyraService : Service() {

    companion object {
        const val ACTION_START = "com.myra.ai.START_WAKE"
        const val ACTION_STOP = "com.myra.ai.STOP_WAKE"
        const val ACTION_WAKE_WORD = "com.myra.ai.WAKE_WORD"
        private const val CHANNEL_ID = "myra_wake_channel"
        private const val NOTIFICATION_ID = 2026
        private const val TAG = "HeyMyraService"
    }

    @Volatile private var running = false
    private var audioRecord: AudioRecord? = null
    private var worker: Thread? = null
    private var spotter: KeywordSpotter? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("MYRA AI सक्रिय है")
            .setContentText("HEY MYRA सुनने के लिए माइक्रोफोन चालू है")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!running) startListening()

        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MYRA Wake Word",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun startListening() {
        running = true
        Log.i(TAG, "Wake service starting")

        worker = Thread {
            var stream: com.k2fsa.sherpa.onnx.OnlineStream? = null

            try {
                val transducer = OnlineTransducerModelConfig().apply {
                    encoder = "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
                    decoder = "decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
                    joiner = "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
                }

                val model = OnlineModelConfig().apply {
                    this.transducer = transducer
                    tokens = "tokens.txt"
                    numThreads = 2
                    provider = "cpu"
                }

                val config = KeywordSpotterConfig().apply {
                    featConfig = FeatureConfig(16000, 80, 0.0f)
                    modelConfig = model
                    keywordsFile = "myra-keyword.txt"
                    maxActivePaths = 4
                    keywordsScore = 2.0f
                    keywordsThreshold = 0.35f
                    numTrailingBlanks = 1
                }

                spotter = KeywordSpotter(assets, config)
                Log.i(TAG, "Wake model loaded successfully")
                val kwsStream = spotter!!.createStream()
                stream = kwsStream

                val sampleRate = 16000
                val minBuffer = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )

                if (minBuffer <= 0) {
                    throw IllegalStateException("AudioRecord buffer error: $minBuffer")
                }

                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer * 2
                )

                audioRecord = record
                record.startRecording()
                Log.i(TAG, "Microphone recording started: ${record.recordingState}")

                val buffer = ShortArray(1600)

                while (running) {
                    val count = record.read(buffer, 0, buffer.size)

                    if (count > 0) {
                        val samples = FloatArray(count) {
                            buffer[it] / 32768.0f
                        }

                        kwsStream.acceptWaveform(samples, sampleRate)

                        while (spotter!!.isReady(kwsStream)) {
                            spotter!!.decode(kwsStream)

                            val keyword = spotter!!.getResult(kwsStream).keyword

                            if (keyword.isNotBlank()) {
                                Log.i(TAG, "Wake word detected: $keyword")

                                sendBroadcast(
                                    Intent(ACTION_WAKE_WORD)
                                        .setPackage(packageName)
                                )

                                spotter!!.reset(kwsStream)
                            }
                        }
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "Wake service error", e)
            } finally {
                try {
                    stream?.release()
                } catch (_: Exception) {}

                try {
                    audioRecord?.stop()
                } catch (_: Exception) {}

                audioRecord?.release()
                audioRecord = null

                spotter?.release()
                spotter = null
            }
        }.apply {
            name = "MYRA-Wake-Worker"
            start()
        }
    }

    private fun stopListening() {
        running = false
        try {
            audioRecord?.stop()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        stopListening()
        super.onDestroy()
    }
}
