package com.pocketfl.daw.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class MicRecorder {

    private val sampleRate = 48000
    private val recording = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private var pcmChunks = ArrayList<ShortArray>()
    private var totalSamples = 0

    fun isRecording(): Boolean = recording.get()

    @SuppressLint("MissingPermission")
    fun start(onLevel: (Float) -> Unit): Boolean {
        if (recording.get()) return true
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                max(minBuf * 2, 8192)
            )
        } catch (_: Exception) {
            return false
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }

        pcmChunks = ArrayList()
        totalSamples = 0
        recording.set(true)

        workerThread = Thread({
            val buf = ShortArray(2048)
            try {
                recorder.startRecording()
                while (recording.get()) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        val copy = buf.copyOf(read)
                        synchronized(this@MicRecorder) {
                            pcmChunks.add(copy)
                            totalSamples += read
                        }
                        var peak = 0
                        for (i in 0 until read) {
                            val a = abs(copy[i].toInt())
                            if (a > peak) peak = a
                        }
                        onLevel((peak / 32768f).coerceIn(0f, 1f))
                    }
                }
            } catch (_: Exception) {
            } finally {
                try {
                    recorder.stop()
                } catch (_: Exception) {
                }
                recorder.release()
                onLevel(0f)
            }
        }, "PocketFL-MicRecorder").apply { start() }

        return true
    }

    fun stopAndBuildWav(): ByteArray? {
        if (!recording.getAndSet(false)) return null
        try {
            workerThread?.join(1500L)
        } catch (_: InterruptedException) {
        }
        workerThread = null

        val snapshot: List<ShortArray>
        val count: Int
        synchronized(this) {
            snapshot = pcmChunks.toList()
            count = totalSamples
            pcmChunks.clear()
            totalSamples = 0
        }
        if (count < 256) return null

        // Auto-normalize gently so mobile mic vocals sit well in the mix
        var maxPeak = 1
        for (chunk in snapshot) {
            for (s in chunk) {
                val a = abs(s.toInt())
                if (a > maxPeak) maxPeak = a
            }
        }
        val normGain = (26000f / maxPeak.toFloat()).coerceIn(1f, 4.5f)

        return encodePcm16MonoToWav(snapshot, count, sampleRate, normGain)
    }

    companion object {
        fun encodePcm16MonoToWav(chunks: List<ShortArray>, sampleCount: Int, sampleRate: Int, gain: Float = 1f): ByteArray {
            val dataBytes = sampleCount * 2
            val out = ByteArrayOutputStream(44 + dataBytes)

            fun writeU16(v: Int) {
                out.write(v and 0xFF)
                out.write((v ushr 8) and 0xFF)
            }

            fun writeU32(v: Int) {
                out.write(v and 0xFF)
                out.write((v ushr 8) and 0xFF)
                out.write((v ushr 16) and 0xFF)
                out.write((v ushr 24) and 0xFF)
            }

            out.write("RIFF".toByteArray())
            writeU32(36 + dataBytes)
            out.write("WAVE".toByteArray())
            out.write("fmt ".toByteArray())
            writeU32(16)
            writeU16(1) // PCM
            writeU16(1) // Mono
            writeU32(sampleRate)
            writeU32(sampleRate * 2)
            writeU16(2)
            writeU16(16)
            out.write("data".toByteArray())
            writeU32(dataBytes)

            for (chunk in chunks) {
                for (s in chunk) {
                    val scaled = (s.toFloat() * gain).roundToInt().coerceIn(-32767, 32767)
                    out.write(scaled and 0xFF)
                    out.write((scaled ushr 8) and 0xFF)
                }
            }
            return out.toByteArray()
        }
    }
}
