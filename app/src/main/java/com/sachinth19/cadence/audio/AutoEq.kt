package com.sachinth19.cadence.audio

/** A headphone correction: a preamp and a list of filters. */
class Correction(val preamp: Float, val bands: List<ParametricBand>)

private val preampLine = Regex("""^\s*Preamp:\s*(-?[\d.]+)\s*dB""", RegexOption.IGNORE_CASE)
private val filterLine = Regex(
    """^\s*Filter\s*\d*:\s*ON\s+(\w+)\s+Fc\s+([\d.]+)\s*Hz(?:\s+Gain\s+(-?[\d.]+)\s*dB)?(?:\s+Q\s+([\d.]+))?""",
    RegexOption.IGNORE_CASE,
)

/** Reads AutoEq's ParametricEQ.txt, which uses Equalizer APO's format. Null if it has no filters. */
fun parseAutoEq(text: String): Correction? {
    var preamp = 0f
    val bands = mutableListOf<ParametricBand>()
    for (line in text.lineSequence()) {
        preampLine.find(line)?.let { preamp = it.groupValues[1].toFloatOrNull() ?: 0f }
        val (type, frequency, gain, q) = filterLine.find(line)?.destructured ?: continue
        val kind = when (type.uppercase()) {
            "PK", "PEQ" -> FilterKind.Bell
            "LS", "LSC", "LSQ" -> FilterKind.LowShelf
            "HS", "HSC", "HSQ" -> FilterKind.HighShelf
            "LP", "LPQ" -> FilterKind.LowPass
            "HP", "HPQ" -> FilterKind.HighPass
            "NO" -> FilterKind.Notch
            else -> continue
        }
        bands += ParametricBand(
            kind = kind,
            frequency = frequency.toFloatOrNull() ?: continue,
            gain = gain.toFloatOrNull() ?: 0f,
            q = q.toFloatOrNull()?.takeIf { it > 0 } ?: 0.707f,
        )
    }
    return if (bands.isEmpty()) null else Correction(preamp, bands)
}
