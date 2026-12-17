package com.dynamicframe.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class DayProfilesTest {

    private fun at(h: Int, m: Int = 0) = h * 60 + m

    @Test
    fun `cada franja empieza a su hora`() {
        val p = DayProfiles.DEFAULTS
        assertEquals(DayPeriod.MORNING, DayProfiles.activeAt(p, at(7))?.period)
        assertEquals(DayPeriod.MORNING, DayProfiles.activeAt(p, at(11, 59))?.period)
        assertEquals(DayPeriod.AFTERNOON, DayProfiles.activeAt(p, at(12))?.period)
        assertEquals(DayPeriod.EVENING, DayProfiles.activeAt(p, at(19))?.period)
        assertEquals(DayPeriod.EVENING, DayProfiles.activeAt(p, at(23, 59))?.period)
    }

    @Test
    fun `de madrugada sigue el ultimo perfil del dia anterior`() {
        assertEquals(DayPeriod.EVENING, DayProfiles.activeAt(DayProfiles.DEFAULTS, at(3))?.period)
    }

    @Test
    fun `el orden de inicio manda aunque las franjas esten cambiadas`() {
        val p = DayProfiles.replace(DayProfiles.DEFAULTS, DayProfiles.DEFAULTS[0].copy(startHour = 21))
        // Orden real: Tarde 12 h → Noche 19 h → «Mañana» 21 h (que sigue hasta las 12 h).
        assertEquals(DayPeriod.MORNING, DayProfiles.activeAt(p, at(6))?.period)
        assertEquals(DayPeriod.AFTERNOON, DayProfiles.activeAt(p, at(13))?.period)
        assertEquals(DayPeriod.MORNING, DayProfiles.activeAt(p, at(22))?.period)
        assertEquals(12, DayProfiles.endHourOf(p, p.first { it.period == DayPeriod.MORNING }))
    }

    @Test
    fun `codificar y leer conserva los valores`() {
        val custom = DayProfiles.replace(
            DayProfiles.DEFAULTS,
            DayProfile(DayPeriod.AFTERNOON, 14, MediaContentFilter.VIDEOS_ONLY, 0.55f, 0.8f),
        )
        assertEquals(custom, DayProfiles.decode(DayProfiles.encode(custom)))
    }

    @Test
    fun `texto danado vuelve a los valores por defecto`() {
        assertEquals(DayProfiles.DEFAULTS, DayProfiles.decode(null))
        assertEquals(DayProfiles.DEFAULTS, DayProfiles.decode("basura;;MORNING,x,ALL,1,1"))
        val partial = DayProfiles.decode("EVENING,20,ALL,0.10,0.90")
        assertEquals(3, partial.size)
        assertEquals(20, partial.first { it.period == DayPeriod.EVENING }.startHour)
        assertEquals(7, partial.first { it.period == DayPeriod.MORNING }.startHour)
    }

    @Test
    fun `valores fuera de rango se recortan`() {
        val p = DayProfiles.decode("MORNING,30,ALL,4.00,0.00")
            .first { it.period == DayPeriod.MORNING }
        assertEquals(23, p.startHour)
        assertEquals(1f, p.musicVolume)
        assertEquals(DayProfiles.MIN_BRIGHTNESS, p.brightness)
    }

    @Test
    fun `sin perfiles activos la configuracion no cambia`() {
        val config = SlideshowConfig(musicVolume = 0.9f)
        assertSame(config, config.withDayProfile(at(20)))
    }

    @Test
    fun `con perfiles se aplica el de la hora y el volumen va al perfil`() {
        val config = SlideshowConfig(dayProfilesEnabled = true, musicVolume = 0.9f)
        val night = config.withDayProfile(at(20))
        assertEquals(MediaContentFilter.PHOTOS_ONLY, night.mediaContentFilter)
        assertEquals(0.2f, night.musicVolume)
        assertEquals(0.7f, night.brightness)

        val updated = config.withMusicVolumeAt(at(20), 0.5f)
        assertEquals(0.9f, updated.musicVolume)
        assertEquals(0.5f, updated.withDayProfile(at(20)).musicVolume)
        assertEquals(0.3f, updated.withDayProfile(at(8)).musicVolume)
    }
}
