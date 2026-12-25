package com.davide.audiolibera.audio
import kotlin.math.log10
import kotlin.math.pow
class PcmAudio(val name: String, val sampleRate: Int, val channels: Int, val data: FloatArray) {
    val frames: Int get() = if (channels == 0) 0 else data.size / channels
    val durationSec: Double get() = if (sampleRate == 0) 0.0 else frames.toDouble() / sampleRate
    fun copy(name: String = this.name, data: FloatArray = this.data.copyOf(),
             sampleRate: Int = this.sampleRate, channels: Int = this.channels) =
        PcmAudio(name, sampleRate, channels, data)
    fun channelData(ch: Int): FloatArray {
        val out = FloatArray(frames); var i = ch; var j = 0
        while (j < frames) { out[j++] = data[i]; i += channels }; return out
    }
    fun monoMix(): FloatArray {
        if (channels == 1) return data.copyOf()
        val out = FloatArray(frames)
        for (f in 0 until frames) { var s = 0f
            for (c in 0 until channels) s += data[f * channels + c]
            out[f] = s / channels }
        return out
    }
}
fun dbToLin(db: Double) = 10.0.pow(db / 20.0)
fun linToDb(x: Double) = if (x <= 1e-12) -120.0 else 20.0 * log10(x)
