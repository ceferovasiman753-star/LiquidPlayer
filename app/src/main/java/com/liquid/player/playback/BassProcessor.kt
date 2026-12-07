package com.liquid.player.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

private class Biquad {
    var b0 = 1f
    var b1 = 0f
    var b2 = 0f
    var a1 = 0f
    var a2 = 0f
    private var z1 = 0f
    private var z2 = 0f

    fun process(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    private fun set(nb0: Double, nb1: Double, nb2: Double, a0: Double, na1: Double, na2: Double) {
        b0 = (nb0 / a0).toFloat()
        b1 = (nb1 / a0).toFloat()
        b2 = (nb2 / a0).toFloat()
        a1 = (na1 / a0).toFloat()
        a2 = (na2 / a0).toFloat()
    }

    fun lowShelf(sr: Int, f: Float, gainDb: Float) {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2 * PI * f / sr
        val cw = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val sa = sqrt(a)
        set(
            a * ((a + 1) - (a - 1) * cw + 2 * sa * alpha),
            2 * a * ((a - 1) - (a + 1) * cw),
            a * ((a + 1) - (a - 1) * cw - 2 * sa * alpha),
            (a + 1) + (a - 1) * cw + 2 * sa * alpha,
            -2 * ((a - 1) + (a + 1) * cw),
            (a + 1) + (a - 1) * cw - 2 * sa * alpha,
        )
    }

    fun lowPass(sr: Int, f: Float) {
        val w0 = 2 * PI * f / sr
        val cw = cos(w0)
        val alpha = sin(w0) / (2 * 0.707)
        set(
            (1 - cw) / 2, 1 - cw, (1 - cw) / 2,
            1 + alpha, -2 * cw, 1 - alpha,
        )
    }
}

/**
 * Own bass amplifier in the audio path: two cascaded low-shelf filters (up to +64 dB DSP gain) plus
 * generated harmonics and a soft limiter against clipping. Extreme gain is intentionally soft-limited;
 * it does not guarantee louder acoustic output and may still stress small speakers/headphones.
 */
@UnstableApi
class BassProcessor : BaseAudioProcessor() {
    @Volatile var active = false
    @Volatile var boostDb = 0f
    @Volatile var harmMix = 0f
    @Volatile var freq = 90f

    private var sr = 44100
    private var ch = 2
    private val shelves = Array(2) { Array(2) { Biquad() } }
    private val lp = Array(2) { Biquad() }
    private val lpH = Array(2) { Biquad() }
    private var lastBoost = -1f
    private var lastFreq = -1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sr = inputAudioFormat.sampleRate
        ch = inputAudioFormat.channelCount
        lastBoost = -1f
        return inputAudioFormat
    }

    private fun updateCoeffs() {
        val b = boostDb
        val f = freq
        if (b == lastBoost && f == lastFreq) return
        lastBoost = b
        lastFreq = f
        for (c in 0 until 2) {
            for (s in 0 until 2) shelves[c][s].lowShelf(sr, f, b / 2f)
            lp[c].lowPass(sr, f * 1.2f)
            lpH[c].lowPass(sr, f * 3.5f)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val n = inputBuffer.remaining()
        if (n == 0) return
        val out = replaceOutputBuffer(n)
        if (!active || boostDb <= 0.05f) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        updateCoeffs()
        val pre = 10f.pow(-0.45f * boostDb / 20f)
        val hm = harmMix
        val frame = 2 * ch
        while (inputBuffer.remaining() >= frame) {
            for (c in 0 until ch) {
                val x = inputBuffer.getShort() / 32768f
                var s = x * pre
                s = shelves[c][0].process(s)
                s = shelves[c][1].process(s)
                val low = lp[c].process(x)
                val harm = lpH[c].process(tanh(3f * low))
                var y = s + hm * harm
                val ay = abs(y)
                if (ay > 0.8f) {
                    val sign = if (y < 0f) -1f else 1f
                    y = sign * (0.8f + 0.2f * tanh((ay - 0.8f) / 0.2f))
                }
                out.putShort((y * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        while (inputBuffer.hasRemaining()) out.put(inputBuffer.get())
        out.flip()
    }
}
