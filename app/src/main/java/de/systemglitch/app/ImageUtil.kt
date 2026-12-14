package de.systemglitch.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Liest Bilder nur lesend und speicherschonend (Downsampling + EXIF-Rotation). */
object ImageUtil {

    fun decode(ctx: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val resolver = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) sample *= 2

            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null

            val rotation = readRotation(ctx, uri)
            if (rotation != 0) {
                val m = Matrix().apply { postRotate(rotation.toFloat()) }
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            bmp
        } catch (e: Throwable) {
            null
        }
    }

    private fun readRotation(ctx: Context, uri: Uri): Int = try {
        ctx.contentResolver.openInputStream(uri)?.use { s ->
            val exif = ExifInterface(s)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (e: Throwable) {
        0
    }

    suspend fun load(ctx: Context, uri: Uri, maxDim: Int): Bitmap? =
        withContext(Dispatchers.IO) { decode(ctx, uri, maxDim) }
}

object BitmapCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bmp: Bitmap) { cache.put(key, bmp) }
    fun clear() { cache.evictAll() }
}

@Composable
fun rememberBitmap(uri: Uri, maxDim: Int): State<ImageBitmap?> {
    val ctx = LocalContext.current
    return produceState<ImageBitmap?>(initialValue = null, uri, maxDim) {
        val key = "$uri@$maxDim"
        val cached = BitmapCache.get(key)
        value = if (cached != null) {
            cached.asImageBitmap()
        } else {
            ImageUtil.load(ctx, uri, maxDim)?.also { BitmapCache.put(key, it) }?.asImageBitmap()
        }
    }
}
