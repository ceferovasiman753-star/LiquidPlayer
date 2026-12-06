package com.liquid.player.playback

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tanh

private fun newTrack(sampleRate: Int, speech: Boolean): AudioTrack {
    val min = AudioTrack.getMinBufferSize(
        sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
    )
    return AudioTrack.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(
                    if (speech) AudioAttributes.CONTENT_TYPE_SPEECH else AudioAttributes.CONTENT_TYPE_SONIFICATION
                )
                .build()
        )
        .setAudioFormat(
            AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
        )
        .setBufferSizeInBytes(max(min, 2048) * 2)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        .build()
}

/** Synthesised alert tones for games / shows (generic tones, not recordings of any service). */
class SirenEngine {
    enum class Mode(val label: String) {
        WAIL("Вой"), YELP("Крик"), HILO("Хай-Лоу"), HORN("Гудок"), PULSAR("Пульсар")
    }

    @Volatile
    private var mode: Mode? = null

    @Volatile
    var volume: Float = 0.8f

    @Volatile
    private var running = false
    private var thread: Thread? = null

    @Synchronized
    fun play(m: Mode) {
        mode = m
        if (thread == null || !running) start()
    }

    @Synchronized
    fun stop() {
        mode = null
        running = false
        thread?.let { runCatching { it.join(400) } }
        thread = null
    }

    private fun start() {
        running = true
        thread = Thread {
            val sr = 24000
            val track = try {
                newTrack(sr, speech = false)
            } catch (_: Throwable) {
                running = false
                return@Thread
            }
            track.play()
            val buf = ShortArray(1024)
            var phase = 0.0
            var p2 = 0.0
            var p3 = 0.0
            var t = 0.0
            val twoPi = 2.0 * PI

            while (running) {
                val m = mode ?: break
                for (i in buf.indices) {
                    val s: Double
                    val f: Double
                    when (m) {
                        Mode.WAIL -> {
                            val cycle = (t % 4.8) / 4.8
                            val triangle = if (cycle < 0.5) cycle * 2.0 else 2.0 - cycle * 2.0
                            val smooth = triangle * triangle * (3.0 - 2.0 * triangle)
                            f = 520.0 + 920.0 * smooth
                            phase += twoPi * f / sr
                            s = sin(phase) + 0.42 * sin(2.0 * phase) + 0.16 * sin(3.0 * phase)
                        }
                        Mode.YELP -> {
                            val cycle = (t % 0.38) / 0.38
                            val sweep = cycle * cycle * (3.0 - 2.0 * cycle)
                            f = 560.0 + 1050.0 * sweep
                            phase += twoPi * f / sr
                            s = sin(phase) + 0.38 * sin(2.0 * phase) + 0.14 * sin(3.0 * phase)
                        }
                        Mode.HILO -> {
                            val high = (t % 0.92) < 0.46
                            f = if (high) 920.0 else 650.0
                            phase += twoPi * f / sr
                            val edge = (t % 0.92) % 0.46
                            val envelope = (0.82 + 0.18 * kotlin.math.sin(PI * edge / 0.46))
                            s = (sin(phase) + 0.34 * sin(2.0 * phase)) * envelope
                        }
                        Mode.HORN -> {
                            phase += twoPi * 392.0 / sr
                            p2 += twoPi * 494.0 / sr
                            p3 += twoPi * 587.0 / sr
                            s = 0.48 * sin(phase) + 0.34 * sin(p2) + 0.18 * sin(p3) +
                                0.12 * sin(2.0 * phase)
                        }
                        Mode.PULSAR -> {
                            val cycle = t % 0.48
                            val on = cycle < 0.13 || (cycle in 0.19..0.27)
                            f = 880.0 + 180.0 * kotlin.math.sin(twoPi * t * 2.2)
                            phase += twoPi * f / sr
                            val edge = if (on) minOf(cycle, if (cycle < 0.13) 0.13 - cycle else 0.27 - cycle) else 0.0
                            val envelope = if (on) (0.55 + 0.45 * (edge / 0.065).coerceIn(0.0, 1.0)) else 0.0
                            s = envelope * (sin(phase) + 0.28 * sin(2.0 * phase))
                        }
                    }

                    if (phase > 1e6) phase %= twoPi
                    if (p2 > 1e6) p2 %= twoPi
                    if (p3 > 1e6) p3 %= twoPi

                    val attack = (t / 0.012).coerceIn(0.0, 1.0)
                    val limited = kotlin.math.tanh(s * 0.62) * attack
                    val sample = limited * volume.coerceIn(0f, 1f) * 32767.0
                    buf[i] = sample.toInt().coerceIn(-32768, 32767).toShort()
                    t += 1.0 / sr
                }
                track.write(buf, 0, buf.size)
            }
            runCatching { track.stop() }
            track.release()
            running = false
        }.also { it.start() }
    }
}

/** Small Schroeder reverb (4 combs + 2 allpasses) for the 16 kHz voice path. */
internal class SimpleReverb {
    private val combBuf = intArrayOf(1116, 1188, 1277, 1356).map { FloatArray(it * 16000 / 44100) }
    private val combIdx = IntArray(4)
    private val combStore = FloatArray(4)
    private val apBuf = intArrayOf(556, 441).map { FloatArray(it * 16000 / 44100) }
    private val apIdx = IntArray(2)

    fun process(x: Float, feedback: Float): Float {
        var out = 0f
        for (c in 0 until 4) {
            val buf = combBuf[c]
            val idx = combIdx[c]
            val o = buf[idx]
            combStore[c] = o * 0.75f + combStore[c] * 0.25f
            buf[idx] = x * 0.15f + combStore[c] * feedback
            combIdx[c] = (idx + 1) % buf.size
            out += o
        }
        for (a in 0 until 2) {
            val buf = apBuf[a]
            val idx = apIdx[a]
            val b = buf[idx]
            val o = -out + b
            buf[idx] = out + b * 0.5f
            apIdx[a] = (idx + 1) % buf.size
            out = o
        }
        return out * 0.5f
    }
}

/** Microphone -> speaker (megaphone) with echo cancel, soft limiter and adjustable gain. */
class MicPa {
    @Volatile
    private var running = false
    private var thread: Thread? = null

    @Volatile
    var gain: Float = 2f

    /** Reverb amount 0..1 and room size 0..1. */
    @Volatile
    var reverbMix: Float = 0f

    @Volatile
    var reverbSize: Float = 0.5f

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start() {
        if (running) return
        running = true
        thread = Thread {
            val sr = 16000
            var rec: AudioRecord? = null
            var track: AudioTrack? = null
            try {
                val minRec = AudioRecord.getMinBufferSize(
                    sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                )
                rec = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    max(minRec, 2048) * 2,
                )
                track = newTrack(sr, speech = true)
                runCatching {
                    if (AcousticEchoCanceler.isAvailable()) {
                        AcousticEchoCanceler.create(rec.audioSessionId)?.setEnabled(true)
                    }
                }
                rec.startRecording()
                track.play()
                val buf = ShortArray(512)
                val rv = SimpleReverb()
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    val mix = reverbMix
                    val fb = 0.7f + reverbSize * 0.25f
                    for (i in 0 until n) {
                        val x = (buf[i] / 32768.0 * gain).toFloat()
                        var y = tanh(x * 1.2f)
                        if (mix > 0.01f) y += rv.process(y, fb) * mix * 1.5f
                        buf[i] = (tanh(y.toDouble()) * 32000).toInt().toShort()
                    }
                    track.write(buf, 0, n)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { rec?.stop() }
                runCatching { rec?.release() }
                runCatching { track?.stop() }
                runCatching { track?.release() }
                running = false
            }
        }.also { it.start() }
    }

    @Synchronized
    fun stop() {
        running = false
        thread?.let { runCatching { it.join(400) } }
        thread = null
    }
}
