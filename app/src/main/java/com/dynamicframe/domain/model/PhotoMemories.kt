package com.dynamicframe.domain.model

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/**
 * Fecha de captura de una foto o vídeo, sin dependencias de Android.
 *
 * Orden de preferencia: fecha de MediaStore/EXIF ([MediaItem.dateTaken]) y, si falta,
 * la fecha escrita en el nombre del archivo (IMG_20190714_…, PXL_…, VID-20190714-WA0001, 2019-07-14 …).
 * La fecha de modificación del archivo no se usa: cambia al copiar y daría «recuerdos» falsos.
 */
object CaptureDate {

    private val FILE_NAME_DATE = Regex(
        """(?<!\d)((?:19|20)\d{2})[-_.]?(0[1-9]|1[0-2])[-_.]?(0[1-9]|[12]\d|3[01])""" +
            """(?:[-_ T.]?([01]\d|2[0-3])[-_.:]?([0-5]\d)[-_.:]?([0-5]\d)\d{0,3})?(?!\d)"""
    )

    private val EXIF_DATE = Regex("""^(\d{4}):(\d{2}):(\d{2})[ T](\d{2}):(\d{2}):(\d{2})""")

    /** Milisegundos epoch de la captura o `null` si no se conoce. */
    fun of(item: MediaItem, timeZone: TimeZone = TimeZone.getDefault()): Long? =
        item.dateTaken.takeIf { it > 0L } ?: fromFileName(item.name, timeZone)

    fun fromFileName(name: String, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        val match = FILE_NAME_DATE.find(name) ?: return null
        val g = match.groupValues
        return toMillis(
            year = g[1].toInt(), month = g[2].toInt(), day = g[3].toInt(),
            hour = g[4].toIntOrNull() ?: 12, minute = g[5].toIntOrNull() ?: 0,
            second = g[6].toIntOrNull() ?: 0, timeZone = timeZone,
        )
    }

    /** Formato EXIF `yyyy:MM:dd HH:mm:ss` (DateTimeOriginal). */
    fun fromExif(value: String?, timeZone: TimeZone = TimeZone.getDefault()): Long? {
        val g = EXIF_DATE.find(value?.trim() ?: return null)?.groupValues ?: return null
        return toMillis(
            g[1].toInt(), g[2].toInt(), g[3].toInt(),
            g[4].toInt(), g[5].toInt(), g[6].toInt(), timeZone,
        )
    }

    private fun toMillis(
        year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int, timeZone: TimeZone,
    ): Long? {
        if (year < 1970 || year > 2100) return null
        val cal = Calendar.getInstance(timeZone).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hour, minute, second)
        }
        // Calendar no lenient lanza si la fecha no existe (p. ej. 31 de abril).
        return runCatching { cal.timeInMillis }.getOrNull()
    }
}

/** «Hace X años»: fotos de esta misma época del año en años anteriores. */
object PhotoMemories {

    /** Margen en días alrededor de la fecha de hoy (cubre la semana). */
    const val WINDOW_DAYS = 3

    /**
     * Años transcurridos si la captura cae a ±[windowDays] de hoy en un año anterior; si no, `null`.
     * Cruza bien fin de año (30 dic ↔ 2 ene).
     */
    fun yearsAgo(
        captureMillis: Long?,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        windowDays: Int = WINDOW_DAYS,
    ): Int? {
        if (captureMillis == null || captureMillis <= 0L) return null
        val now = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        val taken = Calendar.getInstance(timeZone).apply { timeInMillis = captureMillis }
        val nowYear = now.get(Calendar.YEAR)
        val takenYear = taken.get(Calendar.YEAR)
        val todayStart = startOfDay(now)

        var best: Pair<Int, Int>? = null // (distancia en días, año del aniversario)
        for (anniversaryYear in (nowYear - 1)..(nowYear + 1)) {
            val anniversary = Calendar.getInstance(timeZone).apply {
                clear()
                set(anniversaryYear, taken.get(Calendar.MONTH), taken.get(Calendar.DAY_OF_MONTH))
            }
            val distance = abs(daysBetween(todayStart, anniversary.timeInMillis))
            if (best == null || distance < best.first) best = distance to anniversaryYear
        }
        val (distance, anniversaryYear) = best ?: return null
        if (distance > windowDays) return null
        val years = anniversaryYear - takenYear
        return years.takeIf { it >= 1 }
    }

    fun isMemory(item: MediaItem, nowMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Boolean =
        yearsAgo(CaptureDate.of(item, timeZone), nowMillis, timeZone) != null

    /**
     * Pone primero los recuerdos de hoy, conservando el orden relativo de cada grupo
     * (así se respeta el orden aleatorio ya calculado).
     */
    fun prioritize(
        items: List<MediaItem>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<MediaItem> {
        val (memories, rest) = items.partition { isMemory(it, nowMillis, timeZone) }
        return if (memories.isEmpty()) items else memories + rest
    }

    private fun startOfDay(cal: Calendar): Long = (cal.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun daysBetween(fromMillis: Long, toMillis: Long): Int =
        Math.round((toMillis - fromMillis) / 86_400_000.0).toInt()
}

/** Texto del pie de foto: fecha legible y, si toca, la etiqueta de recuerdo. */
data class PhotoCaption(
    val date: String?,
    val place: String?,
    val memoryLabel: String?,
) {
    val isEmpty: Boolean get() = date == null && place == null && memoryLabel == null
}

object PhotoCaptionFormatter {

    private val MONTHS = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    fun format(
        captureMillis: Long?,
        albumName: String,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): PhotoCaption {
        val date = captureMillis?.takeIf { it > 0L }?.let { formatDate(it, timeZone) }
        val place = albumName.trim().takeIf { it.isNotEmpty() && !isGenericFolder(it) }
        val years = PhotoMemories.yearsAgo(captureMillis, nowMillis, timeZone)
        val label = years?.let { if (it == 1) "Hace 1 año" else "Hace $it años" }
        return PhotoCaption(date = date, place = place, memoryLabel = label)
    }

    fun formatDate(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return "${cal.get(Calendar.DAY_OF_MONTH)} de ${MONTHS[cal.get(Calendar.MONTH)]} de ${cal.get(Calendar.YEAR)}"
    }

    /** Carpetas del sistema que no dicen nada del lugar ni del momento. */
    private fun isGenericFolder(name: String): Boolean = name.lowercase() in setOf(
        "camera", "cámara", "camara", "dcim", "pictures", "imágenes", "imagenes", "download",
        "downloads", "descargas", "screenshots", "capturas de pantalla", "whatsapp images",
        "fotos", "photos", "videos", "vídeos", "movies", "100andro", "100media",
    )
}
