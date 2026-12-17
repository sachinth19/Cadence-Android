package com.sachinth19.cadence.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.sachinth19.cadence.CadenceApp
import com.sachinth19.cadence.R
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.Player
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.Library

enum class AppTheme(val title: String) { Dark("Dark"), Light("Light"), Automatic("Automatic"), Paper("Paper"), Retro("Retro") }

/** How buttons, cards and letters are made. */
enum class Look { Plain, Paper, Retro }

/** The colour of switches, sliders and the song that is playing. [Theme] is each theme's own. */
enum class AccentChoice(val title: String, val color: Color?) {
    Theme("Theme's Own", null),
    Blue("Blue", Color(0xFF0A85FF)),
    Purple("Purple", Color(0xFFB052DE)),
    Pink("Pink", Color(0xFFFF389E)),
    Red("Red", Color(0xFFFF453B)),
    Orange("Orange", Color(0xFFFF9E0A)),
    Yellow("Yellow", Color(0xFFFFD60A)),
    Green("Green", Color(0xFF33D64A)),
    Teal("Teal", Color(0xFF40C7D9)),
}

/** Comes with the app, so it looks the same whatever the phone's own font is. */
val appFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

val monoFont = FontFamily(Font(R.font.share_tech_mono))
val handFont = FontFamily(Font(R.font.patrick_hand))

/** Colours of the Retro theme. */
object Retro {
    val amber = Color(1.0f, 0.72f, 0.24f)
    val lcdGreen = Color(0.55f, 1.0f, 0.62f)
    val red = Color(0.85f, 0.12f, 0.06f)
    val cream = Color(0xFFF6EAD3)
    val ink = Color(0xFF1F150C)

    /** Dark stained wood, from top to bottom. */
    val wood = listOf(Color(0xFF5A3A21), Color(0xFF352010))

    /** Brushed aluminium keys. */
    val metal = listOf(Color(0xFFF2F1EE), Color(0xFFB4B2AD))

    private val condensed = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Black))

    fun display(size: Float) = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Black, fontFamily = condensed)

    fun lcd(size: Float) = TextStyle(fontSize = size.sp, fontFamily = monoFont)
}

/** Glowing display text. */
fun TextStyle.glow(color: Color, radius: Float = 3f): TextStyle =
    copy(color = color, shadow = Shadow(color.copy(alpha = 0.75f), blurRadius = radius * 4))

/** Colours and type of a page. */
class Palette(
    val isDark: Boolean,
    val background: Color,
    /** Groups of settings, text fields and other raised areas. */
    val card: Color,
    /** Panels that slide up. */
    val sheet: Color,
    val text: Color,
    val secondaryText: Color,
    val accent: Color,
    /** Laid over the blurred page behind bars. */
    val glass: Color,
    val look: Look = Look.Plain,
) {
    val isPaper get() = look == Look.Paper
    val isRetro get() = look == Look.Retro

    val list = when (look) {
        Look.Plain -> TextStyle(fontSize = 16.sp, fontFamily = appFont, letterSpacing = (-0.2).sp)
        Look.Paper -> TextStyle(fontSize = 19.sp, fontFamily = handFont)
        Look.Retro -> TextStyle(fontSize = 16.sp, fontFamily = monoFont)
    }
    val heading = when (look) {
        Look.Plain -> TextStyle(fontSize = 32.sp, fontFamily = appFont, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, color = text)
        Look.Paper -> TextStyle(fontSize = 40.sp, fontFamily = handFont, color = text)
        Look.Retro -> Retro.display(32f).glow(accent, 3f)
    }
    val title = when (look) {
        Look.Plain -> TextStyle(fontSize = 21.sp, fontFamily = appFont, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, color = text)
        Look.Paper -> TextStyle(fontSize = 27.sp, fontFamily = handFont, color = text)
        Look.Retro -> Retro.display(22f).copy(color = text)
    }
    val caption = when (look) {
        Look.Plain -> TextStyle(fontSize = 13.sp, fontFamily = appFont)
        Look.Paper -> TextStyle(fontSize = 15.sp, fontFamily = handFont)
        Look.Retro -> TextStyle(fontSize = 13.sp, fontFamily = monoFont)
    }

    /** A size that looks the same in every theme; handwriting runs small. */
    fun sp(size: Int) = if (isPaper) (size * 1.18f).sp else size.sp

    val line = text.copy(alpha = 0.1f)
    /** Quiet buttons and unselected chips. */
    val fill = text.copy(alpha = if (isDark) 0.13f else 0.07f)

    /** White on a darkened cover, whatever the theme. */
    fun onCover(accent: Color = Color.White) = Palette(
        isDark = true, background = Color.Black, card = Color.White.copy(alpha = 0.12f), sheet = sheet,
        text = if (isPaper) text else Color.White, secondaryText = Color.White.copy(alpha = 0.7f), accent = accent,
        glass = Color.Black.copy(alpha = 0.3f), look = look,
    )

    /** The same theme on a page of the cover's own colour. */
    fun tinted(page: Color) = Palette(
        isDark = isDark, background = page,
        card = card, sheet = sheet, text = text, secondaryText = text.copy(alpha = 0.66f), accent = accent,
        glass = page.copy(alpha = 0.6f), look = look,
    )

    companion object {
        fun of(theme: AppTheme, systemDark: Boolean, accent: Color?): Palette = when (theme) {
            AppTheme.Dark -> plain(true, accent)
            AppTheme.Light -> plain(false, accent)
            AppTheme.Automatic -> plain(systemDark, accent)
            AppTheme.Paper -> Palette(
                isDark = true, background = Color(0xFF1C1E22), card = Color(0xFF24272C), sheet = Color(0xFF23262B),
                text = Color(0xFFEFEADC), secondaryText = Color(0xFFB3AFA1), accent = accent ?: Color(0xFFFF8468),
                glass = Color(0xFF23262B).copy(alpha = 0.9f), look = Look.Paper,
            )
            AppTheme.Retro -> Palette(
                isDark = true, background = Color(0xFF1D130B), card = Color(0xFF2B1C11), sheet = Color(0xFF26180D),
                text = Retro.cream, secondaryText = Color(0xFFBFAE93), accent = accent ?: Retro.amber,
                glass = Color(0xFF26180D).copy(alpha = 0.9f), look = Look.Retro,
            )
        }

        private fun plain(dark: Boolean, accent: Color?): Palette = if (dark) {
            Palette(
                isDark = true, background = Color.Black, card = Color(0xFF1B1B1E), sheet = Color(0xFF161618),
                text = Color.White, secondaryText = Color(0xFF9A9AA0), accent = accent ?: Color.White,
                glass = Color(0xFF1E1E22).copy(alpha = 0.6f),
            )
        } else {
            Palette(
                isDark = false, background = Color.White, card = Color(0xFFF1F1F5), sheet = Color(0xFFFAFAFC),
                text = Color(0xFF0B0B0D), secondaryText = Color(0xFF67676E), accent = accent ?: Color(0xFF0B0B0D),
                glass = Color(0xFFF8F8FA).copy(alpha = 0.66f),
            )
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

/** The chosen theme's own colours, whatever page this is called from. */
@Composable
fun themePalette(): Palette {
    val ui = LocalUi.current
    val systemDark = isSystemInDarkTheme()
    return remember(ui.theme, ui.accent, systemDark) { Palette.of(ui.theme, systemDark, ui.accent.color) }
}

private fun typography(look: Look): Typography {
    val base = Typography()
    val font = when (look) {
        Look.Plain -> appFont
        Look.Paper -> handFont
        Look.Retro -> monoFont
    }
    val more = if (look == Look.Paper) 2 else 0
    return base.copy(
        headlineSmall = base.headlineSmall.copy(fontFamily = font, fontSize = (21 + more * 2).sp, fontWeight = FontWeight.Bold),
        bodyLarge = base.bodyLarge.copy(fontFamily = font),
        bodyMedium = base.bodyMedium.copy(fontFamily = font, fontSize = (15 + more).sp),
        bodySmall = base.bodySmall.copy(fontFamily = font),
        labelLarge = base.labelLarge.copy(fontFamily = font, fontSize = (15 + more).sp),
    )
}

@Composable
fun CadenceTheme(content: @Composable () -> Unit) {
    val palette = themePalette()
    val base = if (palette.isDark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = palette.accent,
        onPrimary = onAccent(palette),
        background = palette.background,
        onBackground = palette.text,
        surface = palette.background,
        onSurface = palette.text,
        onSurfaceVariant = palette.secondaryText,
        surfaceVariant = palette.card,
        surfaceContainerLow = palette.sheet,
        surfaceContainer = palette.sheet,
        surfaceContainerHigh = palette.sheet,
        surfaceContainerHighest = palette.card,
        outline = palette.secondaryText,
        outlineVariant = palette.secondaryText.copy(alpha = 0.3f),
    )
    MaterialTheme(colorScheme = colors, typography = typography(palette.look)) {
        ProvidePalette(palette, content)
    }
}

/** Uses [palette] for everything inside. */
@Composable
fun ProvidePalette(palette: Palette, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalPalette provides palette,
    LocalContentColor provides palette.text,
    LocalTextStyle provides palette.list.copy(color = palette.text),
    content = content,
)
