package com.dynamicframe.presentation.slideshow

import androidx.media3.common.Player
import com.dynamicframe.domain.repository.SlideshowVideoPlayerRepository
import com.dynamicframe.domain.repository.VideoBackdropPlayerRepository

/**
 * `domain/` expone los reproductores como manejadores opacos para no depender
 * de Media3; aquí (capa de UI) se recuperan como [Player] para `PlayerView`.
 */
val SlideshowVideoPlayerRepository.player: Player
    get() = playerHandle as Player

val VideoBackdropPlayerRepository.player: Player
    get() = playerHandle as Player
