package com.dynamicframe.domain.slideshow

import com.dynamicframe.domain.model.MediaItem
import com.dynamicframe.domain.model.MediaType

/**
 * Encuadre inteligente: en una pantalla horizontal, una foto vertical sola deja
 * dos tercios de pantalla vacíos. Si la siguiente foto también es vertical se
 * muestran juntas, lado a lado. Lógica pura (sin Android) para poder probarla.
 */
object PortraitPairing {

    /** Cuántas posiciones por delante se busca otra vertical para emparejarla. */
    const val LOOKAHEAD = 6

    /** Vertical clara (un 10 % más alta que ancha); cuadradas y panorámicas no cuentan. */
    fun isPortrait(width: Int, height: Int): Boolean =
        width > 0 && height > 0 && height >= width * 1.1f

    /** `true`/`false` si el índice ya trae las medidas; `null` si hay que leerlas del archivo. */
    fun knownPortrait(item: MediaItem): Boolean? = when {
        item.type != MediaType.IMAGE -> false
        item.width > 0 && item.height > 0 -> isPortrait(item.width, item.height)
        else -> null
    }

    /**
     * Índice de la vertical que acompañará a la de [index], o `null` si no hay pareja.
     * Busca hasta [lookahead] posiciones más adelante, sin dar la vuelta a la lista y
     * saltando vídeos y fotos horizontales. [isPortrait] devuelve si una foto es vertical.
     */
    suspend fun findPartner(
        playlist: List<MediaItem>,
        index: Int,
        lookahead: Int = LOOKAHEAD,
        isPortrait: suspend (MediaItem) -> Boolean,
    ): Int? {
        val current = playlist.getOrNull(index) ?: return null
        if (current.type != MediaType.IMAGE || !isPortrait(current)) return null
        val last = minOf(playlist.lastIndex, index + lookahead)
        for (candidate in index + 1..last) {
            val item = playlist[candidate]
            if (item.type == MediaType.IMAGE && isPortrait(item)) return candidate
        }
        return null
    }

    /** Lleva el elemento de [from] justo detrás de [anchor], conservando el orden del resto. */
    fun moveNextTo(playlist: List<MediaItem>, anchor: Int, from: Int): List<MediaItem> {
        if (from == anchor + 1 || from <= anchor || from !in playlist.indices) return playlist
        val result = playlist.toMutableList()
        val moved = result.removeAt(from)
        result.add(anchor + 1, moved)
        return result
    }

    /** Siguiente índice tras mostrar [index] (y su pareja, si la tiene). `null` = fin sin bucle. */
    fun nextIndex(size: Int, index: Int, paired: Boolean, loop: Boolean): Int? {
        if (size <= 0) return null
        val step = if (paired) 2 else 1
        val next = index + step
        return when {
            next <= size - 1 -> next
            loop -> 0
            else -> null
        }
    }
}
