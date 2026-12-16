package com.dynamicframe.domain.model

/**
 * Modo noche del marco 24/7: entre [startHour] y [endHour] la pantalla se
 * atenúa, se pausan fotos, vídeo y música, y solo queda un reloj cálido que
 * se desplaza para evitar quemado (burn-in) en OLED.
 */
object NightSchedule {

    /** `true` si [minuteOfDay] (0..1439) cae dentro del horario nocturno. Admite cruce de medianoche. */
    fun isNight(enabled: Boolean, startHour: Int, endHour: Int, minuteOfDay: Int): Boolean {
        if (!enabled) return false
        val start = startHour.coerceIn(0, 23) * 60
        val end = endHour.coerceIn(0, 23) * 60
        val m = minuteOfDay.mod(MINUTES_PER_DAY)
        return when {
            start == end -> false
            start < end -> m in start until end
            else -> m >= start || m < end
        }
    }

    fun isNight(config: SlideshowConfig, minuteOfDay: Int): Boolean =
        isNight(config.nightModeEnabled, config.nightStartHour, config.nightEndHour, minuteOfDay)

    /**
     * Posición del reloj anti burn-in para un minuto dado: fracciones 0..1 de
     * ancho/alto, deterministas (cambian cada minuto, sin saltos dentro del minuto)
     * y dentro de un margen seguro del 15 % para no salirse en TV con overscan.
     */
    fun clockDrift(minuteOfDay: Int): Pair<Float, Float> {
        val seed = (minuteOfDay.mod(MINUTES_PER_DAY) * 2654435761L) and 0xFFFFFFFFL
        val x = (seed % 1000) / 1000f
        val y = ((seed / 1000) % 1000) / 1000f
        return (0.15f + x * 0.70f) to (0.15f + y * 0.70f)
    }

    /** Desplazamiento en px (−max..max) para mover todo el contenido cada pocos minutos. */
    fun pixelShift(minuteOfDay: Int, maxShift: Int, periodMinutes: Int = 3): Pair<Int, Int> {
        if (maxShift <= 0) return 0 to 0
        val step = minuteOfDay.mod(MINUTES_PER_DAY) / periodMinutes.coerceAtLeast(1)
        // Recorre un cuadrado de 8 posiciones alrededor del centro.
        val pattern = arrayOf(0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
        val (dx, dy) = pattern[step % pattern.size]
        return dx * maxShift to dy * maxShift
    }

    const val MINUTES_PER_DAY = 24 * 60
}
