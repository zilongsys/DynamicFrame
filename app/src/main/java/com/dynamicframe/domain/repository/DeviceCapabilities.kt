package com.dynamicframe.domain.repository

/** Capacidades del dispositivo que el dominio necesita sin importar el SDK de Android. */
interface DeviceCapabilities {
    /** Android 12+ (RenderEffect): el fondo de vídeo puede difuminarse en vivo. */
    val supportsLiveBlur: Boolean
}
