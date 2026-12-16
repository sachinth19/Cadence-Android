package com.sachinth19.cadence.audio

import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/** Integrated loudness in LUFS (ITU-R BS.1770), for evening out the volume between songs. */
class Loudness(sampleRate: Int, private val channels: Int) {
    private val shelf: Biquad
    private val highPass: Biquad
    private val state = Array(channels) { DoubleArray(4) }
    private val stepFrames = sampleRate / 10
    private val steps = ArrayList<Double>()
    private var energy = 0.0
    private var count = 0

    init {
        var k = tan(PI * 1681.974450955533 / sampleRate)
        var q = 0.7071752369554196
        val vh = 10.0.pow(3.999843853973347 / 20)
        val vb = vh.pow(0.4996667741545416)
        var a0 = 1 + k / q + k * k
        shelf = Biquad(
            (vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0,
            2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0,
        )
        k = tan(PI * 38.13547087602444 / sampleRate)
        q = 0.5003270373238773
        a0 = 1 + k / q + k * k
        highPass = Biquad(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
    }

    fun add(samples: FloatArray, frames: Int) {
        for (i in 0 until frames) {
            for (c in 0 until channels) {
                val s = state[c]
                val x = samples[i * channels + c].toDouble()
                val y = shelf.b0 * x + s[0]
                s[0] = shelf.b1 * x - shelf.a1 * y + s[1]
                s[1] = shelf.b2 * x - shelf.a2 * y
                val z = highPass.b0 * y + s[2]
                s[2] = highPass.b1 * y - highPass.a1 * z + s[3]
                s[3] = highPass.b2 * y - highPass.a2 * z
                energy += z * z
            }
            if (++count == stepFrames) {
                steps += energy / stepFrames
                energy = 0.0
                count = 0
            }
        }
    }

    /** Null for silence and very short sounds. */
    fun result(): Double? {
        // 400 ms blocks that overlap by 75%, first gated at −70 LUFS, then 10 LU below what is left.
        val blocks = (3 until steps.size).map { (steps[it] + steps[it - 1] + steps[it - 2] + steps[it - 3]) / 4 }
        val audible = blocks.filter { lufs(it) > -70 }
        if (audible.isEmpty()) return null
        val gate = lufs(audible.average()) - 10
        return lufs(audible.filter { lufs(it) > gate }.average())
    }

    private fun lufs(energy: Double) = -0.691 + 10 * log10(energy.coerceAtLeast(1e-12))
}
