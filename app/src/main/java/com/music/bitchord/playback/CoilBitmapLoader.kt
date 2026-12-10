package com.music.bitchord.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.guava.asListenableFuture

/**
 * Lyra: the media session's cover loader, through the app's own Coil loader
 * (its HTTP client, its headers, its disk and memory caches) instead of
 * Media3's default, which fetches the cover on a bare connection of its own.
 * On some phones that default never brought a picture back, and the lock
 * screen, the media notification and the Origin island showed a blank note.
 *
 * Bitmaps are software ones, as the platform session and notification need.
 */
@UnstableApi
class CoilBitmapLoader(private val context: Context) : BitmapLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = scope.async {
        BitmapFactory.decodeByteArray(data, 0, data.size)
            ?: throw IllegalArgumentException("Could not decode the cover")
    }.asListenableFuture()

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = scope.async {
        val request = ImageRequest.Builder(context)
            .data(uri.toString())
            .size(COVER_PX)
            .allowHardware(false)
            .build()
        when (val result = SingletonImageLoader.get(context).execute(request)) {
            is SuccessResult -> result.image.toBitmap()
            is ErrorResult -> throw result.throwable
        }
    }.asListenableFuture()

    private companion object {
        const val COVER_PX = 720
    }
}
