package com.sachinth19.cadence.extras

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.drawText
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.sachinth19.cadence.R
import com.sachinth19.cadence.data.Artwork
import com.sachinth19.cadence.data.Track
import com.sachinth19.cadence.data.YearInMusic
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Colours of a card as ARGB, taken from the current theme. */
class CardStyle(val background: Int, val text: Int, val secondary: Int, val accent: Int)

/** Draws pictures of the current song or the year, for sharing. */
class ShareCard(private val context: Context, private val artwork: Artwork) {

    suspend fun song(track: Track, wave: FloatArray, style: CardStyle): Intent = share("song") { canvas ->
        background(canvas, style)
        val cover = RectF(140f, 190f, 940f, 990f)
        cover(canvas, track.artworkKey, cover, style)
        text(canvas, track.title, 140f, 1100f, 800f, 62f, style.text, style, bold = true)
        text(canvas, track.artist, 140f, 1170f, 800f, 42f, style.secondary, style)
        val bars = 64
        val step = 800f / bars
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until bars) {
            val h = 8 + wave[i * wave.size / bars] * 62
            paint.color = if (i < bars * 2 / 5) style.accent else withAlpha(style.text, 0.3f)
            canvas.drawRoundRect(140f + i * step, 1265 - h / 2, 140f + i * step + step * 0.55f, 1265 + h / 2, 5f, 5f, paint)
        }
    }

    suspend fun year(year: YearInMusic, style: CardStyle): Intent = share("year") { canvas ->
        background(canvas, style)
        text(canvas, "My ${year.year} in music", 100f, 190f, 880f, 70f, style.accent, style, bold = true)
        text(canvas, "${year.minutes} minutes · ${year.plays} plays", 100f, 260f, 880f, 42f, style.secondary, style)
        cover(canvas, year.songs.firstOrNull()?.first?.artworkKey, RectF(100f, 320f, 460f, 680f), style)
        text(canvas, "Top song", 500f, 420f, 480f, 34f, style.secondary, style)
        year.songs.firstOrNull()?.first?.let {
            text(canvas, it.title, 500f, 490f, 480f, 52f, style.text, style, bold = true)
            text(canvas, it.artist, 500f, 550f, 480f, 36f, style.secondary, style)
        }
        fun list(title: String, names: List<String>, x: Float) {
            text(canvas, title, x, 780f, 420f, 36f, style.accent, style, bold = true)
            names.forEachIndexed { i, name -> text(canvas, "${i + 1}  $name", x, 850f + i * 70, 420f, 38f, style.text, style) }
        }
        list("Songs", year.songs.map { it.first.title }, 100f)
        list("Artists", year.artists.map { it.first }, 560f)
    }

    private suspend fun share(name: String, draw: (Canvas) -> Unit): Intent = withContext(Dispatchers.IO) {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "cadence-$name.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        Intent.createChooser(send, null)
    }

    private fun background(canvas: Canvas, style: CardStyle) {
        canvas.drawColor(style.background)
        val glow = Paint()
        glow.shader = LinearGradient(
            0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
            withAlpha(style.accent, 0.28f), withAlpha(style.accent, 0.02f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), glow)
        text(canvas, "Cadence", 140f, 1335f, 800f, 30f, withAlpha(style.text, 0.5f), style)
    }

    private fun cover(canvas: Canvas, key: String?, area: RectF, style: CardStyle) {
        val bitmap = key?.let { artwork.load(it, 1000) }
        val shape = Path().apply { addRoundRect(area, 28f, 28f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(shape)
        if (bitmap != null) {
            val scale = maxOf(area.width() / bitmap.width, area.height() / bitmap.height)
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            val target = RectF(area.centerX() - w / 2, area.centerY() - h / 2, area.centerX() + w / 2, area.centerY() + h / 2)
            canvas.drawBitmap(bitmap, null, target, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawColor(withAlpha(style.accent, 0.3f))
        }
        canvas.restore()
    }

    private fun text(
        canvas: Canvas, text: String, x: Float, baseline: Float, width: Float, size: Float,
        color: Int, style: CardStyle, bold: Boolean = false,
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.color = color
        paint.textSize = size
        paint.typeface = ResourcesCompat.getFont(context, if (bold) R.font.inter_bold else R.font.inter_regular)
        val shown = TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END)
        canvas.drawText(shown, 0, shown.length, x, baseline, paint)
    }

    private fun withAlpha(color: Int, alpha: Float) = (color and 0xFFFFFF) or ((alpha * 255).toInt() shl 24)

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1390
    }
}
