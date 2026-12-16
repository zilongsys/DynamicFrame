package com.dynamicframe.domain.repository

/**
 * Segundo reproductor ExoPlayer (siempre mudo) para el fondo blur de vídeo en Paradise.
 * El reproductor principal sigue en [SlideshowVideoPlayerRepository].
 */
interface VideoBackdropPlayerRepository {
    /** Reproductor nativo opaco; ver `presentation/slideshow/PlayerHandles.kt`. */
    val playerHandle: Any
    fun prepare(uri: String, playing: Boolean)
    fun setPlaying(playing: Boolean)
    fun stop()
    fun stopIfCurrent(uri: String)
    fun release()
}
