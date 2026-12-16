package com.dynamicframe.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PhotoMemoriesTest {

    private val utc = TimeZone.getTimeZone("UTC")

    private fun millis(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Long =
        Calendar.getInstance(utc).apply { clear(); set(y, m - 1, d, h, min, 0) }.timeInMillis

    private fun photo(name: String, dateTaken: Long = 0L, album: String = "") = MediaItem(
        id = name, uri = "file:///$name", type = MediaType.IMAGE, source = MediaSource.LOCAL,
        name = name, dateTaken = dateTaken, albumName = album,
    )

    @Test
    fun fileNamePatternsFromCamerasAndWhatsApp() {
        assertEquals(millis(2019, 7, 14, 18, 30), CaptureDate.fromFileName("IMG_20190714_183000.jpg", utc))
        assertEquals(millis(2021, 1, 2, 9, 5), CaptureDate.fromFileName("PXL_20210102_090500123.jpg", utc))
        assertEquals(millis(2018, 12, 31), CaptureDate.fromFileName("IMG-20181231-WA0003.jpg", utc))
        assertEquals(millis(2015, 8, 3, 21, 4), CaptureDate.fromFileName("2015-08-03 21.04.00.jpg", utc))
    }

    @Test
    fun fileNamesWithoutValidDateGiveNull() {
        assertNull(CaptureDate.fromFileName("vacaciones.jpg", utc))
        assertNull(CaptureDate.fromFileName("IMG_20190431_120000.jpg", utc)) // 31 de abril no existe
        assertNull(CaptureDate.fromFileName("DSC012019071499.jpg", utc))
    }

    @Test
    fun exifDateTimeOriginal() {
        assertEquals(millis(2017, 3, 5, 10, 20), CaptureDate.fromExif("2017:03:05 10:20:00", utc))
        assertNull(CaptureDate.fromExif("0000:00:00 00:00:00", utc))
        assertNull(CaptureDate.fromExif(null, utc))
    }

    @Test
    fun mediaStoreDateWinsOverFileName() {
        val item = photo("IMG_20190714_183000.jpg", dateTaken = millis(2020, 1, 1))
        assertEquals(millis(2020, 1, 1), CaptureDate.of(item, utc))
    }

    @Test
    fun yearsAgoWithinTheWeekOnly() {
        val now = millis(2026, 7, 15, 9)
        assertEquals(7, PhotoMemories.yearsAgo(millis(2019, 7, 14), now, utc))
        assertEquals(1, PhotoMemories.yearsAgo(millis(2025, 7, 18), now, utc))
        assertNull(PhotoMemories.yearsAgo(millis(2019, 7, 25), now, utc))
        assertNull(PhotoMemories.yearsAgo(millis(2026, 7, 15), now, utc)) // hoy mismo no es recuerdo
        assertNull(PhotoMemories.yearsAgo(null, now, utc))
    }

    @Test
    fun yearsAgoCrossesNewYear() {
        val now = millis(2027, 1, 1, 10)
        assertEquals(7, PhotoMemories.yearsAgo(millis(2019, 12, 30), now, utc))
        assertEquals(3, PhotoMemories.yearsAgo(millis(2024, 1, 3), now, utc))
    }

    @Test
    fun prioritizeKeepsRelativeOrder() {
        val now = millis(2026, 7, 15)
        val a = photo("a", millis(2010, 3, 1))
        val memory1 = photo("m1", millis(2019, 7, 15))
        val b = photo("b", millis(2026, 7, 15))
        val memory2 = photo("m2", millis(2012, 7, 13))
        val result = PhotoMemories.prioritize(listOf(a, memory1, b, memory2), now, utc)
        assertEquals(listOf("m1", "m2", "a", "b"), result.map { it.id })
    }

    @Test
    fun captionTextSkipsGenericFolders() {
        val now = millis(2026, 7, 15)
        val caption = PhotoCaptionFormatter.format(millis(2019, 7, 14), "Camera", now, utc)
        assertEquals("14 de julio de 2019", caption.date)
        assertNull(caption.place)
        assertEquals("Hace 7 años", caption.memoryLabel)
        val withAlbum = PhotoCaptionFormatter.format(millis(2025, 7, 15), "Boda de Ana", now, utc)
        assertEquals("Boda de Ana", withAlbum.place)
        assertEquals("Hace 1 año", withAlbum.memoryLabel)
    }
}
