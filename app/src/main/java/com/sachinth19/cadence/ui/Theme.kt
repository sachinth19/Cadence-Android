package com.sachinth19.cadence.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.CadenceApp
import com.sachinth19.cadence.R
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.Player
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.Library
import kotlin.math.roundToInt

enum class AppTheme(val title: String) {
    Paper("Paper"),
    PitchBlack("Pitch Black"),
    Retro("Retro"),
    Normal("Normal"),
    Synthwave("Synthwave"),
    Terminal("Terminal"),
}

/** User-chosen accent colour; [Theme] keeps each theme's own. */
enum class AccentChoice(val title: String, val color: Color?) {
    Theme("Theme Default", null),
    Blue("Blue", Color(0xFF0A85FF)),
    Purple("Purple", Color(0xFFB052DE)),
    Pink("Pink", Color(0xFFFF389E)),
    Red("Red", Color(0xFFFF453B)),
    Orange("Orange", Color(0xFFFF9E0A)),
    Yellow("Yellow", Color(0xFFFFD60A)),
    Green("Green", Color(0xFF33D64A)),
    Teal("Teal", Color(0xFF40C7D9)),
    Graphite("Graphite", Color(0xFF999999)),
}

/** Fonts that come with the app, so they look the same whatever the phone's own font is. */
val monoFont = FontFamily(Font(R.font.share_tech_mono))
val handFont = FontFamily(Font(R.font.patrick_hand))

/** Colours and type of the Retro theme. */
object Retro {
    val amber = Color(1.0f, 0.70f, 0.18f)
    val lcdGreen = Color(0.55f, 1.0f, 0.62f)
    val red = Color(0.85f, 0.12f, 0.06f)
    val cream = Color(0.96f, 0.92f, 0.80f)
    val screen = Color(0.075f, 0.068f, 0.062f)
    val sidebar = Color(0.105f, 0.088f, 0.072f)
    val walnutDark = Color(0.20f, 0.11f, 0.055f)
    val walnutLight = Color(0.42f, 0.25f, 0.13f)
    val ink = Color(0.12f, 0.15f, 0.45f)

    private val condensed = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Black))

    fun lcd(size: Float) =
        TextStyle(fontSize = size.sp, fontFamily = monoFont)

    fun display(size: Float) = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Black, fontFamily = condensed)

    fun handwriting(size: Float) = TextStyle(fontSize = size.sp, fontFamily = handFont)

    /** Text stamped into a metal faceplate. */
    fun engraved(size: Float = 8.5f) = TextStyle(
        fontSize = size.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.12f.emOf(size),
        color = Color.Black.copy(alpha = 0.62f),
        shadow = Shadow(Color.White.copy(alpha = 0.55f), Offset(0f, 1.5f), 0f),
    )

    private fun Float.emOf(size: Float) = (this * size).sp
}

/** Glowing LCD, LED or neon text. */
fun TextStyle.glow(color: Color, radius: Float = 3f): TextStyle =
    copy(color = color, shadow = if (radius > 0) Shadow(color.copy(alpha = 0.75f), blurRadius = radius * 4) else null)

class Palette(
    val theme: AppTheme,
    val isDark: Boolean,
    val background: Color,
    val sidebar: Color,
    val text: Color,
    val secondaryText: Color,
    val accent: Color,
    val numbers: Color,
    val list: TextStyle,
    val heading: TextStyle,
    /** Glow radius for accent text (0 = none). */
    val glow: Float,
    val buttonFill: Color,
    val buttonText: Color,
    val bar: Brush,
    val barLine: Color,
    /** Colours across the visualizer, left to right. */
    val visualizer: List<Color>,
    val eqPanel: Color,
) {
    val isPaper get() = theme == AppTheme.Paper
    val isRetro get() = theme == AppTheme.Retro
    val isTerminal get() = theme == AppTheme.Terminal
    val isSynthwave get() = theme == AppTheme.Synthwave

    /** Small labels: monospaced where the theme is. */
    val caption = list.copy(fontSize = if (theme == AppTheme.Paper) 14.sp else if (list.fontFamily == monoFont) 12.sp else 11.sp)

    val buttonShape: Shape
        get() = when (theme) {
            AppTheme.Retro -> RoundedCornerShape(4.dp)
            AppTheme.Terminal -> RectangleShape
            else -> CircleShape
        }

    /** Section names are in capitals on the deck, e.g. "PLAY". */
    fun label(text: String) = if (isRetro) text.uppercase() else text

    /** Page titles: "> songs" style prompt in Terminal. */
    fun title(text: String) = when (theme) {
        AppTheme.Retro -> text.uppercase()
        AppTheme.Terminal -> "> $text"
        else -> text
    }

    /** This theme on top of a darkened cover, with light text and the cover's own accent. */
    fun onCover(text: Color, accent: Color) = Palette(
        theme = theme, isDark = true,
        background = background, sidebar = sidebar,
        text = text, secondaryText = text.copy(alpha = 0.72f),
        accent = accent, numbers = accent,
        list = list,
        heading = if (glow > 0) heading.glow(accent, glow) else heading.copy(color = text), glow = glow,
        buttonFill = accent, buttonText = if (accent.luminance() > 0.34f) Color.Black else Color.White,
        bar = bar, barLine = barLine,
        visualizer = listOf(accent), eqPanel = text.copy(alpha = 0.1f),
    )

    fun visualizerColor(index: Int, count: Int): Color {
        if (visualizer.size < 2 || count < 2) return visualizer.first()
        return visualizer[(index.toFloat() / (count - 1) * (visualizer.size - 1)).roundToInt()]
    }

    companion object {
        private fun gray(value: Float) = Color(value, value, value)

        private fun type(size: Float, family: FontFamily = FontFamily.Default, weight: FontWeight = FontWeight.Normal) =
            TextStyle(fontSize = size.sp, fontFamily = family, fontWeight = weight)

        fun of(theme: AppTheme, systemDark: Boolean, customAccent: Color?): Palette = when (theme) {
            AppTheme.Retro -> {
                val accent = customAccent ?: Retro.amber
                Palette(
                    theme = theme, isDark = true,
                    background = Retro.screen, sidebar = Retro.sidebar,
                    text = Retro.cream, secondaryText = Retro.cream.copy(alpha = 0.6f),
                    accent = accent, numbers = Retro.lcdGreen.copy(alpha = 0.8f),
                    list = type(15f, monoFont),
                    heading = Retro.display(26f).glow(accent, 4f), glow = 3f,
                    buttonFill = gray(0.85f), buttonText = Color.Black,
                    bar = SolidColor(Retro.screen), barLine = Color.Black,
                    visualizer = listOf(Retro.lcdGreen, Retro.amber, Retro.red), eqPanel = gray(0.09f),
                )
            }
            AppTheme.PitchBlack -> Palette(
                theme = theme, isDark = true,
                background = Color.Black, sidebar = Color.Black,
                text = gray(0.93f), secondaryText = gray(0.55f),
                accent = customAccent ?: Color.White, numbers = gray(0.5f),
                list = type(14f),
                heading = type(26f, weight = FontWeight.Bold).copy(color = gray(0.93f)), glow = 0f,
                buttonFill = Color.White, buttonText = Color.Black,
                bar = SolidColor(Color.Black), barLine = Color.White.copy(alpha = 0.1f),
                visualizer = listOf(customAccent ?: Color.White), eqPanel = gray(0.06f),
            )
            AppTheme.Normal -> {
                val accent = customAccent ?: if (systemDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
                val text = if (systemDark) gray(0.95f) else gray(0.1f)
                Palette(
                    theme = theme, isDark = systemDark,
                    background = if (systemDark) gray(0.11f) else Color.White,
                    sidebar = if (systemDark) gray(0.15f) else gray(0.965f),
                    text = text, secondaryText = text.copy(alpha = 0.6f),
                    accent = accent, numbers = text.copy(alpha = 0.6f),
                    list = type(14f),
                    heading = type(26f, weight = FontWeight.Bold).copy(color = text), glow = 0f,
                    buttonFill = accent, buttonText = Color.White,
                    bar = SolidColor(if (systemDark) gray(0.15f) else gray(0.965f)),
                    barLine = text.copy(alpha = 0.1f),
                    visualizer = listOf(accent), eqPanel = text.copy(alpha = 0.06f),
                )
            }
            AppTheme.Synthwave -> {
                val pink = Color(1.0f, 0.22f, 0.62f)
                val cyan = Color(0.25f, 0.92f, 1.0f)
                val purple = Color(0.62f, 0.32f, 1.0f)
                val accent = customAccent ?: pink
                Palette(
                    theme = theme, isDark = true,
                    background = Color(0.075f, 0.03f, 0.13f), sidebar = Color(0.10f, 0.035f, 0.17f),
                    text = Color(0.98f, 0.92f, 1.0f), secondaryText = Color(0.72f, 0.62f, 0.95f),
                    accent = accent, numbers = cyan,
                    list = type(14f),
                    heading = type(28f, weight = FontWeight.Black).copy(fontStyle = FontStyle.Italic).glow(accent, 6f),
                    glow = 6f,
                    buttonFill = accent, buttonText = Color.White,
                    bar = Brush.verticalGradient(listOf(Color(0.16f, 0.04f, 0.26f), Color(0.05f, 0.02f, 0.12f))),
                    barLine = pink,
                    visualizer = listOf(pink, purple, cyan), eqPanel = Color(0.05f, 0.02f, 0.10f),
                )
            }
            AppTheme.Terminal -> {
                val green = Color(0.25f, 1.0f, 0.45f)
                val accent = customAccent ?: green
                Palette(
                    theme = theme, isDark = true,
                    background = Color(0.0f, 0.035f, 0.012f), sidebar = Color(0.0f, 0.05f, 0.018f),
                    text = green.copy(alpha = 0.92f), secondaryText = green.copy(alpha = 0.6f),
                    accent = accent, numbers = green.copy(alpha = 0.7f),
                    list = type(15f, monoFont),
                    heading = type(25f, monoFont).glow(accent, 3f), glow = 3f,
                    buttonFill = accent, buttonText = Color.Black,
                    bar = SolidColor(Color(0.0f, 0.05f, 0.018f)), barLine = green.copy(alpha = 0.5f),
                    visualizer = listOf(green), eqPanel = Color(0.0f, 0.05f, 0.018f),
                )
            }
            AppTheme.Paper -> {
                val chalk = Color(0xFFEBE6D8)
                val accent = customAccent ?: Color(0xFFFF7D63)
                Palette(
                    theme = theme, isDark = true,
                    background = Color(0xFF1C1E22), sidebar = Color(0xFF23262B),
                    text = chalk, secondaryText = Color(0xFFA9A597),
                    accent = accent, numbers = Color(0xFFF6C667),
                    list = type(18f, handFont),
                    heading = type(32f, handFont).copy(color = chalk), glow = 0f,
                    buttonFill = chalk, buttonText = Color(0xFF1C1E22),
                    bar = SolidColor(Color(0xFF1C1E22)), barLine = chalk.copy(alpha = 0.5f),
                    visualizer = listOf(accent), eqPanel = Color(0xFF23262B),
                )
            }
        }
    }
}

val LocalApp = staticCompositionLocalOf<CadenceApp> { error("No app") }
val LocalPalette = staticCompositionLocalOf<Palette> { error("No palette") }
val LocalPlayer = staticCompositionLocalOf<Player> { error("No player") }
val LocalLibrary = staticCompositionLocalOf<Library> { error("No library") }
val LocalEqualizer = staticCompositionLocalOf<Equalizer> { error("No equalizer") }
val LocalArtwork = staticCompositionLocalOf<Artwork> { error("No artwork") }
val LocalUi = staticCompositionLocalOf<UiState> { error("No UI state") }

/** Dialog titles, text and buttons in the theme's own font. */
private fun typography(family: FontFamily?): Typography {
    val base = Typography()
    if (family == null || family == FontFamily.Default) return base
    return base.copy(
        headlineSmall = base.headlineSmall.copy(fontFamily = family),
        bodyLarge = base.bodyLarge.copy(fontFamily = family),
        bodyMedium = base.bodyMedium.copy(fontFamily = family, fontSize = 16.sp),
        bodySmall = base.bodySmall.copy(fontFamily = family),
        labelLarge = base.labelLarge.copy(fontFamily = family, fontSize = 16.sp),
    )
}

@Composable
fun CadenceTheme(ui: UiState, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val palette = remember(ui.theme, ui.accent, systemDark) { Palette.of(ui.theme, systemDark, ui.accent.color) }
    val base = if (palette.isDark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = palette.accent,
        onPrimary = onAccent(palette),
        background = palette.background,
        onBackground = palette.text,
        surface = palette.background,
        onSurface = palette.text,
        onSurfaceVariant = palette.secondaryText,
        surfaceVariant = palette.sidebar,
        surfaceContainerLow = palette.sidebar,
        surfaceContainer = palette.sidebar,
        surfaceContainerHigh = palette.sidebar,
        surfaceContainerHighest = palette.sidebar,
        outline = palette.secondaryText,
        outlineVariant = palette.secondaryText.copy(alpha = 0.3f),
    )
    MaterialTheme(colorScheme = colors, typography = typography(palette.list.fontFamily)) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalContentColor provides palette.text,
            LocalTextStyle provides palette.list.copy(color = palette.text),
            content = content,
        )
    }
}
