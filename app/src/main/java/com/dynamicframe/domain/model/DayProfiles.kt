package com.dynamicframe.domain.model

import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Franja del día con su propio perfil de reproducción. */
enum class DayPeriod(val label: String, val defaultStartHour: Int) {
    MORNING("Mañana", 7),
    AFTERNOON("Tarde", 12),
    EVENING("Noche", 19),
}

/**
 * Perfil de una franja: desde [startHour] hasta el inicio del siguiente perfil,
 * el marco muestra [contentFilter], con la música a [musicVolume] y la imagen a [brightness].
 */
data class DayProfile(
    val period: DayPeriod,
    val startHour: Int,
    val contentFilter: MediaContentFilter = MediaContentFilter.ALL,
    val musicVolume: Float = 0.4f,
    val brightness: Float = 1f,
)

/**
 * Perfiles por hora (mañana / tarde / noche). Lógica pura: qué perfil toca a
 * cada minuto, cómo se guarda en texto y cómo se aplica sobre la configuración.
 * El modo noche ([NightSchedule]) tiene prioridad: pausa todo aunque haya perfil.
 */
object DayProfiles {

    const val MIN_BRIGHTNESS = 0.4f

    val DEFAULTS: List<DayProfile> = listOf(
        DayProfile(DayPeriod.MORNING, 7, MediaContentFilter.ALL, musicVolume = 0.3f, brightness = 1f),
        DayProfile(DayPeriod.AFTERNOON, 12, MediaContentFilter.ALL, musicVolume = 0.4f, brightness = 1f),
        DayProfile(DayPeriod.EVENING, 19, MediaContentFilter.PHOTOS_ONLY, musicVolume = 0.2f, brightness = 0.7f),
    )

    /** Perfil vigente a [minuteOfDay] (0..1439). Antes del primer inicio sigue el último del día anterior. */
    fun activeAt(profiles: List<DayProfile>, minuteOfDay: Int): DayProfile? {
        if (profiles.isEmpty()) return null
        val sorted = profiles.sortedBy { it.startHour }
        val minute = minuteOfDay.mod(NightSchedule.MINUTES_PER_DAY)
        return sorted.lastOrNull { it.startHour.coerceIn(0, 23) * 60 <= minute } ?: sorted.last()
    }

    /** Hora (0..23) en que termina el perfil: el inicio del siguiente, con vuelta al día siguiente. */
    fun endHourOf(profiles: List<DayProfile>, profile: DayProfile): Int {
        val sorted = profiles.sortedBy { it.startHour }
        val index = sorted.indexOfFirst { it.period == profile.period }
        if (index < 0 || sorted.size == 1) return profile.startHour
        return sorted[(index + 1) % sorted.size].startHour
    }

    /** Sustituye el perfil de la misma franja; si falta alguna franja se completa con su valor por defecto. */
    fun replace(profiles: List<DayProfile>, updated: DayProfile): List<DayProfile> =
        normalize(profiles).map { if (it.period == updated.period) sanitize(updated) else it }

    /** Siempre una entrada por franja, en el orden de [DayPeriod], con valores dentro de rango. */
    fun normalize(profiles: List<DayProfile>): List<DayProfile> =
        DayPeriod.entries.map { period ->
            sanitize(profiles.firstOrNull { it.period == period } ?: DEFAULTS.first { it.period == period })
        }

    /** Texto compacto para DataStore: `MORNING,7,ALL,0.30,1.00;AFTERNOON,…`. */
    fun encode(profiles: List<DayProfile>): String =
        normalize(profiles).joinToString(";") { p ->
            String.format(
                Locale.US, "%s,%d,%s,%.2f,%.2f",
                p.period.name, p.startHour, p.contentFilter.name, p.musicVolume, p.brightness,
            )
        }

    /** Lee lo guardado; cualquier entrada ilegible vuelve a su valor por defecto. */
    fun decode(raw: String?): List<DayProfile> {
        if (raw.isNullOrBlank()) return DEFAULTS
        val parsed = raw.split(';').mapNotNull { entry ->
            val parts = entry.split(',')
            if (parts.size != 5) return@mapNotNull null
            val period = DayPeriod.entries.firstOrNull { it.name == parts[0].trim() } ?: return@mapNotNull null
            val filter = MediaContentFilter.entries.firstOrNull { it.name == parts[2].trim() }
                ?: return@mapNotNull null
            DayProfile(
                period = period,
                startHour = parts[1].trim().toIntOrNull() ?: return@mapNotNull null,
                contentFilter = filter,
                musicVolume = parts[3].trim().toFloatOrNull() ?: return@mapNotNull null,
                brightness = parts[4].trim().toFloatOrNull() ?: return@mapNotNull null,
            )
        }
        return normalize(parsed)
    }

    private fun sanitize(p: DayProfile): DayProfile = p.copy(
        startHour = p.startHour.coerceIn(0, 23),
        musicVolume = p.musicVolume.coerceIn(0f, 1f),
        brightness = p.brightness.coerceIn(MIN_BRIGHTNESS, 1f),
    )
}

/**
 * Configuración efectiva durante la reproducción: con perfiles activos, el perfil
 * vigente decide qué se muestra, el volumen de la música y el brillo.
 */
fun SlideshowConfig.withDayProfile(minuteOfDay: Int): SlideshowConfig {
    if (!dayProfilesEnabled) return this
    val profile = DayProfiles.activeAt(dayProfiles, minuteOfDay) ?: return this
    return copy(
        mediaContentFilter = profile.contentFilter,
        musicVolume = profile.musicVolume,
        brightness = profile.brightness,
    )
}

/** Cambia el volumen de música donde corresponde: en el perfil vigente o en el ajuste general. */
fun SlideshowConfig.withMusicVolumeAt(minuteOfDay: Int, volume: Float): SlideshowConfig {
    if (!dayProfilesEnabled) return copy(musicVolume = volume)
    val profile = DayProfiles.activeAt(dayProfiles, minuteOfDay) ?: return copy(musicVolume = volume)
    return copy(dayProfiles = DayProfiles.replace(dayProfiles, profile.copy(musicVolume = volume)))
}

/** Reloj de pared para la lógica de franjas (sin dependencias de Android). */
object DayClock {
    fun minuteOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    /** Emite el minuto del día ahora y después cada vez que cambia el minuto. */
    fun ticks(): Flow<Int> = flow {
        while (true) {
            val now = Calendar.getInstance()
            emit(now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE))
            delay(60_000L - now.get(Calendar.SECOND) * 1_000L - now.get(Calendar.MILLISECOND))
        }
    }
}
