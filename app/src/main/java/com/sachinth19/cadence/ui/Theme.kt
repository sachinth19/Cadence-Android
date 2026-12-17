package com.sachinth19.cadence.ui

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sachinth19.cadence.CadenceApp
import com.sachinth19.cadence.R
import com.sachinth19.cadence.audio.Equalizer
import com.sachinth19.cadence.audio.Player
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.Library

enum class AppTheme(val title: String) { Automatic("Automatic"), Dark("Dark"), Light("Light") }

/** The colour of switches, sliders and the song that is playing. [Theme] is plain white or black. */
enum class AccentChoice(val title: String, val color: Color?) {
    Theme("Plain", null),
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
) {
    val list = TextStyle(fontSize = 16.sp, fontFamily = appFont, letterSpacing = (-0.2).sp)
    val heading = TextStyle(fontSize = 32.sp, fontFamily = appFont, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, color = text)
    val title = TextStyle(fontSize = 21.sp, fontFamily = appFont, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, color = text)
    val caption = TextStyle(fontSize = 13.sp, fontFamily = appFont)

    val line = text.copy(alpha = 0.1f)
    /** Quiet buttons and unselected chips. */
    val fill = text.copy(alpha = if (isDark) 0.13f else 0.07f)

    /** White on a darkened cover, whatever the theme. */
    fun onCover(accent: Color = Color.White) = Palette(
        isDark = true, background = Color.Black, card = Color.White.copy(alpha = 0.12f), sheet = sheet,
        text = Color.White, secondaryText = Color.White.copy(alpha = 0.7f), accent = accent,
        glass = Color.Black.copy(alpha = 0.3f),
    )

    /** The same theme on a page of the cover's own colour. */
    fun tinted(page: Color) = Palette(
        isDark = isDark, background = page,
        card = card, sheet = sheet, text = text, secondaryText = text.copy(alpha = 0.66f), accent = accent,
        glass = page.copy(alpha = 0.6f),
    )

    companion object {
        fun of(dark: Boolean, accent: Color?): Palette = if (dark) {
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

private fun typography(): Typography {
    val base = Typography()
    return base.copy(
        headlineSmall = base.headlineSmall.copy(fontFamily = appFont, fontSize = 21.sp, fontWeight = FontWeight.Bold),
        bodyLarge = base.bodyLarge.copy(fontFamily = appFont),
        bodyMedium = base.bodyMedium.copy(fontFamily = appFont, fontSize = 15.sp),
        bodySmall = base.bodySmall.copy(fontFamily = appFont),
        labelLarge = base.labelLarge.copy(fontFamily = appFont, fontSize = 15.sp),
    )
}

@Composable
fun CadenceTheme(ui: UiState, content: @Composable () -> Unit) {
    val dark = when (ui.theme) {
        AppTheme.Automatic -> isSystemInDarkTheme()
        AppTheme.Dark -> true
        AppTheme.Light -> false
    }
    val palette = remember(dark, ui.accent) { Palette.of(dark, ui.accent.color) }
    val base = if (dark) darkColorScheme() else lightColorScheme()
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
    MaterialTheme(colorScheme = colors, typography = typography()) {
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
