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
import kotlin.math.pow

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
            EqPreset("Dance", 4f, 6f, 5f, 0f, 2f, 3.5f, 5f, 4.5f, 3.5f, 0f),
            EqPreset("Electronic", 4.5f, 4f, 1f, 0f, -2f, 2f, 1f, 1f, 4f, 5f),
            EqPreset("Hip-Hop", 5f, 4.5f, 2f, 3f, -1f, -1f, 1f, -0.5f, 1.5f, 2.5f),
            EqPreset("Jazz", 3f, 2.5f, 1f, 1.5f, -1f, -1f, 0f, 1f, 2f, 3f),
            EqPreset("Late Night", -4f, -2f, 0f, 1.5f, 2f, 2f, 1.5f, 0f, -1.5f, -3f),
            EqPreset("Lo-Fi", 2f, 3f, 2.5f, 1f, 0f, -1f, -2f, -4f, -6f, -8f),
            EqPreset("Loudness", 6f, 4f, 0f, 0f, -2f, 0f, -1f, -5f, 5f, 1f),
            EqPreset("Podcast", -8f, -5f, -1f, 0.5f, 1.5f, 3f, 4f, 3f, 0f, -3f),
            EqPreset("Pop", -1f, 0f, 1.5f, 3f, 4f, 3f, 1.5f, 0f, -1f, -1.5f),
            EqPreset("R&B", 3f, 6.5f, 5f, 1.5f, -2f, -1.5f, 2f, 2.5f, 3f, 3.5f),
            EqPreset("Rock", 5f, 4f, 3f, 1f, -1f, -1f, 1f, 2.5f, 3.5f, 4.5f),
            EqPreset("Small Speakers", -6f, -1f, 4f, 4.5f, 2f, 0f, 1f, 2f, 3f, 2.5f),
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

/** A whole equalizer setup the user saved under a name. */
data class SavedPreset(
    val name: String,
    val mode: EqMode,
    val gains10: List<Float>,
    val gains32: List<Float>,
    val parametric: List<ParametricBand>,
    val preamp: Float,
    val bass: Float,
    val treble: Float,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("mode", mode.name)
        .put("gains10", gains10.joinToString(",")).put("gains32", gains32.joinToString(","))
        .put("parametric", bandsToJson(parametric))
        .put("preamp", preamp.toDouble()).put("bass", bass.toDouble()).put("treble", treble.toDouble())

    companion object {
        fun fromJson(o: JSONObject) = SavedPreset(
            name = o.getString("name"),
            mode = EqMode.entries.first { it.name == o.getString("mode") },
            gains10 = o.getString("gains10").split(",").map { it.toFloat() }.also { require(it.size == 10) },
            gains32 = o.getString("gains32").split(",").map { it.toFloat() }.also { require(it.size == 32) },
            parametric = bandsFromJson(o.getJSONArray("parametric")),
            preamp = o.getDouble("preamp").toFloat(),
            bass = o.getDouble("bass").toFloat(),
            treble = o.getDouble("treble").toFloat(),
        )
    }
}

private fun bandsToJson(bands: List<ParametricBand>) = JSONArray().also { array ->
    for (b in bands) {
        array.put(
            JSONObject()
                .put("kind", b.kind.name)
                .put("frequency", b.frequency.toDouble())
                .put("gain", b.gain.toDouble())
                .put("q", b.q.toDouble())
        )
    }
}

private fun bandsFromJson(array: JSONArray): List<ParametricBand> = List(array.length()) { i ->
    val o = array.getJSONObject(i)
    ParametricBand(
        kind = FilterKind.entries.firstOrNull { it.name == o.getString("kind") } ?: FilterKind.Bell,
        frequency = o.getDouble("frequency").toFloat(),
        gain = o.getDouble("gain").toFloat(),
        q = o.getDouble("q").toFloat(),
    )
}

/** Graphic (10 or 32 band) and parametric equalizer plus bass and treble shelves. */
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
    var treble by mutableStateOf(prefs.getFloat("eq.treble", 0f))
        private set

    /** Lowers the preamp just enough that boosted bands can't clip. */
    var autoPreamp by mutableStateOf(prefs.getBoolean("eq.autoPreamp", false))
        private set
    var saved by mutableStateOf(loadSaved())
        private set
    var isEnabled by mutableStateOf(prefs.getBoolean("eq.enabled", true))
        private set
    var presetName by mutableStateOf(prefs.getString("eq.preset", null) ?: EqPreset.flat.name)
        private set

    /** Bands of the current graphic mode. */
    val frequencies: List<Float> get() = if (mode == EqMode.Graphic32) frequencies32 else frequencies10
    val gains: List<Float> get() = if (mode == EqMode.Graphic32) gains32 else gains10

    /** The preamp in use: the fader's value, or the automatic one. */
    val effectivePreamp: Float get() = if (autoPreamp) -peakGain(filters()) else preamp

    /** One slot per band, the last two for bass and treble. */
    fun filters(): List<FilterSpec> {
        val bands = when (mode) {
            EqMode.Graphic10 -> frequencies10.mapIndexed { i, f -> FilterSpec(FilterKind.Bell, f, gains10[i], q10) }
            EqMode.Graphic32 -> frequencies32.mapIndexed { i, f -> FilterSpec(FilterKind.Bell, f, gains32[i], q32) }
            EqMode.Parametric -> parametric.map { FilterSpec(it.kind, it.frequency, it.gain, it.q) }
        }
        return bands + FilterSpec(FilterKind.LowShelf, 90f, bassBoost, 0.7f) +
            FilterSpec(FilterKind.HighShelf, 9000f, treble, 0.7f)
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
                treble = 0f
                presetName = CUSTOM
            }
        } else {
            apply(EqPreset.flat)
            changeBassBoost(0f)
            changeTreble(0f)
        }
    }

    fun updateBand(band: ParametricBand) = update {
        val safe = band.copy(
            frequency = band.frequency.coerceIn(MIN_FREQUENCY, MAX_FREQUENCY),
            gain = band.gain.coerceIn(-MAX_GAIN, MAX_GAIN),
            q = band.q.coerceIn(MIN_Q, MAX_Q),
        )
        parametric = parametric.map { if (it.id == band.id) safe else it }
        presetName = CUSTOM
    }

    fun addBand() {
        if (parametric.size < MAX_PARAMETRIC) update { parametric = parametric + ParametricBand() }
    }

    fun removeBand(id: String) = update { parametric = parametric.filter { it.id != id } }

    fun changePreamp(value: Float) = update { preamp = value.coerceIn(-MAX_GAIN, MAX_GAIN) }

    fun changeBassBoost(value: Float) = update { bassBoost = value.coerceIn(0f, MAX_GAIN) }

    fun changeTreble(value: Float) = update { treble = value.coerceIn(-MAX_GAIN, MAX_GAIN) }

    fun changeAutoPreamp(on: Boolean) = update { autoPreamp = on }

    // Saved presets

    /** Saves the current setup, replacing a saved preset with the same name. */
    fun savePreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val preset = SavedPreset(trimmed, mode, gains10, gains32, parametric, preamp, bassBoost, treble)
        update {
            saved = saved.filter { it.name != trimmed } + preset
            presetName = trimmed
        }
    }

    fun apply(preset: SavedPreset) = update {
        mode = preset.mode
        gains10 = preset.gains10
        gains32 = preset.gains32
        parametric = preset.parametric
        preamp = preset.preamp
        bassBoost = preset.bass
        treble = preset.treble
        presetName = preset.name
    }

    fun renamePreset(old: String, new: String) {
        val trimmed = new.trim()
        if (trimmed.isEmpty() || saved.any { it.name == trimmed }) return
        update {
            saved = saved.map { if (it.name == old) it.copy(name = trimmed) else it }
            if (presetName == old) presetName = trimmed
        }
    }

    fun deletePreset(name: String) = update { saved = saved.filter { it.name != name } }

    /** Loads a headphone correction from an AutoEq or Equalizer APO file. False if it isn't one. */
    fun importCorrection(name: String, text: String): Boolean {
        val correction = parseAutoEq(text) ?: return false
        update {
            mode = EqMode.Parametric
            parametric = correction.bands.take(MAX_PARAMETRIC)
            preamp = correction.preamp.coerceIn(-30f, MAX_GAIN)
            bassBoost = 0f
            treble = 0f
        }
        savePreset(name)
        return true
    }

    /** Reads every setting again after a backup was restored. */
    fun reload() = update {
        mode = loadMode()
        gains10 = loadGains("eq.gains", 10) ?: gains10
        gains32 = loadGains("eq.gains32", 32) ?: gains32
        parametric = loadParametric() ?: parametric
        preamp = prefs.getFloat("eq.preamp", 0f)
        bassBoost = prefs.getFloat("eq.bass", 0f)
        treble = prefs.getFloat("eq.treble", 0f)
        autoPreamp = prefs.getBoolean("eq.autoPreamp", false)
        saved = loadSaved()
        isEnabled = prefs.getBoolean("eq.enabled", true)
        presetName = prefs.getString("eq.preset", null) ?: CUSTOM
    }

    fun changeEnabled(on: Boolean) = update { isEnabled = on }

    private inline fun update(change: () -> Unit) {
        change()
        onChange(this)
        save()
    }

    private fun save() {
        prefs.edit()
            .putString("eq.mode", mode.name)
            .putString("eq.gains", gains10.joinToString(","))
            .putString("eq.gains32", gains32.joinToString(","))
            .putString("eq.parametric", bandsToJson(parametric).toString())
            .putString("eq.saved", JSONArray(saved.map { it.toJson() }).toString())
            .putFloat("eq.treble", treble)
            .putBoolean("eq.autoPreamp", autoPreamp)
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
        prefs.getString("eq.parametric", null)?.let { bandsFromJson(JSONArray(it)) }
    }.getOrNull()

    private fun loadSaved(): List<SavedPreset> = runCatching {
        val array = JSONArray(prefs.getString("eq.saved", null) ?: "[]")
        List(array.length()) { SavedPreset.fromJson(array.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    companion object {
        const val MAX_GAIN = 12f
        const val MIN_FREQUENCY = 20f
        const val MAX_FREQUENCY = 20000f
        const val MIN_Q = 0.1f
        const val MAX_Q = 10f
        const val MAX_PARAMETRIC = 20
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

        /** The highest boost, in dB, that the filters add up to at any frequency. */
        fun peakGain(filters: List<FilterSpec>): Float {
            val biquads = filters.mapNotNull { Biquad.of(it, 48000.0) }
            val peak = (0..240).maxOf { i ->
                val frequency = 20.0 * 1000.0.pow(i / 240.0)
                biquads.sumOf { it.responseDb(frequency, 48000.0) }
            }
            return max(peak, 0.0).toFloat()
        }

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
