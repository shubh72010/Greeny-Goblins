/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.media3.common.util.BitmapLoader
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import moe.rukamori.archivetune.utils.reportException
import kotlin.math.roundToInt

class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            try {
                if (data.isEmpty()) {
                    throw IllegalArgumentException("Empty image data")
                }

                BitmapFactory.decodeByteArray(data, 0, data.size)?.also { bitmap ->
                    return@future bitmap
                }

                throw IllegalStateException("Could not decode image data")
            } catch (e: Exception) {
                reportException(e)
                return@future createBitmap(64, 64)
            }
        }

    override fun loadBitmapFromMetadata(metadata: androidx.media3.common.MediaMetadata): ListenableFuture<Bitmap>? {
        val currentSongId = (context as? moe.rukamori.archivetune.playback.MusicService)?.player?.currentMediaItem?.mediaId.orEmpty()
        if (currentSongId.isNotBlank() && BlockedArtwork.isBlocked(currentSongId)) {
            return null
        }
        if (metadata.artworkData != null) {
            return decodeBitmap(metadata.artworkData!!)
        }
        val uri = metadata.artworkUri ?: return null
        return loadBitmap(uri)
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val uriStr = uri.toString()
            // ExoPlayer only allows player access on its application thread (main):
            // reading currentMediaItem here on IO threw and the uncaught exception
            // cancelled the whole MusicService scope (killing analysis/visualizers).
            val currentSongId =
                kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                    (context as? moe.rukamori.archivetune.playback.MusicService)?.player?.currentMediaItem?.mediaId.orEmpty()
                }
            if (currentSongId.isNotBlank() && BlockedArtwork.isBlocked(currentSongId)) {
                throw IllegalStateException("Artwork blocked for song")
            }

            val density = context.resources.displayMetrics.density
            val maxIconSizePx = (density * 256f).roundToInt().coerceIn(256, 1024)
            val attempts = 3
            for (attempt in 1..attempts) {
                try {
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(uriStr)
                            .allowHardware(false)
                            .size(maxIconSizePx, maxIconSizePx)
                            .build()

                    val result = context.imageLoader.execute(request)

                    when (result) {
                        is SuccessResult -> {
                            try {
                                val bitmap = result.image.toBitmap()
                                val scaled =
                                    if (bitmap.width <= 0 || bitmap.height <= 0) {
                                        null
                                    } else if (bitmap.width <= maxIconSizePx && bitmap.height <= maxIconSizePx) {
                                        bitmap
                                    } else {
                                        val scale =
                                            minOf(
                                                maxIconSizePx.toFloat() / bitmap.width.toFloat(),
                                                maxIconSizePx.toFloat() / bitmap.height.toFloat(),
                                            )
                                        val targetWidth = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
                                        val targetHeight = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
                                        Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
                                    }

                                if (scaled == null) {
                                    return@future createBitmap(64, 64)
                                }

                                return@future scaled.copy(Bitmap.Config.ARGB_8888, false)
                            } catch (e: Exception) {
                                reportException(e)
                            }
                        }

                        is ErrorResult -> {
                            result.throwable?.let { reportException(it) }
                        }
                    }
                } catch (e: Exception) {
                    reportException(e)
                }

                if (attempt < attempts) {
                    delay(250L * attempt)
                    continue
                }
            }
            createBitmap(64, 64)
        }
}
