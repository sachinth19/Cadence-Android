package com.sachinth19.cadence.audio

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.log2
import kotlin.math.max

class EqPreset(val name: String, vararg val gains: Float) {
    /** Lowers the overall level a bit when bands are boosted, to avoid clipping. */
    val suggestedPreamp: Float get() = -max(0f, gains.max()) * 0.5f

    companion object {
        val flat = EqPreset("Flat", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)

        val all = listOf(
            flat,
            EqPreset("Acoustic", 4f, 4f, 3f, 1f, 1.5f, 1.5f, 3f, 3.5f, 3f, 2f),
            EqPreset("Bass Booster", 6f, 5f, 4f, 2.5f, 1f, 0f, 0f, 0f, 0f, 0f),
            EqPreset("Bass Reducer", -6f, -5f, -4f, -2.5f, -1f, 0f, 0f, 0f, 0f, 0f),
            EqPreset("Classical", 4f, 3f, 2.5f, 2f, -1f, -1f, 0f, 2f, 3f, 3.5f),
            EqPreset("Electronic", 4.5f, 4f, 1f, 0f, -2f, 2f, 1f, 1f, 4f, 5f),
            EqPreset("Hip-Hop", 5f, 4.5f, 2f, 3f, -1f, -1f, 1f, -0.5f, 1.5f, 2.5f),
            EqPreset("Jazz", 3f, 2.5f, 1f, 1.5f, -1f, -1f, 0f, 1f, 2f, 3f),
            EqPreset("Loudness", 6f, 4f, 0f, 0f, -2f, 0f, -1f, -5f, 5f, 1f),
            EqPreset("Pop", -1f, 0f, 1.5f, 3f, 4f, 3f, 1.5f, 0f, -1f, -1.5f),
            EqPreset("Rock", 5f, 4f, 3f, 1f, -1f, -1f, 1f, 2.5f, 3.5f, 4.5f),
            EqPreset("Treble Booster", 0f, 0f, 0f, 0f, 0f, 1f, 2.5f, 4f, 5f, 6f),
            EqPreset("Vocal Booster", -2f, -2f, -1f, 1f, 3f, 4f, 3.5f, 2f, 0f, -1f),
        )
    }
}

enum class EqMode(val title: String) {
    Graphic10("10-Band"),
    Graphic32("32-Band"),
    Parametric("Parametric"),
}

data class ParametricBand(
    val id: String = UUID.randomUUID().toString(),
    val kind: FilterKind = FilterKind.Bell,
    val frequency: Float = 1000f,
    val gain: Float = 0f,
    val q: Float = 1f,
)

/** Graphic (10 or 32 band) and parametric equalizer plus a bass-boost shelf. */
class Equalizer(private val prefs: SharedPreferences, private val onChange: (Equalizer) -> Unit) {
    var mode by mutableStateOf(loadMode())
        private set
    var gains10 by mutableStateOf(loadGains("eq.gains", 10) ?: EqPreset.flat.gains.toList())
        private set
    var gains32 by mutableStateOf(loadGains("eq.gains32", 32) ?: interpolate(gains10))
        private set
    var parametric by mutableStateOf(loadParametric() ?: defaultParametric())
        private set
    var preamp by mutableStateOf(prefs.getFloat("eq.preamp", 0f))
        private set
    var bassBoost by mutableStateOf(prefs.getFloat("eq.bass", 0f))
        private set
    var isEnabled by mutableStateOf(prefs.getBoolean("eq.enabled", true))
        private set
    var presetName by mutableStateOf(prefs.getString("eq.preset", null) ?: EqPreset.flat.name)
        private set

    /** Bands of the current graphic mode. */
    val frequencies: List<Float> get() = if (mode == EqMode.Graphic32) frequencies32 else frequencies10
    val gains: List<Float> get() = if (mode == EqMode.Graphic32) gains32 else gains10

    /** One slot per band, the last one for bass boost. */
    fun filters(): List<FilterSpec> {
        val bands = when (mode) {
            EqMode.Graphic10 -> frequencies10.mapIndexed { i, f -> FilterSpec(FilterKind.Bell, f, gains10[i], q10) }
            EqMode.Graphic32 -> frequencies32.mapIndexed { i, f -> FilterSpec(FilterKind.Bell, f, gains32[i], q32) }
            EqMode.Parametric -> parametric.map { FilterSpec(it.kind, it.frequency, it.gain, it.q) }
        }
        return bands + FilterSpec(FilterKind.LowShelf, 90f, bassBoost, 0.7f)
    }

    fun changeMode(value: EqMode) = update { mode = value }

    fun setGain(band: Int, gain: Float) = update {
        val value = gain.coerceIn(-MAX_GAIN, MAX_GAIN)
        if (mode == EqMode.Graphic32) {
            gains32 = gains32.mapIndexed { i, g -> if (i == band) value else g }
        } else {
            gains10 = gains10.mapIndexed { i, g -> if (i == band) value else g }
        }
        presetName = CUSTOM
    }

    fun apply(preset: EqPreset) = update {
        gains10 = preset.gains.toList()
        gains32 = interpolate(gains10)
        preamp = preset.suggestedPreamp
        presetName = preset.name
    }

    fun reset() {
        if (mode == EqMode.Parametric) {
            update {
                parametric = defaultParametric()
                preamp = 0f
                bassBoost = 0f
            }
        } else {
            apply(EqPreset.flat)
            changeBassBoost(0f)
        }
    }

    fun updateBand(band: ParametricBand) = update {
        val safe = band.copy(
            frequency = band.frequency.coerceIn(MIN_FREQUENCY, MAX_FREQUENCY),
            gain = band.gain.coerceIn(-MAX_GAIN, MAX_GAIN),
            q = band.q.coerceIn(MIN_Q, MAX_Q),
        )
        parametric = parametric.map { if (it.id == band.id) safe else it }
    }

    fun addBand() {
        if (parametric.size < MAX_PARAMETRIC) update { parametric = parametric + ParametricBand() }
    }

    fun removeBand(id: String) = update { parametric = parametric.filter { it.id != id } }

    fun changePreamp(value: Float) = update { preamp = value.coerceIn(-MAX_GAIN, MAX_GAIN) }

    fun changeBassBoost(value: Float) = update { bassBoost = value.coerceIn(0f, MAX_GAIN) }

    fun changeEnabled(on: Boolean) = update { isEnabled = on }

    private inline fun update(change: () -> Unit) {
        change()
        onChange(this)
        save()
    }

    private fun save() {
        val bands = JSONArray()
        for (b in parametric) {
            bands.put(
                JSONObject()
                    .put("kind", b.kind.name)
                    .put("frequency", b.frequency.toDouble())
                    .put("gain", b.gain.toDouble())
                    .put("q", b.q.toDouble())
            )
        }
        prefs.edit()
            .putString("eq.mode", mode.name)
            .putString("eq.gains", gains10.joinToString(","))
            .putString("eq.gains32", gains32.joinToString(","))
            .putString("eq.parametric", bands.toString())
            .putFloat("eq.preamp", preamp)
            .putFloat("eq.bass", bassBoost)
            .putBoolean("eq.enabled", isEnabled)
            .putString("eq.preset", presetName)
            .apply()
    }

    private fun loadMode(): EqMode {
        val saved = prefs.getString("eq.mode", null)
        return EqMode.entries.firstOrNull { it.name == saved } ?: EqMode.Graphic10
    }

    private fun loadGains(key: String, count: Int): List<Float>? =
        prefs.getString(key, null)?.split(",")?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == count }

    private fun loadParametric(): List<ParametricBand>? = runCatching {
        val array = JSONArray(prefs.getString("eq.parametric", null) ?: return null)
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            ParametricBand(
                kind = FilterKind.entries.firstOrNull { it.name == o.getString("kind") } ?: FilterKind.Bell,
                frequency = o.getDouble("frequency").toFloat(),
                gain = o.getDouble("gain").toFloat(),
                q = o.getDouble("q").toFloat(),
            )
        }
    }.getOrNull()

    companion object {
        const val MAX_GAIN = 12f
        const val MIN_FREQUENCY = 20f
        const val MAX_FREQUENCY = 20000f
        const val MIN_Q = 0.1f
        const val MAX_Q = 10f
        const val MAX_PARAMETRIC = 8
        const val CUSTOM = "Custom"

        val frequencies10 = listOf(32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
        val frequencies32 = listOf(
            16f, 20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f, 250f, 315f, 400f, 500f,
            630f, 800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f,
            12500f, 16000f, 20000f,
        )
        private val q10 = Biquad.qForBandwidth(1.0)
        private val q32 = Biquad.qForBandwidth(1.0 / 3)

        private fun defaultParametric() = listOf(
            ParametricBand(kind = FilterKind.LowShelf, frequency = 100f, q = 0.7f),
            ParametricBand(kind = FilterKind.Bell, frequency = 1000f, q = 1f),
            ParametricBand(kind = FilterKind.HighShelf, frequency = 8000f, q = 0.7f),
        )

        /** Spreads 10-band gains across the 32 bands (linear in log-frequency). */
        fun interpolate(g10: List<Float>): List<Float> = frequencies32.map { f ->
            when {
                f <= frequencies10.first() -> g10.first()
                f >= frequencies10.last() -> g10.last()
                else -> {
                    val i = frequencies10.indexOfLast { it <= f }
                    val lo = log2(frequencies10[i])
                    val hi = log2(frequencies10[i + 1])
                    g10[i] + (g10[i + 1] - g10[i]) * (log2(f) - lo) / (hi - lo)
                }
            }
        }

        fun label(frequency: Float): String {
            val value = if (frequency >= 1000) frequency / 1000 else frequency
            val suffix = if (frequency >= 1000) "K" else ""
            val text = if (value % 1f == 0f) value.toInt().toString()
            else String.format(Locale.US, "%.2f", value).trimEnd('0')
            return text + suffix
        }
    }
}
