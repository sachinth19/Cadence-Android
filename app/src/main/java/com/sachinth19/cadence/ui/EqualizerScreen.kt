package com.sachinth19.cadence.ui

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.audio.Biquad
import com.sachinth19.cadence.audio.EqMode
import com.sachinth19.cadence.audio.EqPreset
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.FilterKind
import com.sachinth19.cadence.audio.ParametricBand
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private val faderHeight = 190.dp

private fun number(pattern: String, value: Float) = String.format(Locale.US, pattern, value)

/** A rack-mount unit on the Retro Deck, a clean panel otherwise. */
@Composable
fun EqualizerScreen() {
    val ui = LocalUi.current
    val eq = LocalEqualizer.current
    val pal = LocalPalette.current
    Column(
        Modifier
            .fillMaxSize()
            .then(if (pal.isRetro) Modifier.brushedMetal() else Modifier.background(pal.background))
            .blockTouches()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pal.isRetro) {
                RetroIconKey(Icons.Filled.KeyboardArrowDown, "Close equalizer", { ui.showEqualizer = false })
                Text("EQUALIZER", Modifier.weight(1f), style = Retro.engraved(15f), maxLines = 1)
                LedKey(if (eq.isEnabled) "ON" else "OFF", eq.isEnabled) { eq.changeEnabled(!eq.isEnabled) }
            } else {
                IconKey(Icons.Filled.KeyboardArrowDown, "Close equalizer", { ui.showEqualizer = false }, size = 30.dp)
                Text(if (pal.isTerminal) "> equalizer" else "Equalizer", Modifier.weight(1f), style = pal.heading.copy(fontSize = 22.sp), maxLines = 1)
                EqSwitch()
            }
            KeyButton("Reset", { eq.reset() })
        }

        Segmented(EqMode.entries, eq.mode, { it.title }) { eq.changeMode(it) }
        SavedPresets(eq)

        Column(
            Modifier
                .fillMaxWidth()
                .alpha(if (eq.isEnabled) 1f else 0.5f)
                .background(pal.eqPanel, RoundedCornerShape(8.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ResponseCurve(eq, Modifier.fillMaxWidth().height(130.dp))
            if (eq.mode == EqMode.Parametric) ParametricPanel(eq) else GraphicPanel(eq)
        }

        if (LocalPlayer.current.bitPerfect) {
            Text(
                "Bit-perfect playback is on, so the equalizer is skipped. You can turn it off in Settings.",
                style = pal.caption, color = if (pal.isRetro) Retro.red else pal.accent,
            )
        }
        LabelledFader(
            "Bass Boost", number("+%.1f dB", eq.bassBoost), eq.bassBoost / Equalizer.MAX_GAIN, eq.isEnabled,
        ) { eq.changeBassBoost((it * Equalizer.MAX_GAIN * 2).roundToInt() / 2f) }
        LabelledFader(
            "Treble", number("%+.1f dB", eq.treble), gainFraction(eq.treble), eq.isEnabled, origin = 0.5f,
        ) { eq.changeTreble(gainAt(it)) }
        if (eq.mode == EqMode.Parametric) {
            LabelledFader(
                "Preamp", number("%+.1f dB", eq.effectivePreamp), gainFraction(eq.effectivePreamp), eq.isEnabled && !eq.autoPreamp, origin = 0.5f,
            ) { eq.changePreamp(gainAt(it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeyButton("Auto Preamp: " + if (eq.autoPreamp) "On" else "Off", { eq.changeAutoPreamp(!eq.autoPreamp) })
            Text(
                "Makes room for boosted bands, so they never distort.", Modifier.weight(1f),
                style = pal.caption, color = if (pal.isRetro) Color.Black.copy(alpha = 0.65f) else pal.secondaryText,
            )
        }
        Text(
            "If loud songs distort, lower the preamp or turn on the limiter.",
            style = pal.caption, color = if (pal.isRetro) Color.Black.copy(alpha = 0.65f) else pal.secondaryText,
        )
    }
}

private fun gainFraction(gain: Float) = ((gain + Equalizer.MAX_GAIN) / (2 * Equalizer.MAX_GAIN)).coerceIn(0f, 1f)

/** Half-decibel steps. */
private fun gainAt(fraction: Float) = ((fraction * 2 - 1) * Equalizer.MAX_GAIN * 2).roundToInt() / 2f

@Composable
private fun LabelledFader(
    title: String,
    value: String,
    fraction: Float,
    enabled: Boolean,
    origin: Float = 0f,
    onMetal: Boolean = true,
    onChange: (Float) -> Unit,
) {
    val pal = LocalPalette.current
    val dark = pal.isRetro && onMetal
    val color = if (dark) Color.Black.copy(alpha = 0.7f) else pal.secondaryText
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(pal.label(title), style = pal.caption.copy(fontWeight = FontWeight.Bold), color = color)
            Text(value, style = pal.caption, color = if (dark) color else pal.text)
        }
        Fader(fraction, onChange, title, enabled = enabled, origin = origin)
    }
}

// Saved presets

/** The user's own presets. Tap one to use it; the pencil changes the one in use. */
@Composable
private fun SavedPresets(eq: Equalizer) {
    val context = LocalContext.current
    var naming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    val correction = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
        }.getOrNull().orEmpty()
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()?.substringBeforeLast('.')?.removeSuffix("ParametricEQ")?.trim().orEmpty()
        if (!eq.importCorrection(name.ifEmpty { "Headphones" }, text)) {
            Toast.makeText(context, "That isn't an AutoEq ParametricEQ file.", Toast.LENGTH_LONG).show()
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (preset in eq.saved) Chip(preset.name, eq.presetName == preset.name) { eq.apply(preset) }
        KeyButton("Save", { naming = true }, icon = Icons.Filled.Add)
        if (eq.saved.any { it.name == eq.presetName }) {
            KeyButton("Edit", { editing = eq.presetName }, icon = Icons.Filled.Edit)
        }
        KeyButton("Headphones", { correction.launch(arrayOf("text/*", "application/octet-stream")) }, icon = Icons.Filled.Headphones)
    }
    if (naming) {
        NameDialog("Save Preset", "", "Save", { naming = false }) { eq.savePreset(it) }
    }
    editing?.let { name ->
        NameDialog("Rename Preset", name, "Rename", { editing = null }, onDelete = { eq.deletePreset(name) }) { eq.renamePreset(name, it) }
    }
}

// Graphic

@Composable
private fun GraphicPanel(eq: Equalizer) {
    val pal = LocalPalette.current
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
        items(EqPreset.all, key = { it.name }) { preset ->
            Chip(preset.name, eq.presetName == preset.name) { eq.apply(preset) }
        }
    }
    val wide = eq.mode == EqMode.Graphic32
    Row(Modifier.fillMaxWidth()) {
        BandFader(pal.label("Pre"), "Preamp", eq.effectivePreamp, eq.isEnabled && !eq.autoPreamp, Modifier.width(34.dp)) { eq.changePreamp(it) }
        Spacer(
            Modifier.padding(horizontal = 4.dp, vertical = 18.dp).width(1.dp).height(faderHeight)
                .background(pal.secondaryText.copy(alpha = 0.3f))
        )
        Row(Modifier.weight(1f).then(if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
            eq.frequencies.forEachIndexed { i, frequency ->
                val label = Equalizer.label(frequency)
                BandFader(
                    label, "$label hertz", eq.gains[i], eq.isEnabled,
                    if (wide) Modifier.width(34.dp) else Modifier.weight(1f),
                ) { eq.setGain(i, it) }
            }
        }
    }
}

@Composable
private fun BandFader(
    label: String,
    description: String,
    value: Float,
    enabled: Boolean,
    modifier: Modifier,
    onChange: (Float) -> Unit,
) {
    val pal = LocalPalette.current
    val small = pal.caption.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            if (value == 0f) "0" else number("%+.1f", value).removeSuffix(".0"),
            style = if (pal.isRetro) small.glow(Retro.amber, 2f) else small, color = if (pal.isRetro) Retro.amber else pal.secondaryText,
            maxLines = 1, softWrap = false,
        )
        VerticalFader(value, description, enabled, faderHeight, onChange)
        Text(label, style = small, color = if (pal.isRetro) Retro.cream.copy(alpha = 0.75f) else pal.secondaryText, maxLines = 1, softWrap = false)
    }
}

/** A vertical fader centred on 0 dB, moving in half-decibel steps. */
@Composable
private fun VerticalFader(value: Float, description: String, enabled: Boolean, height: Dp, onChange: (Float) -> Unit) {
    val pal = LocalPalette.current
    val change by rememberUpdatedState(onChange)
    val input = if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragStart = { change(gainAt(1 - (it.y / size.height).coerceIn(0f, 1f))) },
        ) { event, _ ->
            event.consume()
            change(gainAt(1 - (event.position.y / size.height).coerceIn(0f, 1f)))
        }
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value, -Equalizer.MAX_GAIN..Equalizer.MAX_GAIN)
                if (enabled) setProgress {
                    change(it)
                    true
                }
            }
            .then(input)
    ) {
        val cx = size.width / 2
        val y = size.height * (1 - gainFraction(value))
        val zero = size.height / 2
        val tick = if (pal.isRetro) Retro.cream else pal.secondaryText
        for (i in 0..8) {
            val w = if (i == 4) min(26.dp.toPx(), size.width) else min(18.dp.toPx(), size.width * 0.7f)
            drawRect(tick.copy(alpha = if (i == 4) 0.5f else 0.18f), Offset(cx - w / 2, size.height * i / 8), Size(w, 1.dp.toPx()))
        }
        val track = 5.dp.toPx()
        drawRoundRect(
            if (pal.isRetro) Color.Black else tick.copy(alpha = 0.25f),
            Offset(cx - track / 2, 0f), Size(track, size.height), CornerRadius(track / 2),
        )
        drawRect(pal.accent, Offset(cx - 1.5.dp.toPx(), min(y, zero)), Size(3.dp.toPx(), abs(zero - y)))
        if (pal.isRetro) {
            val w = min(26.dp.toPx(), size.width - 2.dp.toPx())
            val h = 15.dp.toPx()
            drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(cx - w / 2, y - h / 2 + 2.dp.toPx()), Size(w, h), CornerRadius(3.dp.toPx()))
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0.96f, 0.96f, 0.96f), Color(0.6f, 0.6f, 0.6f), Color(0.85f, 0.85f, 0.85f)), y - h / 2, y + h / 2),
                Offset(cx - w / 2, y - h / 2), Size(w, h), CornerRadius(3.dp.toPx()),
            )
            drawRect(Color.Black.copy(alpha = 0.7f), Offset(cx - w / 2, y - 0.75.dp.toPx()), Size(w, 1.5.dp.toPx()))
        } else {
            val r = min(8.dp.toPx(), size.width / 2)
            drawCircle(Color.Black.copy(alpha = 0.3f), r, Offset(cx, y + 1.dp.toPx()))
            drawCircle(Color.White, r, Offset(cx, y))
        }
    }
}

// Parametric

@Composable
private fun ParametricPanel(eq: Equalizer) {
    val pal = LocalPalette.current
    for (band in eq.parametric) ParametricRow(eq, band)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        KeyButton("Add Band", { eq.addBand() }, icon = Icons.Filled.Add, enabled = eq.parametric.size < Equalizer.MAX_PARAMETRIC)
        Spacer(Modifier.weight(1f))
        Text("${eq.parametric.size} of ${Equalizer.MAX_PARAMETRIC} bands", style = pal.caption, color = pal.secondaryText)
    }
}

private val frequencyOctaves = log2(Equalizer.MAX_FREQUENCY / Equalizer.MIN_FREQUENCY)
private val qOctaves = log2(Equalizer.MAX_Q / Equalizer.MIN_Q)

@Composable
private fun ParametricRow(eq: Equalizer, band: ParametricBand) {
    val pal = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(pal.text.copy(alpha = 0.05f), RoundedCornerShape(6.dp))
            .padding(start = 10.dp, end = 10.dp, bottom = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Segmented(FilterKind.entries, band.kind, { it.title }, Modifier.weight(1f)) { eq.updateBand(band.copy(kind = it)) }
            IconKey(Icons.Filled.Close, "Remove band", { eq.removeBand(band.id) }, tint = pal.secondaryText, size = 18.dp)
        }
        LabelledFader(
            "Frequency",
            if (band.frequency >= 1000) number("%.2f kHz", band.frequency / 1000) else number("%.0f Hz", band.frequency),
            log2(band.frequency / Equalizer.MIN_FREQUENCY) / frequencyOctaves, eq.isEnabled, onMetal = false,
        ) { eq.updateBand(band.copy(frequency = (Equalizer.MIN_FREQUENCY * 2f.pow(it * frequencyOctaves)).roundToInt().toFloat())) }
        if (band.kind.usesGain) {
            LabelledFader("Gain", number("%+.1f dB", band.gain), gainFraction(band.gain), eq.isEnabled, origin = 0.5f, onMetal = false) {
                eq.updateBand(band.copy(gain = gainAt(it)))
            }
        }
        LabelledFader("Q", number("%.2f", band.q), log2(band.q / Equalizer.MIN_Q) / qOctaves, eq.isEnabled, onMetal = false) {
            eq.updateBand(band.copy(q = Equalizer.MIN_Q * 2f.pow(it * qOctaves)))
        }
    }
}

// Response curve

/** The combined response of every band and the bass boost, computed from the filters in use. */
@Composable
private fun ResponseCurve(eq: Equalizer, modifier: Modifier) {
    val pal = LocalPalette.current
    val measurer = rememberTextMeasurer()
    val filters = eq.filters()
    val response = remember(filters) {
        val biquads = filters.mapNotNull { Biquad.of(it, CURVE_RATE) }
        FloatArray(CURVE_STEPS + 1) { i ->
            val frequency = 20.0 * 1000.0.pow(i.toDouble() / CURVE_STEPS)
            biquads.sumOf { it.responseDb(frequency, CURVE_RATE) }.toFloat()
        }
    }
    val shape = RoundedCornerShape(6.dp)
    Canvas(modifier.clip(shape).background(Color.Black.copy(alpha = if (pal.isDark) 0.3f else 0.04f))) {
        val range = 15f
        val grid = if (pal.isRetro) Retro.cream else pal.secondaryText
        fun x(frequency: Float) = log10(frequency / 20f) / 3f * size.width
        fun y(db: Float) = size.height / 2 - db.coerceIn(-range, range) / range * size.height / 2

        for (f in listOf(50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f)) {
            drawLine(grid.copy(alpha = 0.15f), Offset(x(f), 0f), Offset(x(f), size.height))
        }
        for (db in listOf(-12f, -6f, 6f, 12f)) {
            drawLine(grid.copy(alpha = 0.12f), Offset(0f, y(db)), Offset(size.width, y(db)))
        }
        drawLine(grid.copy(alpha = 0.35f), Offset(0f, y(0f)), Offset(size.width, y(0f)), 1.dp.toPx())
        for ((f, label) in listOf(100f to "100", 1000f to "1k", 10000f to "10k")) {
            centeredText(
                measurer, label, TextStyle(fontSize = 8.sp, color = grid.copy(alpha = 0.7f)),
                Offset(x(f) + 11.dp.toPx(), size.height - 8.dp.toPx()),
            )
        }

        val curve = Path()
        val fill = Path().apply { moveTo(0f, y(0f)) }
        response.forEachIndexed { i, db ->
            val px = size.width * i / CURVE_STEPS
            if (i == 0) curve.moveTo(px, y(db)) else curve.lineTo(px, y(db))
            fill.lineTo(px, y(db))
        }
        fill.lineTo(size.width, y(0f))
        fill.close()
        drawPath(fill, pal.accent.copy(alpha = 0.15f))
        drawPath(curve, pal.accent, style = Stroke(2.dp.toPx()))
    }
}

private const val CURVE_STEPS = 180
private const val CURVE_RATE = 48000.0
