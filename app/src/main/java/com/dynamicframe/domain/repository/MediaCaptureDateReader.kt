package com.dynamicframe.domain.repository

import com.dynamicframe.domain.model.MediaItem

/** Lee la fecha de captura guardada dentro del archivo (EXIF) cuando el índice no la trae. */
interface MediaCaptureDateReader {
    /** Milisegundos epoch o `null` si el archivo no la tiene o no se puede leer. */
    suspend fun readCaptureDate(item: MediaItem): Long?
}
