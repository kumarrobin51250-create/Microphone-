package com.ultron.micboost

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlin.math.pow
import kotlin.math.tanh

class MicBoostService : Service() {

    companion object {
        @Volatile var gainDb: Int = 12
        @Volatile var monitorToEarphones: Boolean = false
        @Volatile var hardLimiter: Boolean = true
    }

    @Volatile private var isCapturing = false
    private var workerThread: Thread? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(1, buildNotification())
        startAudioLoop()
    }

    private fun buildNotification(): Notification {
        val channelId = "ultron_mic_boost_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Ultron Mic Boost",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("UltronMicBoost Active")
            .setContentText("Running ultra-loud mic boost in background")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }

    private fun startAudioLoop() {
        isCapturing = true
        workerThread = Thread {
            val sampleRate = 48000
            val channelIn = AudioFormat.CHANNEL_IN_MONO
            val channelOut = AudioFormat.CHANNEL_OUT_MONO
            val encoding = AudioFormat.ENCODING_PCM_16BIT

            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelIn, encoding)
            val bufferSize = (minBuf * 2).coerceAtLeast(4096)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelIn,
                encoding,
                bufferSize
            )

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(encoding)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelOut)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            try {
                loudnessEnhancer = LoudnessEnhancer(track.audioSessionId).apply {
                    setTargetGain(1200)
                    enabled = true
                }
            } catch (_: Exception) {}

            val buffer = ShortArray(bufferSize / 2)
            recorder.startRecording()
            track.play()

            while (isCapturing) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val linearGain = 10.0.pow(gainDb / 20.0)
                    for (i in 0 until read) {
                        val normalized = (buffer[i] / 32768.0) * linearGain
                        val processed = if (hardLimiter) {
                            tanh(normalized * 1.4)
                        } else {
                            normalized.coerceIn(-1.0, 1.0)
                        }
                        buffer[i] = (processed * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    if (monitorToEarphones) {
                        track.write(buffer, 0, read)
                    }
                }
            }

            try {
                loudnessEnhancer?.release()
                recorder.stop()
                recorder.release()
                track.stop()
                track.release()
            } catch (_: Exception) {}
        }
        workerThread?.start()
    }

    override fun onDestroy() {
        isCapturing = false
        workerThread?.join(500)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
