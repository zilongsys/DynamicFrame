package com.dynamicframe.domain.pairing

import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.model.SlideshowConfig
import com.dynamicframe.domain.model.hasCustomMediaFolders
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/** Dónde se guardan las fotos y vídeos que llegan del móvil. */
enum class ReceiveTarget {
    /** Galería del dispositivo (`Pictures/DynamicFrame`, `Movies/DynamicFrame`). */
    GALLERY,

    /** Carpeta propia de la app «Desde el móvil», añadida a las carpetas del marco. */
    APP_FOLDER,
}

/** Sesión abierta para recibir: dirección que se escribe en el móvil y código de 6 cifras. */
data class ReceiveSession(
    val url: String,
    val code: String,
    val target: ReceiveTarget,
    /** URI `file:` de la carpeta propia cuando [target] es [ReceiveTarget.APP_FOLDER]. */
    val folderUri: String? = null,
)

/** Algo que ha llegado del móvil. */
data class ReceivedFile(val name: String, val type: MediaType)

/**
 * Reglas puras para emparejar el móvil por la red de casa (sin Android, con tests).
 */
object PhonePairing {

    const val CODE_LENGTH = 6
    const val MAX_FILE_BYTES = 300L * 1024 * 1024
    const val MAX_NAME_LENGTH = 80

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif")
    private val videoExtensions = setOf("mp4", "mov", "m4v", "webm", "3gp", "mkv")

    fun newCode(random: Random = SecureRandom().asKotlinRandom()): String =
        (1..CODE_LENGTH).joinToString("") { random.nextInt(10).toString() }

    /** Compara en tiempo constante para no dar pistas del código por la duración. */
    fun codeMatches(expected: String, typed: String?): Boolean {
        val clean = typed?.filter { it.isDigit() } ?: return false
        if (clean.length != expected.length) return false
        return MessageDigest.isEqual(expected.toByteArray(), clean.toByteArray())
    }

    /** Foto, vídeo o `null` (no se acepta) según la extensión del nombre. */
    fun mediaTypeOf(fileName: String): MediaType? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            in imageExtensions -> MediaType.IMAGE
            in videoExtensions -> MediaType.VIDEO
            else -> null
        }
    }

    /**
     * Nombre seguro para guardar: sin rutas ni caracteres raros, con la extensión
     * original y un prefijo de tiempo para no pisar archivos con el mismo nombre.
     */
    fun safeFileName(original: String, nowMillis: Long): String {
        val base = original.substringAfterLast('/').substringAfterLast('\\')
        val ext = base.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5)
        val stem = base.substringBeforeLast('.')
            .map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
            .joinToString("")
            .trim('_')
            .ifEmpty { "foto" }
            .take(MAX_NAME_LENGTH)
        return if (ext.isEmpty()) "${nowMillis}_$stem" else "${nowMillis}_$stem.$ext"
    }

    /**
     * Con carpetas propias, lo recibido va a la carpeta de la app (y se añade a la lista).
     * Con galería y Android 10 o superior, va a la galería sin pedir permisos.
     * Con galería en Android 9 o anterior no se puede escribir ahí: carpeta propia.
     */
    fun targetFor(config: SlideshowConfig, canWriteGallery: Boolean): ReceiveTarget = when {
        config.hasCustomMediaFolders() -> ReceiveTarget.APP_FOLDER
        canWriteGallery -> ReceiveTarget.GALLERY
        else -> ReceiveTarget.APP_FOLDER
    }

    /** Pasar a carpeta propia cambia lo que se muestra si antes se usaba la galería. */
    fun switchesFromGallery(config: SlideshowConfig, target: ReceiveTarget): Boolean =
        target == ReceiveTarget.APP_FOLDER && !config.hasCustomMediaFolders()
}
