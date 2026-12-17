package com.dynamicframe.domain.repository

import com.dynamicframe.domain.pairing.ReceiveTarget
import com.dynamicframe.domain.pairing.ReceivedFile
import kotlinx.coroutines.flow.SharedFlow

/** Servidor en la red de casa para que el móvil suba fotos y vídeos al marco. */
interface PhotoReceiver {
    /** Cada archivo guardado con éxito. */
    val received: SharedFlow<ReceivedFile>

    /** `true` si este dispositivo puede guardar en la galería sin permisos (Android 10+). */
    val canWriteGallery: Boolean

    /** URI `file:` de la carpeta propia «Desde el móvil». */
    fun appFolderUri(): String

    /**
     * Abre el servidor. Devuelve la dirección para el navegador del móvil,
     * o un error si no hay red local.
     */
    suspend fun start(code: String, target: ReceiveTarget): Result<String>

    fun stop()
}
