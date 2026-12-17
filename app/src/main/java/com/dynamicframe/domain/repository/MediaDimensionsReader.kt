package com.dynamicframe.domain.repository

import com.dynamicframe.domain.model.MediaItem

/** Lee del archivo el tamaño de una foto ya girado según su orientación (EXIF). */
interface MediaDimensionsReader {
    /** Ancho y alto tal como se ve la foto, o `null` si no se puede leer. */
    suspend fun readDisplaySize(item: MediaItem): Pair<Int, Int>?
}
