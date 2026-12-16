package com.dynamicframe.data.local

import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.dynamicframe.domain.model.CaptureDate
import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.repository.MediaCaptureDateReader
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** EXIF DateTimeOriginal con el ExifInterface del sistema (sin librerías nuevas). */
@Singleton
class ExifCaptureDateReader @Inject constructor(
    @ApplicationContext private val context: Context,
) : MediaCaptureDateReader {

    override suspend fun readCaptureDate(item: MediaItem): Long? = withContext(Dispatchers.IO) {
        if (item.type != MediaType.IMAGE) return@withContext null
        runCatching {
            val uri = Uri.parse(item.uri)
            val exif = when {
                uri.scheme == "file" -> uri.path?.let { ExifInterface(it) }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.N ->
                    context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                else -> null
            } ?: return@runCatching null
            val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
            CaptureDate.fromExif(raw)
        }.getOrNull()
    }
}
