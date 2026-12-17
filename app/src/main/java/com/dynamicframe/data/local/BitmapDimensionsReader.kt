package com.dynamicframe.data.local

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.repository.MediaDimensionsReader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Solo lee la cabecera de la imagen (`inJustDecodeBounds`), sin decodificar píxeles,
 * y gira ancho/alto si el EXIF dice que la foto está rotada 90° o 270°.
 */
@Singleton
class BitmapDimensionsReader @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaDimensionsReader {

    override suspend fun readDisplaySize(item: MediaItem): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        if (item.type != MediaType.IMAGE) return@withContext null
        runCatching {
            val uri = Uri.parse(item.uri)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            val width = options.outWidth
            val height = options.outHeight
            if (width <= 0 || height <= 0) return@runCatching null
            if (isRotatedQuarter(uri)) height to width else width to height
        }.getOrNull()
    }

    private fun isRotatedQuarter(uri: Uri): Boolean = runCatching {
        val exif = when {
            uri.scheme == "file" -> uri.path?.let { ExifInterface(it) }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N ->
                context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
            else -> null
        } ?: return@runCatching false
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE -> true
            else -> false
        }
    }.getOrDefault(false)
}
