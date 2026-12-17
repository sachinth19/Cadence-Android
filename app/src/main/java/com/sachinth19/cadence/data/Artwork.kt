package com.sachinth19.cadence.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.File
import java.security.MessageDigest

/** Album art lives in the app's private storage and is cached in memory. */
class Artwork(context: Context) {
    private val dir = File(context.filesDir, "artwork").apply { mkdirs() }
    private val colors = LruCache<String, Int>(200)
    private val vivid = LruCache<String, Int>(200)
    private val cache = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    fun file(key: String) = File(dir, key)

    fun cached(key: String, size: Int): Bitmap? = cache.get("$key@$size")

    /** Decodes the cover at roughly [size] pixels. Call off the main thread. */
    fun load(key: String, size: Int): Bitmap? {
        cached(key, size)?.let { return it }
        val path = file(key).path
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
        val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        cache.put("$key@$size", bitmap)
        return bitmap
    }

    /** The most striking colour of a cover as ARGB, or null if it is grey. Call off the main thread. */
    fun vividColor(key: String): Int? {
        vivid.get(key)?.let { return it.takeIf { color -> color != 0 } }
        val bitmap = load(key, 64) ?: return null
        return CoverColors.vivid(pixels(bitmap)).also { vivid.put(key, it ?: 0) }
    }

    /** A small, soft version of a cover that can be stretched over the whole screen. Call off the main thread. */
    fun blurred(key: String): Bitmap? {
        cache.get("$key@blur")?.let { return it }
        val small = Bitmap.createScaledBitmap(load(key, 64) ?: return null, BLUR_SIZE, BLUR_SIZE, true)
        val pixels = pixels(small)
        CoverColors.blur(pixels, BLUR_SIZE, BLUR_SIZE, 5)
        val bitmap = Bitmap.createBitmap(pixels, BLUR_SIZE, BLUR_SIZE, Bitmap.Config.ARGB_8888)
        cache.put("$key@blur", bitmap)
        return bitmap
    }

    private fun pixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }

    /** [averageColor] if it has been worked out before. */
    fun knownAverage(key: String): Int? = colors.get(key)

    /** The average colour of a cover as ARGB. Call off the main thread. */
    fun averageColor(key: String): Int? {
        colors.get(key)?.let { return it }
        val bitmap = load(key, 64) ?: return null
        val pixels = pixels(bitmap)
        var r = 0L
        var g = 0L
        var b = 0L
        for (p in pixels) {
            r += p shr 16 and 0xFF
            g += p shr 8 and 0xFF
            b += p and 0xFF
        }
        val n = pixels.size
        val color = (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        colors.put(key, color)
        return color
    }

    /** Saves a picture the user chose as a new cover. Returns null if it isn't an image. */
    fun storeChosen(data: ByteArray, id: String): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        return if (bounds.outWidth > 0) store(data, "$id|${System.currentTimeMillis()}") else null
    }

    /** The key of the picture stored for [id], if there is one. */
    fun stored(id: String): String? = keyOf(id).takeIf { file(it).exists() }

    /** Saves a downloaded picture. Returns null if it isn't an image. */
    fun storePicture(data: ByteArray, id: String): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        return if (bounds.outWidth > 0) store(data, id) else null
    }

    private fun keyOf(id: String) = MessageDigest.getInstance("MD5").digest(id.toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun store(data: ByteArray, id: String): String? {
        val key = keyOf(id)
        val file = file(key)
        if (!file.exists() && runCatching { file.writeBytes(data) }.isFailure) {
            file.delete()
            return null
        }
        return key
    }

    private companion object {
        const val BLUR_SIZE = 48
    }
}
